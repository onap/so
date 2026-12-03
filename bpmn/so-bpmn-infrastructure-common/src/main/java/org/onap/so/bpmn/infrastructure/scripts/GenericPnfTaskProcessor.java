/*-
 * ============LICENSE_START=======================================================
 *  Copyright (C) 2020 Nordix Foundation.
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
 *
 * SPDX-License-Identifier: Apache-2.0
 * ============LICENSE_END=========================================================
 */


package org.onap.so.bpmn.infrastructure.scripts;

import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.workflow.context.WorkflowContext;
import org.onap.so.bpmn.common.workflow.context.WorkflowContextHolder;
import org.onap.so.bpmn.core.WorkflowException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.onap.so.bpmn.infrastructure.pnf.delegate.ExecutionVariableNames.PNF_CORRELATION_ID;
import static org.onap.so.bpmn.infrastructure.pnf.delegate.ExecutionVariableNames.REQUEST_ID;

public class GenericPnfTaskProcessor extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(GenericPnfTaskProcessor.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private String prefix;
    private final String completionStatus;
    private final String completionProcess;
    private final String failureDescription;

    public GenericPnfTaskProcessor() {
        this("Generic_", "Activity is successful.", null, "PNF");
    }

    protected GenericPnfTaskProcessor(String prefix, String completionStatus, String completionProcess,
            String failureDescription) {
        this.prefix = prefix;
        this.completionStatus = completionStatus;
        this.completionProcess = completionProcess;
        this.failureDescription = failureDescription;
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {}

    public void sendResponse(DelegateExecution execution) {
        Object requestId = execution.getVariable(REQUEST_ID);
        Object instanceId = execution.getVariable(PNF_CORRELATION_ID);
        logger.debug("Send response for requestId: {}, instanceId: {}", requestId, instanceId);

        String response = "{\"requestReferences\":{\"requestId\":\"%s\", \"instanceId\":\"%s\"}}".formatted(requestId,
                instanceId);
        sendWorkflowResponse(execution, 200, response);
    }

    public static WorkflowContext getWorkflowContext(DelegateExecution execution) {
        String requestId = Objects.toString(execution.getVariable(REQUEST_ID), null);
        return WorkflowContextHolder.getInstance().getWorkflowContext(requestId);
    }

    public void prepareCompletion(DelegateExecution execution) {
        try {
            String requestId = Objects.toString(execution.getVariable(REQUEST_ID), null);
            logger.debug("Prepare Completion of PNF for requestId: {}", requestId);

            String msoCompletionRequest =
                    """
                    <aetgt:MsoCompletionRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                xmlns:ns="http://org.onap/so/request/types/v1">
                        <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                            <request-id>%s</request-id>
                            <action>UPDATE</action>
                            <source>VID</source>
                        </request-info>
                        <aetgt:status-message>%s</aetgt:status-message>
                        <aetgt:mso-bpel-name>%s</aetgt:mso-bpel-name>
                    </aetgt:MsoCompletionRequest>
                    """.formatted(MsoUtils.xmlEscape(requestId), completionStatus, completionName(execution)).stripTrailing();
            String xmlMsoCompletionRequest = utils.formatXml(msoCompletionRequest);

            execution.setVariable(prefix + "CompleteMsoProcessRequest", xmlMsoCompletionRequest);

            logger.debug("CompleteMsoProcessRequest of PNF - " + "\n" + xmlMsoCompletionRequest);
        } catch (Exception e) {
            String msg = "Prepare Completion error for " + failureDescription + " - " + e.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2000, msg);
        }
    }

    public void prepareFalloutHandler(DelegateExecution execution) {
        WorkflowContext workflowContext = getWorkflowContext(execution);
        if (workflowContext == null) {
            logger.debug("Error occurred before sending response to API handler, and send it now");
            sendResponse(execution);
        }

        try {
            String requestId = Objects.toString(execution.getVariable(REQUEST_ID), null);
            logger.debug("Prepare FalloutHandler of PNF for requestId: {}", requestId);

            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            String errorCode = String.valueOf(workflowException.getErrorCode());
            String errorMessage = workflowException.getErrorMessage();
            String falloutHandlerRequest =
                    """
                    <aetgt:FalloutHandlerRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                xmlns:ns="http://org.onap/so/request/types/v1">
                        <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                            <request-id>%s</request-id>
                            <action>UPDATE</action>
                            <source>VID</source>
                        </request-info>
                        <aetgt:WorkflowException xmlns:aetgt="http://org.onap/so/workflow/schema/v1">
                            <aetgt:ErrorMessage>%s</aetgt:ErrorMessage>
                            <aetgt:ErrorCode>%s</aetgt:ErrorCode>
                        </aetgt:WorkflowException>
                    </aetgt:FalloutHandlerRequest>
                    """.formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(errorMessage), MsoUtils.xmlEscape(errorCode)).stripTrailing();
            String xmlFalloutHandlerRequest = utils.formatXml(falloutHandlerRequest);

            execution.setVariable(prefix + "FalloutHandlerRequest", xmlFalloutHandlerRequest);

            logger.debug("FalloutHandlerRequest of PNF - " + "\n" + xmlFalloutHandlerRequest);
        } catch (Exception e) {
            String msg = "Prepare FalloutHandler error for " + failureDescription + " - " + e.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2000, msg);
        }
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    private String completionName(DelegateExecution execution) {
        return completionProcess != null ? completionProcess : execution.getProcessDefinitionId();
    }

    public static final class SendResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new GenericPnfTaskProcessor().sendResponse(execution);
        }
    }

    public static final class PrepareCompletion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new GenericPnfTaskProcessor().prepareCompletion(execution);
        }
    }
}
