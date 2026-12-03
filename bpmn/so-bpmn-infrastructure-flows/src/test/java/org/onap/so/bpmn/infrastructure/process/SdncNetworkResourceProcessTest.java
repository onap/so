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
import com.sun.net.httpserver.HttpServer;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.model.bpmn.instance.ScriptTask;
import org.camunda.connect.plugin.impl.ConnectProcessEnginePlugin;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class SdncNetworkResourceProcessTest {
    private static final String DEACTIVATE = "DeActivateSDNCNetworkResource";
    private static final String DELETE = "DeleteSDNCNetworkResource";
    private static final String RESOURCE_INPUT =
            "{\"resourceInstancenUuid\":\"resource-id\",\"operationId\":\"operation-id\","
                    + "\"serviceInstanceId\":\"service-id\",\"serviceType\":\"5G\",\"operationType\":\"DELETE\","
                    + "\"resourceModelInfo\":{\"modelName\":\"network\",\"modelType\":\"Network\",\"modelCustomizationUuid\":\"custom-id\"},"
                    + "\"serviceModelInfo\":{\"modelName\":\"service\"}}";
    private final List<String> progress = Collections.synchronizedList(new ArrayList<>());
    private ProcessEngine engine;
    private HttpServer server;
    private String progressEndpoint;

    @Before
    public void deployProcesses() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/progress", exchange -> {
            try {
                progress.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] response = "<response/>".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            } finally {
                exchange.close();
            }
        });
        server.start();
        progressEndpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/progress";

        String database = "sdnc_network_" + UUID.randomUUID();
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
        for (String process : List.of(DEACTIVATE, DELETE)) {
            String resource = "process/" + process + ".bpmn";
            try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(resource, input);
                deployment.addInputStream(resource, input);
            }
        }
        for (String adapter : List.of("sdncAdapter", "SDNCAdapterRestV1")) {
            deployment.addModelInstance(adapter + ".bpmn",
                    Bpmn.createExecutableProcess(adapter).startEvent().endEvent().done());
        }
        deployment.deploy();
    }

    @After
    public void closeProcessEngine() {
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
    public void sdncResourceProcessesDeployWithoutScriptTasks() throws Exception {
        for (String process : List.of(DEACTIVATE, DELETE)) {
            try (InputStream input = getClass().getResourceAsStream("/process/" + process + ".bpmn")) {
                assertTrue(Bpmn.readModelFromStream(input).getModelElementsByType(ScriptTask.class).isEmpty());
            }
        }
    }

    @Test
    public void deleteBuildsRequestRecordsProgressAndAcknowledges() {
        ProcessInstance deletion = engine.getRuntimeService().startProcessInstanceByKey(DELETE,
                Map.of("resourceInput", RESOURCE_INPUT, "recipeParams", "{\"operationType\":\"GRE\"}", "recipeParamXsd",
                        "{\"operationType\":\"overridden\"}", "mso.adapters.openecomp.db.endpoint", progressEndpoint,
                        "mso-request-id", "request-id", "isAsyncProcess", true));

        assertEquals("", historic(deletion, "recipeParamXsd"));
        assertEquals("DeleteGREInstance", historic(deletion, "DELSDNCRES_requestAction"));
        assertAdapterRequest(deletion, "DeleteGREInstance");
        assertEquals(2, progress.size());
        assertTrue(progress.get(0).contains("<progress>20</progress>"));
        assertTrue(progress.get(1).contains("<progress>100</progress>"));
        assertTrue(progress.get(1).contains("<status>finished</status>"));
        assertEquals("202", historic(deletion, DELETE + "ResponseCode"));
        assertEquals("{\"operationStatus\":\"finished\"}", historic(deletion, "WorkflowResponse"));
    }

    @Test
    public void deactivateBuildsRequestAndRecordsProgress() {
        ProcessInstance deactivation = engine.getRuntimeService().startProcessInstanceByKey(DEACTIVATE,
                Map.of("resourceInput", RESOURCE_INPUT, "recipeParams", "{\"operationType\":\"Network\"}",
                        "recipeParamXsd", "{\"operationType\":\"GRE\"}", "mso.adapters.openecomp.db.endpoint",
                        progressEndpoint, "mso-request-id", "request-id"));

        assertEquals("DeactivateGREInstance", historic(deactivation, "DEACTSDNCRES_requestAction"));
        assertAdapterRequest(deactivation, "DeactivateGREInstance");
        assertEquals(2, progress.size());
        assertEquals(progress.get(0), progress.get(1));
        assertTrue(progress.get(0).contains("<progress>50</progress>"));
        assertTrue(progress.get(0).contains("<status>deactivated</status>"));
    }

    private void assertAdapterRequest(ProcessInstance process, String action) {
        String request = (String) historic(process, "sdncAdapterWorkflowRequest");
        assertTrue(request.contains("<request-action>" + action + "</request-action>"));
        assertTrue(request.contains("<service-instance-id>service-id</service-instance-id>"));
        assertTrue(request.contains("<network-id>resource-id</network-id>"));
    }

    private Object historic(ProcessInstance process, String variable) {
        var historic = engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(process.getId()).variableName(variable).singleResult();
        assertNotNull(variable, historic);
        return historic.getValue();
    }
}
