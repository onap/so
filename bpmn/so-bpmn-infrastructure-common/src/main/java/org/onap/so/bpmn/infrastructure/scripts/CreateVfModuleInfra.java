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

package org.onap.so.bpmn.infrastructure.scripts;

import org.onap.so.logger.LoggingAnchor;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.codehaus.groovy.runtime.InvokerHelper;

public class CreateVfModuleInfra extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(CreateVfModuleInfra.class);

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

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

    /**
     * Validates the request message and sets up the workflow.
     * @param execution the execution
     */
    public void preProcessRequest(DelegateExecution execution) {
        String prefix = "CVFMI_";
        execution.setVariable("CVFMI_sentSyncResponse", false);
        execution.setVariable("prefix", prefix);
        execution.setVariable("isVidRequest", "false");

        Object rollbackData = execution.getVariable("RollbackData");
        execution.setVariable("RollbackData", rollbackData == null ? new RollbackData() : rollbackData);
        Object debugEnabled = execution.getVariable("isDebugLogEnabled");
        setBasicDBAuthHeader(execution, debugEnabled);
        Object incomingRequest = execution.getVariable("bpmnRequest");
        logger.debug("CreateVfModule Infra incoming Request: {}", incomingRequest);

        try {
            Map<String, Object> request = MAPPER.readValue((String) incomingRequest, new TypeReference<Map<String, Object>>() {});
            Map<?, ?> details = childMap(request, "requestDetails");
            Map<?, ?> requestInfo = childMap(details, "requestInfo");
            Map<?, ?> parameters = childMap(details, "requestParameters");
            Map<?, ?> cloud = (Map<?, ?>) details.get("cloudConfiguration");
            Map<?, ?> subscriber = childMap(details, "subscriberInfo");

            execution.setVariable(prefix + "serviceInstanceId", execution.getVariable("serviceInstanceId"));
            execution.setVariable(prefix + "vnfId", execution.getVariable("vnfId"));
            execution.setVariable("isVidRequest", "true");
            Object vnfName = "";
            Object serviceModelVersion = "";
            String serviceModelInfo = null;
            String vnfModelInfo = null;
            List<?> relatedInstances = (List<?>) details.get("relatedInstanceList");
            if (relatedInstances != null) {
                for (Object entry : relatedInstances) {
                    Map<?, ?> related = childMap((Map<?, ?>) entry, "relatedInstance");
                    Map<?, ?> model = childMap(related, "modelInfo");
                    if ("service".equals(model.get("modelType"))) {
                        serviceModelVersion = model.get("modelVersion");
                        serviceModelInfo = MAPPER.writeValueAsString(model);
                    }
                    if ("vnf".equals(model.get("modelType"))) {
                        vnfName = valueOrDefault(related.get("instanceName"), "");
                        vnfModelInfo = MAPPER.writeValueAsString(model);
                    }
                }
            }

            execution.setVariable(prefix + "vnfName", vnfName);
            execution.setVariable(prefix + "asdcServiceModelVersion", serviceModelVersion);
            execution.setVariable(prefix + "serviceModelInfo", serviceModelInfo);
            execution.setVariable(prefix + "vnfModelInfo", vnfModelInfo);
            execution.setVariable(prefix + "vnfType", execution.getVariable("vnfType"));
            execution.setVariable(prefix + "vfModuleId", execution.getVariable("vfModuleId"));
            execution.setVariable(prefix + "volumeGroupId", execution.getVariable("volumeGroupId"));

            Map<String, String> userParams = new LinkedHashMap<>();
            List<?> requestParams = (List<?>) parameters.get("userParams");
            if (requestParams != null) {
                for (Object entry : requestParams) {
                    Map<?, ?> param = (Map<?, ?>) entry;
                    userParams.put((String) param.get("name"), String.valueOf(param.get("value")));
                }
            }
            execution.setVariable(prefix + "vfModuleInputParams", userParams);
            execution.setVariable(prefix + "isBaseVfModule",
                    String.valueOf(Boolean.TRUE.equals(execution.getVariable("isBaseVfModule"))));
            Object requestId = execution.getVariable("mso-request-id");
            execution.setVariable(prefix + "requestId", requestId);
            execution.setVariable(prefix + "vfModuleModelInfo", MAPPER.writeValueAsString(details.get("modelInfo")));
            execution.setVariable("disableRollback", requestInfo.get("suppressRollback"));
            execution.setVariable(prefix + "vfModuleName", valueOrDefault(requestInfo.get("instanceName"), null));
            execution.setVariable(prefix + "serviceId", valueOrDefault(parameters.get("serviceId"), ""));
            execution.setVariable(prefix + "usePreload", parameters.get("usePreload"));
            execution.setVariable(prefix + "aLaCarte", true);
            execution.setVariable(prefix + "lcpCloudRegionId", cloud.get("lcpCloudRegionId"));
            execution.setVariable(prefix + "cloudOwner", cloud.get("cloudOwner"));
            execution.setVariable(prefix + "tenantId", cloud.get("tenantId"));
            execution.setVariable(prefix + "globalSubscriberId", valueOrDefault(subscriber.get("globalSubscriberId"), ""));
            execution.setVariable(prefix + "sdncVersion", "1702");
            execution.setVariable("CreateVfModuleInfraSuccessIndicator", false);
            execution.setVariable("RollbackCompleted", false);
            execution.setVariable("isDebugLogEnabled", debugEnabled);

            Object source = requestInfo.get("source");
            execution.setVariable("CVFMI_source", source);
            String requestInfoXml = """
                    <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                        <request-id>%s</request-id>
                        <action>CREATE</action>
                        <source>%s</source>
                    </request-info>""".formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source));
            execution.setVariable("CVFMI_requestInfo", requestInfoXml);
            execution.setVariable("CVFMI_originalWorkflowException", null);
            String newVfModuleId = UUID.randomUUID().toString();
            execution.setVariable("newVfModuleId", newVfModuleId);
            execution.setVariable(prefix + "vfModuleId", newVfModuleId);
        } catch (BpmnError error) {
            throw error;
        } catch (JsonProcessingException e) {
            logger.debug("Request is not in JSON format.");
            exceptionUtil.buildAndThrowWorkflowException(execution, 400, "Internal Error - During PreProcessRequest");
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    " Exception Encountered - \n" + e.getMessage(), "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 400, "Internal Error - During PreProcessRequest");
        }
    }

    private static Map<?, ?> childMap(Map<?, ?> parent, String key) {
        Object value = parent.get(key);
        return value == null ? Map.of() : (Map<?, ?>) value;
    }

    private static Object valueOrDefault(Object value, Object fallback) {
        return value == null || "".equals(value) ? fallback : value;
    };

    /**
     * Validates a workflow response.
     *
     * @param execution the execution
     * @param responseVar the execution variable in which the response is stored
     * @param responseCodeVar the execution variable in which the response code is stored
     * @param errorResponseVar the execution variable in which the error response is stored
     */
    public void validateWorkflowResponse(DelegateExecution execution, String responseVar, String responseCodeVar,
            String errorResponseVar) {
        SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
        // Retain the legacy dynamic signature for callers outside this BPMN.
        InvokerHelper.invokeMethod(sdncAdapterUtils, "validateSDNCResponse",
                new Object[] {execution, responseVar, responseCodeVar, errorResponseVar});
    }

    /**
     * Sends the empty, synchronous response back to the API Handler.
     *
     * @param execution the execution
     */
    public void sendResponse(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".sendResponse(" + "execution=" + execution.getId() + ")";

        logger.trace("Started " + method);

        try {
            String requestInfo = (String) execution.getVariable("CVFMI_requestInfo");
            String requestId = (String) execution.getVariable("CVFMI_requestId");

            // RESTResponse (for API Handler (APIH) Reply Task)
            String newVfModuleId = (String) execution.getVariable("newVfModuleId");
            String synchResponse = "{\"requestReferences\":{\"instanceId\":\"%s\",\"requestId\":\"%s\"}}"
                    .formatted(newVfModuleId, requestId);

            sendWorkflowResponse(execution, 200, synchResponse);

            execution.setVariable("CVFMI_sentSyncResponse", true);
            logger.debug("CreateVfModule Infra Response: " + synchResponse);
            logger.trace("Finished " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Encountered ", "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Error in sendResponse(): " + e.getMessage());
        }
    }

    /**
     *
     * @param execution the execution
     */
    public void postProcessResponse(DelegateExecution execution) {
        logger.trace("STARTED PostProcessResponse Process");
        try {
            String requestInfo = (String) execution.getVariable("CVFMI_requestInfo");
            Object action = utils.getNodeText(requestInfo, "action");

            logger.debug("requestInfo is: " + requestInfo);
            logger.debug("action is: " + action);

            String payload =
                    """
                <aetgt:MsoCompletionRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                    xmlns:ns="http://org.onap/so/request/types/v1"
                    xmlns:ns8="http://org.onap/so/workflow/schema/v1">
                    <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                        %s
                    </request-info>
                    <ns8:status-message>Vf Module has been created successfully.</ns8:status-message>
                    <ns8:mso-bpel-name>BPMN</ns8:mso-bpel-name>
                </aetgt:MsoCompletionRequest>""".formatted(requestInfo);

            payload = utils.formatXml(payload);
            execution.setVariable("CVFMI_SuccessFlag", true);
            execution.setVariable("CVFMI_msoCompletionRequest", payload);
            logger.debug("CreateVfModuleInfra completion request: " + payload);
            logger.debug("Outgoing MsoCompletionRequest: \n" + payload);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing PostProcessResponse - " + "\n", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            execution.setVariable("CVFMI_ErrorResponse", "Error Occured during PostProcessResponse Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED PostProcessResponse Process");
    }

    /**
     * Validates the request, request id and service instance id. If a problem is found, a WorkflowException is
     * generated and an MSOWorkflowException event is thrown. This method also sets up the log context for the workflow.
     *
     * @param execution the execution
     * @return the validated request
     */
    public String validateInfraRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".validateInfraRequest(" + "execution=" + execution.getId() + ")";

        logger.trace("Started " + method);

        String processKey = getProcessKey(execution);
        String prefix = (String) execution.getVariable("prefix");

        if (prefix == null) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, processKey + " prefix is null");
        }

        try {
            String request = (String) execution.getVariable(prefix + "Request");

            if (request == null) {
                request = (String) execution.getVariable(processKey + "Request");

                if (request == null) {
                    request = (String) execution.getVariable("bpmnRequest");
                }

                setVariable(execution, processKey + "Request", null);
                setVariable(execution, "bpmnRequest", null);
                setVariable(execution, prefix + "Request", request);
            }

            if (request == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002, processKey + " request is null");
            }

            logger.debug("CreateVfModule incoming request: " + request);
            logger.debug("Incoming message: " + System.lineSeparator() + request);
            logger.trace("Finished " + method);
            return request;
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Invalid Message");
            return null;
        }
    }

    public void prepareUpdateInfraRequest(DelegateExecution execution) {
        logger.trace("STARTED prepareUpdateInfraRequest Process");
        try {

            String requestInfo = (String) execution.getVariable("CVFMI_requestInfo");
            Object requestId = utils.getNodeText(requestInfo, "request-id");
            String vnfId = (String) execution.getVariable("CVFMI_vnfId");
            String vfModuleId = (String) execution.getVariable("CVFMI_vfModuleId");
            // vfModuleName may be generated by DoCreateVfModule subprocess if it is not specified on the input
            String vfModuleName = (String) execution.getVariable("CVFMI_vfModuleName");

            String dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint",execution);
            execution.setVariable("CVFMI_dbAdapterEndpoint", dbAdapterEndpoint);
            logger.debug("DB Adapter Endpoint is: " + dbAdapterEndpoint);

            String payload =
                """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                    xmlns:ns="http://org.onap.so/requestsdb">
                    <soapenv:Header/>
                    <soapenv:Body>
                        <ns:updateInfraRequest xmlns:ns="http://org.onap.so/requestsdb">
                            <requestId>%s</requestId>
                            <lastModifiedBy>BPMN</lastModifiedBy>
                            <statusMessage>VF Module successfully created</statusMessage>
                            <responseBody></responseBody>
                            <requestStatus>COMPLETE</requestStatus>
                            <progress>100</progress>
                            <vnfOutputs>&lt;vnf-outputs xmlns="http://org.onap/so/infra/vnf-request/v1" xmlns:aetgt="http://org.onap/so/infra/vnf-request/v1" xmlns:rest="http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd"&gt;&lt;vnf-id&gt;%s&lt;/vnf-id&gt;&lt;vf-module-id&gt;%s&lt;/vf-module-id&gt;&lt;/vnf-outputs&gt;</vnfOutputs>
                            <vfModuleId>%s</vfModuleId>
                            <vfModuleName>%s</vfModuleName>
                        </ns:updateInfraRequest>
                    </soapenv:Body>
                </soapenv:Envelope>""".formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(vnfId), MsoUtils.xmlEscape(vfModuleId), MsoUtils.xmlEscape(vfModuleId), MsoUtils.xmlEscape(vfModuleName));

            payload = utils.formatXml(payload);
            execution.setVariable("CVFMI_updateInfraRequest", payload);
            logger.debug("Outgoing UpdateInfraRequest: \n" + payload);
            logger.debug("CreateVfModuleInfra Outgoing UpdateInfra Request: " + payload);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing prepareUpdateInfraRequest.", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            execution.setVariable("CVFMI_ErrorResponse", "Error Occurred during prepareUpdateInfraRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED prepareUpdateInfraRequest Process");
    }

    /**
     * Builds a "FalloutHandler" request and stores it in the specified execution variable.
     *
     * @param execution the execution
     * @param resultVar the execution variable in which the result will be stored
     */
    public void falloutHandlerPrep(DelegateExecution execution, String resultVar) {
        String method = getClass().getSimpleName() + ".falloutHandlerPrep(" +
            "execution=" + execution.getId() +
            ", resultVar=" + resultVar +
            ")";

        logger.trace("Started " + method);

        try {
            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            String requestInformation = (String) execution.getVariable("CVFMI_requestInfo");
            int errorResponseCode = workflowException.getErrorCode();
            String errorResponseMsg = workflowException.getErrorMessage();
            String encErrorResponseMsg = "";
            if (errorResponseMsg != null) {
                encErrorResponseMsg = errorResponseMsg;
            }

            String content = """
                <aetgt:FalloutHandlerRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                    xmlns:reqtype="http://org.onap/so/request/types/v1"
                    xmlns:msoservtypes="http://org.onap/so/request/types/v1"
                    xmlns:structuredtypes="http://org.onap/so/structured/types/v1">
                    %s
                    <aetgt:WorkflowException>
                        <aetgt:ErrorMessage>%s</aetgt:ErrorMessage>
                        <aetgt:ErrorCode>%s</aetgt:ErrorCode>
                    </aetgt:WorkflowException>
                </aetgt:FalloutHandlerRequest>""".formatted(requestInformation, MsoUtils.xmlEscape(encErrorResponseMsg), MsoUtils.xmlEscape(errorResponseCode));

            logger.debug("CONTENT before translation: " + content);
            content = utils.formatXml(content);
            logger.debug(resultVar + " = " + System.lineSeparator() + content);
            logger.debug("CreateVfModuleInfra FallOutHander Request: " + content);
            execution.setVariable(resultVar, content);

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method , "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildWorkflowException(execution, 2000, "Internal Error");
        }
    }

    public void logAndSaveOriginalException(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".validateRollbackResponse(" + "execution=" + execution.getId() + ")";
        logger.trace("Entered " + method);

        logWorkflowException(execution, "CreateVfModuleInfra caught an event");
        saveWorkflowException(execution, "CVFMI_originalWorkflowException");
    }

    public void validateRollbackResponse(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".validateRollbackResponse(" + "execution=" + execution.getId() + ")";
        logger.trace("Entered " + method);
        Object originalException = execution.getVariable("CVFMI_originalWorkflowException");
        execution.setVariable("WorkflowException", originalException);

        execution.setVariable("RollbackCompleted", true);

    }

    public void sendErrorResponse(DelegateExecution execution) {
        logger.trace("STARTED CreateVfModulenfra sendErrorResponse Process");
        try {
            Object sentSyncResponse = execution.getVariable("CVFMI_sentSyncResponse");
            if (Boolean.FALSE.equals(sentSyncResponse)) {
                WorkflowException wfex = (WorkflowException) execution.getVariable("WorkflowException");
                String response = exceptionUtil.buildErrorResponseXml(wfex);
                logger.debug(response);
                sendWorkflowResponse(execution, 500, response);
            } else {
                logger.debug("Not Sending Error Response.  Sync Response Already Sent");
            }

        } catch (Exception ex) {
            logger.debug("Error Occured in CreateVfModuleInfra sendErrorResponse Process " + ex.getMessage());
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in CreateVfModuleInfra sendErrorResponse Process");
        }
        logger.trace("COMPLETED CreateVfModuleInfra sendErrorResponse Process");
    }


    public static final class SendResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVfModuleInfra().sendResponse(execution);
        }
    }

    public static final class PrepareUpdateInfraRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVfModuleInfra().prepareUpdateInfraRequest(execution);
        }
    }

    public static final class PostProcessResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVfModuleInfra().postProcessResponse(execution);
        }
    }

    public static final class FalloutHandlerPrep implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVfModuleInfra().falloutHandlerPrep(execution, "CVFMI_FalloutHandlerRequest");
        }
    }

    public static final class SendErrorResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVfModuleInfra().sendErrorResponse(execution);
        }
    }

    public static final class SetSuccessIndicator implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("CreateVfModuleSuccessIndicator", true);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVfModuleInfra().preProcessRequest(execution);
        }
    }
}
