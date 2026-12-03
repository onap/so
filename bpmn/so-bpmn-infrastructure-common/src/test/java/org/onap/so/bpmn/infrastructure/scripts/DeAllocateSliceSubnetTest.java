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
import java.util.List;
import static org.junit.Assert.*;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import static org.mockito.Mockito.*;

public class DeAllocateSliceSubnetTest extends MsoGroovyTest {

    @Before
    public void init() throws IOException {
        mockExecution = setupMock("DeAllocateSliceSubnet");
        client = mock(org.onap.aaiclient.client.aai.AAIResourcesClient.class);
    }

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

    @Test
    public void testPreProcessRequest() throws Exception {
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(
                ("\n" + "        {\n" + "				\"serviceInstanceID\": \"NSSI-C-001-HDBNJ-NSSMF-01-A-ZX \",\n"
                        + "				\"networkType\": \"an/cn/tn\",\n" + "				\"globalSubscriberId\": \"5GCustomer\",\n"
                        + "				\"subscriptionServiceType\": \"5G\",\n" + "				\"additionalProperties\": {\n"
                        + "				\"nsiId\": \"NSI-M-001-HDBNJ-NSMF-01-A-ZX\",\n" + "				\"snssaiList\": [\n"
                        + "				\"001-100001\"\n" + "				],\n" + "				\"scriptName\": \"AN1\",\n"
                        + "				\"nsiInfo\": {\n" + "					\"nsiId\": \"NSI-M-001-HDBNJ-NSMF-01-A-ZX\",\n"
                        + "					\"nsiName\": \"eMBB-001\"\n" + "				},\n" + "				}\n" + "}\n")
                                .replaceAll("\\s+", ""));
        when(mockExecution.getVariable("mso-request-id")).thenReturn("edb08d97-e0f9-4c71-840a-72080d7be42e");
        DeAllocateSliceSubnet sliceSubnet = new DeAllocateSliceSubnet();
        sliceSubnet.preProcessRequest(mockExecution);
        Mockito.verify(mockExecution, atLeast(1)).setVariable((String) captor.capture(), captor.capture());
        List<Object> values = captor.getAllValues();
        assertNotNull(values);
    }

    @Test
    @Ignore("Requires mocking of AnNssmfUtils.getModelUuid")
    public void testPrepareInitOperationStatus() throws Exception {
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("54321");
        when(mockExecution.getVariable("jobId")).thenReturn("54321");
        when(mockExecution.getVariable("nsiId")).thenReturn("11111");
        DeAllocateSliceSubnet sliceSubnet = new DeAllocateSliceSubnet();
        sliceSubnet.prepareInitOperationStatus(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("initResourceOperationStatus"), captor.capture());
        String res = (String) captor.getValue();
        assertNotNull(res);
    }


    @Test
    public void testSendSyncResponse() throws Exception {
        when(mockExecution.getVariable("jobId")).thenReturn("123456");
        DeAllocateSliceSubnet sliceSubnet = new DeAllocateSliceSubnet();
        sliceSubnet.sendSyncResponse(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sentSyncResponse"), captor.capture());
        var updateVolumeGroupRequest = captor.getValue();
        assertEquals(updateVolumeGroupRequest, true);
    }

}
