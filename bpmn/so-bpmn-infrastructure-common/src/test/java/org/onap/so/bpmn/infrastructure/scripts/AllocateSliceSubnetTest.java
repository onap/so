/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ # Copyright (c) 2020, Wipro Limited.
 * Modifications Copyright (C) 2026 Deutsche Telekom AG. # # Licensed under the Apache License, Version 2.0 (the
 * "License") # you may not use this file except in compliance with the License. # You may obtain a copy of the License
 * at # # http://www.apache.org/licenses/LICENSE-2.0 # # Unless required by applicable law or agreed to in writing,
 * software # distributed under the License is distributed on an "AS IS" BASIS, # WITHOUT WARRANTIES OR CONDITIONS OF
 * ANY KIND, either express or implied. # See the License for the specific language governing permissions and #
 * limitations under the License. ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.infrastructure.scripts;

import java.io.IOException;
import java.util.List;
import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;


public class AllocateSliceSubnetTest extends MsoGroovyTest {

    @Before
    public void init() throws IOException {
        mockExecution = setupMock("AllocateSliceSubnet");
    }

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

    @Test
    public void testPreProcessRequest() throws Exception {
        when(mockExecution.getVariable("serviceInstanceID")).thenReturn("12345");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(("\n" + "        {\n"
                + "				\"name\": \"eMBB-001\",\n"
                + "				\"modelInvariantUuid\": \"NSST-C-001-HDBNJ-NSSMF-01-A-ZX\",\n"
                + "				\"modelUuid\": \"NSST-C-001-HDBNJ-NSSMF-01-A-ZX-UUID\",\n"
                + "				\"globalSubscriberId\": \"5GCustomer\",\n" + "				\"subscriptionServiceType\": \"5G\",\n"
                + "				\"networkType\": \"an/cn/tn\",\n" + "				\"additionalProperties\": {\n"
                + "					\"sliceProfile\": {\n" + "					\"snssaiList\": [\n" + "						\"001-100001\"\n"
                + "					],\n" + "					\"sliceProfileId\": \"ab9af40f13f721b5f13539d87484098\",\n"
                + "					\"plmnIdList\": [\n" + "						\"460-00\",\n" + "						\"460-01\"\n"
                + "					],\n" + "					\"perfReq\": {\n" + "					\"perfReqEmbbList \": [\n"
                + "						{\n" + "							\"activityFactor\": 50\n" + "						}\n" + "					]\n"
                + "					},\n" + "				\"maxNumberofUEs\": 200,\n" + "				\"coverageAreaTAList\": [\n"
                + "						\"1\",\n" + "						\"2\",\n" + "						\"3\",\n" + "						\"4\"\n"
                + "					],\n" + "				\"latency\": 2,\n" + "				\"resourceSharingLevel\": \"non-shared\"\n"
                + "					},\n" + "				\"endPoints\": [\n" + "					{\n" + "						\"nodeId\": \"\",\n"
                + "						\"additionalInfo\": {\n" + "							\"xxx\": \"xxx\"\n" + "						}\n"
                + "					}\n" + "					],\n" + "				\"nsiInfo\": {\n"
                + "					\"nsiId\": \"NSI-M-001-HDBNJ-NSMF-01-A-ZX\",\n" + "					\"nsiName\": \"eMBB-001\"\n"
                + "				},\n" + "				\"scriptName\": \"AN1\"\n" + "				}\n" + "}\n").replaceAll("\\s+", ""));
        when(mockExecution.getVariable("mso-request-id")).thenReturn("edb08d97-e0f9-4c71-840a-72080d7be42e");
        AllocateSliceSubnet sliceSubnet = new AllocateSliceSubnet();
        sliceSubnet.preProcessRequest(mockExecution);
        Mockito.verify(mockExecution, atLeast(1)).setVariable((String) captor.capture(), captor.capture());
        List<Object> values = captor.getAllValues();
        assertNotNull(values);
    }

    @Test
    public void testPrepareInitOperationStatus() throws Exception {

        when(mockExecution.getVariable("dummyServiceId")).thenReturn("12345");
        when(mockExecution.getVariable("jobId")).thenReturn("54321");

        when(mockExecution.getVariable("nsiId")).thenReturn("11111");

        AllocateSliceSubnet sliceSubnet = new AllocateSliceSubnet();

        sliceSubnet.prepareInitOperationStatus(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("initResourceOperationStatus"), captor.capture());
        String res = (String) captor.getValue();
        assertNotNull(res);
    }


    @Test
    public void testSendSyncResponse() throws Exception {
        when(mockExecution.getVariable("jobId")).thenReturn("123456");
        AllocateSliceSubnet sliceSubnet = new AllocateSliceSubnet();
        sliceSubnet.sendSyncResponse(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sentSyncResponse"), captor.capture());
        var updateVolumeGroupRequest = captor.getValue();
        assertEquals(updateVolumeGroupRequest, true);
    }

}
