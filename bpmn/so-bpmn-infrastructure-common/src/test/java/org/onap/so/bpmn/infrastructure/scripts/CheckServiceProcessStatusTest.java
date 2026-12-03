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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

public class CheckServiceProcessStatusTest extends MsoGroovyTest {
    @Before
    public void init() throws IOException {
        super.init("CheckServiceProcessStatus");
    }

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);


    @Test
    public void testPreProcessRequest() {
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("operationId")).thenReturn("54321");

        var successConditions = new ArrayList<>();
        successConditions.add("finished");
        successConditions.add("completed");

        var errorConditions = new ArrayList<>();
        errorConditions.add("error");
        errorConditions.add("failed");

        when(mockExecution.getVariable("successConditions")).thenReturn(successConditions);
        when(mockExecution.getVariable("errorConditions")).thenReturn(errorConditions);


        CheckServiceProcessStatus serviceProcessStatus = new CheckServiceProcessStatus();
        serviceProcessStatus.preProcessRequest(mockExecution);
        Mockito.verify(mockExecution, times(9)).setVariable((String) captor.capture(), captor.capture());
    }


    @Test
    public void testPreCheckServiceStatusReq() throws Exception {
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("operationId")).thenReturn("54321");

        CheckServiceProcessStatus serviceProcessStatus = new CheckServiceProcessStatus();

        serviceProcessStatus.preCheckServiceStatusReq(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("getOperationStatus"), captor.capture());
        String res = (String) captor.getValue();
        String expect = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                            <soapenv:Header/>\n" + "                            <soapenv:Body>\n"
                + "                                <ns:getServiceOperationStatus xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                                    <serviceId>12345</serviceId>\n"
                + "                                    <operationId>54321</operationId>                       \n"
                + "                                </ns:getServiceOperationStatus>\n"
                + "                            </soapenv:Body>\n" + "                        </soapenv:Envelope>\n"
                + "                    ");
        assertEquals(expect.replaceAll("\\s+", ""), res.replaceAll("\\s+", ""));
    }


    @Test
    public void testHandlerServiceStatusRespSuccess() throws Exception {
        mockData();
        when(mockExecution.getVariable("dbResponseCode")).thenReturn(200);
        when(mockExecution.getVariable("dbResponse")).thenReturn(getDBResponse("finished"));
        var successConditions = new ArrayList<>();
        successConditions.add("finished");
        successConditions.add("completed");

        when(mockExecution.getVariable("successConditions")).thenReturn(successConditions);

        CheckServiceProcessStatus serviceProcessStatus = new CheckServiceProcessStatus();
        serviceProcessStatus.handlerServiceStatusResp(mockExecution);

        Mockito.verify(mockExecution, times(4)).setVariable((String) captor.capture(), captor.capture());
        var resultSuccess = captor.getAllValues();

        var expect = new ArrayList<>();
        expect.add("operationStatus");
        expect.add("finished");
        expect.add("operationContent");
        expect.add("communication service create operation finished success");
        expect.add("orchestrationStatus");
        expect.add("deactivated");
        expect.add("isAllFinished");
        expect.add("true");

        assertEquals(expect, resultSuccess);
    }


    @Test
    public void testHandlerServiceStatusRespError() throws Exception {
        mockData();
        when(mockExecution.getVariable("dbResponseCode")).thenReturn(200);
        when(mockExecution.getVariable("dbResponse")).thenReturn(getDBResponse("error"));

        var successConditions = new ArrayList<>();
        successConditions.add("finished");
        successConditions.add("completed");

        var errorConditions = new ArrayList<>();
        errorConditions.add("error");
        errorConditions.add("failed");

        when(mockExecution.getVariable("successConditions")).thenReturn(successConditions);
        when(mockExecution.getVariable("errorConditions")).thenReturn(errorConditions);

        CheckServiceProcessStatus serviceProcessStatus = new CheckServiceProcessStatus();
        serviceProcessStatus.handlerServiceStatusResp(mockExecution);

        Mockito.verify(mockExecution, times(4)).setVariable((String) captor.capture(), captor.capture());
        var resultSuccess = captor.getAllValues();

        var expect = new ArrayList<>();
        expect.add("operationStatus");
        expect.add("error");
        expect.add("operationContent");
        expect.add("communication service create operation finished with error");
        expect.add("orchestrationStatus");
        expect.add("error");
        expect.add("isAllFinished");
        expect.add("true");

        assertEquals(expect, resultSuccess);
    }


    @Test
    public void testHandlerServiceStatusRespProcessingNo() throws Exception {
        mockData();
        when(mockExecution.getVariable("dbResponseCode")).thenReturn(200);
        when(mockExecution.getVariable("dbResponse")).thenReturn(getDBResponse("processing"));
        when(mockExecution.getVariable("progress")).thenReturn(50);

        var successConditions = new ArrayList<>();
        successConditions.add("finished");
        successConditions.add("completed");

        var errorConditions = new ArrayList<>();
        errorConditions.add("error");
        errorConditions.add("failed");

        when(mockExecution.getVariable("successConditions")).thenReturn(successConditions);
        when(mockExecution.getVariable("errorConditions")).thenReturn(errorConditions);

        CheckServiceProcessStatus serviceProcessStatus = new CheckServiceProcessStatus();
        serviceProcessStatus.handlerServiceStatusResp(mockExecution);

        Mockito.verify(mockExecution, times(2)).setVariable((String) captor.capture(), captor.capture());
        var resultSuccess = captor.getAllValues();

        var expect = new ArrayList<>();
        expect.add("isNeedUpdateDB");
        expect.add("false");
        expect.add("isAllFinished");
        expect.add("false");

        assertEquals(expect.toString(), resultSuccess.toString());
    }


    @Test
    public void testHandlerServiceStatusRespProcessingYes() throws Exception {
        mockData();
        when(mockExecution.getVariable("dbResponseCode")).thenReturn(200);
        when(mockExecution.getVariable("dbResponse")).thenReturn(getDBResponse("processing"));
        when(mockExecution.getVariable("progress")).thenReturn(60);

        var successConditions = new ArrayList<>();
        successConditions.add("finished");
        successConditions.add("completed");

        var errorConditions = new ArrayList<>();
        errorConditions.add("error");
        errorConditions.add("failed");

        when(mockExecution.getVariable("successConditions")).thenReturn(successConditions);
        when(mockExecution.getVariable("errorConditions")).thenReturn(errorConditions);

        CheckServiceProcessStatus serviceProcessStatus = new CheckServiceProcessStatus();
        serviceProcessStatus.handlerServiceStatusResp(mockExecution);

        Mockito.verify(mockExecution, times(3)).setVariable((String) captor.capture(), captor.capture());
        var resultSuccess = captor.getAllValues();

        var expect = new ArrayList<>();
        expect.add("progress");
        expect.add("50");
        expect.add("isNeedUpdateDB");
        expect.add("true");
        expect.add("isAllFinished");
        expect.add("false");

        assertEquals(expect.toString(), resultSuccess.toString());
    }


    @Test
    public void testTimeWaitDelayNo() throws Exception {
        mockData();
        when(mockExecution.getVariable("startTime")).thenReturn(System.currentTimeMillis());
        CheckServiceProcessStatus serviceProcessStatus = new CheckServiceProcessStatus();

        serviceProcessStatus.timeWaitDelay(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("isTimeOut"), captor.capture());
        var res = captor.getValue();

        assertEquals("NO", res);
    }


    @Test
    public void testTimeWaitDelayYes() throws Exception {
        mockData();
        when(mockExecution.getVariable("startTime")).thenReturn(1000000);
        CheckServiceProcessStatus serviceProcessStatus = new CheckServiceProcessStatus();

        serviceProcessStatus.timeWaitDelay(mockExecution);
        Mockito.verify(mockExecution, times(4)).setVariable((String) captor.capture(), captor.capture());
        var res = captor.getAllValues();
        var expect = new ArrayList<>();
        expect.add("operationStatus");
        expect.add("error");
        expect.add("operationContent");
        expect.add("communication service create operation finished with timeout");
        expect.add("orchestrationStatus");
        expect.add("error");
        expect.add("isTimeOut");
        expect.add("YES");

        assertEquals(expect, res);
    }


    @Test
    public void testPreUpdateOperationProgress() throws Exception {
        mockData();
        when(mockExecution.getVariable("progress")).thenReturn(50);
        when(mockExecution.getVariable("initProgress")).thenReturn(20);
        when(mockExecution.getVariable("endProgress")).thenReturn(90);
        when(mockExecution.getVariable("operationType")).thenReturn("CREATE");
        when(mockExecution.getVariable("processServiceType")).thenReturn("communication service");
        when(mockExecution.getVariable("parentServiceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("parentOperationId")).thenReturn("54321");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("11111");

        CheckServiceProcessStatus serviceProcessStatus = new CheckServiceProcessStatus();
        serviceProcessStatus.preUpdateOperationProgress(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("updateOperationStatus"), captor.capture());
        String res = (String) captor.getValue();

        String expect = getExpectPayload("55", "communication service CREATE operation processing 55");

        assertEquals(expect.replaceAll("\\s+", ""), res.replaceAll("\\s+", ""));


    }


    private static String getExpectPayload(String progress, String operationContent) {
        String expect = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                            <soapenv:Header/>\n" + "                            <soapenv:Body>\n"
                + "                                <ns:updateServiceOperationStatus xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                                    <serviceId>12345</serviceId>\n"
                + "                                    <operationId>54321</operationId>\n"
                + "                                    <operationType>CREATE</operationType>\n"
                + "                                    <userId>11111</userId>\n"
                + "                                    <result>processing</result>\n"
                + "                                    <operationContent>%s</operationContent>\n"
                + "                                    <progress>%s</progress>\n"
                + "                                    <reason></reason>\n"
                + "                                </ns:updateServiceOperationStatus>\n"
                + "                            </soapenv:Body>\n" + "                   </soapenv:Envelope>\n"
                + "                ").formatted(operationContent, progress);
        return expect;
    }


    private static String getDBResponse(String result) {
        String response = ("<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
                + "                        <soap:Body>\n"
                + "                            <ns2:getServiceOperationStatusResponse xmlns:ns2=\"http://org.onap.so/requestsdb\">\n"
                + "                            <return><operation>CREATE</operation>\n"
                + "                            <operationContent>Prepare service creation</operationContent>\n"
                + "                            <operationId>077995e3-eb32-44ae-b35d-491fc6983a44</operationId>\n"
                + "                            <progress>50</progress>\n"
                + "                            <reason></reason>\n"
                + "                            <result>%s</result>\n"
                + "                            <serviceId>3324f117-696d-4518-b8b5-b01fcc127a03</serviceId>\n"
                + "                            <userId>5GCustomer</userId>\n"
                + "                            </return></ns2:getServiceOperationStatusResponse>\n"
                + "                        </soap:Body>\n" + "                    </soap:Envelope>\n"
                + "                ").formatted(result);
        return response;
    }


    private void mockData() {
        when(mockExecution.getVariable("processServiceType")).thenReturn("communication service");
        when(mockExecution.getVariable("operationType")).thenReturn("create");
    }
}
