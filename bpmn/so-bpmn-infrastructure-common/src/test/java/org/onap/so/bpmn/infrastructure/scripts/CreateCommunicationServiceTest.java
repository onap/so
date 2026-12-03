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
import java.util.Arrays;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.ServiceInfo;
import org.onap.so.bpmn.core.domain.ServiceProxy;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

public class CreateCommunicationServiceTest extends MsoGroovyTest {

    @Before
    public void init() throws IOException {
        super.init("CreateCommunicationService");
    }

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

    @Test
    public void testPreProcessRequest() throws Exception {
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(("\n" + "        {\n"
                + "            \"requestDetails\": {\n" + "                \"modelInfo\": {\n"
                + "                    \"modelInvariantId\": \"e75698d9-925a-4cdd-a6c0-edacbe6a0b51\",\n"
                + "                    \"modelType\": \"service\",\n"
                + "                    \"modelNameVersionId\": \"8ee5926d-720b-4bb2-86f9-d20e921c143b\",\n"
                + "                    \"modelName\": \"voLTE\",\n" + "                    \"modelVersion\": \"1.0\",\n"
                + "                    \"modelVersionId\": \"8ee5926d-720b-4bb2-86f9-d20e921c143b\",\n"
                + "                    \"modelUuid\": \"8ee5926d-720b-4bb2-86f9-d20e921c143b\",\n"
                + "                    \"modelInvariantUuid\": \"e75698d9-925a-4cdd-a6c0-edacbe6a0b51\" \n"
                + "                },\n" + "                \"requestInfo\": {\n"
                + "                    \"source\": \"UUI\",\n"
                + "                    \"instanceName\": \"CSMFService\",\n"
                + "                    \"suppressRollback\": true\n" + "                },\n"
                + "                \"subscriberInfo\": {\n"
                + "                    \"globalSubscriberId\": \"5GCustomer\"\n" + "                },\n"
                + "                \"requestParameters\": {\n"
                + "                    \"subscriptionServiceType\": \"MOG\",\n"
                + "                    \"userParams\": [{\n"
                + "                        \"ServiceInstanceName\": \"CSMFService\",\n"
                + "                         \"UUIRequest\": \"{\\r\\n    \\\n"
                + "                               \"service\\\":{\\r\\n        \\\"name\\\":\\\"CSMFService\\\",\\r\\n\n"
                + "                                \\\"description\\\":\\\"CSMFService\\\",\\r\\n        \n"
                + "                                \\\"serviceInvariantUuid\\\":\\\"e75698d9-925a-4cdd-a6c0-edacbe6a0b51\\\",\\r\\n    \n"
                + "                                \\\"serviceUuid\\\":\\\"8ee5926d-720b-4bb2-86f9-d20e921c143b\\\",\\r\\n        \n"
                + "                                \\\"globalSubscriberId\\\":\\\"5GCustomer\\\",\\r\\n        \n"
                + "                                \\\"serviceType\\\":\\\"5G\\\",\\r\\n        \n"
                + "                                \\\"parameters\\\":{\\r\\n            \n"
                + "                                \\\"requestInputs\\\":{\\r\\n                \n"
                + "                                \\\"expDataRateDL\\\":10,\\r\\n                \n"
                + "                                \\\"expDataRateUL\\\":30,\\r\\n                \n"
                + "                                \\\"latency\\\":20,\\r\\n                \n"
                + "                                \\\"maxNumberofUEs\\\":300,\\r\\n                \n"
                + "                                \\\"uemobilityLevel\\\":\\\"stationary\\\",\\r\\n                \n"
                + "                                \\\"resourceSharingLevel\\\":\\\"shared\\\",\\r\\n                \n"
                + "                                \\\"coverageAreaList\\\": \\\"01001\\\",\\r\\n                \n"
                + "                                \\\"useInterval\\\":\\\"3\\\"\\r\\n            \n"
                + "                                }\\r\\n        \n"
                + "                                }\\r\\n    }\\r\\n}\\r\\n\"\n" + "                    }],\n"
                + "                    \"aLaCarte\": true,\n" + "                    \"usePreload\": true\n"
                + "                }\n" + "            },\n" + "            \"serviceInstanceId\": null,\n"
                + "            \"vnfInstanceId\": null,\n" + "            \"networkInstanceId\": null,\n"
                + "            \"volumeGroupInstanceId\": null,\n" + "            \"vfModuleInstanceId\": null,\n"
                + "            \"configurationId\": null,\n" + "            \"instanceGroupId\": null\n" + "        }")
                        .replaceAll("\\s+", ""));
        when(mockExecution.getVariable("mso-request-id")).thenReturn("edb08d97-e0f9-4c71-840a-72080d7be42e");
        CreateCommunicationService communicationService = new CreateCommunicationService();
        communicationService.preProcessRequest(mockExecution);
        Mockito.verify(mockExecution, times(14)).setVariable((String) captor.capture(), captor.capture());
        List<Object> values = captor.getAllValues();
        assertNotNull(values);
    }

    @Test
    public void testPrepareInitOperationStatus() throws Exception {

        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("operationId")).thenReturn("54321");

        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("11111");

        CreateCommunicationService communicationService = new CreateCommunicationService();

        communicationService.prepareInitOperationStatus(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("updateOperationStatus"), captor.capture());
        String res = (String) captor.getValue();
        assertNotNull(res);
    }


    @Test
    public void testSendSyncResponse() throws Exception {
        when(mockExecution.getVariable("operationId")).thenReturn("123456");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        CreateCommunicationService communicationService = new CreateCommunicationService();
        communicationService.sendSyncResponse(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sentSyncResponse"), captor.capture());
        var updateVolumeGroupRequest = captor.getValue();
        assertEquals(updateVolumeGroupRequest, true);
    }


    @Test
    public void testPrepareDoComposeE2E() throws Exception {
        ServiceDecomposition serviceDecomposition = new ServiceDecomposition();
        ServiceProxy serviceProxy = new ServiceProxy();
        serviceProxy.setSourceModelUuid("f2f5967e-72d3-4c5c-b880-e214e71dba4e");
        serviceDecomposition.setServiceProxy(Arrays.asList(serviceProxy));
        when(mockExecution.getVariable("csServiceDecomposition")).thenReturn(serviceDecomposition);
        CreateCommunicationService communicationService = new CreateCommunicationService();
        communicationService.prepareDoComposeE2E(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("e2eServiceModelInfo"), captor.capture());
        String e2eServiceModelInfo = (String) captor.getValue();
        assertEquals(e2eServiceModelInfo.trim().replaceAll(" ", ""),
                "{\"modelUuid\":\"f2f5967e-72d3-4c5c-b880-e214e71dba4e\"}");
    }

    @Test
    public void testParseCSParamsFromReq() throws Exception {
        mockData();
        when(mockExecution.getVariable("csServiceModelInfo")).thenReturn(("\n" + "            {\n"
                + "                \"modelInvariantUuid\":\"e75698d9-925a-4cdd-a6c0-edacbe6a0b51\",\n"
                + "                \"modelName\":\"voLTE\",\n"
                + "                \"modelNameVersionId\":\"8ee5926d-720b-4bb2-86f9-d20e921c143b\",\n"
                + "                \"modelVersion\":\"1.0\",\n"
                + "                \"modelVersionId\":\"8ee5926d-720b-4bb2-86f9-d20e921c143b\",\n"
                + "                \"modelInvariantId\":\"e75698d9-925a-4cdd-a6c0-edacbe6a0b51\",\n"
                + "                \"modelType\":\"service\",\n"
                + "                \"modelUuid\":\"8ee5926d-720b-4bb2-86f9-d20e921c143b\"\n" + "            }"));

        ServiceDecomposition decomposition = new ServiceDecomposition();
        decomposition.setServiceType("embb");
        ServiceInfo serviceInfo = new ServiceInfo();
        serviceInfo.setServiceProperties(("\n"
                + "            [{\"name\":\"useInterval\",\"type\":\"string\",\"required\":false},\n"
                + "            {\"default\":\"39-00\",\"name\":\"plmnIdList\",\"type\":\"string\",\"required\":false},\n"
                + "            {\"name\":\"maxNumberofUEs\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"latency\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"uEMobilityLevel\",\"type\":\"string\",\"required\":false},\n"
                + "            {\"name\":\"expDataRateUL\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"expDataRateDL\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"coverageAreaList\",\"type\":\"string\",\"required\":false},\n"
                + "            {\"name\":\"sNSSAI\",\"type\":\"string\",\"required\":false},\n"
                + "            {\"name\":\"resourceSharingLevel\",\"type\":\"string\",\"required\":false}]\n"
                + "        "));
        decomposition.setServiceInfo(serviceInfo);

        when(mockExecution.getVariable("csServiceDecomposition")).thenReturn(decomposition);

        CreateCommunicationService communicationService = new CreateCommunicationService();
        communicationService.parseCSParamsFromReq(mockExecution);

        Mockito.verify(mockExecution, times(1)).setVariable(eq("csInputMap"), captor.capture());
        var csInputMap = captor.getValue();
        assertEquals(getExpectCsInputMap(), csInputMap);

    }

    private static Map<String, Object> getExpectCsInputMap() {
        Map<String, Object> csInputMap = new HashMap<>();
        csInputMap.put("expDataRateDL", 10);
        csInputMap.put("expDataRateUL", 30);
        csInputMap.put("latency", 20);
        csInputMap.put("maxNumberofUEs", 300);
        csInputMap.put("uEMobilityLevel", "stationary");
        csInputMap.put("resourceSharingLevel", "shared");
        csInputMap.put("coverageAreaTAList", "01001");
        csInputMap.put("useInterval", "3");
        csInputMap.put("coverageAreaList", null);
        csInputMap.put("plmnIdList", "39-00");
        csInputMap.put("sNSSAI", null);
        return csInputMap;
    }

    @Test
    public void testGenerateE2EServiceProfile() throws Exception {
        ServiceDecomposition decomposition = new ServiceDecomposition();
        decomposition.setServiceType("embb");
        ServiceInfo serviceInfo = new ServiceInfo();
        serviceInfo.setServiceProperties(("\n"
                + "            [{\"name\":\"nstar0_allottedresource0_providing_service_uuid\",\"type\":\"string\",\"required\":true},\n"
                + "            {\"name\":\"areaTrafficCapDL\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"maxNumberofUEs\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"latency\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"expDataRateUL\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"sNSSAI\",\"type\":\"string\",\"required\":false},\n"
                + "            {\"name\":\"plmnIdList\",\"type\":\"string\",\"required\":false},\n"
                + "            {\"name\":\"sST\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"areaTrafficCapUL\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"uEMobilityLevel\",\"type\":\"string\",\"required\":false},\n"
                + "            {\"name\":\"expDataRateDL\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"nstar0_allottedresource0_providing_service_invariant_uuid\",\"type\":\"string\",\"required\":true},\n"
                + "            {\"name\":\"coverageAreaTAList\",\"type\":\"string\",\"required\":false},\n"
                + "            {\"name\":\"activityFactor\",\"type\":\"integer\",\"required\":false},\n"
                + "            {\"name\":\"resourceSharingLevel\",\"type\":\"string\",\"required\":false}]\n"
                + "        "));
        decomposition.setServiceInfo(serviceInfo);

        ModelInfo modelInfo = new ModelInfo();
        modelInfo.setModelInvariantUuid("e75698d9-925a-4cdd-a6c0-edacbe6a0b51");
        modelInfo.setModelUuid("8ee5926d-720b-4bb2-86f9-d20e921c143b");
        decomposition.setModelInfo(modelInfo);

        when(mockExecution.getVariable("e2eServiceDecomposition")).thenReturn(decomposition);
        when(mockExecution.getVariable("csInputMap")).thenReturn(getExpectCsInputMap());

        CreateCommunicationService communicationService = new CreateCommunicationService();
        communicationService.generateE2EServiceProfile(mockExecution);

        Mockito.verify(mockExecution, times(1)).setVariable(eq("e2eInputMap"), captor.capture());
        var e2eInputMap = captor.getValue();
        assertEquals(getExpectGeneratedE2eInputMap(), e2eInputMap);
    }

    private static Map<String, Object> getExpectGeneratedE2eInputMap() {
        Map<String, Object> e2eInputMap = new HashMap<>();
        e2eInputMap.put("nstar0_allottedresource0_providing_service_uuid", "");
        e2eInputMap.put("nstar0_allottedresource0_providing_service_invariant_uuid", "");
        e2eInputMap.put("areaTrafficCapDL", 0);
        e2eInputMap.put("areaTrafficCapUL", 0);
        e2eInputMap.put("latency", 20);
        e2eInputMap.put("maxNumberofUEs", 300);
        e2eInputMap.put("uEMobilityLevel", "stationary");
        e2eInputMap.put("resourceSharingLevel", "shared");
        e2eInputMap.put("coverageAreaTAList", "01001");
        e2eInputMap.put("plmnIdList", "39-00");
        e2eInputMap.put("sNSSAI", null);
        e2eInputMap.put("sST", null);
        e2eInputMap.put("activityFactor", 0);
        e2eInputMap.put("jitter", 10);
        e2eInputMap.put("dLThptPerUE", 10);
        e2eInputMap.put("uLThptPerUE", 30);
        e2eInputMap.put("dLThptPerSlice", 0);
        e2eInputMap.put("uLThptPerSlice", 0);
        e2eInputMap.put("maxNumberofConns", 0);
        e2eInputMap.put("expDataRateDL", 0);
        e2eInputMap.put("expDataRateUL", 0);
        e2eInputMap.put("maxNumberofPDUSession", 0);
        return e2eInputMap;
    }

    private static Map<String, Object> getExpectE2eInputMap() {
        Map<String, Object> e2eInputMap = new HashMap<>();
        e2eInputMap.put("nstar0_allottedresource0_providing_service_uuid", null);
        e2eInputMap.put("nstar0_allottedresource0_providing_service_invariant_uuid", null);
        e2eInputMap.put("areaTrafficCapDL", 100);
        e2eInputMap.put("areaTrafficCapUL", 100);
        e2eInputMap.put("expDataRateDL", 10);
        e2eInputMap.put("expDataRateUL", 30);
        e2eInputMap.put("latency", 20);
        e2eInputMap.put("maxNumberofUEs", 300);
        e2eInputMap.put("uEMobilityLevel", "stationary");
        e2eInputMap.put("resourceSharingLevel", "shared");
        e2eInputMap.put("coverageAreaTAList", "01001");
        e2eInputMap.put("sST", null);
        e2eInputMap.put("activityFactor", 0);
        e2eInputMap.put("plmnIdList", "39-00");
        e2eInputMap.put("sNSSAI", null);

        return e2eInputMap;
    }

    @Test
    public void testPreRequestSend2NSMF() throws Exception {
        when(mockExecution.getVariable("e2eInputMap")).thenReturn(getExpectE2eInputMap());
        when(mockExecution.getVariable("csServiceName")).thenReturn("testName");
        when(mockExecution.getVariable("modelUuid")).thenReturn("12345");
        when(mockExecution.getVariable("e2eModelInvariantUuid")).thenReturn("54321");
        when(mockExecution.getVariable("e2eModelUuid")).thenReturn("11111");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("test111");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5GConsumer");
        CreateCommunicationService communicationService = new CreateCommunicationService();
        communicationService.preRequestSend2NSMF(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("CSMF_NSMFRequest"), captor.capture());
        String resultSuccess = (String) captor.getValue();

        var expectMap = getExpectE2eInputMap();
        expectMap.put("nstar0_allottedresource0_providing_service_uuid", null);
        expectMap.put("nstar0_allottedresource0_providing_service_invariant_uuid", null);

        String expect = ("\n" + "                {\n" + "                    \"service\":{\n"
                + "                        \"name\": \"testName\",\n"
                + "                        \"description\": \"e2eService of 12345\",\n"
                + "                        \"serviceInvariantUuid\": \"54321\",\n"
                + "                        \"serviceUuid\": \"11111\",\n"
                + "                        \"globalSubscriberId\": \"test111\",\n"
                + "                        \"serviceType\": \"5GConsumer\",\n"
                + "                        \"parameters\":{\n" + "                            \"requestInputs\": %s\n"
                + "                        }\n" + "                    }\n" + "                }\n" + "            ")
                        .formatted(new JSONObject(expectMap));
        assertEquals(expect.replaceAll("\\s+", ""), resultSuccess.replaceAll("\\s+", ""));
    }

    @Test
    public void testProcessNSMFResponseSuccess() throws Exception {
        when(mockExecution.getVariable("CSMF_NSMFResponseCode")).thenReturn(202);
        when(mockExecution.getVariable("CSMF_NSMFResponse"))
                .thenReturn(("\n" + "                {\n" + "                    \"service\": {\n"
                        + "                        \"serviceId\": \"945063ff-1a01-4944-9232-8e7999e0d5e4\",\n"
                        + "                        \"operationId\": \"e3819a23-3777-4172-a834-35ee78acf3f4\"\n"
                        + "                    }\n" + "                }\n" + "        "));

        CreateCommunicationService communicationService = new CreateCommunicationService();
        communicationService.processNSMFResponse(mockExecution);
        Mockito.verify(mockExecution, times(3)).setVariable((String) captor.capture(), captor.capture());
        var resultSuccess = captor.getAllValues();

        var expect = new ArrayList<>();
        expect.add("e2eServiceInstanceId");
        expect.add("945063ff-1a01-4944-9232-8e7999e0d5e4");
        expect.add("e2eOperationId");
        expect.add("e3819a23-3777-4172-a834-35ee78acf3f4");
        expect.add("ProcessNsmfSuccess");
        expect.add("OK");
        assertEquals(expect, resultSuccess);
    }

    @Test
    public void testProcessNSMFResponseError() throws Exception {
        when(mockExecution.getVariable("CSMF_NSMFResponseCode")).thenReturn(500);
        CreateCommunicationService communicationService = new CreateCommunicationService();
        communicationService.processNSMFResponse(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("ProcessNsmfSuccess"), captor.capture());
        String resultSuccess = (String) captor.getValue();
        assertEquals("ERROR", resultSuccess);
    }

    @Test
    public void testPrepareUpdateOperationStatus() throws Exception {
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("operationId")).thenReturn("54321");

        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("11111");
        when(mockExecution.getVariable("mso.adapters.openecomp.db.endpoint"))
                .thenReturn("http://localhost:28090/dbadapters/RequestsDbAdapter");
        CreateCommunicationService communicationService = new CreateCommunicationService();

        communicationService.prepareUpdateOperationStatus(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("updateOperationStatus"), captor.capture());
        String res = (String) captor.getValue();

        String expect = getExpectPayload("updateServiceOperationStatus", "processing", "20",
                "communication service create operation processing: waiting nsmf service create finished");

        assertEquals(expect.replaceAll("\\s+", ""), res.replaceAll("\\s+", ""));
    }


    @Test
    public void testPrepareCallCheckProcessStatus() throws Exception {
        CreateCommunicationService communicationService = new CreateCommunicationService();
        communicationService.prepareCallCheckProcessStatus(mockExecution);
        Mockito.verify(mockExecution, times(10)).setVariable((String) captor.capture(), captor.capture());
        var resultSuccess = captor.getAllValues();
        assertNotNull(resultSuccess);
    }


    @Test
    public void testPrepareCompleteStatus() throws Exception {
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("operationId")).thenReturn("54321");
        when(mockExecution.getVariable("operationContent"))
                .thenReturn("communication service create operation finished");

        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("11111");
        when(mockExecution.getVariable("operationStatus")).thenReturn("processing");
        CreateCommunicationService communicationService = new CreateCommunicationService();

        communicationService.prepareCompleteStatus(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("updateOperationStatus"), captor.capture());
        String res = (String) captor.getValue();

        String expect = getExpectPayload("updateServiceOperationStatus", "processing", "100",
                "communication service create operation finished");

        assertEquals(expect.replaceAll("\\s+", ""), res.replaceAll("\\s+", ""));
    }

    private static String getExpectPayload(String type, String result, String progress, String operationContent) {
        String expect = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                            <soapenv:Header/>\n" + "                            <soapenv:Body>\n"
                + "                                <ns:%s xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                                    <serviceId>12345</serviceId>\n"
                + "                                    <operationId>54321</operationId>\n"
                + "                                    <operationType>CREATE</operationType>\n"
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

    private void mockData() {
        when(mockExecution.getVariable("uuiRequest")).thenReturn(("{\n" + "            \"service\":{\n"
                + "                \"name\":\"CSMFService\",\n" + "                \"description\":\"CSMFService\",\n"
                + "                \"serviceInvariantUuid\":\"e75698d9-925a-4cdd-a6c0-edacbe6a0b51\",\n"
                + "                \"serviceUuid\":\"8ee5926d-720b-4bb2-86f9-d20e921c143b\",\n"
                + "                \"globalSubscriberId\":\"5GCustomer\",\n"
                + "                \"serviceType\":\"5G\",\n" + "                \"parameters\":{\n"
                + "                    \"requestInputs\":{\n" + "                        \"expDataRateDL\":10,\n"
                + "                        \"expDataRateUL\":30,\n" + "                        \"latency\":20,\n"
                + "                        \"maxNumberofUEs\":300,\n"
                + "                        \"uEMobilityLevel\":\"stationary\",\n"
                + "                        \"resourceSharingLevel\":\"shared\",\n"
                + "                        \"coverageAreaList\": \"01001\",\n"
                + "                        \"useInterval\":\"3\"\n" + "                    }\n" + "                }\n"
                + "            }\n" + "        }"));
    }
}
