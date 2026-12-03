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

import org.camunda.bpm.engine.ProcessEngineServices;
import org.camunda.bpm.engine.RepositoryService;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.camunda.bpm.engine.repository.ProcessDefinition;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.mockito.MockitoAnnotations;
import org.mockito.ArgumentCaptor;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.WorkflowException;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import com.github.tomakehurst.wiremock.junit.WireMockRule;

public class CreateNetworkInstanceTest {

    @Rule
    public WireMockRule wireMockRule = new WireMockRule(8090);

    String Prefix = "CRENI_";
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
                    + "\t\t\t\t\t      <action>CREATE</action>\n" + "\t\t\t\t\t      <source>VID</source>\n"
                    + "\t\t\t\t\t   </request-info>\n"
                    + "\t\t\t\t\t\t<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t\t\t<aetgt:ErrorMessage>Received error from SDN-C: No availability zone available.</aetgt:ErrorMessage>\n"
                    + "\t\t\t\t\t\t\t<aetgt:ErrorCode>5300</aetgt:ErrorCode>\n"
                    + "\t\t\t\t\t\t</aetgt:WorkflowException>\n" + "\t\t\t\t\t</aetgt:FalloutHandlerRequest>");

    String completeMsoProcessRequest =
            ("<aetgt:MsoCompletionRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                            xmlns:ns=\"http://org.onap/so/request/types/v1\"\n"
                    + "                            xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "      <action>CREATE</action>\n" + "      <source>VID</source>\n" + "   </request-info>\n"
                    + "   <aetgt:status-message>Network has been created successfully.</aetgt:status-message>\n"
                    + "   <aetgt:networkId>fb03f6f0-9012-41c4-87d8-1dbf3c22b889</aetgt:networkId>\n"
                    + "   <aetgt:mso-bpel-name>BPMN Network action: CREATE</aetgt:mso-bpel-name>\n"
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

        verify(mockExecution).setVariable(Prefix + "Success", false);

        verify(mockExecution).setVariable(Prefix + "CompleteMsoProcessRequest", "");
        verify(mockExecution).setVariable(Prefix + "FalloutHandlerRequest", "");
        verify(mockExecution).setVariable(Prefix + "isSilentSuccess", false);

    }

    @Test
    // @Ignore
    public void preProcessRequest() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(jsonIncomingRequest);

        // preProcessRequest(DelegateExecution execution)
        CreateNetworkInstance CreateNetworkInstance = new CreateNetworkInstance();
        CreateNetworkInstance.preProcessRequest(mockExecution);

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
        CreateNetworkInstance CreateNetworkInstance = new CreateNetworkInstance();
        CreateNetworkInstance.getNetworkModelInfo(mockExecution);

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
        CreateNetworkInstance CreateNetworkInstance = new CreateNetworkInstance();
        CreateNetworkInstance.sendSyncResponse(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable("CreateNetworkInstanceResponseCode", "202");

    }

    @Test
    // @Ignore
    public void sendSyncError() {

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("isAsyncProcess")).thenReturn(true);
        when(mockExecution.getVariable("mso-request-id")).thenReturn("e8ebf6a0-f8ea-4dc0-8b99-fe98a87722d6");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");

        CreateNetworkInstance CreateNetworkInstance = new CreateNetworkInstance();
        CreateNetworkInstance.sendSyncError(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable("CreateNetworkInstanceResponseCode", "500");

    }

    @Test
    // @Ignore
    public void prepareDBRequestError() {

        WorkflowException sndcWorkflowException = new WorkflowException("CreateNetworkInstance", 500,
                "Received error from SDN-C: No availability zone available");

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("WorkflowException")).thenReturn(sndcWorkflowException);
        // when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        when(mockExecution.getVariable(Prefix + "requestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("networkId")).thenReturn("");
        when(mockExecution.getVariable("networkName")).thenReturn("");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");

        CreateNetworkInstance createNetworkInstance = spy(CreateNetworkInstance.class);
        doNothing().when(createNetworkInstance).setBasicDBAuthHeader(mockExecution, "true");
        createNetworkInstance.prepareDBRequestError(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "createDBRequest", createDBRequestError);

    }

    @Test
    // @Ignore
    public void prepareCompletion() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable(Prefix + "dbReturnCode")).thenReturn("200");
        when(mockExecution.getVariable("networkId")).thenReturn("fb03f6f0-9012-41c4-87d8-1dbf3c22b889");

        // postProcessResponse(DelegateExecution execution)
        CreateNetworkInstance CreateNetworkInstance = new CreateNetworkInstance();
        CreateNetworkInstance.prepareCompletion(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        ArgumentCaptor<String> completionCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "Success", true);
        verify(mockExecution).setVariable(eq(Prefix + "CompleteMsoProcessRequest"), completionCaptor.capture());
        assertNotNull(completionCaptor.getValue());

    }

    @Test
    // @Ignore
    public void buildErrorResponse() {

        WorkflowException sndcWorkflowException = new WorkflowException("CreateNetworkInstance", 5300,
                "Received error from SDN-C: No availability zone available.");

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("b69c9054-da09-4a2c-adf5-51042b62bfac");
        // when(mockExecution.getVariable("WorkflowException")).thenReturn(sndcWorkflowException)
        when(mockExecution.getVariable("WorkflowException")).thenReturn(sndcWorkflowException);

        // buildErrorResponse(DelegateExecution execution)
        CreateNetworkInstance CreateNetworkInstance = new CreateNetworkInstance();
        CreateNetworkInstance.buildErrorResponse(mockExecution);

        verify(mockExecution, atLeast(1)).setVariable("prefix", "CRENI_");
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
        CreateNetworkInstance CreateNetworkInstance = new CreateNetworkInstance();
        CreateNetworkInstance.postProcessResponse(mockExecution);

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
        CreateNetworkInstance CreateNetworkInstance = new CreateNetworkInstance();
        CreateNetworkInstance.processRollbackData(mockExecution);

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

    }

    private ExecutionEntity setupMock() {

        ProcessDefinition mockProcessDefinition = mock(ProcessDefinition.class);
        when(mockProcessDefinition.getKey()).thenReturn("CreateNetworkInstance");
        RepositoryService mockRepositoryService = mock(RepositoryService.class);
        when(mockRepositoryService.getProcessDefinition(null)).thenReturn(mockProcessDefinition);
        when(mockProcessDefinition.getKey()).thenReturn("CreateNetworkInstance");
        when(mockProcessDefinition.getId()).thenReturn("100");
        ProcessEngineServices mockProcessEngineServices = mock(ProcessEngineServices.class);
        when(mockProcessEngineServices.getRepositoryService()).thenReturn(mockRepositoryService);

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables

        when(mockExecution.getId()).thenReturn("100");
        when(mockExecution.getProcessDefinitionId()).thenReturn("CreateNetworkInstance");
        when(mockExecution.getProcessInstanceId()).thenReturn("CreateNetworkInstance");
        when(mockExecution.getProcessEngineServices()).thenReturn(mockProcessEngineServices);
        when(mockExecution.getProcessEngineServices().getRepositoryService()
                .getProcessDefinition(mockExecution.getProcessDefinitionId())).thenReturn(mockProcessDefinition);

        return mockExecution;
    }

}
