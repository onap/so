/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 - 2018 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.adapters.msoopenstackadapters;

import java.io.IOException;
import javax.sql.DataSource;
import org.onap.so.test.PostgresDatabase;
import org.springframework.boot.autoconfigure.liquibase.LiquibaseDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile({"test"})
public class EmbeddedPostgresConfig {
    @Bean(destroyMethod = "close")
    PostgresDatabase postgresDatabase() throws IOException {
        return PostgresDatabase.start();
    }

    @LiquibaseDataSource
    @Bean
    DataSource dataSource(PostgresDatabase postgresDatabase) {
        return postgresDatabase.getDataSource();
    }
}
