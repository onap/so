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

import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class UpdateVfModule extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(UpdateVfModule.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    /**
     * Initialize the flow's variables.
     *
     * @param execution The flow's execution instance.
     */
    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", "UPDVfMod_");
        execution.setVariable("UPDVfMod_Request", null);
        execution.setVariable("UPDVfMod_requestInfo", null);
        execution.setVariable("UPDVfMod_requestId", null);
        execution.setVariable("UPDVfMod_source", null);
        execution.setVariable("UPDVfMod_vnfInputs", null);
        execution.setVariable("UPDVfMod_vnfId", null);
        execution.setVariable("UPDVfMod_vfModuleId", null);
        execution.setVariable("UPDVfMod_tenantId", null);
        execution.setVariable("UPDVfMod_volumeGroupId", null);
        execution.setVariable("UPDVfMod_vnfParams", null);
        execution.setVariable("UPDVfMod_updateInfraRequest", null);
        execution.setVariable("UpdateVfModuleSuccessIndicator", false);
    }

    /**
     * Check for missing elements in the received request.
     *
     * @param execution The flow's execution instance.
     */
    @Override
    public void preProcessRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preProcessRequest(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);

        try {
            initProcessVariables(execution);
            String request = validateRequest(execution);

            logger.debug("UpdateVfModule request: " + request);
            String requestInfo = getRequiredNodeXml(execution, request, "request-info");
            execution.setVariable("UPDVfMod_requestInfo", requestInfo);
            execution.setVariable("UPDVfMod_requestId", getRequiredNodeText(execution, requestInfo, "request-id"));
            execution.setVariable("UPDVfMod_source", getNodeTextForce(requestInfo, "source"));

            String vnfInputs = getRequiredNodeXml(execution, request, "vnf-inputs");
            execution.setVariable("UPDVfMod_vnfInputs", vnfInputs);
            execution.setVariable("UPDVfMod_vnfId", getRequiredNodeText(execution, vnfInputs, "vnf-id"));
            execution.setVariable("UPDVfMod_vfModuleId", getRequiredNodeText(execution, vnfInputs, "vf-module-id"));
            execution.setVariable("UPDVfMod_tenantId", getRequiredNodeText(execution, vnfInputs, "tenant-id"));
            execution.setVariable("UPDVfMod_volumeGroupId", getNodeTextForce(vnfInputs, "volume-group-id"));

            String vnfParams = (String) utils.getNodeXml(request, "vnf-params");
            execution.setVariable("UPDVfMod_vnfParams", vnfParams);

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
     * Prepare and send the synchronous response for this flow.
     *
     * @param execution The flow's execution instance.
     */
    public void sendSynchResponse(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".sendSynchResponse(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);

        try {
            String requestInfo = Objects.toString(execution.getVariable("UPDVfMod_requestInfo"), null);
            Object requestId = execution.getVariable("UPDVfMod_requestId");
            Object source = execution.getVariable("UPDVfMod_source");
            String progress = getNodeTextForce(requestInfo, "progress");
            if (progress.isEmpty()) {
                progress = "0";
            }
            String startTime = getNodeTextForce(requestInfo, "start-time");
            if (startTime.isEmpty()) {
                startTime = Long.toString(System.currentTimeMillis());
            }
            Object vnfInputs = execution.getVariable("UPDVfMod_vnfInputs");

            String synchResponse = "\n" + "\t\t\t\t<vnf-request xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "\t\t\t\t\t<request-info>\n" + "\t\t\t\t\t\t<request-id>"
                    + String.valueOf(MsoUtils.xmlEscape(requestId)) + "</request-id>\n"
                    + "\t\t\t\t\t\t<action>UPDATE_VF_MODULE</action>\n"
                    + "\t\t\t\t\t\t<request-status>IN_PROGRESS</request-status>\n" + "\t\t\t\t\t\t<progress>"
                    + String.valueOf(MsoUtils.xmlEscape(progress)) + "</progress>\n" + "\t\t\t\t\t\t<start-time>"
                    + String.valueOf(MsoUtils.xmlEscape(startTime)) + "</start-time>\n" + "\t\t\t\t\t\t<source>"
                    + String.valueOf(MsoUtils.xmlEscape(source)) + "</source>\n" + "\t\t\t\t\t</request-info>\n"
                    + "\t\t\t\t\t" + String.valueOf(vnfInputs) + "\n" + "\t\t\t\t</vnf-request>\n" + "\t\t\t";

            synchResponse = utils.formatXml(synchResponse);
            sendWorkflowResponse(execution, 200, synchResponse);

            logger.debug("UpdateVfModule Synch Response: " + synchResponse);
            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in sendSynchResponse(): " + e.getMessage());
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

        logger.trace("Entered " + method);

        try {

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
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
        String method =
                getClass().getSimpleName() + ".prepUpdateInfraRequest(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);

        try {
            Object requestId = execution.getVariable("UPDVfMod_requestId");
            Object vnfId = execution.getVariable("UPDVfMod_vnfId");
            Object vfModuleId = execution.getVariable("UPDVfMod_vfModuleId");
            Object tenantId = execution.getVariable("UPDVfMod_tenantId");
            String volumeGroupId = Objects.toString(execution.getVariable("UPDVfMod_volumeGroupId"), null);

            String updateInfraRequest = "\n"
                    + "\t\t\t\t<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                    + "\t\t\t\t\t\txmlns:req=\"http://org.onap.so/requestsdb\">\n" + "\t\t\t\t\t<soapenv:Header/>\n"
                    + "\t\t\t\t\t<soapenv:Body>\n" + "\t\t\t\t\t\t<req:updateInfraRequest>\n"
                    + "\t\t\t\t\t\t\t<requestId>" + String.valueOf(MsoUtils.xmlEscape(requestId)) + "</requestId>\n"
                    + "\t\t\t\t\t\t\t<lastModifiedBy>BPEL</lastModifiedBy>\n"
                    + "\t\t\t\t\t\t\t<requestStatus>COMPLETE</requestStatus>\n"
                    + "\t\t\t\t\t\t\t<progress>100</progress>\n" + "\t\t\t\t\t\t\t<vnfOutputs>\n"
                    + "\t\t\t\t\t\t\t\t<vnf-id>" + String.valueOf(MsoUtils.xmlEscape(vnfId)) + "</vnf-id>\n"
                    + "\t\t\t\t\t\t\t\t<vf-module-id>" + String.valueOf(MsoUtils.xmlEscape(vfModuleId))
                    + "</vf-module-id>\n" + "\t\t\t\t\t\t\t\t<tenant-id>" + String.valueOf(MsoUtils.xmlEscape(tenantId))
                    + "</tenant-id>\n" + "\t\t\t\t\t\t\t\t<volume-group-id>"
                    + String.valueOf(MsoUtils.xmlEscape(volumeGroupId)) + "</volume-group-id>\n"
                    + "\t\t\t\t\t\t\t</vnfOutputs>\n" + "\t\t\t\t\t\t</req:updateInfraRequest>\n"
                    + "\t\t\t\t\t</soapenv:Body>\n" + "\t\t\t\t</soapenv:Envelope>\n" + "\t\t\t";

            updateInfraRequest = utils.formatXml(updateInfraRequest);
            execution.setVariable("UPDVfMod_updateInfraRequest", updateInfraRequest);
            logger.debug("Request for Update Infra Request:\n" + updateInfraRequest);

            logger.debug("UpdateVfModule Infra Request: " + updateInfraRequest);
            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in prepUpdateInfraRequest(): " + e.getMessage());
        }
    }

    /**
     * Builds a "CompletionHandler" request and stores it in the specified execution variable.
     *
     * @param execution the execution
     * @param resultVar the execution variable in which the result will be stored
     */
    public void completionHandlerPrep(DelegateExecution execution, String resultVar) {
        String method = getClass().getSimpleName() + ".completionHandlerPrep(" + "execution=" + execution.getId()
                + ", resultVar=" + resultVar + ")";

        logger.trace("Entered " + method);

        try {
            String requestInfo = getVariable(execution, "UPDVfMod_requestInfo");

            String content = "\n"
                    + "\t\t\t\t<sdncadapterworkflow:MsoCompletionRequest xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "\t\t\t\t\t\txmlns:reqtype=\"http://org.onap/so/request/types/v1\">\n" + "\t\t\t\t\t"
                    + String.valueOf(requestInfo) + "\n"
                    + "\t\t\t\t\t<sdncadapterworkflow:mso-bpel-name>MSO_ACTIVATE_BPEL</sdncadapterworkflow:mso-bpel-name>\n"
                    + "\t\t\t\t</sdncadapterworkflow:MsoCompletionRequest>\n" + "\t\t\t";

            content = utils.formatXml(content);
            logger.debug(resultVar + " = " + System.lineSeparator() + content);
            execution.setVariable(resultVar, content);

            logger.debug("UpdateVfModule CompletionHandler Request: " + content);
            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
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
        String method = getClass().getSimpleName() + ".falloutHandlerPrep(" + "execution=" + execution.getId()
                + ", resultVar=" + resultVar + ")";

        logger.trace("Entered " + method);

        try {
            String prefix = Objects.toString(execution.getVariable("prefix"), null);
            String request = getVariable(execution, prefix + "Request");
            String requestInformation = (String) utils.getNodeXml(request, "request-information", false);

            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            Object errorResponseCode = workflowException.getErrorCode();
            String errorResponseMsg = workflowException.getErrorMessage();
            Object encErrorResponseMsg = "";
            if (errorResponseMsg != null) {
                encErrorResponseMsg = errorResponseMsg;
            }

            String content = "\n"
                    + "\t\t\t\t<sdncadapterworkflow:FalloutHandlerRequest xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "\t\t\t\t\t\txmlns:reqtype=\"http://org.onap/so/request/types/v1\"\n"
                    + "\t\t\t\t\t\txmlns:msoservtypes=\"http://org.onap/so/request/types/v1\"\n"
                    + "\t\t\t\t\t\txmlns:structuredtypes=\"http://org.onap/so/structured/types/v1\">\n" + "\t\t\t\t\t"
                    + String.valueOf(requestInformation) + "\n" + "\t\t\t\t\t<sdncadapterworkflow:WorkflowException>\n"
                    + "\t\t\t\t\t\t<sdncadapterworkflow:ErrorMessage>"
                    + String.valueOf(MsoUtils.xmlEscape(encErrorResponseMsg)) + "</sdncadapterworkflow:ErrorMessage>\n"
                    + "\t\t\t\t\t\t<sdncadapterworkflow:ErrorCode>"
                    + String.valueOf(MsoUtils.xmlEscape(errorResponseCode)) + "</sdncadapterworkflow:ErrorCode>\n"
                    + "\t\t\t\t\t</sdncadapterworkflow:WorkflowException>\n"
                    + "\t\t\t\t</sdncadapterworkflow:FalloutHandlerRequest>\n" + "\t\t\t";
            content = utils.formatXml(content);
            logger.debug(resultVar + " = " + System.lineSeparator() + content);
            execution.setVariable(resultVar, content);

            logger.debug("UpdateVfModule fallOutHandler Request: " + content);
            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildWorkflowException(execution, 2000, "Internal Error");
        }
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }
}
