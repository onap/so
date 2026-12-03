/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.bpmn.common.scripts;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.db.request.beans.InfraActiveRequests;
import org.onap.so.db.request.client.RequestsDbClient;

@RunWith(MockitoJUnitRunner.class)
public class FalloutHandlerTest {

    private static final String REQUEST = "<w:FalloutHandlerRequest xmlns:w='http://org.onap/so/workflow/schema/v1'"
            + " xmlns:r='http://org.onap/so/request/types/v1'>"
            + "<r:request-info><r:request-id>uCPE1020_STUW105_5002</r:request-id></r:request-info>"
            + "<w:WorkflowException><w:ErrorMessage>Some Error Message - Fallout Handler</w:ErrorMessage>"
            + "<w:ErrorCode>Some Error Code - Fallout Handler</w:ErrorCode></w:WorkflowException>"
            + "</w:FalloutHandlerRequest>";
    private static final String FAILED_RESPONSE =
            "<workflow:FalloutHandlerResponse xmlns:workflow=\"http://org.onap/so/workflow/schema/v1\">"
                    + "<workflow:out>Fallout Handler Failed</workflow:out></workflow:FalloutHandlerResponse>";

    @Spy
    private FalloutHandler handler = new FalloutHandler();
    @Mock
    private DelegateExecution execution;
    @Mock
    private RequestsDbClient requestsDb;

    @Test
    public void preprocessStoresRequestAndErrorDetails() {
        when(execution.getVariable("FalloutHandlerRequest")).thenReturn(REQUEST);

        handler.preProcessRequest(execution);

        verify(execution).setVariable("FH_success", true);
        verify(execution).setVariable("FH_request_id", "uCPE1020_STUW105_5002");
        verify(execution).setVariable("FH_ErrorCode", "Some Error Code - Fallout Handler");
        verify(execution).setVariable("FH_ErrorMessage", "Some Error Message - Fallout Handler");
    }

    @Test
    public void failureReturnsTheSameResponseThroughBothVariables() {
        when(execution.getVariable("FH_success")).thenReturn(false);
        when(execution.getVariable("prefix")).thenReturn("FH_");

        handler.postProcessResponse(execution);

        ArgumentCaptor<String> falloutResponse = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> workflowResponse = ArgumentCaptor.forClass(String.class);
        verify(execution).setVariable(eq("FalloutHandlerResponse"), falloutResponse.capture());
        verify(execution).setVariable(eq("WorkflowResponse"), workflowResponse.capture());
        assertEquals(falloutResponse.getValue(), workflowResponse.getValue());
        assertEquals(FAILED_RESPONSE.replaceAll("\\s+", ""), falloutResponse.getValue().replaceAll("\\s+", ""));
        verify(execution).setVariable("FH_ResponseCode", "500");
        verify(execution).setVariable("FH_SuccessIndicator", false);
    }

    @Test
    public void missingInfraRequestUsesTheFallbackRequestId() {
        when(execution.getVariable("FH_request_id")).thenReturn("original");
        when(execution.getVariable("CMSO_request_id")).thenReturn("fallback");
        when(execution.getVariable("FH_ErrorMessage")).thenReturn("ErrorMessage");
        doReturn(requestsDb).when(handler).getDbClient();

        try (MockedStatic<UrnPropertiesReader> ignored = mockStatic(UrnPropertiesReader.class)) {
            handler.updateInfraRequestDB(execution);
        }

        verify(requestsDb).getInfraActiveRequests("original", null, null);
        ArgumentCaptor<InfraActiveRequests> update = ArgumentCaptor.forClass(InfraActiveRequests.class);
        verify(requestsDb).updateInfraActiveRequests(update.capture(), isNull(), isNull());
        assertEquals("fallback", update.getValue().getRequestId());
        assertEquals("BPMN", update.getValue().getLastModifiedBy());
        assertEquals("ErrorMessage", update.getValue().getStatusMessage());
        assertEquals("FAILED", update.getValue().getRequestStatus());
        assertEquals(Long.valueOf(100L), update.getValue().getProgress());
    }

    @Test
    public void eventHandlerStoresTheOriginalWorkflowExceptionAndProducesAFailureResponse() {
        WorkflowException original = new WorkflowException("parent", 5300, "Original failure");
        when(execution.getVariable("WorkflowException")).thenReturn(original);
        when(execution.getVariable("FH_success")).thenReturn(false);
        when(execution.getVariable("prefix")).thenReturn("FH_");

        new FalloutHandler.HandleEvent().execute(execution);

        verify(execution).setVariable("FH_success", false);
        verify(execution).setVariable("FH_ResponseCode", "500");
        verify(execution).setVariable("FH_SuccessIndicator", false);
        verify(execution).setVariable("WorkflowException", null);
        verify(execution).setVariable("FH_WorkflowException", original);
    }
}
