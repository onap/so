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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import jakarta.ws.rs.core.Response;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.CatalogDbUtils;
import org.onap.so.bpmn.common.scripts.CatalogDbUtilsFactory;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.ExternalAPIUtil;
import org.onap.so.bpmn.common.scripts.ExternalAPIUtilFactory;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.onap.aai.domain.yang.NetworkRoute;
import org.onap.aai.domain.yang.v19.ServiceInstance;
import org.onap.aai.domain.yang.v20.Relationship;
import org.onap.aaiclient.client.aai.entities.AAIEdgeLabel;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public class DoAllocateCoreNonSharedSlice extends AbstractServiceTaskProcessor {
    private String prefix = "DACNSNSSI_";
    private static final Logger logger = LoggerFactory.getLogger(DoAllocateCoreNonSharedSlice.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private CatalogDbUtils catalogDbUtils = new CatalogDbUtilsFactory().create();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + "**** Enter DoAllocateCoreNonSharedSlice:::  preProcessRequest ****");
        String nssiServiceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
        logger.debug("nssiServiceInstanceId:  " + nssiServiceInstanceId);
        execution.setVariable("nssiServiceInstanceId", nssiServiceInstanceId);
        // Set orchestration-status as created
        execution.setVariable("orchestrationStatus", "created");
        // networkServiceName
        String networkServiceName = Objects.toString(jsonUtil.getJsonValue(
                Objects.toString(execution.getVariable("networkServiceModelInfo"), null), "modelInfo.modelName"), "");
        execution.setVariable("networkServiceName", networkServiceName.replaceAll(" Service Proxy", ""));
        // networkServiceModelUuid
        logger.debug("networkServiceName:  " + networkServiceName);
        String networkServiceModelUuid = Objects.toString(jsonUtil.getJsonValue(
                Objects.toString(execution.getVariable("networkServiceModelInfo"), null), "sourceModelUuid"), "");
        execution.setVariable("networkServiceModelUuid", networkServiceModelUuid);
        String sliceParams = Objects.toString(execution.getVariable("sliceParams"), null);
        logger.debug("sliceParams " + sliceParams);
        String bhEndPoints = jsonUtil.getJsonValue(sliceParams, "endPoint");
        if (bhEndPoints.isEmpty()) {
            logger.debug("End point info is empty");
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "End point info is empty");
        } else {
            execution.setVariable("bh_endpoint", bhEndPoints);
        }
        logger.debug(prefix + " **** Exit DoAllocateCoreNonSharedSlice:::  preProcessRequest ****");
    }

    public void createNSSIinAAI(DelegateExecution execution) {
        logger.debug(prefix + " ****  Enter DoAllocateCoreNonSharedSlice ::: Enter createNSSIinAAI ****");
        String msg = "";
        String serviceInstanceId = Objects.toString(execution.getVariable("nssiServiceInstanceId"), null);
        logger.debug("ServiceInstanceId: " + serviceInstanceId);
        try {
            String serviceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
            String oStatus = Objects.toString(execution.getVariable("orchestrationStatus"), null);
            String environmentContext = Objects.toString(execution.getVariable("networkType"), null);
            String workloadContext = "CN";
            String modelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
            String nssiServiceType = Objects.toString(execution.getVariable("sst"), null);
            // set shared or non shared value from sliceProfile object in request
            String additionalParams = Objects.toString(execution.getVariable("sliceParams"), null);
            // Get resourceSharingLevel from sliceProfile
            String serviceFunction = jsonUtil.getJsonValue(additionalParams, "sliceProfile.resourceSharingLevel");
            String serviceInstanceName = Objects.toString(execution.getVariable("servicename"), null);
            ServiceInstance si = new ServiceInstance();
            si.setServiceInstanceId(serviceInstanceId);
            si.setServiceInstanceName(serviceInstanceName);
            si.setServiceType(nssiServiceType);
            si.setServiceRole("nssi");
            si.setOrchestrationStatus(oStatus);
            si.setModelInvariantId(modelInvariantUuid);
            si.setModelVersionId(Objects.toString(execution.getVariable("modelUuid"), null));
            si.setEnvironmentContext(environmentContext);
            si.setWorkloadContext(workloadContext);
            si.setServiceFunction(serviceFunction);
            logger.debug("AAI service Instance Request Payload : " + si.toString());
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(Objects.toString(execution.getVariable("globalSubscriberId"), null))
                    .serviceSubscription(serviceType).serviceInstance(serviceInstanceId));
            getAAIClient().create(uri, si);

            execution.setVariable("nssiServiceInstance", si);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in create AAI Instance" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        getVnfInstanceName(execution);
        logger.debug(prefix + " Exit DoAllocateCoreNonSharedSlice ::: Enter createNSSIinAAI ****");
    }

    public void prepareServiceOrderRequest(DelegateExecution execution) throws IOException {
        logger.debug("**** Enter DoAllocateCoreNonSharedSlice :::  prepareServiceOrderRequest ****");
        // extAPI path hardcoded for testing purposes, will be updated in next patch
        String extAPIPath = "https://nbi.onap:8443/nbi/api/v4" + "/serviceOrder";
        execution.setVariable("ExternalAPIURL", extAPIPath);
        Map<String, Object> serviceOrder = new LinkedHashMap<>();
        // ExternalId
        serviceOrder.put("externalId", "ONAP001");
        // Requested Start Date
        String requestedStartDate = utils.generateCurrentTimeInUtc();
        String requestedCompletionDate = utils.generateCurrentTimeInUtc();
        serviceOrder.put("requestedStartDate", requestedStartDate);
        serviceOrder.put("requestedCompletionDate", requestedCompletionDate);
        // RelatedParty Fields
        String relatedPartyId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String relatedPartyRole = "ONAPcustomer";
        Map<String, String> relatedParty = new LinkedHashMap<>();
        relatedParty.put("id", relatedPartyId);
        relatedParty.put("role", relatedPartyRole);
        List<Map<String, String>> relatedPartyList = new ArrayList<>();
        relatedPartyList.add(relatedParty);
        serviceOrder.put("relatedParty", relatedPartyList);
        Map<String, Object> orderItem = new LinkedHashMap<>();
        // orderItem id
        String orderItemId = "1";
        orderItem.put("id", orderItemId);
        // order item action will always be add as we are triggering request for instantiation
        String orderItemAction = "add";
        orderItem.put("action", orderItemAction);
        // service Details
        Map<String, Object> service = new LinkedHashMap<>();
        // ServiceName
        String serviceName =
                "ns_" + execution.getVariable("networkServiceName") + "_" + execution.getVariable("serviceInstanceId");
        service.put("name", serviceName);
        // Service Type
        service.put("serviceType", execution.getVariable("subscriptionServiceType"));
        // Service State
        service.put("serviceState", "active");
        Map<String, String> serviceSpecification = new LinkedHashMap<>();
        serviceSpecification.put("id", Objects.toString(execution.getVariable("networkServiceModelUuid"), null));
        service.put("serviceSpecification", serviceSpecification);
        // serviceCharacteristic List
        List serviceCharacteristicList = new ArrayList<>();
        Map<String, Object> serviceCharacteristic =
                objectMapper.readValue(Objects.toString(execution.getVariable("sliceProfile"), null),
                        new TypeReference<Map<String, Object>>() {});
        List<Map<String, Object>> serviceCharacteristicListMap =
                retrieveServiceCharacteristicsAsKeyValue(execution, serviceCharacteristic);
        logger.debug("serviceCharacteristicListMap  " + serviceCharacteristicListMap);
        service.put("serviceCharacteristic", serviceCharacteristicListMap);
        orderItem.put("service", service);
        List<Map<String, Object>> orderItemList = new ArrayList<>();
        orderItemList.add(orderItem);
        serviceOrder.put("orderItem", orderItemList);
        String jsonServiceOrder = objectMapper.writeValueAsString(serviceOrder);
        logger.debug("******* ServiceOrder :: " + jsonServiceOrder);
        execution.setVariable("serviceOrderRequest", jsonServiceOrder);
        logger.debug(prefix + " **** Exit DoAllocateCoreNonSharedSlice ::: prepareServiceOrderRequest****");
    }

    private void getVnfInstanceName(DelegateExecution execution) {
        // Get NetworkService modelInvariantUuid
        String networkServiceModelUuid = Objects.toString(execution.getVariable("networkServiceModelUuid"), null);
        String json = Objects.toString(
                catalogDbUtils.getServiceResourcesByServiceModelUuid(execution, networkServiceModelUuid, "v2"), null);
        logger.debug("json returned: " + json);
        logger.debug(("Service Vnfs JSON: " + jsonUtil.getJsonValue(json, "serviceResources.serviceVnfs")));
        List<String> serviceVnfs =
                jsonUtil.StringArrayToList(jsonUtil.getJsonValue(json, "serviceResources.serviceVnfs"));
        String networkServiceVnfJson = serviceVnfs.get(0);
        String vnfInstanceName =
                jsonUtil.getJsonValue(networkServiceVnfJson, "modelInfo.modelInstanceName").replace(" ", "");
        execution.setVariable("vnfInstanceName", vnfInstanceName);
    }

    private List<Map<String, Object>> retrieveServiceCharacteristicsAsKeyValue(DelegateExecution execution,
            Map<String, Object> serviceCharacteristics) {
        logger.debug(
                prefix + " **** Enter DoAllocateCoreNonSharedSlice ::: retrieveServiceCharacteristicsAsKeyValue ****");
        List<Map<String, Object>> serviceCharacteristicsList = new ArrayList<>();
        String vnfInstanceName = Objects.toString(execution.getVariable("vnfInstanceName"), null);
        Map<String, Object> serviceCharacteristicsObject = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : serviceCharacteristics.entrySet()) {
            Map<String, Object> serviceCharacteristicValueObject = new LinkedHashMap<>();

            // For G Release we are sending single value from snssaiList
            if (entry.getKey().equals("snssaiList")) {
                List<?> sNssaiValue = (List<?>) entry.getValue();
                serviceCharacteristicsObject.put("name", vnfInstanceName + "_snssai");
                serviceCharacteristicValueObject.put("serviceCharacteristicValue", sNssaiValue.get(0));
                serviceCharacteristicsObject.put("value", serviceCharacteristicValueObject);
            }
        }
        serviceCharacteristicsList.add(serviceCharacteristicsObject);
        logger.debug(
                prefix + " **** Exit DoAllocateCoreNonSharedSlice ::: retrieveServiceCharacteristicsAsKeyValue ****");
        return serviceCharacteristicsList;
    }

    public void postNBIServiceOrder(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreNonSharedSlice ::: postNBIServiceOrder ****");
        String msg = "";
        try {
            String extAPIPath = Objects.toString(execution.getVariable("ExternalAPIURL"), null);
            String payload = Objects.toString(execution.getVariable("serviceOrderRequest"), null);
            logger.debug("externalAPIURL is: " + extAPIPath);
            logger.debug("ServiceOrder payload is: " + payload);
            ExternalAPIUtil externalAPIUtil = new ExternalAPIUtilFactory().create();
            execution.setVariable("ServiceOrderId", "");
            Response response = externalAPIUtil.executeExternalAPIPostCall(execution, extAPIPath, payload);
            int responseCode = response.getStatus();
            execution.setVariable("PostServiceOrderResponseCode", responseCode);
            logger.debug("Post ServiceOrder response code is: " + responseCode);
            String extApiResponse = response.readEntity(String.class);
            JSONObject responseObj = new JSONObject(extApiResponse);
            execution.setVariable("PostServiceOrderResponse", extApiResponse);
            logger.debug("ServiceOrder response body is: " + extApiResponse);
            // Process Response
            if (responseCode == 200 || responseCode == 201 || responseCode == 202)
            // 200 OK 201 CREATED 202 ACCEPTED
            {
                logger.debug("Post ServiceOrder Received a Good Response");
                String serviceOrderId = Objects.toString(responseObj.get("id"), null);
                execution.setVariable("ServiceOrderId", serviceOrderId);
                logger.info("Post ServiceOrderid is: " + serviceOrderId);
            } else {
                exceptionUtil.buildAndThrowWorkflowException(execution, responseCode,
                        "Post ServiceOrder Received a bad response from extAPI serviceOrder API");
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in ServiceOrder ExtAPI" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug("**** Exit DoAllocateCoreNonSharedSlice ::: postNBIServiceOrder ****");
    }

    public void getNBIServiceOrderProgress(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreNonSharedSlice ::: getNBIServiceOrderProgress ****");
        String msg = "";
        try {
            String extAPIPath = Objects.toString(execution.getVariable("ExternalAPIURL"), null);
            extAPIPath += "/" + execution.getVariable("ServiceOrderId");
            logger.debug("getNBIServiceOrderProgress externalAPIURL is: " + extAPIPath);
            ExternalAPIUtil externalAPIUtil = new ExternalAPIUtilFactory().create();
            Response response = externalAPIUtil.executeExternalAPIGetCall(execution, extAPIPath);
            int responseCode = response.getStatus();
            execution.setVariable("GetServiceOrderResponseCode", responseCode);
            logger.debug("Get ServiceOrder response code is: " + responseCode);
            String extApiResponse = response.readEntity(String.class);
            JSONObject responseObj = new JSONObject(extApiResponse);
            execution.setVariable("GetServiceOrderResponse", extApiResponse);
            logger.debug("Create response body is: " + extApiResponse);
            // Process Response //200 OK 201 CREATED 202 ACCEPTED
            if (responseCode == 200 || responseCode == 201 || responseCode == 202) {
                logger.debug("Get Create ServiceOrder Received a Good Response");
                String orderState = Objects.toString(responseObj.get("state"), null);
                if ("REJECTED".equalsIgnoreCase(orderState)) {
                    prepareFailedOperationStatusUpdate(execution);
                    return;
                }
                JSONArray items = responseObj.getJSONArray("orderItem");
                JSONObject item = items.getJSONObject(0);
                JSONObject service = item.getJSONObject("service");
                String networkServiceId = Objects.toString(service.get("id"), null);

                execution.setVariable("networkServiceId", networkServiceId);
                String serviceOrderState = Objects.toString(item.get("state"), null);
                execution.setVariable("ServiceOrderState", serviceOrderState);
                // Get serviceOrder State and process progress
                if ("ACKNOWLEDGED".equalsIgnoreCase(serviceOrderState)
                        || "INPROGRESS".equalsIgnoreCase(serviceOrderState)) {
                    execution.setVariable("status", "processing");
                } else if ("COMPLETED".equalsIgnoreCase(serviceOrderState)) {
                    execution.setVariable("status", "completed");
                } else if ("FAILED".equalsIgnoreCase(serviceOrderState)) {
                    msg = "ServiceOrder failed";
                    exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
                } else {
                    msg = "ServiceOrder failed";
                    exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
                }
                logger.debug("NBI serviceOrder state: " + serviceOrderState);
            } else {
                msg = "Get ServiceOrder Received a Bad Response Code. Response Code is: " + responseCode;
                prepareFailedOperationStatusUpdate(execution);
            }

        } catch (Exception e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, e.getMessage());
        }
        logger.debug(prefix + " **** Exit DoAllocateCoreNonSharedSlice ::: getNBIServiceOrderProgress ****");
    }

    public void timeDelay(DelegateExecution execution) {
        try {
            logger.debug(prefix + " **** DoAllocateCoreNonSharedSlice ::: timeDelay going to sleep for 5 sec");
            Thread.sleep(5000);
            logger.debug("**** DoAllocateCoreNonSharedSlice ::: timeDelay wakeup after 5 sec");
        } catch (InterruptedException e) {
            logger.error(prefix + " **** DoAllocateCoreNonSharedSlice ::: timeDelay exception" + e);
        }
    }

    public void updateRelationship(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreNonSharedSlice ::: updateRelationship ****");
        String networkServiceInstanceId = Objects.toString(execution.getVariable("networkServiceId"), null);
        String nssiId = Objects.toString(execution.getVariable("nssiServiceInstanceId"), null);
        String globalCustId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String serviceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
        logger.debug("networkServiceInstanceId: {},  nssiId: {}, globalCustId: {}, serviceType: {}",
                networkServiceInstanceId, nssiId, globalCustId, serviceType);
        try {
            // Update NSSI orchestration status nssiServiceInstance
            ServiceInstance si = (ServiceInstance) execution.getVariable("nssiServiceInstance");
            logger.debug("nssiServiceInstance " + si);
            si.setOrchestrationStatus("deactivated");
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalCustId)
                    .serviceSubscription(serviceType).serviceInstance(nssiId));
            logger.debug("uri to call:  " + uri);

            try {
                getAAIClient().update(uri, si);
            } catch (Exception e) {
                logger.info("Update OrchestrationStatus in AAI failed");
                String msg = "Update OrchestrationStatus in AAI failed, " + e;
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }
            // URI for NSSI
            AAIResourceUri nssiUri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(nssiId));
            logger.debug("nssiUri to update RelationShip :  " + nssiUri);
            // URI for Network Service Instance
            AAIResourceUri networkServiceInstanceUri =
                    AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(networkServiceInstanceId));
            logger.debug("networkServiceInstanceUri to update RelationShip :  " + networkServiceInstanceUri);
            // Update Relationship in AAI
            getAAIClient().connect(nssiUri, networkServiceInstanceUri, AAIEdgeLabel.COMPOSED_OF);
            // end point update
            createEndPointsInAai(execution);
            execution.setVariable("progress", "100");
            execution.setVariable("status", "finished");
            execution.setVariable("statusDescription", "DoAllocateCoreNonSharedNSSI success");
            setResourceOperationStatus(execution);
        } catch (Exception ex) {
            String msg = "Exception while creating relationship " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + " **** Exit DoAllocateCoreNonSharedSlice ::: updateRelationship ****");
    }

    /**
     * creates EndPoints in AAI
     *
     * @param execution
     */
    private void createEndPointsInAai(DelegateExecution execution) {
        String type = "endpoint";
        String function = "core_EP";
        int prefixLength = 24;
        String addressFamily = "ipv4";
        // BH end point update
        String bh_endpoint = Objects.toString(execution.getVariable("bh_endpoint"), null);
        String bh_routeId = UUID.randomUUID().toString();
        execution.setVariable("coreEp_ID_bh", bh_routeId);
        String role = "CN";
        String cnIpAddress = jsonUtil.getJsonValue(bh_endpoint, "ipAddress");
        String LogicalLinkId = jsonUtil.getJsonValue(bh_endpoint, "logicInterfaceId");
        String nextHopInfo = jsonUtil.getJsonValue(bh_endpoint, "nextHopInfo");
        NetworkRoute bh_ep = new NetworkRoute();
        logger.debug(
                "bh_endpoint: {}, bh_routeId: {}, cnIpAddress: {}, role: {}, LogicalLinkId: {}, nextHopInfo: {}, bh_ep: {}",
                bh_endpoint, bh_routeId, cnIpAddress, role, LogicalLinkId, nextHopInfo, bh_ep);
        bh_ep.setRouteId(bh_routeId);
        bh_ep.setFunction(function);
        bh_ep.setRole(role);
        bh_ep.setType(type);
        bh_ep.setIpAddress(cnIpAddress);
        bh_ep.setLogicalInterfaceId(LogicalLinkId);
        bh_ep.setNextHop(nextHopInfo);
        bh_ep.setPrefixLength(prefixLength);
        bh_ep.setAddressFamily(addressFamily);
        try {
            AAIResourcesClient client = new AAIResourcesClient();
            logger.debug("creating bh endpoint . ID : " + bh_routeId + " node details : " + bh_ep.toString());
            AAIResourceUri networkRouteUri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkRoute(bh_routeId));
            client.create(networkRouteUri, bh_ep);
            // relationship b/w bh_ep and Core NSSI
            String coreNssi = Objects.toString(execution.getVariable("nssiServiceInstanceId"), null);
            String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
            String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
            Relationship relationship = new Relationship();
            String relatedLink = "aai/v21/network/network-routes/network-route/" + bh_routeId;
            relationship.setRelatedLink(relatedLink);
            relationship.setRelatedTo("network-route");
            relationship.setRelationshipLabel("org.onap.relationships.inventory.ComposedOf");
            logger.debug("networkRouteUri: {}, relationship: {}", networkRouteUri, relationship);
            try {
                AAIResourceUri uri = AAIUriFactory
                        .createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                                .serviceSubscription(subscriptionServiceType).serviceInstance(coreNssi))
                        .relationshipAPI();
                logger.debug("uri: " + uri);
                client.create(uri, relationship);
            } catch (BpmnError e) {
                throw e;
            } catch (Exception ex) {
                String msg = "Exception in createRelationShipInAAI. " + ex.getMessage();
                logger.debug(msg + ": " + ex);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in createEndPointsInAai " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    private void setResourceOperationStatus(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreNonSharedSlice ::: setResourceOperationStatus ****");
        String serviceId = Objects.toString(execution.getVariable("nsiId"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String nssiId = Objects.toString(execution.getVariable("nssiServiceInstanceId"), null);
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
        logger.debug(prefix + " **** Exit DoAllocateCoreNonSharedSlice ::: setResourceOperationStatus ****");
    }

    public void prepareFailedOperationStatusUpdate(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreNonSharedSlice ::: prepareFailedOperationStatusUpdate ****");
        String serviceId = Objects.toString(execution.getVariable("nsiId"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String nssiId = Objects.toString(execution.getVariable("nssiServiceInstanceId"), null);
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
        resourceOperationStatus.setStatusDescription("Core NSSI Allocate Failed");
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, resourceOperationStatus);
        logger.debug(prefix + " **** Exit DoAllocateCoreNonSharedSlice ::: prepareFailedOperationStatusUpdate ****");
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public static final class CreateNSSIinAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreNonSharedSlice().createNSSIinAAI(execution);
        }
    }

    public static final class PrepareServiceOrderRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoAllocateCoreNonSharedSlice().prepareServiceOrderRequest(execution);
        }
    }

    public static final class PostNBIServiceOrder implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreNonSharedSlice().postNBIServiceOrder(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreNonSharedSlice().preProcessRequest(execution);
        }
    }

    public static final class GetNBIServiceOrderProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreNonSharedSlice().getNBIServiceOrderProgress(execution);
        }
    }

    public static final class TimeDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreNonSharedSlice().timeDelay(execution);
        }
    }

    public static final class UpdateRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreNonSharedSlice().updateRelationship(execution);
        }
    }

    public static final class PrepareFailedOperationStatusUpdate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreNonSharedSlice().prepareFailedOperationStatusUpdate(execution);
        }
    }
}
