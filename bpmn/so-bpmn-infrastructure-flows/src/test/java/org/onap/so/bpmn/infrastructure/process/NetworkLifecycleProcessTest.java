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
import java.io.StringReader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.xml.parsers.DocumentBuilderFactory;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.engine.task.Task;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.model.bpmn.instance.ScriptTask;
import org.camunda.connect.plugin.impl.ConnectProcessEnginePlugin;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.onap.so.bpmn.common.workflow.context.WorkflowContext;
import org.onap.so.bpmn.common.workflow.context.WorkflowContextHolder;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

public class NetworkLifecycleProcessTest {
    private static final String REQUEST_INFO_NAMESPACE = "http://org.onap/so/infra/vnf-request/v1";
    private static final String WORKFLOW_NAMESPACE = "http://org.onap/so/workflow/schema/v1";
    private static final List<String> OPERATIONS = List.of("Create", "Update", "Delete");
    private final String requestId = UUID.randomUUID().toString();
    private ProcessEngine engine;

    @Before
    public void deployProductionParentsAndChildFixtures() throws Exception {
        String database = "network_lifecycle_" + UUID.randomUUID();
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName(database);
        configuration.setJdbcUrl("jdbc:h2:mem:" + database + ";DB_CLOSE_DELAY=-1");
        configuration.setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP);
        configuration.setHistory(ProcessEngineConfiguration.HISTORY_FULL);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setProcessEnginePlugins(List.of(new ConnectProcessEnginePlugin()));
        engine = configuration.buildProcessEngine();
        var deployment = engine.getRepositoryService().createDeployment();
        for (String action : OPERATIONS) {
            String parent = action + "NetworkInstance";
            String resource = "process/" + parent + ".bpmn";
            try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(resource, input);
                deployment.addInputStream(resource, input);
            }
            addChild(deployment, "Do" + parent);
        }
        addChild(deployment, "CompleteMsoProcess");
        addChild(deployment, "FalloutHandler");
        deployment.deploy();
    }

    private void addChild(org.camunda.bpm.engine.repository.DeploymentBuilder deployment, String process) {
        deployment.addModelInstance(process + ".bpmn",
                Bpmn.createExecutableProcess(process).startEvent().userTask("inspect").endEvent().done());
    }

    @After
    public void releaseIsolatedResources() {
        WorkflowContextHolder contexts = WorkflowContextHolder.getInstance();
        WorkflowContext context = contexts.getWorkflowContext(requestId);
        if (context != null) {
            contexts.remove(context);
        }
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void networkParentsDeployWithoutScriptTasks() throws Exception {
        for (String action : OPERATIONS) {
            String resource = "/process/" + action + "NetworkInstance.bpmn";
            try (InputStream input = getClass().getResourceAsStream(resource)) {
                assertTrue(resource + " still contains script tasks",
                        Bpmn.readModelFromStream(input).getModelElementsByType(ScriptTask.class).isEmpty());
            }
        }
    }

    @Test
    public void updateSubprocessCompletesAndPreservesRollbackPayload() throws Exception {
        String resource = "/subprocess/DoUpdateNetworkInstance.bpmn";
        try (InputStream input = getClass().getResourceAsStream(resource)) {
            assertNotNull(resource, input);
            var model = Bpmn.readModelFromStream(input);
            assertTrue(model.getModelElementsByType(ScriptTask.class).isEmpty());
            engine.getRepositoryService().createDeployment().addModelInstance("DoUpdateNetworkInstance.bpmn", model)
                    .deploy();
        }

        ProcessInstance update = engine.getRuntimeService().createProcessInstanceByKey("DoUpdateNetworkInstance")
                .startBeforeActivity("postProcessAndCompletionRequest_ScriptTask")
                .setVariables(Map.of("UPDNETI_isException", false, "UPDNETI_networkId", "network-one",
                        "UPDNETI_networkName", "Network One", "sdncVersion", "1702", "UPDNETI_rollbackNetworkRequest",
                        "<network-rollback/>"))
                .execute();

        assertEquals(Boolean.TRUE, historic(update, "UPDNETI_Success"));
        assertEquals("network-one", historic(update, "networkId"));
        assertEquals("Network One", historic(update, "networkName"));
        assertEquals(Map.of("rollbackNetworkRequest", "<network-rollback/>"), historic(update, "rollbackData"));
        assertEquals(1L, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(update.getId()).activityId("EndEvent_3").finished().count());
    }

    @Test
    public void activationBuildsTheNetworkTopologyRequestAndCompletesItsFinalStep() throws Exception {
        String resource = "/process/ActivateSDNCNetworkResource.bpmn";
        try (InputStream input = getClass().getResourceAsStream(resource)) {
            assertNotNull(resource, input);
            var deployment = engine.getRepositoryService().createDeployment()
                    .addInputStream("ActivateSDNCNetworkResource.bpmn", input);
            addChild(deployment, "sdncAdapter");
            deployment.deploy();
        }

        JSONObject model = new JSONObject().put("modelName", "test-model").put("modelType", "NETWORK");
        JSONObject resourceInput = new JSONObject().put("serviceInstanceId", "service-one")
                .put("resourceModelInfo", model).put("serviceModelInfo", model).put("serviceType", "CCVPN")
                .put("globalSubscriberId", "subscriber")
                .put("resourceParameters", new JSONObject().put("requestInputs", Map.of("bandwidth", 100)).toString());

        engine.getRuntimeService().startProcessInstanceByKey("ActivateSDNCNetworkResource",
                Map.of("mso-request-id", requestId, "resourceInput", resourceInput.toString(), "resourceInstanceId",
                        "network & one", "source", "VID"));
        Task adapter = child("sdncAdapter");
        String request = (String) childVariable(adapter, "sdncAdapterWorkflowRequest");

        DocumentBuilderFactory xml = DocumentBuilderFactory.newInstance();
        xml.setNamespaceAware(true);
        Document document = xml.newDocumentBuilder().parse(new InputSource(new StringReader(request)));
        assertEquals("network-topology-operation",
                document.getElementsByTagNameNS("*", "SvcOperation").item(0).getTextContent());
        assertEquals("ActivateNetworkInstance",
                document.getElementsByTagName("request-action").item(0).getTextContent());
        assertEquals("network & one", document.getElementsByTagName("network-id").item(0).getTextContent());
        assertEquals("100", document.getElementsByTagName("value").item(0).getTextContent());

        ProcessInstance completed = engine.getRuntimeService().createProcessInstanceByKey("ActivateSDNCNetworkResource")
                .startBeforeActivity("Task_023hred_activate").execute();
        assertEquals(1L, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(completed.getId()).activityId("EndEvent_1x6k78c_activate").finished().count());
    }

    @Test
    public void createDefaultsTo1610AndCompletesWithTheNetworkIdReturnedByItsChild() throws Exception {
        ProcessInstance parent = start("Create",
                Map.of("bpmnRequest", "{\"requestDetails\":{\"requestInfo\":{\"suppressRollback\":true}}}"));
        Task create = child("DoCreateNetworkInstance");
        assertEquals("1610", childVariable(create, "sdncVersion"));
        assertEquals("true", childVariable(create, "disableRollback"));
        assertEquals(requestId, childVariable(create, "requestId"));
        assertAcknowledgement(parent, "Create", "");
        engine.getTaskService().complete(create.getId(), Map.of("networkId", "network & one"));
        Document completion = assertCompletion("CREATE", "created", "200");
        assertEquals("network & one",
                completion.getElementsByTagNameNS(WORKFLOW_NAMESPACE, "networkId").item(0).getTextContent());
        assertEquals(Boolean.TRUE, historic(parent, "CRENI_Success"));
    }

    @Test
    public void updateKeepsMacroInputsAndReportsFailedCompletionWhenTheResponseIsNot200() throws Exception {
        ProcessInstance parent = start("Update", Map.of("sdncVersion", "1702", "disableRollback", Boolean.TRUE));
        Task update = child("DoUpdateNetworkInstance");
        assertEquals("1702", childVariable(update, "sdncVersion"));
        assertEquals(Boolean.TRUE, childVariable(update, "disableRollback"));
        assertAcknowledgement(parent, "Update", "service-one");
        engine.getTaskService().complete(update.getId());
        assertCompletion("UPDATE", "updated", "500");
        assertEquals(Boolean.FALSE, historic(parent, "UPDNI_Success"));
    }

    @Test
    public void deleteDefaultsRollbackToFalseAndRetainsItsActionAndAcknowledgement() throws Exception {
        ProcessInstance parent = start("Delete", Map.of("bpmnRequest", "{}"));
        Task delete = child("DoDeleteNetworkInstance");
        assertEquals(Boolean.FALSE, childVariable(delete, "disableRollback"));
        assertEquals("DELETE", engine.getRuntimeService().getVariable(parent.getId(), "action"));
        assertAcknowledgement(parent, "Delete", "service-one");
        engine.getTaskService().complete(delete.getId());
        assertCompletion("DELETE", "deleted", "200");
        assertEquals(Boolean.TRUE, historic(parent, "DELNI_Success"));
    }

    private Document assertCompletion(String action, String pastTense, String responseCode) throws Exception {
        Task completion = child("CompleteMsoProcess");
        String request = (String) childVariable(completion, "CompleteMsoProcessRequest");
        DocumentBuilderFactory xml = DocumentBuilderFactory.newInstance();
        xml.setNamespaceAware(true);
        Document document = xml.newDocumentBuilder().parse(new InputSource(new StringReader(request)));
        assertEquals(action,
                document.getElementsByTagNameNS(REQUEST_INFO_NAMESPACE, "action").item(0).getTextContent());
        assertEquals(requestId,
                document.getElementsByTagNameNS(REQUEST_INFO_NAMESPACE, "request-id").item(0).getTextContent());
        assertEquals("Network has been " + pastTense + " successfully.",
                document.getElementsByTagNameNS(WORKFLOW_NAMESPACE, "status-message").item(0).getTextContent());
        engine.getTaskService().complete(completion.getId(), Map.of("CMSO_ResponseCode", responseCode));
        return document;
    }

    private void assertAcknowledgement(ProcessInstance instance, String action, String serviceId) {
        Map<String, Object> output = engine.getRuntimeService().getVariables(instance.getId());
        assertEquals("202", output.get(action + "NetworkInstanceResponseCode"));
        JSONObject response =
                new JSONObject((String) output.get("WorkflowResponse")).getJSONObject("requestReferences");
        assertEquals(serviceId, response.getString("instanceId"));
        assertEquals(requestId, response.getString("requestId"));
    }

    private ProcessInstance start(String action, Map<String, Object> input) {
        Map<String, Object> variables = new HashMap<>(input);
        variables.put("msoRequestId", requestId);
        variables.put("mso-request-id", "prior-request-id");
        variables.put("serviceInstanceId", "service-one");
        variables.put("isAsyncProcess", true);
        return engine.getRuntimeService().startProcessInstanceByKey(action + "NetworkInstance", variables);
    }

    private Task child(String process) {
        Task task = engine.getTaskService().createTaskQuery().processDefinitionKey(process).singleResult();
        assertNotNull(process, task);
        return task;
    }

    private Object childVariable(Task task, String name) {
        return engine.getTaskService().getVariable(task.getId(), name);
    }

    private Object historic(ProcessInstance parent, String name) {
        return engine.getHistoryService().createHistoricVariableInstanceQuery().processInstanceId(parent.getId())
                .variableName(name).singleResult().getValue();
    }
}
