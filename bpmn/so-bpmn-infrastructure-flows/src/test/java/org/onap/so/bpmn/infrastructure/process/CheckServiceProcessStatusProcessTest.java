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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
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

public class CheckServiceProcessStatusProcessTest {
    private static final String PROCESS = "CheckServiceProcessStatus";
    private static final String RESOURCE = "/subprocess/" + PROCESS + ".bpmn";
    private static final String RESULT = "<Envelope><Body><getServiceOperationStatusResponse><return>"
            + "<result>Completed</result></return></getServiceOperationStatusResponse></Body></Envelope>";
    private final AtomicInteger requests = new AtomicInteger();
    private volatile int responseCode = 200;
    private volatile String requestBody;
    private ProcessEngine engine;
    private HttpServer requestsDb;
    private String endpoint;

    @Before
    public void deployProcess() throws Exception {
        requestsDb = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        requestsDb.createContext("/", exchange -> {
            requests.incrementAndGet();
            requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] data = RESULT.getBytes(StandardCharsets.UTF_8);
            try {
                exchange.getResponseHeaders().set("Content-Type", "application/soap+xml");
                exchange.sendResponseHeaders(responseCode, data.length);
                exchange.getResponseBody().write(data);
            } finally {
                exchange.close();
            }
        });
        requestsDb.start();
        endpoint = "http://127.0.0.1:" + requestsDb.getAddress().getPort();

        String database = "service_status_" + UUID.randomUUID();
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
        try (InputStream input = getClass().getResourceAsStream(RESOURCE)) {
            assertNotNull(RESOURCE, input);
            engine.getRepositoryService().createDeployment().addInputStream(RESOURCE, input).deploy();
        }
    }

    @After
    public void closeProcessEngine() {
        try {
            if (engine != null) {
                engine.close();
            }
        } finally {
            if (requestsDb != null) {
                requestsDb.stop(0);
            }
        }
    }

    @Test
    public void deploysWithoutScriptTasks() throws Exception {
        try (InputStream input = getClass().getResourceAsStream(RESOURCE)) {
            assertTrue(Bpmn.readModelFromStream(input).getModelElementsByType(ScriptTask.class).isEmpty());
        }
    }

    @Test
    public void readsACompletedOperationWithTheOriginalSoapRequest() {
        ProcessInstance process = startProcess(60000);
        assertEquals(1, requests.get());
        assertTrue(requestBody.contains("<serviceId>service-id</serviceId>"));
        assertTrue(requestBody.contains("<operationId>operation-id</operationId>"));
        assertEquals("Completed", historic(process, "operationStatus"));
        assertEquals("deactivated", historic(process, "orchestrationStatus"));
        assertEquals("service CREATE operation finished success", historic(process, "operationContent"));
        assertEquals("true", historic(process, "isAllFinished"));
    }

    @Test
    public void retriesARequestDbErrorAndReturnsTheTimeoutVariables() {
        responseCode = 503;
        ProcessInstance process = startProcess(-1);
        assertEquals(2, requests.get());
        assertEquals("YES", historic(process, "isTimeOut"));
        assertEquals("error", historic(process, "operationStatus"));
        assertEquals("service CREATE operation finished with timeout", historic(process, "operationContent"));
        assertEquals("false", historic(process, "isAllFinished"));
    }

    private ProcessInstance startProcess(int timeout) {
        return engine.getRuntimeService().startProcessInstanceByKey(PROCESS,
                Map.of("serviceInstanceId", "service-id", "operationId", "operation-id", "successConditions",
                        new ArrayList<>(List.of("COMPLETED")), "errorConditions", new ArrayList<>(List.of("ERROR")),
                        "timeOut", String.valueOf(timeout), "mso.adapters.openecomp.db.endpoint", endpoint));
    }

    private Object historic(ProcessInstance process, String variable) {
        var historic = engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(process.getId()).variableName(variable).singleResult();
        assertNotNull(variable, historic);
        return historic.getValue();
    }
}
