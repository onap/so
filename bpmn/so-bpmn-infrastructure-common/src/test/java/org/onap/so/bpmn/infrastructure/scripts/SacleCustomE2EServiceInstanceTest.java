/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 - 2018 AT&T Intellectual Property. All rights reserved.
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


import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.*;
import org.apache.commons.lang3.*;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import com.github.tomakehurst.wiremock.junit.WireMockRule;

@RunWith(MockitoJUnitRunner.class)
public class SacleCustomE2EServiceInstanceTest {
    @Rule
    public WireMockRule wireMockRule = new WireMockRule(8090);

    String Prefix = "CRESI_";
    ExceptionUtil exceptionUtil = new ExceptionUtil();
    String globalSubscriberId = "test_custormer";
    String requestDescription = "request description for test";
    MsoUtils utils = new MsoUtils();

    String jsonIncomingRequest = ("{\"service\":{\n"
            + "                                        \"serviceType\":\"example-service-type\",\n"
            + "                                        \"globalSubscriberId\":\"test_custormer\",\n"
            + "                                        \"resources\":[\n"
            + "                                            {\n"
            + "                                                \"resourceInstanceId\":\"ns111\",\n"
            + "                                                \"scaleType\":\"SCALE_NS\",\n"
            + "                                                \"scaleNsData\":{\n"
            + "                                                    \"scaleNsByStepsData\":{\n"
            + "                                                        \"numberOfSteps\":\"4\",\n"
            + "                                                        \"aspectId\":\"TIC_EDGE_HW\",\n"
            + "                                                        \"scalingDirection\":\"UP\"\n"
            + "                                                        }\n"
            + "                                                }\n" + "                                            },\n"
            + "                                            {\n"
            + "                                                \"resourceInstanceId\":\"ns333\",\n"
            + "                                                \"scaleType\":\"SCALE_NS\",\n"
            + "                                                \"scaleNsData\":{\n"
            + "                                                    \"scaleNsByStepsData\":{\n"
            + "                                                        \"numberOfSteps\":\"4\",\n"
            + "                                                        \"aspectId\":\"TIC_EDGE_HW\",\n"
            + "                                                        \"scalingDirection\":\"UP\"\n"
            + "                                                    }\n"
            + "                                                }\n"
            + "                                            }],\n"
            + "                                        \"serviceInstanceName\":\"XXXX\"\n"
            + "                                     },\n"
            + "                                     \"operationId\":\"0a5b1651-c56e-4263-8c26-c8f8a6ef72d8\"\n"
            + "                                   }");

    String xmlMsoCompletionRequest =
            ("<aetgt:MsoCompletionRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                            xmlns:ns=\"http://org.onap/so/request/types/v1\"\n"
                    + "                            xmlns:w1aaan0=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "   <w1aaan0:request-info>\n"
                    + "      <w1aaan0:request-id>56c881ad-6c9d-4b79-aacc-401e5640b47f</w1aaan0:request-id>\n"
                    + "      <w1aaan0:action>SCALE</w1aaan0:action>\n" + "      <w1aaan0:source>null</w1aaan0:source>\n"
                    + "   </w1aaan0:request-info>\n"
                    + "   <status-message>Service Instance was scaled successfully.</status-message>\n"
                    + "   <serviceInstanceId>56c881ad-6c9d-4b79-aacc-401e5640b47f</serviceInstanceId>\n"
                    + "   <mso-bpel-name>ScaleGenericALaCarteServiceInstance</mso-bpel-name>\n"
                    + "</aetgt:MsoCompletionRequest>");

    String requestInfo = ("<request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
            + "					<request-id>56c881ad-6c9d-4b79-aacc-401e5640b47f</request-id>\n"
            + "					<action>SCALE</action>\n" + "					<source>null</source>\n" + "				   </request-info>");

    String payload = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
            + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
            + "                        <soapenv:Header/>\n" + "                        <soapenv:Body>\n"
            + "                            <ns:updateServiceOperationStatus xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
            + "                            <serviceId>56c881ad-6c9d-4b79-aacc-401e5640b47f</serviceId>\n"
            + "                            <operationId>0a5b1651-c56e-4263-8c26-c8f8a6ef72d8</operationId>\n"
            + "                            <operationType>SCALE</operationType>\n"
            + "                            <userId></userId>\n"
            + "                            <result>processing</result>\n"
            + "                            <operationContent>Prepare service scaling</operationContent>\n"
            + "                            <progress>0</progress>\n" + "                            <reason></reason>\n"
            + "                        </ns:updateServiceOperationStatus>\n" + "                    </soapenv:Body>\n"
            + "                </soapenv:Envelope>");

    @Before
    public void init() {
        MockitoAnnotations.initMocks(this);
    }

    @Test
    public void preProcessRequestTest() throws Exception {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);

        // Initialize prerequisite variables

        when(mockExecution.getVariable("bpmnRequest")).thenReturn(jsonIncomingRequest);

        when(mockExecution.getVariable("mso-request-id")).thenReturn("56c881ad-6c9d-4b79-aacc-401e5640b47f");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("56c881ad-6c9d-4b79-aacc-401e5640b47f");

        ScaleCustomE2EServiceInstance scaleCustomE2EServiceInstance = new ScaleCustomE2EServiceInstance();
        scaleCustomE2EServiceInstance.preProcessRequest(mockExecution);

        verify(mockExecution).setVariable("globalSubscriberId", globalSubscriberId);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable("requestDescription", requestDescription);
    }

    @Test
    public void sendSyncResponseTest() throws Exception {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);

        when(mockExecution.getVariable("operationId")).thenReturn("3338b250-e995-4782-8936-081b66ba4dbf");


        ScaleCustomE2EServiceInstance scaleCustomE2EServiceInstance = new ScaleCustomE2EServiceInstance();
        scaleCustomE2EServiceInstance.sendSyncResponse(mockExecution);

        verify(mockExecution).setVariable("sentSyncResponse", true);
    }

    @Test
    public void prepareCompletionRequestTest() throws Exception {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);

        when(mockExecution.getVariable("msoRequestId")).thenReturn("56c881ad-6c9d-4b79-aacc-401e5640b47f");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("56c881ad-6c9d-4b79-aacc-401e5640b47f");

        ScaleCustomE2EServiceInstance scaleCustomE2EServiceInstance = new ScaleCustomE2EServiceInstance();
        scaleCustomE2EServiceInstance.prepareCompletionRequest(mockExecution);

        ArgumentCaptor<String> request = ArgumentCaptor.forClass(String.class);
        verify(mockExecution).setVariable(eq("CompleteMsoProcessRequest"), request.capture());
        assertEquals(withoutGeneratedPrefix(xmlMsoCompletionRequest), withoutGeneratedPrefix(request.getValue()));

    }

    @Test
    public void prepareInitServiceOperationStatusTest() throws Exception {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);

        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("56c881ad-6c9d-4b79-aacc-401e5640b47f");
        // when(mockExecution.getVariable("serviceInstanceName")).thenReturn("XXXX")
        when(mockExecution.getVariable("operationId")).thenReturn("0a5b1651-c56e-4263-8c26-c8f8a6ef72d8");

        ScaleCustomE2EServiceInstance scaleCustomE2EServiceInstance = new ScaleCustomE2EServiceInstance();
        scaleCustomE2EServiceInstance.prepareInitServiceOperationStatus(mockExecution);

        payload = utils.formatXml(payload);
        verify(mockExecution).setVariable("CVFMI_updateServiceOperStatusRequest", payload);
    }

    private static String withoutGeneratedPrefix(String xml) {
        return xml.replaceAll("w\\d+aaan\\d+", "generated");
    }
}
