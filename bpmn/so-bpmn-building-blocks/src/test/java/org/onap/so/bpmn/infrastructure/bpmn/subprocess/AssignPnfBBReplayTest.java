/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom. All rights reserved.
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

package org.onap.so.bpmn.infrastructure.bpmn.subprocess;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.impl.cfg.StandaloneInMemProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.cfg.TransactionState;
import org.camunda.bpm.engine.runtime.Execution;
import org.camunda.bpm.engine.runtime.Job;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.model.bpmn.builder.AbstractFlowNodeBuilder;
import org.camunda.bpm.model.bpmn.builder.CallActivityBuilder;
import org.junit.Test;
import org.onap.aaiclient.client.aai.AAICommonObjectMapperProvider;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.so.bpmn.common.DelegateExecutionImpl;
import org.onap.so.bpmn.common.InjectExecution;
import org.onap.so.bpmn.common.InjectionHelper;
import org.onap.so.bpmn.infrastructure.aai.tasks.AAICreateTasks;
import org.onap.so.bpmn.infrastructure.aai.tasks.AAIUpdateTasks;
import org.onap.so.bpmn.servicedecomposition.bbobjects.Customer;
import org.onap.so.bpmn.servicedecomposition.bbobjects.Pnf;
import org.onap.so.bpmn.servicedecomposition.bbobjects.ServiceInstance;
import org.onap.so.bpmn.servicedecomposition.entities.GeneralBuildingBlock;
import org.onap.so.bpmn.servicedecomposition.entities.ResourceKey;
import org.onap.so.bpmn.servicedecomposition.generalobjects.RequestContext;
import org.onap.so.bpmn.servicedecomposition.tasks.ExtractPojosForBB;
import org.onap.so.client.aai.mapper.AAIObjectMapper;
import org.onap.so.client.exception.ExceptionBuilder;
import org.onap.so.client.orchestration.AAIPnfResources;
import org.onap.so.db.catalog.beans.OrchestrationStatus;
import org.springframework.test.util.ReflectionTestUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class AssignPnfBBReplayTest {

    private static final String PNF_NAME = "replayed-pnf";
    private static final String PNF_ID = "pnf-id";
    private static final String SERVICE_ID = "service-id";
    private static final String SECOND_PNF_NAME = "second-pnf";
    private static final String SECOND_PNF_ID = "second-pnf-id";
    private static final String CREATE_ACTION = "createInstance";
    private static final String MODIFY_ACTION = "updateInstance";

    @Test
    public void replaysSameJobAfterCommitFailsFollowingPnfAssignment() {
        AtomicReference<ObjectNode> inventory = new AtomicReference<>();
        ObjectMapper mapper = new AAICommonObjectMapperProvider().getMapper();
        AAIResourcesClient aai = mock(AAIResourcesClient.class);
        when(aai.getUncached(eq(ObjectNode.class), any()))
                .thenAnswer(invocation -> Optional.ofNullable(inventory.get()).map(ObjectNode::deepCopy));
        doAnswer(invocation -> {
            ObjectNode payload = mapper.valueToTree(invocation.getArgument(1));
            if (inventory.get() == null) {
                inventory.set(payload.put("resource-version", "created"));
            } else {
                assertEquals(inventory.get().path("resource-version").asText(),
                        payload.path("resource-version").asText());
                assertFalse(payload.has("relationship-list"));
                payload.set("relationship-list", inventory.get().get("relationship-list"));
                inventory.set(payload.put("resource-version", "assigned"));
            }
            return null;
        }).when(aai).create(any(), any());
        doAnswer(invocation -> {
            inventory.get().withObjectProperty("relationship-list").withArray("relationship").addObject()
                    .put("related-to", "service-instance").withArray("relationship-data").addObject()
                    .put("relationship-key", "service-instance.service-instance-id")
                    .put("relationship-value", SERVICE_ID);
            inventory.get().put("resource-version", "linked");
            return null;
        }).when(aai).connect(any(), any());

        ProcessEngineConfigurationImpl configuration = configuration(delegates(aai));
        ProcessEngine engine = configuration.buildProcessEngine();
        try {
            engine.getRepositoryService().createDeployment()
                    .addClasspathResource("subprocess/BuildingBlock/AssignPnfBB.bpmn")
                    .addModelInstance("parent.bpmn",
                            Bpmn.createExecutableProcess("assignPnfParent").startEvent().callActivity("assignPnf")
                                    .calledElement("AssignPnfBB").camundaAsyncBefore().camundaIn("gBBInput", "gBBInput")
                                    .camundaIn("lookupKeyMap", "lookupKeyMap")
                                    .camundaIn("gBuildingBlockExecution", "gBuildingBlockExecution").endEvent().done())
                    .deploy();

            ProcessInstance process = engine.getRuntimeService().startProcessInstanceByKey("assignPnfParent",
                    Map.of("gBBInput", input(), "lookupKeyMap",
                            Map.of(ResourceKey.PNF, PNF_ID, ResourceKey.SERVICE_INSTANCE_ID, SERVICE_ID),
                            "gBuildingBlockExecution", new DelegateExecutionImpl(Map.of())));
            Job job = engine.getManagementService().createJobQuery().processInstanceId(process.getId()).singleResult();
            assertNotNull(job);
            assertThrows(CommitFailure.class, () -> configuration.getCommandExecutorTxRequired().execute(context -> {
                context.getTransactionContext().addTransactionListener(TransactionState.COMMITTING, ignored -> {
                    assertEquals("Assigned", inventory.get().path("orchestration-status").asText());
                    throw new CommitFailure();
                });
                engine.getManagementService().executeJob(job.getId());
                return null;
            }));
            assertEquals("Assigned", inventory.get().path("orchestration-status").asText());
            assertEquals(0, assignedProcesses(engine));
            assertNotNull(engine.getManagementService().createJobQuery().jobId(job.getId()).singleResult());

            engine.getManagementService().executeJob(job.getId());

            assertEquals(1, assignedProcesses(engine));
            assertNull(engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(process.getId())
                    .singleResult());
            assertEquals("Assigned", inventory.get().path("orchestration-status").asText());
            verify(aai, times(1)).connect(any(), any());
            verify(aai, times(2)).create(any(), any());
            verify(aai, never()).update(any(), any());
        } finally {
            engine.close();
        }
    }

    @Test
    public void activeCreateReplayPreservesMaintenanceAndStillWaitsForAnotherPnf() throws Exception {
        AAIResourcesClient aai = mock(AAIResourcesClient.class);
        ObjectNode active = stubOwnedInventory(aai, PNF_NAME, OrchestrationStatus.ACTIVE);
        ObjectNode second = stubOwnedInventory(aai, SECOND_PNF_NAME, OrchestrationStatus.ASSIGNED);
        JavaDelegate subscribe = mock(JavaDelegate.class);
        ProcessEngine engine = readinessEngine(aai, subscribe, CREATE_ACTION, true);
        try {
            GeneralBuildingBlock input = input();
            input.getServiceInstance().getPnfs().add(pnf(SECOND_PNF_ID, SECOND_PNF_NAME));
            ProcessInstance process = startReadiness(engine, input, CREATE_ACTION);
            engine.getManagementService().executeJob(readinessJob(engine, process).getId());
            assertNotNull(waitingExecution(engine));
            assertEquals(1, engine.getHistoryService().createHistoricActivityInstanceQuery()
                    .activityId("PnfAlreadyRegistered").finished().count());
            assertEquals("Active", active.path("orchestration-status").asText());
            assertTrue(active.path("in-maint").asBoolean());
            assertEquals("Register", second.path("orchestration-status").asText());
            verify(aai, never()).update(eq(pnfUri(PNF_NAME)), any());
            verify(aai, never()).connect(any(), any());
            verify(aai, never()).create(any(), any());
            verify(subscribe).execute(any());

            completeReadiness(engine);

            assertNull(engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(process.getId())
                    .singleResult());
            assertEquals("Active", second.path("orchestration-status").asText());
            assertFalse(second.path("in-maint").asBoolean());
            verify(aai, times(3)).update(eq(pnfUri(SECOND_PNF_NAME)), any());
        } finally {
            engine.close();
        }
    }

    @Test
    public void registeredCreateReplaySkipsReadinessAndDoesNotRepeatActivationAfterRollback() throws Exception {
        AAIResourcesClient aai = mock(AAIResourcesClient.class);
        ObjectNode registered = stubOwnedInventory(aai, PNF_NAME, OrchestrationStatus.REGISTERED);
        JavaDelegate subscribe = mock(JavaDelegate.class);
        ProcessEngine engine = readinessEngine(aai, subscribe, CREATE_ACTION, false);
        try {
            ProcessInstance process = startReadiness(engine, input(), CREATE_ACTION);
            Job job = readinessJob(engine, process);
            assertNotNull(job);
            ProcessEngineConfigurationImpl configuration =
                    (ProcessEngineConfigurationImpl) engine.getProcessEngineConfiguration();
            assertThrows(CommitFailure.class, () -> configuration.getCommandExecutorTxRequired().execute(context -> {
                context.getTransactionContext().addTransactionListener(TransactionState.COMMITTING, ignored -> {
                    assertEquals("Active", registered.path("orchestration-status").asText());
                    throw new CommitFailure();
                });
                engine.getManagementService().executeJob(job.getId());
                return null;
            }));
            assertNotNull(readinessJob(engine, process));

            engine.getManagementService().executeJob(job.getId());

            assertNull(engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(process.getId())
                    .singleResult());
            assertEquals(1, engine.getHistoryService().createHistoricActivityInstanceQuery()
                    .activityId("PnfAlreadyRegistered").finished().count());
            assertEquals("Active", registered.path("orchestration-status").asText());
            assertFalse(registered.path("in-maint").asBoolean());
            verify(aai).update(eq(pnfUri(PNF_NAME)), any());
            verify(subscribe, never()).execute(any());
        } finally {
            engine.close();
        }
    }

    @Test
    public void modifyWaitsForReadinessEvenWhenInventoryWasActive() throws Exception {
        AAIResourcesClient aai = mock(AAIResourcesClient.class);
        ObjectNode active = stubOwnedInventory(aai, PNF_NAME, OrchestrationStatus.ACTIVE);
        JavaDelegate subscribe = mock(JavaDelegate.class);
        ProcessEngine engine = readinessEngine(aai, subscribe, MODIFY_ACTION, false);
        try {
            startReadiness(engine, input(), MODIFY_ACTION);

            assertNotNull(waitingExecution(engine));
            verify(subscribe).execute(any());
            assertEquals("Register", active.path("orchestration-status").asText());
            assertTrue(active.path("in-maint").asBoolean());
            verify(aai, never()).getUncached(eq(ObjectNode.class), any());

            completeReadiness(engine);

            assertEquals("Active", active.path("orchestration-status").asText());
            assertFalse(active.path("in-maint").asBoolean());
            verify(aai, times(3)).update(eq(pnfUri(PNF_NAME)), any());
        } finally {
            engine.close();
        }
    }

    private ProcessEngineConfigurationImpl configuration(Map<Object, Object> beans) {
        String engineName = "assign-pnf-replay-" + UUID.randomUUID();
        ProcessEngineConfigurationImpl configuration = new StandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName(engineName);
        configuration.setJdbcUrl("jdbc:h2:mem:" + engineName);
        configuration.setHistory("full");
        configuration.setJobExecutorActivate(false);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setBeans(beans);
        return configuration;
    }

    private ProcessEngine readinessEngine(AAIResourcesClient aai, JavaDelegate subscribe, String action,
            boolean twoPnfs) {
        Map<Object, Object> beans = new HashMap<>(delegates(aai));
        beans.put("RegisterForPnfReadyEvent", subscribe);
        ProcessEngine engine = configuration(beans).buildProcessEngine();
        AbstractFlowNodeBuilder<?, ?> start = Bpmn.createExecutableProcess("pnfReadinessParent").startEvent();
        if (CREATE_ACTION.equals(action)) {
            start = callBlock(start, "AssignPnfBB", "lookupKeyMap").camundaAsyncBefore();
        }
        CallActivityBuilder activate =
                callBlock(callBlock(start, "WaitForPnfReadyBB", "lookupKeyMap"), "ActivatePnfBB", "lookupKeyMap");
        if (twoPnfs) {
            CallActivityBuilder assign = callBlock(activate, "AssignPnfBB", "secondPnfLookupKeyMap");
            activate = callBlock(callBlock(assign, "WaitForPnfReadyBB", "secondPnfLookupKeyMap"), "ActivatePnfBB",
                    "secondPnfLookupKeyMap");
        }
        engine.getRepositoryService().createDeployment()
                .addClasspathResource("subprocess/BuildingBlock/AssignPnfBB.bpmn")
                .addClasspathResource("subprocess/BuildingBlock/WaitForPnfReadyBB.bpmn")
                .addClasspathResource("subprocess/BuildingBlock/ActivatePnfBB.bpmn")
                .addModelInstance("parent.bpmn", activate.endEvent().done()).deploy();
        return engine;
    }

    private CallActivityBuilder callBlock(AbstractFlowNodeBuilder<?, ?> builder, String process, String lookupMap) {
        return builder.callActivity().calledElement(process).camundaIn("gBBInput", "gBBInput")
                .camundaIn(lookupMap, "lookupKeyMap").camundaIn("gBuildingBlockExecution", "gBuildingBlockExecution")
                .camundaIn("timeoutForPnfEntryNotification", "timeoutForPnfEntryNotification");
    }

    private ProcessInstance startReadiness(ProcessEngine engine, GeneralBuildingBlock input, String action) {
        RequestContext request = new RequestContext();
        request.setAction(action);
        input.setRequestContext(request);
        return engine.getRuntimeService().startProcessInstanceByKey("pnfReadinessParent",
                Map.of("gBBInput", input, "lookupKeyMap",
                        Map.of(ResourceKey.PNF, PNF_ID, ResourceKey.SERVICE_INSTANCE_ID, SERVICE_ID),
                        "secondPnfLookupKeyMap",
                        Map.of(ResourceKey.PNF, SECOND_PNF_ID, ResourceKey.SERVICE_INSTANCE_ID, SERVICE_ID),
                        "timeoutForPnfEntryNotification", "PT5M", "gBuildingBlockExecution",
                        new DelegateExecutionImpl(Map.of())));
    }

    private Job readinessJob(ProcessEngine engine, ProcessInstance process) {
        return engine.getManagementService().createJobQuery().processInstanceId(process.getId()).singleResult();
    }

    private Execution waitingExecution(ProcessEngine engine) {
        return engine.getRuntimeService().createExecutionQuery().activityId("WaitForKafkaPnfReadyNotification")
                .singleResult();
    }

    private void completeReadiness(ProcessEngine engine) {
        engine.getRuntimeService().messageEventReceived("WorkflowMessage", waitingExecution(engine).getId());
    }

    private ObjectNode stubOwnedInventory(AAIResourcesClient aai, String name, OrchestrationStatus status) {
        ObjectMapper mapper = new AAICommonObjectMapperProvider().getMapper();
        ObjectNode record = mapper.createObjectNode().put("pnf-name", name)
                .put("orchestration-status", status.toString()).put("in-maint", true);
        record.withObjectProperty("relationship-list").withArray("relationship").addObject()
                .put("related-to", "service-instance").withArray("relationship-data").addObject()
                .put("relationship-key", "service-instance.service-instance-id").put("relationship-value", SERVICE_ID);
        AAIResourceUri uri = pnfUri(name);
        when(aai.getUncached(ObjectNode.class, uri.clone().depth(Depth.ZERO)))
                .thenAnswer(invocation -> Optional.of(record.deepCopy()));
        doAnswer(invocation -> {
            ObjectNode payload = mapper.valueToTree(invocation.getArgument(1));
            record.set("orchestration-status", payload.get("orchestration-status"));
            record.set("in-maint", payload.get("in-maint"));
            return null;
        }).when(aai).update(eq(uri), any());
        return record;
    }

    private AAIResourceUri pnfUri(String name) {
        return AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().pnf(name));
    }

    private long assignedProcesses(ProcessEngine engine) {
        return engine.getHistoryService().createHistoricActivityInstanceQuery().activityId("AaiEntryExists").finished()
                .count();
    }

    private Map<Object, Object> delegates(AAIResourcesClient aai) {
        InjectionHelper helper = mock(InjectionHelper.class);
        when(helper.getAaiClient()).thenReturn(aai);
        AAIPnfResources resources = new AAIPnfResources();
        ReflectionTestUtils.setField(resources, "injectionHelper", helper);
        ReflectionTestUtils.setField(resources, "aaiObjectMapper", new AAIObjectMapper());

        AAICreateTasks create = new AAICreateTasks();
        ReflectionTestUtils.setField(create, "aaiPnfResources", resources);
        ReflectionTestUtils.setField(create, "extractPojosForBB", new ExtractPojosForBB());
        ReflectionTestUtils.setField(create, "exceptionUtil", new ExceptionBuilder());

        AAIUpdateTasks update = new AAIUpdateTasks();
        ReflectionTestUtils.setField(update, "aaiPnfResources", resources);
        ReflectionTestUtils.setField(update, "extractPojosForBB", new ExtractPojosForBB());
        ReflectionTestUtils.setField(update, "exceptionUtil", new ExceptionBuilder());

        return Map.of("AAICreateTasks", create, "AAIUpdateTasks", update, "InjectExecution", new InjectExecution());
    }

    private GeneralBuildingBlock input() {
        ServiceInstance service = new ServiceInstance();
        service.setServiceInstanceId(SERVICE_ID);
        service.getPnfs().add(pnf(PNF_ID, PNF_NAME));
        GeneralBuildingBlock input = new GeneralBuildingBlock();
        input.setServiceInstance(service);
        input.setCustomer(new Customer());
        return input;
    }

    private Pnf pnf(String id, String name) {
        Pnf pnf = new Pnf();
        pnf.setPnfId(id);
        pnf.setPnfName(name);
        pnf.setOrchestrationStatus(OrchestrationStatus.PRECREATED);
        return pnf;
    }

    private static final class CommitFailure extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
