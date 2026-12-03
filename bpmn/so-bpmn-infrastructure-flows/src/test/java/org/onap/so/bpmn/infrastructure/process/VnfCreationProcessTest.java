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
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.model.bpmn.instance.ScriptTask;
import org.camunda.bpm.model.bpmn.instance.ServiceTask;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.so.bpmn.common.scripts.CatalogDbUtils;
import org.onap.so.bpmn.common.scripts.CatalogDbUtilsFactory;
import org.onap.so.bpmn.common.util.OofInfraUtils;
import org.onap.so.bpmn.common.verification.WorkflowPersistenceSupport;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.ModuleResource;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.infrastructure.aai.groovyflows.AAICreateResources;

public class VnfCreationProcessTest extends WorkflowPersistenceSupport {
    private static final String PROCESS = "CreateVnfInfra";

    @Before
    public void deployProductionProcess() throws Exception {
        String path = "process/CreateVnfInfra.bpmn";
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(path)) {
            assertNotNull(path, input);
            engine.getRepositoryService().createDeployment().addInputStream(path, input)
                    .addModelInstance("createVnf.bpmn",
                            Bpmn.createExecutableProcess("DoCreateVnf").startEvent().serviceTask()
                                    .camundaClass(CaptureVnfInputs.class.getName()).endEvent().done())
                    .addModelInstance("completion.bpmn",
                            Bpmn.createExecutableProcess("CompleteMsoProcess").startEvent().endEvent().done())
                    .addModelInstance("fallout.bpmn",
                            Bpmn.createExecutableProcess("FalloutHandler").startEvent().endEvent().done())
                    .deploy();
        }
    }

    @Test
    public void usesJavaTasks() {
        var definition = engine.getRepositoryService().createProcessDefinitionQuery().processDefinitionKey(PROCESS)
                .singleResult();
        var model = engine.getRepositoryService().getBpmnModelInstance(definition.getId());
        assertTrue(model.getModelElementsByType(ScriptTask.class).isEmpty());
        assertTrue(model.getModelElementById("initialization") instanceof ServiceTask);
        assertTrue(model.getModelElementById("processError") instanceof ServiceTask);
    }

    @Test
    public void createsVnfWithTypedCatalogDataAndCallsCompletion() {
        CatalogDbUtils catalog = catalog();
        try (var factory = mockConstruction(CatalogDbUtilsFactory.class,
                (mock, context) -> when(mock.create()).thenReturn(catalog));
                var inventory = mockConstruction(AAICreateResources.class)) {
            ProcessInstance instance = start(request(true));
            assertEquals(2, inventory.constructed().size());
            verify(inventory.constructed().get(0)).createAAIPlatform("platform", "vnf-1");
            verify(inventory.constructed().get(1)).createAAILineOfBusiness("lob", "vnf-1");
            verify(catalog).getAllVnfsByVnfModelCustomizationUuid(any(DelegateExecution.class), eq("custom"), eq("v2"));

            assertEquals("202", value(instance, "CreateVnfInfraResponseCode"));
            JSONObject response = new JSONObject((String) value(instance, "CreateVnfInfraResponse"));
            assertEquals("vnf-1", response.getJSONObject("requestReferences").getString("instanceId"));
            assertEquals("request-1", response.getJSONObject("requestReferences").getString("requestId"));
            assertEquals("Success", value(instance, "WorkflowResponse"));
            assertNull(value(instance, "WorkflowException"));
            assertTrue(((String) value(instance, "CREVI_completionHandlerRequest")).contains("<vnfId>vnf-1</vnfId>"));

            var child = engine.getHistoryService().createHistoricProcessInstanceQuery()
                    .superProcessInstanceId(instance.getId()).processDefinitionKey("DoCreateVnf").singleResult();
            assertNotNull(child);
            assertEquals("type", value(child.getId(), "receivedNfType"));
            assertEquals("role", value(child.getId(), "receivedNfRole"));
            assertEquals("vnf-1", value(child.getId(), "receivedVnfId"));
            assertEquals(1, activities(instance, "callCompletionHandler"));
            assertEquals(0, activities(instance, "callFalloutHandler"));
        }
    }

    @Test
    public void missingPlatformCallsFalloutAfterAcknowledgingCreation() {
        CatalogDbUtils catalog = catalog();
        try (var factory = mockConstruction(CatalogDbUtilsFactory.class,
                (mock, context) -> when(mock.create()).thenReturn(catalog));
                var inventory = mockConstruction(AAICreateResources.class)) {
            ProcessInstance instance = start(request(false));
            assertTrue(inventory.constructed().isEmpty());
            assertEquals("202", value(instance, "CreateVnfInfraResponseCode"));
            WorkflowException error = (WorkflowException) value(instance, "WorkflowException");
            assertEquals(7000, error.getErrorCode());
            assertTrue(error.getErrorMessage().contains("platformName was not found"));
            assertTrue(((String) value(instance, "CREVI_falloutRequest")).contains("request-1"));
            assertEquals(1, activities(instance, "callFalloutHandler"));
            assertEquals(0, activities(instance, "callCompletionHandler"));
        }
    }

    @Test
    public void childCreatesAndConnectsInventoryBeforeRecordingRollbackEligibility() throws Exception {
        String path = "subprocess/DoCreateVnf.bpmn";
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(path)) {
            assertNotNull(path, input);
            engine.getRepositoryService().createDeployment().addInputStream(path, input).deploy();
        }

        String serviceLink = "/business/customers/customer/customer/service-subscriptions/service-subscription/"
                + "subscription/service-instances/service-instance/service-1";
        String lookup =
                "{\"results\":[{\"resource-type\":\"service-instance\",\"resource-link\":\"http://inventory.example/aai/v24"
                        + serviceLink + "\"}]}";
        List<Map<String, String>> payloads = new ArrayList<>();
        List<String> connections = new ArrayList<>();
        try (var homing = mockConstruction(OofInfraUtils.class);
                var inventory = mockConstruction(AAIResourcesClient.class, (client, ignored) -> {
                    when(client.exists(any(AAIResourceUri.class))).thenReturn(true);
                    when(client.get(any(AAIResourceUri.class), any())).thenReturn(new AAIResultWrapper(lookup));
                    doAnswer(call -> {
                        payloads.add(call.getArgument(1));
                        return null;
                    }).when(client).create(any(AAIResourceUri.class), anyMap());
                    doAnswer(call -> {
                        AAIResourceUri target = call.getArgument(1);
                        connections.add(target.build().getPath());
                        return null;
                    }).when(client).connect(any(AAIResourceUri.class), any(AAIResourceUri.class));
                })) {
            VnfResource model = new VnfResource();
            model.setNfRole("role");
            model.setNfType("type");
            ProcessInstance instance = engine.getRuntimeService().startProcessInstanceByKey("DoCreateVnf",
                    Map.of("vnfId", "vnf-1", "vnfName", "new-vnf", "serviceInstanceId", "service-1", "msoRequestId",
                            "request-1", "vnfResourceDecomposition", model, "mso.workflow.sdncadapter.callback",
                            "http://callback.example"));
            assertNull(value(instance, "WorkflowException"));
            assertEquals(1, payloads.size());
            assertEquals("vnf-1", payloads.get(0).get("vnf-id"));
            assertEquals("new-vnf", payloads.get(0).get("vnf-name"));
            assertEquals("role", payloads.get(0).get("nf-role"));
            assertEquals("type", payloads.get(0).get("nf-type"));
            assertEquals(List.of(serviceLink), connections);
            RollbackData rollback = (RollbackData) value(instance, "rollbackData");
            assertEquals("vnf-1", rollback.get("VNF", "vnfId"));
            assertEquals("true", rollback.get("VNF", "rollbackVnfCreate"));
            assertEquals(Boolean.FALSE, value(instance, "SDNCInteractionEnabled"));
            assertEquals(0, activities(instance, "callSDNCAdapterVNFTopologyAssign"));
            assertEquals(1, activities(instance, "EndEvent_3"));
        }
    }

    @Test
    public void macroCreatesTheBaseAndEachEligibleAddonAndCollectsRollbackData() throws Exception {
        String path = "subprocess/DoCreateVnfAndModules.bpmn";
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(path)) {
            assertNotNull(path, input);
            engine.getRepositoryService().createDeployment().addInputStream(path, input)
                    .addModelInstance("createModule.bpmn",
                            Bpmn.createExecutableProcess("DoCreateVfModule").startEvent().serviceTask()
                                    .camundaClass(CaptureModuleRollback.class.getName()).endEvent().done())
                    .addModelInstance("macroRollback.bpmn", Bpmn
                            .createExecutableProcess("DoCreateVnfAndModulesRollback").startEvent().endEvent().done())
                    .deploy();
        }

        VnfResource vnf = new VnfResource();
        ModelInfo vnfModel = new ModelInfo();
        vnfModel.setModelInstanceName("vnf");
        vnf.setModelInfo(vnfModel);
        vnf.addVfModule(module("addon", false, 1));
        vnf.addVfModule(module("base", true, 1));
        vnf.addVfModule(module("optional", false, 0));
        ServiceDecomposition decomposition = new ServiceDecomposition();
        ModelInfo service = new ModelInfo();
        service.setModelName("catalog-service");
        decomposition.setModelInfo(service);
        decomposition.setVnfResources(List.of(vnf));

        ProcessInstance instance = engine.getRuntimeService().startProcessInstanceByKey("DoCreateVnfAndModules",
                Map.of("vnfId", "vnf-1", "msoRequestId", "macro-1", "delayMS", "0", "serviceDecomposition",
                        decomposition, "vfModuleNames",
                        Map.of("base", "base-name", "addon", "addon-name", "optional", "unused-name")));
        assertNull(value(instance, "WorkflowException"));
        assertEquals(1, activities(instance, "CreateVNF"));
        assertEquals(1, activities(instance, "CreateBaseVfModule"));
        assertEquals(1, activities(instance, "CreateAddOnVfModule"));
        assertEquals(0, activities(instance, "GenerateBaseModuleName"));
        assertEquals(0, activities(instance, "GenerateAddOnModuleName"));
        assertEquals(2, value(instance, "addOnModulesToDeploy"));
        assertEquals(2, value(instance, "addOnModulesDeployed"));
        assertEquals(1, value(instance, "numOfCreatedAddOnModules"));
        RollbackData rollback = (RollbackData) value(instance, "rollbackData");
        assertEquals("base-name", rollback.get("VFMODULE_BASE", "vfModuleName"));
        assertEquals("addon-name", rollback.get("VFMODULE_ADDON_1", "vfModuleName"));
        assertEquals("1", rollback.get("VNFANDMODULES", "numOfCreatedAddOnModules"));
    }

    private static ModuleResource module(String id, boolean base, int initialCount) {
        ModelInfo info = new ModelInfo();
        info.setModelInvariantUuid(id);
        ModuleResource module = new ModuleResource();
        module.setModelInfo(info);
        module.setVfModuleLabel(id);
        module.setIsBase(base);
        module.setInitialCount(initialCount);
        return module;
    }

    private CatalogDbUtils catalog() {
        CatalogDbUtils catalog = mock(CatalogDbUtils.class);
        JSONArray result = new JSONArray().put(new JSONObject().put("nfType", "type").put("nfRole", "role"));
        when(catalog.getAllVnfsByVnfModelCustomizationUuid(any(DelegateExecution.class), eq("custom"), eq("v2")))
                .thenReturn(result);
        return catalog;
    }

    private ProcessInstance start(String request) {
        Map<String, Object> input = new HashMap<>();
        input.put("bpmnRequest", request);
        input.put("mso-request-id", "request-1");
        input.put("serviceInstanceId", "service-1");
        input.put("vnfType", "vnf-type");
        input.put("testVnfId", "vnf-1");
        input.put("isAsyncProcess", true);
        input.put("mso.workflow.sdncadapter.callback", "http://callback.example");
        ProcessInstance instance = engine.getRuntimeService().startProcessInstanceByKey(PROCESS, input);
        assertEquals(0,
                engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(instance.getId()).count());
        return instance;
    }

    private String request(boolean withPlatform) {
        JSONObject details = new JSONObject().put("modelInfo", new JSONObject().put("modelCustomizationUuid", "custom"))
                .put("requestInfo", new JSONObject().put("instanceName", "new-vnf").put("source", "VID"))
                .put("lineOfBusiness", new JSONObject().put("lineOfBusinessName", "lob"));
        if (withPlatform) {
            details.put("platform", new JSONObject().put("platformName", "platform"));
        }
        return new JSONObject().put("requestDetails", details).toString();
    }

    private Object value(ProcessInstance process, String variable) {
        return value(process.getId(), variable);
    }

    private Object value(String processId, String variable) {
        var value = engine.getHistoryService().createHistoricVariableInstanceQuery().processInstanceId(processId)
                .variableName(variable).singleResult();
        return value == null ? null : value.getValue();
    }

    private long activities(ProcessInstance process, String activity) {
        return engine.getHistoryService().createHistoricActivityInstanceQuery().processInstanceId(process.getId())
                .activityId(activity).finished().count();
    }

    public static final class CaptureModuleRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            RollbackData rollback = new RollbackData();
            rollback.put("VFMODULE", "vfModuleName", (String) execution.getVariable("vfModuleName"));
            execution.setVariable("rollbackData", rollback);
        }
    }

    public static final class CaptureVnfInputs implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            VnfResource model = (VnfResource) execution.getVariable("vnfResourceDecomposition");
            execution.setVariable("receivedNfType", model.getNfType());
            execution.setVariable("receivedNfRole", model.getNfRole());
            execution.setVariable("receivedVnfId", execution.getVariable("vnfId"));
        }
    }
}
