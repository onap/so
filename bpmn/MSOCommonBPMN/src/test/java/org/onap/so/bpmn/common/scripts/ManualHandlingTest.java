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

package org.onap.so.bpmn.common.scripts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.io.InputStream;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.camunda.bpm.engine.ProcessEngineServices;
import org.camunda.bpm.engine.TaskService;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.DelegateTask;
import org.camunda.bpm.engine.task.Task;
import org.camunda.bpm.model.bpmn.Bpmn;
import org.camunda.bpm.model.bpmn.BpmnModelInstance;
import org.camunda.bpm.model.bpmn.instance.ScriptTask;
import org.camunda.bpm.model.bpmn.instance.ServiceTask;
import org.camunda.bpm.model.bpmn.instance.camunda.CamundaTaskListener;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.onap.so.utils.BasicAuth;

public class ManualHandlingTest {
    private final DelegateExecution execution = mock(DelegateExecution.class);
    private final ManualHandling manualHandling = new ManualHandling();

    @Test
    public void processBindsExistingActivitiesAndListenerEventsToJava() throws Exception {
        try (InputStream definition =
                getClass().getClassLoader().getResourceAsStream("subprocess/BuildingBlock/ManualHandling.bpmn")) {
            assertNotNull(definition);
            BpmnModelInstance model = Bpmn.readModelFromStream(definition);
            assertTrue(model.getModelElementsByType(ScriptTask.class).isEmpty());
            for (String activity : new String[] {"processJavaError", "Task_137bzdi", "Task_0r60vxk", "Task_1qrt7xw"}) {
                ServiceTask task = model.getModelElementById(activity);
                assertNotNull(task.getCamundaClass());
            }
            Collection<CamundaTaskListener> listeners = model.getModelElementsByType(CamundaTaskListener.class);
            assertEquals(2, listeners.size());
            assertTrue(listeners.stream().anyMatch(
                    listener -> "create".equals(listener.getCamundaEvent()) && listener.getCamundaClass() != null));
            assertTrue(listeners.stream().anyMatch(
                    listener -> "complete".equals(listener.getCamundaEvent()) && listener.getCamundaClass() != null));
            assertFalse(listeners.stream().anyMatch(listener -> listener.getCamundaScript() != null));
        }
    }

    @Test
    public void preprocessingSetsPrefixAndAuthorizationHeader() {
        when(execution.getVariable(BasicAuth.SO_USERNAME_PROPERTY)).thenReturn("operator");
        when(execution.getVariable(BasicAuth.SO_PASSWORD_PROPERTY)).thenReturn("password");

        manualHandling.preProcessRequest(execution);

        verify(execution).setVariable("prefix", "MH_");
        verify(execution).setVariable("BasicAuthHeaderValueDB", BasicAuth.header("operator", "password"));
    }

    @Test
    public void createsStandaloneTaskWithStringMetadata() {
        TaskService taskService = mockTaskService();
        Task task = mock(Task.class);
        when(taskService.newTask(anyString())).thenReturn(task);
        when(execution.getVariable("errorCode")).thenReturn(5300);
        when(execution.getVariable("msoRequestId")).thenReturn("req-123");

        manualHandling.createManualTask(execution);

        ArgumentCaptor<String> taskId = ArgumentCaptor.forClass(String.class);
        verify(taskService).newTask(taskId.capture());
        verify(execution).setVariable("taskId", taskId.getValue());
        verify(taskService).saveTask(task);
        Map<String, String> variables = new HashMap<>();
        variables.put("type", "fallout");
        variables.put("nfRole", null);
        variables.put("subscriptionServiceType", null);
        variables.put("originalRequestId", "req-123");
        variables.put("originalRequestorId", null);
        variables.put("errorSource", null);
        variables.put("errorCode", "5300");
        variables.put("errorMessage", null);
        variables.put("buildingBlockName", null);
        variables.put("buildingBlockStep", null);
        variables.put("validResponses", null);
        variables.put("description", "");
        variables.put("timeout", "");
        verify(taskService).setVariables(taskId.getValue(), variables);
    }

    @Test
    public void completionUppercasesFirstLetterOfResponse() {
        completesWith("retry", "Retry");
    }

    @Test
    public void completionPreservesAlreadyUppercaseResponse() {
        completesWith("Abort", "Abort");
    }

    @Test
    public void statusUpdateEscapesRequestIdInSoapPayload() {
        when(execution.getVariable("msoRequestId")).thenReturn("req<&-123");

        manualHandling.prepareRequestsDBStatusUpdate(execution, "PENDING_MANUAL_TASK");

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(execution).setVariable(eq("setUpdateDBstatusPayload"), payload.capture());
        assertTrue(payload.getValue().contains("<requestId>req&lt;&amp;-123</requestId>"));
        assertTrue(payload.getValue().contains("<requestStatus>PENDING_MANUAL_TASK</requestStatus>"));
        assertTrue(payload.getValue().contains("<lastModifiedBy>ManualHandling</lastModifiedBy>"));
    }

    private void completesWith(String supplied, String expected) {
        TaskService taskService = mockTaskService();
        DelegateTask task = mock(DelegateTask.class);
        when(task.getExecution()).thenReturn(execution);
        when(task.getId()).thenReturn("task-123");
        when(taskService.getVariables("task-123")).thenReturn(Map.of("responseValue", supplied));

        manualHandling.completeTask(task);

        verify(execution).setVariable("responseValue", expected);
    }

    private TaskService mockTaskService() {
        ProcessEngineServices services = mock(ProcessEngineServices.class);
        TaskService taskService = mock(TaskService.class);
        when(execution.getProcessEngineServices()).thenReturn(services);
        when(services.getTaskService()).thenReturn(taskService);
        return taskService;
    }
}
