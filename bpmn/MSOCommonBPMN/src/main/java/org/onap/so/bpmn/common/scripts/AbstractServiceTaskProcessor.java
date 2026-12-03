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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.impl.pvm.delegate.ActivityExecution;
import org.camunda.bpm.engine.variable.VariableMap;
import org.camunda.bpm.engine.variable.Variables;
import org.camunda.bpm.engine.variable.Variables.SerializationDataFormats;
import org.camunda.bpm.engine.variable.value.ObjectValue;
import org.apache.commons.lang3.reflect.MethodUtils;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.so.bpmn.common.workflow.context.WorkflowCallbackResponse;
import org.onap.so.bpmn.common.workflow.context.WorkflowContextHolder;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.client.HttpClientFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

public abstract class AbstractServiceTaskProcessor implements ServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(MsoUtils.class);
    private static final ObjectReader JSON_REQUEST =
            new ObjectMapper().readerFor(new TypeReference<Map<String, Object>>() {})
                    .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    public MsoUtils utils = new MsoUtils();

    public void logWorkflowException(DelegateExecution execution, String message) {
        Object error = execution.getVariable("WorkflowException");
        if (error == null) {
            logger.error(message);
        } else {
            logger.error("{}: {}", message, error);
        }
    }

    /** Copies the current workflow error, then clears its original variable. */
    public Object saveWorkflowException(DelegateExecution execution, String variable) {
        Objects.requireNonNull(variable);
        execution.setVariable(variable, execution.getVariable("WorkflowException"));
        execution.setVariable("WorkflowException", null);
        return null;
    }

    /** Validates the request and its required variables, moving fallback requests to the configured prefix. */
    public String validateRequest(DelegateExecution execution, String... requiredVariables) {
        String processKey = getProcessKey(execution);
        Object prefix = execution.getVariable("prefix");
        ExceptionUtil exceptionUtil = new ExceptionUtil();
        if (prefix == null) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, processKey + " prefix is null");
        }

        try {
            String requestVariable = prefix + "Request";
            Object request = execution.getVariable(requestVariable);
            if (request == null) {
                request = execution.getVariable(processKey + "Request");
                if (request == null) {
                    request = execution.getVariable("bpmnRequest");
                }
                setVariable(execution, processKey + "Request", null);
                setVariable(execution, "bpmnRequest", null);
                setVariable(execution, requestVariable, request);
            }
            if (request == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002, processKey + " request is null");
            }

            Set<String> required = new LinkedHashSet<>();
            required.add("mso-request-id");
            if (requiredVariables != null) {
                required.addAll(Arrays.asList(requiredVariables));
            }
            for (String variable : required) {
                Object value = execution.getVariable(variable);
                if (value == null || value instanceof CharSequence && ((CharSequence) value).length() == 0) {
                    exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                            processKey + " request was received with no '" + variable + "' variable");
                }
            }

            logger.debug("Incoming message: {}{}", System.lineSeparator(), request);
            return Objects.toString(request, null);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            logger.error("Could not validate request for {}", processKey, ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Invalid Message");
            return null;
        }
    }

    /** Reads the request from a plain variable or a Java-serialized payload. */
    public Map<String, Object> validateJSONReq(DelegateExecution execution) {
        String processKey = getProcessKey(execution);
        String requestVariable = execution.getVariable("prefix") + "Request";
        String request = getVariable(execution, requestVariable);
        if (request == null) {
            request = getVariable(execution, processKey + "Request");
            if (request == null) {
                request = getVariable(execution, "bpmnRequest");
            }
            execution.setVariable(requestVariable, request);
        }
        try {
            return JSON_REQUEST.readValue(request);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid JSON request for " + processKey, e);
        }
    }

    /** Sends the response once when called by an asynchronous workflow. */
    protected void sendWorkflowResponse(DelegateExecution execution, Object responseCode, String response) {
        try {
            String processKey = getProcessKey(execution);
            if (!"true".equals(String.valueOf(execution.getVariable("isAsyncProcess")))) {
                throw new UnsupportedOperationException(
                        processKey + ": sendWorkflowResponse is valid only in asynchronous workflows");
            }

            if ("true".equals(String.valueOf(execution.getVariable(processKey + "WorkflowResponseSent")))) {
                logger.debug("Sync response has already been sent for {}", processKey);
                return;
            }

            int code = Integer.parseInt(String.valueOf(responseCode));
            if (code < 100 || code > 599) {
                throw new IllegalArgumentException(
                        "Process " + processKey + " provided an invalid HTTP response code: " + responseCode);
            }
            String status = code >= 200 && code <= 299 ? "Success" : "Fail";
            execution.setVariable(processKey + "ResponseCode", String.valueOf(code));
            execution.setVariable(processKey + "Response", response);
            execution.setVariable(processKey + "Status", status);
            execution.setVariable("WorkflowResponse", response);

            WorkflowCallbackResponse callbackResponse = new WorkflowCallbackResponse();
            callbackResponse.setStatusCode(code);
            callbackResponse.setMessage(status);
            callbackResponse.setResponse(response);
            WorkflowContextHolder.getInstance().processCallback(processKey, execution.getProcessInstanceId(),
                    Objects.toString(execution.getVariable("mso-request-id"), null), callbackResponse);
            execution.setVariable(processKey + "WorkflowResponseSent", "true");
        } catch (Exception ex) {
            logger.error("Unable to send workflow response to client", ex);
        }
    }

    protected boolean isWorkflowResponseSent(DelegateExecution execution) {
        String processKey = getProcessKey(execution);
        return "true".equals(String.valueOf(execution.getVariable(processKey + "WorkflowResponseSent")));
    }

    public String getProcessKey(DelegateExecution execution) {
        Object testKey = execution.getVariable("testProcessKey");
        if (testKey != null) {
            return testKey.toString();
        }
        return execution.getProcessEngineServices().getRepositoryService()
                .getProcessDefinition(execution.getProcessDefinitionId()).getKey();
    }

    public String getMainProcessKey(DelegateExecution execution) {
        DelegateExecution current = execution;
        while (true) {
            DelegateExecution parent = current.getSuperExecution();
            if (parent == null) {
                parent = ((ActivityExecution) current).getParent();
            }
            if (parent == null) {
                return execution.getProcessEngineServices().getRepositoryService()
                        .getProcessDefinition(current.getProcessDefinitionId()).getKey();
            }
            current = parent;
        }
    }

    protected String getRequiredNodeXml(DelegateExecution execution, String xml, String elementName) {
        String element = (String) utils.getNodeXml(xml, elementName, false);
        if (element.trim().isEmpty()) {
            missingRequiredNode(execution, elementName);
            return null;
        }
        return element;
    }

    protected String getRequiredNodeText(DelegateExecution execution, String xml, String elementName) {
        String element = (String) utils.getNodeText(xml, elementName);
        if (element == null || element.isEmpty()) {
            missingRequiredNode(execution, elementName);
            return null;
        }
        return element;
    }

    private void missingRequiredNode(DelegateExecution execution, String elementName) {
        String message = "Required element '" + elementName + "' is missing or empty";
        logger.error(message);
        new ExceptionUtil().buildAndThrowWorkflowException(execution, 2000, message);
    }

    protected String getNodeText(String xml, String elementName, String defaultValue) {
        return Objects.toString(utils.getNodeText(xml, elementName), defaultValue);
    }

    protected String getNodeTextForce(String xml, String elementName) {
        return getNodeText(xml, elementName, "");
    }

    /** Stores the payload with the Java serialization format used by existing process instances. */
    public void setVariable(DelegateExecution execution, String name, Object value) {
        VariableMap variables = Variables.createVariables();
        variables.putValueTyped("payload",
                Variables.objectValue(value).serializationDataFormat(SerializationDataFormats.JAVA).create());
        execution.setVariable(name, variables);
    }

    public static String getVariable(DelegateExecution execution, String name) {
        Object value = execution.getVariable(name);
        if (value instanceof VariableMap) {
            ObjectValue payload = ((VariableMap) value).getValueTyped("payload");
            value = payload.getValue();
        }
        return Objects.toString(value, null);
    }

    /** Compares values of different types by their string representations. */
    public boolean isOneOf(Object value, Object... these) {
        for (Object candidate : these) {
            if (value == null || candidate == null) {
                if (value == candidate) {
                    return true;
                }
            } else if (value.getClass() == candidate.getClass() ? value.equals(candidate)
                    : String.valueOf(value).equals(String.valueOf(candidate))) {
                return true;
            }
        }
        return false;
    }

    public void setSuccessIndicator(DelegateExecution execution, boolean isSuccess) {
        execution.setVariable(execution.getVariable("prefix") + "SuccessIndicator", isSuccess);
    }

    public void sendSyncError(DelegateExecution execution) {
        WorkflowException error = (WorkflowException) execution.getVariable("WorkflowException");
        if (error != null) {
            sendWorkflowResponse(execution, error.getErrorCode(), error.getErrorMessage());
        }
    }

    /** Invokes a named task in a previously deployed definition. */
    public void executeMethod(String methodName, Object... args) {
        if (args == null || args.length == 0) {
            return;
        }

        DelegateExecution execution = (DelegateExecution) args[0];
        try {
            MethodUtils.invokeMethod(this, true, methodName, args);
        } catch (NoSuchMethodException ignored) {
            // A definition may name a task this processor does not implement; that call is a no-op.
        } catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof BpmnError) {
                throw (BpmnError) cause;
            }
            String message = cause instanceof RuntimeException ? cause.getMessage() : cause.toString();
            handleTaskInvocationFailure(execution, methodName, cause, message);
        } catch (Exception ex) {
            handleTaskInvocationFailure(execution, methodName, ex, ex.getMessage());
        }
    }

    private static void handleTaskInvocationFailure(DelegateExecution execution, String methodName, Throwable cause,
            String message) {
        logger.debug("Unexpected error invoking {}", methodName, cause);
        new ExceptionUtil().buildAndThrowWorkflowException(execution, 9999, message);
    }

    public static String labelMaker(Object value) {
        if (value == null) {
            return "";
        }

        int number = value instanceof String ? Integer.parseInt((String) value) : ((Number) value).intValue();
        if (number % 10 == 1 && number != 11) {
            return number + "st";
        }
        if (number % 10 == 2 && number != 12) {
            return number + "nd";
        }
        if (number % 10 == 3 && number != 13) {
            return number + "rd";
        }
        return number + "th";
    }

    public String createCallbackURL(DelegateExecution execution, String messageType, String correlator) {
        return callbackUrl(execution, "mso.workflow.message.endpoint", "mso:workflow:message:endpoint", messageType,
                correlator);
    }

    public String createWorkflowMessageAdapterCallbackURL(DelegateExecution execution, String messageType,
            String correlator) {
        return callbackUrl(execution, "mso.adapters.workflow.message.endpoint",
                "mso:adapters:workflow:message:endpoint", messageType, correlator);
    }

    private String callbackUrl(DelegateExecution execution, String property, String urn, String messageType,
            String correlator) {
        String endpoint = UrnPropertiesReader.getVariable(property, execution);
        if (endpoint == null || endpoint.isEmpty()) {
            new ExceptionUtil().buildAndThrowWorkflowException(execution, 2000, urn + " URN mapping is not set");
        }
        while (endpoint.endsWith("/")) {
            endpoint = endpoint.substring(0, endpoint.length() - 1);
        }
        return endpoint + "/" + UriUtils.encodePathSegment(messageType, StandardCharsets.UTF_8) + "/"
                + UriUtils.encodePathSegment(correlator, StandardCharsets.UTF_8);
    }

    public void setRollbackEnabled(DelegateExecution execution, Object isDebugLogEnabled) {
        Object override = execution.getVariable("disableRollback");
        String setting = UrnPropertiesReader.getVariable("mso.rollback", execution).trim();
        boolean defaultRollback =
                "true".equalsIgnoreCase(setting) || "y".equalsIgnoreCase(setting) || "1".equals(setting);
        boolean rollbackEnabled = override instanceof Boolean ? !(Boolean) override : defaultRollback;
        execution.setVariable(execution.getVariable("prefix") + "backoutOnFailure", rollbackEnabled);
    }

    public void setBasicDBAuthHeader(DelegateExecution execution, Object isDebugLogEnabled) {
        execution.setVariable("BasicAuthHeaderValueDB", UrnPropertiesReader.getSoBasicAuthHeader(execution));
    }

    public AAIResourcesClient getAAIClient() {
        return new AAIResourcesClient();
    }

    public HttpClientFactory getHttpClientFactory() {
        return new HttpClientFactory();
    }
}
