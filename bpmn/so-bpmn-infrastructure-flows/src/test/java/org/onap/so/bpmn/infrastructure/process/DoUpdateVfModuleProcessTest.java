/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.engine.task.Task;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedConstruction;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.VfModule;
import org.onap.aai.domain.yang.VfModules;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUri;
import org.onap.so.bpmn.common.scripts.AaiUtil;

public class DoUpdateVfModuleProcessTest {
    private static final String PARENT = "DoUpdateVfModule";
    private static final String PREFIX = "DOUPVfMod_";
    private static final String PREPARE_INVENTORY = "PrepareUpdateAAIVfModule";
    private static final String CONFIRM_VOLUME = "ConfirmVolumeGroupTenant";
    private static final String UPDATE_MODULE = "UpdateAAIVfModule";
    private static final String UPDATE_VNF = "UpdateAAIGenericVnf";
    private static final String SDNC = "sdncAdapter";

    private ProcessEngine engine;

    @Before
    public void deployProductionUpdateWorkflow() throws Exception {
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName("DoUpdateVfModuleProcessTest-" + UUID.randomUUID());
        configuration.setJdbcUrl("jdbc:h2:mem:" + UUID.randomUUID())
                .setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP)
                .setHistory(ProcessEngineConfiguration.HISTORY_FULL).setJobExecutorActivate(false);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setJavaSerializationFormatEnabled(true);
        engine = configuration.buildProcessEngine();
        try (InputStream flow = getClass().getClassLoader().getResourceAsStream("subprocess/" + PARENT + ".bpmn")) {
            assertNotNull(flow);
            engine.getRepositoryService().createDeployment().addInputStream(PARENT + ".bpmn", flow).deploy();
        }
        deployBoundary(PREPARE_INVENTORY, false);
        deployBoundary(CONFIRM_VOLUME, false);
        deployBoundary(UPDATE_MODULE, false);
        deployBoundary(UPDATE_VNF, false);
        deployBoundary(SDNC, true);
    }

    @After
    public void closeProcessEngine() {
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void baseModuleWithoutVolumeSkipsInventoryLookupAndKeepsRollbackDisabled() {
        try (MockedConstruction<AAIResourcesClient> inventory = mockConstruction(AAIResourcesClient.class)) {
            String id = start(true, "", false);
            assertEquals(false, variable(id, "backoutOnFailure"));
            assertEquals("", variable(id, "baseVfModuleId"));
            assertTrue(inventory.constructed().isEmpty());
            assertEquals(0, calls(id, CONFIRM_VOLUME));
            assertEquals(1, calls(id, PREPARE_INVENTORY));
            assertTrue(sdncRequest().contains("<sdncadapter:SvcAction>changeassign</sdncadapter:SvcAction>"));
        }
    }

    @Test
    public void addonModuleWithVolumeFindsItsBaseAndConfirmsTenantBeforeSdnc() {
        List<AAIResourceUri> reads = new ArrayList<>();
        try (MockedConstruction<AAIResourcesClient> inventory = mockConstruction(AAIResourcesClient.class, (client,
                ignored) -> when(client.get(eq(GenericVnf.class), any(AAIResourceUri.class))).thenAnswer(call -> {
                    reads.add(call.getArgument(1));
                    return Optional.of(vnfWithBaseModule());
                })); MockedConstruction<AaiUtil> cloud = mockConstruction(AaiUtil.class, (client, ignored) -> {
                    when(client.createAaiUri(any(AAIUri.class))).thenReturn("https://aai.example/region");
                    when(client.getAAICloudReqion(any(), eq("https://aai.example/region"), eq("AAI"), eq("region-1")))
                            .thenReturn("volume-region");
                })) {
            String id = start(false, "volume-1", true);
            assertEquals(true, variable(id, "backoutOnFailure"));
            assertEquals("base-module", variable(id, "baseVfModuleId"));
            assertEquals("base-stack", variable(id, "baseVfModuleHeatStackId"));
            assertEquals(1, reads.size());
            assertTrue(reads.get(0).build().getPath().endsWith("/generic-vnf/vnf-1"));
            assertTrue(reads.get(0).build().getRawQuery().contains("depth=1"));
            assertEquals(1, calls(id, CONFIRM_VOLUME));
            assertEquals("volume-region", variable(id, "cloudRegionForVolume"));
            assertEquals(1, cloud.constructed().size());
            assertTrue(sdncRequest().contains("<sdncadapter:SvcAction>changeassign</sdncadapter:SvcAction>"));
            assertNull(engine.getRuntimeService().getVariable(id, "WorkflowException"));
        }
    }

    @Test
    public void missingGenericVnfModelFieldsSkipVnfUpdateAndStillUpdateModule() {
        ProcessInstance parent =
                engine.getRuntimeService().createProcessInstanceByKey(PARENT).startBeforeActivity("ScriptTask_14")
                        .setVariables(Map.of("prefix", PREFIX, PREFIX + "vnfInputs", "<vnf-inputs />", PREFIX + "vnfId",
                                "vnf-1", PREFIX + "vfModuleId", "module-1", "mso.workflow.sdncadapter.callback",
                                "https://callback.example/sdnc"))
                        .execute();
        String id = parent.getId();
        assertEquals(true, variable(id, "skipUpdateGenericVnf"));
        assertEquals(0, calls(id, UPDATE_VNF));
        assertEquals(1, calls(id, UPDATE_MODULE));
        assertTrue(sdncRequest().contains("<sdncadapter:SvcAction>activate</sdncadapter:SvcAction>"));
    }

    private String start(boolean base, String volumeGroup, boolean rollback) {
        String request = String.format("<vnf-request>\n"
                + "    <request-info><request-id>request-1</request-id></request-info>\n" + "    <vnf-inputs>\n"
                + "        <vnf-id>vnf-1</vnf-id><vf-module-id>module-1</vf-module-id>\n"
                + "        <vf-module-model-name>model-1</vf-module-model-name><service-id>service-type</service-id>\n"
                + "        <aic-cloud-region>region-1</aic-cloud-region><cloud-owner>CloudOwner</cloud-owner>\n"
                + "        <tenant-id>tenant-1</tenant-id><is-base-vf-module>%s</is-base-vf-module>\n"
                + "        <volume-group-id>%s</volume-group-id><backout-on-failure>%s</backout-on-failure>\n"
                + "    </vnf-inputs>\n" + "    <vnf-params />\n" + "</vnf-request>\n", base, volumeGroup, rollback);
        ProcessInstance parent = engine.getRuntimeService().startProcessInstanceByKey(PARENT,
                Map.of("DoUpdateVfModuleRequest", request, "mso-request-id", "request-1", "mso-service-instance-id",
                        "service-1", "mso.workflow.sdncadapter.callback", "https://callback.example/sdnc",
                        "isDebugLogEnabled", "false"));
        return parent.getId();
    }

    private Object variable(String parent, String name) {
        return engine.getRuntimeService().getVariable(parent, PREFIX + name);
    }

    private long calls(String id, String key) {
        return engine.getHistoryService().createHistoricProcessInstanceQuery().superProcessInstanceId(id)
                .processDefinitionKey(key).count();
    }

    private String sdncRequest() {
        Task waiting = engine.getTaskService().createTaskQuery().taskDefinitionKey("wait").singleResult();
        assertNotNull(waiting);
        return (String) engine.getRuntimeService().getVariable(waiting.getExecutionId(), "sdncAdapterWorkflowRequest");
    }

    private static GenericVnf vnfWithBaseModule() {
        VfModule base = new VfModule();
        base.setVfModuleId("base-module");
        base.setHeatStackId("base-stack");
        base.setIsBaseVfModule(true);
        VfModules modules = new VfModules();
        modules.getVfModule().add(base);
        GenericVnf vnf = new GenericVnf();
        vnf.setVfModules(modules);
        return vnf;
    }

    private void deployBoundary(String key, boolean wait) {
        var start = Bpmn.createExecutableProcess(key).startEvent();
        var model = wait ? start.userTask("wait").endEvent().done() : start.endEvent().done();
        engine.getRepositoryService().createDeployment().addModelInstance(key + ".bpmn", model).deploy();
    }
}
