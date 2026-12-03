/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
 * ================================================================================
 * Licensed under the Apache License, Version 2.0 (the "License")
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
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** SDNC REST workflow processor supporting interim notifications for non-final callbacks. */
public class SDNCAdapterRestV2 extends SDNCAdapterRestV1 {
    private static final Logger logger = LoggerFactory.getLogger(SDNCAdapterRestV2.class);
    private static final String PREFIX = "SDNCREST_";
    private static final String CALLBACK_MESSAGE = "SDNCAResponse_MESSAGE";
    private static final String ADAPTER_RESPONSE = PREFIX + "sdncAdapterResponse";

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preProcessRequest(execution=" + execution.getId() + ")";
        logger.trace("Entered {}", method);
        execution.setVariable("prefix", PREFIX);
        setSuccessIndicator(execution, false);

        try {
            String request = validateRequest(execution, "mso-request-id");
            String requestType = JsonUtils.getJsonRootProperty(request);
            execution.setVariable(PREFIX + "requestType", requestType);
            logger.debug("{}: {}requestType = {}", getProcessKey(execution), PREFIX, requestType);
            logger.debug("SDNCAdapterRestV2, request: {}", request);

            String endpoint = UrnPropertiesReader.getVariable("mso.adapters.sdnc.rest.endpoint", execution);
            if (endpoint == null || endpoint.isEmpty()) {
                rejectRequest(execution,
                        getProcessKey(execution) + ": mso:adapters:sdnc:rest:endpoint URN mapping is not defined");
            }
            while (endpoint.endsWith("/")) {
                endpoint = endpoint.substring(0, endpoint.length() - 1);
            }
            if (!"SDNCServiceRequest".equals(requestType)) {
                rejectRequest(execution, getProcessKey(execution) + ": Unsupported request type: " + requestType);
            }

            String sdncRequestId = JsonUtils.getJsonValue(request, requestType + ".sdncRequestId");
            if (sdncRequestId == null || sdncRequestId.isEmpty()) {
                rejectRequest(execution, getProcessKey(execution) + ": no sdncRequestId in " + requestType);
            }
            execution.setVariable("SDNCAResponse_CORRELATOR", sdncRequestId);
            logger.debug("{}: SDNCAResponse_CORRELATOR = {}", getProcessKey(execution), sdncRequestId);

            String notificationUrl = JsonUtils.getJsonValue(request, requestType + ".bpNotificationUrl");
            if (notificationUrl == null || notificationUrl.isEmpty()) {
                rejectRequest(execution, getProcessKey(execution) + ": no bpNotificationUrl in " + requestType);
            }

            execution.setVariable(PREFIX + "sdncAdapterMethod", "POST");
            execution.setVariable(PREFIX + "sdncAdapterUrl", endpoint);
            execution.setVariable(PREFIX + "sdncAdapterRequest", request);
            String basicAuthHeaderValue = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            if (basicAuthHeaderValue == null) {
                logRequestError(getProcessKey(execution) + ": so.auth.username is not defined");
            } else {
                execution.setVariable(PREFIX + "basicAuthHeaderValue", basicAuthHeaderValue);
            }

            String timeout = JsonUtils.getJsonValue(request, requestType + ".bpTimeout");
            if (timeout == null || !timeout.matches("PT[0-9]+[HMS]")) {
                logger.debug("{}: Invalid or absent bpTimeout. Using mso.adapters.sdnc.timeout",
                        getProcessKey(execution));
                timeout = UrnPropertiesReader.getVariable("mso.adapters.sdnc.timeout", execution);
            }
            if (timeout == null) {
                logger.warn("Service Name: {} Error: {}", "preProcessRequest()",
                        "property \"mso.adapters.sdnc.timeout\" is missing/undefined. Using \"PT10S\"");
                timeout = "PT10S";
            }
            execution.setVariable(PREFIX + "timeout", timeout);
            logger.debug("{}: {}timeout = {}", getProcessKey(execution), PREFIX, timeout);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception e) {
            rejectRequest(execution, "Caught exception in " + method + ": " + e);
        }
    }

    private void rejectRequest(DelegateExecution execution, String message) {
        logger.debug(message);
        logRequestError(message);
        getExceptionUtil().buildAndThrowWorkflowException(execution, 2000, message);
    }

    private static void logRequestError(String message) {
        logger.error(LoggingAnchor.FOUR, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), message, "BPMN",
                ErrorCode.UnknownError.getValue());
    }

    @Override
    public void processCallback(DelegateExecution execution) {
        logger.trace("Entered {}.processCallback(execution={})", getClass().getSimpleName(), execution.getId());
        String prefix = Objects.toString(execution.getVariable("prefix"), null);
        String callback = Objects.toString(execution.getVariable(CALLBACK_MESSAGE), null);
        logger.debug("Incoming SDNC Rest Callback is: {}", callback);

        try {
            int callbackNumber = 1;
            while (execution.getVariable(prefix + "callback" + callbackNumber) != null) {
                callbackNumber++;
            }
            execution.setVariable(prefix + "callback" + callbackNumber, callback);
            execution.removeVariable(CALLBACK_MESSAGE);

            String responseType = JsonUtils.getJsonRootProperty(callback);
            boolean interim = "N".equals(JsonUtils.getJsonValue(callback, responseType + ".ackFinalIndicator"));
            execution.setVariable(prefix + "ackFinalIndicator", interim ? "N" : "Y");
            if (responseType.endsWith("Error")) {
                sdncAdapterBuildWorkflowException(execution, callback);
            }

            execution.setVariable(prefix + "interimNotification", null);
            execution.setVariable(prefix + "doInterimNotification", false);
            if (interim) {
                Object notification = execution.getVariable(prefix + "InterimNotification" + callbackNumber);
                if (notification != null) {
                    execution.setVariable(prefix + "interimNotification", notification);
                    execution.setVariable(prefix + "doInterimNotification", true);
                }
            }
        } catch (Exception e) {
            String message =
                    "Received error from SDNCAdapter: " + (callback == null || callback.isEmpty() ? "NONE" : callback);
            logger.debug("{}: {}", getProcessKey(execution), message);
            getExceptionUtil().buildWorkflowException(execution, 5300, message);
        }
    }

    /** Publishes the arbitrary execution variables attached to the current interim notification. */
    public void prepareInterimNotification(DelegateExecution execution) {
        logger.trace("Entered {}.prepareInterimNotification(execution={})", getClass().getSimpleName(),
                execution.getId());
        String prefix = Objects.toString(execution.getVariable("prefix"), null);
        try {
            Object notification = execution.getVariable(prefix + "interimNotification");
            String json = notification instanceof CharSequence ? notification.toString() : (String) notification;
            logger.debug("Preparing Interim Notification:\n{}", JsonUtils.prettyJson(json));
            for (int i = 0;; i++) {
                String variable = JsonUtils.getJsonParamValue(json, "variableList", "variable", i);
                if (variable == null) {
                    break;
                }
                String name = JsonUtils.getJsonValue(variable, "name");
                if (name != null && !name.isEmpty()) {
                    String value = JsonUtils.getJsonValue(variable, "value");
                    execution.setVariable(name, value);
                    logger.debug("Setting {}={}", name, value);
                }
            }
        } catch (Exception e) {
            String message = "Error preparing interim notification";
            logger.debug("{}: {}", getProcessKey(execution), message);
            getExceptionUtil().buildWorkflowException(execution, 5300, message);
        }
    }

    @Override
    public Logger getLogger() {
        return logger;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapterRestV2().preProcessRequest(execution);
        }
    }

    public static final class SendRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapterRestV2().sendRequestToSDNCAdapter(execution);
        }
    }

    public static final class LogResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            SDNCAdapterRestV2 processor = new SDNCAdapterRestV2();
            Object statusCode = execution.getVariable(PREFIX + "sdncAdapterStatusCode");
            String response = String.valueOf(execution.getVariable(ADAPTER_RESPONSE));
            logger.debug("{} received response from SDNCAdapter: statusCode= {} response={}",
                    processor.getProcessKey(execution), statusCode, response.isEmpty() ? "" : "\n" + response);
        }
    }

    public static final class HandleConnectionError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().buildWorkflowException(execution, 5300, "Failed to communicate with SDNCAdapter");
        }
    }

    public static final class HandleResponseError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            String response = Objects.toString(execution.getVariable(ADAPTER_RESPONSE), null);
            new SDNCAdapterRestV2().sdncAdapterBuildWorkflowException(execution, response);
        }
    }

    public static final class HandleTimeout implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().buildWorkflowException(execution, 5320, "SDNCAdapter Callback Timeout Error");
        }
    }

    public static final class ProcessCallback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapterRestV2().processCallback(execution);
        }
    }

    public static final class PrepareInterimNotification implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new SDNCAdapterRestV2().prepareInterimNotification(execution);
        }
    }

    public static final class SetSuccess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            SDNCAdapterRestV2 processor = new SDNCAdapterRestV2();
            processor.setSuccessIndicator(execution, true);
            execution.setVariable("WorkflowResponse", processor.getLastCallback(execution));
        }
    }
}
