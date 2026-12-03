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
import java.util.ArrayList;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.beans.nsmf.oof.TemplateInfo;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.so.bpmn.common.scripts.OofUtils;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class DoAllocateTnNssiTest extends MsoGroovyTest {
    @Before
    public void init() throws IOException {
        mockExecution = setupMock("DoAllocateTnNssi");
        client = mock(AAIResourcesClient.class);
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
        // when(mockExecution.getVariable("serviceInstanceID")).thenReturn("eb0863e9-a69b-4b17-8a56-f05ad110bef7")
        // when(mockExecution.getVariable("operationId")).thenReturn("998c2081-5a71-4a39-9ae6-d6b7c5bb50c0")
        when(mockExecution.getVariable("operationType")).thenReturn("opTypeTest");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("servicename")).thenReturn("5G-test");
        when(mockExecution.getVariable("networkType")).thenReturn("5G-network");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5G-service");
        when(mockExecution.getVariable("nsiId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("jobId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("sliceParams")).thenReturn(mockSliceParams());

        TnAllocateNssi obj = new TnAllocateNssi();
        obj.preProcessRequest(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sliceServiceInstanceId"), captor.capture());
        String sliceServiceInstanceId = (String) captor.getValue();
        assertNotNull(sliceServiceInstanceId);
    }

    @Test
    public void testCreateServiceInstance() throws Exception {
        when(mockExecution.getVariable("sliceServiceInstanceId")).thenReturn("5ad89cf9-0569-4a93-9306-d8324321e2be");
        when(mockExecution.getVariable("sliceServiceInstanceName")).thenReturn("5G-service");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5G");
        when(mockExecution.getVariable("modelInvariantUuid")).thenReturn("f85cbcc0-ad74-45d7-a5a1-17c8744fdb71");
        when(mockExecution.getVariable("modelUuid")).thenReturn("36a3a8ea-49a6-4ac8-b06c-89a54544b9b6");
        when(mockExecution.getVariable("sliceProfile")).thenReturn(mockSliceProfile());

        // JsonUtils jsonUtil = new JsonUtils()
        // String sliceProfile = jsonUtil.getJsonValue(mockSliceParams(), "sliceProfile")
        // when(mockExecution.getVariable("sliceProfile")).thenReturn(sliceProfile)

        AAIResourceUri serviceInstanceUri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer("5GCustomer")
                        .serviceSubscription("5G").serviceInstance("5ad89cf9-0569-4a93-9306-d8324321e2be"));
        DoCreateTnNssiInstance obj = spy(DoCreateTnNssiInstance.class);
        when(obj.getAAIClient()).thenReturn(client);

        obj.createServiceInstance(mockExecution);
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
                + "      \"sliceProfileId\": \"ab9af40f13f721b5f13539d87484098\",\n" + "      \"pLMNIdList\": [\n"
                + "        \"460-00\",\n" + "        \"460-01\"\n" + "      ],\n" + "      \"perfReq\": {\n"
                + "      },\n" + "      \"coverageAreaTAList\": [\n" + "      ],\n" + "      \"latency\": 2,\n"
                + "      \"maxBandwidth\": 100,\n" + "      \"resourceSharingLevel\": \"non-shared\"\n" + "     }");
        return expect.replaceAll("\\\\s+", "");
    }

    @Test
    @Ignore
    public void testPrepareOofSelection() throws Exception {
        when(mockExecution.getVariable("msoRequestId")).thenReturn("10dad82d-4bd9-467a-b113-5f8ea7eaae3c");
        when(mockExecution.getVariable("modelUuid")).thenReturn("e2eb2fe3-92a7-447b-8582-077db5cd0862");
        when(mockExecution.getVariable("modelInvariantUuid")).thenReturn("22e6ce80-a55f-4171-a457-a7ecb1865669");
        when(mockExecution.getVariable("tnModelName")).thenReturn("Tn_ONAP_internal_BH");
        when(mockExecution.getVariable("mso.adapters.oof.timeout")).thenReturn("");
        TnAllocateNssi obj = spy(TnAllocateNssi.class);
        OofUtils oofUtils = mock(OofUtils.class);
        String requestId = "10dad82d-4bd9-467a-b113-5f8ea7eaae3c";
        TemplateInfo nsstInfo = new TemplateInfo();
        nsstInfo.setUUID("e2eb2fe3-92a7-447b-8582-077db5cd0862");
        nsstInfo.setInvariantUUID("22e6ce80-a55f-4171-a457-a7ecb1865669");
        nsstInfo.setName("Tn_ONAP_internal_BH");
        String messageType = "NSSISelectionResponse";
        String sliceProfile =
                "{\"maxBandwidth\":3000,\"sliceProfileId\":\"ab9af40f13f721b5f13539d87484098\",\"latency\":10,\"snssaiList\":[\"001-100001\"],\"pLMNIdList\":[\"460-00\",\"460-01\"],\"perfReq\":{},\"coverageAreaTAList\":[],\"resourceSharingLevel\":\"shared\"}}";
        Integer timeout = 600;

        when(oofUtils.buildSelectNSSIRequest(requestId, nsstInfo, messageType, sliceProfile, timeout)).thenReturn(("\n"
                + "        {\n" + "    \"apiPath\": \"/api/oof/selection/nssi/v1\",\n"
                + "    \"requestDetails\": \"{\\\"requestInfo\\\":{\\\"transactionId\\\":\\\"10dad82d-4bd9-467a-b113-5f8ea7eaae3c\\\",\\\"requestId\\\":\\\"10dad82d-4bd9-467a-b113-5f8ea7eaae3c\\\",\\\"callbackUrl\\\":\\\"http://so-oof-adapter.onap:8090/so/adapters/oof/callback/v1/NSSISelectionResponse/10dad82d-4bd9-467a-b113-5f8ea7eaae3c\\\",\\\"sourceId\\\":\\\"SO\\\",\\\"timeout\\\":600,\\\"numSolutions\\\":1},\\\"NSSTInfo\\\":{\\\"UUID\\\":\\\"e2eb2fe3-92a7-447b-8582-077db5cd0862\\\",\\\"invariantUUID\\\":\\\"22e6ce80-a55f-4171-a457-a7ecb1865669\\\",\\\"name\\\":\\\"Tn_ONAP_internal_BH\\\"},\\\"sliceProfile\\\":{\\\"maxBandwidth\\\":3000,\\\"sliceProfileId\\\":\\\"ab9af40f13f721b5f13539d87484098\\\",\\\"latency\\\":10,\\\"snssaiList\\\":[\\\"001-100001\\\"],\\\"pLMNIdList\\\":[\\\"460-00\\\",\\\"460-01\\\"],\\\"perfReq\\\":{},\\\"coverageAreaTAList\\\":[],\\\"resourceSharingLevel\\\":\\\"shared\\\"}}\"\n"
                + "    }").replaceAll("\\\\s+", ""));
        obj.prepareOofSelection(mockExecution);
        verify(mockExecution, times(1)).setVariable(eq("nssiSelection_oofRequest"), captor.capture());
        String nssiSelection_oofRequest = (String) captor.getValue();
        assertNotNull(nssiSelection_oofRequest);
    }

    @Test
    @Ignore
    public void testprocessOofSelection() throws Exception {
        when(mockExecution.getVariable("nssiSelection_oofRequest"))
                .thenReturn(("\n" + "        {\n" + "    \"requestId\": \"a727643a-bf89-4fd9-b33c-b7bdda18c2b7\",\n"
                        + "    \"transactionId\": \"a727643a-bf89-4fd9-b33c-b7bdda18c2b7\",\n"
                        + "    \"requestStatus\": \"completed\",\n" + "    \"statusMessage\": \"\",\n"
                        + "    \"solutions\": [\n" + "        {\n"
                        + "            \"UUID\": \"e2eb2fe3-92a7-447b-8582-077db5cd0862\",\n"
                        + "            \"invariantUUID\": \"22e6ce80-a55f-4171-a457-a7ecb1865669\",\n"
                        + "            \"NSSIName\": \"nssi_tnservice12\",\n"
                        + "            \"NSSIId\": \"fe26a924-3845-4001-b84e-a439a27a88c0\"\n" + "        }\n"
                        + "    ]\n" + "    }").replaceAll("\\\\s+", ""));
        TnAllocateNssi obj = spy(TnAllocateNssi.class);
        ArrayList<String> solution = new ArrayList<>();
        assertEquals(1, solution.size());
        verify(mockExecution, times(1)).setVariable(eq("isOofTnNssiSelected"), captor.capture());
        String isOofTnNssiSelected = (String) captor.getValue();
        assertEquals("true", isOofTnNssiSelected);
    }
}
