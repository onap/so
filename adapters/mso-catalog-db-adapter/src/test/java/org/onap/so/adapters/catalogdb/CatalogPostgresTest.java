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

package org.onap.so.adapters.catalogdb;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import java.sql.Connection;
import java.sql.Statement;
import javax.sql.DataSource;
import liquibase.integration.spring.SpringLiquibase;
import org.junit.Test;
import org.onap.so.test.PostgresDatabase;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.onap.so.db.catalog.data.repository.ServiceRepository;
import org.onap.so.db.catalog.data.repository.WorkflowRepository;
import org.onap.so.db.catalog.data.repository.RainyDayHandlerStatusRepository;
import org.onap.so.db.catalog.beans.Service;
import org.onap.so.db.catalog.data.repository.AllottedResourceCustomizationRepository;
import org.onap.so.db.catalog.data.repository.NetworkResourceRepository;
import org.onap.so.db.catalog.data.repository.PnfCustomizationRepository;
import org.onap.so.db.catalog.data.repository.VFModuleRepository;
import org.onap.so.db.catalog.data.repository.VnfCustomizationRepository;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CatalogPostgresTest {

    @Test
    public void installsEffectiveCatalogAndPreservesSiteDataOnRestart() throws Exception {
        try (PostgresDatabase db = PostgresDatabase.start();
                Connection writer = db.getDataSource().getConnection();
                Statement statement = writer.createStatement()) {
            // The transaction predates schema installation, as a long-running SO transaction can.
            writer.setAutoCommit(false);
            statement.execute("select transaction_timestamp()");
            DataSource source = db.getDataSource();
            SpringLiquibase migration = new SpringLiquibase();
            migration.setDataSource(source);
            migration.setChangeLog("classpath:db/changelog/db.changelog-postgresql.xml");
            migration.afterPropertiesSet();

            JdbcTemplate sql = new JdbcTemplate(source);
            assertEquals(72, count(sql, "select count(*) from information_schema.tables where table_schema = 'public' "
                    + "and table_name not in ('databasechangelog','databasechangeloglock')"));
            assertEquals(250, count(sql, "select count(*) from orchestration_flow_reference"));
            assertEquals(352, count(sql, "select count(*) from orchestration_status_state_transition_directive"));
            assertEquals(29, count(sql, "select count(*) from service_recipe"));
            int id = count(sql, "insert into model_recipe (model_id, action) values (22, 'site action') returning id");
            sql.update("insert into model_recipe (model_id, action) values (22, 'another action')");
            sql.update("insert into model(recipe) values (22)");
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                    () -> sql.update("insert into model(recipe) values (99999)"));
            sql.update("delete from model_recipe where id = ?", id);
            assertEquals(0, count(sql, "select count(*) from model where recipe = 22"));

            sql.update("update service_recipe set description = 'Operator override' where id = "
                    + "(select min(id) from service_recipe)");
            migration.afterPropertiesSet();
            assertEquals(554, count(sql, "insert into service_recipe (action, orchestration_uri, service_model_uuid) "
                    + "select 'site-only', '/site/workflow', min(model_uuid) from service returning id"));
            assertStatementTime(statement, "insert into processing_flags(flag,value,endpoint,description) "
                    + "values ('clock','on','local','test') returning creation_timestamp");
            assertStatementTime(statement,
                    "update processing_flags set value='off' where flag='clock' returning update_timestamp");
            writer.rollback();
            exerciseRepositories(source, sql);
            assertEquals(1, count(sql, "select count(*) from service_recipe where description = 'operator override'"));
        }
    }

    private void assertStatementTime(Statement statement, String writeReturningTimestamp) throws Exception {
        String query = "with written(ts) as (" + writeReturningTimestamp
                + ") select ts = date_trunc('second', statement_timestamp()) from written";
        try (var result = statement.executeQuery(query)) {
            assertTrue(result.next());
            assertTrue("MariaDB stamps the statement's whole second", result.getBoolean(1));
        }
    }

    private void exerciseRepositories(DataSource source, JdbcTemplate sql) {
        LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(source);
        factory.setPackagesToScan("org.onap.so.db.catalog.beans");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.afterPropertiesSet();
        try (var em = factory.getObject().createEntityManager()) {
            var repositories = new JpaRepositoryFactory(em);
            var services = repositories.getRepository(ServiceRepository.class);
            for (String version : new String[] {"1.9", "1", "1.0", "1.10", "invalid", "256"}) {
                sql.update("insert into service(model_uuid,model_name,model_invariant_uuid,model_version) "
                        + "values (?, 'Phone', 'invariant', ?)", "id-" + version, version);
            }
            Service latest = services.findFirstByModelNameOrderByModelVersionDesc("PHONE");
            assertEquals("id-1.10", latest.getModelUUID());
            assertEquals("id-1.9",
                    services.findByModelInvariantUUIDOrderByModelVersionDesc("invariant").get(1).getModelUUID());
            var versions = services.findByModelInvariantUUIDOrderByModelVersionDesc("invariant");
            assertEquals("1", versions.get(2).getModelVersion());
            assertEquals("1.0", versions.get(3).getModelVersion());
            assertEquals("256", versions.get(4).getModelVersion());
            assertEquals("invalid", versions.get(5).getModelVersion());
            assertEquals(16777728, count(sql, "select catalog_version_key('1..2')"));
            assertEquals(16909060, count(sql, "select catalog_version_key('1.2.3.4.ignored')"));
            assertNull(sql.queryForObject("select catalog_version_key('1.2.3.')", Long.class));
            var rainyDay = repositories.getRepository(RainyDayHandlerStatusRepository.class);
            assertEquals("Rollback",
                    rainyDay.findRainyDayHandler("ActivateNetworkBB", "", "", "", "", "example", "").getPolicy());
            sql.update(
                    "insert into rainy_day_handler_macro(flow_name,service_type,vnf_type,error_code,work_step,policy,reg_ex_error_message,service_role) "
                            + "values ('ActivateNetworkBB','*','*','*','*','Retry','^Example [0-9]+$','*')");
            assertEquals("Retry",
                    rainyDay.findRainyDayHandler("ActivateNetworkBB", "", "", "", "", "example 42", "").getPolicy());
            var workflows = repositories.getRepository(WorkflowRepository.class);
            String large = "Unicode: λ".repeat(20_000);
            int workflowId = count(sql, "select min(id) from workflow");
            sql.update("update workflow set body = ? where id = ?", large, workflowId);
            assertEquals(large, workflows.findById(workflowId).orElseThrow().getBody());
            sql.update("insert into vnf_resource (model_uuid,model_version) values ('a-vnf','1')");
            sql.update("insert into vnf_resource_to_workflow (vnf_resource_model_uuid,workflow_id) values ('a-vnf',?)",
                    workflowId);
            assertEquals(large, workflows.findWorkflowByVnfModelUUID("a-vnf").get(0).getBody());
            assertEquals(0, workflows.findWorkflowByPnfModelUUID("absent-pnf").size());
            assertTrue(repositories.getRepository(PnfCustomizationRepository.class)
                    .findPnfResourceCustomizationByModelUuid("absent-service").isEmpty());
            assertTrue(repositories.getRepository(AllottedResourceCustomizationRepository.class)
                    .queryByProvidingServiceModelUUID("absent-service").isEmpty());
            var vnfs = repositories.getRepository(VnfCustomizationRepository.class);
            assertTrue(vnfs.findVnfResourceCustomizationByModelUuid("absent-service").isEmpty());
            assertNull(vnfs.findByModelInstanceNameAndVnfResources("absent-instance", "a-vnf"));
            sql.update("insert into vf_module(model_uuid,model_name,model_version,is_base,vnf_resource_model_uuid) "
                    + "values ('vf','vf model','1.10',true,'a-vnf')");
            assertEquals("vf", repositories.getRepository(VFModuleRepository.class)
                    .findFirstByModelNameOrderByModelVersionDesc("VF MODEL").getModelUUID());
            sql.update("insert into network_resource(model_uuid,model_name) values ('net-null','Network')");
            sql.update(
                    "insert into network_resource(model_uuid,model_name,model_version) values ('net','Network','1')");
            assertEquals("net", repositories.getRepository(NetworkResourceRepository.class)
                    .findFirstByModelNameOrderByModelVersionDesc("Network").getModelUUID());
            sql.update("insert into heat_files(artifact_uuid,name,version,body) values ('file','File','1','body')");
            sql.update("insert into vf_module_to_heat_files values ('vf','file')");
            sql.update("update vf_module set model_uuid='next-vf' where model_uuid='vf'");
            assertEquals(1,
                    count(sql, "select count(*) from vf_module_to_heat_files where vf_module_model_uuid='next-vf'"));
            sql.update("delete from vf_module where model_uuid='next-vf'");
            assertEquals(0, count(sql, "select count(*) from vf_module_to_heat_files"));
        } finally {
            factory.destroy();
        }
    }

    private int count(JdbcTemplate sql, String query) {
        return sql.queryForObject(query, Integer.class);
    }
}
