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

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.camunda.bpm.engine.TaskService;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.DelegateTask;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.camunda.bpm.engine.delegate.TaskListener;
import org.camunda.bpm.engine.task.Task;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Supports the ManualHandling BPMN process. */
public class ManualHandling extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(ManualHandling.class);
    private static final String STATUS_UPDATE_PAYLOAD =
            "\n\t\t\t\t<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\""
                    + " xmlns:req=\"http://org.onap.so/requestsdb\">\n" + "\t\t\t\t\t\t   <soapenv:Header/>\n"
                    + "\t\t\t\t\t\t   <soapenv:Body>\n" + "\t\t\t\t\t\t      <req:updateInfraRequest>\n"
                    + "\t\t\t\t\t\t         <requestId>%s</requestId>\n"
                    + "\t\t\t\t\t\t         <lastModifiedBy>ManualHandling</lastModifiedBy>\n"
                    + "\t\t\t\t\t\t         <requestStatus>%s</requestStatus>\n"
                    + "\t\t\t\t\t\t      </req:updateInfraRequest>\n" + "\t\t\t\t\t\t   </soapenv:Body>\n"
                    + "\t\t\t\t\t\t</soapenv:Envelope>\n\t\t\t\t";

    // Deployed Groovy scripts can access this property by its original spelling.
    private String Prefix = "MH_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtils = new JsonUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.trace("preProcessRequest of ManualHandling");
        try {
            execution.setVariable("prefix", Prefix);
            setBasicDBAuthHeader(execution, execution.getVariable("isDebugLogEnabled"));
            logger.debug("msoRequestId is: {}", execution.getVariable("msoRequestId"));
            logger.debug("serviceType is: {}", execution.getVariable("serviceType"));
            logger.debug("vnftype is: {}", execution.getVariable("vnfType"));
            logger.debug("currentActivity is: {}", execution.getVariable("currentActivity"));
            logger.debug("workStep is: {}", execution.getVariable("workStep"));
            logger.debug("failedActivity is: {}", execution.getVariable("failedActivity"));
            logger.debug("errorCode is: {}", execution.getVariable("errorCode"));
            logger.debug("errorText is: {}", execution.getVariable("errorText"));
            logger.debug("requestorId is: {}", execution.getVariable("requestorId"));
            logger.debug("validResponses is: {}", execution.getVariable("validResponses"));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            String message = "Exception in preProcessRequest " + ex.getMessage();
            logger.debug(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
        logger.trace("Exit preProcessRequest of ManualHandling");
    }

    public void createManualTask(DelegateExecution execution) {
        logger.trace("createManualTask of ManualHandling");
        try {
            String taskId = UUID.randomUUID().toString();
            execution.setVariable("taskId", taskId);
            Map<String, String> variables = taskVariables(execution);
            TaskService taskService = execution.getProcessEngineServices().getTaskService();
            Task task = taskService.newTask(taskId);
            taskService.saveTask(task);
            taskService.setVariables(taskId, variables);
            logger.debug("successfully created task: {}", taskId);
        } catch (BpmnError error) {
            logger.debug("BPMN exception: {}", error.getMessage());
            throw error;
        } catch (Exception ex) {
            throwManualTaskError(execution, ex);
        }
        logger.trace("Exit createManualTask of ManualHandling");
    }

    public void setTaskVariables(DelegateTask task) {
        DelegateExecution execution = task.getExecution();
        String taskId = task.getId();
        logger.trace("setTaskVariables of ManualHandling");
        logger.debug("taskId is: {}", taskId);
        try {
            execution.setVariable("taskId", taskId);
            Map<String, String> variables = taskVariables(execution);
            TaskService taskService = execution.getProcessEngineServices().getTaskService();
            taskService.setVariables(taskId, variables);
            logger.debug("successfully created task: {}", taskId);
        } catch (BpmnError error) {
            logger.debug("BPMN exception: {}", error.getMessage());
            throw error;
        } catch (Exception ex) {
            throwManualTaskError(execution, ex);
        }
    }

    public void completeTask(DelegateTask task) {
        DelegateExecution execution = task.getExecution();
        String taskId = task.getId();
        logger.trace("completeTask of ManualHandling");
        logger.debug("taskId is: {}", taskId);
        try {
            TaskService taskService = execution.getProcessEngineServices().getTaskService();
            String responseValue = Objects.toString(taskService.getVariables(taskId).get("responseValue"), null);
            logger.debug("Received responseValue on completion: {}", responseValue);
            // Preserve the error recorded by the former Groovy listener when the response is missing.
            Objects.requireNonNull(responseValue, "Cannot invoke method substring() on null object");
            String responseValueForRainyDay = responseValue.substring(0, 1).toUpperCase() + responseValue.substring(1);
            logger.debug("ResponseValue to RainyDayHandler: {}", responseValueForRainyDay);
            execution.setVariable("responseValue", responseValueForRainyDay);
        } catch (BpmnError error) {
            logger.debug("BPMN exception: {}", error.getMessage());
            throw error;
        } catch (Exception ex) {
            throwManualTaskError(execution, ex);
        }
        logger.trace("Exit completeTask of ManualHandling");
    }

    public void prepareRequestsDBStatusUpdate(DelegateExecution execution, String requestStatus) {
        String method =
                getClass().getSimpleName() + ".prepareRequestsDBStatusUpdate(execution=" + execution.getId() + ")";
        logger.trace("prepareRequestsDBStatusUpdate of ManualHandling");
        try {
            Object requestId = execution.getVariable("msoRequestId");
            String payload = "\n"
                    + STATUS_UPDATE_PAYLOAD.formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(requestStatus));
            execution.setVariable("setUpdateDBstatusPayload", payload);
            logger.debug("Outgoing Update Mso Request Payload is: {}", payload);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2000, "Internal Error - Occured in" + method);
        }
        logger.trace("Exit prepareRequestsDBStatusUpdate of ManualHandling");
    }

    private static Map<String, String> taskVariables(DelegateExecution execution) {
        Map<String, String> variables = new HashMap<>();
        variables.put("type", "fallout");
        variables.put("nfRole", Objects.toString(execution.getVariable("vnfType"), null));
        variables.put("subscriptionServiceType", Objects.toString(execution.getVariable("serviceType"), null));
        variables.put("originalRequestId", Objects.toString(execution.getVariable("msoRequestId"), null));
        variables.put("originalRequestorId", Objects.toString(execution.getVariable("requestorId"), null));
        variables.put("errorSource", Objects.toString(execution.getVariable("failedActivity"), null));
        variables.put("errorCode", Objects.toString(execution.getVariable("errorCode"), null));
        variables.put("errorMessage", Objects.toString(execution.getVariable("errorText"), null));
        variables.put("buildingBlockName", Objects.toString(execution.getVariable("currentActivity"), null));
        variables.put("buildingBlockStep", Objects.toString(execution.getVariable("workStep"), null));
        variables.put("validResponses", Objects.toString(execution.getVariable("validResponses"), null));
        variables.put("description", "");
        variables.put("timeout", "");
        return variables;
    }

    private void throwManualTaskError(DelegateExecution execution, Exception exception) {
        String message = "Exception in createManualTask " + exception.getMessage();
        logger.debug(message);
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
    }

    public String getPrefix() {
        return Prefix;
    }

    public void setPrefix(String prefix) {
        this.Prefix = prefix;
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public JsonUtils getJsonUtils() {
        return jsonUtils;
    }

    public void setJsonUtils(JsonUtils jsonUtils) {
        this.jsonUtils = jsonUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ManualHandling().preProcessRequest(execution);
        }
    }

    public static final class PreparePendingManualTask implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ManualHandling().prepareRequestsDBStatusUpdate(execution, "PENDING_MANUAL_TASK");
        }
    }

    public static final class PrepareInProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ManualHandling().prepareRequestsDBStatusUpdate(execution, "IN_PROGRESS");
        }
    }

    public static final class ProcessJavaError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().processJavaException(execution);
        }
    }

    public static final class CreateTask implements TaskListener {
        @Override
        public void notify(DelegateTask task) {
            new ManualHandling().setTaskVariables(task);
        }
    }

    public static final class CompleteTask implements TaskListener {
        @Override
        public void notify(DelegateTask task) {
            new ManualHandling().completeTask(task);
        }
    }
}
