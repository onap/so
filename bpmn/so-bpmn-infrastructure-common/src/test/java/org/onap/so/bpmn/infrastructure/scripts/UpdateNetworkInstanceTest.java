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

import static org.mockito.Mockito.*;
import org.camunda.bpm.engine.ProcessEngineServices;
import org.camunda.bpm.engine.RepositoryService;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.camunda.bpm.engine.repository.ProcessDefinition;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.WorkflowException;
import com.github.tomakehurst.wiremock.junit.WireMockRule;
import org.apache.commons.lang3.*;

@RunWith(MockitoJUnitRunner.Silent.class)
public class UpdateNetworkInstanceTest {

    @Rule
    public WireMockRule wireMockRule = new WireMockRule(8090);

    String Prefix = "UPDNI_";
    MsoUtils utils = new MsoUtils();

    String createDBRequestError = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
            + "\t\t\t\t\t\t<soapenv:Header/>\n" + "\t\t\t\t\t\t<soapenv:Body>\n"
            + "\t\t\t\t\t\t\t<ns:updateInfraRequest xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
            + "\t\t\t\t\t\t\t\t<requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "\t\t\t\t\t\t\t\t<lastModifiedBy>BPMN</lastModifiedBy>\n"
            + "\t\t\t\t\t\t\t\t<statusMessage>Received error from SDN-C: No availability zone available</statusMessage>\n"
            + "\t\t\t\t\t\t\t\t<responseBody></responseBody>\n"
            + "\t\t\t\t\t\t\t\t<requestStatus>FAILED</requestStatus>\n"
            + "\t\t\t\t\t\t\t\t<vnfOutputs>&lt;network-id&gt;&lt;/network-id&gt;&lt;network-name&gt;&lt;/network-names&gt;</vnfOutputs>\n"
            + "\t\t\t\t\t\t\t</ns:updateInfraRequest>\n" + "\t\t\t\t\t   \t</soapenv:Body>\n"
            + "\t\t\t\t\t   </soapenv:Envelope>");

    String falloutHandlerRequest =
            ("<aetgt:FalloutHandlerRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "\t\t\t\t\t                             xmlns:ns=\"http://org.onap/so/request/types/v1\"\n"
                    + "\t\t\t\t\t                             xmlns:wfsch=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t   <request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "\t\t\t\t\t      <request-id>b69c9054-da09-4a2c-adf5-51042b62bfac</request-id>\n"
                    + "\t\t\t\t\t      <action>UPDATE</action>\n" + "\t\t\t\t\t      <source>VID</source>\n"
                    + "\t\t\t\t\t   </request-info>\n"
                    + "\t\t\t\t\t\t<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t\t\t<aetgt:ErrorMessage>Received error from SDN-C: No availability zone available.</aetgt:ErrorMessage>\n"
                    + "\t\t\t\t\t\t\t<aetgt:ErrorCode>5300</aetgt:ErrorCode>\n"
                    + "\t\t\t\t\t\t</aetgt:WorkflowException>\n" + "\t\t\t\t\t</aetgt:FalloutHandlerRequest>");

    String completeMsoProcessRequest =
            ("<aetgt:MsoCompletionRequest xmlns=\"http://org.onap/so/infra/vnf-request/v1\"\n"
                    + "                            xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                            xmlns:ns=\"http://org.onap/so/request/types/v1\">\n"
                    + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "      <action>UPDATE</action>\n" + "      <source>VID</source>\n" + "   </request-info>\n"
                    + "   <aetgt:status-message>Network has been updated successfully.</aetgt:status-message>\n"
                    + "   <aetgt:mso-bpel-name>BPMN Network action: UPDATE</aetgt:mso-bpel-name>\n"
                    + "</aetgt:MsoCompletionRequest>");

    String jsonIncomingRequest = ("{ \"requestDetails\": {\n" + "\t      \"modelInfo\": {\n"
            + "\t\t\t\"modelType\": \"networkTyp\",\n" + "  \t\t\t\"modelId\": \"modelId\",\n"
            + "  \t\t\t\"modelNameVersionId\": \"modelNameVersionId\",\n"
            + "  \t\t\t\"modelName\": \"CONTRAIL_EXTERNAL\",\n" + "  \t\t\t\"modelVersion\": \"1\"\n" + "\t\t  },\n"
            + "\t\t  \"cloudConfiguration\": {\n" + "  \t\t\t\"lcpCloudRegionId\": \"RDM2WAGPLCP\",\n"
            + "  \t\t\t\"tenantId\": \"7dd5365547234ee8937416c65507d266\"\n" + "\t\t  },\n"
            + "\t\t  \"requestInfo\": {\n" + "  \t\t\t\"instanceName\": \"MNS-25180-L-01-dmz_direct_net_1\",\n"
            + "  \t\t\t\"source\": \"VID\",\n" + "  \t\t\t\"callbackUrl\": \"\",\n"
            + "            \"suppressRollback\": true,\n"
            + "\t        \"productFamilyId\": \"a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb\"\n" + "\t\t  },\n"
            + "\t\t  \"relatedInstanceList\": [\n" + "\t\t  \t{\n" + "    \t  \t\t\"relatedInstance\": {\n"
            + "       \t\t\t\t\"instanceId\": \"f70e927b-6087-4974-9ef8-c5e4d5847ca4\",\n"
            + "       \t\t\t\t\"modelInfo\": {\n" + "          \t\t\t\t\"modelType\": \"serviceT\",\n"
            + "          \t\t\t\t\"modelId\": \"modelI\",\n"
            + "          \t\t\t\t\"modelNameVersionId\": \"modelNameVersionI\",\n"
            + "          \t\t\t\t\"modelName\": \"modleNam\",\n" + "          \t\t\t\t\"modelVersion\": \"1\"\n"
            + "       \t  \t\t\t}\n" + "        \t\t}\n" + "     \t\t}\n" + "\t\t  ],\n"
            + "\t\t  \"requestParameters\": {\n" + "  \t\t\t\"userParams\": [\n" + "               {\n"
            + "\t\t\t\t \"name\": \"someUserParam1\",\n" + "\t\t\t\t \"value\": \"someValue1\"\n" + "\t\t\t   }\n"
            + "            ]\n" + "\t\t  }\n" + "  }}");

    @Before
    public void init() {
        MockitoAnnotations.initMocks(this);
    }

    public void initializeVariables(DelegateExecution mockExecution) {

        verify(mockExecution).setVariable(Prefix + "source", "");
        verify(mockExecution).setVariable(Prefix + "Success", false);

        verify(mockExecution).setVariable(Prefix + "CompleteMsoProcessRequest", "");
        verify(mockExecution).setVariable(Prefix + "FalloutHandlerRequest", "");

    }

    @Test
    // @Ignore
    public void preProcessRequest() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(jsonIncomingRequest);

        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        // preProcessRequest(DelegateExecution execution)
        UpdateNetworkInstance UpdateNetworkInstance = new UpdateNetworkInstance();
        UpdateNetworkInstance.preProcessRequest(mockExecution);

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

        initializeVariables(mockExecution);
        // verify(mockExecution).setVariable(Prefix + "Success", false)

    }

    @Test
    // @Ignore
    public void getNetworkModelInfo() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");

        // preProcessRequest(DelegateExecution execution)
        UpdateNetworkInstance UpdateNetworkInstance = new UpdateNetworkInstance();
        UpdateNetworkInstance.getNetworkModelInfo(mockExecution);

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

    }

    @Test
    // @Ignore
    public void sendSyncResponse() {

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("isAsyncProcess")).thenReturn(true);
        when(mockExecution.getVariable("mso-request-id")).thenReturn("e8ebf6a0-f8ea-4dc0-8b99-fe98a87722d6");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");

        // preProcessRequest(DelegateExecution execution)
        UpdateNetworkInstance UpdateNetworkInstance = new UpdateNetworkInstance();
        UpdateNetworkInstance.sendSyncResponse(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable("UpdateNetworkInstanceResponseCode", "202");

    }

    @Test
    // @Ignore
    public void sendSyncError() {

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("isAsyncProcess")).thenReturn(true);
        when(mockExecution.getVariable("mso-request-id")).thenReturn("e8ebf6a0-f8ea-4dc0-8b99-fe98a87722d6");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");

        UpdateNetworkInstance UpdateNetworkInstance = new UpdateNetworkInstance();
        UpdateNetworkInstance.sendSyncError(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable("UpdateNetworkInstanceResponseCode", "500");

    }

    @Test
    // @Ignore
    public void prepareCompletion() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable(Prefix + "dbReturnCode")).thenReturn("200");

        // postProcessResponse(DelegateExecution execution)
        UpdateNetworkInstance UpdateNetworkInstance = new UpdateNetworkInstance();
        UpdateNetworkInstance.prepareCompletion(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "Success", true);
        verify(mockExecution).setVariable(Prefix + "CompleteMsoProcessRequest", completeMsoProcessRequest);

    }

    @Test
    // @Ignore
    public void buildErrorResponse() {

        WorkflowException sndcWorkflowException = new WorkflowException("UpdateNetworkInstance", 5300,
                "Received error from SDN-C: No availability zone available.");

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("b69c9054-da09-4a2c-adf5-51042b62bfac");
        // when(mockExecution.getVariable("WorkflowException")).thenReturn(sndcWorkflowException)
        when(mockExecution.getVariable("WorkflowException")).thenReturn(sndcWorkflowException);

        // buildErrorResponse(DelegateExecution execution)
        UpdateNetworkInstance UpdateNetworkInstance = new UpdateNetworkInstance();
        UpdateNetworkInstance.buildErrorResponse(mockExecution);

        verify(mockExecution, atLeast(1)).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "FalloutHandlerRequest", falloutHandlerRequest);

        // MockitoDebuggerImpl debugger = new MockitoDebuggerImpl()
        // debugger.printInvocations(mockExecution)

    }

    @Test
    // @Ignore
    public void postProcessResponse() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("CMSO_ResponseCode")).thenReturn("200");

        // postProcessResponse(DelegateExecution execution)
        UpdateNetworkInstance UpdateNetworkInstance = new UpdateNetworkInstance();
        UpdateNetworkInstance.postProcessResponse(mockExecution);

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        // verify(mockExecution).setVariable("prefix", Prefix)

        verify(mockExecution).setVariable(Prefix + "Success", true);

    }

    @Test
    // @Ignore
    public void processRollbackData() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");

        // preProcessRequest(DelegateExecution execution)
        UpdateNetworkInstance UpdateNetworkInstance = new UpdateNetworkInstance();
        UpdateNetworkInstance.processRollbackData(mockExecution);

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

    }

    private ExecutionEntity setupMock() {

        ProcessDefinition mockProcessDefinition = mock(ProcessDefinition.class);
        when(mockProcessDefinition.getKey()).thenReturn("UpdateNetworkInstance");
        RepositoryService mockRepositoryService = mock(RepositoryService.class);
        when(mockRepositoryService.getProcessDefinition(null)).thenReturn(mockProcessDefinition);
        when(mockProcessDefinition.getKey()).thenReturn("UpdateNetworkInstance");
        when(mockProcessDefinition.getId()).thenReturn("100");
        ProcessEngineServices mockProcessEngineServices = mock(ProcessEngineServices.class);
        when(mockProcessEngineServices.getRepositoryService()).thenReturn(mockRepositoryService);

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables

        when(mockExecution.getId()).thenReturn("100");
        when(mockExecution.getProcessDefinitionId()).thenReturn("UpdateNetworkInstance");
        when(mockExecution.getProcessInstanceId()).thenReturn("UpdateNetworkInstance");
        when(mockExecution.getProcessEngineServices()).thenReturn(mockProcessEngineServices);
        when(mockExecution.getProcessEngineServices().getRepositoryService()
                .getProcessDefinition(mockExecution.getProcessDefinitionId())).thenReturn(mockProcessDefinition);

        return mockExecution;
    }

}
