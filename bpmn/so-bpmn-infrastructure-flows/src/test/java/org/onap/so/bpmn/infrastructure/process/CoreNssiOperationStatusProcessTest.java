/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020  Telecom Italia
 * ================================================================================
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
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
import org.camunda.connect.plugin.impl.ConnectProcessEnginePlugin;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.onap.aai.domain.yang.v19.ServiceInstance;

public class CoreNssiOperationStatusProcessTest {
    private static final String MODIFY = "DoModifyCoreNSSI";
    private static final String DEALLOCATE = "DoDeallocateCoreNSSI";
    private static final String ALLOCATE_SHARED = "DoAllocateCoreSharedSlice";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final LinkedBlockingQueue<String> requests = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<String> macroRequests = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<String> polls = new LinkedBlockingQueue<>();

    private ProcessEngine engine;
    private HttpServer server;
    private String endpoint;
    private String macroEndpoint;

    @Before
    public void deployProductionWorkflows() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/status", exchange -> {
            try {
                requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                respond(exchange, "{}");
            } finally {
                exchange.close();
            }
        });
        macroEndpoint = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/serviceInstantiation/v7/serviceInstances/network-1/vnfs/vnf-1", exchange -> {
            try {
                macroRequests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                respond(exchange, String.format(
                        "{\"requestReferences\":{\"requestId\":\"macro-1\",\"requestSelfLink\":\"%s/progress\"}}\n",
                        macroEndpoint));
            } finally {
                exchange.close();
            }
        });
        server.createContext("/progress", exchange -> {
            try {
                polls.add(exchange.getRequestMethod());
                respond(exchange, "{\"request\":{\"requestStatus\":{\"requestState\":\"COMPLETE\"}}}");
            } finally {
                exchange.close();
            }
        });
        server.start();
        endpoint = macroEndpoint + "/status";

        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName("CoreNssiOperationStatusProcessTest-" + UUID.randomUUID());
        configuration.setJdbcUrl("jdbc:h2:mem:" + UUID.randomUUID())
                .setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP)
                .setHistory(ProcessEngineConfiguration.HISTORY_FULL).setJobExecutorActivate(false);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setJavaSerializationFormatEnabled(true);
        configuration.setProcessEnginePlugins(List.of(new ConnectProcessEnginePlugin()));
        engine = configuration.buildProcessEngine();
        deploy(MODIFY);
        deploy(DEALLOCATE);
        deploy(ALLOCATE_SHARED);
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
    public void modifyPublishesTheLegacyFinishedOperation() {
        assertStatus(MODIFY, "Activity_0oph5am", "MODIFY", "finished", "100", "Core NSSI Modify successful");
    }

    @Test
    public void deallocateFalloutPublishesTheLegacyFailedOperation() {
        assertStatus(DEALLOCATE, "Activity_009mpgu", "DEALLOCATE", "failed", "0", "Core NSSI Deallocate Failed");
    }

    @Test
    public void sharedAllocationSendsCatalogModelAndSliceDataAndPollsMacroCompletion() throws Exception {
        Map<String, Object> input = new HashMap<>();
        input.put("serviceVnfs",
                "[{\"modelInfo\":{\"modelName\":\"cn\",\"modelUuid\":\"vnf-version\",\"modelInvariantUuid\":\"vnf-model\",\n"
                        + "              \"modelCustomizationUuid\":\"vnf-custom\",\"modelInstanceName\":\"cn-1\"},\n"
                        + "  \"vfModules\":[{\"modelInfo\":{\"modelName\":\"cn-base\",\"modelUuid\":\"module-version\",\n"
                        + "                            \"modelCustomizationUuid\":\"module-custom\"}}]}]\n");
        input.put("serviceModelInfo",
                "{\"modelName\":\"core\",\"modelUuid\":\"service-version\",\"modelInvariantUuid\":\"service-model\"}\n");
        input.put("snssaiAndOrchStatusList", List.of(Map.of("snssai", "001-100001", "status", "created")));
        input.put("networkServiceInstanceName", "core-network");
        input.put("networkServiceInstanceId", "network-1");
        input.put("vnfId", "vnf-1");
        input.put("nsiId", "nsi-1");
        input.put("nssiId", "nssi-1");
        input.put("jobId", "job-1");
        input.put("modelUuid", "model-version");
        input.put("serviceType", "5G");
        input.put("isTimeOut", "NO");
        input.put("mso.infra.endpoint.url", macroEndpoint);
        input.put("mso.adapters.openecomp.db.endpoint", endpoint);
        input.put("so.auth.username", "test-user");
        input.put("so.auth.password", "test-password");

        ProcessInstance parent = engine.getRuntimeService().createProcessInstanceByKey(ALLOCATE_SHARED)
                .startBeforeActivity("Task_16983t3").setVariables(input).execute();
        assertTrue(parent.isEnded());

        String macro = macroRequests.poll();
        assertNotNull(macro);
        JsonNode vnf =
                MAPPER.readTree(macro).at("/requestDetails/requestParameters/userParams/1/service/resources/vnfs/0");
        assertEquals("cn-1", vnf.path("instanceName").asText());
        assertEquals("vnf-version", vnf.at("/modelInfo/modelVersionId").asText());
        assertEquals("module-version", vnf.at("/vfModules/0/modelInfo/modelVersionId").asText());
        assertEquals("module-custom", vnf.at("/vfModules/0/modelInfo/modelCustomizationId").asText());
        JsonNode snssai = MAPPER.readTree(vnf.at("/instanceParams/0/supportedsNssai").asText());
        assertEquals("001-100001", snssai.at("/sNssai/0/snssai").asText());
        assertEquals("created", snssai.at("/sNssai/0/status").asText());
        assertEquals(List.of("GET"), List.copyOf(polls));
        String status = requests.poll();
        assertNotNull(status);
        assertTrue(status, status.contains("<operType>ALLOCATE</operType>"));
        assertTrue(status, status.contains("<status>finished</status>"));
    }

    private void assertStatus(String workflow, String activity, String operation, String status, String progress,
            String description) {
        ServiceInstance nssi = new ServiceInstance();
        nssi.setModelVersionId("model-version");
        Map<String, Object> currentNssi = new HashMap<>();
        currentNssi.put("nsiId", "nsi-1");
        currentNssi.put("nssiId", "nssi-1");
        currentNssi.put("nssi", nssi);
        ProcessInstance parent = engine.getRuntimeService().createProcessInstanceByKey(workflow)
                .startBeforeActivity(activity).setVariables(Map.of("currentNSSI", currentNssi, "jobId", "job-1",
                        "operationType", operation, "mso.adapters.openecomp.db.endpoint", endpoint))
                .execute();
        assertTrue(parent.isEnded());
        assertEquals(1, requests.size());
        String xml = requests.poll();
        assertNotNull(xml);
        assertTrue(xml, xml.contains("<operationId>job-1</operationId>"));
        assertTrue(xml, xml.contains("<operType>" + operation + "</operType>"));
        assertTrue(xml, xml.contains("<status>" + status + "</status>"));
        assertTrue(xml, xml.contains("<progress>" + progress + "</progress>"));
        assertTrue(xml, xml.contains(description));
    }

    private static void respond(HttpExchange exchange, String value) throws IOException {
        byte[] response = value.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, response.length);
        exchange.getResponseBody().write(response);
    }

    private void deploy(String key) throws Exception {
        String name = "subprocess/" + key + ".bpmn";
        try (InputStream flow = getClass().getClassLoader().getResourceAsStream(name)) {
            assertNotNull(flow);
            engine.getRepositoryService().createDeployment().addInputStream(name, flow).deploy();
        }
    }
}
