/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom AG. All rights reserved.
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
package org.onap.so;

import ch.vorburger.exec.ManagedProcess;
import ch.vorburger.exec.ManagedProcessBuilder;
import ch.vorburger.exec.ManagedProcessException;
import ch.vorburger.mariadb4j.DB;
import ch.vorburger.mariadb4j.DBConfiguration;
import ch.vorburger.mariadb4j.DBConfigurationBuilder;
import ch.vorburger.mariadb4j.springframework.MariaDB4jSpringService;
import jakarta.annotation.PreDestroy;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.Files;
import java.nio.file.FileVisitResult;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import org.apache.commons.lang3.SystemUtils;

public class SpringOwnedMariaDbService extends MariaDB4jSpringService {
    private Path ownedDirectory;

    @Override
    public synchronized void start() {
        if (isRunning()) {
            return;
        }
        try {
            Path parent = Paths.get("target", "groovy-migration-mariadb").toAbsolutePath().normalize();
            Files.createDirectories(parent);
            ownedDirectory = Files.createTempDirectory(parent, "database-");
            DBConfigurationBuilder configuration = getConfiguration();
            configuration.setDataDir(ownedDirectory.resolve("data").toString());
            configuration.setTmpDir(ownedDirectory.resolve("tmp").toString());
            // cleanupOnExit is disabled below, so a base dir under java.io.tmpdir would never be removed.
            if (configuration.getBaseDir().startsWith(SystemUtils.JAVA_IO_TMPDIR)) {
                configuration.setBaseDir(parent.resolve("base").toString());
            }
            if (configuration.isWindows()) {
                configuration.addArg("--gssapi=OFF");
            }
            db = createDatabase(configuration.build());
            db.start();
        } catch (Exception failure) {
            try {
                preDestroy();
            } catch (Exception cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw new IllegalStateException("Unable to start the Spring-owned test database", failure);
        }
    }

    protected DB createDatabase(DBConfiguration configuration) throws ManagedProcessException {
        SpringOwnedDatabase database = new SpringOwnedDatabase(configuration);
        database.prepare();
        return database;
    }

    @Override
    public void stop() {
        // Spring stops Lifecycle beans before destroying Camunda and its datasource.
        // Keep MariaDB available until dependent beans have been destroyed.
    }

    @PreDestroy
    @Override
    public synchronized void preDestroy() {
        super.stop();
        if (ownedDirectory == null) {
            return;
        }
        try {
            Files.walkFileTree(ownedDirectory, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path directory, IOException failure) throws IOException {
                    if (failure != null) {
                        throw failure;
                    }
                    Files.delete(directory);
                    return FileVisitResult.CONTINUE;
                }
            });
            ownedDirectory = null;
        } catch (IOException failure) {
            throw new IllegalStateException("Unable to remove the test database directory " + ownedDirectory, failure);
        }
    }

    static class SpringOwnedDatabase extends DB {
        SpringOwnedDatabase(DBConfiguration configuration) {
            super(configuration);
        }

        void prepare() throws ManagedProcessException {
            prepareDirectories();
            unpackEmbeddedDb();
            install();
        }

        @Override
        protected ManagedProcess createDBInstallProcess() throws ManagedProcessException, IOException {
            if (!configuration.isWindows()) {
                return super.createDBInstallProcess();
            }
            // MariaDB4j does not forward server arguments to the Windows bootstrap.
            // Its default GSSAPI initialization can wait on an unavailable domain controller.
            Path template = Paths.get(configuration.getDataDir()).getParent().resolve("bootstrap.ini");
            Files.write(template, "[mysqld]\ngssapi=OFF\n".getBytes(StandardCharsets.UTF_8));
            ManagedProcessBuilder installer =
                    new ManagedProcessBuilder(configuration.getExecutable(DBConfiguration.Executable.InstallDB));
            installer.setOutputStreamLogDispatcher(getOutputStreamLogDispatcher("mysql_install_db"));
            installer.getEnvironment().put(configuration.getOSLibraryEnvironmentVarName(), configuration.getLibDir());
            installer.setWorkingDirectory(new File(configuration.getBaseDir()));
            installer.addFileArgument("--datadir", new File(configuration.getDataDir()).getCanonicalFile());
            installer.addFileArgument("--config", template.toFile());
            return installer.build();
        }

        @Override
        protected void cleanupOnExit() {
            // An independent JVM hook can stop MariaDB before Spring closes Camunda.
        }
    }
}
