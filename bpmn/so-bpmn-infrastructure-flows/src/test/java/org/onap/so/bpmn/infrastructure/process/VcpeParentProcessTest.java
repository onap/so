/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ Copyright (C) 2017 AT&T Intellectual
 * Property. All rights reserved. ================================================================================
 * Modifications Copyright (c) 2019 Samsung
 * ================================================================================ Licensed under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except in compliance with the License. You may obtain a copy
 * of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 * ============LICENSE_END=========================================================
 */
package org.onap.so.bpmn.infrastructure.process;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;
import jakarta.ws.rs.NotFoundException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.history.HistoricVariableInstance;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.repository.DeploymentBuilder;
import org.camunda.bpm.engine.repository.ProcessDefinition;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.connect.plugin.impl.ConnectProcessEnginePlugin;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.mockito.MockedConstruction;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;

public class VcpeParentProcessTest {
    private static final String REQUEST = "{\n" + "  \"requestDetails\": {\n"
            + "    \"requestInfo\": {\"instanceName\": \"vCPE example\", \"source\": \"VID\", \"suppressRollback\": false},\n"
            + "    \"subscriberInfo\": {\"globalSubscriberId\": \"customer-1\"},\n"
            + "    \"cloudConfiguration\": {\"lcpCloudRegionId\": \"owner_region\", \"tenantId\": \"tenant-1\"},\n"
            + "    \"modelInfo\": {\"modelInvariantId\": \"model-1\"},\n" + "    \"requestParameters\": {\n"
            + "      \"subscriptionServiceType\": \"vCPE\",\n" + "      \"userParams\": [\n"
            + "        {\"name\":\"Customer_Location\",\"value\":{\"location\":\"north\"}},\n"
            + "        {\"name\":\"Homing_Solution\",\"value\":\"oof\"},\n"
            + "        {\"name\":\"VfModuleNames\",\"value\":[{\"VfModuleModelInvariantUuid\":\"vf-1\",\"VfModuleName\":\"module-a\"}]}\n"
            + "      ]\n" + "    }\n" + "  }\n" + "}\n";
    private static final List<String> PROCESS_KEYS = List.of("CreateVcpeResCustService", "CreateVcpeResCustServiceV2",
            "CreateVcpeResCustService_simplified", "DeleteVcpeResCustService");
    private static ProcessEngine engine;

    @BeforeClass
    public static void deployProductionParents() throws Exception {
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration()
                .setProcessEngineName("vcpe-parent-" + UUID.randomUUID())
                .setJdbcUrl("jdbc:h2:mem:vcpe-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1")
                .setHistory(ProcessEngineConfiguration.HISTORY_FULL).setJobExecutorActivate(false);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setProcessEnginePlugins(List.of(new ConnectProcessEnginePlugin()));
        configuration.setBeans(Map.of("UrnPropertiesReader", new UrnPropertiesReader()));
        engine = configuration.buildProcessEngine();
        DeploymentBuilder deployment = engine.getRepositoryService().createDeployment();
        for (String key : PROCESS_KEYS) {
            String path = "process/" + key + ".bpmn";
            byte[] original = productionResource(path);
            deployment.addString(path, new String(original, StandardCharsets.UTF_8));
        }
        deployment.addString("DecomposeService.bpmn",
                fixture("DecomposeService",
                        "<userTask id=\"awaitTest\"/>\n"
                                + "<sequenceFlow id=\"waitForTest\" sourceRef=\"start\" targetRef=\"awaitTest\"/>\n"
                                + "<sequenceFlow id=\"finish\" sourceRef=\"awaitTest\" targetRef=\"end\"/>\n"));
        for (String key : List.of("CompleteMsoProcess", "DoDeleteServiceInstance", "DoDeleteAllottedResourceBRG",
                "DoDeleteAllottedResourceTXC")) {
            deployment.addString(key + ".bpmn", immediateFixture(key));
        }
        deployment.deploy();
    }

    @AfterClass
    public static void closeEngine() {
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void createRoutesIntakeToDecompositionAndCompletesAfterPonr() throws Exception {
        verifyCreate("CreateVcpeResCustService");
    }

    @Test
    public void createV2RoutesIntakeToDecompositionAndCompletesAfterPonr() throws Exception {
        verifyCreate("CreateVcpeResCustServiceV2");
    }

    @Test
    public void simplifiedCreateRoutesIntakeToDecompositionAndCompletesAfterPonr() throws Exception {
        verifyCreate("CreateVcpeResCustService_simplified");
    }

    @Test
    public void deleteAcknowledgesAndCompletesAtTheProductionBoundary() throws Exception {
        String key = "DeleteVcpeResCustService";
        assertDeployed(key);
        AAIResultWrapper result = mock(AAIResultWrapper.class);
        when(result.getRelationships()).thenReturn(Optional.empty());
        ProcessInstance completed;
        try (MockedConstruction<AAIResourcesClient> inventory =
                mockConstruction(AAIResourcesClient.class, (client, context) -> {
                    when(client.exists(any(AAIResourceUri.class))).thenReturn(true);
                    when(client.get(any(AAIResourceUri.class), eq(NotFoundException.class))).thenReturn(result);
                })) {
            completed = engine.getRuntimeService().startProcessInstanceByKey(key, Map.of("bpmnRequest", REQUEST,
                    "mso-request-id", "delete-1", "serviceInstanceId", "service-1", "isAsyncProcess", true));
            assertEquals(1, inventory.constructed().size());
        }
        assertEquals("202", historic(completed.getId(), key + "ResponseCode"));
        assertEquals("service-1", historic(completed.getId(), "serviceInstanceId"));
        assertEquals(0, historic(completed.getId(), "DVRCS_vnfsCount"));
        assertNull(historic(completed.getId(), "WorkflowException"));
        assertEquals(Boolean.TRUE, historic(completed.getId(), key + "SuccessIndicator"));
        assertEquals(Boolean.TRUE, historic(completed.getId(), "DVRCS_Success"));
        String completion = (String) historic(completed.getId(), "DVRCS_CompleteMsoProcessRequest");
        assertTrue(completion.contains("<action>DELETE</action>"));
        assertTrue(completion.contains("<request-id>delete-1</request-id>"));
    }

    private void verifyCreate(String key) throws Exception {
        assertDeployed(key);
        ProcessInstance process = engine.getRuntimeService().startProcessInstanceByKey(key,
                Map.of("bpmnRequest", REQUEST, "mso-request-id", "create-1", "serviceInstanceId", "service/1",
                        "aai.workflowAaiDistributionDelay", "PT1S", "isAsyncProcess", true));
        ProcessInstance decomposition = engine.getRuntimeService().createProcessInstanceQuery()
                .superProcessInstanceId(process.getId()).processDefinitionKey("DecomposeService").singleResult();
        assertNotNull(decomposition);
        try {
            assertEquals("202", engine.getRuntimeService().getVariable(process.getId(), key + "ResponseCode"));
            assertEquals("service%2F1", engine.getRuntimeService().getVariable(process.getId(), "serviceInstanceId"));
            assertEquals("customer-1", engine.getRuntimeService().getVariable(process.getId(), "globalCustomerId"));
            assertEquals("owner", engine.getRuntimeService().getVariable(process.getId(), "cloudOwner"));
            assertEquals("region", engine.getRuntimeService().getVariable(process.getId(), "cloudRegionId"));
            assertEquals(Map.of("location", "north"),
                    engine.getRuntimeService().getVariable(process.getId(), "customerLocation"));
            assertEquals(Map.of("vf-1", "module-a"),
                    engine.getRuntimeService().getVariable(process.getId(), "vfModuleNames"));
            assertEquals("{\"modelInvariantId\":\"model-1\"}",
                    engine.getRuntimeService().getVariable(decomposition.getId(), "serviceModelInfo"));
        } finally {
            engine.getRuntimeService().deleteProcessInstance(process.getId(), "end of intake scenario");
        }

        ProcessInstance completed = engine.getRuntimeService().createProcessInstanceByKey(key)
                .setVariables(Map.of("source", "VID", "mso-request-id", "create-1", "serviceInstanceId", "service/1"))
                .startBeforeActivity("setPONR_ScriptTask").execute();
        assertNull(historic(completed.getId(), "WorkflowException"));
        assertEquals(Boolean.TRUE, historic(completed.getId(), "PONR"));
        assertEquals(Boolean.TRUE, historic(completed.getId(), "CreateVcpeResCustServiceSuccessIndicator"));
        assertEquals(Boolean.TRUE, historic(completed.getId(), "CVRCS_Success"));
        String completion = (String) historic(completed.getId(), "CVRCS_CompleteMsoProcessRequest");
        MsoUtils xml = new MsoUtils();
        assertEquals("CREATE", xml.getNodeText(completion, "action"));
        assertEquals("service/1", xml.getNodeText(completion, "serviceInstanceId"));
    }

    private static String immediateFixture(String key) {
        return fixture(key, "<sequenceFlow id=\"flow\" sourceRef=\"start\" targetRef=\"end\"/>");
    }

    private static String fixture(String key, String flow) {
        return String.format(
                "<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" targetNamespace=\"so:test\">\n"
                        + "  <process id=\"%s\" isExecutable=\"true\">\n" + "    <startEvent id=\"start\"/>\n"
                        + "    %s\n" + "    <endEvent id=\"end\"/>\n" + "  </process>\n" + "</definitions>\n",
                key, flow);
    }

    private static byte[] productionResource(String path) throws Exception {
        try (InputStream input = VcpeParentProcessTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(path, input);
            return input.readAllBytes();
        }
    }

    private void assertDeployed(String key) throws Exception {
        String path = "process/" + key + ".bpmn";
        ProcessDefinition definition =
                engine.getRepositoryService().createProcessDefinitionQuery().processDefinitionKey(key).singleResult();
        assertNotNull(definition);
        try (InputStream input = engine.getRepositoryService().getResourceAsStream(definition.getDeploymentId(),
                definition.getResourceName())) {
            assertArrayEquals(productionResource(path), input.readAllBytes());
        }
    }

    private Object historic(String processId, String name) {
        HistoricVariableInstance value = engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(processId).variableName(name).singleResult();
        return value == null ? null : value.getValue();
    }
}
