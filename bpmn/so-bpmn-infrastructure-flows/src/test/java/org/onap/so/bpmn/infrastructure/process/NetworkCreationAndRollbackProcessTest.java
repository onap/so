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
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.model.bpmn.instance.ScriptTask;
import org.camunda.connect.plugin.impl.ConnectProcessEnginePlugin;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.onap.so.bpmn.core.WorkflowException;

public class NetworkCreationAndRollbackProcessTest {
    private static final String CREATE = "DoCreateNetworkInstance";
    private static final String ROLLBACK = "DoCreateNetworkInstanceRollback";
    private static final String DELETE = "DoDeleteNetworkInstance";
    private ProcessEngine engine;

    @Before
    public void deployProductionSubprocesses() throws Exception {
        String database = "network_create_" + UUID.randomUUID();
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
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
        for (String process : List.of(CREATE, ROLLBACK, DELETE)) {
            String resource = "subprocess/" + process + ".bpmn";
            try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(resource, input);
                deployment.addInputStream(resource, input);
            }
        }
        deployment.addModelInstance("openstackAdapterTask.bpmn",
                Bpmn.createExecutableProcess("openstackAdapterTask").startEvent().serviceTask()
                        .camundaClass(RecordNetworkRollbackError.class.getName()).endEvent()
                        .error("MSOWorkflowException").done());
        deployment.deploy();
    }

    @After
    public void closeProcessEngine() {
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void networkSubprocessesDeployWithoutScriptTasks() throws Exception {
        for (String process : List.of(CREATE, ROLLBACK, DELETE)) {
            try (InputStream input = getClass().getResourceAsStream("/subprocess/" + process + ".bpmn")) {
                assertTrue(process + " still contains script tasks",
                        Bpmn.readModelFromStream(input).getModelElementsByType(ScriptTask.class).isEmpty());
            }
        }
    }

    @Test
    public void fullRollbackWithNoResourcesCompletesSuccessfully() {
        ProcessInstance rollback = engine.getRuntimeService().startProcessInstanceByKey(ROLLBACK);
        assertEquals(Boolean.TRUE, historic(rollback, "rollbackSuccessful"));
        assertEquals(Boolean.FALSE, historic(rollback, "rollbackError"));
    }

    @Test
    public void openstackBusinessErrorCopiesTheOriginalRollbackException() {
        WorkflowException original = new WorkflowException(ROLLBACK, 5310, "original create failure");
        ProcessInstance rollback = engine.getRuntimeService().startProcessInstanceByKey(ROLLBACK,
                Map.of("WorkflowException", original, "rollbackData", Map.of("rollbackNetworkRequest", "<rollback/>")));
        WorkflowException result = (WorkflowException) historic(rollback, "workflowException");
        assertEquals(5310, result.getErrorCode());
        assertEquals("original create failure", result.getErrorMessage());
        assertEquals(1, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(rollback.getId()).activityId("Task_07i164j").finished().count());
    }

    @Test
    public void missingNetworkCompletesAsSilentSuccess() {
        String request = "<network-request><service-instance-id>service-id</service-instance-id>"
                + "<networkModelInfo/><serviceModelInfo/></network-request>";
        ProcessInstance deletion = engine.getRuntimeService().createProcessInstanceByKey(DELETE)
                .startBeforeActivity("isRelationshipExists_ExclusiveGateway")
                .setVariables(Map.of("DELNWKI_isVfRelationshipExist", false, "DELNWKI_isAAIGood", false,
                        "DELNWKI_aaiReturnCode", 404, "DELNWKI_isSilentSuccess", true, "DELNWKI_isException", false,
                        "DELNWKI_networkRequest", request, "DELNWKI_deactivateSDNCResponse", "<response/>",
                        "DELNWKI_deleteSDNCResponse", "<response/>", "testMessageId", "delete-network-test",
                        "mso.workflow.sdncadapter.callback", "http://localhost/callback"))
                .execute();
        assertEquals(Boolean.TRUE, historic(deletion, "DELNWKI_Success"));
        assertEquals(Boolean.FALSE, historic(deletion, "rolledBack"));
        assertEquals(1, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(deletion.getId()).activityId("ScriptTask_0dtzzht").finished().count());
    }

    @Test
    public void networkWithVfModuleRelationshipUsesTheExistingWorkflowError() {
        WorkflowException relationship = new WorkflowException(DELETE, 2500, "network still has a VF module");
        ProcessInstance deletion = engine.getRuntimeService().createProcessInstanceByKey(DELETE)
                .startBeforeActivity("isRelationshipExists_ExclusiveGateway")
                .setVariables(Map.of("DELNWKI_isVfRelationshipExist", true, "DELNWKI_rollbackEnabled", false,
                        "WorkflowException", relationship))
                .execute();
        assertEquals(Boolean.FALSE, historic(deletion, "DELNWKI_Success"));
        WorkflowException result = (WorkflowException) historic(deletion, "WorkflowException");
        assertEquals(7000, result.getErrorCode());
        assertEquals(relationship.getErrorMessage(), result.getErrorMessage());
    }

    private Object historic(ProcessInstance process, String variable) {
        var historic = engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(process.getId()).variableName(variable).singleResult();
        assertNotNull(variable, historic);
        return historic.getValue();
    }

    public static final class RecordNetworkRollbackError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("WorkflowException",
                    new WorkflowException(ROLLBACK, 5310, "original create failure"));
        }
    }
}
