/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020  Telecom Italia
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
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.core.Response;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.aai.domain.yang.v19.CloudRegion;
import org.onap.aai.domain.yang.v19.GenericVnf;
import org.onap.aai.domain.yang.v19.ModelVer;
import org.onap.aai.domain.yang.v19.ServiceInstance;
import org.onap.aai.domain.yang.v19.ServiceSubscription;
import org.onap.aai.domain.yang.v19.SliceProfile;
import org.onap.aai.domain.yang.v19.SliceProfiles;
import org.onap.aai.domain.yang.v19.Tenant;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.Relationships;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.CatalogDbUtils;
import org.onap.so.bpmn.common.scripts.CatalogDbUtilsFactory;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.ExternalAPIUtilFactory;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.onap.so.serviceinstancebeans.CloudConfiguration;
import org.onap.so.serviceinstancebeans.ModelInfo;
import org.onap.so.serviceinstancebeans.ModelType;
import org.onap.so.serviceinstancebeans.RequestDetails;
import org.onap.so.serviceinstancebeans.RequestInfo;
import org.onap.so.serviceinstancebeans.RequestParameters;
import org.onap.so.serviceinstancebeans.Resources;
import org.onap.so.serviceinstancebeans.SubscriberInfo;
import org.onap.so.serviceinstancebeans.VfModules;
import org.onap.so.serviceinstancebeans.OwningEntity;
import org.onap.so.serviceinstancebeans.Project;
import org.onap.so.serviceinstancebeans.Service;
import org.onap.so.serviceinstancebeans.LineOfBusiness;
import org.onap.so.serviceinstancebeans.Vnfs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoCommonCoreNSSI extends AbstractServiceTaskProcessor {

    private static final String PREFIX = "DoCommonCoreNSSI";

    private static final Logger LOGGER = LoggerFactory.getLogger(DoCommonCoreNSSI.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final JsonUtils jsonUtil = new JsonUtils();
    private final ExceptionUtil exceptionUtil = new ExceptionUtil();
    private final RequestDBUtil requestDBUtil = new RequestDBUtil();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start preProcessRequest");

        Map<String, Object> currentNSSI = currentNssi(execution);
        if (currentNSSI == null || currentNSSI.isEmpty()) {
            currentNSSI = new LinkedHashMap<>();
        }

        String nssiId = Objects.toString(execution.getVariable("serviceInstanceID"), null);
        if (isBlank(nssiId)) {
            String msg = "NSSI service instance id is null";
            LOGGER.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        } else {
            currentNSSI.put("nssiId", nssiId);
        }

        String nsiId = Objects.toString(execution.getVariable("nsiId"), null);
        if (isBlank(nsiId)) {
            String msg = "nsiId is null";
            LOGGER.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        } else {
            currentNSSI.put("nsiId", nsiId);
        }

        String sliceProfile = Objects.toString(execution.getVariable("sliceParams"), null);

        LOGGER.debug("sliceProfile=" + sliceProfile);
        currentNSSI.put("sliceProfile", sliceProfile);

        String strList = jsonUtil.getJsonValue(sliceProfile, "snssaiList");

        if (strList != null) {
            List<String> snssaiList = jsonUtil.StringArrayToList(strList);

            String sNssai = snssaiList.get(0);
            currentNSSI.put("S-NSSAI", sNssai);
        }

        LOGGER.debug("S-NSSAI=" + currentNSSI.get("S-NSSAI"));

        String sliceProfileId = jsonUtil.getJsonValue(sliceProfile, "sliceProfileId");
        currentNSSI.put("sliceProfileId", sliceProfileId);

        execution.setVariable("currentNSSI", currentNSSI);

        LOGGER.debug("***** " + getPrefix() + " Exit preProcessRequest");
    }

    /**
     * Queries Network Service Instance in AAI
     *
     * @param execution
     */
    public void getNetworkServiceInstance(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start getNetworkServiceInstance");

        AAIResourcesClient client = getAAIClient();

        Map<String, Object> currentNSSI = currentNssi(execution);

        String nssiId = Objects.toString(currentNSSI.get("nssiId"), null);

        AAIResourceUri nssiUri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(nssiId));
        Optional<ServiceInstance> nssiOpt = client.get(ServiceInstance.class, nssiUri);

        if (nssiOpt.isPresent()) {
            ServiceInstance nssi = nssiOpt.get();
            currentNSSI.put("nssi", nssi);

            ServiceInstance networkServiceInstance = handleNetworkInstance(execution, nssiId, nssiUri, client);
            currentNSSI.put("networkServiceInstance", networkServiceInstance);
        } else {
            String msg = String.format("NSSI %s not found in AAI", nssiId);
            LOGGER.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
        }

        LOGGER.debug(getPrefix() + " Exit getNetworkServiceInstance");
    }

    /**
     * Handles Network Service
     *
     * @param nssiId
     * @param nssiUri
     * @param client
     * @return Network Service Instance
     */
    private ServiceInstance handleNetworkInstance(DelegateExecution execution, String nssiId, AAIResourceUri nssiUri,
            AAIResourcesClient client) {
        LOGGER.debug(getPrefix() + " Start handleNetworkInstance");

        ServiceInstance networkServiceInstance = null;

        Map<String, Object> currentNSSI = currentNssi(execution);

        AAIResultWrapper wrapper = client.get(nssiUri);
        Optional<Relationships> relationships = wrapper.getRelationships();

        if (relationships.isPresent()) {
            for (AAIResourceUri networkServiceInstanceUri : relationships.get()
                    .getRelatedUris(Types.SERVICE_INSTANCE)) {
                Optional<ServiceInstance> networkServiceInstanceOpt =
                        client.get(ServiceInstance.class, networkServiceInstanceUri);
                if (networkServiceInstanceOpt.isPresent()) {
                    networkServiceInstance = networkServiceInstanceOpt.get();

                    if (networkServiceInstance.getServiceRole() == null
                            || "Network Service".equals(networkServiceInstance.getServiceRole())) { // Network Service
                                                                                                    // role
                        currentNSSI.put("networkServiceInstanceUri", networkServiceInstanceUri);
                        break;
                    }
                } else {
                    String msg = String.format("No Network Service Instance found for NSSI %s in AAI", nssiId);
                    LOGGER.error(msg);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
                }
            }

            if (currentNSSI.get("networkServiceInstanceUri") == null) {
                String msg = String.format("Network Service Instance URI is null");
                LOGGER.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
            }
        } else {
            String msg = String.format("No relationship presented for NSSI %s in AAI", nssiId);
            LOGGER.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
        }

        if (networkServiceInstance == null) {
            String msg = String.format("No Network Service Instance found for NSSI %s in AAI", nssiId);
            LOGGER.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
        }

        LOGGER.debug(getPrefix() + " Exit handleNetworkInstance");

        return networkServiceInstance;
    }

    /**
     * Queries constitute VNF from Network Service Instance
     *
     * @param execution
     */
    public void getConstituteVNFFromNetworkServiceInst(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start getConstituteVNFFromNetworkServiceInst");

        Map<String, Object> currentNSSI = currentNssi(execution);

        AAIResourcesClient client = getAAIClient();

        AAIResourceUri networkServiceInstanceUri = (AAIResourceUri) currentNSSI.get("networkServiceInstanceUri");
        AAIResultWrapper wrapper = client.get(networkServiceInstanceUri);
        Optional<Relationships> relationships = wrapper.getRelationships();

        if (relationships.isPresent()) {
            for (AAIResourceUri constituteVnfUri : relationships.get().getRelatedUris(Types.GENERIC_VNF)) {
                currentNSSI.put("constituteVnfUri", constituteVnfUri);
                Optional<GenericVnf> constituteVnfOpt = client.get(GenericVnf.class, constituteVnfUri);
                if (constituteVnfOpt.isPresent()) {
                    GenericVnf constituteVnf = constituteVnfOpt.get();
                    currentNSSI.put("constituteVnf", constituteVnf);
                } else {
                    String msg = String.format("No constitute VNF found for Network Service Instance %s in AAI",
                            ((ServiceInstance) currentNSSI.get("networkServiceInstance")).getServiceInstanceId());
                    LOGGER.error(msg);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
                }

                break; // Should be only one constitute VNF
            }
        } else {
            String msg = String.format("No relationship presented for Network Service Instance %s in AAI",
                    ((ServiceInstance) currentNSSI.get("networkServiceInstance")).getServiceInstanceId());
            LOGGER.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
        }

        LOGGER.debug(getPrefix() + " Exit getConstituteVNFFromNetworkServiceInst");

    }

    /**
     * Invoke PUT Service Instance API
     *
     * @param execution
     */
    public void invokePUTServiceInstance(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start invokePUTServiceInstance");

        Map<String, Object> currentNSSI = currentNssi(execution);

        try {
            String nsmfEndpoint = UrnPropertiesReader.getVariable("mso.infra.endpoint.url", execution); // ???

            ServiceInstance networkServiceInstance = (ServiceInstance) currentNSSI.get("networkServiceInstance");

            GenericVnf constituteVnf = (GenericVnf) currentNSSI.get("constituteVnf");

            String url =
                    String.format(String.valueOf(nsmfEndpoint) + "/serviceInstantiation/v7/serviceInstances/%s/vnfs/%s",
                            networkServiceInstance.getServiceInstanceId(), constituteVnf.getVnfId());

            String authHeader = UrnPropertiesReader.getSoBasicAuthHeader(execution);

            String requestDetails = "";

            String prepareRequestDetailsResponse = prepareRequestDetails(execution);
            LOGGER.debug("invokePUTServiceInstance: prepareRequestDetailsResponse=" + prepareRequestDetailsResponse);

            String errorCode = jsonUtil.getJsonValue(prepareRequestDetailsResponse, "errorCode");
            LOGGER.debug("invokePUTServiceInstance: errorCode=" + errorCode);
            if (errorCode == null || errorCode.isEmpty()) { // No error
                requestDetails = prepareRequestDetailsResponse;
            } else {
                exceptionUtil.buildAndThrowWorkflowException(execution, Integer.parseInt(errorCode),
                        jsonUtil.getJsonValue(prepareRequestDetailsResponse, "errorMessage"));
            }

            String callPUTServiceInstanceResponse = callPUTServiceInstance(url, authHeader, requestDetails);

            String macroOperationId =
                    jsonUtil.getJsonValue(callPUTServiceInstanceResponse, "requestReferences.requestId");
            String requestSelfLink =
                    jsonUtil.getJsonValue(callPUTServiceInstanceResponse, "requestReferences.requestSelfLink");

            execution.setVariable("macroOperationId", macroOperationId);
            execution.setVariable("requestSelfLink", requestSelfLink);
            currentNSSI.put("requestSelfLink", requestSelfLink);

        } catch (Exception any) {
            String msg = "Exception in " + getPrefix() + ".invokePUTServiceInstance. " + any.getCause();
            LOGGER.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        LOGGER.debug(getPrefix() + " Exit invokePUTServiceInstance");
    }

    public String callPUTServiceInstance(String url, String authHeader, String requestDetailsStr) {
        LOGGER.debug(getPrefix() + " Start callPUTServiceInstance");

        String errorCode = "";
        String errorMessage = "";
        String response;

        LOGGER.debug("callPUTServiceInstance: url = " + url);
        LOGGER.debug("callPUTServiceInstance: authHeader = " + authHeader);

        try {
            HttpClient httpClient = getHttpClientFactory().newJsonClient(new URL(url), ONAPComponents.SO);
            httpClient.addAdditionalHeader("Authorization", authHeader);
            httpClient.addAdditionalHeader("Accept", "application/json");

            Response httpResponse = httpClient.put(requestDetailsStr);

            int soResponseCode = httpResponse.getStatus();
            if (soResponseCode >= 200 && soResponseCode < 204 && httpResponse.hasEntity()) {
                response = httpResponse.readEntity(String.class);

                LOGGER.debug("callPUTServiceInstance: response = " + response);
            } else {
                errorCode = "500";
                errorMessage = "Response code is " + soResponseCode;

                response = "{\n" + " \"errorCode\": \"" + String.valueOf(errorCode) + "\",\n" + " \"errorMessage\": \""
                        + String.valueOf(errorMessage) + "\"\n" + "}";
            }
        } catch (Exception any) {
            String msg = "Exception in " + getPrefix() + ".invokePUTServiceInstance. " + any.getCause();
            LOGGER.error(msg);

            response = "{\n" + " \"errorCode\": \"7000\",\n" + " \"errorMessage\": \"" + String.valueOf(msg) + "\"\n"
                    + "}";

        }

        LOGGER.debug(getPrefix() + " Exit callPUTServiceInstance");

        return response;

    }

    /**
     * Prepare model info
     *
     * @param execution
     * @param requestDetails
     * @return ModelInfo
     */
    public ModelInfo prepareModelInfo(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start prepareModelInfo");

        Map<String, Object> currentNSSI = currentNssi(execution);
        ServiceInstance networkServiceInstance = (ServiceInstance) currentNSSI.get("networkServiceInstance");

        ModelInfo modelInfo = new ModelInfo();

        modelInfo.setModelType(ModelType.service);
        modelInfo.setModelInvariantId(networkServiceInstance.getModelInvariantId());

        AAIResourcesClient client = getAAIClient();

        AAIResourceUri modelVerUrl = AAIUriFactory.createResourceUri(
                AAIFluentTypeBuilder.serviceDesignAndCreation().model(networkServiceInstance.getModelInvariantId())
                        .modelVer(networkServiceInstance.getModelVersionId()));
        Optional<ModelVer> modelVerOpt = client.get(ModelVer.class, modelVerUrl);

        if (modelVerOpt.isPresent()) {
            modelInfo.setModelVersionId(modelVerOpt.get().getModelVersionId());
            modelInfo.setModelName(modelVerOpt.get().getModelName());
            modelInfo.setModelVersion(modelVerOpt.get().getModelVersion());
        }

        LOGGER.debug(getPrefix() + " Exit prepareModelInfo");

        return modelInfo;
    }

    /**
     * Prepares subscriber info
     *
     * @param execution
     * @return SubscriberInfo
     */
    public SubscriberInfo prepareSubscriberInfo(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start prepareSubscriberInfo");

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);

        String subscriberName = Objects.toString(execution.getVariable("subscriberName"), null);

        SubscriberInfo subscriberInfo = new SubscriberInfo();
        subscriberInfo.setGlobalSubscriberId(globalSubscriberId);
        subscriberInfo.setSubscriberName(subscriberName);

        LOGGER.debug(getPrefix() + " Exit prepareSubscriberInfo");

        return subscriberInfo;
    }

    /**
     * Prepares Request Info
     *
     * @param execution
     * @return RequestInfo
     */
    public RequestInfo prepareRequestInfo(DelegateExecution execution, ServiceInstance networkServiceInstance) {
        LOGGER.debug(getPrefix() + " Start prepareRequestInfo");

        String productFamilyId = Objects.toString(execution.getVariable("productFamilyId"), null);

        RequestInfo requestInfo = new RequestInfo();

        requestInfo.setInstanceName(networkServiceInstance.getServiceInstanceName());
        requestInfo.setSource("VID");
        requestInfo.setProductFamilyId(productFamilyId);
        requestInfo.setRequestorId("NBI");

        LOGGER.debug(getPrefix() + " Exit prepareRequestInfo");

        return requestInfo;
    }

    /**
     * Prepares Model Info
     *
     * @param networkServiceInstance
     * @param modelInfo
     * @return ModelInfo
     */
    public ModelInfo prepareServiceModelInfo(ServiceInstance networkServiceInstance, ModelInfo modelInfo) {
        LOGGER.debug(getPrefix() + " Start prepareServiceModelInfo");

        ModelInfo serviceModelInfo = new ModelInfo();
        serviceModelInfo.setModelType(ModelType.service);
        serviceModelInfo.setModelInvariantId(networkServiceInstance.getModelInvariantId());

        serviceModelInfo.setModelVersionId(modelInfo.getModelVersionId());
        serviceModelInfo.setModelName(modelInfo.getModelName());
        serviceModelInfo.setModelVersion(modelInfo.getModelVersion());

        LOGGER.debug(getPrefix() + " Exit prepareServiceModelInfo");

        return serviceModelInfo;
    }

    /**
     * Prepares Cloud configuration
     *
     * @param execution
     * @return CloudConfiguration
     */
    public CloudConfiguration prepareCloudConfiguration(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start prepareCloudConfiguration");

        Map<String, Object> currentNSSI = currentNssi(execution);

        CloudConfiguration cloudConfiguration = new CloudConfiguration();

        AAIResourcesClient client = getAAIClient();

        AAIResourceUri constituteVnfUri = (AAIResourceUri) currentNSSI.get("constituteVnfUri");

        AAIResultWrapper wrapper = client.get(constituteVnfUri);
        Optional<Relationships> cloudRegionRelationshipsOps = wrapper.getRelationships();

        if (cloudRegionRelationshipsOps.isPresent()) {
            List<AAIResourceUri> cloudRegionRelatedAAIUris =
                    cloudRegionRelationshipsOps.get().getRelatedUris(Types.CLOUD_REGION);
            if (!(cloudRegionRelatedAAIUris == null || cloudRegionRelatedAAIUris.isEmpty())) {
                AAIResourceUri cloudRegionRelatedAAIUri = cloudRegionRelatedAAIUris.get(0);
                currentNSSI.put("cloudRegionRelatedAAIUri", cloudRegionRelatedAAIUri);

                Optional<CloudRegion> cloudRegionrOpt = client.get(CloudRegion.class, cloudRegionRelatedAAIUris.get(0));
                CloudRegion cloudRegion = null;
                if (cloudRegionrOpt.isPresent()) {
                    cloudRegion = cloudRegionrOpt.get();
                    cloudConfiguration.setLcpCloudRegionId(cloudRegion.getCloudRegionId());

                    if (cloudRegion.getTenants() != null && cloudRegion.getTenants().getTenant() != null) {
                        for (Tenant tenant : cloudRegion.getTenants().getTenant()) {
                            cloudConfiguration.setTenantId(tenant.getTenantId());
                            cloudConfiguration.setTenantName(tenant.getTenantName());
                            break; // only one is required
                        }
                    } else {
                        List<AAIResourceUri> tenantRelatedAAIUris =
                                cloudRegionRelationshipsOps.get().getRelatedUris(Types.TENANT);
                        if (!(tenantRelatedAAIUris == null || tenantRelatedAAIUris.isEmpty())) {
                            Optional<Tenant> tenantOpt = client.get(Tenant.class, tenantRelatedAAIUris.get(0));
                            Tenant tenant = null;
                            if (tenantOpt.isPresent()) {
                                tenant = tenantOpt.get();

                                LOGGER.debug("prepareCloudConfiguration: tenantId=" + tenant.getTenantId());
                                LOGGER.debug("prepareCloudConfiguration: tenantName=" + tenant.getTenantName());

                                cloudConfiguration.setTenantId(tenant.getTenantId());
                                cloudConfiguration.setTenantName(tenant.getTenantName());
                            }
                        }
                    }

                    cloudConfiguration.setCloudOwner(cloudRegion.getCloudOwner());
                }
            }
        }

        LOGGER.debug(getPrefix() + " Exit prepareCloudConfiguration");

        return cloudConfiguration;
    }

    /**
     * Prepares a list of VF Modules
     *
     * @param execution
     * @param constituteVnf
     * @return List<VfModules>
     */
    public List<VfModules> prepareVfModules(DelegateExecution execution, GenericVnf constituteVnf) {
        LOGGER.debug(getPrefix() + " Start prepareVfModules");

        AAIResourcesClient client = getAAIClient();

        Map<String, Object> currentNSSI = currentNssi(execution);

        List<VfModules> vfModuless = new ArrayList<>();

        ServiceInstance networkServiceInstance = (ServiceInstance) currentNSSI.get("networkServiceInstance");

        String networkServiceModelInvariantUuid = networkServiceInstance.getModelInvariantId();

        try {
            CatalogDbUtils catalogDbUtils = getCatalogDbUtilsFactory().create();

            String json = catalogDbUtils.getServiceResourcesByServiceModelInvariantUuidString(execution,
                    networkServiceModelInvariantUuid);
            LOGGER.debug("***** JSON IS: " + json);

            String serviceVnfs = Objects.toString(jsonUtil.getJsonValue(json, "serviceResources.serviceVnfs"), "");

            List<Map<String, Object>> vnfList =
                    MAPPER.readValue(serviceVnfs, new TypeReference<List<Map<String, Object>>>() {});
            LOGGER.debug("vnfList:  " + vnfList);

            Map<String, Object> vnfMap = vnfList.get(0);
            ModelInfo vnfModelInfo = MAPPER.convertValue(vnfMap.get("modelInfo"), ModelInfo.class);
            vnfModelInfo.setModelCustomizationId(vnfModelInfo.getModelCustomizationUuid());
            vnfModelInfo.setModelVersionId(vnfModelInfo.getModelId());
            LOGGER.debug("vnfModelInfo " + vnfModelInfo);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> vfModuleList = (List<Map<String, Object>>) vnfMap.get("vfModules");
            LOGGER.debug("vfModuleList " + vfModuleList);

            List<ModelInfo> vfModelInfoList = new ArrayList<>();

            for (Map<String, Object> vfModule : vfModuleList) {
                ModelInfo vfModelInfo = MAPPER.convertValue(vfModule.get("modelInfo"), ModelInfo.class);
                vfModelInfo.setModelCustomizationId(vfModelInfo.getModelCustomizationUuid());
                vfModelInfo.setModelVersionId(vfModelInfo.getModelId());
                LOGGER.debug("vfModelInfo " + vfModelInfo);
                vfModelInfoList.add(vfModelInfo);
            }

            for (ModelInfo vfModuleModelInfo : vfModelInfoList) {
                VfModules vfModules = new VfModules();
                vfModules.setModelInfo(vfModuleModelInfo);
                vfModules.setInstanceName(vfModuleModelInfo.getModelName());

                List<Map<String, String>> vfModuleInstanceParams = new ArrayList<>();
                vfModules.setInstanceParams(vfModuleInstanceParams);
                vfModuless.add(vfModules);
            }

        } catch (Exception ex) {
            String msg = "Exception in prepareVfModules " + ex.getMessage();
            LOGGER.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        LOGGER.debug(getPrefix() + " Exit prepareVfModules");

        return vfModuless;
    }

    /**
     * prepares VNF Model Info
     *
     * @param execution
     * @param constituteVnf
     * @return ModelInfo
     */
    public ModelInfo prepareVNFModelInfo(DelegateExecution execution, GenericVnf constituteVnf) {
        LOGGER.debug(getPrefix() + " Start prepareVNFModelInfo");

        ModelInfo vnfModelInfo = new ModelInfo();

        AAIResourcesClient client = getAAIClient();

        vnfModelInfo.setModelInvariantUuid(constituteVnf.getModelInvariantId());
        vnfModelInfo.setModelCustomizationId(constituteVnf.getModelCustomizationId());
        vnfModelInfo.setModelInstanceName(constituteVnf.getVnfName());

        AAIResourceUri vnfModelUrl = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.serviceDesignAndCreation()
                .model(constituteVnf.getModelInvariantId()).modelVer(constituteVnf.getModelVersionId()));

        Optional<ModelVer> vnfModelVerOpt = client.get(ModelVer.class, vnfModelUrl);

        if (vnfModelVerOpt.isPresent()) {
            vnfModelInfo.setModelVersionId(vnfModelVerOpt.get().getModelVersionId());
            vnfModelInfo.setModelName(vnfModelVerOpt.get().getModelName());
            vnfModelInfo.setModelVersion(vnfModelVerOpt.get().getModelVersion());
        }

        LOGGER.debug(getPrefix() + " Exit prepareVNFModelInfo");

        return vnfModelInfo;
    }

    public List<Map<String, Object>> prepareInstanceParams(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start prepareInstanceParams");

        Map<String, Object> currentNSSI = currentNssi(execution);

        List<Map<String, Object>> instanceParams = new ArrayList<>();
        Map<String, Object> instanceParamsMap = new HashMap<>();

        Object snssaisList = currentNSSI.get("S-NSSAIs");
        @SuppressWarnings("unchecked")
        List<String> snssais = snssaisList == null ? new ArrayList<>() : new ArrayList<>((List<String>) snssaisList);

        LOGGER.debug("prepareInstanceParams: snssais size = " + snssais.size());

        ServiceInstance nssi = (ServiceInstance) currentNSSI.get("nssi");

        String orchStatus = nssi.getOrchestrationStatus();

        List<Map<String, String>> snssaiList = new ArrayList<>();

        for (String snssai : snssais) {
            LOGGER.debug("prepareInstanceParams: snssai = " + snssai);
            Map<String, String> snssaisMap = new HashMap<>();
            snssaisMap.put("snssai", snssai);
            snssaisMap.put("status", orchStatus);
            snssaiList.add(snssaisMap);
        }

        Map<String, Object> nSsai = new LinkedHashMap<>();
        nSsai.put("sNssai", snssaiList);

        String supportedsNssaiJson = writeJson(nSsai);

        instanceParamsMap.put("k8s-rb-profile-name", "default"); // ???
        instanceParamsMap.put("config-type", "day2"); // ???
        instanceParamsMap.put("supportedsNssai", supportedsNssaiJson);
        instanceParams.add(instanceParamsMap);

        LOGGER.debug(getPrefix() + " Exit prepareInstanceParams");

        return instanceParams;
    }

    /**
     * Prepares Resources
     *
     * @param execution
     * @return Resources
     */
    public Resources prepareResources(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start prepareResources");

        Map<String, Object> currentNSSI = currentNssi(execution);

        Resources resources = new Resources();

        List<Vnfs> vnfs = new ArrayList<>();
        Vnfs vnf = new Vnfs();

        LineOfBusiness lob = new LineOfBusiness();
        lob.setLineOfBusinessName("VNF");
        vnf.setLineOfBusiness(lob);

        GenericVnf constituteVnf = (GenericVnf) currentNSSI.get("constituteVnf");
        vnf.setProductFamilyId(constituteVnf.getServiceId());

        vnf.setCloudConfiguration(prepareCloudConfiguration(execution));

        vnf.setVfModules(prepareVfModules(execution, constituteVnf));

        vnf.setModelInfo(prepareVNFModelInfo(execution, constituteVnf));

        vnf.setInstanceName(constituteVnf.getVnfName());

        @SuppressWarnings("unchecked")
        List<Map<String, String>> instanceParams =
                (List<Map<String, String>>) (List<?>) prepareInstanceParams(execution);
        vnf.setInstanceParams(instanceParams);

        vnfs.add(vnf);
        resources.setVnfs(vnfs);

        LOGGER.debug(getPrefix() + " Exit prepareResources");

        return resources;
    }

    /**
     * Prepare Service
     *
     * @return Service
     */
    public Service prepareService(DelegateExecution execution, ServiceInstance networkServiceInstance,
            ModelInfo modelInfo) {
        LOGGER.debug(getPrefix() + " Start prepareService");

        Service service = new Service();

        service.setModelInfo(prepareServiceModelInfo(networkServiceInstance, modelInfo));

        service.setInstanceName(networkServiceInstance.getServiceInstanceName());

        service.setResources(prepareResources(execution));

        LOGGER.debug(getPrefix() + " Exit prepareService");

        return service;

    }

    /**
     * Prepares request parameters
     *
     * @param execution
     * @return RequestParameters
     */
    public RequestParameters prepareRequestParameters(DelegateExecution execution,
            ServiceInstance networkServiceInstance, ModelInfo modelInfo) {
        LOGGER.debug(getPrefix() + " Start prepareRequestParameters");

        Map<String, Object> currentNSSI = currentNssi(execution);

        RequestParameters requestParameters = new RequestParameters();

        ServiceSubscription serviceSubscription = (ServiceSubscription) currentNSSI.get("serviceSubscription");

        if (serviceSubscription != null) {
            requestParameters.setSubscriptionServiceType(serviceSubscription.getServiceType());
        }

        List<Map<String, Object>> userParams = new ArrayList<>();

        Map<String, Object> userParam = new HashMap<>();
        userParam.put("Homing_Solution", "none");
        userParams.add(userParam);

        Map<String, Object> serviceMap = new HashMap<>();
        serviceMap.put("service", prepareService(execution, networkServiceInstance, modelInfo));
        userParams.add(serviceMap);
        requestParameters.setUserParams(userParams);

        requestParameters.setaLaCarte(false);

        LOGGER.debug(getPrefix() + " Exit prepareRequestParameters");

        return requestParameters;
    }

    /**
     * Prepare Owning Entity
     *
     * @param execution
     * @return OwningEntity
     */
    public OwningEntity prepareOwningEntity(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start prepareOwningEntity");

        Map<String, Object> currentNSSI = currentNssi(execution);

        AAIResourcesClient client = getAAIClient();

        AAIResourceUri networkServiceInstanceUri = (AAIResourceUri) currentNSSI.get("networkServiceInstanceUri");

        OwningEntity owningEntity = new OwningEntity();
        AAIResultWrapper wrapper = client.get(networkServiceInstanceUri);
        Optional<Relationships> owningEntityRelationshipsOps = wrapper.getRelationships();
        if (owningEntityRelationshipsOps.isPresent()) {
            List<AAIResourceUri> owningEntityRelatedAAIUris =
                    owningEntityRelationshipsOps.get().getRelatedUris(Types.OWNING_ENTITY);

            if (!(owningEntityRelatedAAIUris == null || owningEntityRelatedAAIUris.isEmpty())) {
                Optional<org.onap.aai.domain.yang.v19.OwningEntity> owningEntityOpt =
                        client.get(org.onap.aai.domain.yang.v19.OwningEntity.class, owningEntityRelatedAAIUris.get(0)); // Many-To-One
                                                                                                                        // relation
                if (owningEntityOpt.isPresent()) {
                    owningEntity.setOwningEntityId(owningEntityOpt.get().getOwningEntityId());
                    owningEntity.setOwningEntityName(owningEntityOpt.get().getOwningEntityName());

                }
            }
        }

        LOGGER.debug(getPrefix() + " Exit prepareOwningEntity");

        return owningEntity;
    }

    /**
     * Prepares Project
     *
     * @param execution
     * @return Project
     */
    public Project prepareProject(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start prepareProject");

        Map<String, Object> currentNSSI = currentNssi(execution);

        AAIResourcesClient client = getAAIClient();

        Project project = new Project();

        AAIResourceUri cloudRegionRelatedAAIUri = (AAIResourceUri) currentNSSI.get("cloudRegionRelatedAAIUri");

        if (cloudRegionRelatedAAIUri != null) {
            AAIResultWrapper wrapper = client.get(cloudRegionRelatedAAIUri);
            Optional<Relationships> cloudRegionOps = wrapper.getRelationships();
            if (cloudRegionOps.isPresent()) {
                List<AAIResourceUri> projectAAIUris = cloudRegionOps.get().getRelatedUris(Types.PROJECT);
                if (!(projectAAIUris == null || projectAAIUris.isEmpty())) {
                    Optional<org.onap.aai.domain.yang.v19.Project> projectOpt =
                            client.get(org.onap.aai.domain.yang.v19.Project.class, projectAAIUris.get(0));
                    if (projectOpt.isPresent()) {
                        project.setProjectName(projectOpt.get().getProjectName());
                    }
                }
            }
        }

        LOGGER.debug(getPrefix() + " Exit prepareProject");

        return project;
    }

    /**
     * Prepares RequestDetails object
     *
     * @param execution
     * @return
     */
    public String prepareRequestDetails(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start prepareRequestDetails");

        String response;

        RequestDetails requestDetails = new RequestDetails();

        Map<String, Object> currentNSSI = currentNssi(execution);

        ServiceInstance networkServiceInstance = (ServiceInstance) currentNSSI.get("networkServiceInstance");

        try {
            ModelInfo modelInfo = prepareModelInfo(execution);
            requestDetails.setModelInfo(modelInfo);

            requestDetails.setSubscriberInfo(prepareSubscriberInfo(execution));

            requestDetails.setRequestInfo(prepareRequestInfo(execution, networkServiceInstance));

            requestDetails.setRequestParameters(prepareRequestParameters(execution, networkServiceInstance, modelInfo));

            requestDetails.setCloudConfiguration(prepareCloudConfiguration(execution));

            requestDetails.setOwningEntity(prepareOwningEntity(execution));

            requestDetails.setProject(prepareProject(execution));

            Map<String, Object> requestDetailsMap = new LinkedHashMap<>();
            requestDetailsMap.put("requestDetails", requestDetails);

            response = MAPPER.writeValueAsString(requestDetailsMap);
        } catch (Exception any) {
            String msg = "Exception in " + getPrefix() + ".prepareRequestDetails. " + any.getCause();
            LOGGER.error(msg);

            response = "{\n" + " \"errorCode\": \"7000\",\n" + " \"errorMessage\": \"" + String.valueOf(msg) + "\"\n"
                    + "}";

        }

        LOGGER.debug(getPrefix() + " Exit prepareRequestDetails");

        return response;
    }

    public String getAuthHeader(DelegateExecution execution, String basicAuthValue, String msokey) {
        String response = "";
        String errorCode = "";
        String errorMessage = "";

        LOGGER.debug("Obtained BasicAuth username and password for OOF: " + basicAuthValue);
        try {
            response = Objects.toString(utils.getBasicAuth(basicAuthValue, msokey), null);
        } catch (Exception ex) {
            LOGGER.error("Unable to encode username and password string: ", ex);

            errorCode = "401";
            errorMessage = "Internal Error - Unable to encode username and password string";

            response = "{\n" + " \"errorCode\": \"" + String.valueOf(errorCode) + "\",\n" + " \"errorMessage\": \""
                    + String.valueOf(errorMessage) + "\"\n" + "}";
        }

        return response;
    }

    public String encryptBasicAuth(String basicAuth, String msoKey) {
        return Objects.toString(utils.encrypt(basicAuth, msoKey), null);
    }

    /**
     * Retrieves NSSI associated profiles from AAI
     *
     * @param execution
     */
    public void getNSSIAssociatedProfiles(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start getNSSIAssociatedProfiles");

        List<SliceProfile> associatedProfiles = new ArrayList<>();

        AAIResourcesClient client = getAAIClient();

        Map<String, Object> currentNSSI = currentNssi(execution);

        ServiceInstance nssi = (ServiceInstance) currentNSSI.get("nssi");

        String nssiId = Objects.toString(currentNSSI.get("nssiId"), null);

        String givenSliceProfileId = Objects.toString(currentNSSI.get("sliceProfileId"), null);

        AAIResourceUri nssiUri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(nssiId));
        AAIResultWrapper nssiWrapper = client.get(nssiUri);
        Optional<Relationships> nssiRelationships = nssiWrapper.getRelationships();

        if (nssiRelationships.isPresent()) {
            for (AAIResourceUri allottedResourceUri : nssiRelationships.get().getRelatedUris(Types.ALLOTTED_RESOURCE)) {
                AAIResultWrapper arWrapper = client.get(allottedResourceUri);
                Optional<Relationships> arRelationships = arWrapper.getRelationships();

                if (arRelationships.isPresent()) {
                    for (AAIResourceUri sliceProfileInstanceUri : arRelationships.get()
                            .getRelatedUris(Types.SERVICE_INSTANCE)) {
                        Optional<ServiceInstance> sliceProfileInstanceOpt =
                                client.get(ServiceInstance.class, sliceProfileInstanceUri);

                        if (sliceProfileInstanceOpt.isPresent()) {
                            ServiceInstance sliceProfileInstance = sliceProfileInstanceOpt.get();
                            if (sliceProfileInstance.getServiceRole().equals("slice-profile-instance")) { // Service
                                                                                                          // instance as
                                                                                                          // a Slice
                                                                                                          // Profile
                                                                                                          // Instance

                                String globalSubscriberId =
                                        Objects.toString(execution.getVariable("globalSubscriberId"), null);
                                String subscriptionServiceType =
                                        Objects.toString(execution.getVariable("subscriptionServiceType"), null);

                                org.onap.aaiclient.client.generated.fluentbuilders.SliceProfiles sliceProfilesType =
                                        AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                                                .serviceSubscription(subscriptionServiceType)
                                                .serviceInstance(sliceProfileInstance.getServiceInstanceId())
                                                .sliceProfiles();

                                var sliceProfilesUri = AAIUriFactory.createResourceUri(sliceProfilesType);
                                LOGGER.debug("client.exists(sliceProfilesUri = " + client.exists(sliceProfilesUri));
                                if (!client.exists(sliceProfilesUri)) {
                                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                                            "Slice Profiles URI doesn't exist");
                                }

                                AAIResultWrapper sliceProfilesWrapper = client.get(sliceProfilesUri);
                                Optional<SliceProfiles> sliceProfilesOpt =
                                        sliceProfilesWrapper.asBean(SliceProfiles.class);
                                if (sliceProfilesOpt.isPresent()) {
                                    SliceProfiles sliceProfiles = sliceProfilesOpt.get();

                                    LOGGER.debug("getNSSIAssociatedProfiles: sliceProfiles.getSliceProfile().size() = "
                                            + sliceProfiles.getSliceProfile().size());
                                    LOGGER.debug(
                                            "getNSSIAssociatedProfiles: givenSliceProfileId = " + givenSliceProfileId);
                                    for (SliceProfile sliceProfile : sliceProfiles.getSliceProfile()) {
                                        LOGGER.debug("getNSSIAssociatedProfiles: sliceProfile.getProfileId() = "
                                                + sliceProfile.getProfileId());
                                        if (Objects.equals(sliceProfile.getProfileId(), givenSliceProfileId)) { // Slice profile
                                                                                                       // id equals to
                                                                                                       // received slice
                                                                                                       // profile id
                                            currentNSSI.put("sliceProfileInstanceUri", sliceProfileInstanceUri);
                                        }

                                    }

                                    associatedProfiles.addAll(sliceProfiles.getSliceProfile()); // Adds all slice
                                                                                                // profiles
                                }

                            }
                        } else {
                            exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                                    "No Slice Profile Instance found");
                        }
                    }
                } else {
                    exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                            "No relationships found for Allotted Resource");
                }

            }
        } else {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                    "No relationships  found for nssi id = " + nssiId);
        }

        checkAssociatedProfiles(execution, associatedProfiles, nssi);

        currentNSSI.put("associatedProfiles", associatedProfiles);

        LOGGER.debug(getPrefix() + " Exit getNSSIAssociatedProfiles");
    }

    public void checkAssociatedProfiles(DelegateExecution execution, List<SliceProfile> associatedProfiles,
            ServiceInstance nssi) {}

    /**
     * Removes Slice Profile association with NSSI
     *
     * @param execution
     */
    public void removeSPAssociationWithNSSI(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start removeSPAssociationWithNSSI");

        AAIResourcesClient client = getAAIClient();

        Map<String, Object> currentNSSI = currentNssi(execution);

        String nssiId = Objects.toString(currentNSSI.get("nssiId"), null);
        AAIResourceUri nssiUri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(nssiId));

        String isTerminateNSSIVar = Objects.toString(execution.getVariable("isTerminateNSSI"), null);

        boolean isTerminateNSSI = Boolean.parseBoolean(isTerminateNSSIVar);

        AAIResourceUri sliceProfileInstanceUri = null;
        if (!isTerminateNSSI) { // In case of NSSI non-termination associated Slice Profile Instance should be presented
            Object spURI = currentNSSI.get("sliceProfileInstanceUri");
            if (spURI != null) {
                sliceProfileInstanceUri = (AAIResourceUri) spURI;
            } else {
                String msg = "Slice Profile association with NSSI was already removed";
                LOGGER.info(msg);
            }
        }

        if (sliceProfileInstanceUri != null) { // NSSI should not be terminated
            try {
                client.disconnect(nssiUri, sliceProfileInstanceUri);
            } catch (Exception e) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 25000,
                        "Exception occured while Slice Profile Instance association with NSSI dosconnect call: "
                                + e.getMessage());
            }
        }

        LOGGER.debug(getPrefix() + " Exit removeSPAssociationWithNSSI");
    }

    /**
     * Deletes Slice Profile Instance
     *
     * @param execution
     */
    public void deleteSliceProfileInstance(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start deleteSliceProfileInstance");

        AAIResourcesClient client = getAAIClient();

        Map<String, Object> currentNSSI = currentNssi(execution);

        String isTerminateNSSIVar = Objects.toString(execution.getVariable("isTerminateNSSI"), null);

        boolean isTerminateNSSI = Boolean.parseBoolean(isTerminateNSSIVar);

        AAIResourceUri sliceProfileInstanceUri = null;
        if (!isTerminateNSSI) { // In case of NSSI non-termination associated Slice Profile Instance should be presented
            Object spURI = currentNSSI.get("sliceProfileInstanceUri");
            if (spURI != null) {
                sliceProfileInstanceUri = (AAIResourceUri) spURI;
            } else {
                String msg = "Slice Profile instance was already deleted";
                LOGGER.info(msg);
            }
        }

        if (sliceProfileInstanceUri != null) {
            try {
                client.delete(sliceProfileInstanceUri);
            } catch (Exception e) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 25000,
                        "Exception occured while Slice Profile Instance delete call: " + e.getMessage());
            }
        }

        LOGGER.debug(getPrefix() + " Exit deleteSliceProfileInstance");
    }

    /**
     * Prepares update resource operation status
     *
     * @param execution
     */
    public void prepareUpdateResourceOperationStatus(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start updateServiceOperationStatus");

        Map<String, Object> currentNSSI = currentNssi(execution);

        String isTimeOutVar = Objects.toString(execution.getVariable("isTimeOut"), null);
        if (!isBlank(isTimeOutVar) && isTimeOutVar.equals("YES")) {
            LOGGER.error("TIMEOUT - SO PUT Failure");
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "SO PUT Failure");
        } else {
            execution.setVariable("progress", "100");
            execution.setVariable("status", "finished");
            execution.setVariable("operationContent", getAction() + " Core NSSI successful.");
        }

        setResourceOperationStatus(execution, "finished", "100", "Core NSSI " + getAction() + " successful");

        LOGGER.debug(getPrefix() + " Exit updateServiceOperationStatus");
    }

    /**
     * Prepares ResourceOperation status
     *
     * @param execution
     * @param operationType
     */
    public void setResourceOperationStatus(DelegateExecution execution, String status, String progress,
            String statusDesc) {
        LOGGER.debug(getPrefix() + " Start setResourceOperationStatus");

        Map<String, Object> currentNSSI = currentNssi(execution);

        String serviceId = Objects.toString(currentNSSI.get("nsiId"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String operationType = Objects.toString(execution.getVariable("operationType"), null);
        String resourceInstanceId = Objects.toString(currentNSSI.get("nssiId"), null);

        ServiceInstance nssi = (ServiceInstance) currentNSSI.get("nssi");
        String modelUuid = nssi.getModelVersionId();

        ResourceOperationStatus resourceOperationStatus = new ResourceOperationStatus();
        resourceOperationStatus.setServiceId(serviceId);
        resourceOperationStatus.setOperationId(jobId);
        resourceOperationStatus.setResourceTemplateUUID(modelUuid);
        resourceOperationStatus.setOperType(operationType);
        resourceOperationStatus.setResourceInstanceID(resourceInstanceId);
        resourceOperationStatus.setStatus(status);
        resourceOperationStatus.setProgress(progress);
        resourceOperationStatus.setStatusDescription(statusDesc);
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, resourceOperationStatus);

        LOGGER.debug(getPrefix() + " Exit setResourceOperationStatus");
    }

    /**
     * Prepares failed operation status update
     *
     * @param execution
     */
    public void prepareFailedOperationStatusUpdate(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start prepareFailedOperationStatusUpdate");

        setResourceOperationStatus(execution, "failed", "0", "Core NSSI " + getAction() + " Failed");

        LOGGER.debug(getPrefix() + " Exit prepareFailedOperationStatusUpdate");
    }

    /**
     * Gets progress status of ServiceInstance PUT operation
     *
     * @param execution
     */
    public void getPUTServiceInstanceProgress(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start getPUTServiceInstanceProgress");

        Map<String, Object> currentNSSI = currentNssi(execution);

        String url = Objects.toString(currentNSSI.get("requestSelfLink"), null);

        String basicAuthValue = UrnPropertiesReader.getSoBasicAuthHeader(execution);

        getProgress(execution, url, basicAuthValue, "putStatus");

        LOGGER.debug(getPrefix() + " Exit getPUTServiceInstanceProgress");
    }

    public void getProgress(DelegateExecution execution, String url, String authHeader, String statusVariableName) {
        LOGGER.debug(getPrefix() + " Start getProgress");

        LOGGER.debug("getProgress: url = " + url);
        LOGGER.debug("getProgress: authHeader = " + authHeader);

        String msg = "";
        try {

            HttpClient httpClient = getHttpClientFactory().newJsonClient(new URL(url), ONAPComponents.SO);
            httpClient.addAdditionalHeader("Authorization", authHeader);
            httpClient.addAdditionalHeader("Accept", "application/json");

            Response response = httpClient.get();
            int responseCode = response.getStatus();
            LOGGER.debug("Get ServiceOrder response code is: " + responseCode);

            String soResponse = "";
            if (response.hasEntity()) {
                soResponse = response.readEntity(String.class);
                LOGGER.debug("Create response body is: " + soResponse);
            }

            if (responseCode >= 200 && responseCode < 204) {
                LOGGER.debug("Get Create ServiceOrder Received a Good Response");
                String requestState = jsonUtil.getJsonValue(soResponse, "request.requestStatus.requestState");

                if ("ACKNOWLEDGED".equalsIgnoreCase(requestState)) {
                    execution.setVariable(statusVariableName, "processing");
                } else if ("IN_PROGRESS".equalsIgnoreCase(requestState)) {
                    execution.setVariable(statusVariableName, "processing");
                } else if ("COMPLETE".equalsIgnoreCase(requestState)) {
                    execution.setVariable(statusVariableName, "completed");
                } else if ("FAILED".equalsIgnoreCase(requestState)) {
                    msg = "ServiceOrder failed";
                    exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
                } else if ("REJECTED".equalsIgnoreCase(requestState)) {
                    prepareFailedOperationStatusUpdate(execution);
                } else {
                    msg = "ServiceOrder failed";
                    exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
                }
            } else {
                msg = "Get ServiceOrder Received a Bad Response Code. Response Code is: " + responseCode;
                prepareFailedOperationStatusUpdate(execution);
            }

        } catch (Exception e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, e.getMessage());
        }

        LOGGER.debug(getPrefix() + " Exit getProgress");
    }

    /**
     * Delays 5 sec
     *
     * @param execution
     */
    public void timeDelay(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start timeDelay");

        try {
            LOGGER.debug(getPrefix() + " timeDelay going to sleep for 5 sec");

            Thread.sleep(5000);

            LOGGER.debug(getPrefix() + " ::: timeDelay wakeup after 5 sec");
        } catch (InterruptedException e) {
            LOGGER.error(getPrefix() + " ::: timeDelay exception" + e);
        }

        LOGGER.debug(getPrefix() + " Exit timeDelay");
    }

    public void postProcessRequest(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start postProcessRequest");

        execution.removeVariable("currentNSSI");

        LOGGER.debug("***** " + getPrefix() + " Exit postProcessRequest");
    }

    /**
     * Returns AAI client
     *
     * @return AAI client
     */
    @Override
    public AAIResourcesClient getAAIClient() {
        return new AAIResourcesClient();
    }

    public ExternalAPIUtilFactory getExternalAPIUtilFactory() {
        return new ExternalAPIUtilFactory();
    }

    /**
     * Returns Catalog DB Util Factory
     *
     * @return ew CatalogDbUtilsFactory()
     */
    public CatalogDbUtilsFactory getCatalogDbUtilsFactory() {
        return new CatalogDbUtilsFactory();
    }

    private String getPrefix() {
        return PREFIX;
    }

    public String getAction() {
        return "";
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> currentNssi(DelegateExecution execution) {
        return (Map<String, Object>) execution.getVariable("currentNSSI");
    }

    private static String writeJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e.getMessage(), e);
        }
    }
}
