/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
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
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.onap.so.beans.nsmf.CustomerInfo;
import org.onap.so.beans.nsmf.OperationType;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

public class ActivateSliceServiceTest extends MsoGroovyTest {
    @Before
    public void init() throws IOException {
        mockExecution = setupMock("ActivateSliceService");
    }

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

    @Test
    public void testPreProcessRequest() throws Exception {

        String req = ("\n" + "                {\n" + "                    \"globalSubscriberId\": \"5GCustomer\",\n"
                + "                    \"serviceType\": \"5G\",\n"
                + "                    \"operationId\": \"test123\"\n" + "                }\n" + "            ");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(req);
        when(mockExecution.getVariable("mso-request-id")).thenReturn("54321");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("operationType")).thenReturn("activation");


        ActivateSliceService service = new ActivateSliceService();
        service.preProcessRequest(mockExecution);
        Mockito.verify(mockExecution, times(7)).setVariable((String) captor.capture(), captor.capture());
    }

    @Test
    public void testPrepareInitOperationStatus() throws Exception {

        CustomerInfo customerInfo = CustomerInfo.builder().serviceInstanceId("12345").operationId("54321")
                .globalSubscriberId("11111").operationType(OperationType.ACTIVATE).build();
        when(mockExecution.getVariable("customerInfo")).thenReturn(customerInfo);

        ActivateSliceService service = new ActivateSliceService();

        service.prepareInitServiceOperationStatus(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("updateOperationStatus"), captor.capture());
        String res = (String) captor.getValue();
        assertNotNull(res);
    }

    @Test
    public void testSendSyncResponse() throws Exception {
        CustomerInfo customerInfo = CustomerInfo.builder().operationId("123456").serviceInstanceId("12345").build();
        when(mockExecution.getVariable("customerInfo")).thenReturn(customerInfo);
        when(mockExecution.getVariable("isAsyncProcess")).thenReturn("true");
        ActivateSliceService service = new ActivateSliceService();
        service.sendSyncResponse(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sentSyncResponse"), captor.capture());
        var updateVolumeGroupRequest = captor.getValue();
        assertEquals(updateVolumeGroupRequest, true);
    }

    private static String getExpectPayload(String type, String result, String progress, String operationType,
            String operationContent) {
        String expect = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                            <soapenv:Header/>\n" + "                            <soapenv:Body>\n"
                + "                                <ns:%s xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                                    <serviceId>12345</serviceId>\n"
                + "                                    <operationId>54321</operationId>\n"
                + "                                    <operationType>%s</operationType>\n"
                + "                                    <userId>11111</userId>\n"
                + "                                    <result>%s</result>\n"
                + "                                    <operationContent>%s</operationContent>\n"
                + "                                    <progress>%s</progress>\n"
                + "                                    <reason></reason>\n"
                + "                                </ns:%s>\n" + "                            </soapenv:Body>\n"
                + "                   </soapenv:Envelope>\n" + "                ").formatted(type, operationType,
                        result, operationContent, progress, type);
        return expect;
    }

    @Test
    public void testPrepareCompleteStatus() throws Exception {
        CustomerInfo customerInfo = CustomerInfo.builder().serviceInstanceId("12345").operationId("54321")
                .globalSubscriberId("11111").operationType(OperationType.ACTIVATE).build();
        when(mockExecution.getVariable("customerInfo")).thenReturn(customerInfo);
        ActivateSliceService service = new ActivateSliceService();

        service.prepareCompletionRequest(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("updateOperationStatus"), captor.capture());
        String res = (String) captor.getValue();

        String expect = getExpectPayload("updateServiceOperationStatus", "finished", "100", "activation",
                "action finished success");

        assertEquals(expect.replaceAll("\\s+", ""), res.replaceAll("\\s+", ""));
    }
}
