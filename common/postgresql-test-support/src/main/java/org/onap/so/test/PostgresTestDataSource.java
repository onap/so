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

import java.io.IOException;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.liquibase.LiquibaseDataSource;
import org.springframework.context.annotation.Bean;

/** Import into a test context that owns one database for JDBC, JPA and Liquibase. */
public class PostgresTestDataSource {
    @Bean(destroyMethod = "close")
    public PostgresDatabase postgresDatabase() throws IOException {
        return PostgresDatabase.start();
    }

    @Bean
    @LiquibaseDataSource
    public DataSource dataSource(PostgresDatabase database) {
        return database.getDataSource();
    }
}
