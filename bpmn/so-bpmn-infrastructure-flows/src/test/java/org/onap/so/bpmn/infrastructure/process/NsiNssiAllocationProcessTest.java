/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 # Copyright (c) 2020, CMCC Technologies Co., Ltd.
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
 #;
 # Licensed under the Apache License, Version 2.0 (the "License");
 # you may not use this file except in compliance with the License.
 # You may obtain a copy of the License at;
 #;
 #       http:;//www.apache.org/licenses/LICENSE-2.0
 #;
 # Unless required by applicable law or agreed to in writing, software;
 # distributed under the License is distributed on an "AS IS" BASIS,
 # WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 # See the License for the specific language governing permissions and;
 # limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.infrastructure.process;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockConstruction;
import java.io.InputStream;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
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
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.so.beans.nsmf.ConnectionLink;
import org.onap.so.beans.nsmf.NssiResponse;
import org.onap.so.beans.nsmf.NssmfAdapterNBIRequest;
import org.onap.so.beans.nsmf.SliceProfileAdapter;
import org.onap.so.beans.nsmf.SliceTaskInfo;
import org.onap.so.beans.nsmf.SliceTaskParamsAdapter;
import org.onap.so.beans.nsmf.oof.SubnetType;

public class NsiNssiAllocationProcessTest {
    private static final String PARENT = "DoAllocateNSIandNSSI";

    private ProcessEngine engine;

    @Before
    public void deployProductionWorkflow() throws Exception {
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName("NsiNssiAllocationProcessTest-" + UUID.randomUUID());
        configuration.setJdbcUrl("jdbc:h2:mem:" + UUID.randomUUID())
                .setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_CREATE_DROP)
                .setHistory(ProcessEngineConfiguration.HISTORY_FULL).setJobExecutorActivate(false);
        configuration.setEnforceHistoryTimeToLive(false);
        configuration.setJavaSerializationFormatEnabled(true);
        engine = configuration.buildProcessEngine();
        String name = "subprocess/" + PARENT + ".bpmn";
        try (InputStream flow = getClass().getClassLoader().getResourceAsStream(name)) {
            assertNotNull(flow);
            engine.getRepositoryService().createDeployment().addInputStream(name, flow).deploy();
        }
        engine.getRepositoryService().createDeployment()
                .addModelInstance("DoAllocateNSSI.bpmn",
                        Bpmn.createExecutableProcess("DoAllocateNSSI").startEvent().userTask("wait").endEvent().done())
                .deploy();
    }

    @After
    public void closeProcessEngine() {
        if (engine != null) {
            engine.close();
        }
    }

    @Test
    public void disabledFronthaulAndMidhaulBranchGoesDirectlyToBackhaul() {
        try (MockedConstruction<AAIResourcesClient> inventory = mockConstruction(AAIResourcesClient.class)) {
            ProcessInstance parent = start(false, "Gateway_0tpcoai");
            ConnectionLink bh = confirmTransportRequest(SubnetType.TN_BH, "nssi_tncore");
            assertEquals("ran-endpoint", bh.getTransportEndpointA());
            assertEquals("core-endpoint", bh.getTransportEndpointB());
            completeTransport("bh-allocated");
            assertFinished(parent);
            assertEquals(4, inventory.constructed().size());
        }
    }

    @Test
    public void enabledFronthaulAndMidhaulBranchCallsEachDomainBeforeBackhaul() {
        AtomicInteger creates = new AtomicInteger();
        try (MockedConstruction<AAIResourcesClient> inventory =
                mockConstruction(AAIResourcesClient.class, (client, ignored) -> doAnswer(call -> {
                    creates.incrementAndGet();
                    return null;
                }).when(client).create(any(AAIResourceUri.class), any()))) {
            ProcessInstance parent = start(true, "Gateway_0tpcoai");
            ConnectionLink fh = confirmTransportRequest(SubnetType.TN_FH, "nssi_tn_fh_core");
            assertNotEquals(fh.getTransportEndpointA(), fh.getTransportEndpointB());
            completeTransport("fh-allocated");

            ConnectionLink mh = confirmTransportRequest(SubnetType.TN_MH, "nssi_tn_mh_core");
            assertNotEquals(mh.getTransportEndpointA(), mh.getTransportEndpointB());
            completeTransport("mh-allocated");

            ConnectionLink bh = confirmTransportRequest(SubnetType.TN_BH, "nssi_tncore");
            assertEquals("ran-endpoint", bh.getTransportEndpointA());
            assertEquals("core-endpoint", bh.getTransportEndpointB());
            completeTransport("bh-allocated");

            assertFinished(parent);
            SliceTaskParamsAdapter persisted = (SliceTaskParamsAdapter) engine.getHistoryService()
                    .createHistoricVariableInstanceQuery().processInstanceId(parent.getId())
                    .variableName("sliceTaskParams").singleResult().getValue();
            assertEquals("fh-allocated", persisted.getTnFHSliceTaskInfo().getSuggestNssiId());
            assertEquals("mh-allocated", persisted.getTnMHSliceTaskInfo().getSuggestNssiId());
            assertEquals("bh-allocated", persisted.getTnBHSliceTaskInfo().getSuggestNssiId());
            assertEquals(15, creates.get());
        }
    }

    private void assertFinished(ProcessInstance parent) {
        assertEquals(1, engine.getHistoryService().createHistoricProcessInstanceQuery()
                .processInstanceId(parent.getId()).finished().count());
    }

    private ProcessInstance start(boolean processFhMh, String activity) {
        SliceTaskParamsAdapter params = new SliceTaskParamsAdapter();
        params.setServiceName("core");
        params.setServiceId("profile-instance");
        params.setSuggestNsiId("nsi-1");
        params.setSuggestNsiName("nsi-core");
        configure(params.getTnFHSliceTaskInfo(), SubnetType.TN_FH);
        configure(params.getTnMHSliceTaskInfo(), SubnetType.TN_MH);
        configure(params.getTnBHSliceTaskInfo(), SubnetType.TN_BH);
        params.getAnSliceTaskInfo().setEndPointId("ran-endpoint");
        params.getCnSliceTaskInfo().setEndPointId("core-endpoint");
        return engine.getRuntimeService().createProcessInstanceByKey(PARENT).startBeforeActivity(activity)
                .setVariables(Map.of("processFHandMH", processFhMh, "sliceTaskParams", params,
                        "sliceServiceInstanceName", "core", "globalSubscriberId", "subscriber-1",
                        "subscriptionServiceType", "transport", "msoRequestId", "request-1"))
                .execute();
    }

    private static void configure(SliceTaskInfo<SliceProfileAdapter> info, SubnetType subnetType) {
        info.setSliceProfile(new SliceProfileAdapter());
        info.setSubnetType(subnetType);
        info.getNSSTInfo().setUUID("template-1");
        info.getNSSTInfo().setInvariantUUID("invariant-1");
    }

    private ConnectionLink confirmTransportRequest(SubnetType subnet, String nssiName) {
        Task task = waitForTransport();
        assertEquals(subnet, engine.getRuntimeService().getVariable(task.getExecutionId(), "subnetType"));
        NssmfAdapterNBIRequest request =
                (NssmfAdapterNBIRequest) engine.getRuntimeService().getVariable(task.getExecutionId(), "nbiRequest");
        assertNotNull(request);
        assertEquals(nssiName, request.getServiceInfo().getNssiName());
        assertEquals("nsi-1", request.getServiceInfo().getNsiId());
        return request.getAllocateTnNssi().getTransportSliceNetworks().get(0).getConnectionLinks().get(0);
    }

    private void completeTransport(String nssiId) {
        NssiResponse response = new NssiResponse();
        response.setNssiId(nssiId);
        engine.getTaskService().complete(waitForTransport().getId(), Map.of("nssiAllocateResult", response));
    }

    private Task waitForTransport() {
        Task task = engine.getTaskService().createTaskQuery().taskDefinitionKey("wait").singleResult();
        assertNotNull(task);
        return task;
    }
}
