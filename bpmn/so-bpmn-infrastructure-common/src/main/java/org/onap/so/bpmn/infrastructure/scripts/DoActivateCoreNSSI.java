/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020  Tech Mahindra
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
import jakarta.ws.rs.core.Response;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.RelatedToProperty;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.RelationshipData;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIObjectName;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.CatalogDbUtils;
import org.onap.so.bpmn.common.scripts.CatalogDbUtilsFactory;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.onap.so.serviceinstancebeans.CloudConfiguration;
import org.onap.so.serviceinstancebeans.LineOfBusiness;
import org.onap.so.serviceinstancebeans.ModelInfo;
import org.onap.so.serviceinstancebeans.ModelType;
import org.onap.so.serviceinstancebeans.OwningEntity;
import org.onap.so.serviceinstancebeans.Platform;
import org.onap.so.serviceinstancebeans.Project;
import org.onap.so.serviceinstancebeans.RequestDetails;
import org.onap.so.serviceinstancebeans.RequestInfo;
import org.onap.so.serviceinstancebeans.RequestParameters;
import org.onap.so.serviceinstancebeans.SubscriberInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class DoActivateCoreNSSI extends AbstractServiceTaskProcessor {
    private String prefix = "DACTCNSSI_";
    private static final Logger logger = LoggerFactory.getLogger(DoActivateCoreNSSI.class);
    private CatalogDbUtils catalogDbUtils = new CatalogDbUtilsFactory().create();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private static final ObjectMapper objectMapper = new ObjectMapper();

    private JsonUtils jsonUtil = new JsonUtils();


    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: preProcessRequest ****");

        String operationType = Objects.toString(execution.getVariable("operationType"), null);
        String oStatus = "";
        if ("activateInstance".equals(operationType)) {
            oStatus = "activated";
        } else {
            oStatus = "deactivated";
        }
        execution.setVariable("oStatus", oStatus);
        String sNssaiListAsString =
                jsonUtil.getJsonValue(Objects.toString(execution.getVariable("sliceParams"), null), "snssaiList");
        List<String> sNssaiList = jsonUtil.StringArrayToList(sNssaiListAsString);
        String sNssai = sNssaiList.get(0);
        execution.setVariable("sNssai", sNssai);
        String serviceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
        execution.setVariable("serviceType", serviceType);
        logger.debug("operationType: {} , sNssai: {}, serviceType: {}.", operationType, sNssai, serviceType);
        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: preProcessRequest ****");
    }

    public void getNetworkInstanceWithSPInstanceAssociatedWithNssiId(DelegateExecution execution) {
        logger.debug(prefix
                + " **** Enter DoActivateCoreNSSI ::: getNetworkInstanceWithSPInstanceAssociatedWithNssiId ****");
        // NSSI Id as service Instance Id to get from Request
        String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceID"), null);
        String errorMsg = "query Network Service Instance from AAI failed";
        AAIResultWrapper wrapper = queryAAI(execution, Types.SERVICE_INSTANCE, serviceInstanceId, errorMsg);
        Optional<ServiceInstance> nsi = wrapper.asBean(ServiceInstance.class);
        String networkServiceInstanceName = "";
        String networkServiceInstanceId = "";
        if (nsi.isPresent()) {
            List<Relationship> relationshipList = nsi.get().getRelationshipList() == null ? List.of()
                    : nsi.get().getRelationshipList().getRelationship();
            List<Map<String, Object>> spiWithsNssaiAndOrchStatusList = new ArrayList<>();

            for (Relationship relationship : relationshipList) {
                String relatedTo = relationship.getRelatedTo();
                if ("service-instance".equals(relatedTo)) {
                    List<RelationshipData> relationshipDataList = relationship.getRelationshipData();
                    List<RelatedToProperty> relatedToPropertyList = relationship.getRelatedToProperty();
                    for (RelationshipData relationshipData : relationshipDataList) {
                        if ("service-instance.service-instance-id".equals(relationshipData.getRelationshipKey())) {
                            // Query Every related Service Instance From AAI by service Instance ID
                            AAIResultWrapper instanceWrapper = queryAAI(execution, Types.SERVICE_INSTANCE,
                                    relationshipData.getRelationshipValue(), "No Instance Present");
                            Optional<ServiceInstance> relatedServiceInstance =
                                    instanceWrapper.asBean(ServiceInstance.class);
                            if (relatedServiceInstance.isPresent()) {
                                ServiceInstance relatedServiceInstanceObj = relatedServiceInstance.get();
                                String role = relatedServiceInstanceObj.getServiceRole();

                                if (role == null || role.isEmpty()) {
                                    networkServiceInstanceId = relatedServiceInstanceObj.getServiceInstanceId();
                                    networkServiceInstanceName = relatedServiceInstanceObj.getServiceInstanceName();
                                    logger.debug("networkServiceInstanceId: {} networkServiceInstanceName: {} ",
                                            networkServiceInstanceId, networkServiceInstanceName);
                                    execution.setVariable("networkServiceInstanceId", networkServiceInstanceId);
                                    execution.setVariable("networkServiceInstanceName", networkServiceInstanceName);
                                } else if ("slice-profile".equals(role)) {
                                    String orchestrationStatus = relatedServiceInstanceObj.getOrchestrationStatus();
                                    String sNssai = relatedServiceInstanceObj.getEnvironmentContext();
                                    if (Objects.equals(sNssai, execution.getVariable("sNssai"))) {
                                        orchestrationStatus = Objects.toString(execution.getVariable("oStatus"), null);
                                        // Slice Profile Service Instance to be updated in AAI
                                        execution.setVariable("sliceProfileServiceInstance", relatedServiceInstanceObj);
                                    }
                                    Map<String, Object> spiWithsNssaiAndOrchStatus = new LinkedHashMap<>();
                                    spiWithsNssaiAndOrchStatus.put("snssai", sNssai);
                                    spiWithsNssaiAndOrchStatus.put("status", orchestrationStatus);
                                    spiWithsNssaiAndOrchStatusList.add(spiWithsNssaiAndOrchStatus);
                                    logger.debug("service Profile's NSSAI And Orchestration Status:  "
                                            + spiWithsNssaiAndOrchStatus);
                                }
                            }
                        }
                    }
                }
            }
            execution.setVariable("snssaiAndOrchStatusList", spiWithsNssaiAndOrchStatusList);
        }
        logger.debug("NSSI ID: {}, network service instance ID: {}, name: {}", serviceInstanceId,
                networkServiceInstanceId, networkServiceInstanceName);
        // Get ServiceInstance Relationships
        getServiceInstanceRelationships(execution);
        // Get Vnf Relationships
        getVnfRelationships(execution);
        logger.debug(
                prefix + " **** Exit DoActivateCoreNSSI ::: getNetworkInstanceWithSPInstanceAssociatedWithNssiId ****");
    }


    private String prepareVnfInstanceParamsJson(DelegateExecution execution) throws IOException {
        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: prepareVnfInstanceParamsJson ****");
        List<?> instanceParamsvalues = (List<?>) execution.getVariable("snssaiAndOrchStatusList");
        Map<String, Object> nSsai = new LinkedHashMap<>();
        nSsai.put("sNssai", instanceParamsvalues);
        String supportedsNssaiJson = objectMapper.writeValueAsString(nSsai);
        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: prepareVnfInstanceParamsJson ****");
        return supportedsNssaiJson;
    }

    private void getServiceInstanceRelationships(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: getServiceInstanceRelationships ****");
        String serviceInstanceId = Objects.toString(execution.getVariable("networkServiceInstanceId"), null);
        String errorMsg = "query Network Service Instance from AAI failed";
        AAIResultWrapper wrapper = queryAAI(execution, Types.SERVICE_INSTANCE, serviceInstanceId, errorMsg);
        Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);

        String networkServiceModelInvariantUuid = si.get().getModelInvariantId();
        execution.setVariable("networkServiceModelInvariantUuid", networkServiceModelInvariantUuid);
        if (si.isPresent()) {
            List<Relationship> relationshipList = si.get().getRelationshipList() == null ? List.of()
                    : si.get().getRelationshipList().getRelationship();
            for (Relationship relationship : relationshipList) {
                String relatedTo = relationship.getRelatedTo();
                if (("owning-entity").equals(relatedTo)) {
                    List<RelationshipData> relationshipDataList = relationship.getRelationshipData();
                    for (RelationshipData relationshipData : relationshipDataList) {
                        if (("owning-entity.owning-entity-id").equals(relationshipData.getRelationshipKey())) {
                            execution.setVariable("owningEntityId", relationshipData.getRelationshipValue());
                        }
                    }
                } else if (("generic-vnf").equals(relatedTo)) {
                    List<RelationshipData> relationshipDataList = relationship.getRelationshipData();
                    List<RelatedToProperty> relatedToPropertyList = relationship.getRelatedToProperty();

                    // Get VnfId
                    for (RelationshipData relationshipData : relationshipDataList) {
                        if (("generic-vnf.vnf-id").equals(relationshipData.getRelationshipKey())) {
                            execution.setVariable("vnfId", relationshipData.getRelationshipValue());
                        }
                    }
                    // Get Vnf Name Check If necessary
                    for (RelatedToProperty relatedToProperty : relatedToPropertyList) {
                        if (("generic-vnf.vnf-name").equals(relatedToProperty.getPropertyKey())) {
                            execution.setVariable("vnfName", relatedToProperty.getPropertyValue());
                        }
                    }
                } else if (("project").equals(relatedTo)) {
                    List<RelationshipData> relationshipDataList = relationship.getRelationshipData();
                    for (RelationshipData relationshipData : relationshipDataList) {
                        if (("project.project-name").equals(relationshipData.getRelationshipKey())) {
                            execution.setVariable("projectName", relationshipData.getRelationshipValue());
                        }
                    }
                }
            }
            logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: getServiceInstanceRelationships ****");
        }
    }

    private void getVnfRelationships(DelegateExecution execution) {

        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: getVnfRelationships ****");
        String msg = "query Generic Vnf from AAI failed";
        try {
            AAIResourceUri uri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.network().genericVnf(Objects.toString(execution.getVariable("vnfId"), null)));
            if (!getAAIClient().exists(uri)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
            }
            AAIResultWrapper wrapper = getAAIClient().get(uri, NotFoundException.class);
            Optional<GenericVnf> vnf = wrapper.asBean(GenericVnf.class);
            if (vnf.isPresent()) {
                List<Relationship> relationshipList = vnf.get().getRelationshipList() == null ? List.of()
                        : vnf.get().getRelationshipList().getRelationship();
                for (Relationship relationship : relationshipList) {
                    String relatedTo = relationship.getRelatedTo();
                    if (("tenant").equals(relatedTo)) {
                        List<RelationshipData> relationshipDataList = relationship.getRelationshipData();
                        for (RelationshipData relationshipData : relationshipDataList) {
                            if (("tenant.tenant-id").equals(relationshipData.getRelationshipKey())) {
                                execution.setVariable("tenantId", relationshipData.getRelationshipValue());
                            }
                        }
                    } else if (("cloud-region").equals(relatedTo)) {
                        List<RelationshipData> relationshipDataList = relationship.getRelationshipData();

                        for (RelationshipData relationshipData : relationshipDataList) {
                            if (("cloud-region.cloud-owner").equals(relationshipData.getRelationshipKey())) {
                                execution.setVariable("cloudOwner", relationshipData.getRelationshipValue());
                            } else if (("cloud-region.cloud-region-id").equals(relationshipData.getRelationshipKey())) {
                                execution.setVariable("lcpCloudRegionId", relationshipData.getRelationshipValue());
                            }
                        }
                    } else if (("platform").equals(relatedTo)) {
                        List<RelationshipData> relationshipDataList = relationship.getRelationshipData();
                        for (RelationshipData relationshipData : relationshipDataList) {
                            if (("platform.platform-name").equals(relationshipData.getRelationshipKey())) {
                                execution.setVariable("platformName", relationshipData.getRelationshipValue());
                            }
                        }
                    } else if (("line-of-business").equals(relatedTo)) {
                        List<RelationshipData> relationshipDataList = relationship.getRelationshipData();
                        for (RelationshipData relationshipData : relationshipDataList) {
                            if (("line-of-business.line-of-business-name")
                                    .equals(relationshipData.getRelationshipKey())) {
                                execution.setVariable("lineOfBusinessName", relationshipData.getRelationshipValue());
                            }
                        }
                    }
                }
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in getVnfRelationships " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: getVnfRelationships ****");
    }


    /**
     * query AAI
     *
     * @param execution
     * @param aaiObjectType
     * @param instanceId
     * @return AAIResultWrapper
     */
    private AAIResultWrapper queryAAI(DelegateExecution execution, AAIObjectName aaiObjectName, String instanceId,
            String errorMsg) {
        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: queryAAI ****");

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String serviceType = Objects.toString(execution.getVariable("serviceType"), null);

        AAIResourceUri resourceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(instanceId));
        if (!getAAIClient().exists(resourceUri)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, errorMsg);
        }
        AAIResultWrapper wrapper = getAAIClient().get(resourceUri, NotFoundException.class);

        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: queryAAI ****");
        return wrapper;
    }

    public void getServiceVNFAndVFsFromCatalogDB(DelegateExecution execution) {
        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: getServiceVNFAndVFsFromCatalogDB ****");

        String modelInvariantUuid = Objects.toString(execution.getVariable("networkServiceModelInvariantUuid"), null);

        try {
            CatalogDbUtils catalogDbUtils = new CatalogDbUtilsFactory().create();
            String json =
                    catalogDbUtils.getServiceResourcesByServiceModelInvariantUuidString(execution, modelInvariantUuid);
            logger.debug("***** JSON IS: " + json);

            String serviceVnfs = Objects.toString(jsonUtil.getJsonValue(json, "serviceResources.serviceVnfs"), "");
            String serviceModelInfo = Objects.toString(jsonUtil.getJsonValue(json, "serviceResources.modelInfo"), "");
            execution.setVariable("serviceVnfs", serviceVnfs);
            execution.setVariable("serviceModelInfo", serviceModelInfo);
            logger.debug(prefix + " ***** serviceVnfs : " + serviceVnfs);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in getServiceVNFAndVFsFromCatalogDB " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: getServiceVNFAndVFsFromCatalogDB ****");
    }

    public void prepareSOMacroRequestPayLoad(DelegateExecution execution) throws IOException {
        logger.debug("**** Enter DoActivateCoreNSSI ::: prepareSOMacroRequestPayLoad ****");
        String json = Objects.toString(execution.getVariable("serviceVnfs"), null);
        List<Map<String, Object>> vnfList =
                objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {});
        Map<String, Object> serviceMap =
                objectMapper.readValue(Objects.toString(execution.getVariable("serviceModelInfo"), null),
                        new TypeReference<Map<String, Object>>() {});
        ModelInfo serviceModelInfo = new ModelInfo();
        serviceModelInfo.setModelType(ModelType.service);
        serviceModelInfo.setModelInvariantId(Objects.toString(serviceMap.get("modelInvariantUuid"), null));
        serviceModelInfo.setModelVersionId(Objects.toString(serviceMap.get("modelUuid"), null));
        serviceModelInfo.setModelName(Objects.toString(serviceMap.get("modelName"), null));
        serviceModelInfo.setModelVersion(Objects.toString(serviceMap.get("modelVersion"), null));
        // List of Vnfs
        List<Object> vnfModelInfoList = new ArrayList<>();

        Map<String, Object> vnfMap = vnfList.get(0);
        // List of VFModules
        List<Map<String, Object>> vfModuleList =
                objectMapper.convertValue(vnfMap.get("vfModules"), new TypeReference<List<Map<String, Object>>>() {});

        // List of VfModules
        List<ModelInfo> vfModelInfoList = new ArrayList<>();

        // Traverse VFModules List and add in vfModelInfoList
        for (Map<String, Object> vfModule : vfModuleList) {
            ModelInfo vfModelInfo = objectMapper.convertValue(vfModule.get("modelInfo"), ModelInfo.class);
            vfModelInfo.setModelCustomizationId(vfModelInfo.getModelCustomizationUuid());
            vfModelInfo.setModelVersionId(vfModelInfo.getModelId());
            vfModelInfoList.add(vfModelInfo);
        }

        String networkServiceInstanceName = Objects.toString(execution.getVariable("networkServiceInstanceName"), null);
        // RequestInfo
        RequestInfo requestInfo = new RequestInfo();

        // Dummy Product FamilyId
        requestInfo.setProductFamilyId("test1234");
        requestInfo.setSource("VID");
        requestInfo.setInstanceName(networkServiceInstanceName);
        requestInfo.setSuppressRollback(false);
        requestInfo.setRequestorId("NBI");

        // Service Level InstanceParams
        List<Map<String, Object>> serviceParams = new ArrayList<>();
        Map<String, Object> serviceParamsValues = new LinkedHashMap<>();
        serviceParams.add(serviceParamsValues);

        // Cloud Configuration
        String lcpCloudRegionId = Objects.toString(execution.getVariable("lcpCloudRegionId"), null);
        String tenantId = Objects.toString(execution.getVariable("tenantId"), null);
        String cloudOwner = Objects.toString(execution.getVariable("cloudOwner"), null);
        CloudConfiguration cloudConfiguration = new CloudConfiguration();
        cloudConfiguration.setLcpCloudRegionId(lcpCloudRegionId);
        cloudConfiguration.setTenantId(tenantId);
        cloudConfiguration.setCloudOwner(cloudOwner);

        // VFModules List
        List<Map<String, Object>> vfModules = new ArrayList<>();
        for (ModelInfo vfModuleModelInfo : vfModelInfoList) {
            // Individual VFModule List
            Map<String, Object> vfModuleValues = new LinkedHashMap<>();
            vfModuleValues.put("modelInfo", vfModuleModelInfo);
            vfModuleValues.put("instanceName", vfModuleModelInfo.getModelName());

            // VFModule InstanceParams should be empty or this field should not be there?
            List<Map<String, Object>> vfModuleInstanceParams = new ArrayList<>();
            vfModuleValues.put("instanceParams", vfModuleInstanceParams);
            vfModules.add(vfModuleValues);
        }

        // Vnf intsanceParams
        List<Map<String, Object>> vnfInstanceParamsList = new ArrayList<>();
        String supportedsNssaiJson = prepareVnfInstanceParamsJson(execution);

        Map<String, Object> supportedNssai = new LinkedHashMap<>();
        supportedNssai.put("supportedsNssai", supportedsNssaiJson);
        vnfInstanceParamsList.add(supportedNssai);

        Platform platform = new Platform();
        String platformName = Objects.toString(execution.getVariable("platformName"), null);
        platform.setPlatformName(platformName);

        LineOfBusiness lineOfbusiness = new LineOfBusiness();
        String lineOfBusinessName = Objects.toString(execution.getVariable("lineOfBusinessName"), null);
        lineOfbusiness.setLineOfBusinessName(lineOfBusinessName);

        ModelInfo vnfModelInfo = objectMapper.convertValue(vnfMap.get("modelInfo"), ModelInfo.class);
        vnfModelInfo.setModelCustomizationId(vnfModelInfo.getModelCustomizationUuid());
        vnfModelInfo.setModelVersionId(vnfModelInfo.getModelId());

        // Vnf Values
        Map<String, Object> vnfValues = new LinkedHashMap<>();
        vnfValues.put("lineOfBusiness", lineOfbusiness);
        vnfValues.put("platform", platform);
        vnfValues.put("productFamilyId", "test1234");
        vnfValues.put("cloudConfiguration", cloudConfiguration);
        vnfValues.put("vfModules", vfModules);
        vnfValues.put("modelInfo", vnfModelInfo);
        vnfValues.put("instanceName", vnfModelInfo.getModelInstanceName());
        vnfValues.put("instanceParams", vnfInstanceParamsList);

        vnfModelInfoList.add(vnfValues);
        // Service Level Resources
        Map<String, Object> serviceResources = new LinkedHashMap<>();
        serviceResources.put("vnfs", vnfModelInfoList);

        // Service Values
        String serviceInstanceName = Objects.toString(execution.getVariable("networkServiceInstanceName"), null);
        Map<String, Object> serviceValues = new LinkedHashMap<>();
        serviceValues.put("modelInfo", serviceModelInfo);
        serviceValues.put("instanceName", serviceInstanceName);
        serviceValues.put("resources", serviceResources);
        serviceValues.put("instanceParams", serviceParams);

        // UserParams Values
        Map<String, Object> userParamsValues = new LinkedHashMap<>();

        Map<String, Object> homingSolution = new LinkedHashMap<>();
        homingSolution.put("Homing_Solution", "none");

        userParamsValues.put("service", serviceValues);

        // UserParams
        List<Map<String, Object>> userParams = new ArrayList<>();
        userParams.add(homingSolution);
        userParams.add(userParamsValues);

        // Request Parameters
        String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
        RequestParameters requestParameters = new RequestParameters();
        requestParameters.setaLaCarte(false);
        requestParameters.setSubscriptionServiceType(serviceType);
        requestParameters.setUserParams(userParams);

        // SubscriberInfo
        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        SubscriberInfo subscriberInfo = new SubscriberInfo();
        subscriberInfo.setGlobalSubscriberId(globalSubscriberId);

        // Owning Entity
        String owningEntityId = Objects.toString(execution.getVariable("owningEntityId"), null);
        OwningEntity owningEntity = new OwningEntity();
        owningEntity.setOwningEntityId(owningEntityId);

        // Project
        String projectName = Objects.toString(execution.getVariable("projectName"), null);
        Project project = new Project();
        project.setProjectName(projectName);

        RequestDetails requestDetails = new RequestDetails();
        requestDetails.setModelInfo(serviceModelInfo);
        requestDetails.setSubscriberInfo(subscriberInfo);
        requestDetails.setRequestInfo(requestInfo);
        requestDetails.setRequestParameters(requestParameters);
        requestDetails.setCloudConfiguration(cloudConfiguration);
        requestDetails.setOwningEntity(owningEntity);
        requestDetails.setProject(project);

        Map<String, Object> requestDetailsMap = new LinkedHashMap<>();
        requestDetailsMap.put("requestDetails", requestDetails);
        String requestPayload = objectMapper.writeValueAsString(requestDetailsMap);
        logger.debug("requestDetails " + requestPayload);
        execution.setVariable("requestPayload", requestPayload);

        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: prepareSOMacroRequestPayLoad ****");
    }

    public void sendPutRequestToSOMacro(DelegateExecution execution) {

        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: sendPutRequestToSOMacro ****");
        try {
            String msoEndpoint = UrnPropertiesReader.getVariable("mso.infra.endpoint.url", execution);
            String networkServiceInstanceId = Objects.toString(execution.getVariable("networkServiceInstanceId"), null);
            String vnfId = Objects.toString(execution.getVariable("vnfId"), null);
            String url = msoEndpoint + "/serviceInstantiation/v7/serviceInstances/" + networkServiceInstanceId
                    + "/vnfs/" + vnfId;
            String requestBody = Objects.toString(execution.getVariable("requestPayload"), null);
            String encodeString = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            logger.debug("msoEndpoint: " + msoEndpoint + "  " + "url: " + url + " requestBody: " + requestBody);
            HttpClient httpClient = getHttpClientFactory().newJsonClient(new URL(url), ONAPComponents.SO);
            httpClient.addAdditionalHeader("Authorization", encodeString);
            httpClient.addAdditionalHeader("Accept", "application/json");
            Response httpResponse = httpClient.put(requestBody);
            handleSOResponse(httpResponse, execution);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception any) {
            String msg = prefix + " Exception in DoActivateCoreNSSI " + any.getCause();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: sendPostRequestToSOMacro ****");
    }

    /**
     * Handle SO Response for PUT and prepare update operation status
     *
     * @param execution
     */
    private void handleSOResponse(Response httpResponse, DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: handleSOResponse ****");

        int soResponseCode = httpResponse.getStatus();
        logger.debug("soResponseCode : " + soResponseCode);

        if (soResponseCode >= 200 && soResponseCode < 204 && httpResponse.hasEntity()) {
            String soResponse = httpResponse.readEntity(String.class);
            logger.debug("soResponse: " + soResponse);
            String macroOperationId = jsonUtil.getJsonValue(soResponse, "requestReferences.requestId");
            String requestSelfLink = jsonUtil.getJsonValue(soResponse, "requestReferences.requestSelfLink");
            execution.setVariable("macroOperationId", macroOperationId);
            execution.setVariable("requestSelfLink", requestSelfLink);
            execution.setVariable("isSOTimeOut", "no");
            execution.setVariable("isSOResponseSucceed", "yes");
        } else {
            execution.setVariable("isSOResponseSucceed", "no");
            prepareFailedOperationStatusUpdate(execution);
        }

        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: handleSOResponse ****");
    }

    public void getSOPUTProgress(DelegateExecution execution) throws IOException {
        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: getSOPUTProgress ****");
        String url = Objects.toString(execution.getVariable("requestSelfLink"), null);
        HttpClient httpClient = getHttpClientFactory().newJsonClient(new URL(url), ONAPComponents.SO);
        String encodeString = UrnPropertiesReader.getSoBasicAuthHeader(execution);
        httpClient.addAdditionalHeader("Authorization", encodeString);
        httpClient.addAdditionalHeader("Accept", "application/json");
        Response httpResponse = httpClient.get();
        logger.debug("httpResponse " + httpResponse);
        int soResponseCode = httpResponse.getStatus();
        logger.debug("soResponseCode : " + soResponseCode);
        if (soResponseCode >= 200 && soResponseCode < 204 && httpResponse.hasEntity()) {
            String soResponse = httpResponse.readEntity(String.class);
            logger.debug("soResponse: " + soResponse);
            String requestState = jsonUtil.getJsonValue(soResponse, "request.requestStatus.requestState");
            logger.debug("requestState: " + requestState);
            execution.setVariable("requestState", requestState);
        } else {
            execution.setVariable("isSOResponseSucceed", "no");
            prepareFailedOperationStatusUpdate(execution);
        }
        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: getSOPUTProgress ****");
    }

    public void timeDelay() {
        try {
            logger.debug(prefix + " **** DoActivateCoreNSSI ::: timeDelay going to sleep for 5 sec");
            Thread.sleep(5000);
            logger.debug("**** DoActivateCoreNSSI ::: timeDelay wakeup after 5 sec");
        } catch (InterruptedException e) {
            logger.error(prefix + " **** DoActivateCoreNSSI ::: timeDelay exception" + e);
        }
    }

    public void prepareUpdateResourceOperationStatus(DelegateExecution execution) {

        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: prepareUpdateResourceOperationStatus ****");

        String soRequestState = Objects.toString(execution.getVariable("requestState"), null);
        // Prepare Update Status for PUT failure and success
        if ("COMPLETE".equalsIgnoreCase(soRequestState)) {
            execution.setVariable("progress", "100");
            execution.setVariable("status", "finished");
            execution.setVariable("operationContent", "AllocteCoreNSSI successful.");
            logger.debug("Success, result: {}, reason: {}", execution.getVariable("result"),
                    execution.getVariable("reason"));
        } else {
            logger.debug("SO PUT Failure with State: " + soRequestState);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "SO PUT Failure");
        }
        setResourceOperationStatus(execution);
        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: prepareUpdateResourceOperationStatus ****");
    }

    public void updateSliceProfileOrchestrationStatus(DelegateExecution execution) {

        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: updateSliceProfileOrchestrationStatus ****");

        String globalCustId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
        String oStatus = Objects.toString(execution.getVariable("oStatus"), null);

        ServiceInstance si = (ServiceInstance) execution.getVariable("sliceProfileServiceInstance");
        String sliceProfileInstanceId = si.getServiceInstanceId();

        if (sliceProfileInstanceId == null) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Slice Profile Instance Update failed");
        }
        si.setOrchestrationStatus(oStatus);

        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalCustId)
                .serviceSubscription(serviceType).serviceInstance(sliceProfileInstanceId));
        try {
            getAAIClient().update(uri, si);
            setResourceOperationStatus(execution);
        } catch (Exception e) {
            logger.info("Update OrchestrationStatus in AAI failed");
            String msg = "Update OrchestrationStatus in AAI failed, " + e.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: updateSliceProfileOrchestrationStatus ****");
    }

    /**
     * prepare ResourceOperation status
     *
     * @param execution
     * @param operationType
     */
    private void setResourceOperationStatus(DelegateExecution execution) {

        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: setResourceOperationStatus ****");

        String serviceId = Objects.toString(execution.getVariable("nsiId"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String nssiId = Objects.toString(execution.getVariable("serviceInstanceID"), null);
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        String operationType = Objects.toString(execution.getVariable("operationType"), null);
        ResourceOperationStatus resourceOperationStatus = new ResourceOperationStatus();
        resourceOperationStatus.setServiceId(serviceId);
        resourceOperationStatus.setJobId(jobId);
        resourceOperationStatus.setOperationId(jobId);
        resourceOperationStatus.setResourceTemplateUUID(modelUuid);
        resourceOperationStatus.setResourceInstanceID(nssiId);
        resourceOperationStatus.setOperType(operationType);
        resourceOperationStatus.setStatus("finished");
        resourceOperationStatus.setProgress("100");
        resourceOperationStatus.setStatusDescription("Core Activation Successful");
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, resourceOperationStatus);

        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: setResourceOperationStatus ****");
    }

    public void prepareFailedOperationStatusUpdate(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoActivateCoreNSSI ::: prepareFailedOperationStatusUpdate ****");

        String serviceId = Objects.toString(execution.getVariable("nsiId"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String nssiId = Objects.toString(execution.getVariable("serviceInstanceID"), null);
        String operationType = Objects.toString(execution.getVariable("operationType"), null);
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);

        ResourceOperationStatus resourceOperationStatus = new ResourceOperationStatus();
        resourceOperationStatus.setServiceId(serviceId);
        resourceOperationStatus.setJobId(jobId);
        resourceOperationStatus.setOperationId(jobId);
        resourceOperationStatus.setResourceInstanceID(nssiId);
        resourceOperationStatus.setResourceTemplateUUID(modelUuid);
        resourceOperationStatus.setOperType(operationType);
        resourceOperationStatus.setProgress("0");
        resourceOperationStatus.setStatus("failed");
        resourceOperationStatus.setStatusDescription("Core NSSI Activation Failed");
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, resourceOperationStatus);

        logger.debug(prefix + " **** Exit DoActivateCoreNSSI ::: prepareFailedOperationStatusUpdate ****");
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

    public CatalogDbUtils getCatalogDbUtils() {
        return catalogDbUtils;
    }

    public void setCatalogDbUtils(CatalogDbUtils catalogDbUtils) {
        this.catalogDbUtils = catalogDbUtils;
    }

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateCoreNSSI().preProcessRequest(execution);
        }
    }

    public static final class GetServiceVNFAndVFsFromCatalogDB implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateCoreNSSI().getServiceVNFAndVFsFromCatalogDB(execution);
        }
    }

    public static final class PrepareSOMacroRequestPayLoad implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoActivateCoreNSSI().prepareSOMacroRequestPayLoad(execution);
        }
    }

    public static final class UpdateSliceProfileOrchestrationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateCoreNSSI().updateSliceProfileOrchestrationStatus(execution);
        }
    }

    public static final class GetNetworkInstanceWithSPInstanceAssociatedWithNssiId implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateCoreNSSI().getNetworkInstanceWithSPInstanceAssociatedWithNssiId(execution);
        }
    }

    public static final class SendPutRequestToSOMacro implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateCoreNSSI().sendPutRequestToSOMacro(execution);
        }
    }

    public static final class PrepareUpdateResourceOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateCoreNSSI().prepareUpdateResourceOperationStatus(execution);
        }
    }

    public static final class PrepareFailedOperationStatusUpdate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateCoreNSSI().prepareFailedOperationStatusUpdate(execution);
        }
    }

    public static final class GetSOPUTProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoActivateCoreNSSI().getSOPUTProgress(execution);
        }
    }

    public static final class TimeDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateCoreNSSI().timeDelay();
        }
    }
}
