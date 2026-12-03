/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.bpmn.infrastructure.scripts;

import java.util.ArrayList;
import java.io.IOException;
import com.github.tomakehurst.wiremock.junit.WireMockRule;
import org.camunda.bpm.engine.ProcessEngineServices;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.RepositoryService;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.camunda.bpm.engine.repository.ProcessDefinition;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.aaiclient.client.aai.AAIObjectType;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.aaiclient.client.graphinventory.exceptions.GraphInventoryUriComputationException;
import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.mockito.Mockito.*;

@RunWith(MockitoJUnitRunner.Silent.class)
public class DoDeleteVnfAndModulesTest extends MsoGroovyTest {

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

    @Spy
    DoDeleteVnfAndModules doDeleteVnfAndModules;

    String cloudConfiguration =
            "{ " + "\"lcpCloudRegionId\": \"mdt1\"," + "\"tenantId\": \"88a6ca3ee0394ade9403f075db23167e\"" + "}";

    @Before
    public void init() throws IOException {
        super.init("DoDeleteVnfAndModules");
        MockitoAnnotations.openMocks(this);
        when(doDeleteVnfAndModules.getAAIClient()).thenReturn(client);
        when(mockExecution.getVariable("testProcessKey")).thenReturn("DoDeleteVnfAndModules");
    }

    @Test
    public void testPreProcessRequestTest() {
        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("cloudConfiguration")).thenReturn(cloudConfiguration);
        when(mockExecution.getVariable("msoRequestId")).thenReturn("12345");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("serviceInstanceId");
        when(mockExecution.getVariable("sdncVersion")).thenReturn("1702");
        when(mockExecution.getVariable("productFamilyId")).thenReturn("productFamilyId");
        when(mockExecution.getVariable("lcpCloudRegionId")).thenReturn("mdt1");
        when(mockExecution.getVariable("tenantId")).thenReturn("19123c2924c648eb8e42a3c1f14b7682");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("MSO_test");
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");

        DoDeleteVnfAndModules obj = new DoDeleteVnfAndModules();
        obj.preProcessRequest(mockExecution);

        Mockito.verify(mockExecution).setVariable("prefix", "DDVAM_");
        Mockito.verify(mockExecution).setVariable("requestId", "12345");
        Mockito.verify(mockExecution).setVariable("mso-request-id", "12345");
        Mockito.verify(mockExecution).setVariable("DDVAM_source", "VID");
        Mockito.verify(mockExecution).setVariable("DDVAM_isVidRequest", "true");
        Mockito.verify(mockExecution).setVariable("DDVAM_sdncVersion", "1702");
        Mockito.verify(mockExecution).setVariable("DDVAM_isVidRequest", "true");
        Mockito.verify(mockExecution).setVariable("sdncCallbackUrl", "http://localhost:8090/SDNCAdapterCallback");
    }



    @Test
    public void testQueryAAIVfModuleNullEndPoint() {
        when(mockExecution.getVariable("vnfId")).thenReturn("12345");
        AAIResourceUri uri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf("12345")).depth(Depth.ONE);
        doThrow(new GraphInventoryUriComputationException("Error in AAI")).when(client).get(GenericVnf.class, uri);
        try {
            doDeleteVnfAndModules.queryAAIVfModule(mockExecution);
        } catch (Exception ex) {
            System.out.println(" Test End - Handle catch-throw BpmnError()! ");
        }
        Mockito.verify(mockExecution, atLeastOnce()).setVariable(nullable(String.class), captor.capture());
        WorkflowException workflowException = (WorkflowException) captor.getValue();
        Assert.assertEquals("AAI GET Failed:Error in AAI", workflowException.getErrorMessage());
        Assert.assertEquals(1002, workflowException.getErrorCode());
    }

    @Test
    public void testQueryAAIVfModule() {
        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("vnfId")).thenReturn("12345");
        mockAAIGenericVnf("12345", "__files/AAI/GenericVnfVfModule.json");
        doDeleteVnfAndModules.queryAAIVfModule(mockExecution);
        Mockito.verify(mockExecution).setVariable("DCVFM_queryAAIVfModuleResponseCode", 200);
    }

    @Test
    public void refusesToDeleteInventoryModulesWhenDecompositionIsEmpty() {
        when(mockExecution.getVariable("vnfId")).thenReturn("12345");
        when(mockExecution.getVariable("DDVAM_vfModulesFromDecomposition")).thenReturn(new ArrayList<>());
        mockAAIGenericVnf("12345", "__files/AAI/GenericVnfVfModule.json");

        Assert.assertThrows(BpmnError.class, () -> doDeleteVnfAndModules.queryAAIVfModule(mockExecution));

        ArgumentCaptor<WorkflowException> failure = ArgumentCaptor.forClass(WorkflowException.class);
        Mockito.verify(mockExecution).setVariable(Mockito.eq("WorkflowException"), failure.capture());
        Assert.assertEquals(1002, failure.getValue().getErrorCode());
        Mockito.verify(mockExecution, never()).setVariable(Mockito.eq("DDVAM_vfModules"), Mockito.any());
    }

    private ExecutionEntity setupMock() {

        ProcessDefinition mockProcessDefinition = mock(ProcessDefinition.class);
        when(mockProcessDefinition.getKey()).thenReturn("DoDeleteVnfAndModules");
        RepositoryService mockRepositoryService = mock(RepositoryService.class);
        when(mockRepositoryService.getProcessDefinition((String) null)).thenReturn(mockProcessDefinition);
        when(mockProcessDefinition.getKey()).thenReturn("DoDeleteVnfAndModules");
        when(mockProcessDefinition.getId()).thenReturn("100");
        ProcessEngineServices mockProcessEngineServices = mock(ProcessEngineServices.class);
        when(mockProcessEngineServices.getRepositoryService()).thenReturn(mockRepositoryService);

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables

        when(mockExecution.getId()).thenReturn("100");
        when(mockExecution.getProcessDefinitionId()).thenReturn("DoDeleteVnfAndModules");
        when(mockExecution.getProcessInstanceId()).thenReturn("DoDeleteVnfAndModules");
        when(mockExecution.getProcessEngineServices()).thenReturn(mockProcessEngineServices);
        when(mockExecution.getProcessEngineServices().getRepositoryService()
                .getProcessDefinition(mockExecution.getProcessDefinitionId())).thenReturn(mockProcessDefinition);

        return mockExecution;

    }

    private void mockData() {

        stubFor(get(urlMatching("/aai/v[0-9]+/network/generic-vnfs/generic-vnf/12345[?]depth=1"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "text/xml")
                        .withBodyFile("GenericFlows/getGenericVnfResponse_hasRelationships.xml")));
    }
}
