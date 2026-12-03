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

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jakarta.ws.rs.NotFoundException;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.VolumeGroup;
import org.onap.aai.domain.yang.VolumeGroups;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.common.scripts.AaiUtil;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.VfModuleBase;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.constants.Defaults;
import org.onap.so.db.catalog.beans.OrchestrationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoCreateVfModuleVolumeV2 extends VfModuleBase {

    private static final Logger logger = LoggerFactory.getLogger(DoCreateVfModuleVolumeV2.class);
    private String prefix = "DCVFMODVOLV2_";
    private JsonUtils jsonUtil = new JsonUtils();
    private ExceptionUtil exceptionUtil = new ExceptionUtil();


    /**
     * Perform initial processing, such as request validation, initialization of variables, etc. * @param execution
     */
    @Override
    public void preProcessRequest(DelegateExecution execution) {
        Object isDebugEnabled = execution.getVariable("isDebugLogEnabled");
        preProcessRequest(execution, isDebugEnabled);
    }

    public void preProcessRequest(DelegateExecution execution, Object isDebugLogEnabled) {

        execution.setVariable("prefix", prefix);
        execution.setVariable(prefix + "SuccessIndicator", false);
        execution.setVariable(prefix + "isPONR", false);

        displayInput(execution, isDebugLogEnabled);
        setRollbackData(execution, isDebugLogEnabled);
        setRollbackEnabled(execution, isDebugLogEnabled);


        String tenantId = Objects.toString(execution.getVariable("tenantId"), null);
        if (tenantId == null) {
            String cloudConfiguration = Objects.toString(execution.getVariable("cloudConfiguration"), null);
            tenantId = jsonUtil.getJsonValue(cloudConfiguration, "cloudConfiguration.tenantId");
            execution.setVariable("tenantId", tenantId);
        }

        String cloudSiteId = Objects.toString(execution.getVariable("lcpCloudRegionId"), null);
        if (cloudSiteId == null) {
            String cloudConfiguration = Objects.toString(execution.getVariable("cloudConfiguration"), null);
            cloudSiteId = jsonUtil.getJsonValue(cloudConfiguration, "cloudConfiguration.lcpCloudRegionId");
            String cloudOwner = jsonUtil.getJsonValue(cloudConfiguration, "cloudConfiguration.cloudOwner");
            execution.setVariable("lcpCloudRegionId", cloudSiteId);
            execution.setVariable("cloudOwner", cloudOwner);
        }

        // Extract attributes from modelInfo
        String vfModuleModelInfo = Objects.toString(execution.getVariable("vfModuleModelInfo"), null);

        // modelCustomizationUuid
        String modelCustomizationUuid = jsonUtil.getJsonValue(vfModuleModelInfo, "modelCustomizationUuid");
        execution.setVariable("modelCustomizationId", modelCustomizationUuid);
        logger.debug("modelCustomizationId: " + modelCustomizationUuid);

        // modelName
        String modelName = jsonUtil.getJsonValue(vfModuleModelInfo, "modelName");
        execution.setVariable("modelName", modelName);
        logger.debug("modelName: " + modelName);

        // The following is used on the get Generic Service Instance call
        execution.setVariable("GENGS_type", "service-instance");
    }


    /**
     * Display input variables
     *
     * @param execution
     * @param isDebugLogEnabled
     */
    public void displayInput(DelegateExecution execution, Object isDebugLogEnabled) {
        List<String> input = List.of("mso-request-id", "msoRequestId", "isDebugLogEnabled", "disableRollback",
                "failIfExists", "serviceInstanceId", "vnfId", "vnfName", "tenantId", "volumeGroupId", "volumeGroupName",
                "lcpCloudRegionId", "vnfType", "vfModuleModelInfo", "asdcServiceModelVersion", "test-volume-group-name",
                "test-volume-group-id", "vfModuleInputParams");

        logger.debug("Begin input: ");
        for (String variable : input) {
            logger.debug("{}: {}", variable, execution.getVariable(variable));
        }
        logger.debug("End input.");
    }


    /**
     * Define and set rollbackdata object
     *
     * @param execution
     * @param isDebugEnabled
     */
    public void setRollbackData(DelegateExecution execution, Object isDebugEnabled) {
        RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
        if (rollbackData == null) {
            rollbackData = new RollbackData();
        }
        String volumeGroupName = Objects.toString(execution.getVariable("volumeGroupName"), null);
        rollbackData.put("DCVFMODULEVOL", "volumeGroupName", volumeGroupName);
        execution.setVariable("rollbackData", rollbackData);
    }


    /**
     * Gets the service instance uri from aai
     */
    public void getServiceInstance(DelegateExecution execution) {
        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);

            AAIResourcesClient resourceClient = new AAIResourcesClient();
            AAIResourceUri uri =
                    AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));

            if (!resourceClient.exists(uri)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Service instance was not found in aai");
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in getServiceInstance. " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
        }
    }

    /**
     * Get cloud region
     *
     * @param execution
     * @param isDebugEnabled
     */
    public void callRESTQueryAAICloudRegion(DelegateExecution execution, Object isDebugEnabled) {

        String cloudRegion = Objects.toString(execution.getVariable("lcpCloudRegionId"), null);
        logger.debug("Request cloud region is: " + cloudRegion);

        AaiUtil aaiUtil = new AaiUtil(this);

        AAIResourceUri uri = AAIUriFactory.createResourceUri(
                AAIFluentTypeBuilder.cloudInfrastructure().cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion));
        String queryCloudRegionRequest = aaiUtil.createAaiUri(uri);

        cloudRegion = aaiUtil.getAAICloudReqion(execution, queryCloudRegionRequest, "PO", cloudRegion);

        String aaiCloudRegion = aaiUtil.getAAICloudReqion(execution, queryCloudRegionRequest, "AAI", cloudRegion);
        if ((!"ERROR".equals(aaiCloudRegion))) {
            execution.setVariable("lcpCloudRegionId", aaiCloudRegion);
            logger.debug("AIC Cloud Region for AAI: " + aaiCloudRegion);
        } else {
            String errorMessage = "AAI Query Cloud Region Unsuccessful. Return Code: "
                    + execution.getVariable(prefix + "queryCloudRegionReturnCode");
            logger.debug("{}", errorMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, errorMessage);
        }

        String poCloudRegion = aaiUtil.getAAICloudReqion(execution, queryCloudRegionRequest, "PO", cloudRegion);
        if ((!"ERROR".equals(poCloudRegion))) {
            execution.setVariable("poLcpCloudRegionId", poCloudRegion);
            logger.debug("AIC Cloud Region for PO: " + poCloudRegion);
        } else {
            String errorMessage = "AAI Query Cloud Region Unsuccessful. Return Code: "
                    + execution.getVariable(prefix + "queryCloudRegionReturnCode");
            logger.debug("{}", errorMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, errorMessage);
        }

        RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
        rollbackData.put("DCVFMODULEVOL", "aiccloudregion", cloudRegion);
    }


    /**
     * Query AAI volume group by name
     *
     * @param execution
     * @param isDebugEnabled
     */
    public void callRESTQueryAAIVolGrpName(DelegateExecution execution, Object isDebugEnabled) {

        String volumeGroupName = Objects.toString(execution.getVariable("volumeGroupName"), null);
        String cloudRegion = Objects.toString(execution.getVariable("lcpCloudRegionId"), null);

        try {
            AAIPluralResourceUri uri = AAIUriFactory
                    .createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                            .cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion).volumeGroups())
                    .queryParam("volume-group-name", volumeGroupName);
            Optional<VolumeGroups> volumeGroups = getAAIClient().get(VolumeGroups.class, uri);
            if (volumeGroups.isPresent()) {
                VolumeGroup volumeGroup = volumeGroups.get().getVolumeGroup().get(0);
                execution.setVariable(prefix + "AaiReturnCode", 200);
                execution.setVariable("queriedVolumeGroupId", volumeGroup.getVolumeGroupId());
                logger.debug("Volume Group Name {} exists in AAI.", volumeGroupName);
            } else {
                execution.setVariable(prefix + "AaiReturnCode", 404);
                exceptionUtil.buildAndThrowWorkflowException(execution, 25000,
                        "Volume Group Name " + volumeGroupName + " does not exist in AAI.");
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception e) {
            execution.setVariable(prefix + "AaiReturnCode", 500);
            exceptionUtil.buildAndThrowWorkflowException(execution, 25000,
                    "Exception in get volume group by name: " + e.getMessage());
        }
    }


    /**
     * Create a WorkflowException
     *
     * @param execution
     * @param isDebugEnabled
     */
    public void buildWorkflowException(DelegateExecution execution, int errorCode, Object errorMessage) {
        logger.debug("{}", errorMessage);
        exceptionUtil.buildWorkflowException(execution, 2500, Objects.toString(errorMessage, null));
    }


    /**
     * Create a WorkflowException
     *
     * @param execution
     * @param isDebugEnabled
     */
    public void handleError(DelegateExecution execution, Object isDebugEnabled) {
        WorkflowException we = (WorkflowException) execution.getVariable("WorkflowException");
        if (we == null) {
            exceptionUtil.buildWorkflowException(execution, 2500, "Enexpected error encountered!");
        }
        throw new BpmnError("MSOWorkflowException");
    }


    /**
     * Create volume group in AAI
     *
     * @param execution
     * @param isDebugEnabled
     */
    public void callRESTCreateAAIVolGrpName(DelegateExecution execution, Object isDebugEnabled) {

        String vnfId = Objects.toString(execution.getVariable("vnfId"), null);
        String volumeGroupId = Objects.toString(execution.getVariable("volumeGroupId"), null);
        String volumeName = Objects.toString(execution.getVariable("volumeGroupName"), null);
        String modelCustomizationId = Objects.toString(execution.getVariable("modelCustomizationId"), null);
        String vnfType = Objects.toString(execution.getVariable("vnfType"), null);
        String tenantId = Objects.toString(execution.getVariable("tenantId"), null);
        String cloudRegion = Objects.toString(execution.getVariable("lcpCloudRegionId"), null);
        String cloudOwner = Objects.toString(execution.getVariable("cloudOwner"), null);

        String testGroupId = Objects.toString(execution.getVariable("test-volume-group-id"), null);
        if (testGroupId != null && !testGroupId.trim().isEmpty()) {
            logger.debug("test volumeGroupId is present: " + testGroupId);
            volumeGroupId = testGroupId;
            execution.setVariable("test-volume-group-name", "MSOTESTVOL101a-vSAMP12_base_vol_module-0");
        }

        VolumeGroup volumeGroup = new VolumeGroup();
        volumeGroup.setVolumeGroupId(volumeGroupId);
        volumeGroup.setVolumeGroupName(volumeName);
        volumeGroup.setVnfType(vnfType);
        volumeGroup.setOrchestrationStatus(OrchestrationStatus.PENDING.toString());
        volumeGroup.setModelCustomizationId(modelCustomizationId);

        logger.debug("volumeGroupId to be used: " + volumeGroupId);

        AAIResourceUri volumeGroupUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                .cloudRegion(cloudOwner, cloudRegion).volumeGroup(volumeGroupId));
        AAIResourceUri tenantUri = AAIUriFactory.createResourceUri(
                AAIFluentTypeBuilder.cloudInfrastructure().cloudRegion(cloudOwner, cloudRegion).tenant(tenantId));
        AAIResourceUri vnfUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId));
        try {
            getAAIClient().create(volumeGroupUri, volumeGroup);
            getAAIClient().connect(volumeGroupUri, vnfUri);
            getAAIClient().connect(volumeGroupUri, tenantUri);
            execution.setVariable("queriedVolumeGroupId", volumeGroupId);
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            rollbackData.put("DCVFMODULEVOL", "isAAIRollbackNeeded", "true");
        } catch (NotFoundException ignored) {
            execution.setVariable(prefix + "isErrorMessageException", true);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Unable to create volume group in AAI. Response code: 404");
        } catch (Exception ex) {
            execution.setVariable(prefix + "isErrorMessageException", true);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, ex.getMessage());
        }
    }

    /**
     * Prepare VNF adapter create request XML
     *
     * @param execution
     */
    public void prepareVnfAdapterCreateRequest(DelegateExecution execution, Object isDebugEnabled) {

        GenericVnf aaiGenericVnfResponse = (GenericVnf) execution.getVariable(prefix + "AAIQueryGenericVfnResponse");
        String vnfId = aaiGenericVnfResponse.getVnfId();
        String vnfName = aaiGenericVnfResponse.getVnfName();
        String vnfType = aaiGenericVnfResponse.getVnfType();

        String requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
        String serviceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
        String cloudSiteId = Objects.toString(execution.getVariable("poLcpCloudRegionId"), null);
        String tenantId = Objects.toString(execution.getVariable("tenantId"), null);
        String volumeGroupId = Objects.toString(execution.getVariable("volumeGroupId"), null);
        String volumeGroupName = Objects.toString(execution.getVariable("volumeGroupName"), null);

        String vnfVersion = Objects.toString(execution.getVariable("asdcServiceModelVersion"), null);
        String vnfModuleType = Objects.toString(execution.getVariable("modelName"), null);

        String modelCustomizationId = Objects.toString(execution.getVariable("modelCustomizationId"), null);

        // for testing
        logger.debug("volumeGroupId: " + volumeGroupId);
        String testGroupId = Objects.toString(execution.getVariable("test-volume-group-id"), null);
        if (testGroupId != null && !testGroupId.trim().isEmpty()) {
            logger.debug("test volumeGroupId is present: " + testGroupId);
            volumeGroupId = testGroupId;
            execution.setVariable("test-volume-group-name", "MSOTESTVOL101a-vSAMP12_base_vol_module-0");
        }
        logger.debug("volumeGroupId to be used: " + volumeGroupId);

        // volume group parameters

        String volumeGroupParams = "";
        StringBuilder sbParams = new StringBuilder();
        Map<?, ?> paramsMap = (Map<?, ?>) execution.getVariable("vfModuleInputParams");
        for (Map.Entry<?, ?> entry : paramsMap.entrySet()) {
            String paramsXml;
            Object paramName = entry.getKey();
            Object paramValue = entry.getValue();
            paramsXml =
                    "\t<entry>\n" + "\t\t\t   <key>" + MsoUtils.xmlEscape(paramName) + "</key>\n" + "\t\t\t   <value>"
                            + MsoUtils.xmlEscape(paramValue) + "</value>\n" + "\t\t\t</entry>\n" + "\t\t\t";
            sbParams.append(paramsXml);
        }

        volumeGroupParams = sbParams.toString();
        logger.debug("volumeGroupParams: " + volumeGroupParams);

        Object backoutOnFailure = execution.getVariable(prefix + "backoutOnFailure");
        logger.debug("backoutOnFailure: " + backoutOnFailure);

        Object failIfExists = execution.getVariable("failIfExists");
        if (failIfExists == null) {
            failIfExists = "true";
        }

        String messageId = UUID.randomUUID().toString();
        logger.debug("messageId to be used is generated: " + messageId);

        String notificationUrl = createCallbackURL(execution, "VNFAResponse", messageId);
        Object useQualifiedHostName = UrnPropertiesReader.getVariable("mso.use.qualified.host", execution);
        if ("true".equals(useQualifiedHostName)) {
            notificationUrl = utils.getQualifiedHostNameForCallback(notificationUrl);
        }
        logger.debug("CreateVfModuleVolume - notificationUrl: " + notificationUrl);

        // build request
        String vnfSubCreateWorkflowRequest = "\n" + "\t\t\t<createVolumeGroupRequest>\n" + "\t\t\t\t<cloudSiteId>"
                + MsoUtils.xmlEscape(cloudSiteId) + "</cloudSiteId>\n" + "\t\t\t\t<tenantId>"
                + MsoUtils.xmlEscape(tenantId) + "</tenantId>\n" + "\t\t\t\t<vnfId>" + MsoUtils.xmlEscape(vnfId)
                + "</vnfId>\n" + "\t\t\t\t<vnfName>" + MsoUtils.xmlEscape(vnfName) + "</vnfName>\n"
                + "\t\t\t\t<volumeGroupId>" + MsoUtils.xmlEscape(volumeGroupId) + "</volumeGroupId>\n"
                + "\t\t\t\t<volumeGroupName>" + MsoUtils.xmlEscape(volumeGroupName) + "</volumeGroupName>\n"
                + "\t\t\t\t<vnfType>" + MsoUtils.xmlEscape(vnfType) + "</vnfType>\n" + "\t\t\t\t<vnfVersion>"
                + MsoUtils.xmlEscape(vnfVersion) + "</vnfVersion>\n" + "\t\t\t\t<vfModuleType>"
                + MsoUtils.xmlEscape(vnfModuleType) + "</vfModuleType>\n" + "\t\t\t\t<modelCustomizationUuid>"
                + MsoUtils.xmlEscape(modelCustomizationId) + "</modelCustomizationUuid>\n"
                + "\t\t\t\t<volumeGroupParams>\n" + "\t\t\t\t\t<entry>\n" + "\t\t\t\t\t\t<key>vnf_id</key>\n"
                + "\t\t\t\t\t\t<value>" + MsoUtils.xmlEscape(vnfId) + "</value>\n" + "\t\t\t\t\t</entry>\n"
                + "\t\t\t\t\t<entry>\n" + "\t\t\t\t\t\t<key>vnf_name</key>\n" + "\t\t\t\t\t\t<value>"
                + MsoUtils.xmlEscape(vnfName) + "</value>\n" + "\t\t\t\t\t</entry>\n" + "\t\t\t\t\t<entry>\n"
                + "\t\t\t\t\t\t<key>vf_module_id</key>\n" + "\t\t\t\t\t\t<value>" + MsoUtils.xmlEscape(volumeGroupId)
                + "</value>\n" + "\t\t\t\t\t</entry>\n" + "\t\t\t\t\t<entry>\n"
                + "\t\t\t\t\t\t<key>vf_module_name</key>\n" + "\t\t\t\t\t\t<value>"
                + MsoUtils.xmlEscape(volumeGroupName) + "</value>\n" + "\t\t\t\t\t</entry>\n" + "\t\t\t\t\t"
                + volumeGroupParams + "\n" + "\t\t\t    </volumeGroupParams>\n" + "\t\t\t\t<skipAAI>true</skipAAI>\n"
                + "\t\t\t\t<backout>" + MsoUtils.xmlEscape(backoutOnFailure) + "</backout>\n" + "\t\t\t\t<failIfExists>"
                + MsoUtils.xmlEscape(failIfExists) + "</failIfExists>\n" + "\t\t\t    <msoRequest>\n"
                + "\t\t\t        <requestId>" + MsoUtils.xmlEscape(requestId) + "</requestId>\n"
                + "\t\t\t        <serviceInstanceId>" + MsoUtils.xmlEscape(serviceId) + "</serviceInstanceId>\n"
                + "\t\t\t    </msoRequest>\n" + "\t\t\t    <messageId>" + MsoUtils.xmlEscape(messageId)
                + "</messageId>\n" + "\t\t\t    <notificationUrl>" + MsoUtils.xmlEscape(notificationUrl)
                + "</notificationUrl>\n" + "\t\t\t</createVolumeGroupRequest>\n" + "\t\t";

        String vnfSubCreateWorkflowRequestAsString = utils.formatXml(vnfSubCreateWorkflowRequest);
        logger.debug(vnfSubCreateWorkflowRequestAsString);
        logger.debug(vnfSubCreateWorkflowRequestAsString);
        execution.setVariable(prefix + "createVnfARequest", vnfSubCreateWorkflowRequestAsString);

        // build rollback request for use later if needed
        String vnfSubRollbackWorkflowRequest = buildRollbackVolumeGroupRequestXml(volumeGroupId, cloudSiteId, tenantId,
                requestId, serviceId, messageId, notificationUrl);

        logger.debug(
                "Sub Vnf flow rollback request: vnfSubRollbackWorkflowRequest " + "\n" + vnfSubRollbackWorkflowRequest);

        String vnfSubRollbackWorkflowRequestAsString = utils.formatXml(vnfSubRollbackWorkflowRequest);
        execution.setVariable(prefix + "rollbackVnfARequest", vnfSubRollbackWorkflowRequestAsString);
    }

    public String buildRollbackVolumeGroupRequestXml(Object volumeGroupId, Object cloudSiteId, Object tenantId,
            Object requestId, Object serviceId, Object messageId, Object notificationUrl) {

        String request = "\n" + "\t\t<rollbackVolumeGroupRequest>\n" + "\t\t\t<volumeGroupRollback>\n"
                + "\t\t\t   <volumeGroupId>" + MsoUtils.xmlEscape(volumeGroupId) + "</volumeGroupId>\n"
                + "\t\t\t   <volumeGroupStackId>{{VOLUMEGROUPSTACKID}}</volumeGroupStackId>\n" + "\t\t\t   <tenantId>"
                + MsoUtils.xmlEscape(tenantId) + "</tenantId>\n" + "\t\t\t   <cloudSiteId>"
                + MsoUtils.xmlEscape(cloudSiteId) + "</cloudSiteId>\n"
                + "\t\t\t   <volumeGroupCreated>true</volumeGroupCreated>\n" + "\t\t\t   <msoRequest>\n"
                + "\t\t\t      <requestId>" + MsoUtils.xmlEscape(requestId) + "</requestId>\n"
                + "\t\t\t      <serviceInstanceId>" + MsoUtils.xmlEscape(serviceId) + "</serviceInstanceId>\n"
                + "\t\t\t   </msoRequest>\n" + "\t\t\t   <messageId>" + MsoUtils.xmlEscape(messageId) + "</messageId>\n"
                + "\t\t\t</volumeGroupRollback>\n" + "\t\t\t<skipAAI>true</skipAAI>\n" + "\t\t\t<notificationUrl>"
                + MsoUtils.xmlEscape(notificationUrl) + "</notificationUrl>\n" + "\t\t</rollbackVolumeGroupRequest>\n"
                + "\t\t";

        return request;
    }

    public String updateRollbackVolumeGroupRequestXml(String rollbackRequest, String heatStackId) {
        String newRequest = rollbackRequest.replace("{{VOLUMEGROUPSTACKID}}", heatStackId);
        return newRequest;
    }

    /**
     * Validate VNF adapter response
     *
     * @param execution
     */
    public void validateVnfResponse(DelegateExecution execution, Object isDebugEnabled) {
        Object vnfSuccess = execution.getVariable("VNFREST_SuccessIndicator");
        logger.debug("vnfAdapterSuccessIndicator: " + vnfSuccess);
        if (Boolean.TRUE.equals(vnfSuccess)) {
            String createVnfAResponse = Objects.toString(execution.getVariable(prefix + "createVnfAResponse"), null);
            String heatStackID = getNodeText(createVnfAResponse, "volumeGroupStackId", null);
            String vnfRollbackRequest = Objects.toString(execution.getVariable(prefix + "rollbackVnfARequest"), null);
            String updatedVnfRollbackRequest = updateRollbackVolumeGroupRequestXml(vnfRollbackRequest, heatStackID);
            logger.debug("vnfAdapter rollback request: " + updatedVnfRollbackRequest);
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            rollbackData.put("DCVFMODULEVOL", "rollbackVnfARequest", updatedVnfRollbackRequest);
            rollbackData.put("DCVFMODULEVOL", "isCreateVnfRollbackNeeded", "true");
        }
    }


    /**
     * Update voulume group in AAI
     *
     * @TODO: Can we re-use the create method??
     * @param execution
     * @param isDebugEnabled
     */
    public void callRESTUpdateCreatedVolGrpName(DelegateExecution execution, Object isDebugEnabled) {
        String volumeGroupId = Objects.toString(execution.getVariable("queriedVolumeGroupId"), null);
        String modelCustomizationId = Objects.toString(execution.getVariable("modelCustomizationId"), null);
        String cloudRegion = Objects.toString(execution.getVariable("lcpCloudRegionId"), null);
        String cloudOwner = Objects.toString(execution.getVariable("cloudOwner"), null);
        String createVnfAResponse = Objects.toString(execution.getVariable(prefix + "createVnfAResponse"), null);
        String heatStackID = getNodeText(createVnfAResponse, "volumeGroupStackId", null);
        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                .cloudRegion(cloudOwner, cloudRegion).volumeGroup(volumeGroupId));

        execution.setVariable(prefix + "heatStackId", heatStackID);

        VolumeGroup volumeGroup = new VolumeGroup();
        volumeGroup.setHeatStackId(heatStackID);
        volumeGroup.setModelCustomizationId(modelCustomizationId);
        try {
            getAAIClient().update(uri, volumeGroup);
            execution.setVariable(prefix + "isPONR", true);
        } catch (NotFoundException ignored) {
            execution.setVariable(prefix + "isErrorMessageException", true);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Unable to update volume group in AAI. Response code: 404");
        } catch (BpmnError error) {
            throw error;
        } catch (Exception e) {
            execution.setVariable(prefix + "isErrorMessageException", true);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "AAI Adapter Query Failed. " + e.getMessage());
        }
    }


    /**
     * Query AAI Generic VNF
     *
     * @param execution
     * @param isDebugEnabled
     */
    public void callRESTQueryAAIGenericVnf(DelegateExecution execution, Object isDebugEnabled) {

        String vnfId = Objects.toString(execution.getVariable("vnfId"), null);
        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId));
        try {
            Optional<GenericVnf> genericVnf = getAAIClient().get(GenericVnf.class, uri);
            if (genericVnf.isPresent()) {
                execution.setVariable(prefix + "AAIQueryGenericVfnResponse", genericVnf.get());
            } else {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "Generic vnf " + vnfId + " was not found in AAI. Return code: 404.");
            }
        } catch (Exception e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Exception in get generic VNF: " + e.getMessage());
        }
    }


    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    private void runTask(DelegateExecution execution, Runnable operation) {
        try {
            operation.run();
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            logger.debug("Unexpected volume workflow error", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 9999, error.getMessage());
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeV2 processor = new DoCreateVfModuleVolumeV2();
            processor.runTask(execution,
                    () -> processor.preProcessRequest(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class CallRESTQueryAAICloudRegion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeV2 processor = new DoCreateVfModuleVolumeV2();
            processor.runTask(execution,
                    () -> processor.callRESTQueryAAICloudRegion(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class CallRESTQueryAAIGenericVnf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeV2 processor = new DoCreateVfModuleVolumeV2();
            processor.runTask(execution,
                    () -> processor.callRESTQueryAAIGenericVnf(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class CallRESTQueryAAIVolGrpName implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeV2 processor = new DoCreateVfModuleVolumeV2();
            processor.runTask(execution,
                    () -> processor.callRESTQueryAAIVolGrpName(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class CallRESTCreateAAIVolGrpName implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeV2 processor = new DoCreateVfModuleVolumeV2();
            processor.runTask(execution,
                    () -> processor.callRESTCreateAAIVolGrpName(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class SetSuccessIndicator implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeV2 processor = new DoCreateVfModuleVolumeV2();
            processor.runTask(execution, () -> processor.setSuccessIndicator(execution, true));
        }
    }

    public static final class CallRESTUpdateCreatedVolGrpName implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeV2 processor = new DoCreateVfModuleVolumeV2();
            processor.runTask(execution, () -> processor.callRESTUpdateCreatedVolGrpName(execution,
                    execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class PrepareVnfAdapterCreateRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeV2 processor = new DoCreateVfModuleVolumeV2();
            processor.runTask(execution, () -> processor.prepareVnfAdapterCreateRequest(execution,
                    execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class ValidateVnfResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeV2 processor = new DoCreateVfModuleVolumeV2();
            processor.runTask(execution,
                    () -> processor.validateVnfResponse(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }
}
