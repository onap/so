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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.io.InputStream;
import java.net.URL;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import org.camunda.bpm.engine.MismatchingMessageCorrelationException;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.history.HistoricVariableInstance;
import org.camunda.bpm.engine.impl.util.ClockUtil;
import org.camunda.bpm.engine.runtime.Job;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.codehaus.groovy.runtime.GStringImpl;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;

public class SdncAdapterProcessPersistenceTest extends WorkflowPersistenceSupport {
    private WireMockServer adapter;
    private MockedStatic<UrnPropertiesReader> properties;

    @Before
    public void deployProductionResourcesAndConfigureAdapter() throws Exception {
        deployProductionResource("SDNCAdapterRestV2", "SDNCAdapterRestV2");
        deployProductionResource("GenericNotificationService", "GenericNotificationService");
        adapter = new WireMockServer(0);
        adapter.start();
        adapter.stubFor(post(urlEqualTo("/sdnc")).willReturn(aResponse().withStatus(202).withBody("{}")));
        properties = mockStatic(UrnPropertiesReader.class, CALLS_REAL_METHODS);
        properties.when(() -> UrnPropertiesReader.getVariable(eq("mso.adapters.sdnc.rest.endpoint"),
                any(DelegateExecution.class))).thenReturn("http://localhost:" + adapter.port() + "/sdnc///");
        properties.when(() -> UrnPropertiesReader.getVariable(eq("mso.workflow.notification.name"),
                any(DelegateExecution.class))).thenReturn("GenericNotificationService");
    }

    private void deployProductionResource(String resourceName, String processKey) throws Exception {
        String path = "subprocess/" + resourceName + ".bpmn";
        URL resource = getClass().getClassLoader().getResource(path);
        assertNotNull(path, resource);
        String location = resource.toExternalForm();
        assertTrue(location,
                location.contains("/MSOCommonBPMN/target/classes/")
                        || (location.matches("jar:.*/MSOCommonBPMN-[^/]+\\.jar!/" + path)
                                && !location.contains("-tests.jar!/")));
        try (InputStream input = resource.openStream()) {
            engine.getRepositoryService().createDeployment().addInputStream(path, input).deploy();
        }
        var definition = engine.getRepositoryService().createProcessDefinitionQuery().processDefinitionKey(processKey)
                .latestVersion().singleResult();
        try (InputStream original = resource.openStream();
                InputStream deployed = engine.getRepositoryService().getResourceAsStream(definition.getDeploymentId(),
                        definition.getResourceName())) {
            assertArrayEquals(original.readAllBytes(), deployed.readAllBytes());
        }
    }

    @After
    public void closeAdapter() {
        try {
            if (properties != null) {
                properties.close();
            }
        } finally {
            if (adapter != null) {
                adapter.stop();
            }
        }
    }

    @Test
    public void concurrentRequestsResumeTheirOwnCallbacksWithoutRepeatingPosts() {
        ProcessInstance first = start("first", null);
        ProcessInstance second = start("second", null);
        assertEquals(Integer.valueOf(202),
                engine.getRuntimeService().getVariable(first.getId(), "SDNCREST_sdncAdapterStatusCode"));
        restart();
        reject("unknown");
        callback("second", response("Y"));
        completeAsync(second);
        assertNotNull(engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(first.getId())
                .singleResult());
        callback("first", response("Y"));
        completeAsync(first);
        assertEquals(response("Y"), historic(first, "WorkflowResponse"));
        assertEquals(Boolean.TRUE, historic(first, "SDNCREST_SuccessIndicator"));
        assertEquals("first", historic(first, "SDNCAResponse_CORRELATOR"));
        assertNoCallbackMessage(first);
        reject("first");
        assertPosts(2);
    }

    @Test
    public void interimNotificationRunsTheRealCallActivityBeforeTheFinalCallback() {
        String notification =
                "{\"variableList\":[{\"variable\":{\"name\":\"notificationText\",\"value\":\"Gr\\u00fc\\u00dfe & SO\"}}]}";
        ProcessInstance process = start("interim", notification);
        callback("interim", response("N"));
        assertEquals(1, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(process.getId()).activityId("Task_1ashvem").finished().count());
        assertEquals("Gr\u00fc\u00dfe & SO",
                engine.getRuntimeService().getVariable(process.getId(), "notificationText"));
        restart();
        callback("interim", response("N"));
        assertEquals(1, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(process.getId()).activityId("Task_1ashvem").finished().count());
        assertEquals(Boolean.FALSE,
                engine.getRuntimeService().getVariable(process.getId(), "SDNCREST_doInterimNotification"));
        callback("interim", response("Y"));
        completeAsync(process);
        assertEquals(response("N"), historic(process, "SDNCREST_callback1"));
        assertEquals(response("N"), historic(process, "SDNCREST_callback2"));
        assertEquals(response("Y"), historic(process, "SDNCREST_callback3"));
        assertEquals(response("Y"), historic(process, "WorkflowResponse"));
        assertPosts(1);
    }

    @Test
    public void malformedCallbackUsesTheProductionErrorSubprocess() {
        ProcessInstance process = start("malformed", null);
        callback("malformed", "not-json");
        assertError(process, 5300);
        assertEquals("not-json", historic(process, "SDNCREST_callback1"));
        assertNoCallbackMessage(process);
        assertPosts(1);
    }

    @Test
    public void rejectedHttpRequestFinishesWithoutWaitingForCallbacks() {
        adapter.stubFor(post(urlEqualTo("/sdnc")).willReturn(aResponse().withStatus(404).withBody("missing")));
        ProcessInstance process = start("missing", null);
        assertError(process, 5300);
        assertEquals(0,
                engine.getRuntimeService().createEventSubscriptionQuery().processInstanceId(process.getId()).count());
        assertEquals(0, engine.getManagementService().createJobQuery().processInstanceId(process.getId()).count());
        assertPosts(1);
    }

    @Test
    public void adapterErrorResponsePreservesItsMappedWorkflowException() {
        adapter.stubFor(post(urlEqualTo("/sdnc")).willReturn(aResponse().withStatus(500)
                .withBody("{\"SDNCServiceError\":{\"responseCode\":\"500\",\"responseMessage\":\"adapter failed\"}}")));
        ProcessInstance process = start("adapter-error", null);
        assertError(process, 5310);
        WorkflowException error = (WorkflowException) historic(process, "WorkflowException");
        assertEquals("Received SDNCServiceError from SDNCAdapter: responseCode='500' responseMessage='adapter failed'",
                error.getErrorMessage());
        assertEquals(0,
                engine.getRuntimeService().createEventSubscriptionQuery().processInstanceId(process.getId()).count());
        assertPosts(1);
    }

    @Test
    public void persistedTimeoutKeepsItsDeadlineAndRejectsLateCallbacks() {
        ProcessInstance process = start("timeout", null);
        Job timer = engine.getManagementService().createJobQuery().processInstanceId(process.getId()).timers()
                .singleResult();
        assertEquals(new Date(START_TIME + 60000), timer.getDuedate());
        restart();
        Job restored = engine.getManagementService().createJobQuery().jobId(timer.getId()).singleResult();
        assertEquals(timer.getDuedate(), restored.getDuedate());
        ClockUtil.setCurrentTime(new Date(START_TIME + 61000));
        engine.getManagementService().executeJob(restored.getId());
        assertError(process, 5320);
        reject("timeout");
        assertPosts(1);
    }

    @Test
    public void configuredAuthorizationSurvivesRestartWithoutRepeatingTheRequest() {
        properties.when(() -> UrnPropertiesReader.getVariable("so.auth.username")).thenReturn("contract");
        properties.when(() -> UrnPropertiesReader.getVariable("so.auth.password")).thenReturn("contract");
        ProcessInstance process = start("authorized", null);
        restart();
        Object stored = engine.getRuntimeService().getVariable(process.getId(), "SDNCREST_basicAuthHeaderValue");
        assertEquals(String.class, stored.getClass());
        assertEquals("Basic Y29udHJhY3Q6Y29udHJhY3Q=", stored);
        callback("authorized", response("Y"));
        completeAsync(process);
        adapter.verify(1, postRequestedFor(urlEqualTo("/sdnc")).withHeader("Authorization",
                equalTo("Basic Y29udHJhY3Q6Y29udHJhY3Q=")));
        assertPosts(1);
    }

    @Test
    public void restV1ResumesAfterRestartAndReturnsTheFinalCallback() throws Exception {
        deployProductionResource("SDNCAdapterRestV1", "SDNCAdapterRestV1");
        ProcessInstance process = start("SDNCAdapterRestV1", "rest-v1", null);
        callback("rest-v1", response("N"));
        restart();
        callback("rest-v1", response("Y"));
        completeAsync(process);

        assertEquals(response("N"), historic(process, "SDNCREST_callback1"));
        assertEquals(response("Y"), historic(process, "WorkflowResponse"));
        assertEquals(Boolean.TRUE, historic(process, "SDNCREST_SuccessIndicator"));
        assertNoCallbackMessage(process);
        assertPosts(1);
    }

    @Test
    public void restV1AcceptsPersistedGroovyStringsAndTextualCallbackFlags() throws Exception {
        deployProductionResource("SDNCAdapterRestV1", "SDNCAdapterRestV1");
        String id = "legacy-types";
        String request = "{\"SDNCServiceRequest\":{\"sdncRequestId\":\"legacy-types\","
                + "\"bpNotificationUrl\":\"http://callback.invalid/legacy-types\",\"bpTimeout\":\"PT1M\"}}";
        ProcessInstance process = engine.getRuntimeService().startProcessInstanceByKey("SDNCAdapterRestV1", id,
                Map.of("mso-request-id", legacyText("request-" + id), "mso-service-instance-id", "service-" + id,
                        "bpmnRequest", request, "failOnCallbackError", ""));
        adapter.verify(1, postRequestedFor(urlEqualTo("/sdnc")).withHeader("mso-request-id", equalTo("request-" + id)));

        String interim = "{\"SDNCServiceError\":{\"responseCode\":\"500\",\"ackFinalIndicator\":\"N\"}}";
        callback(id, legacyText(interim));
        restart();
        callback(id, legacyText(response("Y")));
        completeAsync(process);

        assertEquals(interim, historic(process, "SDNCREST_callback1"));
        assertEquals(response("Y"), historic(process, "WorkflowResponse"));
        assertEquals(Boolean.TRUE, historic(process, "SDNCREST_SuccessIndicator"));
    }

    private GStringImpl legacyText(String value) {
        return new GStringImpl(new Object[] {value}, new String[] {"", ""});
    }

    @Test
    public void soapV1ResumesAfterRestartAndReturnsTheFinalCallback() throws Exception {
        deployProductionResource("SDNCAdapterV1", "sdncAdapter");
        ProcessInstance process = startSoap("soap-v1");
        assertEquals("soap-correlation", engine.getRuntimeService().getVariable(process.getId(), "SDNCA_requestId"));
        assertEquals("PT1M", engine.getRuntimeService().getVariable(process.getId(), "sdncTimeoutValue"));
        restart();
        soapCallback(process, "Y");
        completeAsync(process);

        assertEquals(Boolean.TRUE, historic(process, "SDNCA_SuccessIndicator"));
        assertEquals(Boolean.FALSE, historic(process, "SDNCA_InterimNotify"));
        assertTrue(historic(process, "WorkflowResponse").toString().contains("<ResponseCode>200</ResponseCode>"));
        adapter.verify(1, postRequestedFor(urlEqualTo("/soap-sdnc"))
                .withHeader("X-ONAP-RequestID", equalTo("soap-request")).withRequestBody(
                        containing("<sdncadapter:CallbackUrl>http://callback.invalid/soap</sdncadapter:CallbackUrl>")));
    }

    @Test
    public void legacySdncDefinitionsResumeAfterJavaDeploymentAndRestart() throws Exception {
        deployLegacyResource("SDNCAdapterRestV1");
        deployLegacyResource("SDNCAdapterRestV2");
        deployLegacyResource("SDNCAdapterV1");
        ProcessInstance restV1 = start("SDNCAdapterRestV1", "legacy-rest-v1", null);
        ProcessInstance restV2 = start("SDNCAdapterRestV2", "legacy-rest-v2", null);
        ProcessInstance soap = startSoap("legacy-soap");

        deployProductionResource("SDNCAdapterRestV1", "SDNCAdapterRestV1");
        deployProductionResource("SDNCAdapterRestV2", "SDNCAdapterRestV2");
        deployProductionResource("SDNCAdapterV1", "sdncAdapter");
        restart();
        assertUsesPreviousDefinition(restV1, "SDNCAdapterRestV1");
        assertUsesPreviousDefinition(restV2, "SDNCAdapterRestV2");
        assertUsesPreviousDefinition(soap, "sdncAdapter");

        callback("legacy-rest-v1", response("Y"));
        completeAsync(restV1);
        assertEquals(response("Y"), historic(restV1, "WorkflowResponse"));
        assertEquals(Boolean.TRUE, historic(restV1, "SDNCREST_SuccessIndicator"));

        callback("legacy-rest-v2", response("Y"));
        completeAsync(restV2);
        assertEquals(response("Y"), historic(restV2, "WorkflowResponse"));
        assertEquals(Boolean.TRUE, historic(restV2, "SDNCREST_SuccessIndicator"));

        soapCallback(soap, "Y");
        completeAsync(soap);
        assertEquals(Boolean.TRUE, historic(soap, "SDNCA_SuccessIndicator"));
        assertTrue(historic(soap, "WorkflowResponse").toString().contains("<ResponseCode>200</ResponseCode>"));
        adapter.verify(2, postRequestedFor(urlEqualTo("/sdnc")));
        adapter.verify(1, postRequestedFor(urlEqualTo("/soap-sdnc")));
    }

    @Test
    public void soapInterimCallbackRenewsDeadlineAndTimeoutRejectsLateCallback() throws Exception {
        deployProductionResource("SDNCAdapterV1", "sdncAdapter");
        ProcessInstance process = startSoap("soap-interim-timeout");
        Job initial = callbackTimer(process);
        assertEquals(new Date(START_TIME + 60_000), initial.getDuedate());

        long interimTime = START_TIME + 30_000;
        ClockUtil.setCurrentTime(new Date(interimTime));
        soapCallback(process, "N");
        executeAsyncContinuation(process);
        Job renewed = callbackTimer(process);
        assertNotEquals(initial.getId(), renewed.getId());
        Date renewedDeadline = new Date(interimTime + 2 * 60 * 60 * 1000);
        assertEquals(renewedDeadline, renewed.getDuedate());

        restart();
        assertEquals(renewedDeadline, callbackTimer(process).getDuedate());
        ClockUtil.setCurrentTime(new Date(renewedDeadline.getTime() + 1_000));
        engine.getManagementService().executeJob(renewed.getId());
        assertEnded(process);
        WorkflowException error = (WorkflowException) historic(process, "WorkflowException");
        assertEquals(500, error.getErrorCode());
        assertEquals("SDNC Callback Timeout Error", error.getErrorMessage());
        assertEquals(Boolean.FALSE, historic(process, "SDNCA_SuccessIndicator"));
        assertThrows(MismatchingMessageCorrelationException.class, () -> soapCallback(process, "Y"));
        adapter.verify(1, postRequestedFor(urlEqualTo("/soap-sdnc")));
    }

    private void deployLegacyResource(String name) throws Exception {
        String path = "sdnc/legacy-" + name + ".xml";
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(path)) {
            assertNotNull(path, input);
            engine.getRepositoryService().createDeployment().addInputStream(name + ".bpmn", input).deploy();
        }
    }

    private void assertUsesPreviousDefinition(ProcessInstance process, String processKey) {
        String latest = engine.getRepositoryService().createProcessDefinitionQuery().processDefinitionKey(processKey)
                .latestVersion().singleResult().getId();
        assertNotEquals(latest, process.getProcessDefinitionId());
        assertEquals(process.getProcessDefinitionId(), engine.getRuntimeService().createProcessInstanceQuery()
                .processInstanceId(process.getId()).singleResult().getProcessDefinitionId());
    }

    private Job callbackTimer(ProcessInstance process) {
        Job timer = engine.getManagementService().createJobQuery().processInstanceId(process.getId()).timers()
                .singleResult();
        assertNotNull(timer);
        return timer;
    }

    private ProcessInstance startSoap(String businessKey) {
        adapter.stubFor(post(urlEqualTo("/soap-sdnc")).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/soap+xml").withBody("<ok/>")));
        String workflowRequest = """
                <SDNCAdapterWorkflowRequest>
                    <RequestHeader>
                        <RequestId>soap-correlation</RequestId>
                        <SvcInstanceId>soap-service</SvcInstanceId>
                        <SvcAction>assign</SvcAction>
                        <SvcOperation>service-configuration-operation</SvcOperation>
                        <CallbackUrl>http://old.invalid/soap</CallbackUrl>
                    </RequestHeader>
                    <SDNCRequestData><service-type>example</service-type></SDNCRequestData>
                    <SDNCTimeOutValueInMinutes>1</SDNCTimeOutValueInMinutes>
                    <InterimSDNCTimeOutValueInHours>2</InterimSDNCTimeOutValueInHours>
                </SDNCAdapterWorkflowRequest>
                """;
        return engine.getRuntimeService().startProcessInstanceByMessage(
                "sdncAdapterWorkflowRequest", businessKey, Map.of(
                        "sdncAdapterWorkflowRequest", workflowRequest,
                        "mso-request-id", "soap-request",
                        "mso.adapters.sdnc.endpoint", "http://localhost:" + adapter.port() + "/soap-sdnc",
                        "mso.workflow.sdncadapter.callback", "http://callback.invalid/soap",
                        "so.auth.username", "contract",
                        "so.auth.password", "contract"));
    }

    private void soapCallback(ProcessInstance process, String indicator) {
        engine.getRuntimeService().createMessageCorrelation("sdncAdapterCallbackRequest")
                .processInstanceId(process.getId())
                .setVariable("sdncAdapterCallbackRequest", """
                        <SDNCAdapterCallbackRequest>
                            <CallbackHeader>
                                <RequestId>soap-correlation</RequestId>
                                <ResponseCode>200</ResponseCode>
                            </CallbackHeader>
                            <RequestData><ack-final-indicator>%s</ack-final-indicator></RequestData>
                        </SDNCAdapterCallbackRequest>
                        """.formatted(indicator))
                .correlate();
    }

    private ProcessInstance start(String id, String notification) {
        return start("SDNCAdapterRestV2", id, notification);
    }

    private ProcessInstance start(String processKey, String id, String notification) {
        String request = "{\"SDNCServiceRequest\":{\"sdncRequestId\":\"" + id
                + "\",\"bpNotificationUrl\":\"http://callback.invalid/" + id + "\",\"bpTimeout\":\"PT1M\","
                + "\"capacity\":0,\"enabled\":false}}";
        Map<String, Object> input = new HashMap<>();
        input.put("mso-request-id", "request-" + id);
        input.put("mso-service-instance-id", "service-" + id);
        input.put("bpmnRequest", request);
        if (notification != null) {
            input.put("SDNCREST_InterimNotification1", notification);
        }
        ProcessInstance process = engine.getRuntimeService().startProcessInstanceByKey(processKey, id, input);
        adapter.verify(1,
                postRequestedFor(urlEqualTo("/sdnc")).withHeader("mso-request-id", equalTo("request-" + id))
                        .withHeader("mso-service-instance-id", equalTo("service-" + id))
                        .withRequestBody(matchingJsonPath("$.SDNCServiceRequest.sdncRequestId", equalTo(id))));
        return process;
    }

    private String response(String indicator) {
        return "{\"SDNCServiceResponse\":{\"responseCode\":\"200\",\"ackFinalIndicator\":\"" + indicator + "\"}}";
    }

    private void callback(String id, Object body) {
        engine.getRuntimeService().createMessageCorrelation("WorkflowMessage")
                .processInstanceVariableEquals("SDNCAResponse_CORRELATOR", id)
                .setVariable("SDNCAResponse_MESSAGE", body).correlate();
    }

    private void reject(String id) {
        try {
            callback(id, response("Y"));
            fail("Unexpected callback correlation: " + id);
        } catch (MismatchingMessageCorrelationException expected) {
            assertTrue(expected.getMessage().contains("WorkflowMessage"));
        }
    }

    private void completeAsync(ProcessInstance process) {
        executeAsyncContinuation(process);
        assertEnded(process);
    }

    private void executeAsyncContinuation(ProcessInstance process) {
        Job job = engine.getManagementService().createJobQuery().processInstanceId(process.getId()).messages()
                .singleResult();
        assertNotNull(job);
        engine.getManagementService().executeJob(job.getId());
    }

    private void assertEnded(ProcessInstance process) {
        assertEquals(0,
                engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(process.getId()).count());
        assertEquals(1, engine.getHistoryService().createHistoricProcessInstanceQuery()
                .processInstanceId(process.getId()).finished().count());
    }

    private void assertError(ProcessInstance process, int code) {
        assertEnded(process);
        WorkflowException error = (WorkflowException) historic(process, "WorkflowException");
        assertEquals(code, error.getErrorCode());
        assertEquals(Boolean.FALSE, historic(process, "SDNCREST_SuccessIndicator"));
        assertEquals(1, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(process.getId()).activityId("ScriptTask_8").finished().count());
    }

    private Object historic(ProcessInstance process, String name) {
        HistoricVariableInstance value = engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(process.getId()).variableName(name).singleResult();
        assertNotNull(name, value);
        return value.getValue();
    }

    private void assertNoCallbackMessage(ProcessInstance process) {
        assertEquals(0, engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(process.getId()).variableName("SDNCAResponse_MESSAGE").count());
    }

    private void assertPosts(int count) {
        adapter.verify(count,
                postRequestedFor(urlEqualTo("/sdnc")).withHeader("Content-Type", containing("application/json"))
                        .withRequestBody(matchingJsonPath("$.SDNCServiceRequest.capacity", equalTo("0")))
                        .withRequestBody(matchingJsonPath("$.SDNCServiceRequest.enabled", equalTo("false"))));
        assertEquals(count, adapter.getAllServeEvents().size());
    }
}
