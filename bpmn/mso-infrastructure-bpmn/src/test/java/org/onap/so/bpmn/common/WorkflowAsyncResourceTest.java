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

package org.onap.so.bpmn.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import java.util.Map;
import java.util.UUID;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.ProcessEngineConfiguration;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.runtime.Job;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.junit.Test;
import org.onap.so.bpmn.common.workflow.context.WorkflowCallbackResponse;
import org.onap.so.bpmn.common.workflow.context.WorkflowContext;
import org.onap.so.bpmn.common.workflow.context.WorkflowContextHolder;
import org.onap.so.bpmn.common.workflow.context.WorkflowResponse;

public class WorkflowAsyncResourceTest {

    @Test
    public void asyncRequestSuccess() {
        String requestId = UUID.randomUUID().toString();
        String request = "<request>async payload</request>";
        ProcessEngineConfigurationImpl configuration = (ProcessEngineConfigurationImpl) ProcessEngineConfiguration
                .createStandaloneInMemProcessEngineConfiguration();
        configuration.setProcessEngineName("async-" + requestId);
        configuration.setJdbcUrl("jdbc:h2:mem:async-" + requestId);
        configuration.setJobExecutorActivate(false);
        configuration.setHistory(ProcessEngineConfiguration.HISTORY_FULL);
        configuration.setHistoryTimeToLive("180");
        ProcessEngine engine = configuration.buildProcessEngine();
        try {
            engine.getRepositoryService().createDeployment().addClasspathResource("testAsyncResource.bpmn").deploy();
            ProcessInstance process = engine.getRuntimeService().startProcessInstanceByMessage("testAsyncRequestMsg",
                    Map.of("mso-request-id", requestId, "testAsyncRequestMsg", request));
            String processId = process.getId();

            WorkflowContextHolder contextHolder = WorkflowContextHolder.getInstance();
            WorkflowContext context = contextHolder.getWorkflowContext(requestId);
            assertNotNull("Expected a callback before the continuation", context);
            contextHolder.remove(context);
            WorkflowResponse response = context.getWorkflowResponse();
            assertEquals(processId, response.getProcessInstanceID());
            assertEquals(200, response.getMessageCode());
            assertEquals("Success", response.getMessage());
            assertEquals("Received the request, the process is getting executed, request message" + request,
                    response.getResponse());

            Job continuation =
                    engine.getManagementService().createJobQuery().processInstanceId(processId).singleResult();
            assertNotNull("Expected an asynchronous continuation", continuation);
            engine.getManagementService().executeJob(continuation.getId());

            assertEquals(1, engine.getHistoryService().createHistoricProcessInstanceQuery().processInstanceId(processId)
                    .finished().count());
            assertEquals(Boolean.TRUE, engine.getHistoryService().createHistoricVariableInstanceQuery()
                    .processInstanceId(processId).variableName("completed").singleResult().getValue());
        } finally {
            engine.close();
        }
    }

    public static class SendResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            WorkflowCallbackResponse callback = new WorkflowCallbackResponse();
            callback.setStatusCode(200);
            callback.setMessage("Success");
            callback.setResponse("Received the request, the process is getting executed, request message"
                    + execution.getVariable("testAsyncRequestMsg"));
            WorkflowContextHolder.getInstance().processCallback("testAsyncProcess", execution.getProcessInstanceId(),
                    (String) execution.getVariable("mso-request-id"), callback);
        }
    }
}
