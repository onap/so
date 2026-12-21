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
package org.onap.so.bpmn.common.verification;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.Assert.*;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.camunda.bpm.engine.MismatchingMessageCorrelationException;
import org.camunda.bpm.engine.history.HistoricVariableInstance;
import org.camunda.bpm.engine.impl.util.ClockUtil;
import org.camunda.bpm.engine.runtime.Job;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.model.bpmn.instance.ScriptTask;
import org.camunda.bpm.model.bpmn.instance.ServiceTask;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.InventoryType;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.ServiceInstance;
import org.onap.so.bpmn.core.domain.VnfResource;

public class HomingProcessPersistenceTest extends WorkflowPersistenceSupport {
    private static final String PRODUCTION = "subprocess/BuildingBlock/Homing.bpmn";
    private static final String SNIRO = "SNIROResponse";
    private static final String OOF = "oofResponse";
    private static final String SNIRO_SOLUTION = """
            {"solutionInfo":{
              "placementInfo":[{"serviceResourceId":"vnf","inventoryType":"cloud","cloudRegionId":"region-a",
                "isRehome":false,"assignmentInfo":[{"variableName":"cloudOwner","variableValue":"owner-a"}]}],
              "licenseInfo":[{"serviceResourceId":"vnf","entitlementPoolList":["entitlement-a"],
                "licenseKeyGroupList":["license-a"]}]
            }}""";
    private static final String OOF_SOLUTION =
            "{\"solutions\":{\"placementSolutions\":[[{\"serviceResourceId\":\"vnf\","
                    + "\"solution\":{\"identifierType\":\"vimId\"},"
                    + "\"assignmentInfo\":[{\"key\":\"cloudOwner\",\"value\":\"owner-a\"},"
                    + "{\"key\":\"locationId\",\"value\":\"region-a\"}]}]]}}";
    private WireMockServer adapter;

    @Before
    public void startAdapter() {
        adapter = new WireMockServer(0);
        adapter.start();
        adapter.stubFor(post(urlEqualTo("/sniro")).willReturn(aResponse().withStatus(202)));
        adapter.stubFor(post(urlEqualTo("/oof")).willReturn(aResponse().withStatus(202)));
        adapter.stubFor(get(urlEqualTo("/cloudSite/region-a")).willReturn(okJson("{\"id\":\"region-a\"}")));
        adapter.stubFor(post(urlEqualTo("/homingInstance")).willReturn(aResponse().withStatus(200)));
    }

    @After
    public void stopAdapter() {
        adapter.stop();
    }

    @Test
    public void productionHomingUsesJavaForBothScriptActivities() {
        deploy(PRODUCTION);
        var model = engine.getRepositoryService().getBpmnModelInstance(engine.getRepositoryService()
                .createProcessDefinitionQuery().processDefinitionKey("Homing").singleResult().getId());
        assertTrue(model.getModelElementsByType(ScriptTask.class).isEmpty());
        assertTrue(model.getModelElementById("callSniro") instanceof ServiceTask);
        assertTrue(model.getModelElementById("processSniroHomingSolution") instanceof ServiceTask);
    }

    @Test
    public void bothAdapterRoutesPreserveRequestAndPersistedSolutionTypes() {
        deploy(PRODUCTION);
        ProcessInstance sniro = start(null, "sniro-request");
        ProcessInstance oof = start("oof", "oof-request");
        assertWaiting(sniro, SNIRO, "sniro-request");
        assertWaiting(oof, OOF, "oof-request");
        verifyRequest("/sniro", SNIRO, "sniro-request", "Basic dGVzdDp0ZXN0");
        verifyRequest("/oof", OOF, "oof-request", "Basic dGVzdDp0ZXN0");
        rejectCallback(OOF, "sniro-request");
        restart();
        callback(OOF, "oof-request", OOF_SOLUTION);
        assertSolution(oof, OOF_SOLUTION);
        assertWaiting(sniro, SNIRO, "sniro-request");
        callback(SNIRO, "sniro-request", SNIRO_SOLUTION);
        assertSolution(sniro, SNIRO_SOLUTION);
        assertEquals(1, adapter.findAll(postRequestedFor(urlEqualTo("/sniro"))).size());
        assertEquals(1, adapter.findAll(postRequestedFor(urlEqualTo("/oof"))).size());
        adapter.verify(1, postRequestedFor(urlEqualTo("/homingInstance"))
                .withRequestBody(matchingJsonPath("$.cloud_region_id", equalTo("region-a"))));
    }

    @Test
    public void runningDefinitionResumesAfterRedeploymentAndEngineRestart() {
        deploy(PRODUCTION);
        ProcessInstance runningSniro = start(null, "running-sniro");
        ProcessInstance runningOof = start("oof", "running-oof");
        deploy(PRODUCTION);
        restart();
        String latestDefinitionId = engine.getRepositoryService().createProcessDefinitionQuery()
                .processDefinitionKey("Homing").latestVersion().singleResult().getId();
        assertUsesPreviousDefinition(runningSniro, latestDefinitionId);
        assertUsesPreviousDefinition(runningOof, latestDefinitionId);
        callback(SNIRO, "running-sniro", SNIRO_SOLUTION);
        callback(OOF, "running-oof", OOF_SOLUTION);
        assertSolution(runningSniro, SNIRO_SOLUTION);
        assertSolution(runningOof, OOF_SOLUTION);
        verifyRequest("/sniro", SNIRO, "running-sniro", "Basic dGVzdDp0ZXN0");
        verifyRequest("/oof", OOF, "running-oof", "Basic dGVzdDp0ZXN0");
    }

    @Test
    public void timeoutRetainsTheChildErrorAndRejectsLateCallbacks() {
        deploy(PRODUCTION);
        ProcessInstance process = start(null, "timed-out");
        Job timer = engine.getManagementService().createJobQuery().timers().singleResult();
        assertEquals(new Date(START_TIME + 60000), timer.getDuedate());
        restart();
        ClockUtil.setCurrentTime(new Date(START_TIME + 61000));
        engine.getManagementService().executeJob(timer.getId());

        assertEnded(process);
        WorkflowException error = (WorkflowException) historic(process, "WorkflowException");
        assertEquals(7010, error.getErrorCode());
        assertEquals("ReceiveWorkflowMessage", error.getProcessKey());
        assertEquals(0, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(process.getId()).activityId("processSniroHomingSolution").count());
        rejectCallback(SNIRO, "timed-out");
        verifyRequest("/sniro", SNIRO, "timed-out", "Basic dGVzdDp0ZXN0");
    }

    private void deploy(String resource) {
        engine.getRepositoryService().createDeployment().addClasspathResource(resource).deploy();
    }

    private void assertUsesPreviousDefinition(ProcessInstance original, String latestDefinitionId) {
        ProcessInstance running = engine.getRuntimeService().createProcessInstanceQuery()
                .processInstanceId(original.getId()).singleResult();
        assertNotNull(running);
        assertNotEquals(latestDefinitionId, original.getProcessDefinitionId());
        assertEquals(original.getProcessDefinitionId(), running.getProcessDefinitionId());
    }

    private ProcessInstance start(String route, String requestId) {
        Map<String, Object> input = new HashMap<>();
        input.put("homingService", route);
        input.put("msoRequestId", requestId);
        input.put("serviceInstanceId", "service-id");
        input.put("serviceInstanceName", "service-name");
        input.put("subscriptionServiceType", "service-type");
        input.put("subscriberInfo", "{\"globalSubscriberId\":\"subscriber\",\"subscriberName\":\"Subscriber\"}");
        input.put("customerLocation", Map.of("customerLatitude", 0, "customerLongitude", 0, "customerName", "test"));
        input.put("homingParameters", "{}");
        input.put("timeout", "PT1M");
        input.put("sniro.manager.host", adapter.baseUrl());
        input.put("sniro.manager.uri.v1", "/sniro");
        input.put("sniro.manager.headers.auth", "Basic dGVzdDp0ZXN0");
        input.put("mso.oof.auth", "test:test");
        input.put("mso.oof.endpoint", adapter.baseUrl() + "/oof");
        input.put("mso.oof.callbackEndpoint", "http://callback.invalid");
        input.put("mso.adapters.workflow.message.endpoint", "http://callback.invalid");
        input.put("mso.catalog.db.spring.endpoint", adapter.baseUrl());
        ServiceDecomposition decomposition = new ServiceDecomposition();
        ServiceInstance service = new ServiceInstance();
        service.setInstanceId("service-id");
        decomposition.setServiceInstance(service);
        decomposition.setModelInfo(new ModelInfo());
        decomposition.setAllottedResources(List.of());
        VnfResource vnf = new VnfResource();
        vnf.setResourceId("vnf");
        vnf.setModelInfo(new ModelInfo());
        vnf.setToscaNodeType("org.onap.Vnf");
        decomposition.setVnfResources(List.of(vnf));
        input.put("serviceDecomposition", decomposition);
        return engine.getRuntimeService().startProcessInstanceByKey("Homing", requestId, input);
    }

    private void assertWaiting(ProcessInstance process, String type, String requestId) {
        assertEquals(type, engine.getRuntimeService().getVariable(process.getId(), "messageType"));
        assertEquals(requestId, engine.getRuntimeService().getVariable(process.getId(), "correlator"));
        assertEquals(Boolean.FALSE, engine.getRuntimeService().getVariable(process.getId(), "rolledBack"));
        assertEquals(1, engine.getRuntimeService().createProcessInstanceQuery().superProcessInstanceId(process.getId())
                .processDefinitionKey("ReceiveWorkflowMessage").count());
    }

    private void verifyRequest(String endpoint, String type, String requestId, String auth) {
        adapter.verify(1,
                postRequestedFor(urlEqualTo(endpoint)).withHeader("Authorization", equalTo(auth))
                        .withRequestBody(matchingJsonPath("$.requestInfo.requestId", equalTo(requestId)))
                        .withRequestBody(matchingJsonPath("$.requestInfo.callbackUrl",
                                equalTo("http://callback.invalid/" + type + "/" + requestId))));
    }

    private void callback(String type, String requestId, String body) {
        engine.getRuntimeService().createMessageCorrelation("WorkflowMessage")
                .processInstanceVariableEquals(type + "_CORRELATOR", requestId).setVariable(type + "_MESSAGE", body)
                .correlate();
    }

    private void rejectCallback(String type, String requestId) {
        assertThrows(MismatchingMessageCorrelationException.class, () -> callback(type, requestId, "{}"));
    }

    private void assertSolution(ProcessInstance process, String callback) {
        assertEnded(process);
        assertEquals(callback, historic(process, "asyncCallbackResponse"));
        ServiceDecomposition updated = (ServiceDecomposition) historic(process, "serviceDecomposition");
        var solution = updated.getVnfResources().get(0).getHomingSolution();
        assertEquals(InventoryType.cloud, solution.getInventoryType());
        assertEquals("owner-a", solution.getCloudOwner());
        assertEquals("region-a", solution.getCloudRegionId());
        if (SNIRO_SOLUTION.equals(callback)) {
            assertEquals(List.of("entitlement-a"), solution.getLicense().getEntitlementPoolList());
            assertEquals(List.of("license-a"), solution.getLicense().getLicenseKeyGroupList());
        }
    }

    private void assertEnded(ProcessInstance process) {
        assertEquals(1, engine.getHistoryService().createHistoricProcessInstanceQuery()
                .processInstanceId(process.getId()).finished().count());
    }

    private Object historic(ProcessInstance process, String name) {
        HistoricVariableInstance value = engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(process.getId()).variableName(name).singleResult();
        assertNotNull(name, value);
        return value.getValue();
    }
}
