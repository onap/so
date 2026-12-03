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

package org.onap.so.bpmn.common.verification;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.history.HistoricVariableInstance;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.GenericVnfs;
import org.onap.aai.domain.yang.VfModule;
import org.onap.aai.domain.yang.VfModules;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.UrnPropertiesReader;

public class VfModuleInventoryCreateProcessTest {
    private static final String KEY = "CreateAAIVfModule";
    private static ProcessEngine engine;
    private final List<GenericVnf> vnfs = new ArrayList<>();
    private final List<VfModule> modules = new ArrayList<>();
    private MockedConstruction<AAIResourcesClient> inventory;
    private MockedStatic<UrnPropertiesReader> properties;

    @BeforeClass
    public static void deployProductionBpmn() throws Exception {
        String engineName = "vf-module-inventory-create-" + UUID.randomUUID();
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName(engineName);
        configuration.setJdbcUrl("jdbc:h2:mem:" + engineName + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
        configuration.setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP);
        configuration.setHistory(ProcessEngineConfiguration.HISTORY_FULL);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setJavaSerializationFormatEnabled(true);
        configuration.setJobExecutorActivate(false);
        engine = configuration.buildProcessEngine();
        String path = "subprocess/" + KEY + ".bpmn";
        try (InputStream input = VfModuleInventoryCreateProcessTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(path, input);
            engine.getRepositoryService().createDeployment()
                    .addInputStream(path, new ByteArrayInputStream(input.readAllBytes())).deploy();
        }
    }

    @AfterClass
    public static void closeEngine() {
        if (engine != null) {
            engine.close();
        }
    }

    @Before
    public void stubInventory() {
        properties = mockStatic(UrnPropertiesReader.class);
        properties.when(() -> UrnPropertiesReader.getVariable("mso.workflow.global.default.aai.version"))
                .thenReturn("24");
        properties.when(() -> UrnPropertiesReader.getVariable("mso.workflow.global.default.aai.namespace"))
                .thenReturn("http://org.onap.aai.inventory/");
        inventory = mockConstruction(AAIResourcesClient.class, (client, context) -> {
            when(client.getFirst(eq(GenericVnfs.class), eq(GenericVnf.class), any(AAIPluralResourceUri.class)))
                    .thenReturn(Optional.empty());
            when(client.get(eq(GenericVnf.class), any(AAIResourceUri.class))).thenReturn(Optional.of(existingVnf()));
            doAnswer(call -> {
                AAIResourceUri uri = call.getArgument(0);
                Object payload = call.getArgument(1);
                if (payload instanceof GenericVnf) {
                    GenericVnf vnf = (GenericVnf) payload;
                    assertTrue(uri.build().getPath().endsWith("/generic-vnf/" + vnf.getVnfId()));
                    vnfs.add(vnf);
                } else {
                    VfModule module = (VfModule) payload;
                    assertTrue(uri.build().getPath().endsWith("/vf-module/" + module.getVfModuleId()));
                    modules.add(module);
                }
                return null;
            }).when(client).create(any(AAIResourceUri.class), any());
        });
    }

    @After
    public void restoreInventoryBoundary() {
        try {
            if (inventory != null) {
                inventory.close();
            }
        } finally {
            if (properties != null) {
                properties.close();
            }
        }
    }

    @Test
    public void baseModuleCreatesItsVnfAndReturnsTheLegacyPayload() {
        ProcessInstance flow = start(Map.of("isBaseVfModule", "true", "isVidRequest", "false"));
        assertEquals(1, vnfs.size());
        String vnfId = vnfs.get(0).getVnfId();
        assertNotNull(vnfId);
        assertCreated(flow, vnfId, 0, true);
        String response = (String) historic(flow, "CreateAAIVfModuleResponse");
        assertNull(new MsoUtils().getNodeText(response, "vnf-name"));
    }

    @Test
    public void addonModuleFillsTheLowestIndexForItsModelAndReturnsTheInventoryVnfName() {
        ProcessInstance flow = start(Map.of("vnfId", "existing-vnf", "isBaseVfModule", "false"));
        assertTrue(vnfs.isEmpty());
        assertCreated(flow, "existing-vnf", 1, false);
        String response = (String) historic(flow, "CreateAAIVfModuleResponse");
        assertEquals("inventory-name", new MsoUtils().getNodeText(response, "vnf-name"));
    }

    private ProcessInstance start(Map<String, Object> input) {
        Map<String, Object> variables = new HashMap<>(input);
        variables.put("vnfName", "request-name");
        variables.put("newVfModuleId", "module-1");
        variables.put("vfModuleName", "customer-module");
        variables.put("personaModelId", "model-1");
        variables.put("personaModelVersion", "version-1");
        return engine.getRuntimeService().startProcessInstanceByKey(KEY, variables);
    }

    private void assertCreated(ProcessInstance flow, String vnfId, int index, boolean base) {
        assertTrue(flow.isEnded());
        assertNull(historic(flow, "WorkflowException"));
        assertEquals(1, modules.size());
        VfModule module = modules.get(0);
        assertEquals(Integer.valueOf(index), module.getModuleIndex());
        assertEquals(Boolean.valueOf(base), module.isIsBaseVfModule());
        assertEquals("model-1", module.getModelInvariantId());
        assertEquals("version-1", module.getModelVersionId());
        assertEquals(Integer.valueOf(201), historic(flow, "CAAIVfMod_createVfModuleResponseCode"));
        RollbackData rollback = (RollbackData) historic(flow, "RollbackData");
        assertEquals(vnfId, rollback.get("VFMODULE", "vnfId"));
        assertEquals("module-1", rollback.get("VFMODULE", "vfModuleId"));
        assertEquals("customer-module", rollback.get("VFMODULE", "vfModuleName"));
        String response = (String) historic(flow, "CreateAAIVfModuleResponse");
        MsoUtils xml = new MsoUtils();
        assertEquals(vnfId, xml.getNodeText(response, "vnf-id"));
        assertEquals("module-1", xml.getNodeText(response, "vf-module-id"));
        assertEquals(Integer.toString(index), xml.getNodeText(response, "vf-module-index"));
    }

    private static GenericVnf existingVnf() {
        GenericVnf vnf = new GenericVnf();
        vnf.setVnfId("existing-vnf");
        vnf.setVnfName("inventory-name");
        vnf.setModelInvariantId("vnf-model");
        VfModules modules = new VfModules();
        modules.getVfModule().add(module("matching-0", "model-1", 0));
        modules.getVfModule().add(module("matching-2", "model-1", 2));
        modules.getVfModule().add(module("unrelated-1", "other-model", 1));
        vnf.setVfModules(modules);
        return vnf;
    }

    private static VfModule module(String id, String model, int index) {
        VfModule module = new VfModule();
        module.setVfModuleId(id);
        module.setVfModuleName(id);
        module.setModelInvariantId(model);
        module.setModuleIndex(index);
        return module;
    }

    private Object historic(ProcessInstance flow, String name) {
        HistoricVariableInstance value = engine.getHistoryService().createHistoricVariableInstanceQuery()
                .processInstanceId(flow.getId()).variableName(name).singleResult();
        return value == null ? null : value.getValue();
    }
}
