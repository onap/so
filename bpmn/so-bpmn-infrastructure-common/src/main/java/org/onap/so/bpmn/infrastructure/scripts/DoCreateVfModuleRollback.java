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
import org.onap.aai.domain.yang.NetworkPolicies;
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.ws.rs.NotFoundException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class DoCreateVfModuleRollback extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateVfModuleRollback.class);

    private String prefix = "DCVFMR_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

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

    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
    }

    // parse the incoming DELETE_VF_MODULE request for the Generic Vnf and Vf Module Ids
    // and formulate the outgoing request for PrepareUpdateAAIVfModuleRequest
    public void preProcessRequest(DelegateExecution execution) {

        initProcessVariables(execution);

        try {

            execution.setVariable("rolledBack", null);
            execution.setVariable("rollbackError", null);

            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            logger.debug("RollbackData:" + rollbackData);

            if (rollbackData != null) {
                String vnfId = (String) rollbackData.get("VFMODULE", "vnfid");
                execution.setVariable("DCVFMR_vnfId", vnfId);
                String vfModuleId = (String) rollbackData.get("VFMODULE", "vfmoduleid");
                execution.setVariable("DCVFMR_vfModuleId", vfModuleId);
                String source = (String) rollbackData.get("VFMODULE", "source");
                execution.setVariable("DCVFMR_source", source);
                String serviceInstanceId = (String) rollbackData.get("VFMODULE", "serviceInstanceId");
                execution.setVariable("DCVFMR_serviceInstanceId", serviceInstanceId);
                String serviceId = (String) rollbackData.get("VFMODULE", "service-id");
                execution.setVariable("DCVFMR_serviceId", serviceId);
                String vnfType = (String) rollbackData.get("VFMODULE", "vnftype");
                execution.setVariable("DCVFMR_vnfType", vnfType);
                String vnfName = (String) rollbackData.get("VFMODULE", "vnfname");
                execution.setVariable("DCVFMR_vnfName", vnfName);
                String tenantId = (String) rollbackData.get("VFMODULE", "tenantid");
                execution.setVariable("DCVFMR_tenantId", tenantId);
                String vfModuleName = (String) rollbackData.get("VFMODULE", "vfmodulename");
                execution.setVariable("DCVFMR_vfModuleName", vfModuleName);
                String vfModuleModelName = (String) rollbackData.get("VFMODULE", "vfmodulemodelname");
                execution.setVariable("DCVFMR_vfModuleModelName", vfModuleModelName);
                String cloudSiteId = (String) rollbackData.get("VFMODULE", "aiccloudregion");
                execution.setVariable("DCVFMR_cloudSiteId", cloudSiteId);
                String cloudOwner = (String) rollbackData.get("VFMODULE", "cloudowner");
                execution.setVariable("DCVFMR_cloudOwner", cloudOwner);
                String heatStackId = (String) rollbackData.get("VFMODULE", "heatstackid");
                execution.setVariable("DCVFMR_heatStackId", heatStackId);
                String requestId = (String) rollbackData.get("VFMODULE", "msorequestid");
                execution.setVariable("DCVFMR_requestId", requestId);
                // Set mso-request-id to request-id for VNF Adapter interface
                execution.setVariable("mso-request-id", requestId);
                List<String> createdNetworkPolicyFqdnList = new ArrayList<>();
                int i = 0;
                while (i < 100) {
                    String fqdn = (String) rollbackData.get("VFMODULE", "contrailNetworkPolicyFqdn" + i);
                    if (fqdn == null) {
                        break;
                    }
                    createdNetworkPolicyFqdnList.add(fqdn);
                    logger.debug("got fqdn # " + i + ": " + fqdn);
                    i++;

                }

                execution.setVariable("DCVFMR_createdNetworkPolicyFqdnList", createdNetworkPolicyFqdnList);
                String oamManagementV4Address = (String) rollbackData.get("VFMODULE", "oamManagementV4Address");
                execution.setVariable("DCVFMR_oamManagementV4Address", oamManagementV4Address);
                String oamManagementV6Address = (String) rollbackData.get("VFMODULE", "oamManagementV6Address");
                execution.setVariable("DCVFMR_oamManagementV6Address", oamManagementV6Address);

                execution.setVariable("DCVFMR_rollbackPrepareUpdateVfModule", rollbackData.get("VFMODULE", "rollbackPrepareUpdateVfModule"));
                execution.setVariable("DCVFMR_rollbackUpdateAAIVfModule", rollbackData.get("VFMODULE", "rollbackUpdateAAIVfModule"));
                execution.setVariable("DCVFMR_rollbackVnfAdapterCreate", rollbackData.get("VFMODULE", "rollbackVnfAdapterCreate"));
                execution.setVariable("DCVFMR_rollbackSDNCRequestAssign", rollbackData.get("VFMODULE", "rollbackSDNCRequestAssign"));
                execution.setVariable("DCVFMR_rollbackSDNCRequestActivate", rollbackData.get("VFMODULE", "rollbackSDNCRequestActivate"));
                execution.setVariable("DCVFMR_rollbackCreateAAIVfModule", rollbackData.get("VFMODULE", "rollbackCreateAAIVfModule"));
                execution.setVariable("DCVFMR_rollbackCreateNetworkPoliciesAAI", rollbackData.get("VFMODULE", "rollbackCreateNetworkPoliciesAAI"));
                execution.setVariable("DCVFMR_rollbackUpdateVnfAAI", rollbackData.get("VFMODULE", "rollbackUpdateVnfAAI"));

                // formulate the request for PrepareUpdateAAIVfModule
                String request = """
                    <PrepareUpdateAAIVfModuleRequest>
                        <vnf-id>%s</vnf-id>
                        <vf-module-id>%s</vf-module-id>
                        <orchestration-status>pending-delete</orchestration-status>
                    </PrepareUpdateAAIVfModuleRequest>""".formatted(
                    MsoUtils.xmlEscape(vnfId),
                    MsoUtils.xmlEscape(vfModuleId));
                logger.debug("PrepareUpdateAAIVfModuleRequest :" + request);
                execution.setVariable("PrepareUpdateAAIVfModuleRequest", request);
            } else {
                execution.setVariable("skipRollback", true);
            }

            if (execution.getVariable("disableRollback").equals("true")) {
                execution.setVariable("skipRollback", true);
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateVfModuleRollback preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    // build a SDNC vnf-topology-operation request for the specified action
    // (note: the action passed is expected to be "changedelete" or "delete")
    public void prepSDNCAdapterRequest(DelegateExecution execution) {

        String srvInstId = (String) execution.getVariable("DCVFMR_serviceInstanceId");

        String uuid = (String) execution.getVariable("testReqId"); // for junits
        if (uuid==null) {
            uuid = execution.getVariable("DCVFMR_requestId") + "-" + System.currentTimeMillis();
        }

        String callbackUrl = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);

        String source = (String) execution.getVariable("DCVFMR_source");
        String serviceId = (String) execution.getVariable("DCVFMR_serviceId");
        String vnfId = (String) execution.getVariable("DCVFMR_vnfId");
        String vnfType = (String) execution.getVariable("DCVFMR_vnfType");
        String vnfName = (String) execution.getVariable("DCVFMR_vnfName");
        String tenantId = (String) execution.getVariable("DCVFMR_tenantId");
        String vfModuleId = (String) execution.getVariable("DCVFMR_vfModuleId");
        String vfModuleName = (String) execution.getVariable("DCVFMR_vfModuleName");
        String vfModuleModelName = (String) execution.getVariable("DCVFMR_vfModuleModelName");
        String cloudSiteId = (String) execution.getVariable("DCVFMR_cloudSiteId");
        String requestId = (String) execution.getVariable("DCVFMR_requestId");

        String serviceInstanceIdToSdnc = "";
        if (srvInstId != null && !srvInstId.isEmpty()) {
            serviceInstanceIdToSdnc = srvInstId;
        } else {
            serviceInstanceIdToSdnc = vfModuleId;
        }

        Object doSDNCActivateRollback = execution.getVariable("DCVFMR_rollbackSDNCRequestActivate");
        Object doSDNCAssignRollback = execution.getVariable("DCVFMR_rollbackSDNCRequestAssign");

        String action = "";
        String requestAction = "";

        if (doSDNCActivateRollback.equals("true")) {
            action = "delete";
            requestAction = "DisconnectVNFRequest";
        } else if (doSDNCAssignRollback.equals("true")) {
            action = "rollback";
            requestAction = "VNFActivateRequest";
        } else {
            return;
        }

        String request = """
                <sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5="http://org.onap/so/request/types/v1"
                    xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1"
                    xmlns:sdncadapter="http://org.onap/workflow/sdnc/adapter/schema/v1">
                    <sdncadapter:RequestHeader>
                        <sdncadapter:RequestId>%s</sdncadapter:RequestId>
                        <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                        <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>
                        <sdncadapter:SvcOperation>vnf-topology-operation</sdncadapter:SvcOperation>
                        <sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>
                    </sdncadapter:RequestHeader>
                    <sdncadapterworkflow:SDNCRequestData>
                        <request-information>
                            <request-id>%s</request-id>
                            <request-action>%s</request-action>
                            <source>%s</source>
                            <notification-url/>
                            <order-number/>
                            <order-version/>
                        </request-information>
                        <service-information>
                            <service-id>%s</service-id>
                            <service-type>%s</service-type>
                            <service-instance-id>%s</service-instance-id>
                            <subscriber-name>notsurewecare</subscriber-name>
                        </service-information>
                        <vnf-request-information>
                            <vnf-id>%s</vnf-id>
                            <vnf-type>%s</vnf-type>
                            <vnf-name>%s</vnf-name>
                            <generic-vnf-id>%s</generic-vnf-id>
                            <generic-vnf-name>%s</generic-vnf-name>
                            <generic-vnf-type>%s</generic-vnf-type>
                            <aic-cloud-region>%s</aic-cloud-region>
                            <tenant>%s</tenant>
                        </vnf-request-information>
                    </sdncadapterworkflow:SDNCRequestData>
                </sdncadapterworkflow:SDNCAdapterWorkflowRequest>""".formatted(
                MsoUtils.xmlEscape(uuid),
                MsoUtils.xmlEscape(vfModuleId),
                MsoUtils.xmlEscape(action),
                MsoUtils.xmlEscape(callbackUrl),
                MsoUtils.xmlEscape(requestId),
                MsoUtils.xmlEscape(requestAction),
                MsoUtils.xmlEscape(source),
                MsoUtils.xmlEscape(serviceId),
                MsoUtils.xmlEscape(serviceId),
                MsoUtils.xmlEscape(serviceInstanceIdToSdnc),
                MsoUtils.xmlEscape(vfModuleId),
                MsoUtils.xmlEscape(vfModuleModelName),
                MsoUtils.xmlEscape(vfModuleName),
                MsoUtils.xmlEscape(vnfId),
                MsoUtils.xmlEscape(vnfName),
                MsoUtils.xmlEscape(vnfType),
                MsoUtils.xmlEscape(cloudSiteId),
                MsoUtils.xmlEscape(tenantId));

        logger.debug("sdncAdapterWorkflowRequest: " + request);
        execution.setVariable("sdncAdapterWorkflowRequest", request);
    }

    public void preProcessSDNCDeactivateRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessSDNCDeactivateRequest");

        String serviceInstanceId = (String) execution.getVariable("DCVFMR_serviceInstanceId");

        try {
            // Build SDNC Request

            String deactivateSDNCRequest = buildSDNCRequest(execution, serviceInstanceId, "deactivate");

            deactivateSDNCRequest = utils.formatXml(deactivateSDNCRequest);
            execution.setVariable("DCVFMR_deactivateSDNCRequest", deactivateSDNCRequest);
            logger.debug("Outgoing DeactivateSDNCRequest is: \n" + deactivateSDNCRequest);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preProcessSDNCDeactivateRequest.", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occurred during preProcessSDNCDeactivateRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preProcessSDNCDeactivateRequest");
    }

    public void preProcessSDNCUnassignRequest(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".preProcessSDNCUnassignRequest(" + "execution=" + execution.getId() + ")";
        logger.trace("Entered " + method);
        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessSDNCUnassignRequest Process");
        try {
            String serviceInstanceId = (String) execution.getVariable("DCVFMR_serviceInstanceId");

            String unassignSDNCRequest = buildSDNCRequest(execution, serviceInstanceId, "unassign");

            execution.setVariable("DCVFMR_unassignSDNCRequest", unassignSDNCRequest);
            logger.debug("Outgoing UnassignSDNCRequest is: \n" + unassignSDNCRequest);

        } catch (Exception e) {
            logger.debug("Exception Occured Processing preProcessSDNCUnassignRequest. Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during  preProcessSDNCUnassignRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED  preProcessSDNCUnassignRequest Process");
    }

    public String buildSDNCRequest(DelegateExecution execution, String svcInstId, String action) {

        String uuid = (String) execution.getVariable("testReqId"); // for junits
        if (uuid==null) {
            uuid = execution.getVariable("DCVFMR_requestId") + "-" + System.currentTimeMillis();
        }
        String callbackURL = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
        String requestId = (String) execution.getVariable("DCVFMR_requestId");
        String serviceInstanceId = (String) execution.getVariable("DCVFMR_serviceInstanceId");
        String vfModuleId = (String) execution.getVariable("DCVFMR_vfModuleId");
        String source = (String) execution.getVariable("DCVFMR_source");
        String vnfId = (String) execution.getVariable("DCVFMR_vnfId");

        String sdncRequest =
                """
                <sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5="http://org.onap/so/request/types/v1"
                    xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1"
                    xmlns:sdncadapter="http://org.onap.so/workflow/sdnc/adapter/schema/v1">
                    <sdncadapter:RequestHeader>
                        <sdncadapter:RequestId>%s</sdncadapter:RequestId>
                        <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                        <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>
                        <sdncadapter:SvcOperation>vf-module-topology-operation</sdncadapter:SvcOperation>
                        <sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>
                        <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>
                    </sdncadapter:RequestHeader>
                    <sdncadapterworkflow:SDNCRequestData>
                        <request-information>
                            <request-id>%s</request-id>
                            <request-action>DeleteVfModuleInstance</request-action>
                            <source>%s</source>
                            <notification-url/>
                            <order-number/>
                            <order-version/>
                        </request-information>
                        <service-information>
                            <service-id/>
                            <subscription-service-type/>
                            <service-instance-id>%s</service-instance-id>
                            <global-customer-id/>
                        </service-information>
                        <vnf-information>
                            <vnf-id>%s</vnf-id>
                            <vnf-type/>
                        </vnf-information>
                        <vf-module-information>
                            <vf-module-id>%s</vf-module-id>
                        </vf-module-information>
                        <vf-module-request-input/>
                    </sdncadapterworkflow:SDNCRequestData>
                </sdncadapterworkflow:SDNCAdapterWorkflowRequest>""".formatted(
                MsoUtils.xmlEscape(uuid),
                MsoUtils.xmlEscape(svcInstId),
                MsoUtils.xmlEscape(action),
                MsoUtils.xmlEscape(callbackURL),
                MsoUtils.xmlEscape(requestId),
                MsoUtils.xmlEscape(source),
                MsoUtils.xmlEscape(serviceInstanceId),
                MsoUtils.xmlEscape(vnfId),
                MsoUtils.xmlEscape(vfModuleId));

        logger.debug("sdncRequest:  " + sdncRequest);
        return sdncRequest;
    }

    // parse the incoming DELETE_VF_MODULE request
    // and formulate the outgoing VnfAdapterDeleteV1 request
    public void prepVNFAdapterRequest(DelegateExecution execution) {

        String origRequestId = (String) execution.getVariable("DCVFMR_requestId");
        String srvInstId = (String) execution.getVariable("DCVFMR_serviceInstanceId");
        String aicCloudRegion = (String) execution.getVariable("DCVFMR_cloudSiteId");
        String cloudOwner = (String) execution.getVariable("DCVFMR_cloudOwner");
        String vnfId = (String) execution.getVariable("DCVFMR_vnfId");
        String vfModuleId = (String) execution.getVariable("DCVFMR_vfModuleId");
        String vfModuleStackId = (String) execution.getVariable("DCVFMR_heatStackId");
        String tenantId = (String) execution.getVariable("DCVFMR_tenantId");
        String messageId = execution.getVariable("mso-request-id") + "-" +
                System.currentTimeMillis();
        String notificationUrl = createCallbackURL(execution, "VNFAResponse", messageId);
        String useQualifiedHostName = UrnPropertiesReader.getVariable("mso.use.qualified.host", execution);
        if ("true".equals(useQualifiedHostName)) {
            notificationUrl = utils.getQualifiedHostNameForCallback(notificationUrl);
        }

        String request = """
                <deleteVfModuleRequest>
                    <cloudSiteId>%s</cloudSiteId>
                    <cloudOwner>%s</cloudOwner>
                    <tenantId>%s</tenantId>
                    <vnfId>%s</vnfId>
                    <vfModuleId>%s</vfModuleId>
                    <vfModuleStackId>%s</vfModuleStackId>
                    <skipAAI>true</skipAAI>
                    <msoRequest>
                        <requestId>%s</requestId>
                        <serviceInstanceId>%s</serviceInstanceId>
                    </msoRequest>
                    <messageId>%s</messageId>
                    <notificationUrl>%s</notificationUrl>
                </deleteVfModuleRequest>""".formatted(
                MsoUtils.xmlEscape(aicCloudRegion),
                MsoUtils.xmlEscape(cloudOwner),
                MsoUtils.xmlEscape(tenantId),
                MsoUtils.xmlEscape(vnfId),
                MsoUtils.xmlEscape(vfModuleId),
                MsoUtils.xmlEscape(vfModuleStackId),
                MsoUtils.xmlEscape(origRequestId),
                MsoUtils.xmlEscape(srvInstId),
                MsoUtils.xmlEscape(messageId),
                MsoUtils.xmlEscape(notificationUrl));

        execution.setVariable("vnfAdapterTaskRequest", request);
    }

    // parse the incoming DELETE_VF_MODULE request
    // and formulate the outgoing UpdateAAIVfModuleRequest request
    public void prepUpdateAAIVfModule(DelegateExecution execution) {

        String vnfId = (String) execution.getVariable("DCVFMR_vnfId");
        String vfModuleId = (String) execution.getVariable("DCVFMR_vfModuleId");
        // formulate the request for UpdateAAIVfModule
        String request = """
                <UpdateAAIVfModuleRequest>
                    <vnf-id>%s</vnf-id>
                    <vf-module-id>%s</vf-module-id>
                    <heat-stack-id>DELETE</heat-stack-id>
                    <orchestration-status>deleted</orchestration-status>
                </UpdateAAIVfModuleRequest>""".formatted(
                MsoUtils.xmlEscape(vnfId),
                MsoUtils.xmlEscape(vfModuleId));
        logger.debug("UpdateAAIVfModuleRequest :" + request);
        execution.setVariable("UpdateAAIVfModuleRequest", request);
    }

    // parse the incoming DELETE_VF_MODULE request
    // and formulate the outgoing UpdateAAIVfModuleRequest request
    public void prepUpdateAAIVfModuleToAssigned(DelegateExecution execution) {

        String vnfId = (String) execution.getVariable("DCVFMR_vnfId");
        String vfModuleId = (String) execution.getVariable("DCVFMR_vfModuleId");
        // formulate the request for UpdateAAIVfModule
        String request = """
                <UpdateAAIVfModuleRequest>
                    <vnf-id>%s</vnf-id>
                    <vf-module-id>%s</vf-module-id>
                    <heat-stack-id></heat-stack-id>
                    <orchestration-status>Assigned</orchestration-status>
                </UpdateAAIVfModuleRequest>""".formatted(
                MsoUtils.xmlEscape(vnfId),
                MsoUtils.xmlEscape(vfModuleId));
        logger.debug("UpdateAAIVfModuleRequest :" + request);
        execution.setVariable("UpdateAAIVfModuleRequest", request);
    }

    // parse the incoming DELETE_VF_MODULE request
    // and formulate the outgoing DeleteAAIVfModuleRequest request
    public void prepDeleteAAIVfModule(DelegateExecution execution) {

        String vnfId = (String) execution.getVariable("DCVFMR_vnfId");
        String vfModuleId = (String) execution.getVariable("DCVFMR_vfModuleId");
        // formulate the request for UpdateAAIVfModule
        String request = """
                <DeleteAAIVfModuleRequest>
                    <vnf-id>%s</vnf-id>
                    <vf-module-id>%s</vf-module-id>
                </DeleteAAIVfModuleRequest>""".formatted(
                MsoUtils.xmlEscape(vnfId),
                MsoUtils.xmlEscape(vfModuleId));
        logger.debug("DeleteAAIVfModuleRequest :" + request);
        execution.setVariable("DeleteAAIVfModuleRequest", request);
    }

    // generates a WorkflowException if
    // -
    public void handleDoDeleteVfModuleFailure(DelegateExecution execution) {

        logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                "AAI error occurred deleting the Generic Vnf"
                        + execution.getVariable("DoDVfMod_deleteGenericVnfResponse"),
                "BPMN", ErrorCode.UnknownError.getValue());
        exceptionUtil.buildWorkflowException(execution, 5000, "Failure in DoDeleteVfModule");

    }

    public void logAndSaveWorkflowException(DelegateExecution execution) {
        logWorkflowException(execution, "DoCreateVfModuleRollback caught an event");
        saveWorkflowException(execution, "DCVFMR_CaughtWorkflowException1");
    }

    public void sdncValidateResponse(DelegateExecution execution, String response) {

        execution.setVariable("prefix", prefix);

        WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
        boolean successIndicator = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));

        SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
        sdncAdapterUtils.validateSDNCResponse(execution, response, workflowException, successIndicator);

        if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
            logger.debug("Successfully Validated SDNC Response");
        } else {
            throw new BpmnError("MSOWorkflowException");
        }
    }

    public void deleteNetworkPoliciesFromAAI(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".deleteNetworkPoliciesFromAAI(" + "execution=" + execution.getId() + ")";
        logger.trace("Entered " + method);
        execution.setVariable("prefix", prefix);
        logger.trace("STARTED deleteNetworkPoliciesFromAAI");

        try {
            // get variables
            @SuppressWarnings("unchecked")
            List<String> fqdnList = (List<String>) execution.getVariable(prefix + "createdNetworkPolicyFqdnList");
            if (fqdnList == null) {
                logger.debug("No network policies to delete");
                return;
            }
            int fqdnCount = fqdnList.size();

            execution.setVariable(prefix + "networkPolicyFqdnCount", fqdnCount);
            logger.debug("networkPolicyFqdnCount - " + fqdnCount);

            if (fqdnCount > 0) {
                // AII loop call over contrail network policy fqdn list
                for (int i = 0; i < fqdnCount; i++) {

                    int counting = i + 1;
                    String fqdn = fqdnList.get(i);

                    try {
                        // Query AAI for this network policy FQDN
                        AAIPluralResourceUri uri =
                                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkPolicies());
                        uri.queryParam("network-policy-fqdn", fqdn);
                        Optional<NetworkPolicies> networkPolicies = getAAIClient().get(NetworkPolicies.class, uri);

                        if (networkPolicies.isPresent() && !networkPolicies.get().getNetworkPolicy().isEmpty()) {
                            execution.setVariable(prefix + "aaiQueryNetworkPolicyByFqdnReturnCode", 200);
                            NetworkPolicy networkPolicy = networkPolicies.get().getNetworkPolicy().get(0);

                            try {
                                AAIResourceUri delUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network()
                                        .networkPolicy(networkPolicy.getNetworkPolicyId()));
                                getAAIClient().delete(delUri);
                                execution.setVariable(prefix + "aaiDeleteNetworkPolicyReturnCode", 200);
                                logger.debug("AAI delete network policy Response Code, NetworkPolicy #" + counting
                                        + " : " + 200);
                                logger.debug("The return code from deleting network policy is: " + 200);
                                // This network policy was deleted from AAI successfully
                                logger.debug(" DelAAINetworkPolicy Success REST Response, , NetworkPolicy #" + counting
                                        + " : ");
                            } catch (NotFoundException ne) {
                                // This network policy FQDN is not in AAI. No need to delete.
                                execution.setVariable(prefix + "aaiDeleteNetworkPolicyReturnCode", 404);
                                logger.debug("The return code is: " + 404);
                                logger.debug("This network policy FQDN is not in AAI: " + fqdn);
                            } catch (Exception e) {
                                // aai all errors
                                String delErrorMessage =
                                        "Unable to delete network-policy to AAI deleteNetworkPoliciesFromAAI - "
                                                + e.getMessage();
                                logger.debug(delErrorMessage);
                                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, delErrorMessage);
                            }
                        } else {
                            // This network policy FQDN is not in AAI. No need to delete.
                            logger.debug("This network policy FQDN is not in AAI: " + fqdn);
                        }
                    } catch (BpmnError e) {
                        throw e;
                    } catch (Exception e) {
                        // aai all errors
                        String dataErrorMessage =
                                "Unexpected Response from deleteNetworkPoliciesFromAAI - " + e.getMessage();
                        logger.debug(dataErrorMessage);
                        exceptionUtil.buildAndThrowWorkflowException(execution, 2500, dataErrorMessage);
                    }
                } // end loop

            } else {
                logger.debug("No contrail network policies to query/create");

            }

        } catch (BpmnError e) {
            throw e;

        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in DoCreateVfModuleRollback flow. deleteNetworkPoliciesFromAAI() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);
        }

    }

    /**
     * Prepare a Request for invoking the UpdateAAIGenericVnf subflow.
     *
     * @param execution The flow's execution instance.
     */
    public void preProcessUpdateAAIGenericVnf(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preProcessUpdateAAIGenericVnf((" +
                "execution=" + execution.getId() +
                ")";
        logger.trace("Entered " + method);

        try {
            String vnfId = (String) execution.getVariable("DCVFMR_vnfId");
            Object oamManagementV4Address = execution.getVariable(prefix + "oamManagementV4Address");
            Object oamManagementV6Address = execution.getVariable(prefix + "oamManagementV6Address");
            String ipv4OamAddressElement = "";
            String managementV6AddressElement = "";

            if (oamManagementV4Address != null) {
                ipv4OamAddressElement = "<ipv4-oam-address>DELETE</ipv4-oam-address>";
            }

            if (oamManagementV6Address != null) {
                managementV6AddressElement = "<management-v6-address>DELETE</management-v6-address>";
            }

            String updateAAIGenericVnfRequest = """
                <UpdateAAIGenericVnfRequest>
                    <vnf-id>%s</vnf-id>
                    %s
                    %s
                </UpdateAAIGenericVnfRequest>""".formatted(
                MsoUtils.xmlEscape(vnfId),
                ipv4OamAddressElement,
                managementV6AddressElement);
            updateAAIGenericVnfRequest = utils.formatXml(updateAAIGenericVnfRequest);
            execution.setVariable(prefix + "updateAAIGenericVnfRequest", updateAAIGenericVnfRequest);
            logger.debug("Request for UpdateAAIGenericVnf:\n" + updateAAIGenericVnfRequest);

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Error in preProcessUpdateAAIGenericVnf((): " + e.getMessage());
        }
    }

    public void setSuccessfulRollbackStatus(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.trace("STARTED setSuccessfulRollbackStatus");

        try {
            // Set rolledBack to true, rollbackError to null
            execution.setVariable("rolledBack", true);
            execution.setVariable("rollbackError", null);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing setSuccessfulRollbackStatus.", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occurred during setSuccessfulRollbackStatus Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED setSuccessfulRollbackStatus");
    }

    public void setFailedRollbackStatus(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.trace("STARTED setFailedRollbackStatus");

        try {
            // Set rolledBack to false, rollbackError to actual value, rollbackData to null
            execution.setVariable("rolledBack", false);
            execution.setVariable("rollbackError", "Caught exception in DoCreateVfModuleRollback");
            execution.setVariable("rollbackData", null);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing setFailedRollbackStatus.", "BPMN", ErrorCode.UnknownError.getValue(),
                    "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occurred during setFailedRollbackStatus Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED setFailedRollbackStatus");
    }

    public static final class PrepVNFAdapterRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().prepVNFAdapterRequest(execution);
        }
    }

    public static final class PrepUpdateAAIVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().prepUpdateAAIVfModule(execution);
        }
    }

    public static final class PrepSDNCAdapterRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().prepSDNCAdapterRequest(execution);
        }
    }

    public static final class PrepDeleteAAIVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().prepDeleteAAIVfModule(execution);
        }
    }

    public static final class ValidateSDNCResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().sdncValidateResponse(execution,
                    (String) execution.getVariable("DCVFMR_DoCreateVfModuleRollbackResponse"));
        }
    }

    public static final class LogAndSaveWorkflowException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().logAndSaveWorkflowException(execution);
        }
    }

    public static final class SetFailedRollbackStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().setFailedRollbackStatus(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().preProcessRequest(execution);
        }
    }

    public static final class DeleteNetworkPoliciesFromAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().deleteNetworkPoliciesFromAAI(execution);
        }
    }

    public static final class PreProcessUpdateAAIGenericVnf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().preProcessUpdateAAIGenericVnf(execution);
        }
    }

    public static final class PreProcessSDNCDeactivateRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().preProcessSDNCDeactivateRequest(execution);
        }
    }

    public static final class ValidateSDNCDeactivation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().sdncValidateResponse(execution,
                    (String) execution.getVariable("DCVFMR_deactivateSDNCAdapterResponse"));
        }
    }

    public static final class PreProcessSDNCUnassignRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().preProcessSDNCUnassignRequest(execution);
        }
    }

    public static final class ValidateSDNCUnassignment implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().sdncValidateResponse(execution,
                    (String) execution.getVariable("DCVFMR_unassignSDNCAdapterResponse"));
        }
    }

    public static final class SetSuccessfulRollbackStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().setSuccessfulRollbackStatus(execution);
        }
    }

    public static final class PrepUpdateAAIVfModuleToAssigned implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModuleRollback().prepUpdateAAIVfModuleToAssigned(execution);
        }
    }
}
