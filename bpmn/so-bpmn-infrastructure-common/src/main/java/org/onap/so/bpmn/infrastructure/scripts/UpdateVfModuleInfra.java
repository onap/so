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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class UpdateVfModuleInfra extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(UpdateVfModuleInfra.class);

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    /**
     * Initialize the flow's variables.
     *
     * @param execution The flow's execution instance.
     */
    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", "UPDVfModI_");
        execution.setVariable("UPDVfModI_Request", null);
        execution.setVariable("UPDVfModI_requestInfo", null);
        execution.setVariable("UPDVfModI_requestId", null);
        execution.setVariable("UPDVfModI_source", null);
        execution.setVariable("UPDVfModI_vnfInputs", null);
        execution.setVariable("UPDVfModI_vnfId", null);
        execution.setVariable("UPDVfModI_vfModuleId", null);
        execution.setVariable("UPDVfModI_tenantId", null);
        execution.setVariable("UPDVfModI_volumeGroupId", null);
        execution.setVariable("UPDVfModI_vnfParams", null);
        execution.setVariable("UPDVfModI_updateInfraRequest", null);
        execution.setVariable("UpdateVfModuleSuccessIndicator", false);
    }

    /**
     * Check for missing elements in the received request.
     *
     * @param execution The flow's execution instance.
     */
    public void preProcessRequest(DelegateExecution execution) {
        String prefix = "UPDVfModI_";
        initProcessVariables(execution);
        Object incomingRequest = execution.getVariable("bpmnRequest");
        logger.debug("Incoming Infra Request: {}", incomingRequest);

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
            execution.setVariable("UpdateVfModuleInfraSuccessIndicator", false);

            Object source = requestInfo.get("source");
            execution.setVariable(prefix + "source", source);
            String requestInfoXml = """
                    <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                        <request-id>%s</request-id>
                        <action>UPDATE</action>
                        <source>%s</source>
                    </request-info>""".formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source));
            execution.setVariable(prefix + "requestInfo", requestInfoXml);
        } catch (JsonProcessingException e) {
            logger.debug("Request is not in JSON format.");
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000, "Invalid request format");
        } catch (Exception e) {
            logger.error("{} {} Exception Encountered", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000, e.getMessage());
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
     * Prepare and send the sychronous response for this flow.
     *
     * @param execution The flow's execution instance.
     */
    public void sendSynchResponse(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".sendSynchResponse(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered {}", method);

        try {
            String requestInfo = (String) execution.getVariable("UPDVfModI_requestInfo");
            String requestId = (String) execution.getVariable("UPDVfModI_requestId");
            String progress = getNodeTextForce(requestInfo, "progress");
            if (progress.isEmpty()) {
                progress = "0";
            }
            String startTime = getNodeTextForce(requestInfo, "start-time");
            if (startTime.isEmpty()) {
                startTime = Long.toString(System.currentTimeMillis());
            }

            // RESTResponse (for API Handler (APIH) Reply Task)
            String vfModuleId = (String) execution.getVariable("vfModuleId");
            String synchResponse = "{\"requestReferences\":{\"instanceId\":\"%s\",\"requestId\":\"%s\"}}"
                    .formatted(vfModuleId, requestId);

            sendWorkflowResponse(execution, 200, synchResponse);

            logger.trace("Exited {}", method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Error in sendResponse(): " + e.getMessage());
        }
    }

    /**
     * Prepare the Request for invoking the DoUpdateVfModule subflow.
     *
     * NOTE: Currently, the method just logs passing through as the incoming Request to this main flow is used as the
     * Request to the DoUpdateVfModule subflow. No preparation processing is necessary.
     *
     * @param execution The flow's execution instance.
     */
    public void prepDoUpdateVfModule(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".prepDoUpdateVfModule(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered {}", method);

        try {

            logger.trace("Exited {}", method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in prepDoUpdateVfModule(): " + e.getMessage());
        }
    }

    /**
     * Prepare the Request for updating the DB for this Infra Request.
     *
     * @param execution The flow's execution instance.
     */
    public void prepUpdateInfraRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".prepUpdateInfraRequest(" +
            "execution=" + execution.getId() +
            ")";

        logger.trace("Entered {}", method);

        try {
            String requestId = (String) execution.getVariable("UPDVfModI_requestId");
            String vnfId = (String) execution.getVariable("UPDVfModI_vnfId");
            String vfModuleId = (String) execution.getVariable("UPDVfModI_vfModuleId");
            String tenantId = (String) execution.getVariable("UPDVfModI_tenantId");
            String volumeGroupId = (String) execution.getVariable("UPDVfModI_volumeGroupId");

            String updateInfraRequest = """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                    xmlns:req="http://org.onap.so/requestsdb">
                    <soapenv:Header/>
                    <soapenv:Body>
                        <req:updateInfraRequest>
                            <requestId>%s</requestId>
                            <lastModifiedBy>BPEL</lastModifiedBy>
                            <requestStatus>COMPLETE</requestStatus>
                            <progress>100</progress>
                            <vnfOutputs>
                                <vnf-id>%s</vnf-id>
                                <vf-module-id>%s</vf-module-id>
                                <tenant-id>%s</tenant-id>
                                <volume-group-id>%s</volume-group-id>
                            </vnfOutputs>
                        </req:updateInfraRequest>
                    </soapenv:Body>
                </soapenv:Envelope>""".formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(vnfId), MsoUtils.xmlEscape(vfModuleId), MsoUtils.xmlEscape(tenantId), MsoUtils.xmlEscape(volumeGroupId));

            updateInfraRequest = utils.formatXml(updateInfraRequest);
            execution.setVariable("UPDVfModI_updateInfraRequest", updateInfraRequest);
            logger.debug("Request for Update Infra Request:\n{}", updateInfraRequest);

            logger.trace("Exited {}", method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Error in prepUpdateInfraRequest(): " + e.getMessage());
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

        logger.trace("Entered {}", method);

        try {
            String requestInfo = getVariable(execution, "UPDVfModI_requestInfo");

            String content = """
                <sdncadapterworkflow:MsoCompletionRequest xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1"
                    xmlns:reqtype="http://org.onap/so/request/types/v1">
                    %s
                    <sdncadapterworkflow:mso-bpel-name>MSO_ACTIVATE_BPEL</sdncadapterworkflow:mso-bpel-name>
                </sdncadapterworkflow:MsoCompletionRequest>""".formatted(requestInfo);

            content = utils.formatXml(content);
            logger.debug("{} = {}{}", resultVar, System.lineSeparator(), content);
            execution.setVariable(resultVar, content);

            logger.trace("Exited {}", method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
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

        logger.trace("Entered {}", method);

        try {
            String prefix = (String) execution.getVariable("prefix");
            String requestInformation = (String) execution.getVariable(prefix + "requestInfo");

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
                </sdncadapterworkflow:FalloutHandlerRequest>""".formatted(requestInformation, MsoUtils.xmlEscape(encErrorResponseMsg), MsoUtils.xmlEscape(errorResponseCode));
            content = utils.formatXml(content);
            logger.debug("{} = {}{}", resultVar, System.lineSeparator(), content);
            execution.setVariable(resultVar, content);

            logger.trace("Exited {}", method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildWorkflowException(execution, 2000, "Internal Error");
        }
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

        logger.trace("Entered {}", method);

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

            logger.debug("Incoming message: {}{}", System.lineSeparator(), request);
            logger.trace("Exited {}", method);
            return request;
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error("{} {} Caught exception in {}\n ", MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    ErrorCode.UnknownError.getValue(), method, e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Invalid Message");
            return null;
        }
    }


    public static final class SendSynchResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateVfModuleInfra().sendSynchResponse(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateVfModuleInfra().preProcessRequest(execution);
        }
    }

    public static final class PrepDoUpdateVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateVfModuleInfra().prepDoUpdateVfModule(execution);
        }
    }

    public static final class SetSuccessIndicator implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("UpdateVfModuleInfraSuccessIndicator", true);
        }
    }

    public static final class CompletionHandlerPrep implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateVfModuleInfra().completionHandlerPrep(execution, "UPDVfModI_CompletionHandlerRequest");
        }
    }

    public static final class FalloutHandlerPrep implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateVfModuleInfra().falloutHandlerPrep(execution, "UPDVfModI_FalloutHandlerRequest");
        }
    }
}
