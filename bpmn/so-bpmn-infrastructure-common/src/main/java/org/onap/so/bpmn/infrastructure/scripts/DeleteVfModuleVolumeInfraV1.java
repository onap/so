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

import jakarta.ws.rs.NotFoundException;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.VolumeGroup;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AaiUtil;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.constants.Defaults;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * This groovy class supports the <class>DeleteVfModuleVolume.bpmn</class> process.
 */
public class DeleteVfModuleVolumeInfraV1 extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DeleteVfModuleVolumeInfraV1.class);

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * This method is executed during the preProcessRequest task of the <class>DeleteVfModuleVolume.bpmn</class>
     * process.
     *
     * @param execution
     */
    public Object InitializeProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", "DELVfModVol_");
        execution.setVariable("DELVfModVol_volumeRequest", null);
        execution.setVariable("DELVfModVol_requestInfo", null);
        execution.setVariable("DELVfModVol_requestId", null);
        execution.setVariable("DELVfModVol_source", null);
        execution.setVariable("DELVfModVol_volumeInputs", null);
        execution.setVariable("DELVfModVol_volumeOutputs", null);
        execution.setVariable("DELVfModVol_volumeGroupId", null);
        execution.setVariable("DELVfModVol_vnfType", null);
        execution.setVariable("DELVfModVol_serviceId", null);
        execution.setVariable("DELVfModVol_cloudRegion", null);
        execution.setVariable("DELVfModVol_cloudOwner", null);
        execution.setVariable("DELVfModVol_tenantId", null);
        execution.setVariable("DELVfModVol_volumeParams", null);
        execution.setVariable("DELVfModVol_volumeGroupHeatStackId", null);
        execution.setVariable("DELVfModVol_volumeGroupTenantId", null);
        execution.setVariable("DELVfModVol_queryAAIVolGrpResponse", null);
        execution.setVariable("DELVfModVol_messageId", null);
        execution.setVariable("DELVfModVol_deleteVnfARequest", null);
        execution.setVariable("DELVfModVol_updateInfraRequest", null);
        execution.setVariable("DELVfModVol_CompleteMsoProcessRequest", null);
        execution.setVariable("DELVfModVol_WorkflowException", null);
        execution.setVariable("DELVfModVol_TransactionSuccessIndicator", false);
        execution.setVariable("DELVfModVol_isErrorMessageException", false);
        execution.setVariable("DELVfModVol_syncResponseSent", false);
        return null;
    }

    /**
     * Perform initial processing, such as request validation, initialization of variables, etc. * @param execution
     */
    public void preProcessRequest(DelegateExecution execution) {
        Object isDebugEnabled = execution.getVariable("isDebugLogEnabled");
        preProcessRequest(execution, isDebugEnabled);
    }

    /**
     * This method is executed during the preProcessRequest task of the <class>DeleteVfModuleVolume.bpmn</class>
     * process.
     *
     * @param execution
     */
    public void preProcessRequest(DelegateExecution execution, Object isDebugLogEnabled) {

        InitializeProcessVariables(execution);

        String createVolumeIncoming = validateRequest(execution);

        // check if request is xml or json
        try {
            Map<String, Object> reqMap =
                    MAPPER.readValue(createVolumeIncoming, new TypeReference<Map<String, Object>>() {});
            logger.debug(" Request is in JSON format.");

            String serviceInstanceId = (String) execution.getVariable("serviceInstanceId");
            String volumeGroupId = (String) execution.getVariable("volumeGroupId");
            VidUtils vidUtils = new VidUtils(this);
            createVolumeIncoming =
                    vidUtils.createXmlVolumeRequest(reqMap, "DELETE_VF_MODULE_VOL", serviceInstanceId, volumeGroupId);
            execution.setVariable("DELVfModVol_isVidRequest", true);
        } catch (JsonProcessingException je) {
            logger.debug(" Request is in XML format.");
            // assume request is in XML format - proceed as usual to process XML request
        }

        String volumeXml = (String) utils.getNodeXml(createVolumeIncoming, "volume-request");
        String request =
                volumeXml.substring(Math.min(38, volumeXml.length())).trim().replace("tag0:", "").replace(":tag0", "");
        execution.setVariable("DELVfModVol_volumeRequest", request);

        String requestInfo = getRequiredNodeXml(execution, request, "request-info");
        execution.setVariable("DELVfModVol_requestInfo", requestInfo);
        String requestId = (String) execution.getVariable("mso-request-id");
        if (requestId == null || requestId.isEmpty()) {
            requestId = getRequiredNodeText(execution, requestInfo, "request-id");
        }
        execution.setVariable("DELVfModVol_requestId", requestId);
        execution.setVariable("DELVfModVol_source", getNodeTextForce(requestInfo, "source"));

        String volumeInputs = getRequiredNodeXml(execution, request, "volume-inputs");
        execution.setVariable("DELVfModVol_volumeInputs", volumeInputs);
        execution.setVariable("DELVfModVol_volumeGroupId",
                getRequiredNodeText(execution, volumeInputs, "volume-group-id"));
        execution.setVariable("DELVfModVol_vnfType", getRequiredNodeText(execution, volumeInputs, "vnf-type"));
        execution.setVariable("DELVfModVol_serviceId", utils.getNodeText(volumeInputs, "service-id"));
        execution.setVariable("DELVfModVol_tenantId", getRequiredNodeText(execution, volumeInputs, "tenant-id"));
        execution.setVariable("DELVfModVol_messageId", UUID.randomUUID().toString());
        execution.setVariable("DELVfModVol_volumeOutputs", utils.getNodeXml(request, "volume-outputs", false));
        execution.setVariable("DELVfModVol_volumeParams", utils.getNodeXml(request, "volume-params"));
        execution.setVariable("DELVfModVol_cloudRegion", utils.getNodeText(request, "aic-cloud-region"));
        execution.setVariable("DELVfModVol_cloudOwner", utils.getNodeText(request, "cloud-owner"));

        setBasicDBAuthHeader(execution, isDebugLogEnabled);

        logger.debug("Request: " + createVolumeIncoming);
    }

    public void sendSyncResponse (DelegateExecution execution, Object isDebugEnabled) {

        String volumeRequest = (String) execution.getVariable("DELVfModVol_volumeRequest");
        logger.debug(" DELVfModVol_volumeRequest - " + "\n" + volumeRequest);
        // RESTResponse (for API Handler (APIH) Reply Task)
        String deleteVolumeRequest =
                """
                <rest:RESTResponse xmlns:rest="http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd" statusCode="200">
                    <rest:payload xmlns:rest="http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd"
                        contentType="text/xml">
                        %s
                    </rest:payload>
                </rest:RESTResponse>""".formatted(volumeRequest);

        Object isVidRequest = execution.getVariable("DELVfModVol_isVidRequest");
        String syncResponse = "";

        if (Boolean.TRUE.equals(isVidRequest) || (isVidRequest instanceof String && !((String) isVidRequest).isEmpty())) {
        String serviceInstanceId = (String) execution.getVariable("serviceInstanceId");
        String volumeGroupId = (String) execution.getVariable("volumeGroupId");
            Object requestId = execution.getVariable("DELVfModVol_requestId");
            syncResponse = "{\"requestReferences\":{\"instanceId\":\"%s\",\"requestId\":\"%s\"}}".formatted(volumeGroupId, requestId);
        } else {
            syncResponse = utils.formatXml(deleteVolumeRequest);
        }

        execution.setVariable("DELVfModVol_syncResponseSent", true);

        sendWorkflowResponse(execution, 200, syncResponse);
    }

    public void sendSyncError(DelegateExecution execution, Object isDebugEnabled) {
        WorkflowException we = (WorkflowException) execution.getVariable("WorkflowException");
        Integer errorCode = we == null ? null : we.getErrorCode();
        String errorMessage = we == null ? null : we.getErrorMessage();
        // default to 400 since only invalid request will trigger this method
        sendWorkflowResponse(execution, 400, errorMessage);
    }

    public void callRESTQueryAAICloudRegion(DelegateExecution execution, Object isDebugEnabled) {

        String cloudRegion = (String) execution.getVariable("DELVfModVol_cloudRegion");

        AaiUtil aaiUtil = new AaiUtil(this);

        AAIResourceUri uri = AAIUriFactory.createResourceUri(
                AAIFluentTypeBuilder.cloudInfrastructure().cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion));
        String queryCloudRegionRequest = aaiUtil.createAaiUri(uri);

        execution.setVariable("DELVfModVol_queryCloudRegionRequest", queryCloudRegionRequest);

        cloudRegion = aaiUtil.getAAICloudReqion(execution, queryCloudRegionRequest, "PO", cloudRegion);

        ExceptionUtil exceptionUtil = new ExceptionUtil();

        if ((!"ERROR".equals(cloudRegion))) {
            if ("404".equals(execution.getVariable("DELVfModVol_queryCloudRegionReturnCode"))) {
                execution.setVariable("DELVfModVol_aicCloudRegion", "AAIAIC25");
            } else {
                execution.setVariable("DELVfModVol_aicCloudRegion", cloudRegion);
            }
            execution.setVariable("DELVfModVol_cloudRegion", cloudRegion);
            execution.setVariable("DELVfModVol_isCloudRegionGood", true);

        } else {
            logger.debug("AAI Query Cloud Region Unsuccessful.");
            execution.setVariable("DELVfModVol_isCloudRegionGood", false);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "AAI Query Cloud Region Unsuccessful. Return Code: "
                            + execution.getVariable("DELVfModVol_queryCloudRegionReturnCode"));
        }

        logger.debug(" is Cloud Region Good: " + execution.getVariable("DELVfModVol_isCloudRegionGood"));
    }

    /**
     * Query volume group by id
     *
     * @param execution
     */
    public void queryAAIForVolumeGroup(DelegateExecution execution, Object isDebugLogEnabled) {

        ExceptionUtil exceptionUtil = new ExceptionUtil();

        String volumeGroupId = (String) execution.getVariable("DELVfModVol_volumeGroupId");
        if (volumeGroupId == null) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "volume-group-id is not provided in the request");
            throw new IllegalArgumentException("volume-group-id is not provided in the request");
        }
        String cloudRegion = (String) execution.getVariable("DELVfModVol_aicCloudRegion");

        try {
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                    .cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion).volumeGroup(volumeGroupId));
            AAIResultWrapper volumeGroupWrapper = getAAIClient().get(uri);

            if (!volumeGroupWrapper.isEmpty()) {
                Optional<VolumeGroup> volumeGroupOp = volumeGroupWrapper.asBean(VolumeGroup.class);
                execution.setVariable("DELVfModVol_queryAAIVolGrpResponse", volumeGroupOp.get());
                String heatStackId = java.util.Objects.toString(volumeGroupOp.get().getHeatStackId(), "");
                execution.setVariable("DELVfModVol_volumeGroupHeatStackId", heatStackId);

                if (volumeGroupWrapper.getRelationships().isPresent()
                        && !volumeGroupWrapper.getRelationships().get().getRelatedUris(Types.VF_MODULE).isEmpty()) {
                    logger.debug("Volume Group " + volumeGroupId + " currently in use");
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                            "Volume Group " + volumeGroupId + " currently in use - found vf-module relationship.");
                }

                String volumeGroupTenantId = getTenantIdFromVolumeGroup(volumeGroupWrapper);
                if (volumeGroupTenantId == null) {
                    logger.debug("Could not find Tenant Id element in Volume Group with Volume Group Id "
                            + volumeGroupId + "");
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                            "Could not find Tenant Id element in Volume Group with Volume Group Id " + volumeGroupId
                                    + "");
                }

                execution.setVariable("DELVfModVol_volumeGroupTenantId", volumeGroupTenantId);
                logger.debug("Received Tenant Id " + volumeGroupTenantId
                        + " from AAI for Volume Group with Volume Group Id " + volumeGroupId);
            } else {
                logger.debug("Volume Group " + volumeGroupId + " not found in AAI");
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "Volume Group " + volumeGroupId + " not found in AAI. Response code: 404");
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            exceptionUtil.MapAAIExceptionToWorkflowException(e.getMessage(), execution);
            throw new BpmnError("MSOWorkflowException");
        }
    }

    /**
     * Extract the Tenant Id from the Volume Group information returned by AAI.
     *
     * @param volumeGroupXml Volume Group XML returned by AAI.
     * @return the Tenant Id extracted from the Volume Group information. "null" is returned if the Tenant Id is missing
     *         or could not otherwise be extracted.
     */
    private String getTenantIdFromVolumeGroup(AAIResultWrapper wrapper) {
        if (wrapper.getRelationships().isPresent()) {
            List<AAIResourceUri> tenantURIList = wrapper.getRelationships().get().getRelatedUris(Types.TENANT);
            if (!tenantURIList.isEmpty()) {
                return tenantURIList.get(0).getURIKeys().get(AAIFluentTypeBuilder.Types.TENANT.getUriParams().tenantId);
            }
        }
        return null;
    }

    public void prepareVnfAdapterDeleteRequest(DelegateExecution execution, Object isDebugLogEnabled) {
        Object cloudRegion = execution.getVariable("DELVfModVol_cloudRegion");
        Object cloudOwner = execution.getVariable("DELVfModVol_cloudOwner");
        Object tenantId = execution.getVariable("DELVfModVol_tenantId");
        String volumeGroupId = (String) execution.getVariable("DELVfModVol_volumeGroupId");
        Object volumeGroupHeatStackId = execution.getVariable("DELVfModVol_volumeGroupHeatStackId");
        Object requestId = execution.getVariable("DELVfModVol_requestId");
        Object serviceId = execution.getVariable("DELVfModVol_serviceId");
        String messageId = (String) execution.getVariable("DELVfModVol_messageId");
        String notificationUrl = createCallbackURL(execution, "VNFAResponse", messageId);
        String useQualifiedHostName = UrnPropertiesReader.getVariable("mso.use.qualified.host", execution);
        if ("true".equals(useQualifiedHostName)) {
                notificationUrl = utils.getQualifiedHostNameForCallback(notificationUrl);
        }

        String vnfAdapterRestRequest = """
                <deleteVolumeGroupRequest>
                    <cloudSiteId>%s</cloudSiteId>
                    <cloudOwner>%s</cloudOwner>
                    <tenantId>%s</tenantId>
                    <volumeGroupId>%s</volumeGroupId>
                    <volumeGroupStackId>%s</volumeGroupStackId>
                    <skipAAI>true</skipAAI>
                    <msoRequest>
                        <requestId>%s</requestId>
                        <serviceInstanceId>%s</serviceInstanceId>
                    </msoRequest>
                    <messageId>%s</messageId>
                    <notificationUrl>%s</notificationUrl>
                </deleteVolumeGroupRequest>""".formatted(MsoUtils.xmlEscape(cloudRegion), MsoUtils.xmlEscape(cloudOwner), MsoUtils.xmlEscape(tenantId), MsoUtils.xmlEscape(volumeGroupId), MsoUtils.xmlEscape(volumeGroupHeatStackId), MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(messageId), MsoUtils.xmlEscape(notificationUrl));
        vnfAdapterRestRequest = utils.formatXml(vnfAdapterRestRequest);
        execution.setVariable("DELVfModVol_deleteVnfARequest", vnfAdapterRestRequest);
        logger.debug("Request for VNFAdapter Rest:\n" + vnfAdapterRestRequest);
    }

    public void deleteVolGrpId(DelegateExecution execution, Object isDebugEnabled) {

        // get variables
        VolumeGroup volumeGroup = (VolumeGroup) execution.getVariable("DELVfModVol_queryAAIVolGrpResponse");
        String groupId = volumeGroup.getVolumeGroupId();
        String cloudRegion = (String) execution.getVariable("DELVfModVol_aicCloudRegion");

        ExceptionUtil exceptionUtil = new ExceptionUtil();
        try {
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                    .cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion).volumeGroup(groupId));
            getAAIClient().delete(uri);
            logger.debug("Volume group " + groupId + " deleted.");
        } catch (NotFoundException e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Volume group " + groupId + " not found for delete in AAI Response code: 404");
        } catch (Exception e1) {
            exceptionUtil.MapAAIExceptionToWorkflowException(e1.getMessage(), execution);
            throw new BpmnError("MSOWorkflowException");
        }
    }

    public void prepareDBRequest (DelegateExecution execution, Object isDebugLogEnabled) {

        WorkflowException workflowExceptionObj = (WorkflowException) execution.getVariable("WorkflowException");
        ExceptionUtil exceptionUtil = new ExceptionUtil();
        Object requestId = execution.getVariable("DELVfModVol_requestId");
        Object volOutputs = execution.getVariable("DELVfModVol_volumeOutputs");
        String statusMessage = "VolumeGroup successfully deleted";
        String progress = "100";
        String requestStatus = "COMPLETE";

        if (workflowExceptionObj != null) {
            statusMessage = (workflowExceptionObj.getErrorMessage());
            execution.setVariable("DELVfModVol_WorkflowExceptionMessage", statusMessage);
            execution.setVariable("DELVfModVol_WorkflowExceptionCode", workflowExceptionObj.getErrorCode());
            requestStatus = "FAILURE";
            progress = "";
        }

        String updateInfraRequest = """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                    xmlns:req="http://org.onap.so/requestsdb">
                    <soapenv:Header/>
                    <soapenv:Body>
                        <req:updateInfraRequest>
                            <requestId>%s</requestId>
                            <lastModifiedBy>BPMN</lastModifiedBy>
                            <statusMessage>%s</statusMessage>
                            <requestStatus>%s</requestStatus>
                            <progress>%s</progress>
                            <vnfOutputs>%s</vnfOutputs>
                        </req:updateInfraRequest>
                    </soapenv:Body>
                </soapenv:Envelope>""".formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(statusMessage), MsoUtils.xmlEscape(requestStatus), MsoUtils.xmlEscape(progress), MsoUtils.xmlEscape(volOutputs));

        updateInfraRequest = utils.formatXml(updateInfraRequest);
        execution.setVariable("DELVfModVol_updateInfraRequest", updateInfraRequest);
        logger.debug("Request for Update Infra Request:\n" + updateInfraRequest);

    }

    public void prepareCompletionHandlerRequest (DelegateExecution execution, Object isDebugLogEnabled) {
        Object requestId = execution.getVariable("mso-request-id");
        Object source = execution.getVariable("DELVfModVol_source");
        String msoCompletionRequest =
            """
                <aetgt:MsoCompletionRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                    xmlns:ns="http://org.onap/so/request/types/v1">
                    <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                        <request-id>%s</request-id>
                        <action>DELETE</action>
                        <source>%s</source>
                    </request-info>
                    <aetgt:status-message>Volume Group has been deleted successfully.</aetgt:status-message>
                    <aetgt:mso-bpel-name>BPMN VF Module Volume action: DELETE</aetgt:mso-bpel-name>
                </aetgt:MsoCompletionRequest>""".formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source));

        String xmlMsoCompletionRequest = utils.formatXml(msoCompletionRequest);
        execution.setVariable("DELVfModVol_CompleteMsoProcessRequest", xmlMsoCompletionRequest);
        logger.debug(" Overall SUCCESS Response going to CompleteMsoProcess - " + "\n" + xmlMsoCompletionRequest);

    }

    public void prepareFalloutHandler (DelegateExecution execution) {

        execution.setVariable("DELVfModVol_Success", false);
        String requestId = (String) execution.getVariable("DELVfModVol_requestId");
        String source = (String) execution.getVariable("DELVfModVol_source");

        WorkflowException workflowExceptionObj = (WorkflowException) execution.getVariable("WorkflowException");
        String errorMessage = workflowExceptionObj.getErrorMessage();
        int errorCode = workflowExceptionObj.getErrorCode();

        String falloutHandlerRequest =
            """
                <aetgt:FalloutHandlerRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                    xmlns:ns="http://org.onap/so/request/types/v1"
                    xmlns:wfsch="http://org.onap/so/workflow/schema/v1">
                    <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                        <request-id>%s</request-id>
                        <action>DELETE</action>
                        <source>%s</source>
                    </request-info>
                    <aetgt:WorkflowException>
                        <aetgt:ErrorMessage>%s</aetgt:ErrorMessage>
                        <aetgt:ErrorCode>%s</aetgt:ErrorCode>
                    </aetgt:WorkflowException>
                </aetgt:FalloutHandlerRequest>""".formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(errorMessage), MsoUtils.xmlEscape(errorCode));

        // Format Response
        String xmlHandlerRequest = utils.formatXml(falloutHandlerRequest);
        logger.debug(xmlHandlerRequest);

        execution.setVariable("DELVfModVol_FalloutHandlerRequest", xmlHandlerRequest);
        logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                "Overall Error Response going to FalloutHandler", "BPMN",
                ErrorCode.UnknownError.getValue(), "\n" + xmlHandlerRequest);
    }

    /**
     * Create a WorkflowException for the error case where the Tenant Id from AAI did not match the Tenant Id in the
     * incoming request.
     *
     * @param execution The flow's execution instance.
     */
    public void handleTenantIdMismatch(DelegateExecution execution, Object isDebugLogEnabled) {

        String volumeGroupId = (String) execution.getVariable("DELVfModVol_volumeGroupId");
        Object aicCloudRegion = execution.getVariable("DELVfModVol_aicCloudRegion");
        Object tenantId = execution.getVariable("DELVfModVol_tenantId");
        Object volumeGroupTenantId = execution.getVariable("DELVfModVol_volumeGroupTenantId");
        String errorMessage = "TenantId " + tenantId + " in incoming request does not match Tenant Id "
                + volumeGroupTenantId + " retrieved from AAI for Volume Group Id " + volumeGroupId;
        logger.error(LoggingAnchor.FOUR, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                "Error in DeleteVfModuleVolume: " + "\n" + errorMessage, "BPMN", ErrorCode.UnknownError.getValue());

        ExceptionUtil exceptionUtil = new ExceptionUtil();
        exceptionUtil.buildWorkflowException(execution, 5000, errorMessage);

    }

    private void runTask(DelegateExecution execution, Runnable operation) {
        try {
            operation.run();
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            logger.debug("Unexpected volume workflow error", ex);
            new ExceptionUtil().buildAndThrowWorkflowException(execution, 9999, ex.getMessage());
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DeleteVfModuleVolumeInfraV1 processor = new DeleteVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.preProcessRequest(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DeleteVfModuleVolumeInfraV1 processor = new DeleteVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.sendSyncResponse(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class CallRESTQueryAAICloudRegion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DeleteVfModuleVolumeInfraV1 processor = new DeleteVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.callRESTQueryAAICloudRegion(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class PrepareVnfAdapterDeleteRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DeleteVfModuleVolumeInfraV1 processor = new DeleteVfModuleVolumeInfraV1();
            processor.runTask(execution, () -> processor.prepareVnfAdapterDeleteRequest(execution,
                    execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class QueryAAIForVolumeGroup implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DeleteVfModuleVolumeInfraV1 processor = new DeleteVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.queryAAIForVolumeGroup(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class HandleTenantIdMismatch implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DeleteVfModuleVolumeInfraV1 processor = new DeleteVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.handleTenantIdMismatch(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class SendSyncError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DeleteVfModuleVolumeInfraV1 processor = new DeleteVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.sendSyncError(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class PrepareFalloutHandler implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            // The legacy two-argument dispatch found no matching fallout builder.
        }
    }

    public static final class PrepareDBRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DeleteVfModuleVolumeInfraV1 processor = new DeleteVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.prepareDBRequest(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class PrepareCompletionHandlerRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DeleteVfModuleVolumeInfraV1 processor = new DeleteVfModuleVolumeInfraV1();
            processor.runTask(execution, () -> processor.prepareCompletionHandlerRequest(execution,
                    execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class SetSuccess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("DELVfModVol_TransactionSuccessIndicator", true);
        }
    }

    public static final class DeleteVolGrpId implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DeleteVfModuleVolumeInfraV1 processor = new DeleteVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.deleteVolGrpId(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }
}
