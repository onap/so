# SPDX-License-Identifier: Apache-2.0
import datetime as dt
import os
import unittest
import uuid
from unittest.mock import Mock, patch
from zoneinfo import ZoneInfo

import psycopg
from psycopg import sql

from transfer import CAMUNDA_PROPERTIES, convert, identifiers, source_shape, validate_camunda_properties, validate_reference, write_batch


class TransferValueTest(unittest.TestCase):
    def test_decodes_camunda_text_but_preserves_binary_variables(self):
        text = "Grüße 東京" * 1500
        self.assertEqual(text, convert(text.encode("utf-8"), "text", "longblob"))
        self.assertEqual(b"\x00\xff", convert(b"\x00\xff", "bytea", "longblob"))
        with self.assertRaises(UnicodeDecodeError):
            convert(b"\xff", "text", "longblob")

    def test_preserves_instants_and_local_datetimes(self):
        utc_read = dt.datetime(2026, 7, 1, 23, 45)
        zone = ZoneInfo("Europe/Berlin")
        self.assertEqual(dt.datetime(2026, 7, 2, 1, 45), convert(utc_read, "timestamp", "timestamp", zone))
        self.assertEqual(utc_read.replace(tzinfo=dt.timezone.utc), convert(utc_read, "timestamptz", "timestamp", zone))
        self.assertEqual(utc_read, convert(utc_read, "timestamp", "datetime", zone))
        with self.assertRaises(ValueError):
            convert("0000-00-00 00:00:00", "timestamp", "datetime", zone)

    def test_only_accepts_single_bit_values_for_boolean_flags(self):
        self.assertIsNone(convert(None, "bool", "bit"))
        self.assertIs(False, convert(b"\x00", "bool", "bit"))
        self.assertIs(True, convert(1, "bool", "tinyint"))
        with self.assertRaises(ValueError):
            convert(2, "bool", "tinyint")

    def test_rejects_both_instants_in_a_clock_overlap(self):
        zone = ZoneInfo("Europe/Berlin")
        for utc_hour in (0, 1):
            with self.subTest(utc_hour=utc_hour):
                with self.assertRaisesRegex(ValueError, "ambiguous"):
                    convert(dt.datetime(2026, 10, 25, utc_hour, 30), "timestamp", "timestamp", zone)

    def test_camunda_allocator_and_lock_properties_are_required(self):
        valid = dict.fromkeys(CAMUNDA_PROPERTIES, "0")
        valid.update({"schema.version": "fox", "next.dbid": "101"})
        validate_camunda_properties(valid, True)
        for props, has_schema in (({**valid, "next.dbid": "0"}, True),
                ({**valid, "next.dbid": "1.5"}, True),
                ({k: v for k, v in valid.items() if k != "deployment.lock"}, True), (valid, False)):
            with self.subTest(props=props, has_schema=has_schema), self.assertRaises(ValueError):
                validate_camunda_properties(props, has_schema)


class TransferSchemaTest(unittest.TestCase):
    def test_rejects_narrowed_serializer_column_before_copy(self):
        target = Mock()
        target.execute.return_value = [("var_type_", "varchar", 64)]
        with patch("transfer.maria_rows", side_effect=[[("VAR_TYPE_", "varchar", 255)], [("VAR_TYPE_",)]]):
            diagnostic = r"act_hi_detail\.var_type_: source allows 255 characters, target allows 64"
            with self.assertRaisesRegex(ValueError, diagnostic):
                source_shape(None, target, "act_hi_detail", "ACT_HI_DETAIL")


@unittest.skipUnless(os.environ.get("SO_TRANSFER_TEST_REFERENCE_DSN"), "requires an idle Camunda reference")
class ReferenceDatabaseTest(unittest.TestCase):
    """Run the failure checks only on a private clone of the supplied Camunda template."""

    @classmethod
    def setUpClass(cls):
        cls.dsn = os.environ["SO_TRANSFER_TEST_REFERENCE_DSN"]
        with psycopg.connect(cls.dsn) as template:
            original_name = template.info.dbname
        cls.name = "so_test_" + uuid.uuid4().hex
        admin = psycopg.connect(cls.dsn, dbname="template1", autocommit=True)
        cls.addClassCleanup(admin.close)
        admin.execute(sql.SQL("CREATE DATABASE {} TEMPLATE {}").format(sql.Identifier(cls.name), sql.Identifier(original_name)))
        cls.addClassCleanup(admin.execute, sql.SQL("DROP DATABASE {}").format(sql.Identifier(cls.name)))

    def test_changed_history_or_view_is_rejected(self):
        with psycopg.connect(self.dsn, dbname=self.name) as target:
            validate_reference(target, "camundabpmn")
            with target.transaction(force_rollback=True):
                target.execute("UPDATE databasechangelog SET md5sum = NULL WHERE id = '7.24.0-tag'")
                with self.assertRaisesRegex(ValueError, "Liquibase history"):
                    validate_reference(target, "camundabpmn")
            target.execute("CREATE VIEW public.unregistered_view AS SELECT 1")
            with self.assertRaisesRegex(ValueError, "reference schema"):
                validate_reference(target, "camundabpmn")
            target.rollback()

    def test_copy_requires_active_foreign_key_triggers(self):
        with psycopg.connect(self.dsn, dbname=self.name) as target:
            target.execute("ALTER TABLE public.act_ge_bytearray DISABLE TRIGGER ALL")
            with self.assertRaisesRegex(ValueError, "disabled PostgreSQL constraint triggers"):
                validate_reference(target, "camundabpmn")
            target.rollback()

    def test_copy_error_reports_key_and_suppresses_row_data(self):
        with psycopg.connect(self.dsn, dbname=self.name) as target:
            target.execute("CREATE TEMP TABLE copy_test (id int PRIMARY KEY, body varchar(2))")
            columns = ["id", "body"]
            with self.assertRaisesRegex(ValueError, r"copy_test, key \(8,\): PostgreSQL COPY failed \(SQLSTATE 22001\)") as caught:
                write_batch(target, sql.Identifier("copy_test"), identifiers(columns), "copy_test", columns,
                            {"id": "int4", "body": "varchar"}, {"id": "int", "body": "varchar"}, [0],
                            [(7, "ok"), (8, "private payload")], ZoneInfo("UTC"))
            self.assertNotIn("private payload", str(caught.exception))
            self.assertTrue(caught.exception.__suppress_context__)
            target.rollback()


@unittest.skipUnless(os.environ.get("SO_TRANSFER_TEST_CATALOG_DSN"), "requires a disposable catalog reference")
class CatalogSeedTest(unittest.TestCase):
    def test_missing_seed_is_rejected_even_with_intact_liquibase_history(self):
        with psycopg.connect(os.environ["SO_TRANSFER_TEST_CATALOG_DSN"]) as target:
            validate_reference(target, "catalogdb")
            target.execute("DELETE FROM public.service_recipe WHERE id = (SELECT min(id) FROM public.service_recipe)")
            with self.assertRaisesRegex(ValueError, "catalog seed keys"):
                validate_reference(target, "catalogdb")
            target.rollback()
