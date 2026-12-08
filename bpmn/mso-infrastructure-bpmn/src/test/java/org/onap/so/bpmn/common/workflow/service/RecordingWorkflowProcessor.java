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

package org.onap.so.bpmn.common.workflow.service;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.camunda.bpm.engine.variable.impl.VariableMapImpl;
import org.onap.so.bpmn.common.workflow.context.WorkflowCallbackResponse;
import org.onap.so.bpmn.common.workflow.context.WorkflowContextHolder;
import org.onap.so.bpmn.common.workflow.context.WorkflowResponse;
import org.openecomp.mso.bpmn.common.workflow.service.WorkflowProcessorException;
import org.slf4j.MDC;

/**
 * Stands in for {@link WorkflowProcessor} in the /mso contract tests. Instead of starting a process it records the
 * request by its mso-request-id and answers the way a process would, chosen by the process key: a workflow callback
 * with status 200 or {@value #FAILED_PROCESS} status 500, or {@value #PROCESSOR_ERROR} a
 * {@link WorkflowProcessorException}.
 */
class RecordingWorkflowProcessor extends WorkflowProcessor {

    static final String FAILED_PROCESS = "contractAsyncFailed";
    static final String PROCESSOR_ERROR = "contractAsyncProcessorError";

    private static final Map<String, Start> STARTS = new ConcurrentHashMap<>();

    static final class Start {
        final String processKey;
        final VariableMapImpl variableMap;
        final Map<String, String> mdc;

        Start(String processKey, VariableMapImpl variableMap) {
            this.processKey = processKey;
            this.variableMap = variableMap;
            Map<String, String> context = MDC.getCopyOfContextMap();
            this.mdc = context == null ? Collections.emptyMap() : context;
        }
    }

    static Start take(String requestId) {
        return STARTS.remove(requestId);
    }

    @Override
    public void startProcess(String processKey, VariableMapImpl variableMap) {
        String requestId = String.valueOf(getInputVariables(variableMap).get("mso-request-id"));
        STARTS.put(requestId, new Start(processKey, variableMap));
        if (PROCESSOR_ERROR.equals(processKey)) {
            WorkflowResponse response = new WorkflowResponse();
            response.setResponse("Error occurred while executing the process: contract");
            response.setMessageCode(500);
            response.setMessage("Fail");
            throw new WorkflowProcessorException(response);
        }
        WorkflowCallbackResponse callback = new WorkflowCallbackResponse();
        if (FAILED_PROCESS.equals(processKey)) {
            callback.setStatusCode(500);
            callback.setMessage("Fail");
            callback.setResponse("<error>contract</error>");
        } else {
            callback.setStatusCode(200);
            callback.setMessage("Success");
            callback.setResponse("Received the request, the process is getting executed");
        }
        WorkflowContextHolder.getInstance().processCallback(processKey, "contract-process-instance", requestId,
                callback);
    }
}
