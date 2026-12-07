/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * Copyright (C) 2017 Huawei Technologies Co., Ltd. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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
import static com.github.tomakehurst.wiremock.client.WireMock.notMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.history.HistoricVariableInstance;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.connect.plugin.impl.ConnectProcessEnginePlugin;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.onap.so.bpmn.core.WorkflowException;

public class CustomDeleteE2EServiceV2ProcessTest {
    private static final String PROCESS_KEY = "DoCustomDeleteE2EServiceInstanceV2";
    private static final String BPMN = "subprocess/" + PROCESS_KEY + ".bpmn";
    private static ProcessEngine engine;

    @BeforeClass
    public static void deployProductionBpmn() throws Exception {
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration()
                .setProcessEngineName("custom-delete-e2e-v2-" + UUID.randomUUID())
                .setJdbcUrl("jdbc:h2:mem:custom-delete-e2e-v2-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1")
                .setHistory(ProcessEngineConfiguration.HISTORY_FULL).setJobExecutorActivate(false);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setProcessEnginePlugins(List.of(new ConnectProcessEnginePlugin()));
        engine = configuration.buildProcessEngine();
        try (InputStream input = CustomDeleteE2EServiceV2ProcessTest.class.getClassLoader().getResourceAsStream(BPMN)) {
            assertNotNull(BPMN, input);
            byte[] original = input.readAllBytes();
            String deployment = engine.getRepositoryService().createDeployment()
                    .addInputStream(BPMN, new ByteArrayInputStream(original)).deploy().getId();
            try (InputStream deployed = engine.getRepositoryService().getResourceAsStream(deployment, BPMN)) {
                assertArrayEquals(original, deployed.readAllBytes());
            }
        }
    }

    @AfterClass
    public static void closeEngine() {
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void missingCallbackConfigurationTakesTheExistingWorkflowErrorRoute() {
        ProcessInstance process = engine.getRuntimeService().startProcessInstanceByKey(PROCESS_KEY,
                Map.of("serviceInstanceId", "service-1"));
        assertTrue(process.isEnded());
        assertEquals("DDELSI_", historic(process, "prefix"));
        WorkflowException exception = (WorkflowException) historic(process, "WorkflowException");
        assertNotNull(exception);
        assertEquals(2500, exception.getErrorCode());
        assertEquals(1, engine.getHistoryService().createHistoricActivityInstanceQuery()
                .processInstanceId(process.getId()).activityId("ScriptTask_0nha3pr").finished().count());
        assertNull(historic(process, "CVFMI_updateServiceOperStatusRequest"));
    }

    @Test
    public void finishedOperationPostsEncodedServiceIdentityAndStringProgress() {
        WireMockServer database = new WireMockServer(0);
        database.start();
        try {
            database.stubFor(
                    post(urlEqualTo("/requests-db")).willReturn(aResponse().withStatus(200).withBody("<ok/>")));
            String endpoint = database.baseUrl() + "/requests-db";
            ProcessInstance process = engine.getRuntimeService().createProcessInstanceByKey(PROCESS_KEY)
                    .setVariables(Map.of("serviceInstanceId", "service/1", "operationId", "operation-1",
                            "serviceInstanceName", "Customer A & B", "mso.adapters.openecomp.db.endpoint", endpoint,
                            "URN_mso_openecomp_adapters_db_endpoint", endpoint))
                    .startBeforeActivity("ScriptTask_1vlvb1r").execute();
            assertTrue(process.isEnded());
            assertEquals("100", historic(process, "progress"));
            assertEquals("End", historic(process, "operationStatus"));
            assertEquals("service%2F1", historic(process, "serviceInstanceId"));
            assertNull(historic(process, "WorkflowException"));
            database.verify(1,
                    postRequestedFor(urlEqualTo("/requests-db"))
                            .withRequestBody(matchingXPath("//*[local-name()='updateServiceOperationStatus']"))
                            .withRequestBody(matchingXPath("//*[local-name()='serviceId'][text()='service%2F1']"))
                            .withRequestBody(notMatching("(?s).*serviceName.*"))
                            .withRequestBody(matchingXPath("//*[local-name()='operationType'][text()='DELETE']"))
                            .withRequestBody(matchingXPath("//*[local-name()='progress'][text()='100']"))
                            .withRequestBody(matchingXPath("//*[local-name()='result'][text()='finished']")));
        } finally {
            database.stop();
        }
    }

    private Object historic(ProcessInstance instance, String name) {
        HistoricVariableInstance value = engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(instance.getId()).variableName(name).singleResult();
        return value == null ? null : value.getValue();
    }
}
