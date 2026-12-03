/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom AG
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
import org.camunda.bpm.engine.delegate.BpmnError;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.Silent.class)
public class DoActivateAccessNSSITest extends MsoGroovyTest {

    @Before
    public void init() throws IOException {
        super.init("DoActivateAccessNSSI");
        when(mockExecution.getVariable("testProcessKey")).thenReturn("DoActivateAccessNSSI");
    }

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

    @Test
    public void testPreProcessRequest_validInputs() throws Exception {
        String sliceParams = "{\"snssaiList\":[\"001-100001\"],\"sliceProfileId\":\"sp-123\"}";
        when(mockExecution.getVariable("sliceParams")).thenReturn(sliceParams);
        when(mockExecution.getVariable("nsiId")).thenReturn("nsi-123");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("cust-1");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5G");
        when(mockExecution.getVariable("serviceInstanceID")).thenReturn("nssi-123");
        when(mockExecution.getVariable("operationType")).thenReturn("activateInstance");

        DoActivateAccessNSSI instance = new DoActivateAccessNSSI();
        instance.preProcessRequest(mockExecution);

        verify(mockExecution).setVariable("anSliceProfileId", "sp-123");
        verify(mockExecution).setVariable("nsiId", "nsi-123");
        verify(mockExecution).setVariable("anNssiId", "nssi-123");
    }

    @Test(expected = BpmnError.class)
    public void testPreProcessRequest_emptySnssaiList() throws Exception {
        String sliceParams = "{\"snssaiList\":[],\"sliceProfileId\":\"sp-123\"}";
        when(mockExecution.getVariable("sliceParams")).thenReturn(sliceParams);
        when(mockExecution.getVariable("nsiId")).thenReturn("nsi-123");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("cust-1");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5G");
        when(mockExecution.getVariable("serviceInstanceID")).thenReturn("nssi-123");
        when(mockExecution.getVariable("operationType")).thenReturn("activateInstance");

        DoActivateAccessNSSI instance = new DoActivateAccessNSSI();
        instance.preProcessRequest(mockExecution);
    }

    @Test(expected = BpmnError.class)
    public void testPreProcessRequest_blankSliceProfileId() throws Exception {
        String sliceParams = "{\"snssaiList\":[\"001-100001\"],\"sliceProfileId\":\"\"}";
        when(mockExecution.getVariable("sliceParams")).thenReturn(sliceParams);
        when(mockExecution.getVariable("nsiId")).thenReturn("nsi-123");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("cust-1");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5G");
        when(mockExecution.getVariable("serviceInstanceID")).thenReturn("nssi-123");
        when(mockExecution.getVariable("operationType")).thenReturn("activateInstance");

        DoActivateAccessNSSI instance = new DoActivateAccessNSSI();
        instance.preProcessRequest(mockExecution);
    }

    @Test(expected = BpmnError.class)
    public void testPreProcessRequest_missingNssiId() throws Exception {
        String sliceParams = "{\"snssaiList\":[\"001-100001\"],\"sliceProfileId\":\"sp-123\"}";
        when(mockExecution.getVariable("sliceParams")).thenReturn(sliceParams);
        when(mockExecution.getVariable("nsiId")).thenReturn("nsi-123");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("cust-1");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("5G");
        when(mockExecution.getVariable("serviceInstanceID")).thenReturn("");
        when(mockExecution.getVariable("operationType")).thenReturn("activateInstance");

        DoActivateAccessNSSI instance = new DoActivateAccessNSSI();
        instance.preProcessRequest(mockExecution);
    }
}
