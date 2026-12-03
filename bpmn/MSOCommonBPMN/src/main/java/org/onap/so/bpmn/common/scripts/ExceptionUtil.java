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

import static org.apache.commons.lang3.StringUtils.isBlank;
import com.google.common.xml.XmlEscapers;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.logging.filter.base.ONAPComponentsList;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ExceptionUtil extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(ExceptionUtil.class);
    private static final String WORKFLOW_EXCEPTION = "WorkflowException";
    private static final String WORKFLOW_NAMESPACE = "http://org.onap/so/workflow/schema/v1";

    public WorkflowException MapAAIExceptionToWorkflowException(String response, DelegateExecution execution) {
        Object errorResponse = execution.getVariable(execution.getVariable("prefix") + "ErrorResponse");
        logger.debug("response: {}", response);

        String text = null;
        List<?> variables = null;
        try {
            variables = (List<?>) utils.getMultNodes(response, "variable");
            text = (String) utils.getNodeText(response, "text");
        } catch (Exception ex) {
            logger.debug("Could not read the AAI fault as XML", ex);
        }

        if (text == null) {
            try {
                String errorMessage = errorResponse == null ? "" : ((CharSequence) errorResponse).toString();
                int errorCode = mapAaiErrorCode(errorMessage);
                buildWorkflowException(execution, errorCode, mapAaiErrorMessage(errorMessage, errorCode));
                return logAaiWorkflowException(execution);
            } catch (Exception ex) {
                logger.debug("Could not map the AAI transport error", ex);
                return null;
            }
        }

        try {
            if (variables.size() >= 4) {
                for (int index = 0; index < 4; index++) {
                    text = text.replaceFirst("%" + (index + 1),
                            Matcher.quoteReplacement((String) variables.get(index)));
                }
            }
            buildWorkflowException(execution, 5000, "Received error from A&amp;AI (" + text + ")");
            return logAaiWorkflowException(execution);
        } catch (Exception ex) {
            logger.debug("Could not map the AAI fault", ex);
            buildWorkflowException(execution, 5000, "Error mapping AAI Response to WorkflowException");
            return null;
        }
    }

    private WorkflowException logAaiWorkflowException(DelegateExecution execution) {
        WorkflowException exception = (WorkflowException) execution.getVariable(WORKFLOW_EXCEPTION);
        logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), "Fault", "BPMN",
                ErrorCode.UnknownError.getValue(), exception.getErrorMessage());
        return exception;
    }

    /**
     * Stores an AAI fault in the workflow context. The return value is retained for existing callers.
     */
    public WorkflowException MapAAIExceptionToWorkflowExceptionGeneric(DelegateExecution execution, String response,
            int resCode) {
        try {
            String message;
            if (Boolean.TRUE.equals(utils.nodeExists(response, "Fault"))) {
                String fault = utils.removeXmlPreamble(utils.getNodeXml(response, "Fault"));
                message = fault.replace("<Fault>", "").replace("</Fault>", "").replaceAll("\\s+\\s+", "");
            } else if (Boolean.TRUE.equals(utils.nodeExists(response, "RESTFault"))) {
                message = (String) utils.getNodeXml(response, "RESTFault");
            } else {
                message = "Received a bad response from AAI";
            }
            buildWorkflowException(execution, resCode, message);
        } catch (Exception ex) {
            logger.debug("Exception in MapAAIExceptionToWorkflowExceptionGeneric", ex);
            buildWorkflowException(execution, resCode,
                    "Internal Error - Occured in MapAAIExceptionToWorkflowExceptionGeneric");
        }
        logger.debug("Outgoing WorkflowException is: {}", execution.getVariable(WORKFLOW_EXCEPTION));
        return null;
    }

    public String buildErrorResponseXml(WorkflowException exception) {
        String errorMessage = exception == null ? "Internal Error" : escapeErrorMessage(exception);
        int errorCode = exception == null ? 2500 : exception.getErrorCode();
        return "<aetgt:WorkflowException xmlns:aetgt=\"" + WORKFLOW_NAMESPACE + "\">\n"
                + "\t\t\t\t\t<aetgt:ErrorMessage>" + errorMessage + "</aetgt:ErrorMessage>\n"
                + "\t\t\t\t\t<aetgt:ErrorCode>" + errorCode + "</aetgt:ErrorCode>\n"
                + "\t\t\t\t  </aetgt:WorkflowException>";
    }

    private static String escapeErrorMessage(WorkflowException exception) {
        // The workflow XML contract encodes an already escaped error message.
        return XmlTool.encode(XmlEscapers.xmlContentEscaper().escape(exception.getErrorMessage()));
    }

    private static int mapAaiErrorCode(String errorMessage) {
        String message = errorMessage.toLowerCase();
        if (message.contains("timed out") || message.contains("timeout")) {
            return 5020;
        }
        if (message.contains("connection")) {
            return 5010;
        }
        return 5000;
    }

    private static String mapAaiErrorMessage(String errorMessage, int errorCode) {
        switch (errorCode) {
            case 5010:
                return "Could not communicate with A&AI";
            case 5020:
                return "No response from A&AI";
            default:
                return "Received error from A&AI (" + errorMessage + ")";
        }
    }

    public String MapSDNCResponseCodeToErrorCode(String sdncResponseCode) {
        if ("500".equals(sdncResponseCode)) {
            return "5310";
        }
        if ("408".equals(sdncResponseCode)) {
            return "5320";
        }
        return "60010".equals(sdncResponseCode) ? "5350" : "5300";
    }

    public void buildWorkflowException(DelegateExecution execution, int errorCode, String errorMessage) {
        storeWorkflowException(execution, errorCode, errorMessage, null);
    }

    public void buildWorkflowException(DelegateExecution execution, int errorCode, String errorMessage,
            ONAPComponentsList extSystemErrorSource) {
        storeWorkflowException(execution, errorCode, errorMessage, extSystemErrorSource);
    }

    private void storeWorkflowException(DelegateExecution execution, int errorCode, String errorMessage,
            ONAPComponentsList extSystemErrorSource) {
        String processKey = getProcessKey(execution);
        logger.debug("Building a WorkflowException for {}", processKey);
        WorkflowException exception = new WorkflowException(processKey, errorCode, errorMessage, extSystemErrorSource);
        execution.setVariable(WORKFLOW_EXCEPTION, exception);
        logger.debug("Outgoing WorkflowException is {}", exception);
    }

    public void buildAndThrowWorkflowException(DelegateExecution execution, int errorCode, String errorMessage) {
        storeWorkflowException(execution, errorCode, errorMessage, null);
        logger.debug("Throwing MSOWorkflowException");
        throw new BpmnError(Integer.toString(errorCode), "MSOWorkflowException: " + errorMessage);
    }

    public void processSubflowsBPMNException(DelegateExecution execution) {
        String processKey = getProcessKey(execution);
        try {
            if (execution.getVariable(WORKFLOW_EXCEPTION) == null) {
                buildWorkflowException(execution, 2500, "Internal Error - Occured During " + processKey);
            }
            logger.debug("{} Outgoing WorkflowException is: {}", processKey, execution.getVariable(WORKFLOW_EXCEPTION));
        } catch (Exception ex) {
            logger.debug("Caught exception during processSubflowsBPMNException", ex);
        }
    }

    public String processMainflowsBPMNException(DelegateExecution execution, String requestInfo) {
        String processKey = getProcessKey(execution);
        try {
            if (execution.getVariable(WORKFLOW_EXCEPTION) == null || isBlank(requestInfo)) {
                buildWorkflowException(execution, 2500,
                        "Internal Error - WorkflowException Object and/or RequestInfo is null! " + processKey);
            }
            requestInfo = utils.removeXmlPreamble(requestInfo);
            WorkflowException exception = (WorkflowException) execution.getVariable(WORKFLOW_EXCEPTION);
            String falloutHandlerRequest = "<aetgt:FalloutHandlerRequest xmlns:aetgt=\"" + WORKFLOW_NAMESPACE + "\"\n"
                    + "\t\t\t\t\t                             xmlns:ns=\"http://org.onap/so/request/types/v1\"\n"
                    + "\t\t\t\t\t                             xmlns:wfsch=\"" + WORKFLOW_NAMESPACE + "\">\n"
                    + "\t\t\t\t\t   " + requestInfo + "\n" + "\t\t\t\t\t\t<aetgt:WorkflowException xmlns:aetgt=\""
                    + WORKFLOW_NAMESPACE + "\">\n" + "\t\t\t\t\t\t\t<aetgt:ErrorMessage>"
                    + escapeErrorMessage(exception) + "</aetgt:ErrorMessage>\n" + "\t\t\t\t\t\t\t<aetgt:ErrorCode>"
                    + exception.getErrorCode() + "</aetgt:ErrorCode>\n" + "\t\t\t\t\t\t</aetgt:WorkflowException>\n"
                    + "\t\t\t\t\t</aetgt:FalloutHandlerRequest>";

            logger.debug("{} Outgoing WorkflowException is: {}", processKey, exception);
            logger.debug("{} Outgoing FalloutHandler Request is: {}", processKey, falloutHandlerRequest);
            return falloutHandlerRequest;
        } catch (Exception ex) {
            logger.debug("Caught exception during processMainflowsBPMNException", ex);
            return null;
        }
    }

    public void processJavaException(DelegateExecution execution) {
        String processKey = getProcessKey(execution);
        try {
            String javaExceptionMessage = Objects.toString(execution.getVariable("BPMN_javaExpMsg"), "");
            String unknownError = Objects.toString(execution.getVariable("gUnknownError"), "");
            String workflowErrorMessage = "Catch a Java Lang Exception in " + processKey;
            if (!javaExceptionMessage.isEmpty()) {
                workflowErrorMessage += ": " + javaExceptionMessage;
            }
            if (!unknownError.isEmpty()) {
                logger.error("Unknown Error: {}", unknownError);
            }
            logger.error("Java Error: {}", workflowErrorMessage);
            buildWorkflowException(execution, 2500, workflowErrorMessage);
        } catch (BpmnError error) {
            logger.error("BPMN error while processing a Java exception", error);
            throw error;
        } catch (Exception ex) {
            logger.error("Caught exception during processJavaException", ex);
            buildWorkflowException(execution, 2500, "Internal Error - During Process Java Exception");
        }
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        // Exception handling has no request preprocessing.
    }

    public String getErrorMessage(WorkflowException exception, String processKey) {
        return exception == null ? "Unexpected error encountered in " + processKey : exception.getErrorMessage();
    }

    public int getErrorCode(WorkflowException exception) {
        return exception == null ? 2500 : exception.getErrorCode();
    }
}
