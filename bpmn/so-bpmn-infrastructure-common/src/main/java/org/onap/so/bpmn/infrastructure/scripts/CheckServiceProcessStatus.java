/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (c) 2019, CMCC Technologies Co., Ltd.
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
 *
 * Licensed under the Apache License, Version 2.0 (the "License")
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.infrastructure.scripts;

import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.so.db.request.beans.OperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.concurrent.TimeUnit;
import static org.apache.commons.lang3.StringUtils.isBlank;

public class CheckServiceProcessStatus extends AbstractServiceTaskProcessor {

    private String prefix = "CSPS_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private RequestDBUtil requestDBUtil = new RequestDBUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private AAIResourcesClient client = getAAIClient();

    private static final Logger logger = LoggerFactory.getLogger(CheckServiceProcessStatus.class);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + "CheckServiceProcessStatus preProcessRequest Start");
        execution.setVariable("prefix", prefix);

        String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
        String operationId = stringVariable(execution, "operationId");
        String parentServiceInstanceId = stringVariable(execution, "parentServiceInstanceId");
        String parentOperationId = stringVariable(execution, "parentOperationId");

        if (isBlank(serviceInstanceId) || isBlank(operationId)) {
            String msg = "Exception in" + prefix + "preProcessRequest: Input serviceInstanceId or operationId is null";
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        }

        if (isBlank(parentServiceInstanceId) || isBlank(parentOperationId)) {
            execution.setVariable("isNeedUpdateParentStatus", false);
        }

        String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
        if (isBlank(globalSubscriberId)) {
            execution.setVariable("globalSubscriberId", "5GCustomer");
        }

        // serviceType: type of service
        String serviceType = stringVariable(execution, "processServiceType");
        if (isBlank(serviceType)) {
            execution.setVariable("processServiceType", "service");
        }

        // operationType: type of service
        String operationType = stringVariable(execution, "operationType");
        if (isBlank(operationType)) {
            execution.setVariable("operationType", "CREATE");
        }

        // successConditions: processing end success conditions
        List<String> successConditions = conditionList(execution, "successConditions");

        // errorConditions: processing end error conditions
        List<String> errorConditions = conditionList(execution, "errorConditions");

        if ((successConditions == null || successConditions.isEmpty())
                && (errorConditions == null || errorConditions.isEmpty())) {
            String msg = "Exception in" + prefix + "preProcessRequest: conditions is null";
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        } else {
            for (int i = 0; i < successConditions.size(); i++) {
                String condition = successConditions.get(i);
                successConditions.set(i, condition.toLowerCase());
            }
            for (int i = 0; i < errorConditions.size(); i++) {
                String condition = errorConditions.get(i);
                errorConditions.set(i, condition.toLowerCase());
            }
        }

        execution.setVariable("startTime", System.currentTimeMillis());

        String initProgress = stringVariable(execution, "initProgress");

        if (isBlank(initProgress)) {
            execution.setVariable("initProgress", 0);
        }

        String endProgress = stringVariable(execution, "endProgress");

        if (isBlank(endProgress)) {
            execution.setVariable("endProgress", 100);
        }

        execution.setVariable("progress", 0);
        logger.debug(prefix + "preProcessRequest Exit");
    }

    /**
     * check service status through request operation id, update operation status
     */
    public void preCheckServiceStatusReq(DelegateExecution execution) {
        logger.trace(prefix + "preCheckServiceStatusReq Start");
        String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
        String operationId = stringVariable(execution, "operationId");
        requestDBUtil.getOperationStatus(execution, serviceInstanceId, operationId);
        logger.trace(prefix + "preCheckServiceStatusReq Exit");
    }

    /**
     * handle service status, if service status is finished or error, set the service status
     *
     * @param execution
     */
    public void handlerServiceStatusResp(DelegateExecution execution) {
        logger.trace(prefix + "handlerServiceStatusResp Start");
        String msg;
        try {
            Integer dbResponseCode = intVariable(execution, "dbResponseCode");
            if (dbResponseCode != null && dbResponseCode >= 200 && dbResponseCode < 400) {
                String dbResponse = stringVariable(execution, "dbResponse");
                String dbResponseJson = JsonUtils.xml2json(dbResponse);

                String result = JsonUtils.getJsonValue(dbResponseJson,
                        "Envelope.Body.getServiceOperationStatusResponse.return.result");

                if (isSuccessCompleted(execution, result)) {

                    handlerSuccess(execution, result);
                    execution.setVariable("isAllFinished", "true");

                    logger.debug(prefix + "handlerServiceStatusResp: service success finished, dbResponse_result: "
                            + result);

                } else if (isErrorCompleted(execution, result)) {

                    handlerError(execution, result);
                    execution.setVariable("isAllFinished", "true");

                    logger.debug(
                            prefix + "handlerServiceStatusResp: service error finished, dbResponse_result: " + result);

                } else {
                    String progress = JsonUtils.getJsonValue(dbResponseJson,
                            "Envelope.Body.getServiceOperationStatusResponse.return.progress");

                    String oldProgress = stringVariable(execution, "progress");

                    if (Objects.equals(progress, oldProgress)) {
                        execution.setVariable("isNeedUpdateDB", false);
                    } else {
                        execution.setVariable("progress", progress);
                        execution.setVariable("isNeedUpdateDB", true);
                    }
                    execution.setVariable("isAllFinished", "false");
                    TimeUnit.SECONDS.sleep(10);
                }
            } else {
                execution.setVariable("isAllFinished", "false");
                // todo: retry
                TimeUnit.MILLISECONDS.sleep(10);
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in " + prefix + "handlerServiceStatusResp: " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.trace(prefix + "handlerServiceStatusResp Exit");
    }

    public void timeWaitDelay(DelegateExecution execution) {

        Long startTime = longVariable(execution, "startTime");
        Long timeOut = longVariable(execution, "timeOut");

        timeOut = timeOut == null ? 3 * 60 * 60 * 1000L : timeOut;

        if (System.currentTimeMillis() - startTime > timeOut) {

            handlerTimeOut(execution);
            execution.setVariable("isTimeOut", "YES");

        } else {
            execution.setVariable("isTimeOut", "NO");
        }
    }

    private void handlerTimeOut(DelegateExecution execution) {

        Map<String, Object> paramMap = parameterMap(execution, "timeOutParamMap");

        handlerProcess(execution, "error", paramMap, "error", "with timeout");
    }

    private void handlerSuccess(DelegateExecution execution, String result) {

        Map<String, Object> paramMap = parameterMap(execution, "successParamMap");

        handlerProcess(execution, result, paramMap, "deactivated", "success");
    }

    private void handlerError(DelegateExecution execution, String result) {

        Map<String, Object> paramMap = parameterMap(execution, "errorParamMap");

        handlerProcess(execution, result, paramMap, "error", "with error");
    }

    private void handlerProcess(DelegateExecution execution, String result, Map<String, Object> paramMap, String status,
            String msg) {

        if (paramMap != null) {
            for (Map.Entry<String, Object> entry : paramMap.entrySet()) {
                execution.setVariable(entry.getKey(), entry.getValue());
            }
        }

        if (isBlank(stringVariable(execution, "operationStatus"))) {
            execution.setVariable("operationStatus", result);
        }

        if (isBlank(stringVariable(execution, "operationContent"))) {
            String operationContent = stringVariable(execution, "processServiceType") + " "
                    + stringVariable(execution, "operationType") + " operation finished " + msg;
            execution.setVariable("operationContent", operationContent);
        }

        if (isBlank(stringVariable(execution, "orchestrationStatus"))) {
            execution.setVariable("orchestrationStatus", status);
        }

    }

    /**
     * judge if the service processing success finished
     */
    private boolean isSuccessCompleted(DelegateExecution execution, String result) {

        // successConditions: processing end success conditions
        List<String> successConditions = conditionList(execution, "successConditions");

        result = result.toLowerCase();
        return successConditions.contains(result);
    }

    /**
     * judge if the service processing error finished
     */
    private boolean isErrorCompleted(DelegateExecution execution, String result) {

        // errorConditions: processing end error conditions
        List<String> errorConditions = conditionList(execution, "errorConditions");

        result = result.toLowerCase();
        return errorConditions.contains(result);
    }

    public void preUpdateOperationProgress(DelegateExecution execution) {
        logger.trace(prefix + "prepareUpdateOperationStatus Start");

        Integer progress = intVariable(execution, "progress");
        Integer initProgress = intVariable(execution, "initProgress");
        Integer endProgress = intVariable(execution, "endProgress");

        // Match Groovy decimal arithmetic before truncating to an integer.
        int resProgress = (int) ((100L * initProgress + (long) (endProgress - initProgress) * progress) / 100);

        String operationType = stringVariable(execution, "operationType");
        String operationContent = stringVariable(execution, "processServiceType") + " " + operationType
                + " operation processing " + resProgress;

        // update status creating
        OperationStatus status = new OperationStatus();
        status.setServiceId(stringVariable(execution, "parentServiceInstanceId"));
        status.setOperationId(stringVariable(execution, "parentOperationId"));
        status.setOperation(operationType);
        status.setResult("processing");
        status.setProgress(Integer.toString(resProgress));
        status.setOperationContent(operationContent);
        status.setUserId(stringVariable(execution, "globalSubscriberId"));

        requestDBUtil.prepareUpdateOperationStatus(execution, status);
        logger.trace(prefix + "prepareUpdateOperationStatus Exit");
    }

    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static Integer intVariable(DelegateExecution execution, String name) {
        Object value = execution.getVariable(name);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return value == null ? null : Integer.valueOf(value.toString().trim());
    }

    private static Long longVariable(DelegateExecution execution, String name) {
        Object value = execution.getVariable(name);
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return value == null ? null : Long.valueOf(value.toString().trim());
    }

    @SuppressWarnings("unchecked")
    private static List<String> conditionList(DelegateExecution execution, String name) {
        return (List<String>) execution.getVariable(name);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parameterMap(DelegateExecution execution, String name) {
        return (Map<String, Object>) execution.getVariable(name);
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public RequestDBUtil getRequestDBUtil() {
        return requestDBUtil;
    }

    public void setRequestDBUtil(RequestDBUtil requestDBUtil) {
        this.requestDBUtil = requestDBUtil;
    }

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    public AAIResourcesClient getClient() {
        return client;
    }

    public void setClient(AAIResourcesClient client) {
        this.client = client;
    }

    public static final class PreCheckServiceStatusReq implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CheckServiceProcessStatus().preCheckServiceStatusReq(execution);
        }
    }

    public static final class HandlerServiceStatusResp implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CheckServiceProcessStatus().handlerServiceStatusResp(execution);
        }
    }

    public static final class TimeWaitDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CheckServiceProcessStatus().timeWaitDelay(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CheckServiceProcessStatus().preProcessRequest(execution);
        }
    }

    public static final class PreUpdateOperationProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CheckServiceProcessStatus().preUpdateOperationProgress(execution);
        }
    }
}
