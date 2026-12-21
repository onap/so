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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.impl.cfg.StandaloneInMemProcessEngineConfiguration;
import org.camunda.bpm.engine.impl.cfg.TransactionState;
import org.camunda.bpm.engine.runtime.Job;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.junit.Test;
import org.onap.aaiclient.client.aai.AAICommonObjectMapperProvider;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.so.bpmn.common.DelegateExecutionImpl;
import org.onap.so.bpmn.common.InjectExecution;
import org.onap.so.bpmn.common.InjectionHelper;
import org.onap.so.bpmn.infrastructure.aai.tasks.AAICreateTasks;
import org.onap.so.bpmn.infrastructure.aai.tasks.AAIUpdateTasks;
import org.onap.so.bpmn.servicedecomposition.bbobjects.Customer;
import org.onap.so.bpmn.servicedecomposition.bbobjects.ServiceInstance;
import org.onap.so.bpmn.servicedecomposition.entities.GeneralBuildingBlock;
import org.onap.so.bpmn.servicedecomposition.entities.ResourceKey;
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

        String engineName = "assign-pnf-replay-" + UUID.randomUUID();
        ProcessEngineConfigurationImpl configuration = new StandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName(engineName);
        configuration.setJdbcUrl("jdbc:h2:mem:" + engineName);
        configuration.setHistory("full");
        configuration.setJobExecutorActivate(false);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setBeans(delegates(aai));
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
        org.onap.so.bpmn.servicedecomposition.bbobjects.Pnf pnf =
                new org.onap.so.bpmn.servicedecomposition.bbobjects.Pnf();
        pnf.setPnfName(PNF_NAME);
        pnf.setPnfId(PNF_ID);
        pnf.setOrchestrationStatus(OrchestrationStatus.PRECREATED);
        ServiceInstance service = new ServiceInstance();
        service.setServiceInstanceId(SERVICE_ID);
        service.getPnfs().add(pnf);
        GeneralBuildingBlock input = new GeneralBuildingBlock();
        input.setServiceInstance(service);
        input.setCustomer(new Customer());
        return input;
    }

    private static final class CommitFailure extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
