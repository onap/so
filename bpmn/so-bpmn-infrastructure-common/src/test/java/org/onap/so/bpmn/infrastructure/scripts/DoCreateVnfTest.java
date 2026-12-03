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

import java.io.IOException;
import com.github.tomakehurst.wiremock.junit.WireMockRule;
import org.camunda.bpm.engine.ProcessEngineServices;
import org.camunda.bpm.engine.RepositoryService;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.camunda.bpm.engine.repository.ProcessDefinition;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.VnfResource;
import static org.mockito.Mockito.*;

@RunWith(MockitoJUnitRunner.Silent.class)
public class DoCreateVnfTest {
    String prefix = "DoCVNF_";

    @Before
    public void init() throws IOException {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    public void testPreProcessRequest() {
        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("prefix")).thenReturn(prefix);
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("msoRequestId")).thenReturn("12345");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("MIS/1604/0026/SW_INTERNET");
        when(mockExecution.getVariable("vnfType")).thenReturn("vRRaas");
        when(mockExecution.getVariable("vnfName")).thenReturn("skask-test");

        when(mockExecution.getVariable("productFamilyId")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable("lcpCloudRegionId")).thenReturn("MDTWNJ21");

        when(mockExecution.getVariable("vnfResourceDecomposition")).thenReturn(new VnfResource());
        when(mockExecution.getVariable("mso-request-id")).thenReturn("testRequestId-1503410089303");
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:28080/mso/SDNCAdapterCallbackService");



        DoCreateVnf obj = new DoCreateVnf();
        obj.preProcessRequest(mockExecution);

        Mockito.verify(mockExecution).setVariable("DoCVNF_sdncCallbackUrl",
                "http://localhost:28080/mso/SDNCAdapterCallbackService");
        Mockito.verify(mockExecution).setVariable("DoCVNF_requestId", "12345");
        Mockito.verify(mockExecution).setVariable("mso-request-id", "12345");
        Mockito.verify(mockExecution).setVariable("DoCVNF_serviceInstanceId", "MIS/1604/0026/SW_INTERNET");
        Mockito.verify(mockExecution).setVariable("DoCVNF_vnfName", "skask-test");
        Mockito.verify(mockExecution).setVariable("DoCVNF_cloudSiteId", "MDTWNJ21");
        Mockito.verify(mockExecution).setVariable("DoCVNF_sdncVersion", "1702");
        Mockito.verify(mockExecution).setVariable("DoCVNF_modelVersionId", "");
        Mockito.verify(mockExecution).setVariable("DoCVNF_modelCustomizationId", "");
        Mockito.verify(mockExecution).setVariable("SDNCInteractionEnabled", false);
    }

    private static ExecutionEntity setupMock() {
        ProcessDefinition mockProcessDefinition = mock(ProcessDefinition.class);
        when(mockProcessDefinition.getKey()).thenReturn("DoCreateVnf");
        RepositoryService mockRepositoryService = mock(RepositoryService.class);
        when(mockRepositoryService.getProcessDefinition((String) null)).thenReturn(mockProcessDefinition);
        when(mockProcessDefinition.getKey()).thenReturn("DoCreateVnf");
        when(mockProcessDefinition.getId()).thenReturn("100");
        ProcessEngineServices mockProcessEngineServices = mock(ProcessEngineServices.class);
        when(mockProcessEngineServices.getRepositoryService()).thenReturn(mockRepositoryService);

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getId()).thenReturn("100");
        when(mockExecution.getProcessDefinitionId()).thenReturn("DoCreateVnf");
        when(mockExecution.getProcessInstanceId()).thenReturn("DoCreateVnf");
        when(mockExecution.getProcessEngineServices()).thenReturn(mockProcessEngineServices);
        when(mockExecution.getProcessEngineServices().getRepositoryService()
                .getProcessDefinition(mockExecution.getProcessDefinitionId())).thenReturn(mockProcessDefinition);

        return mockExecution;
    }
}
