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
import java.sql.SQLException;
import java.util.List;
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
        try (PostgresDatabase db = PostgresDatabase.start()) {
            DataSource source = db.getDataSource();
            SpringLiquibase migration = catalogMigration(source);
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
            exerciseRepositories(source, sql);
            assertEquals(1, count(sql, "select count(*) from service_recipe where description = 'operator override'"));
        }
    }

    @Test
    public void parentChangesWithAStaleSnapshotMustRetry() throws Exception {
        try (PostgresDatabase db = PostgresDatabase.start()) {
            DataSource source = db.getDataSource();
            catalogMigration(source).afterPropertiesSet();
            JdbcTemplate sql = new JdbcTemplate(source);
            sql.execute("create role catalog_runtime");
            sql.execute(
                    "grant select, insert, update, delete, truncate on all tables in schema public to catalog_runtime");
            sql.execute("grant usage on all sequences in schema public to catalog_runtime");

            sql.update("insert into model_recipe (model_id, action) values (501, 'first'), (501, 'second')");
            assertStaleParentChangesFail(source,
                    List.of("delete from model_recipe where model_id = 501 and action = 'first'",
                            "update model_recipe set model_id = 502 where model_id = 501 and action = 'first'",
                            "truncate model_recipe"),
                    "insert into model (recipe) values (501)", "delete from model where recipe = 501");

            sql.update("insert into vnf_resource (model_uuid, model_version) values ('race-vnf', '1')");
            sql.update("insert into vnf_resource (model_uuid, model_version) values ('other-vnf', '1')");
            sql.update(
                    "insert into vf_module (model_uuid, model_name, model_version, is_base, vnf_resource_model_uuid) "
                            + "values ('race-vf', 'VF', '1', true, 'race-vnf'), ('race-vf', 'VF', '1', true, 'other-vnf')");
            sql.update(
                    "insert into heat_files (artifact_uuid, name, version, body) values ('race-file', 'File', '1', '')");
            int customization = count(sql, "insert into vnf_resource_customization "
                    + "(model_customization_uuid, model_instance_name, vnf_resource_model_uuid, service_model_uuid) "
                    + "select 'race-vnf-customization', 'VNF', 'race-vnf', min(model_uuid) from service returning id");
            List<String> vfParentChanges = List.of(
                    "delete from vf_module where model_uuid = 'race-vf' and vnf_resource_model_uuid = 'race-vnf'",
                    "update vf_module set model_uuid = 'renamed-vf' where model_uuid = 'race-vf' "
                            + "and vnf_resource_model_uuid = 'race-vnf'",
                    "truncate vf_module");
            assertStaleParentChangesFail(source, vfParentChanges,
                    "insert into vf_module_to_heat_files values ('race-vf', 'race-file')",
                    "delete from vf_module_to_heat_files where vf_module_model_uuid = 'race-vf'");
            assertStaleParentChangesFail(source, vfParentChanges,
                    "insert into vf_module_customization "
                            + "(model_customization_uuid, vf_module_model_uuid, vnf_resource_customization_id) "
                            + "values ('race-vf-customization', 'race-vf', " + customization + ")",
                    "delete from vf_module_customization where model_customization_uuid = 'race-vf-customization'");

            sql.update("insert into model (recipe) values (501)");
            sql.update("insert into vf_module_to_heat_files values ('race-vf', 'race-file')");
            sql.execute("truncate model_recipe, model, vf_module, vf_module_to_heat_files");
            assertEquals(0, count(sql, "select count(*) from model"));
            assertEquals(0, count(sql, "select count(*) from vf_module_to_heat_files"));
        }
    }

    private void assertStaleParentChangesFail(DataSource source, List<String> parentChanges, String childWrite,
            String childCleanup) throws SQLException {
        try (Connection parent = source.getConnection();
                Connection child = source.getConnection();
                var parentStatement = parent.createStatement();
                var childStatement = child.createStatement()) {
            parentStatement.execute("set role catalog_runtime");
            childStatement.execute("set role catalog_runtime");
            parent.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            parent.setAutoCommit(false);
            child.setAutoCommit(true);
            for (String parentChange : parentChanges) {
                // Establish the parent's snapshot before the child's auto-committed insert.
                parentStatement.execute("select 1");
                childStatement.executeUpdate(childWrite);
                try {
                    SQLException failure =
                            assertThrows(parentChange, SQLException.class, () -> parentStatement.execute(parentChange));
                    assertEquals(parentChange, "40001", failure.getSQLState());
                } finally {
                    parent.rollback();
                    childStatement.executeUpdate(childCleanup);
                }
            }
        }
    }

    private SpringLiquibase catalogMigration(DataSource source) {
        SpringLiquibase migration = new SpringLiquibase();
        migration.setDataSource(source);
        migration.setChangeLog("classpath:db/changelog/db.changelog-postgresql.xml");
        return migration;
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
