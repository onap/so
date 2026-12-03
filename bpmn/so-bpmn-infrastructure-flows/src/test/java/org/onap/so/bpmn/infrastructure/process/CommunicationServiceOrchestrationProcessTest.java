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
package org.onap.so.bpmn.infrastructure.process;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.model.bpmn.instance.ScriptTask;
import org.camunda.connect.plugin.impl.ConnectProcessEnginePlugin;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class CommunicationServiceOrchestrationProcessTest {
    private static final String CREATE = "CreateCommunicationService";
    private static final String ACTIVATE = "ActivateCommunicationService";
    private static final String DELETE = "DeleteCommunicationService";
    private static final String STATUS = "CheckServiceProcessStatus";
    private ProcessEngine engine;

    @Before
    public void deployProcesses() throws Exception {
        String database = "communication_service_" + UUID.randomUUID();
        var configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName(database);
        configuration.setJdbcUrl("jdbc:h2:mem:" + database + ";DB_CLOSE_DELAY=-1");
        configuration.setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP);
        configuration.setHistory(ProcessEngineConfiguration.HISTORY_FULL);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setJavaSerializationFormatEnabled(true);
        configuration.setProcessEnginePlugins(List.of(new ConnectProcessEnginePlugin()));
        engine = configuration.buildProcessEngine();
        var deployment = engine.getRepositoryService().createDeployment();
        for (String process : List.of(CREATE, ACTIVATE, DELETE)) {
            String resource = resource(process);
            try (InputStream input = getClass().getResourceAsStream(resource)) {
                assertNotNull(resource, input);
                deployment.addInputStream(resource, input);
            }
        }
        deployment.addModelInstance(STATUS + ".bpmn",
                Bpmn.createExecutableProcess(STATUS).startEvent().receiveTask("waitForStatus").endEvent().done());
        deployment.deploy();
    }

    @After
    public void closeProcessEngine() {
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void communicationServiceWorkflowsDeployWithoutScripts() throws Exception {
        for (String process : List.of(CREATE, ACTIVATE, DELETE)) {
            try (InputStream input = getClass().getResourceAsStream(resource(process))) {
                assertTrue(process, Bpmn.readModelFromStream(input).getModelElementsByType(ScriptTask.class).isEmpty());
            }
        }
    }

    @Test
    public void creationPassesTheChildAndParentOperationIds() {
        Map<String, Object> status = startStatusCheck(CREATE, "Task_0misguw");
        assertCommonInputs(status, "CREATE");
        assertEquals(10800000, status.get("timeOut"));
        assertEquals(Map.of("orchestrationStatus", "deactivated"), status.get("successParamMap"));
        assertEquals(Map.of("orchestrationStatus", "error"), status.get("errorParamMap"));
    }

    @Test
    public void activationPassesTheExpectedInventoryStateAndSubscriber() {
        Map<String, Object> status = startStatusCheck(ACTIVATE, "ScriptTask_0iubb84");
        assertCommonInputs(status, "ACTIVATION");
        assertEquals(10800000, status.get("timeOut"));
        assertEquals("subscriber", status.get("globalSubscriberId"));
        assertEquals(Map.of("orchestrationStatus", "activated"), status.get("successParamMap"));
    }

    @Test
    public void deletionPassesItsSliceIdAndLongTimeout() {
        Map<String, Object> status = startStatusCheck(DELETE, "Task_0y1n9ls");
        assertCommonInputs(status, "DELETE");
        assertEquals(3600000L, status.get("timeOut"));
        assertEquals("subscriber", status.get("globalSubscriberId"));
    }

    private Map<String, Object> startStatusCheck(String process, String prepareActivity) {
        var parent = engine.getRuntimeService().createProcessInstanceByKey(process).startBeforeActivity(prepareActivity)
                .setVariables(Map.of("e2eServiceInstanceId", "child-service", "e2eSliceServiceInstanceId",
                        "child-service", "e2eOperationId", "child-operation", "serviceInstanceId", "parent-service",
                        "operationId", "parent-operation", "globalSubscriberId", "subscriber", "operationType",
                        "ACTIVATION", "serviceExpectStatus", "activated"))
                .execute();
        var child = engine.getRuntimeService().createProcessInstanceQuery().processDefinitionKey(STATUS)
                .superProcessInstanceId(parent.getId()).singleResult();
        assertNotNull(child);
        return engine.getRuntimeService().getVariables(child.getId());
    }

    private static void assertCommonInputs(Map<String, Object> status, String operationType) {
        assertEquals("child-service", status.get("serviceInstanceId"));
        assertEquals("child-operation", status.get("operationId"));
        assertEquals("parent-service", status.get("parentServiceInstanceId"));
        assertEquals("parent-operation", status.get("parentOperationId"));
        assertEquals("communication service", status.get("processServiceType"));
        assertEquals(operationType, status.get("operationType"));
        assertEquals(List.of("finished"), status.get("successConditions"));
        assertEquals(List.of("error"), status.get("errorConditions"));
        assertEquals(20, status.get("initProgress"));
        assertEquals(90, status.get("endProgress"));
    }

    private static String resource(String process) {
        return "/process/" + process + ".bpmn";
    }
}
