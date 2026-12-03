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

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingXPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.github.tomakehurst.wiremock.WireMockServer;
import jakarta.ws.rs.NotFoundException;
import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.xml.parsers.DocumentBuilderFactory;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.delegate.DelegateExecution;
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
import org.mockito.MockedStatic;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.so.bpmn.common.workflow.context.WorkflowContext;
import org.onap.so.bpmn.common.workflow.context.WorkflowContextHolder;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

public class CustomE2EServiceProcessTest {
    private static final String CREATE = "CreateCustomE2EServiceInstance";
    private static final String DELETE = "DeleteCustomE2EServiceInstance";
    private static final String SCALE = "ScaleCustomE2EServiceInstance";
    private static final String UPDATE = "UpdateCustomE2EServiceInstance";
    private static final String DELETE_REQUEST =
            "{\"operationId\":\"op-delete\",\"globalSubscriberId\":\"subscriber\",\"serviceType\":\"network\",\"source\":\"VID & co\"}";
    private static final String SCALE_REQUEST =
            "{\"operationId\":\"op-scale\",\"service\":{\"globalSubscriberId\":\"subscriber\",\"serviceType\":\"network\","
                    + " \"serviceInstanceName\":\"scale target\",\"resources\":[{\"resourceInstanceId\":\"resource-one\"}]}}";
    private static final String CREATE_REQUEST =
            "{\"requestDetails\":{\"modelInfo\":{\"modelType\":\"service\"},\"subscriberInfo\":{\"globalSubscriberId\":\"subscriber\"},"
                    + " \"requestInfo\":{\"source\":\"UUI\"},\"requestParameters\":{\"subscriptionServiceType\":\"network\","
                    + " \"userParams\":[{\"UUIRequest\":\"raw user request\"},{\"priority\":7}]}}}";
    private static final String UPDATE_REQUEST =
            "{\"operationId\":\"op-update\",\"requestDetails\":{\"subscriberInfo\":{\"globalSubscriberId\":\"subscriber\"},"
                    + " \"requestInfo\":{\"source\":\"UUI\"},\"requestParameters\":{\"userParams\":[{\"UUIRequest\":{\"service\":{"
                    + "  \"serviceType\":\"network\",\"serviceInvariantUuid\":\"model-invariant\",\"serviceUuid\":\"target-version\"}}}]}}}";
    private static final String REQUEST_INFO_NAMESPACE = "http://org.onap/so/infra/vnf-request/v1";
    private static final String WORKFLOW_NAMESPACE = "http://org.onap/so/workflow/schema/v1";
    private static final String REQUESTS_DB = "/requestsdb";
    private final String requestId = UUID.randomUUID().toString();
    private ProcessEngine engine;
    private WireMockServer requestsDb;
    private MockedStatic<UrnPropertiesReader> properties;

    @Before
    public void deployProductionParentsAndStubExternalBoundaries() throws Exception {
        String database = "custom_e2e_" + UUID.randomUUID();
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
        for (String parent : List.of(CREATE, DELETE, SCALE, UPDATE)) {
            String resource = "process/" + parent + ".bpmn";
            try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(resource, input);
                deployment.addInputStream(resource, input);
            }
        }
        for (String child : List.of("DoCreateE2EServiceInstanceV3", "DoDeleteE2EServiceInstance",
                "DoScaleE2EServiceInstance", "CompleteMsoProcess", "FalloutHandler", "DoCompareModelVersions",
                "DoCompareServiceInstanceData", "DoUpdateE2EServiceInstance")) {
            deployment.addModelInstance(child + ".bpmn",
                    Bpmn.createExecutableProcess(child).startEvent().userTask("inspect").endEvent().done());
        }
        deployment.deploy();
        requestsDb = new WireMockServer(0);
        requestsDb.start();
        requestsDb.stubFor(post(urlEqualTo(REQUESTS_DB)).willReturn(aResponse().withStatus(200).withBody("<ok/>")));
        properties = mockStatic(UrnPropertiesReader.class, CALLS_REAL_METHODS);
        properties
                .when(() -> UrnPropertiesReader.getVariable(eq("mso.adapters.openecomp.db.endpoint"),
                        any(DelegateExecution.class)))
                .thenReturn("http://localhost:" + requestsDb.port() + REQUESTS_DB);
    }

    @After
    public void releaseIsolatedResources() {
        try {
            if (properties != null) {
                properties.close();
            }
            WorkflowContextHolder contexts = WorkflowContextHolder.getInstance();
            WorkflowContext context = contexts.getWorkflowContext(requestId);
            if (context != null) {
                contexts.remove(context);
            }
            if (engine != null) {
                engine.close();
            }
        } finally {
            if (requestsDb != null) {
                requestsDb.stop();
            }
        }
    }

    @Test
    public void customParentsDeployWithoutScriptTasks() throws Exception {
        for (String parent : List.of(CREATE, DELETE, SCALE, UPDATE)) {
            try (InputStream input = getClass().getResourceAsStream("/process/" + parent + ".bpmn")) {
                assertTrue(parent + " still contains script tasks",
                        Bpmn.readModelFromStream(input).getModelElementsByType(ScriptTask.class).isEmpty());
            }
        }
    }

    @Test
    public void scaleChildDefinitionDeploysWithoutScriptTasks() throws Exception {
        try (InputStream input = getClass().getResourceAsStream("/subprocess/DoScaleE2EServiceInstance.bpmn")) {
            assertTrue("DoScaleE2EServiceInstance still contains script tasks",
                    Bpmn.readModelFromStream(input).getModelElementsByType(ScriptTask.class).isEmpty());
        }
    }

    @Test
    public void createInitializesOperationAndUpdatesInventoryWhenTheChildReturnsActiveVnfs() throws Exception {
        ProcessInstance parent = start(CREATE, "instance/1", CREATE_REQUEST);
        Task create = child("DoCreateE2EServiceInstanceV3");
        String operationId = (String) childVariable(create, "operationId");
        assertEquals(operationId, UUID.fromString(operationId).toString());
        assertEquals("instance%252F1", childVariable(create, "serviceInstanceId"));
        assertEquals("raw user request", childVariable(create, "uuiRequest"));
        assertEquals(Map.of("UUIRequest", "raw user request", "priority", 7),
                childVariable(create, "serviceInputParams"));
        JSONObject response =
                new JSONObject((String) parentVariable(parent, "WorkflowResponse")).getJSONObject("service");
        assertEquals("instance%252F1", response.getString("serviceId"));
        assertEquals(operationId, response.getString("operationId"));
        requestsDb.verify(1,
                postRequestedFor(urlEqualTo(REQUESTS_DB))
                        .withRequestBody(matchingXPath("//*[local-name()='initServiceOperationStatus']"))
                        .withRequestBody(matchingXPath("//*[local-name()='serviceId' and text()='instance%252F1']")));

        ServiceDecomposition decomposition = new ServiceDecomposition();
        VnfResource resource = new VnfResource();
        resource.setModelInfo(new ModelInfo());
        resource.setOrchestrationStatus("Active");
        decomposition.setVnfResources(new ArrayList<>(List.of(resource)));
        try (var inventory = mockConstruction(AAIResourcesClient.class)) {
            engine.getTaskService().complete(create.getId(),
                    Map.of("serviceDecomposition", decomposition, "serviceInstanceData", new ServiceInstance()));
            assertEquals(1, inventory.constructed().size());
            verify(inventory.constructed().get(0)).update(any(), argThat(value -> value instanceof ServiceInstance
                    && "Assigned".equals(((ServiceInstance) value).getOrchestrationStatus())));
        }
        assertField(completion(), REQUEST_INFO_NAMESPACE, "action", "CREATE");
    }

    @Test
    public void updateWithoutModelChangesSendsTheNoChangeReplyAndFinishesOperationStatus() {
        String inventoryResponse =
                "{\"service-instance-id\":\"instance-1\",\"service-instance-name\":\"original-name\","
                        + " \"model-invariant-id\":\"model-invariant\",\"model-version-id\":\"original-version\","
                        + " \"relationship-list\":{\"relationship\":[]}}";
        ProcessInstance parent;
        try (var inventory = mockConstruction(AAIResourcesClient.class,
                (client, ignored) -> when(client.get(any(AAIResourceUri.class), eq(NotFoundException.class)))
                        .thenReturn(new AAIResultWrapper(inventoryResponse)))) {
            parent = start(UPDATE, "instance-1", UPDATE_REQUEST);
            Task comparison = child("DoCompareModelVersions");
            assertEquals("target-version", childVariable(comparison, "model-version-id-target"));
            assertEquals("original-version", childVariable(comparison, "model-version-id-original"));
            engine.getTaskService().complete(comparison.getId());
            assertEquals(1, inventory.constructed().size());
        }
        String response = (String) engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(parent.getId()).variableName("WorkflowResponse").singleResult().getValue();
        assertEquals("No Resource to Add or Delete or Service Instance not found in AAI.",
                new JSONObject(response).getString("OperationResult"));
        requestsDb.verify(2, postRequestedFor(urlEqualTo(REQUESTS_DB)));
        requestsDb.verify(1,
                postRequestedFor(urlEqualTo(REQUESTS_DB))
                        .withRequestBody(matchingXPath("//*[local-name()='operationType' and text()='update']"))
                        .withRequestBody(matchingXPath("//*[local-name()='result' and text()='End']")).withRequestBody(
                                matchingXPath("//*[local-name()='reason' and text()='No resource to add or delete']")));
    }

    @Test
    public void deleteUpdatesOperationStatusAndPassesOriginalInstanceIdToChild() throws Exception {
        ProcessInstance parent = start(DELETE, "instance/1", DELETE_REQUEST);
        Task delete = child("DoDeleteE2EServiceInstance");
        assertEquals("instance/1", childVariable(delete, "serviceInstanceId"));
        assertEquals("op-delete", childVariable(delete, "operationId"));
        assertEquals("DELETE", childVariable(delete, "operationType"));
        assertEquals("subscriber", childVariable(delete, "globalSubscriberId"));
        assertEquals("{\"operationId\":\"op-delete\"}", parentVariable(parent, "WorkflowResponse"));
        assertStatusUpdate("DELETE", "op-delete", "Prepare service creation");
        engine.getTaskService().complete(delete.getId());
        Document completion = completion();
        assertField(completion, REQUEST_INFO_NAMESPACE, "action", "DELETE");
        assertField(completion, REQUEST_INFO_NAMESPACE, "source", "VID & co");
        assertField(completion, WORKFLOW_NAMESPACE, "status-message", "E2E Service Instance was deleted successfully.");
    }

    @Test
    public void scaleUpdatesOperationStatusAndCompletesWhenTheChildReturnsAJobId() throws Exception {
        ProcessInstance parent = start(SCALE, "instance/1", SCALE_REQUEST);
        Task scale = child("DoScaleE2EServiceInstance");
        assertEquals("instance%2F1", childVariable(scale, "serviceId"));
        assertEquals("scale target", childVariable(scale, "serviceInstanceName"));
        assertEquals("op-scale", childVariable(scale, "operationId"));
        assertEquals("{\"operationId\":\"op-scale\"}", parentVariable(parent, "WorkflowResponse"));
        assertStatusUpdate("SCALE", "op-scale", "Prepare service scaling");
        engine.getTaskService().complete(scale.getId(), Map.of("jobId", "scale-job"));
        Document completion = completion();
        assertField(completion, REQUEST_INFO_NAMESPACE, "action", "SCALE");
        assertField(completion, "", "mso-bpel-name", "ScaleGenericALaCarteServiceInstance");
        assertField(completion, "", "serviceInstanceId", "instance%2F1");
    }

    @Test
    public void deleteWithoutInstanceIdUsesTheLegacyUnexpectedErrorSubprocess() {
        ProcessInstance parent = start(DELETE, null, DELETE_REQUEST);
        WorkflowException issue = (WorkflowException) engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(parent.getId()).variableName("WorkflowException").singleResult().getValue();
        assertEquals(2500, issue.getErrorCode());
        assertEquals(1, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(parent.getId()).activityId("ScriptTask_1c6ogpt").finished().count());
        assertEquals(0, engine.getTaskService().createTaskQuery().processDefinitionKey("FalloutHandler").count());
        assertEquals(0, engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(parent.getId()).variableName(DELETE + "ResponseCode").count());
        requestsDb.verify(0, postRequestedFor(urlEqualTo(REQUESTS_DB)));
    }

    @Test
    public void scaleWithoutSubscriberSendsErrorBeforeWritingOperationStatus() {
        ProcessInstance parent = start(SCALE, "instance/1", SCALE_REQUEST.replace("\"subscriber\"", "\"\""));
        Task fallout = child("FalloutHandler");
        assertEquals("500", parentVariable(parent, SCALE + "ResponseCode"));
        assertTrue(((String) parentVariable(parent, "WorkflowResponse")).contains("Input globalSubscriberId"));
        assertTrue(((String) childVariable(fallout, "FalloutHandlerRequest")).contains("Input globalSubscriberId"));
        requestsDb.verify(0, postRequestedFor(urlEqualTo(REQUESTS_DB)));
    }

    private void assertStatusUpdate(String action, String operation, String content) {
        requestsDb.verify(1, postRequestedFor(urlEqualTo(REQUESTS_DB))
                .withRequestBody(matchingXPath("//*[local-name()='serviceId' and text()='instance%2F1']"))
                .withRequestBody(matchingXPath("//*[local-name()='operationType' and text()='" + action + "']"))
                .withRequestBody(matchingXPath("//*[local-name()='operationId' and text()='" + operation + "']"))
                .withRequestBody(matchingXPath("//*[local-name()='operationContent' and text()='" + content + "']")));
    }

    private Document completion() throws Exception {
        String xml = (String) childVariable(child("CompleteMsoProcess"), "CompleteMsoProcessRequest");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }

    private void assertField(Document document, String namespace, String name, String content) {
        assertEquals(content, document.getElementsByTagNameNS(namespace, name).item(0).getTextContent());
    }

    private ProcessInstance start(String process, String instanceId, String request) {
        Map<String, Object> input = new HashMap<>();
        input.put("bpmnRequest", request);
        input.put("mso-request-id", requestId);
        input.put("serviceInstanceId", instanceId);
        input.put("isAsyncProcess", true);
        return engine.getRuntimeService().startProcessInstanceByKey(process, input);
    }

    private Task child(String processDefinitionKey) {
        Task task = engine.getTaskService().createTaskQuery().processDefinitionKey(processDefinitionKey).singleResult();
        assertNotNull(processDefinitionKey, task);
        return task;
    }

    private Object childVariable(Task task, String name) {
        return engine.getTaskService().getVariable(task.getId(), name);
    }

    private Object parentVariable(ProcessInstance process, String name) {
        return engine.getRuntimeService().getVariable(process.getId(), name);
    }
}
