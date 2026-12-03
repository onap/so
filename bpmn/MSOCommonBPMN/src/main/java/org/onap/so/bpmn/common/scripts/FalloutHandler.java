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

import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.db.request.beans.InfraActiveRequests;
import org.onap.so.db.request.client.RequestsDbClient;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FalloutHandler extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(FalloutHandler.class);
    private static final String REQUEST_DB_ENDPOINT = "mso.adapters.requestDb.endpoint";
    private static final String DEFAULT_ERROR_MESSAGE =
            "Internal Error occured in MSO, unable to determine error message";

    // Keep the property available to deployed Groovy scripts.
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public void preProcessRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preProcessRequest(execution=" + execution.getId() + ")";
        logger.trace("Entered {}", method);
        execution.setVariable("FH_success", true);

        try {
            Object xml = execution.getVariable("FalloutHandlerRequest");
            logger.debug("FalloutHandler request: {}", xml);

            if (hasElement(xml, "request-information")) {
                throw new BpmnError("500", "FalloutHandler subflow does not support this request type.");
            }
            if (hasElement(xml, "request-id")) {
                execution.setVariable("FH_request_id", utils.getNodeText(xml, "request-id"));
            }
            logger.debug("FH_request_id: {}", execution.getVariable("FH_request_id"));

            String errorCode = hasElement(xml, "ErrorCode") ? (String) utils.getNodeText(xml, "ErrorCode") : "500";
            execution.setVariable("FH_ErrorCode", errorCode);
            String errorMessage = DEFAULT_ERROR_MESSAGE;
            if (hasElement(xml, "ErrorMessage") && errorCode != null && !errorCode.isEmpty()) {
                errorMessage = (String) utils.getNodeText(xml, "ErrorMessage");
            }
            execution.setVariable("FH_ErrorMessage", errorMessage);

            if (hasElement(xml, "parameter-list")) {
                execution.setVariable("FH_parameterList", utils.getNodeXml(xml, "parameter-list", false));
            }
        } catch (Exception e) {
            logWorkflowFailure(method, e);
        }
    }

    private boolean hasElement(Object xml, String name) {
        return Boolean.TRUE.equals(utils.nodeExists(xml, name));
    }

    public String updateInfraRequestDB(DelegateExecution execution) {
        try {
            RequestsDbClient client = getDbClient();
            InfraActiveRequests request = client.getInfraActiveRequests((String) execution.getVariable("FH_request_id"),
                    UrnPropertiesReader.getSoBasicAuthHeader(execution),
                    UrnPropertiesReader.getVariable(REQUEST_DB_ENDPOINT));
            if (request == null) {
                request = new InfraActiveRequests();
                request.setRequestId((String) execution.getVariable("CMSO_request_id"));
            }
            request.setLastModifiedBy("BPMN");
            request.setStatusMessage(MsoUtils.xmlEscape(execution.getVariable("FH_ErrorMessage")));
            request.setRequestStatus("FAILED");
            request.setProgress(100L);
            client.updateInfraActiveRequests(request, UrnPropertiesReader.getSoBasicAuthHeader(execution),
                    UrnPropertiesReader.getVariable(REQUEST_DB_ENDPOINT));
        } catch (Exception e) {
            execution.setVariable("FH_success", false);
            logger.error("Exception Occured while updating infra request db", e);
        }
        // Older deployed definitions invoke this String-returning method and ignore the result.
        return null;
    }

    public void postProcessResponse(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".postProcessResponse(execution=" + execution.getId() + ")";
        logger.trace("Entered {}", method);

        try {
            boolean success = Boolean.TRUE.equals((Boolean) execution.getVariable("FH_success"));
            String out = success ? "Fallout Handler Succeeded" : "Fallout Handler Failed";
            String response = utils.formatXml(
                    "<workflow:FalloutHandlerResponse xmlns:workflow=\"http://org.onap/so/workflow/schema/v1\">"
                            + "<workflow:out>" + MsoUtils.xmlEscape(out) + "</workflow:out>"
                            + "</workflow:FalloutHandlerResponse>");

            execution.setVariable("FalloutHandlerResponse", response);
            execution.setVariable("WorkflowResponse", response);
            execution.setVariable("FH_ResponseCode", success ? "200" : "500");
            setSuccessIndicator(execution, success);
            logger.debug("FalloutHandlerResponse =\n{}", response);
        } catch (Exception e) {
            logWorkflowFailure(method, e);
        }
    }

    private static void logWorkflowFailure(String method, Exception failure) {
        logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(),
                "Exception is:\n" + failure);
    }

    protected RequestsDbClient getDbClient() {
        return new RequestsDbClient();
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public static class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new FalloutHandler().preProcessRequest(execution);
        }
    }

    public static class UpdateInfraRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new FalloutHandler().updateInfraRequestDB(execution);
        }
    }

    public static class PostProcessResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new FalloutHandler().postProcessResponse(execution);
        }
    }

    public static class HandleEvent implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("FH_success", false);
            new FalloutHandler().postProcessResponse(execution);
            Object failure = execution.getVariable("WorkflowException");
            execution.setVariable("WorkflowException", null);
            execution.setVariable("FH_WorkflowException", failure);
        }
    }
}
