/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom AG Intellectual Property. All rights reserved.
 * ================================================================================
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ============LICENSE_END=========================================================
 */
package org.onap.so.test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import liquibase.integration.spring.SpringLiquibase;
import org.junit.Test;

public class PostgresDatabaseTest {
    @Test
    public void migratesIndependentDatabasesAndClosesOwnedServer() throws Exception {
        DataSource closed;
        try (PostgresDatabase first = PostgresDatabase.start()) {
            try (PostgresDatabase second = PostgresDatabase.start()) {
                closed = second.getDataSource();
                for (DataSource source : new DataSource[] {first.getDataSource(), closed}) {
                    SpringLiquibase migration = new SpringLiquibase();
                    migration.setDataSource(source);
                    migration.setChangeLog("classpath:fixture-changelog.sql");
                    migration.afterPropertiesSet();
                    migration.afterPropertiesSet();
                    assertEquals(16, scalar(source, "SELECT current_setting('server_version_num')::int / 10000"));
                }
                try (Connection connection = closed.getConnection();
                        Statement statement = connection.createStatement()) {
                    statement.executeUpdate("INSERT INTO fixture_row VALUES (1)");
                }
                assertEquals(1, scalar(closed, "SELECT count(*) FROM fixture_row"));
            }
            assertThrows(SQLException.class, closed::getConnection);
            assertEquals(0, scalar(first.getDataSource(), "SELECT count(*) FROM fixture_row"));
        }
    }

    @Test
    public void createsIsolatedNamedDatabasesOnOneServer() throws Exception {
        try (PostgresDatabase server = PostgresDatabase.start()) {
            DataSource catalog = server.createDataSource("catalogdb");
            DataSource requests = server.createDataSource("requestdb");
            try (Connection connection = catalog.getConnection(); Statement statement = connection.createStatement()) {
                statement.executeUpdate("CREATE TABLE catalog_only (id integer)");
            }
            assertEquals(1, scalar(catalog, "SELECT (current_database() = 'catalogdb')::integer"));
            assertEquals(1, scalar(requests,
                    "SELECT (current_database() = 'requestdb' AND to_regclass('catalog_only') IS NULL)::integer"));
        }
    }

    private static int scalar(DataSource source, String sql) throws SQLException {
        try (Connection connection = source.getConnection();
                Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(sql)) {
            result.next();
            return result.getInt(1);
        }
    }
}
