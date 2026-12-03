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
import static org.junit.Assert.assertNull;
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

public class SliceServiceParentProcessTest {
    private static final String CREATE = "CreateSliceService";
    private static final String ACTIVATE = "ActivateSliceService";
    private static final String DELETE = "DeleteSliceService";
    private static final String DELETE_CHILD = "DoDeleteSliceServiceV1";
    private ProcessEngine engine;

    @Before
    public void deployProcesses() throws Exception {
        String database = "slice_service_parent_" + UUID.randomUUID();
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
        deployment.addModelInstance(DELETE_CHILD + ".bpmn", Bpmn.createExecutableProcess(DELETE_CHILD).startEvent()
                .receiveTask("waitForDeletion").endEvent().done());
        deployment.deploy();
    }

    @After
    public void closeProcessEngine() {
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void sliceParentsDeployWithoutScriptTasks() throws Exception {
        for (String process : List.of(CREATE, ACTIVATE, DELETE)) {
            try (InputStream input = getClass().getResourceAsStream(resource(process))) {
                assertTrue(process, Bpmn.readModelFromStream(input).getModelElementsByType(ScriptTask.class).isEmpty());
            }
        }
    }

    @Test
    public void deletionAcknowledgesTheOriginalOperationAndCallsItsChild() {
        var runtime = engine.getRuntimeService();
        var parent = runtime.createProcessInstanceByKey(DELETE).startBeforeActivity("Task_0walqr6")
                .setVariables(Map.of("isAsyncProcess", true, "operationId", "delete-operation", "serviceInstanceId",
                        "slice-id", "globalSubscriberId", "subscriber", "serviceType", "5G"))
                .execute();
        assertEquals("202", runtime.getVariable(parent.getId(), DELETE + "ResponseCode"));
        assertEquals("{\"operationId\":\"delete-operation\"}", runtime.getVariable(parent.getId(), "WorkflowResponse"));
        var child = runtime.createProcessInstanceQuery().processDefinitionKey(DELETE_CHILD)
                .superProcessInstanceId(parent.getId()).singleResult();
        assertNotNull(child);
        assertEquals("slice-id", runtime.getVariable(child.getId(), "serviceInstanceId"));
    }

    @Test
    public void legacyActivationErrorAcknowledgementActivityRemainsInert() {
        var activation = engine.getRuntimeService().createProcessInstanceByKey(ACTIVATE)
                .startBeforeActivity("ScriptTask_0pv8gip").setVariable("isAsyncProcess", true).execute();
        assertEquals(1, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(activation.getId()).activityId("ScriptTask_0pv8gip").finished().count());
        assertNull(engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(activation.getId()).variableName(ACTIVATE + "ResponseCode").singleResult());
    }

    private static String resource(String process) {
        return "/process/" + process + ".bpmn";
    }
}
