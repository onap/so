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

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.function.IntSupplier;
import javax.sql.DataSource;

/** A test-owned PostgreSQL cluster with a temporary data directory and an ephemeral port. */
public final class PostgresDatabase implements Closeable {
    private static final int MAX_START_ATTEMPTS = 3;

    private final EmbeddedPostgres server;

    private PostgresDatabase(EmbeddedPostgres server) {
        this.server = server;
    }

    public static PostgresDatabase start() throws IOException {
        return start(() -> 0);
    }

    static PostgresDatabase start(IntSupplier port) throws IOException {
        for (int attempt = 0; attempt < MAX_START_ATTEMPTS; attempt++) {
            Path dataDirectory = Files.createTempDirectory("epg").toRealPath();
            EmbeddedPostgres candidate = EmbeddedPostgres.builder().setDataDirectory(dataDirectory)
                    .setPort(port.getAsInt()).setServerConfig("listen_addresses", "127.0.0.1")
                    .setServerConfig("timezone", "UTC").setLocaleConfig("encoding", "UTF8").start();
            // Zonky releases the selected port before PostgreSQL binds. Its readiness probe can reach another fixture.
            boolean ownsCluster = false;
            try {
                ownsCluster = usesDataDirectory(candidate, dataDirectory);
                if (ownsCluster) {
                    return new PostgresDatabase(candidate);
                }
            } finally {
                if (!ownsCluster) {
                    candidate.close();
                }
            }
        }
        throw new IOException(
                "Could not start an isolated PostgreSQL cluster after " + MAX_START_ATTEMPTS + " attempts");
    }

    private static boolean usesDataDirectory(EmbeddedPostgres candidate, Path dataDirectory) throws IOException {
        try (Connection connection = candidate.getPostgresDatabase().getConnection();
                Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("SHOW data_directory")) {
            return result.next() && dataDirectory.equals(Path.of(result.getString(1)));
        } catch (SQLException e) {
            throw new IOException("Could not verify the PostgreSQL data directory " + dataDirectory, e);
        }
    }

    public DataSource getDataSource() {
        return server.getPostgresDatabase();
    }

    @Override
    public void close() throws IOException {
        server.close();
    }
}
