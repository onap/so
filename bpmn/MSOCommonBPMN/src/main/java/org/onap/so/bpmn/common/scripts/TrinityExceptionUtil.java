/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.common.scripts;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TrinityExceptionUtil {
    private static final Logger logger = LoggerFactory.getLogger(TrinityExceptionUtil.class);
    private final MsoUtils utils = new MsoUtils();

    public enum Error {
        SVC_GENERAL_SERVICE_ERROR("SVC0001", "Internal Error"),
        SVC_BAD_PARAMETER("SVC0002", "Invalid input value for message part %1"),
        SVC_NO_SERVER_RESOURCES("SVC1000", "No server resources available to process the request"),
        SVC_DETAILED_SERVICE_ERROR("SVC2000", "The following service error occurred: %1. Error code is %2."),
        POL_GENERAL_POLICY_ERROR("POL0001", "A policy error occurred."),
        POL_USER_NOT_PROVISIONED("POL1009", "User has not been provisioned for service"),
        POL_USER_SUSPENDED("POL1010", "User has been suspended from service"),
        POL_DETAILED_POLICY_ERROR("POL2000", "The following policy error occurred: %1. Error code is %2."),
        POL_MSG_SIZE_EXCEEDS_LIMIT("POL9003", "Message content size exceeds the allowable limit");


        private final String msgId;
        private final String msgTxt;

        private Error(String msgId, String msgTxt) {
            this.msgId = msgId;
            this.msgTxt = msgTxt;
        }

        public String getMsgId() {
            return msgId;
        }

        public String getMsgTxt() {
            return msgTxt;
        }

    }

    public String mapAdapterExecptionToCommonException(String response, DelegateExecution execution) {
        return buildException(response, execution);
    }

    public String mapAOTSExecptionToCommonException(String response, DelegateExecution execution) {
        try {
            String code = utils.getNodeText(response, "code");
            String description = utils.getNodeText(response, "description");
            Error error = mapErrorCodetoError(code, description);
            // The original non-detailed branch fell back to the unmodified response.
            if (error == Error.SVC_DETAILED_SERVICE_ERROR) {
                String prefix = prefix(execution);
                execution.setVariable(prefix + "errVariables", variables(description, code));
                execution.setVariable(prefix + "err", error);
                return buildException("Received error from AOTS: " + description, execution);
            }
        } catch (RuntimeException e) {
            logger.debug("Unable to map AOTS response", e);
        }
        return buildException(response, execution);
    }

    public String mapSDNCAdapterExceptionToErrorResponse(String callbackRequest, DelegateExecution execution) {
        String prefix = prefix(execution);
        try {
            String responseCode = Objects.toString(execution.getVariable(prefix + "ResponseCode"), null);
            String sdncResponseCode = responseCode;
            String message;
            if (utils.nodeExists(callbackRequest, "RequestData")) {
                String data = utils.getNodeXml(callbackRequest, "RequestData");
                message = utils.getNodeText(data, "response-message");
                sdncResponseCode = utils.getNodeText(data, "response-code");
            } else {
                message = utils.getNodeText(callbackRequest, "ResponseMessage");
            }
            Error error = mapErrorCodetoError(responseCode, message);
            if (isDetailed(error)) {
                execution.setVariable(prefix + "errVariables", variables(message, sdncResponseCode));
            }
            execution.setVariable(prefix + "err", error);
            return buildException("Received error from SDN-C: " + message, execution);
        } catch (RuntimeException e) {
            logger.debug("Unable to map SDNC adapter response", e);
            return null;
        }
    }

    public String mapAAIExceptionTCommonException(String response, DelegateExecution execution) {
        String message;
        try {
            message = utils.removeXmlNamespaces(utils.getNodeXml(response, "requestError"));
        } catch (RuntimeException e) {
            message = buildException("Received error from A&AI, unable to parse", execution);
            logger.debug("Unable to map A&AI response", e);
        }
        if (message != null) {
            execution.setVariable(prefix(execution) + "ErrorResponse", message);
            logFault(message);
        }
        return message;
    }

    public String buildException(Object execution) {
        return buildException(null, execution);
    }

    public String buildException(Object response, Object context) {
        DelegateExecution execution = (DelegateExecution) context;
        String prefix = prefix(execution);
        String responseCode = String.valueOf(execution.getVariable(prefix + "ResponseCode"));
        try {
            List<?> messageVariables = (List<?>) execution.getVariable(prefix + "errVariables");
            Error error = (Error) execution.getVariable(prefix + "err");
            Object text = execution.getVariable(prefix + "errTxt");
            if (error == null) {
                error = mapErrorCodetoError(responseCode, response);
                if (error == null) {
                    return "";
                }
            }
            if (text == null) {
                text = error.getMsgTxt();
            }
            if (messageVariables == null && isDetailed(error)) {
                messageVariables = variables(response, responseCode);
            }

            String message = errorXml(error, text, messageVariables);
            execution.setVariable(prefix + "ErrorResponse", message);
            execution.setVariable(prefix + "err", error);
            execution.setVariable(prefix + "errTxt", text);
            execution.setVariable(prefix + "errVariables", messageVariables);
            logFault(message);
            return message;
        } catch (RuntimeException e) {
            logger.debug("Unable to produce Trinity error response", e);
            return null;
        }
    }

    private static String errorXml(Error error, Object text, List<?> values) {
        StringBuilder entries = new StringBuilder();
        if (values != null) {
            for (Object value : values) {
                String escaped = MsoUtils.xmlEscape(value == null ? null : value.toString());
                entries.append("\n\t\t\t<tns:variables>").append(escaped).append("</tns:variables>");
            }
        }
        String id = error.getMsgId();
        String tagName = id.startsWith("SVC") ? "serviceException" : "policyException";
        return "<tns:requestError xmlns:tns=\"http://org.onap/so/request/types/v1\" "
                + "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" "
                + "xsi:schemaLocation=\"http://org.onap/so/request/types/v1 MsoServiceInstanceTypesV1.xsd\">"
                + "\n\t<tns:" + tagName + ">" + "\n\t\t<tns:messageId>" + MsoUtils.xmlEscape(id) + "</tns:messageId>"
                + "\n\t\t<tns:text>" + MsoUtils.xmlEscape(text) + "</tns:text>" + entries + "\n\t</tns:" + tagName
                + ">\n</tns:requestError>";
    }

    public String parseError(DelegateExecution execution) {
        String prefix = prefix(execution);
        String text = (String) execution.getVariable(prefix + "errTxt");
        List<?> values = (List<?>) execution.getVariable(prefix + "errVariables");
        if (text == null) {
            return "failed";
        }
        if (values != null) {
            for (int i = 0; i < values.size(); i++) {
                text = text.replaceFirst("%" + (i + 1), (String) values.get(i));
            }
        }
        return text;
    }

    public Error mapErrorCodetoError(Object code, Object description) {
        if ("401".equals(code) || "405".equals(code) || "409".equals(code) || "503".equals(code)) {
            return null;
        }
        if ("400".equals(code)) {
            return description == null ? Error.SVC_GENERAL_SERVICE_ERROR : Error.SVC_DETAILED_SERVICE_ERROR;
        }
        return Error.SVC_NO_SERVER_RESOURCES;
    }

    public String mapCategoryToErrorCode(String category) {
        switch (category) {
            case "OPENSTACK":
            case "IO":
            case "INTERNAL":
                return Error.SVC_NO_SERVER_RESOURCES.toString();
            default:
                return Error.SVC_GENERAL_SERVICE_ERROR.toString();
        }
    }

    private static String prefix(DelegateExecution execution) {
        return String.valueOf(execution.getVariable("prefix"));
    }

    private static boolean isDetailed(Error error) {
        return error == Error.SVC_DETAILED_SERVICE_ERROR || error == Error.POL_DETAILED_POLICY_ERROR;
    }

    private static List<Object> variables(Object description, String code) {
        return new ArrayList<>(Arrays.asList(description, code));
    }

    private static void logFault(String message) {
        logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), "Fault", "BPMN",
                ErrorCode.UnknownError.getValue(), message);
    }
}
