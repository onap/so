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

package org.onap.so.bpmn.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.sql.Connection;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import liquibase.integration.spring.SpringLiquibase;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.impl.cfg.AbstractProcessEnginePlugin;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.impl.cfg.ProcessEnginePlugin;
import org.camunda.bpm.engine.impl.variable.serializer.StringValueSerializer;
import org.camunda.bpm.spring.boot.starter.CamundaBpmAutoConfiguration;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.junit.Test;
import org.onap.so.bpmn.common.workflow.service.WorkflowProcessor;
import org.onap.so.test.PostgresDatabase;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.liquibase.LiquibaseAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

public class PostgresEngineTest {
    private static final class LongNamedStringSerializer extends StringValueSerializer {
        @Override
        public String getName() {
            return LongNamedStringSerializer.class.getName();
        }
    }

    @Test
    public void rollbackReplayAndResumeAfterRestart() throws Exception {
        try (PostgresDatabase database = PostgresDatabase.start();
                Connection connection = database.getDataSource().getConnection()) {
            assertThat(connection.getMetaData().getDatabaseMajorVersion()).isEqualTo(16);
            ApplicationContextRunner application =
                    new ApplicationContextRunner().withInitializer(new ConfigDataApplicationContextInitializer())
                            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class,
                                    LiquibaseAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
                                    CamundaBpmAutoConfiguration.class))
                            .withBean(ProcessEnginePlugin.class, () -> new AbstractProcessEnginePlugin() {
                                @Override
                                public void preInit(ProcessEngineConfigurationImpl configuration) {
                                    configuration
                                            .setCustomPreVariableSerializers(List.of(new LongNamedStringSerializer()));
                                }
                            }).withUserConfiguration(CamundaDBConfig.class, WorkflowProcessor.class).withPropertyValues(
                                    "spring.profiles.active=postgresql", "camunda.bpm.job-execution.enabled=false",
                                    "camunda.bpm.auto-deployment-enabled=false", "camunda.bpm.history-level=full",
                                    "camunda.bpm.process-engine-name=postgresEngineTest",
                                    "DB_ADMIN_USERNAME=" + connection.getMetaData().getUserName(), "DB_ADMIN_PASSWORD=",
                                    "spring.datasource.hikari.jdbcUrl=" + connection.getMetaData().getURL(),
                                    "spring.liquibase.url=" + connection.getMetaData().getURL());

            String request = UUID.randomUUID().toString();
            byte[] payload = {0, -1, 42};
            String longModel = "Δοκιμή-模組-🙂".repeat(700);
            application.run(context -> {
                assertThat(context).hasNotFailed().hasSingleBean(SpringLiquibase.class);
                PlatformTransactionManager transactions = context.getBean(PlatformTransactionManager.class);
                WorkflowProcessor processor = context.getBean(WorkflowProcessor.class);
                ProcessEngine engine = context.getBean(ProcessEngine.class);
                processor.setProcessEngineServices4junit(engine);
                engine.getRepositoryService().createDeployment()
                        .addModelInstance("cll.bpmn",
                                Bpmn.createExecutableProcess("DeleteServiceIntentInstance").startEvent()
                                        .camundaAsyncBefore().intermediateCatchEvent().timerWithDuration("PT1H")
                                        .intermediateCatchEvent().message("cllCallback").endEvent().done())
                        .deploy();
                TransactionTemplate outer = new TransactionTemplate(transactions);
                outer.executeWithoutResult(transaction -> {
                    assertThat(start(processor, request, "first")).isPresent();
                    transaction.setRollbackOnly();
                });
                JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cll_deletion_dispatch", Integer.class)).isZero();
                assertThat(engine.getRuntimeService().createProcessInstanceQuery().count()).isZero();

                List<Optional<String>> replay = race(processor, "first", request, request);
                assertThat(replay.get(0)).isPresent().isEqualTo(replay.get(1));
                List<Optional<String>> competing =
                        race(processor, "other", UUID.randomUUID().toString(), UUID.randomUUID().toString());
                assertThat(competing.get(0).isPresent()).isNotEqualTo(competing.get(1).isPresent());
                String id = engine.getRuntimeService().createProcessInstanceQuery().processInstanceBusinessKey(request)
                        .singleResult().getId();
                engine.getRuntimeService().setVariable(id, "payload", payload);
                engine.getRuntimeService().setVariable(id, "modelJson", longModel);
                runJob(engine, id);
            });

            application.run(context -> {
                assertThat(context).hasNotFailed();
                JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM act_ge_schema_log WHERE version_ = '7.24.0'",
                        Integer.class)).isEqualTo(1);
                String id = jdbc.queryForObject(
                        "SELECT process_instance_id FROM cll_deletion_dispatch WHERE request_id = ?", String.class,
                        request);
                ProcessEngine engine = context.getBean(ProcessEngine.class);
                assertThat((byte[]) engine.getRuntimeService().getVariable(id, "payload")).containsExactly(payload);
                assertThat(engine.getRuntimeService().getVariable(id, "modelJson")).isEqualTo(longModel);
                runJob(engine, id);
                engine.getRuntimeService().createMessageCorrelation("cllCallback").processInstanceId(id).correlate();
                assertThat(engine.getHistoryService().createHistoricProcessInstanceQuery().processInstanceId(id)
                        .finished().count()).isEqualTo(1);
                assertThat(engine.getHistoryService().createHistoricVariableInstanceQuery().processInstanceId(id)
                        .variableName("modelJson").singleResult().getValue()).isEqualTo(longModel);
                assertThat(
                        jdbc.queryForObject("SELECT var_type_ FROM act_hi_detail WHERE proc_inst_id_ = ? AND name_ = ?",
                                String.class, id, "modelJson")).isEqualTo(LongNamedStringSerializer.class.getName());
            });
        }
    }

    @Test
    public void refusesPartiallyProvisionedDatabase() throws Exception {
        try (PostgresDatabase database = PostgresDatabase.start()) {
            JdbcTemplate jdbc = new JdbcTemplate(database.getDataSource());
            jdbc.execute("CREATE TABLE cll_deletion_dispatch (old_id INTEGER)");
            SpringLiquibase liquibase = new SpringLiquibase();
            liquibase.setResourceLoader(new DefaultResourceLoader());
            liquibase.setDataSource(database.getDataSource());
            liquibase.setChangeLog("classpath:db/changelog/db.changelog-postgresql.xml");
            assertThatThrownBy(liquibase::afterPropertiesSet).hasStackTraceContaining("empty Camunda schema");
            assertThat(jdbc.queryForObject("SELECT to_regclass('act_ge_property') IS NULL", Boolean.class)).isTrue();
        }
    }

    private static void runJob(ProcessEngine engine, String id) {
        String job = engine.getManagementService().createJobQuery().processInstanceId(id).singleResult().getId();
        engine.getManagementService().executeJob(job);
    }

    private static Optional<String> start(WorkflowProcessor processor, String request, String service) {
        return processor.startCllDeletion(
                new HashMap<>(Map.of("mso-request-id", request, "serviceInstanceID", service)), service);
    }

    private static List<Optional<String>> race(WorkflowProcessor processor, String service, String first, String second)
            throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try {
            List<Future<Optional<String>>> results = new ArrayList<>();
            for (String request : List.of(first, second)) {
                results.add(workers.submit(() -> {
                    barrier.await(20, TimeUnit.SECONDS);
                    return start(processor, request, service);
                }));
            }
            return List.of(results.get(0).get(30, TimeUnit.SECONDS), results.get(1).get(30, TimeUnit.SECONDS));
        } finally {
            workers.shutdownNow();
        }
    }
}
