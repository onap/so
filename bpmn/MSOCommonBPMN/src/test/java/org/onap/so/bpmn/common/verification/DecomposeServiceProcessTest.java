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

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import com.github.tomakehurst.wiremock.junit.WireMockRule;
import java.util.Map;
import java.util.UUID;
import javax.script.ScriptEngineManager;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.impl.scripting.engine.DefaultScriptEngineResolver;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.junit.Rule;
import org.junit.Test;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.mock.FileUtil;

public class DecomposeServiceProcessTest {
    private static final String PROCESS = "DecomposeService";
    private static final String CATALOG_PATH = "/v2/serviceResources";

    @Rule
    public WireMockRule catalog = new WireMockRule(0);

    @Test
    public void deployedProcessLoadsAndDecomposesTheRequestedModelWithoutScripting() {
        String catalogResponse = FileUtil.readResourceFile("__files/decomposition/catalogDbResponse.json");
        catalog.stubFor(get(urlPathEqualTo(CATALOG_PATH)).withQueryParam("serviceModelUuid", equalTo("testModelUuid"))
                .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody(catalogResponse)));
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setJdbcUrl("jdbc:h2:mem:" + UUID.randomUUID());
        configuration.setHistory(ProcessEngineConfiguration.HISTORY_FULL);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setJavaSerializationFormatEnabled(true);
        configuration.setJobExecutorActivate(false);
        configuration.setEnableFetchScriptEngineFromProcessApplication(false);
        configuration.setScriptEngineResolver(new DefaultScriptEngineResolver(new ScriptEngineManager(null)));

        ProcessEngine engine = configuration.buildProcessEngine();
        try {
            engine.getRepositoryService().createDeployment()
                    .addClasspathResource("subprocess/BuildingBlock/DecomposeService.bpmn").deploy();
            ProcessInstance process = engine.getRuntimeService().startProcessInstanceByKey(PROCESS,
                    Map.of("serviceInstanceId", "service-1", "serviceModelInfo", "{\"modelUuid\":\"testModelUuid\"}",
                            "mso.catalog.db.endpoint", catalog.baseUrl(), "so.auth.username", "test-user",
                            "so.auth.password", "test-password"));

            assertEquals(1, engine.getHistoryService().createHistoricProcessInstanceQuery()
                    .processInstanceId(process.getId()).finished().count());
            assertNull(engine.getHistoryService().createHistoricVariableInstanceQuery()
                    .processInstanceId(process.getId()).variableName("WorkflowException").singleResult());
            ServiceDecomposition result = (ServiceDecomposition) engine.getHistoryService()
                    .createHistoricVariableInstanceQuery().processInstanceId(process.getId())
                    .variableName("serviceDecomposition").singleResult().getValue();
            assertEquals("service-1", result.getServiceInstance().getInstanceId());
            assertEquals("testModelUuid", result.getModelInfo().getModelUuid());
            assertEquals("testNetworkType", result.getNetworkResources().get(0).getNetworkType());
            catalog.verify(1, getRequestedFor(urlPathEqualTo(CATALOG_PATH)).withQueryParam("serviceModelUuid",
                    equalTo("testModelUuid")));
        } finally {
            engine.close();
        }
    }
}
