/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2019 Huawei Technologies Co., Ltd. All rights reserved.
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
package org.onap.so.bpmn.infrastructure.scripts;

import static org.apache.commons.lang3.StringUtils.isBlank;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.db.request.beans.OrchestrationTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class HandleOrchestrationTask extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(HandleOrchestrationTask.class);
    private static final ObjectMapper mapper = new ObjectMapper();

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private Collection<?> supportedMethod = new ArrayList<>(List.of("GET", "POST", "PUT"));
    private Collection<?> validStatus = new ArrayList<>(List.of(200, 201));

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("Start preProcessRequest");
        String method = Objects.toString(execution.getVariable("method"), null);
        if (!supportedMethod.contains(method)) {
            throwWorkflowError(execution, "Method: " + method + " is not supported");
        }
        String taskId = Objects.toString(execution.getVariable("taskId"), null);
        requireValue(execution, taskId, "taskId is empty");

        String dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.requestDb.endpoint", execution);
        String orchestrationTaskEndpoint = dbAdapterEndpoint + "/orchestrationTask/";
        if (!"POST".equals(method)) {
            orchestrationTaskEndpoint += taskId;
        }
        execution.setVariable("url", orchestrationTaskEndpoint);
        logger.debug("DB Adapter Endpoint is: {}", orchestrationTaskEndpoint);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("content-type", "application/json");
        headers.put("Authorization", UrnPropertiesReader.getSoBasicAuthHeader(execution));
        execution.setVariable("headerMap", headers);

        String payload = "";
        if ("POST".equals(method) || "PUT".equals(method)) {
            payload = mutationPayload(execution, taskId);
            logger.debug("Outgoing payload is \n{}", payload);
        }
        execution.setVariable("payload", payload);
        logger.debug("End preProcessRequest");
    }

    private String mutationPayload(DelegateExecution execution, String taskId) {
        String requestId = Objects.toString(execution.getVariable("requestId"), null);
        requireValue(execution, requestId, "requestId is empty");
        String taskName = Objects.toString(execution.getVariable("taskName"), null);
        requireValue(execution, taskName, "task name is empty");
        String taskStatus = Objects.toString(execution.getVariable("taskStatus"), null);
        requireValue(execution, taskStatus, "task status is empty");
        String isManual = Objects.toString(execution.getVariable("isManual"), null);
        requireValue(execution, isManual, "isManual is empty");

        OrchestrationTask task = new OrchestrationTask();
        task.setTaskId(taskId);
        task.setRequestId(requestId);
        task.setName(taskName);
        task.setStatus(taskStatus);
        task.setIsManual(isManual);
        task.setCreatedTime(new Date());
        task.setParams(Objects.toString(execution.getVariable("paramJson"), null));
        try {
            return mapper.writeValueAsString(task);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize orchestration task", ex);
        }
    }

    public void postProcess(DelegateExecution execution) {
        Number rawStatus = (Number) execution.getVariable("statusCode");
        Integer statusCode = rawStatus == null ? null : rawStatus.intValue();
        String response = Objects.toString(execution.getVariable("response"), null);
        logger.debug("statusCode: {}", statusCode);
        logger.debug("response: {}", response);
        if (!validStatus.contains(statusCode)) {
            throwWorkflowError(execution, "Error in sending orchestrationTask request. \nstatusCode: " + statusCode
                    + "\nresponse: " + response);
        }
    }

    private void requireValue(DelegateExecution execution, String value, String message) {
        if (isBlank(value)) {
            throwWorkflowError(execution, message);
        }
    }

    private void throwWorkflowError(DelegateExecution execution, String message) {
        logger.debug(message);
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public Object getSupportedMethod() {
        return supportedMethod;
    }

    public void setSupportedMethod(Object supportedMethod) {
        this.supportedMethod = (Collection<?>) supportedMethod;
    }

    public Object getValidStatus() {
        return validStatus;
    }

    public void setValidStatus(Object validStatus) {
        this.validStatus = (Collection<?>) validStatus;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new HandleOrchestrationTask().preProcessRequest(execution);
        }
    }

    public static final class PostProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new HandleOrchestrationTask().postProcess(execution);
        }
    }
}
