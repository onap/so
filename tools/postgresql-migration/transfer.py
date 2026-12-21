# SPDX-License-Identifier: Apache-2.0
"""Transfer an offline SO installation into newly created PostgreSQL databases."""

import argparse
import datetime as dt
import hashlib
import json
import re
import sys
import tomllib
from contextlib import ExitStack
from decimal import Decimal
from zoneinfo import ZoneInfo

import psycopg
from psycopg import sql
import pymysql


# Fingerprints of (id, author, logical changelog path, checksum) on SO master 3f5af9f71d8fc.
HISTORY = {
    "catalogdb": "cc5ad0b9deb4a0dbde9d1d678bd82d4424666381eb4397e3a38811bedd0330f8",
    "requestdb": "8bbade20e7cc6477d814b99eee3de4b0530e36d500f6afba22915ec2f3b7ea51",
    "camundabpmn": "91e7f35ecf5e447c2be65b43ea01d409e1b7ff31523d90ec0b63abc9f8fec126",
}
METADATA = {"databasechangelog", "databasechangeloglock"}
# Generated from clean databases after the three release changelogs ran.
SUPPORTED_MAJORS = (16, 17)
TARGET_HISTORY = {
    "catalogdb": "a846363d6ffd77587e016d061f18b6fc54a1e20596144913d7c4a8df49bd48ed",
    "requestdb": "1181f2f2c12e71d56fdcae33c5bc128331d5e7fc81774f7faf2661949238e73a",
    "camundabpmn": "954f22ea9e3f2d49168c6b56cf4425edb9438aef9b68926110f330dcd35f9aee",
}
TARGET_SCHEMA = {
    "catalogdb": "383ed04958e5baf5d9357faa7389994676cca747b1db6a31044c5840cd9d206e",
    "requestdb": "6cd551fd4deb9849eb33b6211364b04a7cd59ffb6cbe175ea0d34a9d9884b459",
    "camundabpmn": "eeec6b5ccc13fd18e57605e52d9a19d2274501a981f5cf23695a7d8bd8aeef19",
}
# These three tables are populated from the installation's cloud configuration at bootstrap.
CONFIGURED_CATALOG_TABLES = {"cloud_sites", "cloudify_managers", "identity_services"}
CATALOG_SEED_KEYS = "33950e07abe47a824282d84e1fed8273f7308ab1ac80bf80cb31a742b2817d6e"
CAMUNDA_PROPERTIES = {
    "schema.version", "schema.history", "next.dbid", "deployment.lock", "history.cleanup.job.lock",
    "startup.lock", "installationId.lock", "telemetry.lock",
}
TYPE_MAPPING = {
    "bigint": {"int8"},
    "bit": {"bool"},
    "datetime": {"timestamp"},
    "double": {"float8"},
    "int": {"int4"},
    "longblob": {"bytea", "text"},
    "longtext": {"text"},
    "timestamp": {"timestamp", "timestamptz"},
    "tinyint": {"bool"},
    "varchar": {"varchar"},
}


def maria_rows(source, query, args=()):
    with source.cursor() as cursor:
        cursor.execute(query, args)
        return cursor.fetchall()


def mysql_name(name):
    return "`" + name.replace("`", "``") + "`"


def json_bytes(values):
    return json.dumps(values, separators=(",", ":"), allow_nan=False).encode()


def start_snapshot(source, role):
    maria_rows(source, "SET SESSION time_zone = '+00:00'")
    maria_rows(source, "SET TRANSACTION ISOLATION LEVEL REPEATABLE READ")
    maria_rows(source, "START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY")
    rows = maria_rows(source, "SELECT ID, AUTHOR, FILENAME, MD5SUM FROM DATABASECHANGELOG")
    if hashlib.sha256(json_bytes(sorted(rows))).hexdigest() != HISTORY[role]:
        raise ValueError(f"{role}: source Liquibase history differs from the supported revision")
    locks = maria_rows(source, "SELECT LOCKED FROM DATABASECHANGELOGLOCK")
    if len(locks) != 1 or locks[0][0] not in (0, b"\x00"):
        raise ValueError(f"{role}: source Liquibase lock is held or missing")
    if role == "camundabpmn":
        properties = dict(maria_rows(source, "SELECT NAME_, VALUE_ FROM ACT_GE_PROPERTY"))
        has_schema = maria_rows(source, "SELECT 1 FROM ACT_GE_SCHEMA_LOG WHERE VERSION_ = '7.24.0'")
        validate_camunda_properties(properties, bool(has_schema))


def schema_fingerprint(target):
    # Object definitions are stable across installations. Server-assigned OIDs are not.
    queries = [
        """SELECT c.relname, c.relkind, c.relrowsecurity, c.relforcerowsecurity, a.attname,
                  format_type(a.atttypid, a.atttypmod), a.attnotnull, a.attidentity, a.attgenerated,
                  col.collname, pg_get_expr(d.adbin, d.adrelid)
           FROM pg_class c JOIN pg_attribute a ON a.attrelid = c.oid
           LEFT JOIN pg_collation col ON col.oid = a.attcollation
           LEFT JOIN pg_attrdef d ON d.adrelid = c.oid AND d.adnum = a.attnum
           WHERE c.relnamespace = 'public'::regnamespace AND a.attnum > 0 AND NOT a.attisdropped
             AND c.relkind IN ('r','v','m','p')""",
        """SELECT c.relname, k.conname, k.convalidated, pg_get_constraintdef(k.oid)
           FROM pg_constraint k JOIN pg_class c ON c.oid = k.conrelid
           WHERE k.connamespace = 'public'::regnamespace""",
        """SELECT pg_get_indexdef(i.indexrelid), i.indisvalid, i.indisready FROM pg_index i
           JOIN pg_class c ON c.oid = i.indrelid WHERE c.relnamespace = 'public'::regnamespace""",
        """SELECT c.relname, pg_get_viewdef(c.oid) FROM pg_class c
           WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('v','m')""",
        """SELECT c.relname, t.tgname, t.tgenabled, pg_get_triggerdef(t.oid) FROM pg_trigger t
           JOIN pg_class c ON c.oid = t.tgrelid
           WHERE c.relnamespace = 'public'::regnamespace AND NOT t.tgisinternal""",
        """SELECT pg_get_functiondef(p.oid) FROM pg_proc p WHERE p.pronamespace = 'public'::regnamespace
           AND p.prokind IN ('f','p')""",
        """SELECT c.relname, s.seqstart, s.seqincrement, s.seqmin, s.seqmax, s.seqcycle
           FROM pg_sequence s JOIN pg_class c ON c.oid = s.seqrelid WHERE c.relnamespace = 'public'::regnamespace""",
        """SELECT collname, collprovider, collisdeterministic, collcollate, collctype,
                  coalesce(to_jsonb(c)->>'colllocale', to_jsonb(c)->>'colliculocale')
           FROM pg_collation c WHERE collnamespace = 'public'::regnamespace""",
    ]
    digest = hashlib.sha256()
    for query in queries:
        for record in sorted(json_bytes(row) for row in target.execute(query)):
            digest.update(record + b"\n")
        digest.update(b"\n")
    return digest.hexdigest()


def history_fingerprint(target):
    rows = target.execute("""SELECT id, author, filename, md5sum, exectype FROM public.databasechangelog
                             ORDER BY orderexecuted, filename, author, id""").fetchall()
    return hashlib.sha256(json_bytes(rows)).hexdigest()


def catalog_seed_keys(target):
    keys = {}
    primary_keys = target.execute("""
        SELECT tc.table_name, array_agg(k.column_name::text ORDER BY k.ordinal_position)
        FROM information_schema.table_constraints tc
        JOIN information_schema.key_column_usage k USING (constraint_catalog, constraint_schema,
                                                           constraint_name, table_schema, table_name)
        WHERE tc.table_schema = 'public' AND tc.constraint_type = 'PRIMARY KEY'
        GROUP BY tc.table_name""").fetchall()
    for table, columns in primary_keys:
        if table not in METADATA:
            query = sql.SQL("SELECT {} FROM {}").format(identifiers(columns), sql.Identifier("public", table))
            keys[table] = set(target.execute(query))
    return keys


def seed_key_fingerprint(keys):
    digest = hashlib.sha256()
    for table, rows in sorted(keys.items()):
        for row in sorted(json_bytes([table, *key]) for key in rows):
            digest.update(row + b"\n")
    return digest.hexdigest()


def validate_reference(target, role):
    major = target.info.server_version // 10000
    target.execute("SET LOCAL search_path = pg_catalog, public")
    if major not in SUPPORTED_MAJORS:
        raise ValueError(f"{role}: unsupported PostgreSQL major {major}")
    if history_fingerprint(target) != TARGET_HISTORY[role]:
        raise ValueError(f"{role}: PostgreSQL reference Liquibase history differs from the supported revision")
    if target.execute("SHOW session_replication_role").fetchone() != ("origin",):
        raise ValueError(f"{role}: transfer requires normal PostgreSQL trigger execution")
    disabled = target.execute("""SELECT 1 FROM pg_trigger t JOIN pg_class c ON c.oid=t.tgrelid
                                 WHERE c.relnamespace='public'::regnamespace AND t.tgisinternal
                                   AND t.tgenabled NOT IN ('O','A') LIMIT 1""").fetchone()
    if disabled:
        raise ValueError(f"{role}: reference contains disabled PostgreSQL constraint triggers")
    if schema_fingerprint(target) != TARGET_SCHEMA[role]:
        raise ValueError(f"{role}: PostgreSQL reference schema differs from the supported revision")
    if target.execute("SELECT locked FROM public.databasechangeloglock").fetchall() != [(False,)]:
        raise ValueError(f"{role}: PostgreSQL reference Liquibase lock is held or missing")
    if role == "catalogdb":
        keys = catalog_seed_keys(target)
        fixed_keys = {name: rows for name, rows in keys.items() if name not in CONFIGURED_CATALOG_TABLES}
        if seed_key_fingerprint(fixed_keys) != CATALOG_SEED_KEYS:
            raise ValueError("catalogdb: PostgreSQL reference catalog seed keys differ from a fresh installation")
        return keys
    return {}


def validate_camunda_properties(properties, has_schema):
    missing = CAMUNDA_PROPERTIES - properties.keys()
    if missing:
        raise ValueError("camundabpmn: missing Camunda properties: " + ", ".join(sorted(missing)))
    next_id = properties.get("next.dbid") or ""
    if not re.fullmatch(r"[0-9]{1,19}", next_id) or not 0 < int(next_id) <= 2**63 - 1:
        raise ValueError("camundabpmn: next.dbid must be a positive Camunda allocator value")
    if properties.get("schema.version") != "fox" or not has_schema:
        raise ValueError("camundabpmn: missing or incompatible Camunda 7.24.0 schema marker")


def table_mapping(source, target):
    source_tables = maria_rows(source, """
        SELECT table_name, auto_increment FROM information_schema.tables
        WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'""")
    mapping = {name.lower(): (name, counter) for name, counter in source_tables if name.lower() not in METADATA}
    if len(mapping) + len(METADATA) != len(source_tables):
        raise ValueError("Source table names collide after lowercasing or Liquibase metadata is missing")
    targets = {r[0] for r in target.execute("""
        SELECT table_name FROM information_schema.tables
        WHERE table_schema = 'public' AND table_type = 'BASE TABLE'""")}
    if targets != mapping.keys() | METADATA:
        raise ValueError(f"Source and target tables differ: {sorted(targets ^ (mapping.keys() | METADATA))}")
    return mapping


def source_shape(source, target, table, original):
    source_columns = maria_rows(source, """
        SELECT column_name, data_type, character_maximum_length FROM information_schema.columns WHERE table_schema = DATABASE()
        AND BINARY table_name = %s ORDER BY ordinal_position""", (original,))
    columns = [r[0].lower() for r in source_columns]
    target_columns = {name: (kind, width) for name, kind, width in target.execute("""
        SELECT column_name, udt_name, character_maximum_length FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = %s""", (table,))}
    types = {name: kind for name, (kind, _) in target_columns.items()}
    if len(set(columns)) != len(columns) or set(columns) != types.keys():
        raise ValueError(f"{table}: source and target columns differ: {sorted(set(columns) ^ types.keys())}")
    key = [r[0].lower() for r in maria_rows(source, """
        SELECT column_name FROM information_schema.statistics WHERE table_schema = DATABASE()
        AND BINARY table_name = %s AND index_name = 'PRIMARY' ORDER BY seq_in_index""", (original,))]
    if not key:
        raise ValueError(f"{table}: missing source primary key")
    source_types = {}
    for name, kind, source_width in source_columns:
        col = name.lower()
        target_kind, target_width = target_columns[col]
        if target_kind not in TYPE_MAPPING.get(kind, set()):
            raise ValueError(f"{table}.{col}: unsupported conversion from {kind} to {target_kind}")
        if source_width is not None and target_width is not None and target_width < source_width:
            raise ValueError(f"{table}.{col}: source allows {source_width} characters, target allows {target_width}")
        source_types[col] = kind
    return [r[0] for r in source_columns], columns, types, key, source_types


def convert(value, target_type, source_type=None, app_zone=None):
    if value is None:
        return None
    if target_type == "bool":
        if isinstance(value, bytes):
            value = int.from_bytes(value, "big")
        if value not in (0, 1):
            raise ValueError("expected a single boolean bit")
        return bool(value)
    if target_type in {"timestamp", "timestamptz"}:
        if not isinstance(value, dt.datetime):
            raise ValueError("unsupported timestamp")
        if target_type == "timestamptz" and value.tzinfo is None:
            if source_type != "timestamp":
                raise ValueError("expected a MariaDB TIMESTAMP for a PostgreSQL instant")
            return value.replace(tzinfo=dt.timezone.utc)
        if source_type == "timestamp" and target_type == "timestamp":
            local = value.replace(tzinfo=dt.timezone.utc).astimezone(app_zone)
            if local.replace(fold=0).utcoffset() != local.replace(fold=1).utcoffset():
                raise ValueError("ambiguous application-local timestamp during clock overlap")
            return local.replace(tzinfo=None)
    # Camunda stores its text and text2 variable fields as LONG BLOB on MariaDB.
    if source_type == "longblob" and target_type == "text":
        return value.decode("utf-8", errors="strict")
    return value


def printable(value):
    if isinstance(value, bytes):
        return value.hex()
    if isinstance(value, (dt.date, dt.time)):
        return value.isoformat()
    if isinstance(value, Decimal):
        return str(value)
    return value


def source_batches(source, original, original_columns, key):
    fields = ", ".join(map(mysql_name, original_columns))
    order = ", ".join(map(mysql_name, key))
    query = f"SELECT {fields} FROM {mysql_name(original)} ORDER BY {order}"
    with source.cursor(pymysql.cursors.SSCursor) as cursor:
        cursor.execute(query)
        while rows := cursor.fetchmany(250):
            yield rows


def identifiers(names):
    return sql.SQL(", ").join(map(sql.Identifier, names))


def write_batch(target, name, fields, table, columns, types, source_types, indices, batch, app_zone):
    rows = []
    primary_keys = []
    for raw in batch:
        key = tuple(raw[i] for i in indices)
        try:
            row = tuple(convert(value, types[col], source_types[col], app_zone) for col, value in zip(columns, raw))
            if any(isinstance(value, str) and "\x00" in value for value in row):
                raise ValueError("text contains a zero byte")
        except (ValueError, TypeError) as exc:
            raise ValueError(f"{table}, key {key}: {exc}") from None
        rows.append(row)
        primary_keys.append(key)
    try:
        with target.cursor().copy(sql.SQL("COPY {} ({}) FROM STDIN").format(name, fields)) as copy:
            for row in rows:
                copy.write_row(row)
    except psycopg.Error as exc:
        # PostgreSQL's error context can include the whole payload. Extract only the COPY row number.
        line = re.search(r"(?:^|\n)COPY [^\n]*?, line (\d+)", exc.diag.context or "")
        if line and 0 < int(line[1]) <= len(primary_keys):
            location = f"key {primary_keys[int(line[1]) - 1]}"
        else:
            location = f"batch from key {primary_keys[0]} through {primary_keys[-1]}"
        raise ValueError(f"{table}, {location}: PostgreSQL COPY failed (SQLSTATE {exc.sqlstate or 'unknown'})") from None
    return rows


def copy_and_check_table(source, target, table, original, shape, app_zone):
    original_columns, columns, types, key, source_types = shape
    indices = [columns.index(k) for k in key]
    fields = identifiers(columns)
    name = sql.Identifier("public", table)
    count = 0
    digest = hashlib.sha256()
    for batch in source_batches(source, original, original_columns, key):
        expected = {}
        for row in write_batch(target, name, fields, table, columns, types, source_types, indices, batch, app_zone):
            expected[tuple(row[i] for i in indices)] = row
            digest.update(json_bytes([printable(value) for value in row]) + b"\n")
        # Compare stored typed values by primary key. Ordering and collations differ between servers.
        key_tuple = sql.SQL("({})").format(sql.SQL(", ").join([sql.Placeholder()] * len(key)))
        keys = sql.SQL(", ").join([key_tuple] * len(expected))
        select = sql.SQL("SELECT {} FROM {} WHERE ({}) IN ({})").format(fields, name, identifiers(key), keys)
        params = [part for pk in expected for part in pk]
        for stored in target.execute(select, params):
            stored = tuple(convert(value, types[col]) for col, value in zip(columns, stored))
            pk = tuple(stored[i] for i in indices)
            before = expected.pop(pk, None)
            if before != stored:
                changed = columns if before is None else [
                    name for name, lhs, rhs in zip(columns, before, stored) if lhs != rhs]
                raise ValueError(f"{table}, key {pk}: stored columns differ: {', '.join(changed)}")
        if expected:
            raise ValueError(f"{table}, key {next(iter(expected))}: missing from target")
        count += len(batch)
    actual = target.execute(sql.SQL("SELECT count(*) FROM {}").format(name)).fetchone()[0]
    if actual != count:
        raise ValueError(f"{table}: expected {count} rows, found {actual}")
    return {"rows": count, "sha256": digest.hexdigest()}


def restore_identity(target, table, source_next):
    if source_next is None:
        return
    identity = target.execute("""
        SELECT column_name FROM information_schema.columns WHERE table_schema='public'
        AND table_name=%s AND is_identity='YES'""", (table,)).fetchall()
    if len(identity) != 1:
        raise ValueError(f"{table}: source auto_increment does not match a target identity")
    column = identity[0][0]
    maximum = target.execute(sql.SQL("SELECT max({}) FROM {}").format(
        sql.Identifier(column), sql.Identifier("public", table))).fetchone()[0]
    next_id = max(source_next, (maximum or 0) + 1)
    target.execute("SELECT setval(pg_get_serial_sequence(%s,%s),%s,false)", ("public." + table, column, next_id))


def copy_database(source, target, role, app_zone, mapping, shapes):
    target.execute("SET LOCAL TIME ZONE 'UTC'")
    target.execute("SET LOCAL search_path = pg_catalog, public")
    required_keys = validate_reference(target, role)
    foreign_keys = target.execute("""
        SELECT rel.relname, con.conname FROM pg_constraint con JOIN pg_class rel ON rel.oid=con.conrelid
        WHERE con.connamespace='public'::regnamespace AND con.contype='f' AND NOT con.condeferrable
        ORDER BY rel.relname, con.conname""").fetchall()
    for table, constraint in foreign_keys:
        target.execute(sql.SQL("ALTER TABLE {} ALTER CONSTRAINT {} DEFERRABLE").format(
            sql.Identifier("public", table), sql.Identifier(constraint)))
    target.execute("SET CONSTRAINTS ALL DEFERRED")
    target.execute(sql.SQL("TRUNCATE {}").format(identifiers(sorted(mapping))))
    report = {}
    # These legacy catalog foreign keys have nonunique parents and are implemented as immediate triggers.
    order = sorted(mapping, key=lambda table: (table not in {"model_recipe", "vf_module"}, table))
    for table in order:
        original, next_id = mapping[table]
        report[table] = copy_and_check_table(source, target, table, original, shapes[table], app_zone)
        restore_identity(target, table, next_id)
    target.execute("SET CONSTRAINTS ALL IMMEDIATE")
    for table, constraint in foreign_keys:
        target.execute(sql.SQL("ALTER TABLE {} ALTER CONSTRAINT {} NOT DEFERRABLE").format(
            sql.Identifier("public", table), sql.Identifier(constraint)))
    for table, required in required_keys.items():
        if required:
            # Seed keys are small. Probe only these keys even if an installation has millions of extra rows.
            query = sql.SQL("SELECT 1 FROM {} WHERE ({}) = ({})").format(sql.Identifier("public", table),
                identifiers(shapes[table][3]), sql.SQL(", ").join([sql.Placeholder()] * len(shapes[table][3])))
            for pk in required:
                if not target.execute(query, pk).fetchone():
                    raise ValueError(f"{table}, key {pk}: required fresh-install seed is missing")
    return report


def transfer(config):
    if set(config) != set(HISTORY):
        raise ValueError("Supply connection settings for catalogdb, requestdb and camundabpmn")
    report = {}
    with ExitStack() as stack:
        sources = {}
        admins = {}
        zones = {}
        layouts = {}
        for role, settings in config.items():
            zones[role] = ZoneInfo(settings["application_timezone"])
            sources[role] = stack.enter_context(pymysql.connect(
                read_default_file=settings["source_options"], database=role, charset="utf8mb4"))
            start_snapshot(sources[role], role)
            admin = stack.enter_context(psycopg.connect(settings["admin_dsn"], autocommit=True))
            admins[role] = admin
            if admin.info.server_version // 10000 not in SUPPORTED_MAJORS:
                raise ValueError(f"{role}: expected a supported PostgreSQL target")
            if admin.execute("SELECT 1 FROM pg_database WHERE datname=%s", (settings["target"],)).fetchone():
                raise ValueError(f"{role}: target database already exists; supply a new database name")
            with psycopg.connect(settings["admin_dsn"], dbname=settings["reference"]) as reference:
                validate_reference(reference, role)
                source = sources[role]
                mapping = table_mapping(source, reference)
                shapes = {table: source_shape(source, reference, table, original)
                          for table, (original, _) in mapping.items()}
                layouts[role] = mapping, shapes
        for role, settings in config.items():
            # CREATE DATABASE fails atomically if the name was claimed. Never write to an existing database.
            admins[role].execute(sql.SQL("CREATE DATABASE {} TEMPLATE {}").format(
                sql.Identifier(settings["target"]), sql.Identifier(settings["reference"])))
            with psycopg.connect(settings["admin_dsn"], dbname=settings["target"]) as target:
                mapping, shapes = layouts[role]
                report[role] = copy_database(sources[role], target, role, zones[role], mapping, shapes)
            print(f"{role}: validated {len(report[role])} tables in {settings['target']}", file=sys.stderr)
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("config", type=argparse.FileType("rb"))
    args = parser.parse_args()
    print(json.dumps(transfer(tomllib.load(args.config)), indent=2, sort_keys=True))
