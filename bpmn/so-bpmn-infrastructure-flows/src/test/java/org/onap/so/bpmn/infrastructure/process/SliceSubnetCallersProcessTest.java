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
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class SliceSubnetCallersProcessTest {
    private static final String ACTIVATE = "ActivateSliceSubnet";
    private static final String ALLOCATE = "AllocateSliceSubnet";
    private static final String DEALLOCATE = "DeAllocateSliceSubnet";
    private static final String MODIFY = "ModifySliceSubnet";
    private static final List<String> WORKFLOWS = List.of(ACTIVATE, ALLOCATE, DEALLOCATE, MODIFY);
    private static final String ACTIVATE_CHILD = "DoActivateTransportNSSI";
    private static final String ALLOCATE_CHILD = "DoAllocateTransportNSSI";
    private static final String DEALLOCATE_CHILD = "DoDeallocateTransportNSSI";
    private static final String MODIFY_CHILD = "DoModifyTransportNSSI";
    private volatile String statusRequest;
    private ProcessEngine engine;
    private HttpServer server;
    private String statusEndpoint;

    @Before
    public void deployProcesses() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try {
                statusRequest = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                byte[] response = "<response/>".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            } finally {
                exchange.close();
            }
        });
        server.start();
        statusEndpoint = "http://127.0.0.1:" + server.getAddress().getPort();

        String database = "subnet_callers_" + UUID.randomUUID();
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
        for (String process : WORKFLOWS) {
            String resource = resource(process);
            try (InputStream input = getClass().getResourceAsStream(resource)) {
                assertNotNull(resource, input);
                deployment.addInputStream(resource, input);
            }
        }
        for (String child : List.of(ACTIVATE_CHILD, ALLOCATE_CHILD, DEALLOCATE_CHILD, MODIFY_CHILD)) {
            deployment.addModelInstance(child + ".bpmn",
                    Bpmn.createExecutableProcess(child).startEvent().receiveTask("waitForSubnet").endEvent().done());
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
    public void subnetCallersDeployWithoutScriptTasks() throws Exception {
        for (String process : WORKFLOWS) {
            try (InputStream input = getClass().getResourceAsStream(resource(process))) {
                assertTrue(process, Bpmn.readModelFromStream(input).getModelElementsByType(ScriptTask.class).isEmpty());
            }
        }
    }

    @Test
    public void allocationUsesTheSameNewJobInRequestsDbAcknowledgementAndTransportCall() {
        String request = new JSONObject().put("modelInvariantUuid", "invariant-id").put("modelUuid", "model-id")
                .put("globalSubscriberId", "subscriber").put("name", "subnet-name").put("sst", "1")
                .put("networkType", "TN").put("subscriptionServiceType", "5G")
                .put("additionalProperties", new JSONObject().put("nsiInfo", new JSONObject().put("nsiId", "slice-id")))
                .toString();
        var runtime = engine.getRuntimeService();
        var process = runtime.startProcessInstanceByKey(ALLOCATE, Map.of("isAsyncProcess", true, "bpmnRequest", request,
                "mso-request-id", "request-id", "mso.adapters.openecomp.db.endpoint", statusEndpoint));
        String jobId = (String) runtime.getVariable(process.getId(), "jobId");
        assertEquals(jobId, UUID.fromString(jobId).toString());
        assertTrue(statusRequest.contains("<serviceId>slice-id</serviceId>"));
        assertTrue(statusRequest.contains("<operationId>" + jobId + "</operationId>"));
        assertTrue(statusRequest.contains("<resourceTemplateUUIDs>model-id</resourceTemplateUUIDs>"));
        assertAcknowledgement(process, ALLOCATE, jobId);

        Map<String, Object> child = childInputs(process, ALLOCATE_CHILD);
        assertEquals("tn", child.get("networkType"));
        assertEquals("model-id", child.get("modelUuid"));
        assertEquals("slice-id", child.get("nsiId"));
        assertEquals(jobId, child.get("jobId"));
    }

    @Test
    public void existingSubnetJobsAreAcknowledgedAndRoutedToTheTransportChild() {
        assertTransportCall(ACTIVATE, "Activity_19eqlu7", ACTIVATE_CHILD);
        assertTransportCall(DEALLOCATE, "Activity_0c6o2o7", DEALLOCATE_CHILD);
        assertTransportCall(MODIFY, "Activity_1dzkfh2", MODIFY_CHILD);
    }

    private void assertTransportCall(String processKey, String acknowledgement, String childKey) {
        var process =
                engine.getRuntimeService().createProcessInstanceByKey(processKey).startBeforeActivity(acknowledgement)
                        .setVariables(Map.of("isAsyncProcess", true, "nsiId", "slice-id", "serviceInstanceID",
                                "subnet-id", "jobId", "existing-job", "networkType", "TN", "operationType",
                                "activateInstance"))
                        .execute();
        assertAcknowledgement(process, processKey, "existing-job");
        Map<String, Object> child = childInputs(process, childKey);
        assertEquals("TN", child.get("networkType"));
        assertEquals("slice-id", child.get("nsiId"));
        assertEquals("subnet-id", child.get("serviceInstanceID"));
        assertEquals("existing-job", child.get("jobId"));
        if (ACTIVATE.equals(processKey)) {
            assertEquals("activateInstance", child.get("operationType"));
        }
    }

    private void assertAcknowledgement(ProcessInstance instance, String process, String jobId) {
        var runtime = engine.getRuntimeService();
        assertEquals("202", runtime.getVariable(instance.getId(), process + "ResponseCode"));
        assertEquals("{\"jobId\":\"" + jobId + "\",\"status\":\"processing\"}",
                runtime.getVariable(instance.getId(), "WorkflowResponse"));
    }

    private Map<String, Object> childInputs(ProcessInstance parent, String key) {
        var runtime = engine.getRuntimeService();
        var child = runtime.createProcessInstanceQuery().processDefinitionKey(key)
                .superProcessInstanceId(parent.getId()).singleResult();
        assertNotNull(child);
        return runtime.getVariables(child.getId());
    }

    private static String resource(String process) {
        return "/process/" + process + ".bpmn";
    }
}
