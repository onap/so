/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ Copyright (C) 2017 AT&T Intellectual
 * Property. All rights reserved. ================================================================================
 * Modifications Copyright (c) 2019 Samsung
 * ================================================================================ Licensed under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except in compliance with the License. You may obtain a copy
 * of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.vcpe.scripts;

import static org.apache.commons.lang3.StringUtils.isBlank;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.AllottedResourceUtils;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Common inventory and SDNC tasks used to delete a BRG or TXC allotted resource. */
public abstract class DeleteAllottedResource extends AbstractServiceTaskProcessor {
    private final Logger logger = LoggerFactory.getLogger(getClass());
    private final String resourceType;
    private final String requestAction;
    private String prefix;
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    protected DeleteAllottedResource(String prefix, String resourceType, String requestAction) {
        this.prefix = prefix;
        this.resourceType = resourceType;
        this.requestAction = requestAction;
    }

    public void preProcessRequest(DelegateExecution execution) {
        try {
            execution.setVariable("prefix", prefix);
            String callbackUrl = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (isBlank(callbackUrl)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                        "mso.workflow.sdncadapter.callback is null");
            }
            execution.setVariable("sdncCallbackUrl", callbackUrl);

            if (isBlank((String) execution.getVariable("serviceInstanceId"))) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input serviceInstanceId is null");
            }
            if (isBlank((String) execution.getVariable("allottedResourceId"))) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input allottedResourceId is null");
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            reportError(execution, "Exception in preProcessRequest ", error);
        }
    }

    public void getAaiAR(DelegateExecution execution) {
        String allottedResourceId = (String) execution.getVariable("allottedResourceId");
        AllottedResourceUtils arUtils = getAllottedResourceUtils();
        if (!arUtils.ifExistsAR(execution, allottedResourceId)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                    "Allotted resource not found in AAI with AllottedResourceId:" + allottedResourceId);
            return;
        }
        String aaiARPath = (String) execution.getVariable("aaiARPath");
        execution.setVariable("parentServiceInstanceId", arUtils.getPSIFmARLink(execution, aaiARPath));
    }

    public void updateAaiAROrchStatus(DelegateExecution execution, String status) {
        new AllottedResourceUtils(this).updateAROrchStatus(execution, status,
                (String) execution.getVariable("aaiARPath"));
    }

    public String buildSDNCRequest(DelegateExecution execution, String action, String sdncRequestId) {
        try {
            String serviceInstanceId = MsoUtils.xmlEscape(execution.getVariable("serviceInstanceId"));
            String request = """
                    <sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5="http://org.onap/so/request/types/v1"
                            xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1"
                            xmlns:sdncadapter="http://org.onap/workflow/sdnc/adapter/schema/v1">
                        <sdncadapter:RequestHeader>
                            <sdncadapter:RequestId>%s</sdncadapter:RequestId>
                            <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                            <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>
                            <sdncadapter:SvcOperation>%s-topology-operation</sdncadapter:SvcOperation>
                            <sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>
                        </sdncadapter:RequestHeader>
                        <sdncadapterworkflow:SDNCRequestData>
                            <request-information>
                                <request-id>%s</request-id>
                                <request-action>%s</request-action>
                                <source>MSO</source>
                                <notification-url/>
                                <order-number/>
                                <order-version/>
                            </request-information>
                            <service-information>
                                <service-id/>
                                <subscription-service-type>%s</subscription-service-type>
                                <onap-model-information/>
                                <service-instance-id>%s</service-instance-id>
                                <subscriber-name/>
                                <global-customer-id>%s</global-customer-id>
                            </service-information>
                            <allotted-resource-information>
                                <allotted-resource-id>%s</allotted-resource-id>
                                <allotted-resource-type>%s</allotted-resource-type>
                                <parent-service-instance-id>%s</parent-service-instance-id>
                                <onap-model-information>
                                    <model-invariant-uuid/>
                                    <model-uuid/>
                                    <model-customization-uuid/>
                                    <model-version/>
                                    <model-name/>
                                </onap-model-information>
                            </allotted-resource-information>
                            <%s-request-input/>
                        </sdncadapterworkflow:SDNCRequestData>
                    </sdncadapterworkflow:SDNCAdapterWorkflowRequest>
                    """.formatted(MsoUtils.xmlEscape(sdncRequestId), serviceInstanceId, MsoUtils.xmlEscape(action),
                    resourceType, MsoUtils.xmlEscape(execution.getVariable("sdncCallbackUrl")),
                    MsoUtils.xmlEscape(execution.getVariable("msoRequestId")), requestAction,
                    MsoUtils.xmlEscape(execution.getVariable("subscriptionServiceType")), serviceInstanceId,
                    MsoUtils.xmlEscape(execution.getVariable("globalCustomerId")),
                    MsoUtils.xmlEscape(execution.getVariable("allottedResourceId")), resourceType,
                    MsoUtils.xmlEscape(execution.getVariable("parentServiceInstanceId")), resourceType);
            logger.debug("SDNC request: {}", request);
            return utils.formatXml(request);
        } catch (Exception error) {
            reportError(execution, "Exception in buildSDNCRequest. ", error);
            return null;
        }
    }

    public void preProcessSDNCUnassign(DelegateExecution execution) {
        prepareSdncRequest(execution, "unassign", "sdncUnassignRequest", "preProcessSDNCUnassign");
    }

    public void preProcessSDNCDelete(DelegateExecution execution) {
        prepareSdncRequest(execution, "delete", "sdncDeleteRequest", "preProcessSDNCDelete");
    }

    public void preProcessSDNCDeactivate(DelegateExecution execution) {
        prepareSdncRequest(execution, "deactivate", "sdncDeactivateRequest", "preProcessSDNCDeactivate");
    }

    private void prepareSdncRequest(DelegateExecution execution, String action, String variable, String method) {
        try {
            execution.setVariable(variable, buildSDNCRequest(execution, action, UUID.randomUUID().toString()));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            reportError(execution, "Exception in " + method + ". ", error);
        }
    }

    public void validateSDNCResp(DelegateExecution execution, String response, String method) {
        try {
            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            boolean successIndicator = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));
            logger.debug("WorkflowException: {}, SDNC {} response: {}", workflowException, method, response);
            new SDNCAdapterUtils().validateSDNCResponse(execution, response, workflowException, successIndicator);
            if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
                return;
            }

            String responseCode = (String) execution.getVariable(prefix + "sdncRequestDataResponseCode");
            if (!"404".equals(responseCode) || !"deactivate".equals(method)) {
                throw new BpmnError("MSOWorkflowException");
            }
            execution.setVariable("ARNotFoundInSDNC", true);
            if ("true".equals(execution.getVariable("failNotFound"))) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Allotted Resource Not found in SDNC");
            } else {
                execution.setVariable("wasDeleted", false);
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            reportError(execution, "Exception in validateSDNCResp. ", error);
        }
    }

    public void deleteAaiAR(DelegateExecution execution) {
        try {
            new AllottedResourceUtils(this).deleteAR(execution, (String) execution.getVariable("aaiARPath"));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occurred Processing preProcessSDNCGetRequest.", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during SDNC GET Method:\n" + error.getMessage());
        }
    }

    public AllottedResourceUtils getAllottedResourceUtils() {
        return new AllottedResourceUtils(this);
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

    private void reportError(DelegateExecution execution, String prefix, Exception error) {
        String message = prefix + error.getMessage();
        logger.debug(message, error);
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
    }
}
