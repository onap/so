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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.sun.net.httpserver.HttpServer;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.model.bpmn.instance.ScriptTask;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.onap.so.bpmn.infrastructure.scripts.DoScaleVFCNetworkServiceInstance;

public class VfcNetworkServiceProcessTest {
    private static final String CREATE_RESOURCE = "CreateVFCNSResource";
    private static final String CREATE = "DoCreateVFCNetworkServiceInstance";
    private static final String DELETE = "DoDeleteVFCNetworkServiceInstance";
    private static final List<String> RESOURCES = List.of("process/" + CREATE_RESOURCE + ".bpmn",
            "subprocess/" + CREATE + ".bpmn", "subprocess/" + DELETE + ".bpmn");
    private final List<String> calls = Collections.synchronizedList(new ArrayList<>());
    private final List<String> bodies = Collections.synchronizedList(new ArrayList<>());
    private ProcessEngine engine;
    private HttpServer adapter;
    private String endpoint;
    private volatile int creationStatus = 201;
    private volatile int pollingStatus = 200;

    @Before
    public void deployProcesses() throws Exception {
        adapter = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        adapter.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            calls.add(exchange.getRequestMethod() + " " + path);
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            int status = 200;
            String response;
            switch (path) {
                case "/ns":
                    status = creationStatus;
                    response = "{\"nsInstanceId\":\"ns-1\"}";
                    break;
                case "/ns/ns-1/instantiate":
                    status = 201;
                    response = "{\"jobId\":\"instantiate-job\"}";
                    break;
                case "/ns/ns-1/terminate":
                    status = 202;
                    response = "{\"jobId\":\"terminate-job\"}";
                    break;
                case "/vfc/rest/v1/vfcadapter/ns/ns-1/scale":
                    response = "{\"jobId\":\"scale-job\"}";
                    break;
                case "/vfc/rest/v1/vfcadapter/jobs/scale-job":
                case "/jobs/instantiate-job":
                    response = "{\"responseDescriptor\":{\"status\":\"finished\"}}";
                    break;
                case "/jobs/terminate-job":
                    status = pollingStatus;
                    response = "{\"responseDescriptor\":{\"progress\":100}}";
                    break;
                case "/ns/ns-1":
                    status = 202;
                    response = "{}";
                    break;
                default:
                    status = 404;
                    response = "{}";
                    break;
            }
            byte[] data = response.getBytes(StandardCharsets.UTF_8);
            try {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, data.length);
                exchange.getResponseBody().write(data);
            } finally {
                exchange.close();
            }
        });
        adapter.start();
        endpoint = "http://127.0.0.1:" + adapter.getAddress().getPort();

        String database = "vfc_service_" + UUID.randomUUID();
        var configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName(database);
        configuration.setJdbcUrl("jdbc:h2:mem:" + database + ";DB_CLOSE_DELAY=-1");
        configuration.setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP);
        configuration.setHistory(ProcessEngineConfiguration.HISTORY_FULL);
        configuration.setEnforceHistoryTimeToLive(false);
        engine = configuration.buildProcessEngine();
        var deployment = engine.getRepositoryService().createDeployment();
        for (String resource : RESOURCES) {
            try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(resource, input);
                deployment.addInputStream(resource, input);
            }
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
            if (adapter != null) {
                adapter.stop(0);
            }
        }
    }

    @Test
    public void scalingReadsBothResponsesAfterDiagnosticLogging() {
        DelegateExecution execution = mock(DelegateExecution.class);
        Map<String, Object> variables = new HashMap<>();
        variables.put("reqBody", "{\"nsScaleParameters\":{\"nsInstanceId\":\"ns-1\"},"
                + "\"nsOperationKey\":{\"nodeTemplateUUID\":\"node-1\"}}");
        variables.put("serviceId", "service-1");
        when(execution.getVariable(anyString())).thenAnswer(call -> variables.get(call.getArgument(0)));
        doAnswer(call -> {
            variables.put(call.getArgument(0), call.getArgument(1));
            return null;
        }).when(execution).setVariable(anyString(), any());

        var processor = new DoScaleVFCNetworkServiceInstance();
        processor.setHost(endpoint);
        processor.scaleNetworkService(execution);

        assertEquals("scale-job", variables.get("jobId"));
        assertEquals("finished", variables.get("operationStatus"));
        assertEquals(
                List.of("POST /vfc/rest/v1/vfcadapter/ns/ns-1/scale", "POST /vfc/rest/v1/vfcadapter/jobs/scale-job"),
                calls);
        assertEquals("node-1", new JSONObject(bodies.get(1)).getString("nodeTemplateUUID"));
    }

    @Test
    public void vfcProcessesDeployWithoutScriptTasks() throws Exception {
        for (String resource : RESOURCES) {
            try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertTrue(resource,
                        Bpmn.readModelFromStream(input).getModelElementsByType(ScriptTask.class).isEmpty());
            }
        }
    }

    @Test
    public void creationSubprocessPreservesTheExistingGatewayAndJobVariables() {
        Map<String, Object> input = new HashMap<>(Map.of("nsServiceName", "my-vfc-service", "nsServiceDescription",
                "service-description", "globalSubscriberId", "customer", "serviceType", "service-type", "serviceId",
                "service-id", "operationId", "operation-id", "resourceUUID", "template-id", "resourceParameters", "{}",
                "mso.adapters.vfc.rest.endpoint", endpoint + "//"));
        input.put("nsInstanceName", "existing-gateway-input");
        ProcessInstance create = engine.getRuntimeService().startProcessInstanceByKey(CREATE, input);
        assertEquals(List.of("POST /ns", "POST /ns/ns-1/instantiate", "POST /jobs/instantiate-job"), calls);
        assertEquals("ns-1", historic(create, "nsInstanceId"));
        assertEquals("instantiate-job", historic(create, "jobId"));
        assertEquals("finished", historic(create, "operationStatus"));
        assertEquals("template-id", new JSONObject(bodies.get(2)).getString("nodeTemplateUUID"));
    }

    @Test
    public void resourceCreationBuildsTheAdapterPayloadAndStopsWhenRejected() {
        creationStatus = 400;
        JSONObject requestInputs = new JSONObject().put("nsd0_providing_service_uuid", "ns-model");
        JSONObject parameters = new JSONObject().put("requestInputs", requestInputs).put("locationConstraints",
                new JSONObject().put("region", "region-1"));
        String resource = new JSONObject().put("resourceParameters", parameters.toString())
                .put("resourceInstanceName", "resource-name").put("globalSubscriberId", "customer")
                .put("operationId", "operation-id")
                .put("resourceModelInfo", new JSONObject().put("modelCustomizationUuid", "template-id")).toString();
        ProcessInstance create = engine.getRuntimeService().startProcessInstanceByKey(CREATE_RESOURCE,
                Map.of("resourceInput", resource, "serviceInstanceId", "service-id", "serviceType", "service-type",
                        "mso.adapters.vfc.rest.endpoint", endpoint));

        assertEquals(List.of("POST /ns"), calls);
        assertEquals("", historic(create, "nsInstanceId"));
        JSONObject request = new JSONObject(bodies.get(0));
        assertEquals("resource-name", request.getString("nsServiceName"));
        assertEquals("ns-model", request.getString("nsServiceModelUUID"));
        assertEquals("template-id", request.getJSONObject("nsOperationKey").getString("nodeTemplateUUID"));
        assertTrue(requestInputs.similar(request.getJSONObject("nsParameters").getJSONObject("additionalParamForNs")));
    }

    @Test
    public void resourceCreationPreservesTheAsynchronousAcknowledgement() {
        ProcessInstance create = engine.getRuntimeService().createProcessInstanceByKey(CREATE_RESOURCE)
                .startBeforeActivity("ScriptTask_1890l78")
                .setVariables(Map.of("isAsyncProcess", true, "operationStatus", "finished")).execute();
        assertEquals("202", historic(create, CREATE_RESOURCE + "ResponseCode"));
        assertEquals("{\"operationStatus\":\"finished\"}", historic(create, "WorkflowResponse"));
        assertEquals(Boolean.TRUE, historic(create, "sentSyncResponse"));
    }

    @Test
    public void deletionTerminatesPollsAndDeletesWithTheSameOperationKey() {
        ProcessInstance deletion = startDeletionAfterAai();
        assertEquals(List.of("POST /ns/ns-1/terminate", "POST /jobs/terminate-job", "DELETE /ns/ns-1"), calls);
        assertEquals(List.of("{}", "{}", "{}"), bodies);
        assertEquals("terminate-job", historic(deletion, "jobId"));
        assertEquals("100", historic(deletion, "operationProgress"));
        assertEquals("finished", historic(deletion, "operationStatus"));
    }

    @Test
    public void failedPollingDoesNotEnterTheDeleteTask() {
        pollingStatus = 500;
        ProcessInstance deletion = startDeletionAfterAai();
        assertEquals(List.of("POST /ns/ns-1/terminate", "POST /jobs/terminate-job"), calls);
        assertEquals("37", historic(deletion, "operationProgress"));
    }

    @Test
    public void existingFinishActivitiesCompleteWithoutRunningAGroovyMethod() {
        for (var entry : Map.of(CREATE, "finishNSCreate_Task", DELETE, "finishNSDelete_Task").entrySet()) {
            ProcessInstance completed = engine.getRuntimeService().createProcessInstanceByKey(entry.getKey())
                    .startBeforeActivity(entry.getValue()).execute();
            assertEquals(1, engine.getHistoryService().createHistoricActivityInstanceQuery()
                    .processInstanceId(completed.getId()).activityId(entry.getValue()).finished().count());
        }
        assertTrue(calls.isEmpty());
    }

    private ProcessInstance startDeletionAfterAai() {
        return engine.getRuntimeService().createProcessInstanceByKey(DELETE).startBeforeActivity("terminate_NSTask")
                .setVariables(Map.of("vfcAdapterUrl", endpoint, "nsInstanceId", "ns-1", "nsOperationKey", "{}",
                        "operationProgress", "37"))
                .execute();
    }

    private Object historic(ProcessInstance process, String variable) {
        var historic = engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(process.getId()).variableName(variable).singleResult();
        assertNotNull(variable, historic);
        return historic.getValue();
    }
}
