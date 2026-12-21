# Inventory an SO MariaDB installation

Run this from the SO checkout on a restored copy of the installation. Use the same SO revision to initialize an empty MariaDB reference and collect a second inventory there. Record the SO image tags and exact release commit with each capture. Pause schema changes while collecting the reports.

```sh
for database in catalogdb requestdb camundabpmn; do
    mariadb --defaults-extra-file="$MARIADB_CLIENT_CONFIG" --batch --database="$database" \
        < tools/postgresql-migration/mariadb-inventory.sql > "$database.inventory.tsv" || exit 1
done
```

`MARIADB_CLIENT_CONFIG` points to a MariaDB client option file for the source. Use an account that can read the Liquibase history and see the definitions of all objects, including views, triggers, routines and events. An account with limited metadata visibility can produce an incomplete inventory. Keep the output with the installation records because site-defined SQL can contain configuration values.

Compare the ordered schema sections and Liquibase checksums with the empty reference. Investigate missing migrations, custom tables and views, changed collations and foreign keys into other databases before choosing the transfer mapping. Review timestamp defaults and automatic updates in the column report. The last section records the next generated IDs and approximate table sizes. Use exact counts and data reconciliation during the offline transfer.
