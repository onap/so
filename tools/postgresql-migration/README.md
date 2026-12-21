# Inventory an SO MariaDB installation

Run this from the SO checkout on a restored copy of the installation. Use the same SO revision to initialize an empty MariaDB reference through Liquibase and collect a second inventory there. If you create the reference outside OOM, set the `catalogdb` default character set to `latin1` before running Liquibase. The catalog migrations create foreign keys between explicitly declared `latin1` columns and columns that inherit the database default. Record the SO image tags and exact release commit with each capture. Pause schema changes while collecting the reports.

```sh
capture_inventory() (
    client_config=$1
    report_dir=$2
    mkdir -- "$report_dir" || exit 1
    for database in catalogdb requestdb camundabpmn; do
        report="$report_dir/$database.inventory.tsv"
        mariadb --defaults-file="$client_config" --skip-force --batch --database="$database" \
            < tools/postgresql-migration/mariadb-inventory.sql > "$report.partial" || exit 1
        mv -- "$report.partial" "$report" || exit 1
    done
)

capture_inventory "$MARIADB_SOURCE_CONFIG" source-inventory &&
    capture_inventory "$MARIADB_REFERENCE_CONFIG" reference-inventory
```

Set `MARIADB_SOURCE_CONFIG` and `MARIADB_REFERENCE_CONFIG` to MariaDB client option files for the restored source and the empty reference. Use a new output directory for each capture. Use an account that can read the Liquibase history and see the definitions of all objects, including views, triggers, routines and events. An account with limited metadata visibility can produce an incomplete inventory. Keep the output with the installation records because site-defined SQL can contain configuration values.

Compare the ordered schema sections and Liquibase checksums with the empty reference. Investigate missing migrations, custom tables and views, changed collations and foreign keys into other databases before choosing the transfer mapping. Review timestamp defaults and automatic updates in the column report. The last section records the next generated IDs and approximate table sizes. Use exact counts and data reconciliation during the offline transfer.
