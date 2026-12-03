/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020 Huawei Technologies Co., Ltd. All rights reserved.
 * ================================================================================
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
 * ================================================================================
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
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class DoActivateTnNssiTest extends MsoGroovyTest {
    @Before
    public void init() throws IOException {
        super.init("DoActivateTnNssiTest");
    }

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

    @Test
    public void testPreProcessRequest() throws Exception {
        when(mockExecution.getVariable("msoRequestId")).thenReturn("4c614769-f58a-4556-8ad9-dcd903077c82");
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("modelInvariantUuid")).thenReturn("f85cbcc0-ad74-45d7-a5a1-17c8744fdb71");
        when(mockExecution.getVariable("modelUuid")).thenReturn("36a3a8ea-49a6-4ac8-b06c-89a54544b9b6");
        when(mockExecution.getVariable("serviceInstanceID")).thenReturn("eb0863e9-a69b-4b17-8a56-f05ad110bef7");
        when(mockExecution.getVariable("operationId")).thenReturn("998c2081-5a71-4a39-9ae6-d6b7c5bb50c0");
        when(mockExecution.getVariable("operationType")).thenReturn("opTypeTest");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("servicename")).thenReturn("5G-test");
        when(mockExecution.getVariable("networkType")).thenReturn("5G-network");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5G-service");
        when(mockExecution.getVariable("nsiId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("jobId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("operationType")).thenReturn("activateInstance");
        when(mockExecution.getVariable("sliceParams")).thenReturn(mockSliceParams());

        DoActivateTnNssi obj = new DoActivateTnNssi();
        obj.preProcessRequest(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sliceServiceInstanceId"), captor.capture());
        String sliceServiceInstanceId = (String) captor.getValue();
        assertNotNull(sliceServiceInstanceId);
    }

    @Test
    public void testPreprocessSdncRequest() throws Exception {
        when(mockExecution.getVariable("msoRequestId")).thenReturn("4c614769-f58a-4556-8ad9-dcd903077c82");
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("sliceServiceInstanceId")).thenReturn("5ad89cf9-0569-4a93-9306-d8324321e2be");
        when(mockExecution.getVariable("sliceServiceInstanceName")).thenReturn("5G-service");
        when(mockExecution.getVariable("actionType")).thenReturn("activate");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5G");
        when(mockExecution.getVariable("modelInvariantUuid")).thenReturn("f85cbcc0-ad74-45d7-a5a1-17c8744fdb71");
        when(mockExecution.getVariable("modelUuid")).thenReturn("36a3a8ea-49a6-4ac8-b06c-89a54544b9b6");
        when(mockExecution.getVariable("sliceParams")).thenReturn(mockSliceParams());
        when(mockExecution.getVariable("serviceModelInfo")).thenReturn(mockServiceModelInfo());
        // JsonUtils jsonUtil = new JsonUtils()
        // String sliceProfile = jsonUtil.getJsonValue(mockSliceParams(), "sliceProfile")
        // when(mockExecution.getVariable("sliceProfile")).thenReturn(sliceProfile)

        DoActivateTnNssi obj = spy(DoActivateTnNssi.class);

        obj.preprocessSdncActOrDeactTnNssiRequest(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("TNNSSMF_SDNCRequest"), captor.capture());
        String request = (String) captor.getValue();
        assertNotNull(request);
    }


    private String mockSliceParams() {
        String expect = ("{\n" + "    \"sliceProfile\": {\n" + "      \"snssaiList\": [\n" + "        \"001-100001\"\n"
                + "      ],\n" + "      \"sliceProfileId\": \"ab9af40f13f721b5f13539d87484098\",\n"
                + "      \"plmnIdList\": [\n" + "        \"460-00\",\n" + "        \"460-01\"\n" + "      ],\n"
                + "      \"perfReq\": {\n" + "      },\n" + "      \"coverageAreaTAList\": [\n" + "      ],\n"
                + "      \"latency\": 2,\n" + "      \"maxBandwidth\": 100,\n"
                + "      \"resourceSharingLevel\": \"non-shared\"\n" + "    },\n"
                + "    \"transportSliceNetworks\": [\n" + "            {\n" + "                \"connectionLinks\": [\n"
                + "                    {\n" + "                        \"transportEndpointA\": \"tranportEp_ID_XXX\",\n"
                + "                        \"transportEndpointB\": \"tranportEp_ID_YYY\"\n" + "                    },\n"
                + "                    {\n" + "                        \"transportEndpointA\": \"tranportEp_ID_AAA\",\n"
                + "                        \"transportEndpointB\": \"tranportEp_ID_BBB\"\n" + "                    }\n"
                + "                ]\n" + "            },\n" + "            {\n"
                + "                \"connectionLinks\": [\n" + "                    {\n"
                + "                        \"transportEndpointA\": \"tranportEp_ID_CCC\",\n"
                + "                        \"transportEndpointB\": \"tranportEp_ID_DDD\"\n" + "                    },\n"
                + "                    {\n" + "                        \"transportEndpointA\": \"tranportEp_ID_EEE\",\n"
                + "                        \"transportEndpointB\": \"tranportEp_ID_FFF\"\n" + "                    }\n"
                + "                ]\n" + "            }\n" + "    ],\n" + "    \"nsiInfo\": {\n"
                + "      \"nsiId\": \"NSI-M-001-HDBNJ-NSMF-01-A-ZX\",\n" + "      \"nsiName\": \"eMBB-001\"\n"
                + "    },\n" + "    \"scriptName\": \"AN1\"\n" + "        }");
        return expect.replaceAll("\\\\s+", "");
    }

    private String mockSliceProfile() {
        String expect = ("{\n" + "      \"snssaiList\": [\n" + "        \"001-100001\"\n" + "      ],\n"
                + "      \"sliceProfileId\": \"ab9af40f13f721b5f13539d87484098\",\n" + "      \"plmnIdList\": [\n"
                + "        \"460-00\",\n" + "        \"460-01\"\n" + "      ],\n" + "      \"perfReq\": {\n"
                + "      },\n" + "      \"coverageAreaTAList\": [\n" + "      ],\n" + "      \"latency\": 2,\n"
                + "      \"maxBandwidth\": 100,\n" + "      \"resourceSharingLevel\": \"non-shared\"\n" + "     }");
        return expect.replaceAll("\\\\s+", "");
    }

    private String mockServiceModelInfo() {
        String expect = ("{\n" + "            \"modelInvariantUuid\":\"f85cbcc0-ad74-45d7-a5a1-17c8744fdb71\",\n"
                + "            \"modelUuid\":\"36a3a8ea-49a6-4ac8-b06c-89a54544b9b6\",\n"
                + "            \"modelVersion\":\"\"\n" + "            }");
        return expect.replaceAll("\\\\s+", "");
    }
}
