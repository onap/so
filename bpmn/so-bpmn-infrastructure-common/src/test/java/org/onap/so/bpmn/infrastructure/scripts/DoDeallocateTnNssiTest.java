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
import org.junit.Ignore;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.so.bpmn.common.scripts.OofUtils;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;


public class DoDeallocateTnNssiTest extends MsoGroovyTest {
    @Before
    public void init() throws IOException {
        mockExecution = setupMock("DoDeallocateTnNssi");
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
        when(mockExecution.getVariable("serviceInstanceID")).thenReturn("eb0863e9-a69b-4b17-8a56-f05ad110bef7");
        when(mockExecution.getVariable("operationId")).thenReturn("998c2081-5a71-4a39-9ae6-d6b7c5bb50c0");
        when(mockExecution.getVariable("operationType")).thenReturn("opTypeTest");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("servicename")).thenReturn("5G-test");
        when(mockExecution.getVariable("networkType")).thenReturn("5G-network");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5G-service");
        when(mockExecution.getVariable("nsiId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("jobId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("sliceParams")).thenReturn(("\n" + "        {\n" + "    \"sliceProfile\": {\n"
                + "      \"snssaiList\": [\n" + "        \"001-100001\"\n" + "      ],\n"
                + "      \"sliceProfileId\": \"ab9af40f13f721b5f13539d87484098\",\n" + "      \"plmnIdList\": [\n"
                + "        \"460-00\",\n" + "        \"460-01\"\n" + "      ],\n" + "      \"perfReq\": {\n"
                + "      },\n" + "      \"coverageAreaTAList\": [\n" + "      ],\n" + "      \"latency\": 2,\n"
                + "      \"maxBandwidth\": 100,\n" + "      \"resourceSharingLevel\": \"non-shared\"\n" + "    },\n"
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
                + "    },\n" + "    \"scriptName\": \"AN1\"\n" + "        }").replaceAll("\\\\s+", ""));

        DoDeallocateTnNssi runScript = new DoDeallocateTnNssi();
        runScript.preProcessRequest(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sliceServiceInstanceId"), captor.capture());
        String sliceServiceInstanceId = (String) captor.getValue();
        assertNotNull(sliceServiceInstanceId);
    }

    @Test
    public void testDeleteServiceInstance() throws Exception {
        when(mockExecution.getVariable("serviceInstanceID")).thenReturn("5ad89cf9-0569-4a93-9306-d8324321e2be");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5G");

        AAIResourceUri serviceInstanceUri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer("5GCustomer")
                        .serviceSubscription("5G").serviceInstance("5ad89cf9-0569-4a93-9306-d8324321e2be"));
        DoDeallocateTnNssi obj = spy(DoDeallocateTnNssi.class);
        when(obj.getAAIClient()).thenReturn(client);
        doNothing().when(client).delete(serviceInstanceUri);

        obj.deleteServiceInstance(mockExecution);
        Mockito.verify(client, times(1)).delete(serviceInstanceUri);
    }

    @Test
    @Ignore
    public void testPrepareOOFNssiTerminationRequest() throws Exception {
        when(mockExecution.getVariable("msoRequestId")).thenReturn("4c614769-f58a-4556-8ad9-dcd903077c82");
        when(mockExecution.getVariable("sliceServiceInstanceId")).thenReturn("5ad89cf9-0569-4a93-9306-d8324321e2be");
        when(mockExecution.getVariable("nsiId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("mso.adapters.oof.timeout")).thenReturn("");
        DoDeallocateTnNssi obj = spy(DoDeallocateTnNssi.class);
        OofUtils oofUtils = mock(OofUtils.class);
        when(oofUtils.buildTerminateNxiRequest(any(), any(), any(), any(), any())).thenReturn(("\n" + "        {\n"
                + "	\"apiPath\": \"/api/oof/terminate/nxi/v1\",\n"
                + "	\"requestDetails\": \"{\"type\":\"NSSI\",\"NxIId\":\"f78c1531-55a7-4dfa-8a12-1e2544c9b248\",\"requestInfo\":{\"transactionId\":\"863fb189-33d8-455f-9d3f-bf3f6a2e4509\",\"requestId\":\"863fb189-33d8-455f-9d3f-bf3f6a2e4509\",\"callbackUrl\":\"http://so-oof-adapter.onap:8090/so/adapters/oof/callback/v1/TN_NSSITermination/863fb189-33d8-455f-9d3f-bf3f6a2e4509\",\"sourceId\":\"SO\",\"timeout\":600,\"addtnlArgs\":{\"serviceInstanceId\":\"fe6f0901-292d-4493-bcad-485793605781\"}}}\"\n"
                + "       }").replaceAll("\\\\s+", ""));
        obj.prepareOOFNssiTerminationRequest(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("oofTnNssiPayload"), captor.capture());
        String oofTnNssiPayload = (String) captor.getValue();
        assertNotNull(oofTnNssiPayload);
    }

    @Test
    @Ignore
    public void testPerformOofNSSITerminationCall() throws Exception {
        when(mockExecution.getVariable("oofTnNssiPayload")).thenReturn(("\n" + "        {\n" + "	\"reason\": \"\",\n"
                + "	\"requestId\": \"e0a026a9-dd6d-4800-ab27-0fdd8f5f64f5\",\n" + "	\"requestStatus\": \"success\",\n"
                + "	\"terminateResponse\": true,\n" + "	\"transactionId\": \"e0a026a9-dd6d-4800-ab27-0fdd8f5f64f5\"\n"
                + "        }").replaceAll("\\\\s+", ""));
        DoDeallocateTnNssi obj = spy(DoDeallocateTnNssi.class);
        doReturn(true).when(obj).callOofAdapter(eq(mockExecution), any());
        obj.performOofNSSITerminationCall(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("terminateTnNSSI"), captor.capture());
        boolean terminateTnNSSI = (Boolean) captor.getValue();
        assertTrue(terminateTnNSSI);
    }
}
