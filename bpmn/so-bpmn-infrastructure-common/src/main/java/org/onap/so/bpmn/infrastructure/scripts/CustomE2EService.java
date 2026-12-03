/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2018 CMCC. All rights reserved.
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

package org.onap.so.bpmn.infrastructure.scripts;

import static org.apache.commons.lang3.StringUtils.isBlank;

import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Request and response handling shared by custom E2E service workflows. */
public abstract class CustomE2EService extends AbstractServiceTaskProcessor {
    private static final String REQUEST_INFO = """
            <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                <request-id>%s</request-id>
                <action>%s</action>
                <source>%s</source>
            </request-info>""";
    private static final String FALLOUT_ERROR = """
            <aetgt:FalloutHandlerRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                        xmlns:ns="http://org.onap/so/request/types/v1"
                                        xmlns:wfsch="http://org.onap/so/workflow/schema/v1">
                %s
                %s
            </aetgt:FalloutHandlerRequest>""";
    private static final String WORKFLOW_ERROR = """
            <aetgt:WorkflowException xmlns:aetgt="http://org.onap/so/workflow/schema/v1">
                <aetgt:ErrorMessage>%s</aetgt:ErrorMessage>
                <aetgt:ErrorCode>%s</aetgt:ErrorCode>
            </aetgt:WorkflowException>""";
    private static final String SERVICE_OPERATION_STATUS = """
            <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                              xmlns:ns="http://org.onap.so/requestsdb">
                <soapenv:Header/>
                <soapenv:Body>
                    <ns:%s>
                        <serviceId>%s</serviceId>
                        <operationId>%s</operationId>
                        <operationType>%s</operationType>
                        <userId/>
                        <result>%s</result>
                        <operationContent>%s</operationContent>
                        <progress>%s</progress>
                        <reason>%s</reason>
                    </ns:%s>
                </soapenv:Body>
            </soapenv:Envelope>""";
    private static final String COMPLETION = """
            <aetgt:MsoCompletionRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                       xmlns:ns="http://org.onap/so/request/types/v1">
                %s
                %s
            </aetgt:MsoCompletionRequest>""";

    private final String action;
    private final String falloutProcessName;
    private final String falloutSource;
    private final Logger logger = LoggerFactory.getLogger(getClass());
    private String prefix;
    protected ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    protected CustomE2EService(String prefix, String action, String falloutProcessName, String falloutSource) {
        this.prefix = prefix;
        this.action = action;
        this.falloutProcessName = falloutProcessName;
        this.falloutSource = falloutSource;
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

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    protected static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    protected void storeCommonRequestDetails(DelegateExecution execution, String request) {
        String subscriber = requiredValue(execution, request, "requestDetails.subscriberInfo.globalSubscriberId",
                "Input globalSubscriberId' is null");
        execution.setVariable("globalSubscriberId", subscriber);
        execution.setVariable("source", JsonUtils.getJsonValue(request, "requestDetails.requestInfo.source"));
        execution.setVariable("serviceInstanceName", JsonUtils.getJsonValue(request, "requestDetails.requestInfo.instanceName"));
        execution.setVariable("disableRollback", JsonUtils.getJsonValue(request, "requestDetails.requestInfo.suppressRollback"));
        String productFamily = JsonUtils.getJsonValue(request, "requestDetails.requestInfo.productFamilyId");
        if (!isBlank(productFamily)) {
            execution.setVariable("productFamilyId", productFamily);
        }
    }

    protected String requiredValue(DelegateExecution execution, String request, String path, String message) {
        String value = JsonUtils.getJsonValue(request, path);
        if (isBlank(value)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, message);
        }
        return value;
    }

    protected void sendAcceptedResponse(DelegateExecution execution) {
        String operationId = stringVariable(execution, "operationId");
        sendWorkflowResponse(execution, 202, "{\"operationId\":\"%s\"}".formatted(operationId));
    }

    @Override
    public void sendSyncError(DelegateExecution execution) {
        try {
            Object stored = execution.getVariable("WorkflowException");
            WorkflowException error = stored instanceof WorkflowException ? (WorkflowException) stored : null;
            String message = error == null ? "Sending Sync Error." : error.getErrorMessage();
            sendWorkflowResponse(execution, 500, WORKFLOW_ERROR.formatted(XmlTool.encode(message), responseErrorCode(error)));
        } catch (Exception ex) {
            logger.debug("Sending sync error activity failed", ex);
        }
    }

    protected int responseErrorCode(WorkflowException error) {
        return 7000;
    }

    public void prepareCompletionRequest(DelegateExecution execution) {
        try {
            String requestInfo = requestInfo(execution, stringVariable(execution, "source"));
            String completion = XmlTool.normalize(COMPLETION.formatted(requestInfo, completionDetails(execution)));
            execution.setVariable(completionVariable(), completion);
            logger.debug("Success response to CompleteMsoProcess: {}", completion);
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, " Exception in prepareCompletion:" + ex.getMessage());
        }
    }

    protected abstract String completionDetails(DelegateExecution execution);

    protected abstract String completionVariable();

    protected void publishOperationStatus(DelegateExecution execution, String serviceId, String operationId,
            String operationContent) throws Exception {
        publishOperationStatus(execution, serviceId, operationId, operationContent, "updateServiceOperationStatus");
    }

    protected void publishOperationStatus(DelegateExecution execution, String serviceId, String operationId,
            String operationContent, String element) throws Exception {
        publishOperationStatus(execution, serviceId, operationId, action, operationContent, "processing", "0", "", element);
    }

    protected void publishOperationStatus(DelegateExecution execution, String serviceId, String operationId,
            String operationType, String operationContent, String result, String progress, String reason, String element)
            throws Exception {
        String endpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
        execution.setVariable("CVFMI_dbAdapterEndpoint", endpoint);
        String request = XmlTool.normalize(SERVICE_OPERATION_STATUS.formatted(element, XmlTool.encode(serviceId),
                XmlTool.encode(operationId), XmlTool.encode(operationType), XmlTool.encode(result),
                XmlTool.encode(operationContent), XmlTool.encode(progress), XmlTool.encode(reason), element));
        execution.setVariable("CVFMI_updateServiceOperStatusRequest", request);
        logger.debug("Outgoing updateServiceOperStatusRequest: {}", request);
    }

    protected void reportStatusPreparationError(DelegateExecution execution, Exception exception) {
        logger.error("Exception occurred preparing the service operation status", exception);
        execution.setVariable("CVFMI_ErrorResponse",
                "Error Occurred during prepareInitServiceOperationStatus Method:\n" + exception.getMessage());
    }

    public void prepareFalloutRequest(DelegateExecution execution) {
        try {
            WorkflowException error = (WorkflowException) execution.getVariable("WorkflowException");
            if (error == null) {
                throw new IllegalStateException("Cannot invoke method toString() on null object");
            }
            logger.debug("Input Workflow Exception: {}", error);
            String requestInfo = requestInfo(execution, stringVariable(execution, "source"));
            execution.setVariable("falloutRequest", exceptionUtil.processMainflowsBPMNException(execution, requestInfo));
        } catch (Exception ex) {
            String message = "  Bpmn error encountered in " + falloutProcessName
                    + " flow. FalloutHandlerRequest,  buildErrorResponse() - " + ex.getMessage();
            String error = WORKFLOW_ERROR.formatted(XmlTool.encode(message), 7000);
            execution.setVariable("falloutRequest", FALLOUT_ERROR.formatted(requestInfo(execution, falloutSource), error));
        }
    }

    private String requestInfo(DelegateExecution execution, String source) {
        return REQUEST_INFO.formatted(XmlTool.encode(stringVariable(execution, "msoRequestId")), action, XmlTool.encode(source));
    }
}
