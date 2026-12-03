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
import org.apache.commons.lang3.*;
import org.camunda.bpm.engine.ProcessEngineServices;
import org.camunda.bpm.engine.RepositoryService;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.camunda.bpm.engine.repository.ProcessDefinition;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.WorkflowException;
import com.github.tomakehurst.wiremock.junit.WireMockRule;

@RunWith(MockitoJUnitRunner.Silent.class)
public class DeleteNetworkInstanceTest {

    @Rule
    public WireMockRule wireMockRule = new WireMockRule(8090);

    String Prefix = "DELNI_";
    MsoUtils utils = new MsoUtils();

    String falloutHandlerRequest =
            ("<aetgt:FalloutHandlerRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "\t\t\t\t\t                             xmlns:ns=\"http://org.onap/so/request/types/v1\"\n"
                    + "\t\t\t\t\t                             xmlns:wfsch=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t   <request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "\t\t\t\t\t      <request-id>b69c9054-da09-4a2c-adf5-51042b62bfac</request-id>\n"
                    + "\t\t\t\t\t      <action>DELETE</action>\n" + "\t\t\t\t\t      <source>PORTAL</source>\n"
                    + "\t\t\t\t\t   </request-info>\n"
                    + "\t\t\t\t\t\t<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "   <aetgt:ErrorMessage>Received error from SDN-C: No availability zone available</aetgt:ErrorMessage>\n"
                    + "   <aetgt:ErrorCode>5300</aetgt:ErrorCode>\n"
                    + "   <aetgt:SourceSystemErrorCode>200</aetgt:SourceSystemErrorCode>\n"
                    + "</aetgt:WorkflowException>\n" + "\t\t\t\t\t</aetgt:FalloutHandlerRequest>");

    String falloutHandlerRequestObj =
            ("<aetgt:FalloutHandlerRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "\t\t\t\t\t                             xmlns:ns=\"http://org.onap/so/request/types/v1\"\n"
                    + "\t\t\t\t\t                             xmlns:wfsch=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t   <request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "\t\t\t\t\t      <request-id>b69c9054-da09-4a2c-adf5-51042b62bfac</request-id>\n"
                    + "\t\t\t\t\t      <action>DELETE</action>\n" + "\t\t\t\t\t      <source>PORTAL</source>\n"
                    + "\t\t\t\t\t   </request-info>\n"
                    + "\t\t\t\t\t\t<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t\t\t<aetgt:ErrorMessage>Received error from SDN-C: No availability zone available</aetgt:ErrorMessage>\n"
                    + "\t\t\t\t\t\t\t<aetgt:ErrorCode>7000</aetgt:ErrorCode>\n"
                    + "\t\t\t\t\t\t</aetgt:WorkflowException>\n" + "\t\t\t\t\t</aetgt:FalloutHandlerRequest>");

    String completeMsoProcessRequest =
            ("<aetgt:MsoCompletionRequest xmlns=\"http://org.onap/so/infra/vnf-request/v1\"\n"
                    + "                            xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                            xmlns:ns=\"http://org.onap/so/request/types/v1\">\n"
                    + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "      <action>DELETE</action>\n" + "      <source>VID</source>\n" + "   </request-info>\n"
                    + "   <aetgt:status-message>Network has been deleted successfully.</aetgt:status-message>\n"
                    + "   <aetgt:mso-bpel-name>BPMN Network action: DELETE</aetgt:mso-bpel-name>\n"
                    + "</aetgt:MsoCompletionRequest>");

    String deleteDBRequest = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
            + "                  xmlns:ns=\"http://org.onap.so/requestsdb\">\n" + "   <soapenv:Header/>\n"
            + "   <soapenv:Body>\n" + "      <ns:updateInfraRequest>\n"
            + "         <requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "         <lastModifiedBy>BPMN</lastModifiedBy>\n"
            + "         <statusMessage>Network successfully deleted.</statusMessage>\n" + "         <responseBody/>\n"
            + "         <requestStatus>COMPLETED</requestStatus>\n" + "         <progress>100</progress>\n"
            + "         <vnfOutputs>&lt;network-outputs xmlns=\"http://org.onap/so/infra/vnf-request/v1\" xmlns:aetgt=\"http://org.onap/so/infra/vnf-request/v1\" xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"/&gt;</vnfOutputs>\n"
            + "      </ns:updateInfraRequest>\n" + "   </soapenv:Body>\n" + "</soapenv:Envelope>");

    String deleteDBRequestErrorObj = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
            + "\t\t\t\t\t\t<soapenv:Header/>\n" + "\t\t\t\t\t\t<soapenv:Body>\n"
            + "\t\t\t\t\t\t\t<ns:updateInfraRequest xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
            + "\t\t\t\t\t\t\t\t<requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "\t\t\t\t\t\t\t\t<lastModifiedBy>BPMN</lastModifiedBy>\n"
            + "\t\t\t\t\t\t\t\t<statusMessage>Received error from SDN-C: No availability zone available</statusMessage>\n"
            + "\t\t\t\t\t\t\t\t<responseBody></responseBody>\n"
            + "\t\t\t\t\t\t\t\t<requestStatus>FAILED</requestStatus>\n" + "\t\t\t\t\t\t\t\t<progress></progress>\n"
            + "\t\t\t\t\t\t\t\t<vnfOutputs>&lt;network-outputs xmlns=\"http://org.onap/so/infra/vnf-request/v1\" xmlns:aetgt=\"http://org.onap/so/infra/vnf-request/v1\" xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"/&gt;</vnfOutputs>\n"
            + "\t\t\t\t\t\t\t</ns:updateInfraRequest>\n" + "\t\t\t\t\t   \t</soapenv:Body>\n"
            + "\t\t\t\t\t   </soapenv:Envelope>");

    String deleteDBRequestErrorString =
            ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
                    + "\t\t\t\t\t\t<soapenv:Header/>\n" + "\t\t\t\t\t\t<soapenv:Body>\n"
                    + "\t\t\t\t\t\t\t<ns:updateInfraRequest xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                    + "\t\t\t\t\t\t\t\t<requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
                    + "\t\t\t\t\t\t\t\t<lastModifiedBy>BPMN</lastModifiedBy>\n"
                    + "\t\t\t\t\t\t\t\t<statusMessage>Received error from SDN-C: No availability zone available</statusMessage>\n"
                    + "\t\t\t\t\t\t\t\t<responseBody></responseBody>\n"
                    + "\t\t\t\t\t\t\t\t<requestStatus>FAILED</requestStatus>\n"
                    + "\t\t\t\t\t\t\t\t<progress></progress>\n"
                    + "\t\t\t\t\t\t\t\t<vnfOutputs>&lt;network-outputs xmlns=\"http://org.onap/so/infra/vnf-request/v1\" xmlns:aetgt=\"http://org.onap/so/infra/vnf-request/v1\" xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"/&gt;</vnfOutputs>\n"
                    + "\t\t\t\t\t\t\t</ns:updateInfraRequest>\n" + "\t\t\t\t\t   \t</soapenv:Body>\n"
                    + "\t\t\t\t\t   </soapenv:Envelope>");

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
            + "\t\t  \"relatedInstanceList\": [ \n" + "\t\t  \t{  \n" + "    \t  \t\t\"relatedInstance\": {\n"
            + "       \t\t\t\t\"instanceId\": \"f70e927b-6087-4974-9ef8-c5e4d5847ca4\",\n"
            + "       \t\t\t\t\"modelInfo\": {   \n" + "          \t\t\t\t\"modelType\": \"serviceT\",\n"
            + "          \t\t\t\t\"modelId\": \"modelI\",\n"
            + "          \t\t\t\t\"modelNameVersionId\": \"modelNameVersionI\",\n"
            + "          \t\t\t\t\"modelName\": \"modleNam\",\n" + "          \t\t\t\t\"modelVersion\": \"1\"\n"
            + "       \t  \t\t\t}\n" + "        \t\t}\n" + "     \t\t}\n" + "\t\t  ],\n"
            + "\t\t  \"requestParameters\": {\n" + "  \t\t\t\"userParams\": [\t\n" + "               {\n"
            + "\t\t\t\t \"name\": \"someUserParam1\",\n" + "\t\t\t\t \"value\": \"someValue1\"\n" + "\t\t\t   }\n"
            + "            ]\n" + "\t\t  }\n" + "  }}");

    // - - - - - - - -

    @Before
    public void init() {
        MockitoAnnotations.initMocks(this);
    }

    @Test
    // @Ignore
    public void preProcessRequest() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(jsonIncomingRequest);

        DeleteNetworkInstance DeleteNetworkInstance = new DeleteNetworkInstance();
        DeleteNetworkInstance.preProcessRequest(mockExecution);

        verify(mockExecution).getVariable("isDebugLogEnabled");
        verify(mockExecution).setVariable("prefix", Prefix);

        // verify variable initialization
        initializeVariables(mockExecution);

    }

    public void initializeVariables(DelegateExecution mockExecution) {

        verify(mockExecution).setVariable(Prefix + "Success", false);

        verify(mockExecution).setVariable(Prefix + "CompleteMsoProcessRequest", "");
        verify(mockExecution).setVariable(Prefix + "FalloutHandlerRequest", "");
        verify(mockExecution).setVariable(Prefix + "isSilentSuccess", false);

    }

    @Test
    // @Ignore
    public void getNetworkModelInfo() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");

        // preProcessRequest(DelegateExecution execution)
        DeleteNetworkInstance DeleteNetworkInstance = new DeleteNetworkInstance();
        DeleteNetworkInstance.getNetworkModelInfo(mockExecution);

        verify(mockExecution).getVariable("isDebugLogEnabled");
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
        DeleteNetworkInstance DeleteNetworkInstance = new DeleteNetworkInstance();
        DeleteNetworkInstance.sendSyncResponse(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable("DeleteNetworkInstanceResponseCode", "202");

    }

    @Test
    // @Ignore
    public void sendSyncError() {

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("isAsyncProcess")).thenReturn(true);
        when(mockExecution.getVariable("mso-request-id")).thenReturn("e8ebf6a0-f8ea-4dc0-8b99-fe98a87722d6");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");

        DeleteNetworkInstance DeleteNetworkInstance = new DeleteNetworkInstance();
        DeleteNetworkInstance.sendSyncError(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable("DeleteNetworkInstanceResponseCode", "500");

    }

    @Test
    // @Ignore
    public void prepareCompletion() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "source")).thenReturn("PORTAL");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");

        // postProcessResponse(DelegateExecution execution)
        DeleteNetworkInstance DeleteNetworkInstance = new DeleteNetworkInstance();
        DeleteNetworkInstance.prepareCompletion(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        verify(mockExecution).getVariable("isDebugLogEnabled");
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "CompleteMsoProcessRequest", completeMsoProcessRequest);

    }

    @Test
    // @Ignore
    public void prepareDBRequestError() {

        WorkflowException sndcWorkflowExceptionObj = new WorkflowException("CreateNetworkV2", 500,
                "Received error from SDN-C: No availability zone available");

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "requestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("WorkflowException")).thenReturn(sndcWorkflowExceptionObj);
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        // preProcessRequest(DelegateExecution execution)
        DeleteNetworkInstance DeleteNetworkInstance = new DeleteNetworkInstance();
        DeleteNetworkInstance.prepareDBRequestError(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "deleteDBRequest", deleteDBRequestErrorObj);

    }

    @Test
    // @Ignore
    public void postProcessResponse() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("CMSO_ResponseCode")).thenReturn("200");

        // postProcessResponse(DelegateExecution execution)
        DeleteNetworkInstance DeleteNetworkInstance = new DeleteNetworkInstance();
        DeleteNetworkInstance.postProcessResponse(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "Success", true);

    }

    @Test
    // @Ignore
    public void buildErrorResponse_FalloutHandlerRequest() {

        WorkflowException sndcWorkflowExceptionObj = new WorkflowException("DeleteNetworkInstance", 7000,
                "Received error from SDN-C: No availability zone available");

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("b69c9054-da09-4a2c-adf5-51042b62bfac");
        when(mockExecution.getVariable("WorkflowException")).thenReturn(sndcWorkflowExceptionObj);
        when(mockExecution.getVariable(Prefix + "source")).thenReturn("PORTAL");

        // buildErrorResponse(DelegateExecution execution)
        DeleteNetworkInstance DeleteNetworkInstance = new DeleteNetworkInstance();
        DeleteNetworkInstance.buildErrorResponse(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "Success", false);
        verify(mockExecution).setVariable(Prefix + "FalloutHandlerRequest", falloutHandlerRequestObj);

    }

    private ExecutionEntity setupMock() {

        ProcessDefinition mockProcessDefinition = mock(ProcessDefinition.class);
        when(mockProcessDefinition.getKey()).thenReturn("DeleteNetworkInstance");
        RepositoryService mockRepositoryService = mock(RepositoryService.class);
        when(mockRepositoryService.getProcessDefinition(null)).thenReturn(mockProcessDefinition);
        when(mockProcessDefinition.getKey()).thenReturn("DeleteNetworkInstance");
        when(mockProcessDefinition.getId()).thenReturn("100");
        ProcessEngineServices mockProcessEngineServices = mock(ProcessEngineServices.class);
        when(mockProcessEngineServices.getRepositoryService()).thenReturn(mockRepositoryService);

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables

        when(mockExecution.getId()).thenReturn("100");
        when(mockExecution.getProcessDefinitionId()).thenReturn("DeleteNetworkInstance");
        when(mockExecution.getProcessInstanceId()).thenReturn("DeleteNetworkInstance");
        when(mockExecution.getProcessEngineServices()).thenReturn(mockProcessEngineServices);
        when(mockExecution.getProcessEngineServices().getRepositoryService()
                .getProcessDefinition(mockExecution.getProcessDefinitionId())).thenReturn(mockProcessDefinition);

        return mockExecution;

    }

}
