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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.util.concurrent.Uninterruptibles;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.io.StringReader;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.bpmn.common.scripts.AaiUtil;
import org.onap.so.bpmn.common.scripts.CatalogDbUtils;
import org.onap.so.bpmn.common.scripts.CatalogDbUtilsFactory;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.NetworkUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.common.scripts.VfModuleBase;
import org.onap.so.bpmn.common.util.OofInfraUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.DecomposeJsonUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.onap.so.constants.Defaults;
import org.onap.so.db.catalog.beans.HomingInstance;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

public class DoCreateVfModule extends VfModuleBase {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateVfModule.class);
    private static final ObjectMapper mapper = new ObjectMapper();
    private final HttpClientFactory httpClientFactory = new HttpClientFactory();

    private String prefix = "DCVFM_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
    private OofInfraUtils oofInfraUtils = new OofInfraUtils();
    private CatalogDbUtils catalogDbUtils = new CatalogDbUtilsFactory().create();
    private DecomposeJsonUtil decomposeJsonUtils = createLegacyDecomposeJsonUtil();

    /**
     * Validates the request message and sets up the workflow.
     *
     * @param execution the execution
     */
    public void preProcessRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preProcessRequest(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);

        execution.setVariable("prefix", prefix);
        try {
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            if (rollbackData == null) {
                rollbackData = new RollbackData();
            }

            execution.setVariable("DCVFM_vnfParamsExistFlag", false);
            execution.setVariable("DCVFM_oamManagementV4Address", "");
            execution.setVariable("DCVFM_oamManagementV6Address", "");

            String request = value(execution, "DoCreateVfModuleRequest");

            if (request == null || request.isEmpty()) {

                String vfModuleModelInfo = value(execution, "vfModuleModelInfo");

                String serviceModelInfo = value(execution, "serviceModelInfo");
                logger.debug("serviceModelInfo: " + serviceModelInfo);
                String modelInvariantUuid = jsonUtil.getJsonValue(serviceModelInfo, "modelInvariantUuid");
                logger.debug("modelInvariantUuid: " + modelInvariantUuid);

                String vnfModelInfo = value(execution, "vnfModelInfo");

                String tenantId = value(execution, "tenantId");
                execution.setVariable("DCVFM_tenantId", tenantId);
                rollbackData.put("VFMODULE", "tenantid", tenantId);

                String volumeGroupId = value(execution, "volumeGroupId");
                execution.setVariable("DCVFM_volumeGroupId", volumeGroupId);

                String volumeGroupName = value(execution, "volumeGroupName");
                execution.setVariable("DCVFM_volumeGroupName", volumeGroupName);

                String cloudSiteId = value(execution, "lcpCloudRegionId");
                execution.setVariable("DCVFM_cloudSiteId", cloudSiteId);
                rollbackData.put("VFMODULE", "aiccloudregion", cloudSiteId);
                logger.debug("cloudSiteId: " + cloudSiteId);

                String cloudOwner = value(execution, "cloudOwner");
                execution.setVariable("DCVFM_cloudOwner", cloudOwner);
                rollbackData.put("VFMODULE", "cloudOwner", cloudOwner);
                logger.debug("cloudOwner: " + cloudOwner);

                String vnfType = value(execution, "vnfType");
                execution.setVariable("DCVFM_vnfType", vnfType);
                rollbackData.put("VFMODULE", "vnftype", vnfType);
                logger.debug("vnfType: " + vnfType);

                String vnfName = value(execution, "vnfName");
                execution.setVariable("DCVFM_vnfName", vnfName);
                rollbackData.put("VFMODULE", "vnfname", vnfName);
                logger.debug("vnfName: " + vnfName);

                String vnfId = value(execution, "vnfId");
                execution.setVariable("DCVFM_vnfId", vnfId);
                rollbackData.put("VFMODULE", "vnfid", vnfId);
                logger.debug("vnfId: " + vnfId);

                String vfModuleName = value(execution, "vfModuleName");
                execution.setVariable("DCVFM_vfModuleName", vfModuleName);
                rollbackData.put("VFMODULE", "vfmodulename", vfModuleName);
                logger.debug("vfModuleName: " + vfModuleName);

                String vfModuleModelName = jsonUtil.getJsonValue(vfModuleModelInfo, "modelName");
                execution.setVariable("DCVFM_vfModuleModelName", vfModuleModelName);
                rollbackData.put("VFMODULE", "vfmodulemodelname", vfModuleModelName);
                logger.debug("vfModuleModelName: " + vfModuleModelName);

                String modelCustomizationUuid = jsonUtil.getJsonValue(vfModuleModelInfo, "modelCustomizationUuid");
                execution.setVariable("DCVFM_modelCustomizationUuid", modelCustomizationUuid);
                rollbackData.put("VFMODULE", "modelcustomizationuuid", modelCustomizationUuid);
                logger.debug("modelCustomizationUuid: " + modelCustomizationUuid);

                String vfModuleId = value(execution, "vfModuleId");
                execution.setVariable("DCVFM_vfModuleId", vfModuleId);
                logger.debug("vfModuleId: " + vfModuleId);
                String requestId = value(execution, "msoRequestId");
                execution.setVariable("DCVFM_requestId", requestId);
                logger.debug("requestId: " + requestId);
                rollbackData.put("VFMODULE", "msorequestid", requestId);

                execution.setVariable("mso-request-id", requestId);

                String serviceId = value(execution, "serviceId");
                execution.setVariable("DCVFM_serviceId", serviceId);
                logger.debug("serviceId: " + serviceId);

                String serviceInstanceId = value(execution, "serviceInstanceId");
                execution.setVariable("DCVFM_serviceInstanceId", serviceInstanceId);
                rollbackData.put("VFMODULE", "serviceInstanceId", serviceInstanceId);
                logger.debug("serviceInstanceId: " + serviceInstanceId);

                String source = "VID";
                execution.setVariable("DCVFM_source", source);
                rollbackData.put("VFMODULE", "source", source);
                logger.debug("source: " + source);

                Object disableRollback = execution.getVariable("disableRollback");
                boolean backoutOnFailure = true;
                if (disableRollback != null && Boolean.TRUE.equals(disableRollback)) {
                    backoutOnFailure = false;
                }
                execution.setVariable("DCVFM_backoutOnFailure", backoutOnFailure);
                logger.debug("backoutOnFailure: " + backoutOnFailure);

                Object isBaseVfModule = execution.getVariable("isBaseVfModule");
                execution.setVariable("DCVFM_isBaseVfModule", isBaseVfModule);
                logger.debug("isBaseVfModule: " + isBaseVfModule);

                String asdcServiceModelVersion = value(execution, "asdcServiceModelVersion");
                execution.setVariable("DCVFM_asdcServiceModelVersion", asdcServiceModelVersion);
                logger.debug("asdcServiceModelVersion: " + asdcServiceModelVersion);

                execution.setVariable("DCVFM_personaModelId",
                        jsonUtil.getJsonValue(vfModuleModelInfo, "modelInvariantUuid"));

                execution.setVariable("DCVFM_personaModelVersion",
                        jsonUtil.getJsonValue(vfModuleModelInfo, "modelUuid"));

                String vfModuleLabel = value(execution, "vfModuleLabel");
                if (vfModuleLabel != null) {
                    execution.setVariable("DCVFM_vfModuleLabel", vfModuleLabel);
                    logger.debug("vfModuleLabel: " + vfModuleLabel);
                }

                String uuid = value(execution, "DCVFM_uuid");
                if (uuid == null) {
                    uuid = UUID.randomUUID().toString();
                    logger.debug("Generated messageId (UUID) is: " + uuid);
                } else {
                    logger.debug("Found messageId (UUID) is: " + uuid);
                }

                String isVidRequest = value(execution, "isVidRequest");

                if (isVidRequest == null || isVidRequest.isEmpty()) {
                    execution.setVariable("isVidRequest", "true");
                }

                String globalSubscriberId = value(execution, "globalSubscriberId");
                execution.setVariable("DCVFM_globalSubscriberId", globalSubscriberId);
                logger.debug("globalSubsrciberId: " + globalSubscriberId);

                String oofDirectives = null;
                try {
                    HomingInstance homingInstance = oofInfraUtils.getHomingInstance(serviceInstanceId, execution);
                    if (homingInstance != null) {
                        execution.setVariable("DCVFM_cloudSiteId", homingInstance.getCloudRegionId());
                        rollbackData.put("VFMODULE", "aiccloudregion", homingInstance.getCloudRegionId());
                        logger.debug("Overwriting cloudSiteId with homing cloudSiteId: "
                                + homingInstance.getCloudRegionId());
                        execution.setVariable("DCVFM_cloudOwner", homingInstance.getCloudOwner());
                        rollbackData.put("VFMODULE", "cloudOwner", homingInstance.getCloudOwner());
                        logger.debug(
                                "Overwriting cloudOwner with homing cloudOwner: " + homingInstance.getCloudOwner());
                        oofDirectives = homingInstance.getOofDirectives();
                        execution.setVariable("DCVFM_oofDirectives", oofDirectives);
                    }
                } catch (Exception exception) {
                    logger.debug("Could not find homing information for service instance: " + serviceInstanceId
                            + "... continuing");
                    logger.debug("Could not find homing information for service instance error: " + exception);
                }

                Map<String, String> vfModuleInputParams =
                        (Map<String, String>) execution.getVariable("vfModuleInputParams");
                if (oofDirectives != null && vfModuleInputParams != null) {
                    vfModuleInputParams.put("oof_directives", oofDirectives);

                    logger.debug("OofDirectives are: " + oofDirectives);
                } else if (vfModuleInputParams != null) {
                    vfModuleInputParams.put("oof_directives", "{}");

                }
                if (vfModuleInputParams != null) {
                    execution.setVariable("DCVFM_vnfParamsMap", vfModuleInputParams);
                    execution.setVariable("DCVFM_vnfParamsExistFlag", true);
                }

                Object usePreload = execution.getVariable("usePreload");
                execution.setVariable("DCVFM_usePreload", usePreload);
                logger.debug("usePreload: " + usePreload);

                Object aLaCarte = execution.getVariable("aLaCarte");
                execution.setVariable("DCVFM_aLaCarte", aLaCarte);
                logger.debug("aLaCarte: " + aLaCarte);

                String environmentContext = "";
                String workloadContext = "";
                String serviceType = "";

                try {
                    String json = catalogDbUtils.getServiceResourcesByServiceModelInvariantUuidString(execution,
                            modelInvariantUuid);
                    serviceType = jsonUtil.getJsonValue(json, "serviceResources.serviceType");
                } catch (BpmnError e) {
                    throw e;
                } catch (Exception ex) {
                    String msg = "Exception in preProcessRequest " + ex.getMessage();
                    logger.debug(msg);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
                }

                try {
                    AAIResourceUri serviceInstanceURI =
                            AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                                    .serviceSubscription(serviceType).serviceInstance(serviceInstanceId));
                    AAIResourcesClient aaiRC = new AAIResourcesClient();
                    AAIResultWrapper aaiRW = aaiRC.get(serviceInstanceURI);
                    Map<String, Object> aaiJson = aaiRW.asMap();
                    environmentContext = Objects.toString(aaiJson.getOrDefault("environment-context", ""), null);
                    workloadContext = Objects.toString(aaiJson.getOrDefault("workload-context", ""), null);

                } catch (Exception ex) {
                    logger.debug("Error retreiving parent service instance information");
                }

                execution.setVariable("DCVFM_environmentContext", environmentContext);
                execution.setVariable("DCVFM_workloadContext", workloadContext);

            } else {

                logger.debug("DoCreateVfModule request: " + request);

                String tenantId = "";
                if ((boolean) utils.nodeExists(request, "tenant-id")) {
                    tenantId = (String) utils.getNodeText(request, "tenant-id");
                }
                execution.setVariable("DCVFM_tenantId", tenantId);
                rollbackData.put("VFMODULE", "tenantid", tenantId);

                String volumeGroupId = "";
                if ((boolean) utils.nodeExists(request, "volume-group-id")) {
                    volumeGroupId = (String) utils.getNodeText(request, "volume-group-id");
                }
                execution.setVariable("DCVFM_volumeGroupId", volumeGroupId);

                String volumeGroupName = "";
                if ((boolean) utils.nodeExists(request, "volume-group-name")) {
                    volumeGroupName = (String) utils.getNodeText(request, "volume-group-name");
                }
                execution.setVariable("DCVFM_volumeGroupName", volumeGroupName);

                String cloudSiteId = "";
                if ((boolean) utils.nodeExists(request, "aic-cloud-region")) {
                    cloudSiteId = (String) utils.getNodeText(request, "aic-cloud-region");
                }
                execution.setVariable("DCVFM_cloudSiteId", cloudSiteId);
                rollbackData.put("VFMODULE", "aiccloudregion", cloudSiteId);
                logger.debug("cloudSiteId: " + cloudSiteId);

                String vnfType = "";
                if ((boolean) utils.nodeExists(request, "vnf-type")) {
                    vnfType = (String) utils.getNodeText(request, "vnf-type");
                }
                execution.setVariable("DCVFM_vnfType", vnfType);
                rollbackData.put("VFMODULE", "vnftype", vnfType);
                logger.debug("vnfType: " + vnfType);

                String vnfName = "";
                if ((boolean) utils.nodeExists(request, "vnf-name")) {
                    vnfName = (String) utils.getNodeText(request, "vnf-name");
                }
                execution.setVariable("DCVFM_vnfName", vnfName);
                rollbackData.put("VFMODULE", "vnfname", vnfName);
                logger.debug("vnfName: " + vnfName);

                String vnfId = "";
                if ((boolean) utils.nodeExists(request, "vnf-id")) {
                    vnfId = (String) utils.getNodeText(request, "vnf-id");
                }
                execution.setVariable("DCVFM_vnfId", vnfId);
                rollbackData.put("VFMODULE", "vnfid", vnfId);
                logger.debug("vnfId: " + vnfId);

                String vfModuleName = "";
                if ((boolean) utils.nodeExists(request, "vf-module-name")) {
                    vfModuleName = (String) utils.getNodeText(request, "vf-module-name");
                }
                execution.setVariable("DCVFM_vfModuleName", vfModuleName);
                rollbackData.put("VFMODULE", "vfmodulename", vfModuleName);
                logger.debug("vfModuleName: " + vfModuleName);

                String vfModuleModelName = "";
                if ((boolean) utils.nodeExists(request, "vf-module-model-name")) {
                    vfModuleModelName = (String) utils.getNodeText(request, "vf-module-model-name");
                }
                execution.setVariable("DCVFM_vfModuleModelName", vfModuleModelName);
                rollbackData.put("VFMODULE", "vfmodulemodelname", vfModuleModelName);
                logger.debug("vfModuleModelName: " + vfModuleModelName);

                String modelCustomizationUuid = "";
                if ((boolean) utils.nodeExists(request, "model-customization-id")) {
                    modelCustomizationUuid = (String) utils.getNodeText(request, "model-customization-id");
                }
                execution.setVariable("DCVFM_modelCustomizationUuid", modelCustomizationUuid);
                rollbackData.put("VFMODULE", "modelcustomizationuuid", modelCustomizationUuid);
                logger.debug("modelCustomizationUuid: " + modelCustomizationUuid);

                String vfModuleId = "";
                if ((boolean) utils.nodeExists(request, "vf-module-id")) {
                    vfModuleId = (String) utils.getNodeText(request, "vf-module-id");
                }
                execution.setVariable("DCVFM_vfModuleId", vfModuleId);
                logger.debug("vfModuleId: " + vfModuleId);
                String requestId = "";
                if ((boolean) utils.nodeExists(request, "request-id")) {
                    requestId = (String) utils.getNodeText(request, "request-id");
                }
                execution.setVariable("DCVFM_requestId", requestId);
                logger.debug("requestId: " + requestId);

                String serviceId = "";
                if ((boolean) utils.nodeExists(request, "service-id")) {
                    serviceId = (String) utils.getNodeText(request, "service-id");
                }
                execution.setVariable("DCVFM_serviceId", serviceId);
                logger.debug("serviceId: " + serviceId);

                String serviceInstanceId = "";
                if ((boolean) utils.nodeExists(request, "service-instance-id")) {
                    serviceInstanceId = (String) utils.getNodeText(request, "service-instance-id");
                }
                execution.setVariable("DCVFM_serviceInstanceId", serviceInstanceId);
                rollbackData.put("VFMODULE", "serviceInstanceId", serviceInstanceId);
                logger.debug("serviceInstanceId: " + serviceInstanceId);

                String source = "";
                if ((boolean) utils.nodeExists(request, "source")) {
                    source = (String) utils.getNodeText(request, "source");
                }
                execution.setVariable("DCVFM_source", source);
                rollbackData.put("VFMODULE", "source", source);
                logger.debug("source: " + source);

                NetworkUtils networkUtils = new NetworkUtils(null);
                boolean backoutOnFailure = networkUtils.isRollbackEnabled(execution, request);
                execution.setVariable("DCVFM_backoutOnFailure", backoutOnFailure);
                logger.debug("backoutOnFailure: " + backoutOnFailure);

                String isBaseVfModule = "false";
                if ((boolean) utils.nodeExists(request, "is-base-vf-module")) {
                    isBaseVfModule = (String) utils.getNodeText(request, "is-base-vf-module");
                }
                execution.setVariable("DCVFM_isBaseVfModule", isBaseVfModule);
                logger.debug("isBaseVfModule: " + isBaseVfModule);

                String asdcServiceModelVersion = "";
                if ((boolean) utils.nodeExists(request, "asdc-service-model-version")) {
                    asdcServiceModelVersion = (String) utils.getNodeText(request, "asdc-service-model-version");
                }
                execution.setVariable("DCVFM_asdcServiceModelVersion", asdcServiceModelVersion);
                logger.debug("asdcServiceModelVersion: " + asdcServiceModelVersion);

                String personaModelId = "";
                if ((boolean) utils.nodeExists(request, "persona-model-id")) {
                    personaModelId = (String) utils.getNodeText(request, "persona-model-id");
                }
                execution.setVariable("DCVFM_personaModelId", personaModelId);
                logger.debug("personaModelId: " + personaModelId);

                String personaModelVersion = "";
                if ((boolean) utils.nodeExists(request, "persona-model-version")) {
                    personaModelVersion = (String) utils.getNodeText(request, "persona-model-version");
                }
                execution.setVariable("DCVFM_personaModelVersion", personaModelVersion);
                logger.debug("personaModelVersion: " + personaModelVersion);

                String vnfParamsChildNodes = (String) utils.getChildNodes(request, "vnf-params");
                if (vnfParamsChildNodes == null || vnfParamsChildNodes.length() < 1) {
                    logger.debug("Request contains NO VNF Params");
                } else {
                    logger.debug("Request does contain VNF Params");
                    execution.setVariable("DCVFM_vnfParamsExistFlag", true);

                    InputSource xmlSource = new InputSource(new StringReader(request));
                    DocumentBuilderFactory docFactory = DocumentBuilderFactory.newInstance();
                    docFactory.setNamespaceAware(true);
                    DocumentBuilder docBuilder = docFactory.newDocumentBuilder();
                    Document xml = docBuilder.parse(xmlSource);

                    Map<String, String> paramsMap = new HashMap<String, String>();
                    NodeList paramsList = xml.getElementsByTagNameNS("*", "param");

                    for (int z = 0; z < paramsList.getLength(); z++) {
                        Node node = paramsList.item(z);
                        String paramValue = node.getTextContent();
                        NamedNodeMap e = node.getAttributes();
                        String paramName = e.getNamedItem("name").getTextContent();
                        paramsMap.put(paramName, paramValue);
                    }
                    execution.setVariable("DCVFM_vnfParamsMap", paramsMap);
                }

                String oofDirectives = null;
                try {
                    HomingInstance homingInstance = oofInfraUtils.getHomingInstance(serviceInstanceId, execution);
                    if (homingInstance != null) {
                        execution.setVariable("DCVFM_cloudSiteId", homingInstance.getCloudRegionId());
                        rollbackData.put("VFMODULE", "aiccloudregion", homingInstance.getCloudRegionId());
                        logger.debug("Overwriting cloudSiteId with homing cloudSiteId: "
                                + homingInstance.getCloudRegionId());
                        execution.setVariable("DCVFM_cloudOwner", homingInstance.getCloudOwner());
                        rollbackData.put("VFMODULE", "cloudOwner", homingInstance.getCloudOwner());
                        logger.debug(
                                "Overwriting cloudOwner with homing cloudOwner: " + homingInstance.getCloudOwner());
                        oofDirectives = homingInstance.getOofDirectives();
                        execution.setVariable("DCVFM_oofDirectives", oofDirectives);
                    }
                } catch (Exception exception) {
                    logger.debug("Could not find homing information for service instance: " + serviceInstanceId
                            + "... continuing");
                    logger.debug("Could not find homing information for service instance error: " + exception);
                }
                if (oofDirectives != null) {
                    Map<String, String> paramsMap = (Map<String, String>) execution.getVariable("DCVFM_vnfParamsMap");
                    paramsMap.put("oofDirectives", oofDirectives);
                    logger.debug("OofDirectives are: " + oofDirectives);
                    execution.setVariable("DCVFM_vnfParamsMap", paramsMap);
                }
            }

            String uuid = value(execution, "DCVFM_uuid");
            if (uuid == null) {
                uuid = UUID.randomUUID().toString();
                logger.debug("Generated messageId (UUID) is: " + uuid);
            } else {
                logger.debug("Found messageId (UUID) is: " + uuid);
            }

            String sdncVersion = value(execution, "sdncVersion");
            if (sdncVersion == null) {
                sdncVersion = "";
            }
            logger.debug("sdncVersion: " + sdncVersion);
            execution.setVariable("DCVFM_sdncVersion", sdncVersion);

            execution.setVariable("DCVFM_uuid", uuid);
            execution.setVariable("DCVFM_baseVfModuleId", "");
            execution.setVariable("DCVFM_baseVfModuleHeatStackId", "");
            execution.setVariable("DCVFM_heatStackId", "");
            execution.setVariable("DCVFM_contrailServiceInstanceFqdn", "");
            execution.setVariable("DCVFM_volumeGroupStackId", "");
            execution.setVariable("DCVFM_cloudRegionForVolume", "");
            execution.setVariable("DCVFM_contrailNetworkPolicyFqdnList", "");
            execution.setVariable("DCVFM_vnfTypeToQuery", "generic-vnf");
            rollbackData.put("VFMODULE", "rollbackPrepareUpdateVfModule", "false");
            rollbackData.put("VFMODULE", "rollbackUpdateAAIVfModule", "false");
            rollbackData.put("VFMODULE", "rollbackVnfAdapterCreate", "false");
            rollbackData.put("VFMODULE", "rollbackSDNCRequestActivate", "false");
            rollbackData.put("VFMODULE", "rollbackSDNCRequestAssign", "false");
            rollbackData.put("VFMODULE", "rollbackCreateAAIVfModule", "false");
            rollbackData.put("VFMODULE", "rollbackCreateNetworkPoliciesAAI", "false");
            rollbackData.put("VFMODULE", "rollbackUpdateVnfAAI", "false");
            rollbackData.put("VFMODULE", "heatstackid", "");

            String sdncCallbackUrl =
                    (String) UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (sdncCallbackUrl == null || sdncCallbackUrl.trim().isEmpty()) {
                String msg = "Required variable 'mso.workflow.sdncadapter.callback' is missing";
                logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), msg, "BPMN",
                        ErrorCode.UnknownError.getValue(), msg);

                exceptionUtil.buildAndThrowWorkflowException(execution, 2000, msg);
            }
            execution.setVariable("DCVFM_sdncCallbackUrl", sdncCallbackUrl);
            logger.debug("SDNC Callback URL is: " + sdncCallbackUrl);

            execution.setVariable("rollbackData", rollbackData);
        } catch (BpmnError b) {
            logger.error(b.toString(), b);
            throw b;
        } catch (Exception e) {
            logger.error(e.toString(), e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2000,
                    "Internal Error encountered in PreProcess method!");
        }

        logger.trace("Exited " + method);
    }

    /**
     * Retains the legacy response-variable entry point. The SDNC validator expects a response payload, a workflow
     * exception, and a success flag.
     *
     * @param execution the execution
     * @param responseVar the execution variable in which the response is stored
     * @param responseCodeVar the execution variable in which the response code is stored
     * @param errorResponseVar the execution variable in which the error response is stored
     */
    public void validateWorkflowResponse(DelegateExecution execution, String responseVar, String responseCodeVar,
            String errorResponseVar) {
        throw new UnsupportedOperationException(
                "SDNCAdapterUtils.validateSDNCResponse does not accept response-variable names");
    }

    /**
     * Sends the empty, synchronous response back to the API Handler.
     *
     * @param execution the execution
     */
    public void sendResponse(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".sendResponse(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);

        try {
            sendWorkflowResponse(execution, 200, "");
            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);

            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Internal Error");
        }
    }

    /**
     * Using the received vnfId and vfModuleId, query AAI to get the corresponding VNF info. A 200 response is expected
     * with the VNF info in the response body. Will find out the base module info and existing VNF's name for add-on
     * modules
     *
     * @param execution The flow's execution instance.
     */
    public void postProcessCreateAAIVfModule(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".getVfModule(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);

        try {
            Object createResponse = execution.getVariable("DCVFM_createVfModuleResponse");
            logger.debug("createVfModule Response: " + createResponse);

            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            String vnfName = (String) utils.getNodeText(createResponse, "vnf-name");
            if (vnfName != null) {
                execution.setVariable("DCVFM_vnfName", vnfName);
                logger.debug("vnfName retrieved from AAI is: " + vnfName);
                rollbackData.put("VFMODULE", "vnfname", vnfName);
            }
            String vnfId = (String) utils.getNodeText(createResponse, "vnf-id");
            execution.setVariable("DCVFM_vnfId", vnfId);
            logger.debug("vnfId is: " + vnfId);
            String vfModuleId = (String) utils.getNodeText(createResponse, "vf-module-id");
            execution.setVariable("DCVFM_vfModuleId", vfModuleId);
            logger.debug("vfModuleId is: " + vfModuleId);
            String vfModuleIndex = (String) utils.getNodeText(createResponse, "vf-module-index");
            execution.setVariable("DCVFM_vfModuleIndex", vfModuleIndex);
            logger.debug("vfModuleIndex is: " + vfModuleIndex);
            rollbackData.put("VFMODULE", "vnfid", vnfId);
            rollbackData.put("VFMODULE", "vfmoduleid", vfModuleId);
            rollbackData.put("VFMODULE", "rollbackCreateAAIVfModule", "true");
            rollbackData.put("VFMODULE", "rollbackPrepareUpdateVfModule", "true");
            execution.setVariable("rollbackData", rollbackData);
        } catch (Exception ex) {
            logger.debug("Exception occurred while postProcessing CreateAAIVfModule request: {}", ex.getMessage(), ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Bad response from CreateAAIVfModule" + ex.getMessage());
        }
        logger.trace("Exited " + method);
    }

    /**
     * Using the received vnfId and vfModuleId, query AAI to get the corresponding VNF info. A 200 response is expected
     * with the VNF info in the response body. Will find out the base module info.
     *
     * @param execution The flow's execution instance.
     */
    public void queryAAIVfModule(DelegateExecution execution) {

        String method = getClass().getSimpleName() + ".getVfModule(" + "execution=" + execution.getId() + ")";
        logger.trace("Entered " + method);

        try {
            String vnfId = value(execution, "DCVFM_vnfId");
            String vfModuleId = value(execution, "DCVFM_vfModuleId");

            AaiUtil aaiUriUtil = new AaiUtil(this);
            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId)).depth(Depth.ONE);
            String endPoint = aaiUriUtil.createAaiUri(uri);

            try {
                HttpClient client = httpClientFactory.newXmlClient(new URL(endPoint), ONAPComponents.AAI);
                client.addAdditionalHeader("X-TransactionId", UUID.randomUUID().toString());
                client.addAdditionalHeader("X-FromAppId", "MSO");
                client.addAdditionalHeader("Content-Type", MediaType.APPLICATION_XML);
                client.addAdditionalHeader("Accept", MediaType.APPLICATION_XML);

                logger.debug("sending GET to AAI endpoint '" + endPoint + "'");
                Response response = client.get();

                String responseData = response.readEntity(String.class);
                if (responseData != null) {
                    logger.debug("Received generic VNF data: " + responseData);

                }

                execution.setVariable("DCVFM_queryAAIVfModuleResponseCode", response.getStatus());
                execution.setVariable("DCVFM_queryAAIVfModuleResponse", responseData);
                logger.debug("Response code:" + response.getStatus());
                logger.debug("Response:" + System.lineSeparator() + responseData);
                if (response.getStatus() == 200) {

                    logger.debug("Parsing the VNF data to find base module info");
                    if (responseData != null) {
                        storeBaseModuleInfo(execution, responseData);
                    }
                }
            } catch (Exception ex) {
                logger.debug("Exception occurred while executing AAI GET: {}", ex.getMessage(), ex);
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "AAI GET Failed:" + ex.getMessage());
            }
            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in queryAAIVfModule(): " + e.getMessage());
        }
    }

    private void storeBaseModuleInfo(DelegateExecution execution, String vnfXml) {
        String modulesXml = utils.getNodeXml(vnfXml, "vf-modules");
        if (modulesXml.isEmpty()) {
            throw new IllegalArgumentException("Premature end of file.");
        }
        List<Element> modules = utils.getElements(modulesXml, "vf-module");
        if (modules.isEmpty()) {
            throw new IllegalArgumentException("No VF modules in AAI inventory response");
        }
        for (Element module : modules) {
            if ("true".equals(inventoryText(module, "is-base-vf-module"))) {
                String moduleId = inventoryText(module, "vf-module-id");
                execution.setVariable("DCVFM_baseVfModuleId", moduleId);
                logger.debug("Received baseVfModuleId: {}", moduleId);
                String stackId = inventoryText(module, "heat-stack-id");
                execution.setVariable("DCVFM_baseVfModuleHeatStackId", stackId);
                logger.debug("Received baseVfModuleHeatStackId: {}", stackId);
            }
        }
    }

    private static String inventoryText(Element module, String name) {
        Node node = module.getElementsByTagNameNS("*", name).item(0);
        if (node == null) {
            return null;
        }
        String text = node.getTextContent();
        return text.trim().isEmpty() ? "" : text;
    }

    /**
     * Using the vnfId and vfModuleName provided in the inputs, query AAI to get the corresponding VF Module info. A 200
     * response is expected with the VF Module info in the response body, or a 404 response if the module does not exist
     * yet. Will determine VF Module's orchestration status if one exists
     *
     * @param execution The flow's execution instance.
     */
    public void queryAAIVfModuleForStatus(DelegateExecution execution) {

        String method =
                getClass().getSimpleName() + ".queryAAIVfModuleForStatus(" + "execution=" + execution.getId() + ")";
        logger.trace("Entered " + method);

        execution.setVariable("DCVFM_orchestrationStatus", "");

        try {
            String vnfId = value(execution, "DCVFM_vnfId");
            String vfModuleName = value(execution, "DCVFM_vfModuleName");

            AaiUtil aaiUriUtil = new AaiUtil(this);
            AAIPluralResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId).vfModules())
                            .queryParam("vf-module-name", vfModuleName);
            String endPoint = aaiUriUtil.createAaiUri(uri);

            HttpClient client = httpClientFactory.newXmlClient(new URL(endPoint), ONAPComponents.AAI);
            client.addAdditionalHeader("X-TransactionId", UUID.randomUUID().toString());
            client.addAdditionalHeader("X-FromAppId", "MSO");
            client.addAdditionalHeader("Content-Type", MediaType.APPLICATION_XML);
            client.addAdditionalHeader("Accept", MediaType.APPLICATION_XML);

            try {
                String responseData = "";

                logger.debug("sending GET to AAI endpoint '" + endPoint + "'");
                Response response = client.get();
                logger.debug("createVfModule - invoking httpGet() to AAI");

                responseData = response.readEntity(String.class);
                if (responseData != null) {
                    logger.debug("Received generic VNF data: " + responseData);

                }

                execution.setVariable("DCVFM_queryAAIVfModuleForStatusResponseCode", response.getStatus());
                execution.setVariable("DCVFM_queryAAIVfModuleForStatusResponse", responseData);
                logger.debug("Response code:" + response.getStatus());
                logger.debug("Response:" + System.lineSeparator() + responseData);

                if (response.getStatus() == 200) {

                    logger.debug("Parsing the VNF data to find orchestration status");
                    if (responseData != null) {
                        String vfModuleText = (String) utils.getNodeXml(responseData, "vf-module");

                        String orchestrationStatus = (String) utils.getNodeText(vfModuleText, "orchestration-status");
                        execution.setVariable("DCVFM_orchestrationStatus", orchestrationStatus);

                        String vfModuleId = (String) utils.getNodeText(vfModuleText, "vf-module-id");
                        execution.setVariable("DCVFM_vfModuleId", vfModuleId);
                        logger.debug("Received orchestration status from A&AI: " + orchestrationStatus);

                    }
                }
            } catch (Exception ex) {
                logger.debug("Exception occurred while executing AAI GET: {}", ex.getMessage(), ex);
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "AAI GET Failed:" + ex.getMessage());
            }
            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.SIX, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e,
                    e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in queryAAIVfModuleForStatus(): " + e.getMessage());
        }
    }

    public void preProcessSDNCAssignRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessSDNCAssignRequest");
        String vnfId = value(execution, "DCVFM_vnfId");
        String vfModuleId = value(execution, "DCVFM_vfModuleId");
        String serviceInstanceId = value(execution, "DCVFM_serviceInstanceId");
        logger.debug("NEW VNF ID: " + vnfId);

        try {

            String svcInstId = "";
            if (serviceInstanceId == null || serviceInstanceId.isEmpty()) {
                svcInstId = vfModuleId;
            } else {
                svcInstId = serviceInstanceId;
            }

            String assignSDNCRequest = buildSDNCRequest(execution, svcInstId, "assign");

            assignSDNCRequest = utils.formatXml(assignSDNCRequest);
            execution.setVariable("DCVFM_assignSDNCRequest", assignSDNCRequest);
            logger.debug("Outgoing AssignSDNCRequest is: \n" + assignSDNCRequest);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occurred Processing preProcessSDNCAssignRequest", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occurred during prepareProvision Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preProcessSDNCAssignRequest");
    }

    public void preProcessSDNCGetRequest(DelegateExecution execution, String element) {

        String sdncVersion = value(execution, "DCVFM_sdncVersion");
        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessSDNCGetRequest Process");
        try {
            String serviceInstanceId = value(execution, "DCVFM_serviceInstanceId");

            String uuid = value(execution, "testReqId"); // for junits
            if (uuid == null) {
                uuid = value(execution, "mso-request-id") + "-" + System.currentTimeMillis();
            }

            String callbackUrl = value(execution, "DCVFM_sdncCallbackUrl");
            logger.debug("callbackUrl:" + callbackUrl);

            String vfModuleId = value(execution, "DCVFM_vfModuleId");

            String svcInstId = "";
            if (serviceInstanceId == null || serviceInstanceId.isEmpty()) {
                svcInstId = vfModuleId;
            } else {
                svcInstId = serviceInstanceId;
            }

            String msoAction = "";
            if (!"1707".equals(sdncVersion)) {
                msoAction = "mobility";
            } else {
                msoAction = "vfmodule";
            }

            String serviceOperation = "";
            if (element.equals("vnf")) {
                AAIResourcesClient resourceClient = new AAIResourcesClient();
                AAIResourceUri uri = AAIUriFactory
                        .createResourceUri(AAIFluentTypeBuilder.network().genericVnf(value(execution, "DCVFM_vnfId")));
                AAIResultWrapper wrapper = resourceClient.get(uri);

                Optional<GenericVnf> vnf = wrapper.asBean(GenericVnf.class);
                serviceOperation = vnf.get().getSelflink();
                logger.debug("VNF - service operation: " + serviceOperation);
            } else if (element.equals("vfmodule")) {
                String response = value(execution, "DCVFM_assignSDNCAdapterResponse");
                logger.debug("DCVFM_assignSDNCAdapterResponse is: \n" + response);

                if (!"1707".equals(sdncVersion)) {
                    serviceOperation = "/VNF-API:vnfs/vnf-list/" + vfModuleId;
                    logger.debug("VF Module with sdncVersion before 1707 - service operation: " + serviceOperation);
                } else {
                    String data = (String) utils.getNodeXml(response, "response-data");
                    logger.debug("responseData: " + data);
                    serviceOperation = (String) utils.getNodeText(data, "object-path");
                    logger.debug("VF Module with sdncVersion of 1707 - service operation: " + serviceOperation);
                }
            }

            Uninterruptibles.sleepUninterruptibly(5, TimeUnit.SECONDS);

            String SDNCGetRequest =
                    ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                            + "\t\t\t\t\t<sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                            + "\t\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                            + "\t\t\t\t\t<sdncadapter:SvcAction>query</sdncadapter:SvcAction>\n"
                            + "\t\t\t\t\t<sdncadapter:SvcOperation>%s</sdncadapter:SvcOperation>\n"
                            + "\t\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                            + "\t\t\t\t\t<sdncadapter:MsoAction>%s</sdncadapter:MsoAction>\n"
                            + "\t\t\t\t</sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t\t<sdncadapterworkflow:SDNCRequestData></sdncadapterworkflow:SDNCRequestData>\n"
                            + "\t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(
                                    MsoUtils.xmlEscape(uuid), MsoUtils.xmlEscape(svcInstId),
                                    MsoUtils.xmlEscape(serviceOperation), MsoUtils.xmlEscape(callbackUrl),
                                    MsoUtils.xmlEscape(msoAction));

            execution.setVariable("DCVFM_getSDNCRequest", SDNCGetRequest);
            logger.debug("Outgoing GetSDNCRequest is: \n" + SDNCGetRequest);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occurred Processing preProcessSDNCGetRequest", "BPMN", ErrorCode.UnknownError.getValue(),
                    "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during prepareProvision Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preProcessSDNCGetRequest Process");
    }

    public void preProcessVNFAdapterRequest(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".VNFAdapterCreateVfModule(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);

        String cloudSiteId = value(execution, "DCVFM_cloudSiteId");

        String cloudOwner = value(execution, "DCVFM_cloudOwner");

        String tenantId = value(execution, "DCVFM_tenantId");

        String vnfType = value(execution, "DCVFM_vnfType");

        String vnfName = value(execution, "DCVFM_vnfName");

        String vnfId = value(execution, "DCVFM_vnfId");

        String vfModuleName = value(execution, "DCVFM_vfModuleName");

        String vfModuleModelName = value(execution, "DCVFM_vfModuleModelName");

        String vfModuleId = value(execution, "DCVFM_vfModuleId");

        String vfModuleIndex = value(execution, "DCVFM_vfModuleIndex");

        String requestId = value(execution, "DCVFM_requestId");

        String serviceId = value(execution, "DCVFM_serviceId");

        String serviceInstanceId = value(execution, "DCVFM_serviceInstanceId");

        String backoutOnFailure = value(execution, "DCVFM_backoutOnFailure");

        String volumeGroupId = value(execution, "DCVFM_volumeGroupId");

        String baseVfModuleId = value(execution, "DCVFM_baseVfModuleId");

        String baseVfModuleStackId = value(execution, "DCVFM_baseVfModuleHeatStackId");

        String asdcServiceModelVersion = value(execution, "DCVFM_asdcServiceModelVersion");

        String volumeGroupStackId = value(execution, "DCVFM_volumeGroupStackId");

        String modelCustomizationUuid = value(execution, "DCVFM_modelCustomizationUuid");

        String environmentContext = value(execution, "DCVFM_environmentContext");

        String workloadContext = value(execution, "DCVFM_workloadContext");
        logger.debug("workloadContext: " + workloadContext);
        logger.debug("environmentContext: " + environmentContext);

        String messageId = value(execution, "mso-request-id") + "-" + System.currentTimeMillis();

        String notificationUrl = createCallbackURL(execution, "VNFAResponse", messageId);
        String useQualifiedHostName = UrnPropertiesReader.getVariable("mso.use.qualified.host", execution);

        logger.debug("notificationUrl: " + notificationUrl);
        logger.debug("QualifiedHostName: " + useQualifiedHostName);

        if ("true".equals(useQualifiedHostName)) {
            notificationUrl = utils.getQualifiedHostNameForCallback(notificationUrl);
        }

        Map<String, String> vnfParamsMap = (Map<String, String>) execution.getVariable("DCVFM_vnfParamsMap");
        String vfModuleParams = "";

        String vfModuleSdncGetResponse = value(execution, "DCVFM_getSDNCAdapterResponse");
        logger.debug("sdncGetResponse: " + vfModuleSdncGetResponse);
        String sdncVersion = value(execution, "sdncVersion");

        if (!"1707".equals(sdncVersion)) {

            vfModuleParams = buildVfModuleParams(vnfParamsMap, vfModuleSdncGetResponse, vnfId, vnfName, vfModuleId,
                    vfModuleName, vfModuleIndex, environmentContext, workloadContext);
        } else {

            String vnfSdncGetResponse = value(execution, "DCVFM_getVnfSDNCAdapterResponse");
            logger.debug("vnfSdncGetResponse: " + vnfSdncGetResponse);

            vfModuleParams = buildVfModuleParamsFromCombinedTopologies(vnfParamsMap, vnfSdncGetResponse,
                    vfModuleSdncGetResponse, vnfId, vnfName, vfModuleId, vfModuleName, vfModuleIndex,
                    environmentContext, workloadContext);
        }

        String svcInstId = "";
        if (serviceInstanceId == null || serviceInstanceId.isEmpty()) {
            svcInstId = serviceId;
        } else {
            svcInstId = serviceInstanceId;
        }

        String createVnfARequest = ("\n" + "\t\t<createVfModuleRequest>\n" + "\t\t<cloudSiteId>%s</cloudSiteId>\n"
                + "\t\t<cloudOwner>%s</cloudOwner>\n" + "\t\t<tenantId>%s</tenantId>\n" + "\t\t<vnfId>%s</vnfId>\n"
                + "\t\t<vnfName>%s</vnfName>\n" + "\t\t<vfModuleName>%s</vfModuleName>\n"
                + "\t\t<vfModuleId>%s</vfModuleId>\n" + "\t\t<vnfType>%s</vnfType>\n"
                + "\t\t<vfModuleType>%s</vfModuleType>\n" + "\t\t<vnfVersion>%s</vnfVersion>\n"
                + "\t\t<modelCustomizationUuid>%s</modelCustomizationUuid>\n" + "\t\t<requestType></requestType>\n"
                + "\t\t<volumeGroupId>%s</volumeGroupId>\n" + "    \t<volumeGroupStackId>%s</volumeGroupStackId>\n"
                + "    \t<baseVfModuleId>%s</baseVfModuleId>\n"
                + "    \t<baseVfModuleStackId>%s</baseVfModuleStackId>\n" + "    \t<skipAAI>true</skipAAI>\n"
                + "    \t<backout>%s</backout>\n" + "    \t<failIfExists>true</failIfExists>\n"
                + "\t\t<vfModuleParams>\n" + "\t\t%s\n" + "\t\t</vfModuleParams>\n" + "\t\t<msoRequest>\n"
                + "\t\t\t<requestId>%s</requestId>\n" + "\t\t\t<serviceInstanceId>%s</serviceInstanceId>\n"
                + "\t\t</msoRequest>\n" + "\t\t<messageId>%s</messageId>\n"
                + "\t\t<notificationUrl>%s</notificationUrl>\n" + "\t\t</createVfModuleRequest>").formatted(
                        MsoUtils.xmlEscape(cloudSiteId), MsoUtils.xmlEscape(cloudOwner), MsoUtils.xmlEscape(tenantId),
                        MsoUtils.xmlEscape(vnfId), MsoUtils.xmlEscape(vnfName), MsoUtils.xmlEscape(vfModuleName),
                        MsoUtils.xmlEscape(vfModuleId), MsoUtils.xmlEscape(vnfType),
                        MsoUtils.xmlEscape(vfModuleModelName), MsoUtils.xmlEscape(asdcServiceModelVersion),
                        MsoUtils.xmlEscape(modelCustomizationUuid), MsoUtils.xmlEscape(volumeGroupId),
                        MsoUtils.xmlEscape(volumeGroupStackId), MsoUtils.xmlEscape(baseVfModuleId),
                        MsoUtils.xmlEscape(baseVfModuleStackId), MsoUtils.xmlEscape(backoutOnFailure), vfModuleParams,
                        MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(svcInstId), MsoUtils.xmlEscape(messageId),
                        MsoUtils.xmlEscape(notificationUrl));

        logger.debug("Create VfModule Request to VNF Adapter: " + createVnfARequest);
        execution.setVariable("DCVFM_createVnfARequest", createVnfARequest);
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

        logger.trace("Entered " + method);

        String processKey = getProcessKey(execution);
        String prefix = value(execution, "prefix");

        if (prefix == null) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, processKey + " prefix is null");
        }

        try {
            String request = value(execution, prefix + "Request");

            if (request == null) {
                request = value(execution, processKey + "Request");

                if (request == null) {
                    request = value(execution, "bpmnRequest");
                }

                setVariable(execution, processKey + "Request", null);
                setVariable(execution, "bpmnRequest", null);
                setVariable(execution, prefix + "Request", request);
            }

            if (request == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002, processKey + " request is null");
            }
            logger.debug("DoCreateVfModule Request: " + request);

            /*
             *
             * String requestId = value(execution, "mso-request-id");
             *
             * if (requestId == null) { exceptionUtil.buildAndThrowWorkflowException(execution, 1002, processKey +
             * " request has no mso-request-id"); }
             *
             * String serviceInstanceId = value(execution, "mso-service-instance-id");
             *
             * if (serviceInstanceId == null) { exceptionUtil.buildAndThrowWorkflowException(execution, 1002, processKey
             * + " request message has no mso-service-instance-id"); }
             *
             * utils.logContext(requestId, serviceInstanceId);
             */
            logger.debug("Incoming message: " + System.lineSeparator() + request);
            logger.trace("Exited " + method);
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

    public boolean isVolumeGroupIdPresent(DelegateExecution execution) {

        String method =
                getClass().getSimpleName() + ".isVolumeGroupIdPresent(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);

        String request = value(execution, "DoCreateVfModuleRequest");
        String volumeGroupId = (String) utils.getNodeText(request, "volume-group-id");
        if (volumeGroupId == null || volumeGroupId.isEmpty()) {
            logger.debug("No volume group id is present");
            return false;
        } else {
            logger.debug("Volume group id is present");
            return true;
        }

    }

    public boolean isVolumeGroupNamePresent(DelegateExecution execution) {

        String method =
                getClass().getSimpleName() + ".isVolumeGroupNamePresent(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);

        String request = value(execution, "DoCreateVfModuleRequest");
        String volumeGroupName = (String) utils.getNodeText(request, "volume-group-name");
        if (volumeGroupName == null || volumeGroupName.isEmpty()) {
            logger.debug("No volume group name is present");
            return false;
        } else {
            logger.debug("Volume group name is present");
            return true;
        }

    }

    public String buildSDNCRequest(DelegateExecution execution, String svcInstId, String action) {

        String uuid = value(execution, "testReqId"); // for junits
        if (uuid == null) {
            uuid = value(execution, "mso-request-id") + "-" + System.currentTimeMillis();
        }
        String callbackURL = value(execution, "DCVFM_sdncCallbackUrl");
        String requestId = value(execution, "DCVFM_requestId");
        String serviceId = value(execution, "DCVFM_serviceId");
        String vnfType = value(execution, "DCVFM_vnfType");
        String vnfName = value(execution, "DCVFM_vnfName");
        String tenantId = value(execution, "DCVFM_tenantId");
        String source = value(execution, "DCVFM_source");
        String backoutOnFailure = value(execution, "DCVFM_backoutOnFailure");
        String vfModuleId = value(execution, "DCVFM_vfModuleId");
        String vfModuleName = value(execution, "DCVFM_vfModuleName");
        String vfModuleModelName = value(execution, "DCVFM_vfModuleModelName");
        String vnfId = value(execution, "DCVFM_vnfId");
        String cloudSiteId = value(execution, "DCVFM_cloudSiteId");
        String cloudOwner = value(execution, "DCVFM_cloudOwner");
        String sdncVersion = value(execution, "DCVFM_sdncVersion");
        String serviceModelInfo = value(execution, "serviceModelInfo");
        String vnfModelInfo = value(execution, "vnfModelInfo");
        String vfModuleModelInfo = value(execution, "vfModuleModelInfo");
        String serviceEcompModelInformation = sdncAdapterUtils.modelInfoToEcompModelInformation(serviceModelInfo);
        String vnfEcompModelInformation = sdncAdapterUtils.modelInfoToEcompModelInformation(vnfModelInfo);
        String vfModuleEcompModelInformation = sdncAdapterUtils.modelInfoToEcompModelInformation(vfModuleModelInfo);
        String globalSubscriberId = value(execution, "DCVFM_globalSubscriberId");
        boolean usePreload = truthy(execution.getVariable("DCVFM_usePreload"));
        String usePreloadToSDNC = usePreload ? "Y" : "N";
        String modelCustomizationUuid = value(execution, "DCVFM_modelCustomizationUuid");
        String modelCustomizationUuidString = "";
        if (!usePreload) {
            modelCustomizationUuidString =
                    "<model-customization-uuid>" + modelCustomizationUuid + "</model-customization-uuid>";
        }

        String sdncVNFParamsXml = "";

        if (Boolean.TRUE.equals(execution.getVariable("DCVFM_vnfParamsExistFlag"))) {
            if (!"1707".equals(sdncVersion)) {
                sdncVNFParamsXml = buildSDNCParamsXml(execution);
            } else {
                sdncVNFParamsXml = buildCompleteSDNCParamsXml(execution);
            }
        } else {
            sdncVNFParamsXml = "";
        }

        String sdncRequest = "";

        if (!"1707".equals(sdncVersion)) {

            sdncRequest =
                    ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                            + "\t   <sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                            + "\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                            + "\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                            + "\t\t\t\t<sdncadapter:SvcOperation>vnf-topology-operation</sdncadapter:SvcOperation>\n"
                            + "\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                            + "\t\t</sdncadapter:RequestHeader>\n" + "\t<sdncadapterworkflow:SDNCRequestData>\n"
                            + "\t\t<request-information>\n" + "\t\t\t<request-id>%s</request-id>\n"
                            + "\t\t\t<request-action>VNFActivateRequest</request-action>\n"
                            + "\t\t\t<source>%s</source>\n" + "\t\t\t<notification-url/>\n"
                            + "\t\t</request-information>\n" + "\t\t<service-information>\n"
                            + "\t\t\t<service-id>%s</service-id>\n" + "\t\t\t<service-type>%s</service-type>\n"
                            + "\t\t\t<service-instance-id>%s</service-instance-id>\n"
                            + "\t\t\t<subscriber-name>notsurewecare</subscriber-name>\n"
                            + "\t\t</service-information>\n" + "\t\t<vnf-request-information>\n"
                            + "\t\t\t<vnf-id>%s</vnf-id>\n" + "\t\t\t<vnf-type>%s</vnf-type>\n"
                            + "\t\t\t<vnf-name>%s</vnf-name>\n" + "\t\t\t<generic-vnf-id>%s</generic-vnf-id>\n"
                            + "\t\t\t<generic-vnf-name>%s</generic-vnf-name>\n"
                            + "\t\t\t<generic-vnf-type>%s</generic-vnf-type>\n"
                            + "\t\t\t<aic-cloud-region>%s</aic-cloud-region>\n" + "\t\t\t<tenant>%s</tenant>\n"
                            + "\t\t\t%s\n" + "\t\t\t<use-preload>%s</use-preload>\n" + "\t\t%s\n"
                            + "\t\t</vnf-request-information>\n" + "\t</sdncadapterworkflow:SDNCRequestData>\n"
                            + "\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(MsoUtils.xmlEscape(uuid),
                                    MsoUtils.xmlEscape(svcInstId), MsoUtils.xmlEscape(action),
                                    MsoUtils.xmlEscape(callbackURL), MsoUtils.xmlEscape(requestId),
                                    MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceId),
                                    MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(svcInstId),
                                    MsoUtils.xmlEscape(vfModuleId), MsoUtils.xmlEscape(vfModuleModelName),
                                    MsoUtils.xmlEscape(vfModuleName), MsoUtils.xmlEscape(vnfId),
                                    MsoUtils.xmlEscape(vnfName), MsoUtils.xmlEscape(vnfType),
                                    MsoUtils.xmlEscape(cloudSiteId), MsoUtils.xmlEscape(tenantId),
                                    modelCustomizationUuidString, MsoUtils.xmlEscape(usePreloadToSDNC),
                                    sdncVNFParamsXml);

        } else {

            sdncRequest =
                    ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                            + "\t   <sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                            + "\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                            + "\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                            + "\t\t\t\t<sdncadapter:SvcOperation>vf-module-topology-operation</sdncadapter:SvcOperation>\n"
                            + "\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                            + "\t\t\t\t<sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                            + "\t\t</sdncadapter:RequestHeader>\n" + "\t<sdncadapterworkflow:SDNCRequestData>\n"
                            + "\t\t<request-information>\n" + "\t\t\t<request-id>%s</request-id>\n"
                            + "\t\t\t<request-action>CreateVfModuleInstance</request-action>\n"
                            + "\t\t\t<source>%s</source>\n" + "\t\t\t<notification-url/>\n"
                            + "\t\t</request-information>\n" + "\t\t<service-information>\n"
                            + "\t\t\t<service-id>%s</service-id>\n"
                            + "\t\t\t<subscription-service-type>%s</subscription-service-type>\n" + "\t\t\t%s\n"
                            + "\t\t\t<service-instance-id>%s</service-instance-id>\n"
                            + "\t\t\t<global-customer-id>%s</global-customer-id>\n" + "\t\t</service-information>\n"
                            + "\t\t<vnf-information>\n" + "\t\t\t<vnf-id>%s</vnf-id>\n"
                            + "\t\t\t<vnf-type>%s</vnf-type>\n" + "\t\t\t%s\n" + "\t\t</vnf-information>\n"
                            + "\t\t<vf-module-information>\n" + "\t\t\t<vf-module-id>%s</vf-module-id>\n"
                            + "\t\t\t<vf-module-type>%s</vf-module-type>\n" + "\t\t\t%s\n"
                            + "\t\t</vf-module-information>\n" + "\t\t<vf-module-request-input>\n"
                            + "\t\t\t<vf-module-name>%s</vf-module-name>\n" + "\t\t\t<tenant>%s</tenant>\n"
                            + "\t\t\t<aic-cloud-region>%s</aic-cloud-region>\n" + "\t\t%s\n"
                            + "\t\t</vf-module-request-input>\n" + "\t  </sdncadapterworkflow:SDNCRequestData>\n"
                            + "\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(MsoUtils.xmlEscape(uuid),
                                    MsoUtils.xmlEscape(svcInstId), MsoUtils.xmlEscape(action),
                                    MsoUtils.xmlEscape(callbackURL), MsoUtils.xmlEscape(requestId),
                                    MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceId),
                                    MsoUtils.xmlEscape(serviceId), serviceEcompModelInformation,
                                    MsoUtils.xmlEscape(svcInstId), MsoUtils.xmlEscape(globalSubscriberId),
                                    MsoUtils.xmlEscape(vnfId), MsoUtils.xmlEscape(vnfType), vnfEcompModelInformation,
                                    MsoUtils.xmlEscape(vfModuleId), MsoUtils.xmlEscape(vfModuleModelName),
                                    vfModuleEcompModelInformation, MsoUtils.xmlEscape(vfModuleName),
                                    MsoUtils.xmlEscape(tenantId), MsoUtils.xmlEscape(cloudSiteId), sdncVNFParamsXml);

            /*
             * sdncRequest =
             * ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n" +
             * "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n" +
             * "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n" +
             * "\t   <sdncadapter:RequestHeader>\n" + "\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n" +
             * "\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n" +
             * "\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n" +
             * "\t\t\t\t<sdncadapter:SvcOperation>vnf-topology-operation</sdncadapter:SvcOperation>\n" +
             * "\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n" + "\t\t</sdncadapter:RequestHeader>\n"
             * + "\t<sdncadapterworkflow:SDNCRequestData>\n" + "\t\t<request-information>\n" +
             * "\t\t\t<request-id>%s</request-id>\n" + "\t\t\t<request-action>CreateVfModuleInstance</request-action>\n"
             * + "\t\t\t<source>%s</source>\n" + "\t\t\t<notification-url/>\n" + "\t\t</request-information>\n" +
             * "\t\t<service-information>\n" + "\t\t\t<service-id>%s</service-id>\n" +
             * "\t\t\t<service-type>%s</service-type>\n" + "\t\t\t%s\n" +
             * "\t\t\t<service-instance-id>%s</service-instance-id>\n" +
             * "\t\t\t<global-customer-id>%s</global-customer-id>\n" + "\t\t</service-information>\n" +
             * "\t\t<vnf-information>\n" + "\t\t\t<vnf-id>%s</vnf-id>\n" + "\t\t\t<vnf-type>%s</vnf-type>\n" +
             * "\t\t\t%s\n" + "\t\t</vnf-information>\n" + "\t\t<vf-module-information>\n" +
             * "\t\t\t<vf-module-id>%s</vf-module-id>\n" + "\t\t\t<vf-module-type>%s</vf-module-type>\n" + "\t\t\t%s\n"
             * + "\t\t</vf-module-information>\n" + "\t\t<vf-module-request-input>\n" +
             * "\t\t\t<vf-module-name>%s</vf-module-name>\n" + "\t\t\t<tenant>%s</tenant>\n" +
             * "\t\t\t<aic-cloud-region>%s</aic-cloud-region>\n" + "\t\t%s\n" + "\t\t</vf-module-request-input>\n" +
             * "\t</sdncadapterworkflow:SDNCRequestData>\n" +
             * "\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(MsoUtils.xmlEscape(requestId),
             * MsoUtils.xmlEscape(svcInstId), MsoUtils.xmlEscape(action), MsoUtils.xmlEscape(callbackURL),
             * MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceId),
             * MsoUtils.xmlEscape(serviceId), serviceEcompModelInformation, MsoUtils.xmlEscape(svcInstId),
             * MsoUtils.xmlEscape(globalSubscriberId), MsoUtils.xmlEscape(vnfId), MsoUtils.xmlEscape(vnfType),
             * vnfEcompModelInformation, MsoUtils.xmlEscape(vfModuleId), MsoUtils.xmlEscape(vfModuleModelName),
             * vfModuleEcompModelInformation, MsoUtils.xmlEscape(vfModuleName), MsoUtils.xmlEscape(tenantId),
             * MsoUtils.xmlEscape(cloudSiteId), sdncVNFParamsXml);
             */

        }

        logger.debug("sdncRequest:  " + sdncRequest);
        return sdncRequest;

    }

    public void preProcessSDNCActivateRequest(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".preProcessSDNCActivateRequest(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);
        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessSDNCActivateRequest Process");
        try {
            String vnfId = value(execution, "DCVFM_vnfId");
            String vfModuleId = value(execution, "DCVFM_vfModuleId");
            String serviceInstanceId = value(execution, "DCVFM_serviceInstanceId");

            String svcInstId = "";
            if (serviceInstanceId == null || serviceInstanceId.isEmpty()) {
                svcInstId = vfModuleId;
            } else {
                svcInstId = serviceInstanceId;
            }
            String activateSDNCRequest = buildSDNCRequest(execution, svcInstId, "activate");

            execution.setVariable("DCVFM_activateSDNCRequest", activateSDNCRequest);
            logger.debug("Outgoing CommitSDNCRequest is: \n" + activateSDNCRequest);

        } catch (Exception e) {
            logger.debug("Exception Occured Processing preProcessSDNCActivateRequest. Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during  preProcessSDNCActivateRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED  preProcessSDNCActivateRequest Process");
    }

    public void postProcessVNFAdapterRequest(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".postProcessVNFAdapterRequest(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);
        execution.setVariable("prefix", prefix);
        try {
            logger.debug("STARTED postProcessVNFAdapterRequest Process");

            String vnfResponse = value(execution, "DCVFM_createVnfAResponse");
            logger.debug("VNF Adapter Response is: " + vnfResponse);

            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            if (vnfResponse != null) {

                if (vnfResponse.contains("createVfModuleResponse")) {
                    logger.debug("Received a Good Response from VNF Adapter for CREATE_VF_MODULE Call.");
                    execution.setVariable("DCVFM_vnfVfModuleCreateCompleted", true);
                    String heatStackId = (String) utils.getNodeText(vnfResponse, "vfModuleStackId");
                    execution.setVariable("DCVFM_heatStackId", heatStackId);
                    logger.debug("Received heat stack id from VNF Adapter: " + heatStackId);
                    rollbackData.put("VFMODULE", "heatstackid", heatStackId);

                    if (vnfResponse.contains("vfModuleOutputs")) {
                        String vfModuleOutputsXml = (String) utils.getNodeXml(vnfResponse, "vfModuleOutputs");
                        InputSource source = new InputSource(new StringReader(vfModuleOutputsXml));
                        DocumentBuilderFactory docFactory = DocumentBuilderFactory.newInstance();
                        docFactory.setNamespaceAware(true);
                        DocumentBuilder docBuilder = docFactory.newDocumentBuilder();
                        Document outputsXml = docBuilder.parse(source);

                        NodeList entries = outputsXml.getElementsByTagNameNS("*", "entry");
                        List<String> contrailNetworkPolicyFqdnList = new ArrayList<>();
                        for (int i = 0; i < entries.getLength(); i++) {
                            Node node = entries.item(i);
                            if (node.getNodeType() == Node.ELEMENT_NODE) {
                                Element element = (Element) node;
                                String key = element.getElementsByTagNameNS("*", "key").item(0).getTextContent();
                                if (key.equals("contrail-service-instance-fqdn")) {
                                    String contrailServiceInstanceFqdn =
                                            element.getElementsByTagNameNS("*", "value").item(0).getTextContent();
                                    logger.debug(
                                            "Obtained contrailServiceInstanceFqdn: " + contrailServiceInstanceFqdn);
                                    execution.setVariable("DCVFM_contrailServiceInstanceFqdn",
                                            contrailServiceInstanceFqdn);
                                } else if (key.endsWith("contrail_network_policy_fqdn")) {
                                    String contrailNetworkPolicyFqdn =
                                            element.getElementsByTagNameNS("*", "value").item(0).getTextContent();
                                    logger.debug("Obtained contrailNetworkPolicyFqdn: " + contrailNetworkPolicyFqdn);
                                    contrailNetworkPolicyFqdnList.add(contrailNetworkPolicyFqdn);
                                } else if (key.equals("oam_management_v4_address")) {
                                    String oamManagementV4Address =
                                            element.getElementsByTagNameNS("*", "value").item(0).getTextContent();
                                    logger.debug("Obtained oamManagementV4Address: " + oamManagementV4Address);
                                    execution.setVariable("DCVFM_oamManagementV4Address", oamManagementV4Address);
                                } else if (key.equals("oam_management_v6_address")) {
                                    String oamManagementV6Address =
                                            element.getElementsByTagNameNS("*", "value").item(0).getTextContent();
                                    logger.debug("Obtained oamManagementV6Address: " + oamManagementV6Address);
                                    execution.setVariable("DCVFM_oamManagementV6Address", oamManagementV6Address);
                                }

                            }
                        }
                        if (!contrailNetworkPolicyFqdnList.isEmpty()) {
                            execution.setVariable("DCVFM_contrailNetworkPolicyFqdnList", contrailNetworkPolicyFqdnList);
                        }
                    }
                } else {
                    logger.debug("Received a BAD Response from VNF Adapter for CREATE_VF_MODULE Call.");
                    exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "VNF Adapter Error");
                }
            } else {
                logger.debug("Response from VNF Adapter is Null for CREATE_VF_MODULE Call.");
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Empty response from VNF Adapter");
            }

            rollbackData.put("VFMODULE", "rollbackVnfAdapterCreate", "true");
            execution.setVariable("rollbackData", rollbackData);

        } catch (BpmnError b) {
            throw b;
        } catch (Exception e) {
            logger.debug("Internal Error Occured in PostProcess Method");
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Internal Error Occured in PostProcess Method");
        }
        logger.trace("COMPLETED postProcessVnfAdapterResponse Process");
    }

    public void preProcessUpdateAAIVfModuleRequestOrch(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preProcessUpdateAAIVfModuleRequestOrch(" + "execution="
                + execution.getId() + ")";

        logger.trace("Entered " + method);
        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessUpdateAAIVfModuleRequestOrch");

        try {

            boolean setContrailServiceInstanceFqdn = false;
            String contrailServiceInstanceFqdn = value(execution, "DCVFM_contrailServiceInstanceFqdn");
            if (!contrailServiceInstanceFqdn.equals("")) {
                setContrailServiceInstanceFqdn = true;
            }

            execution.setVariable("DCVFM_orchestrationStatus", "Created");

            String updateAAIVfModuleRequest =
                    buildUpdateAAIVfModuleRequest(execution, false, true, true, setContrailServiceInstanceFqdn);

            updateAAIVfModuleRequest = utils.formatXml(updateAAIVfModuleRequest);
            execution.setVariable("DCVFM_updateAAIVfModuleRequest", updateAAIVfModuleRequest);
            logger.debug("Outgoing UpdateAAIVfModuleRequest is: \n" + updateAAIVfModuleRequest);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preProcessUpdateAAIVfModuleRequestOrch", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during preProcessUpdateAAIVfModuleRequestOrch Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preProcessUpdateAAIVfModuleRequestOrch");

    }

    public void preProcessUpdateAAIVfModuleRequestStatus(DelegateExecution execution, String status) {
        String method = getClass().getSimpleName() + ".preProcessUpdateAAIVfModuleStatus(" + "execution="
                + execution.getId() + ")";

        logger.trace("Entered " + method);
        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessUpdateAAIVfModuleStatus");

        try {

            execution.setVariable("DCVFM_orchestrationStatus", status);

            String updateAAIVfModuleRequest = buildUpdateAAIVfModuleRequest(execution, false, true, false, false);

            updateAAIVfModuleRequest = utils.formatXml(updateAAIVfModuleRequest);
            execution.setVariable("DCVFM_updateAAIVfModuleRequest", updateAAIVfModuleRequest);
            logger.debug("Outgoing UpdateAAIVfModuleRequest is: \n" + updateAAIVfModuleRequest);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preProcessUpdateAAIVfModuleStatus", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during preProcessUpdateAAIVfModuleStatus Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preProcessUpdateAAIVfModuleStatus");

    }

    public void preProcessUpdateAAIVfModuleRequestGroup(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preProcessUpdateAAIVfModuleRequestGroup(" + "execution="
                + execution.getId() + ")";

        logger.trace("Entered " + method);
        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessUpdateAAIVfModuleRequestGroup");

        try {

            String updateAAIVfModuleRequest = buildUpdateAAIVfModuleRequest(execution, true, false, false, false);

            updateAAIVfModuleRequest = utils.formatXml(updateAAIVfModuleRequest);
            execution.setVariable("DCVFM_updateAAIVfModuleRequest", updateAAIVfModuleRequest);
            logger.debug("Outgoing UpdateAAIVfModuleRequest is: \n" + updateAAIVfModuleRequest);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preProcessUpdateAAIVfModuleRequestGroup", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during preProcessUpdateAAIVfModuleRequestGroup Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED  preProcessUpdateAAIVfModuleRequestGroup");

    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {

        execution.setVariable("prefix", prefix);
        logger.debug("STARTED ValidateSDNCResponse Process");

        WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
        boolean successIndicator = truthy(execution.getVariable("SDNCA_SuccessIndicator"));

        logger.debug("workflowException: " + workflowException);

        SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
        sdncAdapterUtils.validateSDNCResponse(execution, response, workflowException, successIndicator);

        String sdncResponse = response;
        if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
            logger.debug("Received a Good Response from SDNC Adapter for " + method + " SDNC Call.  Response is: \n"
                    + sdncResponse);
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");

            if (method.equals("assign")) {
                rollbackData.put("VFMODULE", "rollbackSDNCRequestAssign", "true");
                execution.setVariable("CRTGVNF_sdncAssignCompleted", true);
            } else if (method.equals("activate")) {
                rollbackData.put("VFMODULE", "rollbackSDNCRequestActivate", "true");
            }
            execution.setVariable("rollbackData", rollbackData);
        } else {
            logger.debug("Received a BAD Response from SDNC Adapter for " + method + " SDNC Call.");
            throw new BpmnError("MSOWorkflowException");
        }
        logger.trace("COMPLETED ValidateSDNCResponse Process");
    }

    public void preProcessUpdateAfterCreateRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessRequest Process");
        try {
            String response = value(execution, "DCVFM_assignSDNCAdapterResponse");
            logger.debug("DCVFM_assignSDNCAdapterResponse: " + response);

            String data = (String) utils.getNodeXml(response, "response-data");
            String vnfId = (String) utils.getNodeText(data, "vnf-id");

            String uuid = value(execution, "testReqId"); // for junits
            if (uuid == null) {
                uuid = value(execution, "mso-request-id") + "-" + System.currentTimeMillis();
            }

            String serviceOperation = "/VNF-API:vnfs/vnf-list/" + vnfId;
            String callbackUrl = value(execution, "DCVFM_sdncCallbackUrl");
            logger.debug("callbackUrl: " + callbackUrl);

            String SDNCGetRequest =
                    ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                            + "\t\t\t\t\t<sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                            + "\t\t\t\t\t<sdncadapter:SvcAction>query</sdncadapter:SvcAction>\n"
                            + "\t\t\t\t\t<sdncadapter:SvcOperation>%s</sdncadapter:SvcOperation>\n"
                            + "\t\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                            + "\t\t\t\t\t<sdncadapter:MsoAction>mobility</sdncadapter:MsoAction>\n"
                            + "\t\t\t\t</sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t\t<sdncadapterworkflow:SDNCRequestData></sdncadapterworkflow:SDNCRequestData>\n"
                            + "\t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(
                                    MsoUtils.xmlEscape(uuid), MsoUtils.xmlEscape(serviceOperation),
                                    MsoUtils.xmlEscape(callbackUrl));

            execution.setVariable("DCVFM_getSDNCRequest", SDNCGetRequest);
            logger.debug("Outgoing GetSDNCRequest is: \n" + SDNCGetRequest);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preProcessSDNCGetRequest", "BPMN", ErrorCode.UnknownError.getValue(),
                    "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during prepareProvision Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preProcessSDNCGetRequest Process");
    }

    public String buildUpdateAAIVfModuleRequest(DelegateExecution execution, boolean updateVolumeGroupId,
            boolean updateOrchestrationStatus, boolean updateHeatStackId, boolean updateContrailFqdn) {

        String vnfId = value(execution, "DCVFM_vnfId");
        String vfModuleId = value(execution, "DCVFM_vfModuleId");
        String volumeGroupIdString = "";
        if (updateVolumeGroupId) {
            volumeGroupIdString =
                    "<volume-group-id>" + execution.getVariable("DCVFM_volumeGroupId") + "</volume-group-id>";
        }
        String orchestrationStatusString = "";
        if (updateOrchestrationStatus) {
            orchestrationStatusString = "<orchestration-status>" + execution.getVariable("DCVFM_orchestrationStatus")
                    + "</orchestration-status>";
        }
        String heatStackIdString = "";
        if (updateHeatStackId) {
            heatStackIdString = "<heat-stack-id>" + execution.getVariable("DCVFM_heatStackId") + "</heat-stack-id>";
        }
        String contrailFqdnString = "";
        if (updateContrailFqdn) {
            contrailFqdnString = "<contrail-service-instance-fqdn>"
                    + execution.getVariable("DCVFM_contrailServiceInstanceFqdn") + "</contrail-service-instance-fqdn>";
        }

        String updateAAIVfModuleRequest = ("<UpdateAAIVfModuleRequest>\n" + "\t\t\t\t<vnf-id>%s</vnf-id>\n"
                + "\t\t\t\t<vf-module-id>%s</vf-module-id>\n" + "\t\t\t\t%s\n" + "\t\t\t\t%s\n" + "\t\t\t\t%s\n"
                + "\t\t\t\t%s\n" + "\t\t\t</UpdateAAIVfModuleRequest>").formatted(MsoUtils.xmlEscape(vnfId),
                        MsoUtils.xmlEscape(vfModuleId), heatStackIdString, orchestrationStatusString,
                        volumeGroupIdString, contrailFqdnString);

        logger.trace("updateAAIVfModule Request: " + updateAAIVfModuleRequest);
        return updateAAIVfModuleRequest;

    }

    public String buildSDNCParamsXml(DelegateExecution execution) {
        Map<?, ?> parameters = (Map<?, ?>) execution.getVariable("DCVFM_vnfParamsMap");
        for (Object name : parameters.keySet()) {
            if (((String) name).endsWith("_network")) {
                throw new IllegalStateException("No such property: param for class: " + getClass().getName());
            }
        }
        return "";
    }

    public String buildCompleteSDNCParamsXml(DelegateExecution execution) {

        String params = "";
        StringBuilder sb = new StringBuilder();
        Map<String, String> paramsMap = (Map<String, String>) execution.getVariable("DCVFM_vnfParamsMap");

        for (Map.Entry<String, String> entry : paramsMap.entrySet()) {
            String paramsXml;
            String key = entry.getKey();
            String value = entry.getValue();
            paramsXml = ("<%s>%s</%s>").formatted(key, value, key);
            params = sb.append(paramsXml).toString();
        }
        return params;
    }

    public void queryCloudRegion(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.trace("STARTED queryCloudRegion");

        try {
            String cloudRegion = value(execution, "DCVFM_cloudSiteId");

            AaiUtil aaiUtil = new AaiUtil(this);

            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                    .cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion));
            String queryCloudRegionRequest = aaiUtil.createAaiUri(uri);

            execution.setVariable("DCVFM_queryCloudRegionRequest", queryCloudRegionRequest);

            cloudRegion = (String) aaiUtil.getAAICloudReqion(execution, queryCloudRegionRequest, "PO", cloudRegion);

            if ((!"ERROR".equals(cloudRegion))) {
                if ("404".equals(execution.getVariable("DCVFM_queryCloudRegionReturnCode"))) {
                    execution.setVariable("DCVFM_cloudRegionForVolume", "AAIAIC25");
                } else {
                    execution.setVariable("DCVFM_cloudRegionForVolume", cloudRegion);
                }
                execution.setVariable("DCVFM_isCloudRegionGood", true);
            } else {
                String errorMessage = "AAI Query Cloud Region Unsuccessful. AAI Response Code: "
                        + execution.getVariable("DCVFM_queryCloudRegionReturnCode");
                logger.debug(errorMessage);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, errorMessage);
                execution.setVariable("DCVFM_isCloudRegionGood", false);
            }
            logger.debug(" is Cloud Region Good: " + execution.getVariable("DCVFM_isCloudRegionGood"));

        } catch (BpmnError b) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Rethrowing MSOWorkflowException", "BPMN", ErrorCode.UnknownError.getValue(),
                    "Exception is:\n" + b.getMessage());
            throw b;
        } catch (Exception ex) {

            String errorMessage =
                    "Bpmn error encountered in CreateVfModule flow. Unexpected Response from AAI - " + ex.getMessage();
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "AAI Query Cloud Region Failed " + errorMessage, "BPMN", ErrorCode.UnknownError.getValue(),
                    "Exception is:\n" + ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                    "Exception occured during queryCloudRegion method");
        }
    }

    /**
     *
     * This method occurs when an MSOWorkflowException is caught. It logs the variables and ensures that the
     * "WorkflowException" Variable is set.
     *
     */
    public void processBPMNException(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        try {
            logger.debug("Caught a BPMN Exception");
            logger.debug("Started processBPMNException Method");
            logger.debug("Variables List: " + execution.getVariables());
            if (execution.getVariable("WorkflowException") == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                        "Exception occured during DoCreateVfModule Sub Process");
            }

        } catch (Exception e) {
            logger.debug("Caught Exception during processBPMNException Method: " + e);
        }
        logger.debug("Completed processBPMNException Method");
    }

    public void prepareCreateAAIVfModuleVolumeGroupRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".prepareCreateAAIVfModuleVolumeGroupRequest(" + "execution="
                + execution.getId() + ")";

        logger.trace("Entered " + method);
        execution.setVariable("prefix", prefix);
        logger.trace("STARTED prepareCreateAAIVfModuleVolumeGroupRequest");

        try {

            String vnfId = value(execution, "DCVFM_vnfId");
            String vfModuleId = value(execution, "DCVFM_vfModuleId");
            String volumeGroupId = value(execution, "DCVFM_volumeGroupId");

            String aicCloudRegion = value(execution, "DCVFM_cloudRegionForVolume");
            String cloudOwner = value(execution, "DCVFM_cloudOwner");
            String createAAIVfModuleVolumeGroupRequest = ("<CreateAAIVfModuleVolumeGroupRequest>\n"
                    + "\t\t\t\t<vnf-id>%s</vnf-id>\n" + "\t\t\t\t<vf-module-id>%s</vf-module-id>\n"
                    + "\t\t\t\t<volume-group-id>%s</volume-group-id>\n"
                    + "\t\t\t\t<aic-cloud-region>%s</aic-cloud-region>\n" + "\t\t\t\t<cloud-owner>%s</cloud-owner>\n"
                    + "\t\t\t</CreateAAIVfModuleVolumeGroupRequest>").formatted(MsoUtils.xmlEscape(vnfId),
                            MsoUtils.xmlEscape(vfModuleId), MsoUtils.xmlEscape(volumeGroupId),
                            MsoUtils.xmlEscape(aicCloudRegion), MsoUtils.xmlEscape(cloudOwner));

            createAAIVfModuleVolumeGroupRequest = utils.formatXml(createAAIVfModuleVolumeGroupRequest);
            execution.setVariable("DCVFM_createAAIVfModuleVolumeGroupRequest", createAAIVfModuleVolumeGroupRequest);
            logger.debug("Outgoing CreateAAIVfModuleVolumeGroupRequest is: \n" + createAAIVfModuleVolumeGroupRequest);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing prepareCreateAAIVfModuleVolumeGroupRequest", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during prepareCreateAAIVfModuleVolumeGroupRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED  prepareCreateAAIVfModuleVolumeGroupRequest");

    }

    public void createNetworkPoliciesInAAI(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".createNetworkPoliciesInAAI(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);
        execution.setVariable("prefix", prefix);
        logger.trace("STARTED createNetworkPoliciesInAAI");

        try {

            List fqdnList = (List) execution.getVariable("DCVFM_contrailNetworkPolicyFqdnList");
            int fqdnCount = fqdnList.size();
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");

            execution.setVariable("DCVFM_networkPolicyFqdnCount", fqdnCount);
            logger.debug("DCVFM_networkPolicyFqdnCount - " + fqdnCount);

            AaiUtil aaiUriUtil = new AaiUtil(this);

            if (fqdnCount > 0) {

                for (int i = 0; i < fqdnCount; i++) {

                    int counting = i + 1;
                    String fqdn = Objects.toString(fqdnList.get(i), null);

                    AAIPluralResourceUri uri =
                            AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkPolicies());
                    uri.queryParam("network-policy-fqdn", fqdn);

                    AAIResourcesClient resourceClient = new AAIResourcesClient();

                    if (resourceClient.exists(uri)) {

                        logger.debug(
                                " QueryAAINetworkPolicyByFQDN Success REST Response, , NetworkPolicy #" + counting);

                    } else {

                        logger.debug("This network policy FQDN is not in AAI yet: " + fqdn);

                        String networkPolicyId = UUID.randomUUID().toString();
                        logger.debug("Adding network-policy with network-policy-id " + networkPolicyId);

                        NetworkPolicy policy = new NetworkPolicy();
                        policy.setNetworkPolicyId(networkPolicyId);
                        policy.setNetworkPolicyFqdn(fqdn);
                        policy.setHeatStackId(value(execution, "DCVFM_heatStackId"));

                        AAIResourceUri netUri = AAIUriFactory
                                .createResourceUri(AAIFluentTypeBuilder.network().networkPolicy(networkPolicyId));
                        resourceClient.create(netUri, policy);

                        rollbackData.put("VFMODULE", "rollbackCreateNetworkPoliciesAAI", "true");
                        rollbackData.put("VFMODULE", "contrailNetworkPolicyFqdn" + i, fqdn);
                        execution.setVariable("rollbackData", rollbackData);
                    }

                } // end loop

            } else {
                logger.debug("No contrail network policies to query/create");

            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String exceptionMessage = "Bpmn error encountered in DoCreateVfModule flow. createNetworkPoliciesInAAI() - "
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
    public void prepUpdateAAIGenericVnf(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".prepUpdateAAIGenericVnf(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);

        try {
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            String vnfId = value(execution, "DCVFM_vnfId");
            String oamManagementV4Address = value(execution, "DCVFM_oamManagementV4Address");
            String oamManagementV6Address = value(execution, "DCVFM_oamManagementV6Address");
            String ipv4OamAddressElement = "";
            String managementV6AddressElement = "";

            if (oamManagementV4Address != null && !oamManagementV4Address.isEmpty()) {
                ipv4OamAddressElement = "<ipv4-oam-address>" + oamManagementV4Address + "</ipv4-oam-address>";
            }

            if (oamManagementV6Address != null && !oamManagementV6Address.isEmpty()) {
                managementV6AddressElement =
                        "<management-v6-address>" + oamManagementV6Address + "</management-v6-address>";
            }

            rollbackData.put("VFMODULE", "oamManagementV4Address", oamManagementV4Address);

            String updateAAIGenericVnfRequest = ("\n" + "\t\t\t\t\t<UpdateAAIGenericVnfRequest>\n"
                    + "\t\t\t\t\t\t<vnf-id>%s</vnf-id>\n" + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n"
                    + "\t\t\t\t\t</UpdateAAIGenericVnfRequest>\n" + "\t\t\t\t").formatted(MsoUtils.xmlEscape(vnfId),
                            ipv4OamAddressElement, managementV6AddressElement);
            updateAAIGenericVnfRequest = utils.formatXml(updateAAIGenericVnfRequest);
            execution.setVariable("DCVM_updateAAIGenericVnfRequest", updateAAIGenericVnfRequest);
            logger.debug("Request for UpdateAAIGenericVnf:\n" + updateAAIGenericVnfRequest);

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Encountered in " + method, "BPMN", ErrorCode.UnknownError.getValue(),
                    "Exception is:\n" + e);

            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in prepUpdateAAIGenericVnf(): " + e.getMessage());
        }
    }

    /**
     * Post process a result from invoking the UpdateAAIGenericVnf subflow.
     *
     * @param execution The flow's execution instance.
     */
    public void postProcessUpdateAAIGenericVnf(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".postProcessUpdateAAIGenericVnf(" + "execution="
                + execution.getId() + ")";

        logger.trace("Entered " + method);

        try {
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");

            rollbackData.put("VFMODULE", "rollbackUpdateVnfAAI", "true");

            String vnfId = value(execution, "DCVFM_vnfId");
            String oamManagementV4Address = value(execution, "DCVFM_oamManagementV4Address");
            String oamManagementV6Address = value(execution, "DCVFM_oamManagementV6Address");
            String ipv4OamAddressElement = "";
            String managementV6AddressElement = "";

            if (oamManagementV4Address != null && !oamManagementV4Address.isEmpty()) {
                rollbackData.put("VFMODULE", "oamManagementV4Address", oamManagementV4Address);
            }

            if (oamManagementV6Address != null && !oamManagementV6Address.isEmpty()) {
                rollbackData.put("VFMODULE", "oamManagementV6Address", oamManagementV6Address);
            }

            execution.setVariable("rollbackData", rollbackData);

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in postProcessUpdateAAIGenericVnf(): " + e.getMessage());
        }
    }

    public void queryCatalogDB(DelegateExecution execution) {

        String msg = "";
        logger.trace("queryCatalogDB ");

        try {
            boolean twoPhaseDesign = false;

            String vfModuleModelName = value(execution, "DCVFM_vfModuleModelName");
            logger.debug("vfModuleModelName: " + vfModuleModelName);
            String vnfModelInfo = value(execution, "vnfModelInfo");
            String vnfModelCustomizationUuid = jsonUtil.getJsonValue(vnfModelInfo, "modelCustomizationUuid");

            logger.debug("vnfModelCustomizationUuid: " + vnfModelCustomizationUuid);

            JSONArray vnfs =
                    catalogDbUtils.getAllVnfsByVnfModelCustomizationUuid(execution, vnfModelCustomizationUuid, "v2");

            logger.debug("Incoming Query Catalog DB for Vnf Response is: " + vnfModelCustomizationUuid);

            if (vnfs != null) {
                JSONObject vnfObject = (JSONObject) vnfs.get(0);
                if (vnfObject != null) {
                    String vnfJson = vnfObject.toString();

                    VnfResource vnf = mapper.readValue(vnfJson, VnfResource.class);

                    String multiStageDesignValue = vnf.getMultiStageDesign();
                    logger.debug("multiStageDesign value from Catalog DB is: " + multiStageDesignValue);
                    if (multiStageDesignValue != null) {
                        if (multiStageDesignValue.equalsIgnoreCase("true")) {
                            twoPhaseDesign = true;
                        }
                    }
                }
            }

            logger.debug("setting twoPhaseDesign flag to: " + twoPhaseDesign);

            execution.setVariable("DCVFM_twoPhaseDesign", twoPhaseDesign);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in queryCatalogDB", "BPMN", ErrorCode.UnknownError.getValue(),
                    "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in queryCatalogDB(): " + e.getMessage());
        }
    }

    public void preProcessRollback(DelegateExecution execution) {

        logger.trace("preProcessRollback");
        try {

            Object workflowException = execution.getVariable("WorkflowException");

            if (workflowException instanceof WorkflowException) {
                logger.debug("Prev workflowException: " + ((WorkflowException) workflowException).getErrorMessage());
                execution.setVariable("prevWorkflowException", workflowException);

            }
        } catch (BpmnError e) {
            logger.debug("BPMN Error during preProcessRollback");
        } catch (Exception ex) {
            String msg = "Exception in preProcessRollback. " + ex.getMessage();
            logger.debug(msg);
        }
        logger.trace("Exit preProcessRollback");
    }

    public void postProcessRollback(DelegateExecution execution) {

        logger.trace("postProcessRollback");
        String msg = "";
        try {
            Object workflowException = execution.getVariable("prevWorkflowException");
            if (workflowException instanceof WorkflowException) {
                logger.debug("Setting prevException to WorkflowException: ");
                execution.setVariable("WorkflowException", workflowException);
            }
            execution.setVariable("rollbackData", null);
        } catch (BpmnError b) {
            logger.debug("BPMN Error during postProcessRollback");
            throw b;
        } catch (Exception ex) {
            msg = "Exception in postProcessRollback. " + ex.getMessage();
            logger.debug(msg);
        }
        logger.trace("Exit postProcessRollback");
    }


    private static String value(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static boolean truthy(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof CharSequence) {
            return ((CharSequence) value).length() != 0;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0;
        }
        if (value instanceof Character) {
            return (Character) value != 0;
        }
        if (value instanceof Collection<?>) {
            return !((Collection<?>) value).isEmpty();
        }
        if (value instanceof Map<?, ?>) {
            return !((Map<?, ?>) value).isEmpty();
        }
        return value != null && (!value.getClass().isArray() || Array.getLength(value) != 0);
    }

    private static DecomposeJsonUtil createLegacyDecomposeJsonUtil() {
        // The compatibility accessor historically exposed an instance despite the utility's private constructor.
        try {
            Constructor<DecomposeJsonUtil> constructor = DecomposeJsonUtil.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to initialize the decomposition utility", e);
        }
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

    public SDNCAdapterUtils getSdncAdapterUtils() {
        return sdncAdapterUtils;
    }

    public void setSdncAdapterUtils(SDNCAdapterUtils sdncAdapterUtils) {
        this.sdncAdapterUtils = sdncAdapterUtils;
    }

    public OofInfraUtils getOofInfraUtils() {
        return oofInfraUtils;
    }

    public void setOofInfraUtils(OofInfraUtils oofInfraUtils) {
        this.oofInfraUtils = oofInfraUtils;
    }

    public CatalogDbUtils getCatalogDbUtils() {
        return catalogDbUtils;
    }

    public void setCatalogDbUtils(CatalogDbUtils catalogDbUtils) {
        this.catalogDbUtils = catalogDbUtils;
    }

    public DecomposeJsonUtil getDecomposeJsonUtils() {
        return decomposeJsonUtils;
    }

    public void setDecomposeJsonUtils(DecomposeJsonUtil decomposeJsonUtils) {
        this.decomposeJsonUtils = decomposeJsonUtils;
    }

    public static final class ValidateAssign implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().validateSDNCResponse(execution, value(execution, "DCVFM_assignSDNCAdapterResponse"),
                    "assign");
        }
    }

    public static final class PreProcessSDNCAssignRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().preProcessSDNCAssignRequest(execution);
        }
    }

    public static final class PrepareModuleQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().preProcessSDNCGetRequest(execution, "vfmodule");
        }
    }

    public static final class ValidateModuleQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().validateSDNCResponse(execution, value(execution, "DCVFM_getSDNCAdapterResponse"),
                    "get");
        }
    }

    public static final class PreProcessUpdateAAIVfModuleRequestOrch implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().preProcessUpdateAAIVfModuleRequestOrch(execution);
        }
    }

    public static final class PreProcessSDNCActivateRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().preProcessSDNCActivateRequest(execution);
        }
    }

    public static final class ValidateActivate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().validateSDNCResponse(execution,
                    value(execution, "DCVFM_activateSDNCAdapterResponse"), "activate");
        }
    }

    public static final class PrepareCreateAAIVfModuleVolumeGroupRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().prepareCreateAAIVfModuleVolumeGroupRequest(execution);
        }
    }

    public static final class PreProcessVNFAdapterRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().preProcessVNFAdapterRequest(execution);
        }
    }

    public static final class PostProcessVNFAdapterRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().postProcessVNFAdapterRequest(execution);
        }
    }

    public static final class PostProcessCreateAAIVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().postProcessCreateAAIVfModule(execution);
        }
    }

    public static final class QueryAAIVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().queryAAIVfModule(execution);
        }
    }

    public static final class SetSuccessIndicator implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().setSuccessIndicator(execution, true);
        }
    }

    public static final class QueryCloudRegion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().queryCloudRegion(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().preProcessRequest(execution);
        }
    }

    public static final class CreateNetworkPoliciesInAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().createNetworkPoliciesInAAI(execution);
        }
    }

    public static final class PrepUpdateAAIGenericVnf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().prepUpdateAAIGenericVnf(execution);
        }
    }

    public static final class PrepareVnfQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().preProcessSDNCGetRequest(execution, "vnf");
        }
    }

    public static final class ValidateVnfQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().validateSDNCResponse(execution, value(execution, "DCVFM_getVnfSDNCAdapterResponse"),
                    "get");
        }
    }

    public static final class PreProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().preProcessRollback(execution);
        }
    }

    public static final class PostProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().postProcessRollback(execution);
        }
    }

    public static final class ProcessBPMNException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().processBPMNException(execution);
        }
    }

    public static final class SetPendingActivationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().preProcessUpdateAAIVfModuleRequestStatus(execution, "PendingActivation");
        }
    }

    public static final class QueryCatalogDB implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().queryCatalogDB(execution);
        }
    }

    public static final class QueryAAIVfModuleForStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().queryAAIVfModuleForStatus(execution);
        }
    }

    public static final class SetAssignedStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVfModule().preProcessUpdateAAIVfModuleRequestStatus(execution, "Assigned");
        }
    }
}
