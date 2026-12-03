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
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

public class DeleteVfModuleInfra extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(DeleteVfModuleInfra.class);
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
     * Initialize the flow's variables.
     *
     * @param execution The flow's execution instance.
     */
    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", "DELVfModI_");
        execution.setVariable("DELVfModI_requestInfo", null);
        execution.setVariable("DELVfModI_requestId", null);
        execution.setVariable("DELVfModI_source", null);
        execution.setVariable("DELVfModI_vnfInputs", null);
        execution.setVariable("DELVfModI_vnfId", null);
        execution.setVariable("DELVfModI_vfModuleId", null);
        execution.setVariable("DELVfModI_tenantId", null);
        execution.setVariable("DELVfModI_volumeGroupId", null);
        execution.setVariable("DELVfModI_vnfParams", null);
        execution.setVariable("DELVfModI_updateInfraRequest", null);
        execution.setVariable("DeleteVfModuleRequest", null);
        execution.setVariable("DeleteVfModuleSuccessIndicator", false);
    }

    /**
     * Process the incoming DELETE_VF_MODULE vnf-request.
     *
     * @param execution The flow's execution instance.
     */
    public void preProcessRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preProcessRequest(" + "execution=" + execution.getId() + ")";
        logger.trace("Entered " + method);
        execution.setVariable("isVidRequest", "false");
        initProcessVariables(execution);

        String prefix = (String) execution.getVariable("prefix");

        String incomingRequest = (String) execution.getVariable("bpmnRequest");
        Object isDebugLogEnabled = execution.getVariable("isDebugLogEnabled");

        logger.debug("Incoming Infra Request: " + incomingRequest);

        // check if request is xml or json
        try {
            Map<String, Object> reqMap = MAPPER.readValue(incomingRequest, new TypeReference<Map<String, Object>>() {});
            logger.debug(" Request is in JSON format.");

            String serviceInstanceId = (String) execution.getVariable("serviceInstanceId");
            logger.debug("serviceInstanceId is: " + serviceInstanceId);
            String vnfId = (String) execution.getVariable("vnfId");
            logger.debug("vnfId is: " + vnfId);
            String cloudConfiguration = jsonUtil.getJsonValue(incomingRequest, "requestDetails.cloudConfiguration");
            execution.setVariable("cloudConfiguration", cloudConfiguration);
            logger.debug("CloudConfiguration is: " + cloudConfiguration);
            String vfModuleModelInfo = jsonUtil.getJsonValue(incomingRequest, "requestDetails.modelInfo");

            execution.setVariable("vfModuleModelInfo", vfModuleModelInfo);
            logger.debug("VfModuleModelInfo is: " + vfModuleModelInfo);

            // This is aLaCarte flow, so aLaCarte flag is always on
            execution.setVariable("aLaCarte", true);

            VidUtils vidUtils = new VidUtils(this);

            String requestInXmlFormat =
                    vidUtils.createXmlVfModuleRequest(execution, reqMap, "DELETE_VF_MODULE", serviceInstanceId);

            logger.debug(" Request in XML format: " + requestInXmlFormat);

            setBasicDBAuthHeader(execution, isDebugLogEnabled);

            execution.setVariable(prefix + "Request", requestInXmlFormat);
            execution.setVariable(prefix + "vnfId", vnfId);
            execution.setVariable("isVidRequest", "true");

        } catch (JsonProcessingException je) {
            logger.debug(" Request is not in JSON format.");
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Internal Error - During PreProcess Request");

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), "Caught exception",
                    "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Internal Error - During PreProcess Request");
        }

        try {

            String request = validateRequest(execution);
            execution.setVariable("DeleteVfModuleRequest", request);
            logger.debug("DeleteVfModuleInfra Request: " + request);

            String requestInfo = getRequiredNodeXml(execution, request, "request-info");
            execution.setVariable("DELVfModI_requestInfo", requestInfo);
            execution.setVariable("DELVfModI_requestId", getRequiredNodeText(execution, requestInfo, "request-id"));
            execution.setVariable("DELVfModI_source", getNodeTextForce(requestInfo, "source"));

            String vnfInputs = getRequiredNodeXml(execution, request, "vnf-inputs");
            execution.setVariable("DELVfModI_vnfInputs", vnfInputs);
            execution.setVariable("DELVfModI_vnfId", getRequiredNodeText(execution, vnfInputs, "vnf-id"));
            execution.setVariable("DELVfModI_vfModuleId", getRequiredNodeText(execution, vnfInputs, "vf-module-id"));
            execution.setVariable("DELVfModI_vfModuleName", getNodeTextForce(vnfInputs, "vf-module-name"));
            execution.setVariable("DELVfModI_tenantId", getRequiredNodeText(execution, vnfInputs, "tenant-id"));
            execution.setVariable("DELVfModI_volumeGroupId", getNodeTextForce(vnfInputs, "volume-group-id"));

            Object vnfParams = utils.getNodeXml(request, "vnf-params");
            execution.setVariable("DELVfModI_vnfParams", vnfParams);

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in preProcessRequest(): " + e.getMessage());
        }
    }

    /**
     * Sends the "IN_PROGRESS" synchronous response.
     *
     * @param execution The flow's execution instance.
     */
    public void sendSynchResponse(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".sendResponse(" + "execution=" + execution.getId() + ")";
        Object isDebugLogEnabled = execution.getVariable("isDebugLogEnabled");
        logger.trace("Entered " + method);

        try {
            String requestInfo = (String) execution.getVariable("DELVfModI_requestInfo");
            String requestId = (String) execution.getVariable("DELVfModI_requestId");
            String progress = getNodeTextForce(requestInfo, "progress");
            if (progress.isEmpty()) {
                progress = "0";
            }
            String startTime = getNodeTextForce(requestInfo, "start-time");
            if (startTime.isEmpty()) {
                startTime = Long.toString(System.currentTimeMillis());
            }

            // RESTResponse (for API Handler (APIH) Reply Task)
            String vfModuleId = (String) execution.getVariable("DELVfModI_vfModuleId");
            String synchResponse = "{\"requestReferences\":{\"instanceId\":\"%s\",\"requestId\":\"%s\"}}"
                    .formatted(vfModuleId, requestId);

            logger.debug("DeleteVfModuleInfra Synch Response: " + synchResponse);
            sendWorkflowResponse(execution, 200, synchResponse);

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Error in sendResponse(): " + e.getMessage());
        }
    }

    /**
     * Currently passing the entire DELETE_VF_MODULE vnf-request to DoDeleteVfModule. "DeleteVfModuleRequest" is now
     * being set in preProcessRequest(). TBD: may want to eventually create a specific request that only contains the
     * needed fields.
     *
     * @param execution The flow's execution instance.
     */
    public void prepDoDeleteVfModule(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".prepDoDeleteVfModule(" + "execution=" + execution.getId() + ")";
        Object isDebugLogEnabled = execution.getVariable("isDebugLogEnabled");
        logger.trace("Entered " + method);

        try {

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in prepDoDeleteVfModule(): " + e.getMessage());
        }
    }

    /**
     * Prepare the DB update to add an entry for the Vf Module request.
     *
     * @param execution The flow's execution instance.
     */
    public void prepUpdateInfraRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".prepUpdateInfraRequest(" +
            "execution=" + execution.getId() +
            ")";
        Object isDebugLogEnabled = execution.getVariable("isDebugLogEnabled");
        logger.trace("Entered " + method);

        try {
            String requestId = (String) execution.getVariable("DELVfModI_requestId");
            String vnfId = (String) execution.getVariable("DELVfModI_vnfId");
            String vfModuleId = (String) execution.getVariable("DELVfModI_vfModuleId");
            String tenantId = (String) execution.getVariable("DELVfModI_tenantId");
            String volumeGroupId = (String) execution.getVariable("DELVfModI_volumeGroupId");

            String updateInfraRequest = """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                    xmlns:req="http://org.onap.so/requestsdb">
                    <soapenv:Header/>
                    <soapenv:Body>
                        <req:updateInfraRequest>
                            <requestId>%s</requestId>
                            <lastModifiedBy>BPMN</lastModifiedBy>
                            <requestStatus>COMPLETED</requestStatus>
                            <progress>100</progress>
                        </req:updateInfraRequest>
                    </soapenv:Body>
                </soapenv:Envelope>""".formatted(MsoUtils.xmlEscape(requestId));

            updateInfraRequest = utils.formatXml(updateInfraRequest);
            execution.setVariable("DELVfModI_updateInfraRequest", updateInfraRequest);
            logger.debug("Request for Update Infra Request:\n" + updateInfraRequest);

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Error in prepInfraRequest(): " + e.getMessage());
        }
    }

    /**
     * Builds a "CompletionHandler" request and stores it in the specified execution variable.
     *
     * @param execution the execution
     * @param resultVar the execution variable in which the result will be stored
     */
    public void completionHandlerPrep(DelegateExecution execution, String resultVar) {
        String method = getClass().getSimpleName() + ".completionHandlerPrep(" +
            "execution=" + execution.getId() +
            ", resultVar=" + resultVar +
            ")";
        Object isDebugLogEnabled = execution.getVariable("isDebugLogEnabled");
        logger.trace("Entered " + method);

        try {
            String request = (String) execution.getVariable("DeleteVfModuleRequest");
            Object requestInfo = utils.getNodeXml(request, "request-info", false);

            String content =
                    """
                <aetgt:MsoCompletionRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                    xmlns:ns="http://org.onap/so/request/types/v1"
                    xmlns:ns8="http://org.onap/so/workflow/schema/v1">
                    <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                        %s
                    </request-info>
                    <ns8:status-message>Vf Module has been deleted successfully.</ns8:status-message>
                    <ns8:mso-bpel-name>BPMN</ns8:mso-bpel-name>
                </aetgt:MsoCompletionRequest>""".formatted(requestInfo);

            content = utils.formatXml(content);
            logger.debug(resultVar + " = " + System.lineSeparator() + content);
            execution.setVariable(resultVar, content);

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2000, "Internal Error");
        }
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
        Object isDebugLogEnabled = execution.getVariable("isDebugLogEnabled");
        logger.trace("Entered " + method);

        try {
            String prefix = (String) execution.getVariable("prefix");
            String request = (String) execution.getVariable("DeleteVfModuleRequest");
            Object requestInfo = utils.getNodeXml(request, "request-info", false);
            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            int errorResponseCode = workflowException.getErrorCode();
            String errorResponseMsg = workflowException.getErrorMessage();
            String encErrorResponseMsg = "";
            if (errorResponseMsg != null) {
                encErrorResponseMsg = errorResponseMsg;
            }

            String content = """
                <sdncadapterworkflow:FalloutHandlerRequest xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1"
                    xmlns:reqtype="http://org.onap/so/request/types/v1"
                    xmlns:msoservtypes="http://org.onap/so/request/types/v1"
                    xmlns:structuredtypes="http://org.onap/so/structured/types/v1">
                    %s
                    <sdncadapterworkflow:WorkflowException>
                        <sdncadapterworkflow:ErrorMessage>%s</sdncadapterworkflow:ErrorMessage>
                        <sdncadapterworkflow:ErrorCode>%s</sdncadapterworkflow:ErrorCode>
                    </sdncadapterworkflow:WorkflowException>
                </sdncadapterworkflow:FalloutHandlerRequest>""".formatted(requestInfo, MsoUtils.xmlEscape(encErrorResponseMsg), MsoUtils.xmlEscape(errorResponseCode));
            content = utils.formatXml(content);
            logger.debug(resultVar + " = " + System.lineSeparator() + content);
            execution.setVariable(resultVar, content);

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildWorkflowException(execution, 2000, "Internal Error");
        }
    }

    public static final class SendSynchResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVfModuleInfra().sendSynchResponse(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVfModuleInfra().preProcessRequest(execution);
        }
    }

    public static final class PrepDoDeleteVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVfModuleInfra().prepDoDeleteVfModule(execution);
        }
    }

    public static final class SetSuccessIndicator implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("DeleteVfModuleInfraSuccessIndicator", true);
        }
    }

    public static final class CompletionHandlerPrep implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVfModuleInfra().completionHandlerPrep(execution, "DELVfModI_CompletionHandlerRequest");
        }
    }

    public static final class PrepUpdateInfraRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVfModuleInfra().prepUpdateInfraRequest(execution);
        }
    }

    public static final class FalloutHandlerPrep implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVfModuleInfra().falloutHandlerPrep(execution, "DELVfModI_FalloutHandlerRequest");
        }
    }
}
