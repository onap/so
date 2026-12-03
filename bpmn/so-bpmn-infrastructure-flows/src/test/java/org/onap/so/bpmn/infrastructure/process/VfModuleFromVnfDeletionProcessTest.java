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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.model.bpmn.instance.ScriptTask;
import org.camunda.bpm.model.bpmn.instance.ServiceTask;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedConstruction;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.NetworkPolicies;
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.aai.domain.yang.VfModule;
import org.onap.aai.domain.yang.VfModules;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.so.bpmn.common.verification.WorkflowPersistenceSupport;
import org.onap.so.bpmn.core.WorkflowException;

public class VfModuleFromVnfDeletionProcessTest extends WorkflowPersistenceSupport {
    private static final String PROCESS = "DoDeleteVfModuleFromVnf";
    private static final String BASE_MODULE = "base-module";
    private static final String ADDON_MODULE = "addon-module";
    private static final String POLICY_FQDN = "domain:network:policy";
    private final List<String> inventoryCalls = new ArrayList<>();
    private MockedConstruction<AAIResourcesClient> clients;

    @Before
    public void deployDeletionProcessAndStubRemoteAdapters() throws Exception {
        String resource = "subprocess/" + PROCESS + ".bpmn";
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(resource, input);
            engine.getRepositoryService().createDeployment().addInputStream(resource, input).deploy();
        }
        deployStub("sdncAdapter", SdncAdapter.class);
        deployStub("openstackAdapterTask", OpenstackAdapter.class);
        deployStub("DeleteAAIVfModule", InventoryAdapter.class);

        clients = mockConstruction(AAIResourcesClient.class, (client, context) -> {
            when(client.get(eq(GenericVnf.class), any(AAIResourceUri.class))).thenAnswer(call -> {
                AAIResourceUri uri = call.getArgument(1);
                assertTrue(uri.build().getPath(), uri.build().getPath().endsWith("/generic-vnf/vnf-id"));
                assertTrue(uri.build().getQuery(), uri.build().getQuery().contains("depth=1"));
                inventoryCalls.add("GET VNF");
                return Optional.of(inventory());
            });
            when(client.get(eq(NetworkPolicies.class), any(AAIPluralResourceUri.class))).thenAnswer(call -> {
                AAIPluralResourceUri uri = call.getArgument(1);
                assertTrue(uri.build().getQuery(),
                        uri.build().getQuery().contains("network-policy-fqdn=" + POLICY_FQDN));
                inventoryCalls.add("GET POLICY");
                NetworkPolicies policies = new NetworkPolicies();
                NetworkPolicy policy = new NetworkPolicy();
                policy.setNetworkPolicyId("policy-id");
                policies.getNetworkPolicy().add(policy);
                return Optional.of(policies);
            });
            doAnswer(call -> {
                AAIResourceUri uri = call.getArgument(0);
                assertTrue(uri.build().getPath(), uri.build().getPath().endsWith("/network-policy/policy-id"));
                inventoryCalls.add("DELETE POLICY");
                return null;
            }).when(client).delete(any(AAIResourceUri.class));
        });
    }

    @After
    public void closeInventoryStubs() {
        if (clients != null) {
            clients.close();
        }
    }

    @Test
    public void productionModelBindsAllOriginalScriptTaskIds() {
        String definition = engine.getRepositoryService().createProcessDefinitionQuery().processDefinitionKey(PROCESS)
                .singleResult().getId();
        var model = engine.getRepositoryService().getBpmnModelInstance(definition);
        assertTrue(model.getModelElementsByType(ScriptTask.class).isEmpty());
        long bound = model.getModelElementsByType(ServiceTask.class).stream().map(ServiceTask::getCamundaClass)
                .filter(name -> name != null && name.contains("." + PROCESS + "$")).count();
        assertEquals(11, bound);
    }

    @Test
    public void baseModuleWithAddonStopsBeforeAnyAdapterCall() {
        ProcessInstance process = start(BASE_MODULE);
        rejected(process, "Cannot delete VF Module '" + BASE_MODULE
                + "'since it is the base VF Module and it's not the only VF Module in Generic VNF 'vnf-id'");
    }

    @Test
    public void missingModuleStopsBeforeAnyAdapterCall() {
        ProcessInstance process = start("missing-module");
        rejected(process, "VF Module 'missing-module' does not exist in Generic VNF 'vnf-id'");
    }

    @Test
    public void addonDeletionCallsAdaptersAndRemovesItsNetworkPolicy() {
        ProcessInstance process = start(ADDON_MODULE);
        assertTrue(process.isEnded());
        assertEquals(List.of("GET VNF", "GET POLICY", "DELETE POLICY"), inventoryCalls);
        assertEquals("addon-stack", variable(process.getId(), "DDVMFV_heatStackId"));
        assertEquals(true, variable(process.getId(), "DDVFMV_vnfVfModuleDeleteCompleted"));
        assertEquals("198.51.100.10", variable(process.getId(), "DDVFMV_oamManagementV4Address"));
        assertEquals("2001:db8::10", variable(process.getId(), "DDVFMV_oamManagementV6Address"));
        assertEquals(1, activityCount(process, "callSDNCAdapterTopologyDeactivate"));
        assertEquals(1, activityCount(process, "InvokeVNFAdapter"));
        assertEquals(1, activityCount(process, "callSDNCAdapterTopologyUnassign"));
        assertEquals(1, activityCount(process, "DeleteAAIVfModule"));
        assertEquals(1, activityCount(process, "EndEvent_9"));
    }

    private ProcessInstance start(String moduleId) {
        return engine.getRuntimeService().startProcessInstanceByKey(PROCESS,
                Map.of("msoRequestId", "request-id", "serviceInstanceId", "service-id", "vnfId", "vnf-id", "_vnfId",
                        "vnf-id", "vfModuleId", moduleId, "lcpCloudRegionId", "region-id",
                        "mso.workflow.sdncadapter.callback", "http://sdnc-callback", "mso.workflow.message.endpoint",
                        "http://workflow-callback"));
    }

    private void rejected(ProcessInstance process, String message) {
        assertTrue(process.isEnded());
        assertEquals(List.of("GET VNF"), inventoryCalls);
        WorkflowException failure = (WorkflowException) variable(process.getId(), "WorkflowException");
        assertEquals(1002, failure.getErrorCode());
        assertEquals(message, failure.getErrorMessage());
        for (String activity : List.of("callSDNCAdapterTopologyDeactivate", "InvokeVNFAdapter",
                "DeleteNetworkPoliciesFromAAI", "callSDNCAdapterTopologyUnassign", "DeleteAAIVfModule")) {
            assertEquals(activity, 0, activityCount(process, activity));
        }
    }

    private Object variable(String process, String name) {
        return engine.getHistoryService().createHistoricVariableInstanceQuery().processInstanceId(process)
                .variableName(name).singleResult().getValue();
    }

    private long activityCount(ProcessInstance process, String activity) {
        return engine.getHistoryService().createHistoricActivityInstanceQuery().processInstanceId(process.getId())
                .activityId(activity).count();
    }

    private static GenericVnf inventory() {
        VfModule base = new VfModule();
        base.setVfModuleId(BASE_MODULE);
        base.setIsBaseVfModule(true);
        base.setHeatStackId("base-stack");
        VfModule addon = new VfModule();
        addon.setVfModuleId(ADDON_MODULE);
        addon.setIsBaseVfModule(false);
        addon.setHeatStackId("addon-stack");
        VfModules modules = new VfModules();
        modules.getVfModule().addAll(List.of(base, addon));
        GenericVnf vnf = new GenericVnf();
        vnf.setVfModules(modules);
        return vnf;
    }

    private void deployStub(String key, Class<? extends JavaDelegate> delegate) {
        String bpmn = "<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                + "xmlns:camunda=\"http://camunda.org/schema/1.0/bpmn\" targetNamespace=\"test\">" + "<process id=\""
                + key + "\" isExecutable=\"true\">"
                + "<startEvent id=\"start\"/><serviceTask id=\"adapter\" camunda:class=\"" + delegate.getName() + "\"/>"
                + "<endEvent id=\"end\"/><sequenceFlow id=\"in\" sourceRef=\"start\" targetRef=\"adapter\"/>"
                + "<sequenceFlow id=\"out\" sourceRef=\"adapter\" targetRef=\"end\"/></process></definitions>";
        engine.getRepositoryService().createDeployment().addString(key + ".bpmn", bpmn).deploy();
    }

    public static final class SdncAdapter implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            String request = (String) execution.getVariable("sdncAdapterWorkflowRequest");
            assertTrue(request, request.contains(">deactivate<") || request.contains(">unassign<"));
            assertTrue(request, request.contains("<vf-module-id>" + ADDON_MODULE + "</vf-module-id>"));
            execution.setVariable("SDNCA_SuccessIndicator", true);
            execution.setVariable("sdncAdapterResponse",
                    "<response><response-data><RequestData><response-code>200</response-code>"
                            + "</RequestData></response-data></response>");
        }
    }

    public static final class OpenstackAdapter implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            String request = (String) execution.getVariable("openstackAdapterTaskRequest");
            assertTrue(request, request.contains("<vfModuleId>" + ADDON_MODULE + "</vfModuleId>"));
            assertTrue(request, request.contains("<vfModuleStackId>addon-stack</vfModuleStackId>"));
            assertTrue(request, request.contains("<skipAAI>true</skipAAI>"));
            execution.setVariable("WorkflowResponse",
                    "<deleteVfModuleResponse><vfModuleOutputs><entry><key>contrail_network_policy_fqdn</key><value>"
                            + POLICY_FQDN + "</value></entry><entry><key>oam_management_v4_address</key>"
                            + "<value>198.51.100.10</value></entry><entry><key>oam_management_v6_address</key>"
                            + "<value>2001:db8::10</value></entry></vfModuleOutputs></deleteVfModuleResponse>");
        }
    }

    public static final class InventoryAdapter implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            String request = (String) execution.getVariable("DeleteAAIVfModuleRequest");
            assertTrue(request, request.contains("<vnf-id>vnf-id</vnf-id>"));
            assertTrue(request, request.contains("<vf-module-id>" + ADDON_MODULE + "</vf-module-id>"));
            assertEquals("true", execution.getVariable("isVidRequest"));
        }
    }
}
