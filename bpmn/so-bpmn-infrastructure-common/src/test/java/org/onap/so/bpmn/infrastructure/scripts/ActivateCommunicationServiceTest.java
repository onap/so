/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 # Copyright (c) 2019, CMCC Technologies Co., Ltd.
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
 #
 # Licensed under the Apache License, Version 2.0 (the "License")
 # you may not use this file except in compliance with the License.
 # You may obtain a copy of the License at
 #
 #       http://www.apache.org/licenses/LICENSE-2.0
 #
 # Unless required by applicable law or agreed to in writing, software
 # distributed under the License is distributed on an "AS IS" BASIS,
 # WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 # See the License for the specific language governing permissions and
 # limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.infrastructure.scripts;

import java.io.IOException;
import java.util.ArrayList;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

public class ActivateCommunicationServiceTest extends MsoGroovyTest {

    @Before
    public void init() throws IOException {
        super.init("ActivateCommunicationService");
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

        ActivateCommunicationService service = new ActivateCommunicationService();
        service.preProcessRequest(mockExecution);
        Mockito.verify(mockExecution, times(6)).setVariable((String) captor.capture(), captor.capture());
    }

    @Test
    public void testPrepareInitOperationStatus() throws Exception {

        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("operationId")).thenReturn("54321");

        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("11111");

        ActivateCommunicationService service = new ActivateCommunicationService();

        service.prepareInitOperationStatus(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("updateOperationStatus"), captor.capture());
        String res = (String) captor.getValue();
        assertNotNull(res);
    }


    @Test
    public void testSendSyncResponse() throws Exception {
        when(mockExecution.getVariable("operationId")).thenReturn("123456");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        ActivateCommunicationService service = new ActivateCommunicationService();
        service.sendSyncResponse(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sentSyncResponse"), captor.capture());
        var updateVolumeGroupRequest = captor.getValue();
        assertEquals(updateVolumeGroupRequest, true);
    }

    @Test
    public void testPreRequestSend2NSMF() throws Exception {
        when(mockExecution.getVariable("e2e_service-instance.service-instance-id")).thenReturn("12333");
        when(mockExecution.getVariable("requestParam")).thenReturn("activate");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("test111");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5GConsumer");
        ActivateCommunicationService service = new ActivateCommunicationService();
        service.preRequestSend2NSMF(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("CSMF_NSMFRequest"), captor.capture());
        String resultSuccess = (String) captor.getValue();

        String expect = ("\n" + "                {\n" + "                    \"globalSubscriberId\":\"test111\",\n"
                + "                    \"serviceType\":\"5GConsumer\"\n" + "                }\n" + "            ");
        assertEquals(expect.replaceAll("\\s+", ""), resultSuccess.replaceAll("\\s+", ""));
    }

    @Test
    public void testProcessNSMFResponseSuccess() throws Exception {
        when(mockExecution.getVariable("CSMF_NSMFResponseCode")).thenReturn(202);
        when(mockExecution.getVariable("CSMF_NSMFResponse")).thenReturn(("\n" + "                {                  \n"
                + "                    \"operationId\": \"e3819a23-3777-4172-a834-35ee78acf3f4\"\n"
                + "                }\n" + "        "));

        ActivateCommunicationService service = new ActivateCommunicationService();
        service.processNSMFResponse(mockExecution);
        Mockito.verify(mockExecution, times(2)).setVariable((String) captor.capture(), captor.capture());
        var resultSuccess = captor.getAllValues();

        var expect = new ArrayList<>();
        expect.add("e2eOperationId");
        expect.add("e3819a23-3777-4172-a834-35ee78acf3f4");
        expect.add("ProcessNsmfSuccess");
        expect.add("OK");
        assertEquals(expect, resultSuccess);
    }

    @Test
    public void testProcessNSMFResponseError() throws Exception {
        when(mockExecution.getVariable("CSMF_NSMFResponseCode")).thenReturn(500);
        ActivateCommunicationService service = new ActivateCommunicationService();
        service.processNSMFResponse(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("ProcessNsmfSuccess"), captor.capture());
        String resultSuccess = (String) captor.getValue();
        assertEquals("ERROR", resultSuccess);
    }

    @Test
    public void testPrepareUpdateOperationStatus() throws Exception {
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("operationId")).thenReturn("54321");
        when(mockExecution.getVariable("operationType")).thenReturn("activate");

        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("11111");
        when(mockExecution.getVariable("mso.adapters.openecomp.db.endpoint"))
                .thenReturn("http://localhost:28090/dbadapters/RequestsDbAdapter");
        ActivateCommunicationService service = new ActivateCommunicationService();

        service.prepareUpdateOperationStatus(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("updateOperationStatus"), captor.capture());
        String res = (String) captor.getValue();

        String expect = getExpectPayload("updateServiceOperationStatus", "processing", "20",
                "communication service activate operation processing: waiting nsmf service create finished");

        assertEquals(expect.replaceAll("\\s+", ""), res.replaceAll("\\s+", ""));
    }

    private static String getExpectPayload(String type, String result, String progress, String operationContent) {
        String expect = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                            <soapenv:Header/>\n" + "                            <soapenv:Body>\n"
                + "                                <ns:%s xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                                    <serviceId>12345</serviceId>\n"
                + "                                    <operationId>54321</operationId>\n"
                + "                                    <operationType>activate</operationType>\n"
                + "                                    <userId>11111</userId>\n"
                + "                                    <result>%s</result>\n"
                + "                                    <operationContent>%s</operationContent>\n"
                + "                                    <progress>%s</progress>\n"
                + "                                    <reason></reason>\n"
                + "                                </ns:%s>\n" + "                            </soapenv:Body>\n"
                + "                   </soapenv:Envelope>\n" + "                ").formatted(type, result,
                        operationContent, progress, type);
        return expect;
    }

    @Test
    public void testPrepareCallCheckProcessStatus() throws Exception {
        ActivateCommunicationService service = new ActivateCommunicationService();
        service.prepareCallCheckProcessStatus(mockExecution);
        Mockito.verify(mockExecution, times(9)).setVariable((String) captor.capture(), captor.capture());
        var resultSuccess = captor.getAllValues();
        assertNotNull(resultSuccess);
    }

    @Test
    public void testPrepareCompleteStatus() throws Exception {
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("operationId")).thenReturn("54321");
        when(mockExecution.getVariable("operationType")).thenReturn("activate");
        when(mockExecution.getVariable("operationContent"))
                .thenReturn("communication service activate operation finished");

        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("11111");
        when(mockExecution.getVariable("operationStatus")).thenReturn("deactivated");
        ActivateCommunicationService service = new ActivateCommunicationService();

        service.prepareCompleteStatus(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("updateOperationStatus"), captor.capture());
        String res = (String) captor.getValue();

        String expect = getExpectPayload("updateServiceOperationStatus", "deactivated", "100",
                "communication service activate operation finished");

        assertEquals(expect.replaceAll("\\s+", ""), res.replaceAll("\\s+", ""));
    }

}
