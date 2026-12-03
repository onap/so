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
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import com.github.tomakehurst.wiremock.junit.WireMockRule;

public class CreateGenericAlaCarteServiceInstanceTest {

    @Rule
    public WireMockRule wireMockRule = new WireMockRule(8090);

    String Prefix = "CRESI_";
    MsoUtils utils = new MsoUtils();
    JsonUtils jsonUtil = new JsonUtils();
    VidUtils vidUtils = new VidUtils(null);

    String createDBRequestError = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
            + "						<soapenv:Header/>\n" + "						<soapenv:Body>\n"
            + "							<ns:updateInfraRequest xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
            + "								<requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "								<lastModifiedBy>BPMN</lastModifiedBy>\n"
            + "								<statusMessage>Received error from SDN-C: No availability zone available</statusMessage>\n"
            + "								<responseBody></responseBody>\n"
            + "								<requestStatus>FAILED</requestStatus>\n"
            + "								<vnfOutputs>&lt;network-id&gt;&lt;/network-id&gt;&lt;network-name&gt;&lt;/network-names&gt;</vnfOutputs>\n"
            + "							</ns:updateInfraRequest>\n" + "					   	</soapenv:Body>\n"
            + "					   </soapenv:Envelope>");

    String falloutHandlerRequest =
            ("<aetgt:FalloutHandlerRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "					                             xmlns:ns=\"http://org.onap/so/request/types/v1\"\n"
                    + "					                             xmlns:wfsch=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "					   <request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "					      <request-id>b69c9054-da09-4a2c-adf5-51042b62bfac</request-id>\n"
                    + "					      <action>CREATE</action>\n" + "					      <source>VID</source>\n"
                    + "					   </request-info>\n"
                    + "						<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "							<aetgt:ErrorMessage>Received error from SDN-C: No availability zone available.</aetgt:ErrorMessage>\n"
                    + "							<aetgt:ErrorCode>5300</aetgt:ErrorCode>\n"
                    + "						</aetgt:WorkflowException>\n" + "					</aetgt:FalloutHandlerRequest>");

    String completeMsoProcessRequest =
            ("<aetgt:MsoCompletionRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                            xmlns:ns=\"http://org.onap/so/request/types/v1\"\n"
                    + "                            xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "      <action>CREATE</action>\n" + "      <source>VID</source>\n" + "   </request-info>\n"
                    + "   <aetgt:status-message>Network has been created successfully.</aetgt:status-message>\n"
                    + "   <aetgt:mso-bpel-name>BPMN Network action: CREATE</aetgt:mso-bpel-name>\n"
                    + "</aetgt:MsoCompletionRequest>");

    String jsonIncomingRequest = ("{\n" + "        \"requestDetails\": {\n" + "        \"modelInfo\": {\n"
            + "        \"modelType\": \"service\",\n"
            + "        \"modelInvariantId\": \"1de901ed-17af-4b03-bc1f-41659cfa27cb\",\n"
            + "        \"modelVersionId\": \"ace39141-09ec-4068-b06d-ac6b23bdc6e0\",\n"
            + "        \"modelName\": \"demoVLB\",\n" + "        \"modelVersion\": \"1.0\"\n" + "        },\n"
            + "        \"cloudConfiguration\" : {\n" + "        \"lcpCloudRegionId\": \"RegionOne\",\n"
            + "        \"tenantId\": \"onap\"\n" + "        },\n" + "        \"subscriberInfo\": {\n"
            + "        \"globalSubscriberId\": \"Demonstration\",\n" + "        \"subscriberName\": \"Demonstration\"\n"
            + "        },\n" + "        \"requestInfo\": {\n" + "        \"instanceName\": \"sample-instance-2\",\n"
            + "        \"productFamilyId\": \"a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb\",\n"
            + "        \"source\": \"VID\",\n" + "        \"requestorId\":\"1234\",\n"
            + "        \"suppressRollback\": \"false\"\n" + "        },\n" + "        \"requestParameters\": {\n"
            + "        \"subscriptionServiceType\": \"vLB\"\n" + "        }\n" + "        }\n" + "        }");

    @Before
    public void init() {
        MockitoAnnotations.initMocks(this);

    }

    public void initializeVariables(DelegateExecution mockExecution) {

        // verify(mockExecution).setVariable(Prefix + "Success", false)

        // verify(mockExecution).setVariable(Prefix + "CompleteMsoProcessRequest", "")
        // verify(mockExecution).setVariable(Prefix + "FalloutHandlerRequest", "")
        // verify(mockExecution).setVariable(Prefix + "isSilentSuccess", false)

    }

    @Test
    // @Ignore
    public void preProcessRequest() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(jsonIncomingRequest);
        try {

            // preProcessRequest(DelegateExecution execution)
            CreateGenericALaCarteServiceInstance createGenericALaCarteServiceInstance =
                    new CreateGenericALaCarteServiceInstance();
            createGenericALaCarteServiceInstance.preProcessRequest(mockExecution);

            // verify(mockExecution).getVariable("isDebugLogEnabled")
            // verify(mockExecution).setVariable("prefix", Prefix)

            initializeVariables(mockExecution);
            // verify(mockExecution).setVariable(Prefix + "Success", false)
        } catch (Exception e) {
            // ignore
        }
    }

    @Test
    // @Ignore
    public void sendSyncResponse() {


        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("isAsyncProcess")).thenReturn(true);
        when(mockExecution.getVariable("mso-request-id")).thenReturn("e8ebf6a0-f8ea-4dc0-8b99-fe98a87722d6");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        try {
            // preProcessRequest(DelegateExecution execution)
            CreateGenericALaCarteServiceInstance createGenericALaCarteServiceInstance =
                    new CreateGenericALaCarteServiceInstance();
            createGenericALaCarteServiceInstance.sendSyncResponse(mockExecution);

            // verify(mockExecution).setVariable("prefix", Prefix)
            // verify(mockExecution).setVariable("createServiceRestRequest", "202")
        } catch (Exception e) {
            // ignore
        }
    }

    @Test
    // @Ignore
    public void sendSyncError() {


        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("isAsyncProcess")).thenReturn(true);
        when(mockExecution.getVariable("mso-request-id")).thenReturn("e8ebf6a0-f8ea-4dc0-8b99-fe98a87722d6");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        try {
            CreateGenericALaCarteServiceInstance createGenericALaCarteServiceInstance =
                    new CreateGenericALaCarteServiceInstance();
            createGenericALaCarteServiceInstance.sendSyncError(mockExecution);

            // verify(mockExecution).setVariable("prefix", Prefix)
            // verify(mockExecution).setVariable("createServiceRestRequest", "500")
        } catch (Exception e) {
            // ignore
        }
    }

    private ExecutionEntity setupMock() {

        ProcessDefinition mockProcessDefinition = mock(ProcessDefinition.class);
        when(mockProcessDefinition.getKey()).thenReturn("CreateGenericALaCarteSeviceInstance");
        RepositoryService mockRepositoryService = mock(RepositoryService.class);

        when(mockProcessDefinition.getKey()).thenReturn("CreateGenericALaCarteSeviceInstance");
        when(mockProcessDefinition.getId()).thenReturn("100");
        ProcessEngineServices mockProcessEngineServices = mock(ProcessEngineServices.class);
        when(mockProcessEngineServices.getRepositoryService()).thenReturn(mockRepositoryService);

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables

        when(mockExecution.getId()).thenReturn("100");
        when(mockExecution.getProcessDefinitionId()).thenReturn("CreateGenericALaCarteSeviceInstance");
        when(mockExecution.getProcessInstanceId()).thenReturn("CreateGenericALaCarteSeviceInstance");
        when(mockExecution.getProcessEngineServices()).thenReturn(mockProcessEngineServices);
        when(mockExecution.getProcessEngineServices().getRepositoryService()
                .getProcessDefinition(mockExecution.getProcessDefinitionId())).thenReturn(mockProcessDefinition);

        return mockExecution;
    }
}
