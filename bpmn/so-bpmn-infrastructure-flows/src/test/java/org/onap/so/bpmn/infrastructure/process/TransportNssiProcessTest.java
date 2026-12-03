/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020 Huawei Technologies Co., Ltd. All rights reserved.
 * ================================================================================
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
 * ================================================================================
 * Licensed under the Apache License, Version 2.0 (the "License")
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
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.engine.task.Task;
import org.camunda.connect.plugin.impl.ConnectProcessEnginePlugin;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.UrnPropertiesReader;

public class TransportNssiProcessTest {
    private static final String MODIFY = "DoModifyTransportNSSI";
    private static final String DEALLOCATE = "DoDeallocateTransportNSSI";
    private static final String SDNC_CALLBACK = "https://callback.example/sdnc";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final LinkedBlockingQueue<String> oofRequests = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<String> statusRequests = new LinkedBlockingQueue<>();

    private ProcessEngine engine;
    private HttpServer server;
    private String endpoint;

    @Before
    public void deployProductionWorkflows() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/oof", exchange -> respond(exchange, oofRequests, "{\"terminateResponse\":false}"));
        server.createContext("/status", exchange -> respond(exchange, statusRequests, "{}"));
        server.start();
        endpoint = "http://127.0.0.1:" + server.getAddress().getPort();

        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName("TransportNssiProcessTest-" + UUID.randomUUID());
        configuration.setJdbcUrl("jdbc:h2:mem:" + UUID.randomUUID())
                .setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP)
                .setHistory(ProcessEngineConfiguration.HISTORY_FULL).setJobExecutorActivate(false);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setJavaSerializationFormatEnabled(true);
        configuration.setProcessEnginePlugins(List.of(new ConnectProcessEnginePlugin()));
        engine = configuration.buildProcessEngine();
        deploy(MODIFY);
        deploy(DEALLOCATE);
        engine.getRepositoryService().createDeployment()
                .addModelInstance("sdncAdapter.bpmn",
                        Bpmn.createExecutableProcess("sdncAdapter").startEvent().userTask("wait").endEvent().done())
                .deploy();
    }

    @After
    public void closeResources() {
        try {
            if (engine != null) {
                engine.close();
            }
        } finally {
            if (server != null) {
                server.stop(0);
            }
        }
    }

    @Test
    public void modifySendsTheLegacySdncActionAndPersistsTheRollbackFlag() {
        try (MockedConstruction<AAIResourcesClient> inventory = mockConstruction(AAIResourcesClient.class)) {
            Map<String, Object> input = variables();
            input.put("prefix", "TNMOD_");
            input.put("sliceServiceInstanceId", "nssi-1");
            input.put("nsiId", "nsi-1");
            input.put("serviceModelInfo", "{\"modelInvariantUuid\":\"invariant-1\",\"modelUuid\":\"model-1\"}");
            input.put("sdncCallbackUrl", SDNC_CALLBACK);
            ProcessInstance parent = engine.getRuntimeService().createProcessInstanceByKey(MODIFY)
                    .startBeforeActivity("Activity_0h1vr2l").setVariables(input).execute();
            Task task = sdncTask();
            String xml = (String) engine.getRuntimeService().getVariable(task.getExecutionId(),
                    "sdncAdapterWorkflowRequest");
            assertTrue(xml, xml.contains("<request-action>ModifyTransportSliceInstance</request-action>"));
            assertTrue(xml, xml.contains("<sdncadapter:CallbackUrl>" + SDNC_CALLBACK + "</sdncadapter:CallbackUrl>"));

            engine.getTaskService().complete(task.getId(),
                    Map.of("SDNCA_SuccessIndicator", true, "sdncAdapterResponse",
                            "<response><response-data><RequestData><response-code>200</response-code></RequestData>"
                                    + "</response-data></response>"));
            RollbackData data = (RollbackData) historic(parent.getId(), "rollbackData");
            assertNotNull(data);
            assertEquals("true", data.get("VNFMODULE", "rollbackSDNCRequestModify"));
            assertEquals("modified", historic(parent.getId(), "orchestrationStatus"));
            assertEquals(1, inventory.constructed().size());
            String status = statusRequests.poll();
            assertNotNull(status);
            assertTrue(status, status.contains("Modified TN NSSI successfully"));
        }
    }

    @Test
    public void oofKeepsTheTerminationPayloadAndFalseDecisionSkipsSdnc() throws Exception {
        try (MockedConstruction<AAIResourcesClient> inventory = mockConstruction(AAIResourcesClient.class);
                MockedStatic<UrnPropertiesReader> properties =
                        mockStatic(UrnPropertiesReader.class, CALLS_REAL_METHODS)) {
            properties.when(() -> UrnPropertiesReader.getVariable("mso.adapters.oof.callback.endpoint"))
                    .thenReturn("https://callback.example/oof");
            Map<String, Object> input = variables();
            input.put("sliceParams", "{\"enableOof\":true,\"enableSdnc\":true,\"nsiId\":\"nsi-1\"}");
            input.put("mso.adapters.oof.endpoint", endpoint + "/oof");
            ProcessInstance parent = engine.getRuntimeService().startProcessInstanceByKey(DEALLOCATE, input);
            assertTrue(parent.isEnded());
            assertEquals(false, historic(parent.getId(), "terminateTnNSSI"));
            assertEquals(0, engine.getTaskService().createTaskQuery().taskDefinitionKey("wait").count());
            assertEquals(1, inventory.constructed().size());

            String body = oofRequests.poll();
            assertNotNull(body);
            JsonNode wrapper = MAPPER.readTree(body);
            assertEquals("/api/oof/terminate/nxi/v1", wrapper.path("apiPath").asText());
            JsonNode payload = MAPPER.readTree(wrapper.path("requestDetails").asText());
            assertEquals("nssi-1", payload.path("NxIId").asText());
            assertEquals("NSSI", payload.path("type").asText());
            assertEquals("nsi-1", payload.at("/requestInfo/addtnlArgs/serviceInstanceId").asText());
            assertEquals("https://callback.example/oof/TN_NSSITermination/request-1",
                    payload.at("/requestInfo/callbackUrl").asText());
            String status = statusRequests.poll();
            assertNotNull(status);
            assertTrue(status, status.contains("Deallocated TN NSSI successfully"));
        }
    }

    private Map<String, Object> variables() {
        Map<String, Object> input = new HashMap<>();
        input.put("msoRequestId", "request-1");
        input.put("modelUuid", "model-1");
        input.put("modelInvariantUuid", "invariant-1");
        input.put("serviceInstanceID", "nssi-1");
        input.put("globalSubscriberId", "subscriber-1");
        input.put("subscriptionServiceType", "transport");
        input.put("jobId", "job-1");
        input.put("mso.workflow.sdncadapter.callback", SDNC_CALLBACK);
        input.put("mso.adapters.openecomp.db.endpoint", endpoint + "/status");
        return input;
    }

    private Task sdncTask() {
        Task task = engine.getTaskService().createTaskQuery().taskDefinitionKey("wait").singleResult();
        assertNotNull(task);
        return task;
    }

    private Object historic(String processId, String name) {
        return engine.getHistoryService().createHistoricVariableInstanceQuery().processInstanceId(processId)
                .variableName(name).singleResult().getValue();
    }

    private void deploy(String key) throws Exception {
        String name = "subprocess/" + key + ".bpmn";
        try (InputStream flow = getClass().getClassLoader().getResourceAsStream(name)) {
            assertNotNull(flow);
            engine.getRepositoryService().createDeployment().addInputStream(name, flow).deploy();
        }
    }

    private static void respond(HttpExchange exchange, LinkedBlockingQueue<String> requests, String response)
            throws IOException {
        try {
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
        } finally {
            exchange.close();
        }
    }
}
