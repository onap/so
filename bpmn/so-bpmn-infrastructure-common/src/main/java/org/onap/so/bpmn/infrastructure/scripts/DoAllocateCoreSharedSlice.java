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

import static org.apache.commons.lang3.StringUtils.isBlank;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.RelatedToProperty;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.RelationshipData;
import org.onap.aai.domain.yang.RelationshipList;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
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
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class DoAllocateCoreSharedSlice extends AbstractServiceTaskProcessor {

    private String prefix = "DACSNSSI_";
    private static final Logger logger = LoggerFactory.getLogger(DoAllocateCoreSharedSlice.class);
    private final CatalogDbUtils catalogDbUtils = new CatalogDbUtilsFactory().create();
    private final RequestDBUtil requestDBUtil = new RequestDBUtil();
    private final ExceptionUtil exceptionUtil = new ExceptionUtil();
    private final JsonUtils jsonUtil = new JsonUtils();
    private static final ObjectMapper mapper = new ObjectMapper();

    @Override
    public void preProcessRequest(DelegateExecution execution) {

        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: preProcessRequest ****");
        // Get NSSI Solutions
        String nssisolutions = Objects.toString(execution.getVariable("solutions"), null);
        String nssiId = jsonUtil.getJsonValue(nssisolutions, "NSSIId");

        if (isBlank(nssiId)) {
            String msg = "solution nssiId is null";
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        } else {
            execution.setVariable("nssiId", nssiId);
        }

        String sNssaiListAsString =
                jsonUtil.getJsonValue(Objects.toString(execution.getVariable("sliceProfile"), null), "snssaiList");
        List<String> sNssaiList = jsonUtil.StringArrayToList(sNssaiListAsString);
        String sNssai = sNssaiList.get(0);
        execution.setVariable("sNssai", sNssai);

        // Setting this value in Map
        Map<String, Object> spiWithsNssaiAndOrchStatus = new LinkedHashMap<>();
        spiWithsNssaiAndOrchStatus.put("snssai", sNssai);
        spiWithsNssaiAndOrchStatus.put("status", "created");

        List<Map<String, Object>> spiWithsNssaiAndOrchStatusList = new ArrayList<>();
        spiWithsNssaiAndOrchStatusList.add(spiWithsNssaiAndOrchStatus);

        execution.setVariable("snssaiAndOrchStatusList", spiWithsNssaiAndOrchStatusList);
        logger.debug("service Profile's NSSAI And Orchestration Status:  " + spiWithsNssaiAndOrchStatus);

        String serviceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
        execution.setVariable("serviceType", serviceType);
        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: preProcessRequest ****");
    }

    public void getNetworkInstanceAssociatedWithNssiId(DelegateExecution execution) {

        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: getNetworkInstanceAssociatedWithNssiId ****");

        // NSSI Id as service Instance Id to get from Request
        String serviceInstanceId = Objects.toString(execution.getVariable("nssiId"), null);

        String errorMsg = "query Network Service Instance from AAI failed";
        AAIResultWrapper wrapper = queryAAI(execution, serviceInstanceId, errorMsg);
        Optional<ServiceInstance> nsi = wrapper.asBean(ServiceInstance.class);

        String networkServiceInstanceName = "";
        String networkServiceInstanceId = "";
        if (nsi.isPresent()) {
            List<Relationship> relationshipList = relationships(nsi.get().getRelationshipList());

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> spiWithsNssaiAndOrchStatusList =
                    (List<Map<String, Object>>) execution.getVariable("snssaiAndOrchStatusList");

            if (spiWithsNssaiAndOrchStatusList == null) {
                spiWithsNssaiAndOrchStatusList = new ArrayList<>();
            }

            for (Relationship relationship : relationshipList) {
                String relatedTo = relationship.getRelatedTo();
                if ("service-instance".equals(relatedTo)) {
                    List<RelationshipData> relationshipDataList = relationship.getRelationshipData();
                    List<RelatedToProperty> relatedToPropertyList = relationship.getRelatedToProperty();
                    for (RelationshipData relationshipData : relationshipDataList) {
                        if ("service-instance.service-instance-id".equals(relationshipData.getRelationshipKey())) {
                            logger.debug(
                                    "**** service-instance.service-instance-id 1 :: getServiceInstanceRelationships  :: "
                                            + relationshipData.getRelationshipValue());

                            // Query Every related Service Instance From AAI by service Instance ID
                            AAIResultWrapper instanceWrapper =
                                    queryAAI(execution, relationshipData.getRelationshipValue(), "No Instance Present");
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

                                } else if ("slice-profile-instance".equals(role)) {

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
        logger.debug("NSSI Id: {}, network Service Instance Id: {}, serviceName: {}", serviceInstanceId,
                networkServiceInstanceId, networkServiceInstanceName);
        // Get ServiceInstance Relationships
        getServiceInstanceRelationships(execution);
        // Get Vnf Relationships
        getVnfRelationships(execution);

        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: getNetworkInstanceAssociatedWithNssiId ****");
    }

    private void getServiceInstanceRelationships(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: getServiceInstanceRelationships ****");
        String serviceInstanceId = Objects.toString(execution.getVariable("networkServiceInstanceId"), null);
        String errorMsg = "query Network Service Instance from AAI failed";
        AAIResultWrapper wrapper = queryAAI(execution, serviceInstanceId, errorMsg);
        Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);

        String networkServiceModelInvariantUuid = si.get().getModelInvariantId();
        execution.setVariable("networkServiceModelInvariantUuid", networkServiceModelInvariantUuid);
        if (si.isPresent()) {
            List<Relationship> relationshipList = relationships(si.get().getRelationshipList());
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
            logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: getServiceInstanceRelationships ****");
        }
    }

    private void getVnfRelationships(DelegateExecution execution) {

        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: getVnfRelationships ****");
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
                List<Relationship> relationshipList = relationships(vnf.get().getRelationshipList());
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
        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: getVnfRelationships ****");
    }

    /**
     * query AAI
     *
     * @param execution
     * @param aaiObjectName
     * @param instanceId
     * @return AAIResultWrapper
     */
    private AAIResultWrapper queryAAI(DelegateExecution execution, String instanceId, String errorMsg) {
        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: queryAAI ****");
        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
        AAIResourceUri resourceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(instanceId));
        if (!getAAIClient().exists(resourceUri)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, errorMsg);
        }
        AAIResultWrapper wrapper = getAAIClient().get(resourceUri, NotFoundException.class);
        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: queryAAI ****");
        return wrapper;
    }

    public void getServiceVNFAndVFsFromCatalogDB(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: getServiceVNFAndVFsFromCatalogDB ****");
        String serviceVnfs = "";
        String msg = "";
        String modelInvariantUuid = Objects.toString(execution.getVariable("networkServiceModelInvariantUuid"), null);
        try {
            String json =
                    catalogDbUtils.getServiceResourcesByServiceModelInvariantUuidString(execution, modelInvariantUuid);
            logger.debug("***** JSON IS: " + json);
            serviceVnfs = Objects.toString(jsonUtil.getJsonValue(json, "serviceResources.serviceVnfs"), "");
            String serviceModelInfo = Objects.toString(jsonUtil.getJsonValue(json, "serviceResources.modelInfo"), "");
            execution.setVariable("serviceModelInfo", serviceModelInfo);
            execution.setVariable("serviceVnfs", serviceVnfs);
            logger.debug("***** serviceVnfs is: " + serviceVnfs);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: getServiceVNFAndVFsFromCatalogDB ****");
    }

    public void prepareSOMacroRequestPayload(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: prepareSOMacroRequestPayLoad ****");
        String json = Objects.toString(execution.getVariable("serviceVnfs"), null);
        List<Map<String, Object>> vnfList = readJson(json, new TypeReference<List<Map<String, Object>>>() {});
        Map<String, Object> serviceMap = readJson(Objects.toString(execution.getVariable("serviceModelInfo"), null),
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
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> vfModuleList = (List<Map<String, Object>>) vnfMap.get("vfModules");

        // List of VfModules
        List<ModelInfo> vfModelInfoList = new ArrayList<>();

        // Traverse VFModules List and add in vfModelInfoList
        for (Map<String, Object> vfModule : vfModuleList) {
            ModelInfo vfModelInfo = mapper.convertValue(vfModule.get("modelInfo"), ModelInfo.class);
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

        ModelInfo vnfModelInfo = mapper.convertValue(vnfMap.get("modelInfo"), ModelInfo.class);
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
        String requestPayload = writeJson(requestDetailsMap);
        logger.debug("requestDetails " + requestPayload);
        execution.setVariable("requestPayload", requestPayload);

        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: prepareSOMacroRequestPayLoad ****");
    }

    private String prepareVnfInstanceParamsJson(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: prepareVnfInstanceParamsJson ****");
        Object instanceParamsvalues = execution.getVariable("snssaiAndOrchStatusList");
        Map<String, Object> nSsai = new LinkedHashMap<>();
        nSsai.put("sNssai", instanceParamsvalues);
        String supportedsNssaiJson = writeJson(nSsai);
        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: prepareVnfInstanceParamsJson ****");
        return supportedsNssaiJson;
    }

    public void sendPutRequestToSOMacro(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: sendPutRequestToSOMacro ****");
        try {
            String msoEndpoint = UrnPropertiesReader.getVariable("mso.infra.endpoint.url", execution);
            String networkServiceInstanceId = Objects.toString(execution.getVariable("networkServiceInstanceId"), null);
            String vnfId = Objects.toString(execution.getVariable("vnfId"), null);
            String url = msoEndpoint + "/serviceInstantiation/v7/serviceInstances/" + networkServiceInstanceId
                    + "/vnfs/" + vnfId;
            String requestBody = Objects.toString(execution.getVariable("requestPayload"), null);
            String encodeString = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            logger.debug("msoEndpoint: " + msoEndpoint + "  " + "url: " + url + " requestBody: " + requestBody);
            HttpClient httpClient = getHttpClientFactory().newJsonClient(toUrl(url), ONAPComponents.SO);
            httpClient.addAdditionalHeader("Authorization", encodeString);
            httpClient.addAdditionalHeader("Accept", "application/json");
            Response httpResponse = httpClient.put(requestBody);
            handleSOResponse(httpResponse, execution);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception any) {
            String msg = prefix + " Exception in DoAllocate Shared " + any.getCause();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: sendPostRequestToSOMacro ****");
    }

    /**
     * Handle SO Response for PUT and prepare update operation status
     *
     * @param execution
     */
    private void handleSOResponse(Response httpResponse, DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: handleSOResponse ****");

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
        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: handleSOResponse ****");
    }

    public void getSOPUTProgress(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: getSOPUTProgress ****");
        String url = Objects.toString(execution.getVariable("requestSelfLink"), null);
        HttpClient httpClient = getHttpClientFactory().newJsonClient(toUrl(url), ONAPComponents.SO);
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
        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: getSOPUTProgress ****");
    }

    public void timeDelay() {
        try {
            logger.debug(prefix + " **** DoAllocateCoreSharedSlice ::: timeDelay going to sleep for 5 sec");
            Thread.sleep(5000);
            logger.debug("**** DoActivateCoreNSSI ::: timeDelay wakeup after 5 sec");
        } catch (InterruptedException e) {
            logger.error(prefix + " **** DoAllocateCoreSharedSlice ::: timeDelay exception" + e);
        }
    }

    public void prepareUpdateResourceOperationStatus(DelegateExecution execution) {

        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: prepareUpdateResourceOperationStatus ****");
        // Prepare Update Status for PUT failure and success
        if ("YES".equals(execution.getVariable("isTimeOut"))) {
            logger.debug("TIMEOUT - SO PUT Failure");
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "SO PUT Failure");
        } else {
            execution.setVariable("progress", "100");
            execution.setVariable("status", "finished");
            execution.setVariable("operationContent", "AllocteCoreNSSI Shared successful.");
            logger.debug("prepareFailureStatus,result:{}, reason: {}", execution.getVariable("result"),
                    execution.getVariable("reason"));
        }
        setResourceOperationStatus(execution);
        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: prepareUpdateResourceOperationStatus ****");
    }

    /**
     * prepare ResourceOperation status
     *
     * @param execution
     * @param operationType
     */
    private void setResourceOperationStatus(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: setResourceOperationStatus ****");
        String serviceId = Objects.toString(execution.getVariable("nsiId"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String nssiId = Objects.toString(execution.getVariable("nssiId"), null);
        String operationType = "ALLOCATE";
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        ResourceOperationStatus resourceOperationStatus = new ResourceOperationStatus();
        resourceOperationStatus.setServiceId(serviceId);
        resourceOperationStatus.setJobId(jobId);
        resourceOperationStatus.setOperationId(jobId);
        resourceOperationStatus.setResourceTemplateUUID(modelUuid);
        resourceOperationStatus.setResourceInstanceID(nssiId);
        resourceOperationStatus.setOperType(operationType);
        resourceOperationStatus.setStatus(Objects.toString(execution.getVariable("status"), null));
        resourceOperationStatus.setProgress(Objects.toString(execution.getVariable("progress"), null));
        resourceOperationStatus
                .setStatusDescription(Objects.toString(execution.getVariable("statusDescription"), null));
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, resourceOperationStatus);
        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: setResourceOperationStatus ****");
    }

    public void prepareFailedOperationStatusUpdate(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreSharedSlice ::: prepareFailedOperationStatusUpdate ****");
        String serviceId = Objects.toString(execution.getVariable("nsiId"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String nssiId = Objects.toString(execution.getVariable("nssiId"), null);
        String operationType = "ALLOCATE";
        // modelUuid
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        logger.debug("serviceId: {}, jobId: {}, nssiId: {}, operationType: {}.", serviceId, jobId, nssiId,
                operationType);
        ResourceOperationStatus resourceOperationStatus = new ResourceOperationStatus();
        resourceOperationStatus.setServiceId(serviceId);
        resourceOperationStatus.setJobId(jobId);
        resourceOperationStatus.setOperationId(jobId);
        resourceOperationStatus.setResourceInstanceID(nssiId);
        resourceOperationStatus.setResourceTemplateUUID(modelUuid);
        resourceOperationStatus.setOperType(operationType);
        resourceOperationStatus.setProgress("0");
        resourceOperationStatus.setStatus("failed");
        resourceOperationStatus.setStatusDescription("Core NSSI Shared Allocate Failed");
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, resourceOperationStatus);
        logger.debug(prefix + " **** Exit DoAllocateCoreSharedSlice ::: prepareFailedOperationStatusUpdate ****");
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    private static List<Relationship> relationships(RelationshipList list) {
        return list == null ? List.of() : list.getRelationship();
    }

    private static <T> T readJson(String value, TypeReference<T> type) {
        try {
            return mapper.readValue(value, type);
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e.getMessage(), e);
        }
    }

    private static String writeJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e.getMessage(), e);
        }
    }

    private static URL toUrl(String value) {
        try {
            return new URL(value);
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    public static final class GetNetworkInstanceAssociatedWithNssiId implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreSharedSlice().getNetworkInstanceAssociatedWithNssiId(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreSharedSlice().preProcessRequest(execution);
        }
    }

    public static final class PrepareSOMacroRequestPayload implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreSharedSlice().prepareSOMacroRequestPayload(execution);
        }
    }

    public static final class SendPutRequestToSOMacro implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreSharedSlice().sendPutRequestToSOMacro(execution);
        }
    }

    public static final class GetSOPUTProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreSharedSlice().getSOPUTProgress(execution);
        }
    }

    public static final class GetServiceVNFAndVFsFromCatalogDB implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreSharedSlice().getServiceVNFAndVFsFromCatalogDB(execution);
        }
    }

    public static final class PrepareUpdateResourceOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreSharedSlice().prepareUpdateResourceOperationStatus(execution);
        }
    }

    public static final class PrepareFailedOperationStatusUpdate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreSharedSlice().prepareFailedOperationStatusUpdate(execution);
        }
    }

    public static final class TimeDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreSharedSlice().timeDelay();
        }
    }
}
