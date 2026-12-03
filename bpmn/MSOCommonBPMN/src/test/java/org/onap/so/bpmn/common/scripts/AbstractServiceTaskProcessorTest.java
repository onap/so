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
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.onap.so.bpmn.core.WorkflowException;

public class AbstractServiceTaskProcessorTest {
    private static final String INTERNAL = "mso.workflow.message.endpoint";
    private static final String EXTERNAL = "mso.adapters.workflow.message.endpoint";
    private static final String PREFIX = "TEST_PREFIX";
    private final DelegateExecution execution = mock(DelegateExecution.class);
    private final AbstractServiceTaskProcessor processor = new AbstractServiceTaskProcessor() {
        @Override
        public void preProcessRequest(DelegateExecution ignored) {}
    };

    @Before
    public void configureProcess() {
        when(execution.getVariable("testProcessKey")).thenReturn("Workflow");
        when(execution.getVariable("prefix")).thenReturn(PREFIX);
    }

    @Test
    public void testCreateCallbackURL_Success() {
        when(execution.getVariable(INTERNAL)).thenReturn("http://localhost:18080/mso/WorkflowMessage/");
        assertEquals("http://localhost:18080/mso/WorkflowMessage/testMessageType/testCorrelator",
                processor.createCallbackURL(execution, "testMessageType", "testCorrelator"));
    }

    @Test
    public void testCreateCallbackURL_NullEndpoint() {
        when(execution.getVariable(INTERNAL)).thenReturn("");
        assertConfigurationError("mso:workflow:message:endpoint URN mapping is not set",
                () -> processor.createCallbackURL(execution, "testMessageType", "testCorrelator"));
    }

    @Test
    public void testCreateWorkflowMessageAdapterCallbackURL_Success() {
        when(execution.getVariable(EXTERNAL)).thenReturn("http://localhost:18080/workflows/messages/message/");
        assertEquals("http://localhost:18080/workflows/messages/message/testMessageType/testCorrelator",
                processor.createWorkflowMessageAdapterCallbackURL(execution, "testMessageType", "testCorrelator"));
    }

    @Test
    public void testCreateWorkflowMessageAdapterCallbackURL_NullEndpoint() {
        when(execution.getVariable(EXTERNAL)).thenReturn("");
        assertConfigurationError("mso:adapters:workflow:message:endpoint URN mapping is not set", () -> processor
                .createWorkflowMessageAdapterCallbackURL(execution, "testMessageType", "testCorrelator"));
    }

    @Test
    public void testSetRollbackEnabledNullOrEmptyDisableRollback() {
        assertRollback("", null, false);
    }

    @Test
    public void testSetRollbackEnabledDisableRollback() {
        assertRollback("true", true, false);
    }

    @Test
    public void testSetRollbackEnabledRollback() {
        assertRollback("true", false, true);
    }

    @Test
    public void testSetRollbackEnabledDefaultRollback() {
        assertRollback("true", "test", true);
    }

    @Test
    public void testSetBasicDBAuthHeader_Success() {
        when(execution.getVariable("so.auth.username")).thenReturn("test");
        when(execution.getVariable("so.auth.password")).thenReturn("test");

        processor.setBasicDBAuthHeader(execution, "true");

        verify(execution).setVariable("BasicAuthHeaderValueDB", "Basic dGVzdDp0ZXN0");
    }

    private void assertRollback(String setting, Object override, boolean expected) {
        when(execution.getVariable("mso.rollback")).thenReturn(setting);
        when(execution.getVariable("disableRollback")).thenReturn(override);
        processor.setRollbackEnabled(execution, "true");
        verify(execution).setVariable(PREFIX + "backoutOnFailure", expected);
    }

    private void assertConfigurationError(String message, Runnable call) {
        BpmnError thrown = assertThrows(BpmnError.class, call::run);
        assertEquals("2000", thrown.getErrorCode());
        ArgumentCaptor<WorkflowException> error = ArgumentCaptor.forClass(WorkflowException.class);
        verify(execution).setVariable(eq("WorkflowException"), error.capture());
        assertEquals(message, error.getValue().getErrorMessage());
    }
}
