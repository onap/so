/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ReceiveWorkflowMessage extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(ReceiveWorkflowMessage.class);
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", "RCVWFMSG_");
        setSuccessIndicator(execution, false);
        try {
            requiredInput(execution, "RCVWFMSG_timeout");
            CharSequence messageType = requiredInput(execution, "RCVWFMSG_messageType");
            CharSequence correlator = requiredInput(execution, "RCVWFMSG_correlator");
            execution.setVariable(messageType + "_CORRELATOR", correlator);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            String method = getClass().getSimpleName() + ".preProcessRequest(execution=" + execution.getId() + ")";
            failValidation(execution, "Caught exception in " + method + ": " + ex);
        }
    }

    public void processReceivedMessage(DelegateExecution execution) {
        String receivedMessage = null;
        try {
            String messageType = Objects.toString(execution.getVariable("RCVWFMSG_messageType"), null);
            receivedMessage = Objects.toString(execution.getVariable(messageType + "_MESSAGE"), null);
            logger.debug("{}: received message:\n{}", getProcessKey(execution), receivedMessage);
            execution.setVariable("WorkflowResponse", receivedMessage);
            setSuccessIndicator(execution, true);
        } catch (Exception ex) {
            String body = receivedMessage == null || receivedMessage.isEmpty() ? "NONE" : receivedMessage;
            String message = "Error processing received workflow message: " + body;
            logger.debug("{}: {}", getProcessKey(execution), message);
            exceptionUtil.buildWorkflowException(execution, 7020, message);
        }
    }

    private CharSequence requiredInput(DelegateExecution execution, String name) {
        CharSequence value = (CharSequence) execution.getVariable(name);
        if (value == null || value.length() == 0) {
            failValidation(execution, getProcessKey(execution) + ": Missing or empty input variable '" + name + "'");
        }
        return value;
    }

    private void failValidation(DelegateExecution execution, String message) {
        logger.error(LoggingAnchor.FOUR, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), message, "BPMN",
                ErrorCode.UnknownError.getValue());
        exceptionUtil.buildAndThrowWorkflowException(execution, 2000, message);
    }

    public static class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ReceiveWorkflowMessage().preProcessRequest(execution);
        }
    }

    public static class ProcessReceivedMessage implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ReceiveWorkflowMessage().processReceivedMessage(execution);
        }
    }

    public static class RecordTimeout implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().buildWorkflowException(execution, 7010, "Receive Workflow Message Timeout Error");
        }
    }
}
