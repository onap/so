/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2019 Huawei Technologies Co., Ltd. All rights reserved.
 * ================================================================================
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
 * ================================================================================
 * Licensed under the Apache License, Version 2.0 (the "License")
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
import java.util.List;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.onap.so.beans.nsmf.SliceTaskParamsAdapter;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

public class CreateSliceServiceTest extends MsoGroovyTest {

    @Before
    public void init() throws IOException {
        mockExecution = setupMock("CreateSliceService");
    }

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

    final String bpmnRequest = ("\n" + "        {\n" + "            \"requestDetails\": {\n"
            + "                \"modelInfo\": {\n" + "                    \"modelInvariantId\": \"123456\",\n"
            + "                    \"modelType\": \"service\",\n"
            + "                    \"modelNameVersionId\": \"123456\",\n"
            + "                    \"modelName\": \"Service Profile\",\n"
            + "                    \"modelVersion\": \"1.0\",\n"
            + "                    \"modelVersionId\": \"123456\",\n"
            + "                    \"modelUuid\": \"123456\",\n"
            + "                    \"modelInvariantUuid\": \"123456\"\n" + "                },\n"
            + "                \"requestInfo\": {\n" + "                    \"source\": \"UUI\",\n"
            + "                    \"instanceName\": \"NSMF\",\n" + "                    \"suppressRollback\": true\n"
            + "                },\n" + "                \"subscriberInfo\": {\n"
            + "                    \"globalSubscriberId\": \"5GCustomer\"\n" + "                },\n"
            + "                \"requestParameters\": {\n"
            + "                    \"subscriptionServiceType\": \"MOG\",\n" + "                    \"userParams\": [{\n"
            + "                        \"ServiceInstanceName\": \"NSMF\",\n"
            + "                        \"UUIRequest\": \"{\\\"service\\\":{\\\"name\\\":\\\"NSMF\\\",\\\"description\\\":\\\"CSMFService\\\",\\\"serviceInvariantUuid\\\":\\\"123456\\\",\\\"serviceUuid\\\":\\\"123456\\\",\\\"globalSubscriberId\\\":\\\"5GCustomer\\\",\\\"serviceType\\\":\\\"5G\\\",\\\"parameters\\\":{\\\"requestInputs\\\":{\\\"sST\\\":\\\"embb\\\",\\\"sNSSAI\\\":\\\"1-10101\\\",\\\"uEMobilityLevel\\\":\\\"stationary\\\",\\\"areaTrafficCapDL\\\":123,\\\"maxNumberofUEs\\\":1000,\\\"expDataRateUL\\\":2000,\\\"plmnIdList\\\":\\\"39-00|39-01\\\",\\\"areaTrafficCapUL\\\":456,\\\"latency\\\":300,\\\"expDataRateDL\\\":400,\\\"coverageAreaTAList\\\":101001,\\\"activityFactor\\\":99,\\\"resourceSharingLevel\\\":\\\"shared\\\"}}}}\"\n"
            + "                    }],\n" + "                    \"aLaCarte\": true,\n"
            + "                    \"usePreload\": true\n" + "                }\n" + "            },\n"
            + "            \"serviceInstanceId\": null,\n" + "            \"vnfInstanceId\": null,\n"
            + "            \"networkInstanceId\": null,\n" + "            \"volumeGroupInstanceId\": null,\n"
            + "            \"vfModuleInstanceId\": null,\n" + "            \"configurationId\": null,\n"
            + "            \"instanceGroupId\": null\n" + "        }");

    final Map<String, Object> serviceProfile = Map.ofEntries(Map.entry("sST", "embb"), Map.entry("sNSSAI", "1-10101"),
            Map.entry("uEMobilityLevel", "stationary"), Map.entry("areaTrafficCapDL", 123),
            Map.entry("maxNumberofUEs", 1000), Map.entry("expDataRateUL", 2000), Map.entry("plmnIdList", "39-00|39-01"),
            Map.entry("areaTrafficCapUL", 456), Map.entry("latency", 300), Map.entry("expDataRateDL", 400),
            Map.entry("coverageAreaTAList", 101001), Map.entry("activityFactor", 99),
            Map.entry("resourceSharingLevel", "shared"));

    final Map<String, String> nstSolution =
            Map.of("UUID", "aaaaaa", "NSTName", "test NST", "invariantUUID", "bbbbbb", "matchLevel", "100%");

    @Test
    public void testPreProcessRequest() throws Exception {
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(bpmnRequest);
        when(mockExecution.getVariable("mso-request-id")).thenReturn("123456");
        CreateSliceService sliceService = new CreateSliceService();
        sliceService.preProcessRequest(mockExecution);
        Mockito.verify(mockExecution, atLeast(1)).setVariable((String) captor.capture(), captor.capture());
        List<Object> values = captor.getAllValues();
        assertNotNull(values);
    }

    @Test
    public void testPrepareCreateOrchestrationTask() throws Exception {
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("123456");
        when(mockExecution.getVariable("serviceInstanceName")).thenReturn("test");
        when(mockExecution.getVariable("serviceProfile")).thenReturn(serviceProfile);

        CreateSliceService sliceService = new CreateSliceService();
        sliceService.prepareCreateOrchestrationTask(mockExecution);

        ArgumentCaptor<SliceTaskParamsAdapter> sliceParamsCaptor =
                ArgumentCaptor.forClass(SliceTaskParamsAdapter.class);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sliceTaskParams"), sliceParamsCaptor.capture());
        SliceTaskParamsAdapter sliceTaskParams = sliceParamsCaptor.getValue();
        assertEquals("123456", sliceTaskParams.getServiceId());
        assertEquals("test", sliceTaskParams.getServiceName());
        assertEquals(serviceProfile, sliceTaskParams.getServiceProfile());
    }

    @Test
    public void testSendSyncResponse() throws Exception {
        when(mockExecution.getVariable("operationId")).thenReturn("123456");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("12345");
        when(mockExecution.getVariable("isAsyncProcess")).thenReturn("true");
        CreateSliceService sliceService = new CreateSliceService();
        sliceService.sendSyncResponse(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sentSyncResponse"), captor.capture());
        var catchSyncResponse = captor.getValue();
        assertEquals(catchSyncResponse, true);
    }

}
