.. SPDX-License-Identifier: CC-BY-4.0

Rehearsing the SO PostgreSQL transfer
=====================================

Use this procedure on disposable, isolated databases to verify the transfer of
CatalogDB, RequestDB and the Camunda engine together. Vanilla OOM gating can
exercise a fresh installation. A migration rehearsal also needs representative
data: add a site-specific recipe, an archived Unicode request, and a live
workflow with a timer, callback and binary variable. Keep external callbacks
and outbound actions under test control.

Prepare the reference databases
-------------------------------

Bring the MariaDB source to the SO master schema at commit
``3f5af9f71d8fc``. Capture the inventory in
``tools/postgresql-migration/README.md``. The transfer checks the logical
paths, authors, IDs and checksums for all three source Liquibase histories.
Review any schema or seed drift before proceeding.

On PostgreSQL 16 or 17 with ICU, use the matching SO artifacts to run each owner's
``db/changelog/db.changelog-postgresql.xml`` against a separate empty reference
database. Run Liquibase with the cloud configuration for this installation.
Use a migration account that owns these databases and can create databases.
Stop the reference applications, Liquibase connections and job executors.
The transfer needs an idle template for each new database. It checks the
complete ordered target Liquibase history and a fingerprint of the public
schema against clean references created on PostgreSQL 16.16 and 17.11.
The fingerprint covers columns, keys, indexes, views, trigger definitions
and functions, identities, sequences and collations. The transfer also checks
the fixed catalog seed keys against a clean baseline. It separately requires all
cloud identity, site and manager keys configured in the reference to exist on
the source. Use a dedicated reference
database per owner. Compare any mismatch against a newly migrated reference
before retrying.

Fence writers on all three MariaDB databases together, including the API
handler, SDC, other SO adapters, Camunda job acquisition, archiving and
callback consumers. Drain open transactions and record queued work. Use
the same quiesced snapshot for all three sources. Independent read-only
transactions alone cannot establish a common snapshot on multiple servers.

Run the transfer
----------------

Use Python 3.11 or newer. Create a virtual environment and install
``tools/postgresql-migration/requirements.txt``. Supply a MariaDB client
option file with a read-only account per source. Configure PostgreSQL
authentication and connection options in libpq service and password files.
Each ``admin_dsn`` must connect to a maintenance database distinct from the
reference database. Set ``application_timezone`` to the time zone used by
the source and destination SO JVMs. The utility reads MariaDB instants in UTC
and preserves their application-local value where Camunda uses a PostgreSQL
timestamp without time zone. If two instants would have the same local time
during a daylight-saving overlap, the transfer rejects the value with its table
and primary key. A change to the application time zone affects the interpretation
of all wall-clock fields. Use equivalent UTC source and target JVM configurations
when testing UTC operation.

Example transfer configuration (TOML)::

    [catalogdb]
    source_options = "/run/secrets/mariadb-client.cnf"
    admin_dsn = "service=so_migration dbname=template1"
    reference = "catalogdb_reference"
    target = "catalogdb"
    application_timezone = "UTC"

    [requestdb]
    source_options = "/run/secrets/mariadb-client.cnf"
    admin_dsn = "service=so_migration dbname=template1"
    reference = "requestdb_reference"
    target = "requestdb"
    application_timezone = "UTC"

    [camundabpmn]
    source_options = "/run/secrets/mariadb-client.cnf"
    admin_dsn = "service=so_migration dbname=template1"
    reference = "camundabpmn_reference"
    target = "camundabpmn"
    application_timezone = "UTC"

To run the transfer regression tests, point ``SO_TRANSFER_TEST_CATALOG_DSN``
and ``SO_TRANSFER_TEST_REFERENCE_DSN`` at disposable, migrated CatalogDB and
Camunda reference databases respectively. The test account must be able to
clone the Camunda database. Run from the SO checkout::

    python -m unittest discover -s tools/postgresql-migration

Run the transfer from the same checkout::

    python tools/postgresql-migration/transfer.py transfer.toml > reconciliation.json

All target names must be unused. The utility creates each database by cloning
its freshly migrated reference. Inside the new database it retains Liquibase
metadata, loads the source rows with explicit column lists and preserves the
source's Camunda bootstrap properties and schema log. It rejects a missing
required engine property, an invalid allocator or a missing 7.24.0 schema marker.
It compares typed rows by primary key, checks counts, enforces foreign keys and checks required
catalog seed keys. Each table has a source count and digest in the final
report. The historical manual SQL file ``Migrate_Distrobution_Status.sql``
is outside the release changelog. Every service's existing
``overall_distribution_status``, including a missing value, transfers with the
catalog row. The transfer does not recalculate application state from watchdog
records. Identities use the source's next value or one beyond the imported
maximum, whichever is greater.

Preflight compares the source and target character-column widths before creating
any target. SO's runtime, history and decision tables use PostgreSQL
``text`` for Camunda's ``text_`` and ``text2_`` variables. The transfer
decodes these source values as UTF-8 and copies binary fields unchanged.

The target databases commit independently. A failure can leave earlier
databases populated. A failed database can retain sequence changes from
``setval`` even after the table loads roll back. Treat all three names from the
failed run as unusable and keep the entire set offline. Use three fresh names
to repeat a rehearsal and retain the failure output for diagnosis.

Verify before releasing writers
-------------------------------

Check the archived and active request totals, a site recipe, model selection,
the original process ID, its dispatch and pending work. Confirm that a new
generated ID follows the source high-water mark and that the application
role can read and write the intended databases and use their sequences.
Re-run Liquibase to check the baseline survives a restart.

In the isolated rehearsal, correlate the original callback and run the
pending timer. Verify the original process completes once, history and
variables remain readable, and a new request receives a new process ID.
Time the transfer, validation and application restart separately. Validate
the rendered OOM overrides for every service sharing a database and run the
vanilla gating flows on the candidate images.

Rehearse both failure paths. Before target writers start, a failed comparison
permits restoring the fenced source configuration and replaying queued work
once. After any target writes or external dispatches, fence both sides and
reconcile changes and side effects before failback. Keep the source and a
tested PostgreSQL backup until recovery is verified.

Rehearsal results
-----------------

A disposable MariaDB 10.11.5 installation and PostgreSQL 16.16 and 17.11
targets were tested with Camunda 7.24.0. The catalog matched all 1,058
release seed rows before adding one site recipe. The test also included
a large archived Unicode request and a waiting process with a callback,
a timer, a binary variable and a CLL dispatch. One string variable contained
6,160 Unicode code points (9,940 UTF-8 bytes).

=================  ======  =============
Database           Tables  Imported rows
=================  ======  =============
CatalogDB              72          1,059
RequestDB              15              2
Camunda                51             78
=================  ======  =============

The 138 table reports matched on both targets. Copy and reconciliation took
18.14 seconds on the PostgreSQL 16 fixture and 12.71 seconds on the PostgreSQL
17 fixture. These are local measurements with 1,139 rows. Backup, restore,
application startup and operator work are additional to the measured copy.

The imported Camunda engine completed the original process once and allocated
a new process ID. A PostgreSQL dump restored into three new databases matched
the imported tables and sequences. In the pre-write rollback exercise, a
changed reference checksum prevented creation of all three PostgreSQL targets.
A restored MariaDB copy completed the queued callback and timer once and
allocated the next process. The original source remained available throughout.
