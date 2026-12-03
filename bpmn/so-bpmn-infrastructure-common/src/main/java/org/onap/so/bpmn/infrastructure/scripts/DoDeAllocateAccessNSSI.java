/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020 Wipro Limited. All rights reserved.
 * ================================================================================
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
 * ================================================================================
 * Licensed under the Apache License, Version 2.0 (the "License")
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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TimeZone;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.codehaus.groovy.runtime.typehandling.DefaultTypeTransformation;
import org.onap.aai.domain.yang.*;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.beans.nsmf.DeAllocateNssi;
import org.onap.so.beans.nsmf.ServiceInfo;
import org.onap.so.beans.nsmf.oof.SubnetType;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.NssmfAdapterUtils;
import org.onap.so.bpmn.common.scripts.OofUtils;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.onap.so.client.oof.adapter.beans.payload.OofRequest;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * Internal AN NSSMF to handle NSSI Deallocation
 */
public class DoDeAllocateAccessNSSI extends AbstractServiceTaskProcessor {

    private String prefix = "DoDeAllocateAccessNSSI";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private OofUtils oofUtils = new OofUtils(this);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private NssmfAdapterUtils nssmfAdapterUtils = new NssmfAdapterUtils(getHttpClientFactory(), jsonUtil);

    private static final Logger logger = LoggerFactory.getLogger(DoDeAllocateAccessNSSI.class);
    private static final String ROLE_SLICE_PROFILE = "slice-profile-instance";
    private static final String ROLE_NSSI = "nssi";

    private static final String AN_NF = "AN_NF";
    private static final String TN_FH = "TN_FH";
    private static final String TN_MH = "TN_MH";

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(("%s - Start preProcessRequest").formatted(prefix));

        String sliceParams = value(execution, "sliceParams");
        List<String> sNssaiList = jsonUtil.StringArrayToList(jsonUtil.getJsonValue(sliceParams, "snssaiList"));
        String anSliceProfileId = jsonUtil.getJsonValue(sliceParams, "sliceProfileId");
        String nsiId = jsonUtil.getJsonValue(sliceParams, "nsiId");
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");
        String anNssiId = value(execution, "serviceInstanceID");

        if ((sNssaiList.isEmpty()) || isBlank(anSliceProfileId) || isBlank(nsiId)) {
            String msg = "Input fields cannot be null : Mandatory attributes : [snssaiList, sliceProfileId, nsiId]";
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        }

        if (isBlank(anNssiId) || isBlank(globalSubscriberId) || isBlank(subscriptionServiceType)) {
            String msg =
                    "Missing Input fields from main process : [serviceInstanceID, globalSubscriberId, subscriptionServiceType]";
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        }

        execution.setVariable("sNssaiList", sNssaiList);
        execution.setVariable("anSliceProfileId", anSliceProfileId);
        execution.setVariable("nsiId", nsiId);
        execution.setVariable("anNssiId", anNssiId);

        logger.debug(("%s - Preprocessing completed with sliceProfileId : %s , nsiId : %s , nssiId : %s")
                .formatted(prefix, anSliceProfileId, nsiId, anNssiId));
    }

    /**
     * Method to fetch AN NSSI Constituents and Slice Profile constituents
     *
     * @param execution
     */
    public void getRelatedInstances(DelegateExecution execution) {
        logger.debug(("%s - Get Related Instances").formatted(prefix));
        String anSliceProfileId = value(execution, "anSliceProfileId");
        String anNssiId = value(execution, "anNssiId");

        Map<String, ServiceInstance> relatedSPs = new HashMap<>();
        execution.setVariable("relatedSPs", getRelatedInstancesByRole(execution, ROLE_SLICE_PROFILE, anSliceProfileId));
        execution.setVariable("anNfSliceProfileId",
                getInstanceIdByWorkloadContext(relatedInstances(execution, "relatedSPs"), AN_NF));

        Map<String, ServiceInstance> relatedNssis = new HashMap<>();
        relatedNssis = getRelatedInstancesByRole(execution, ROLE_NSSI, anNssiId);
        execution.setVariable("relatedNssis", relatedNssis);
        if (relatedNssis.size() == 1) {
            execution.setVariable("IsRANNfAlonePresent", true);
        }
    }

    /**
     * @param execution
     */
    public void prepareOOFAnNssiTerminationRequest(DelegateExecution execution) {
        logger.debug("Start prepareOOFTerminationRequest");
        String requestId = value(execution, "msoRequestId");
        String messageType = "AN_NSSITermination";
        String timeout = UrnPropertiesReader.getVariable("mso.adapters.oof.timeout", execution);
        String serviceInstanceId = value(execution, "nsiId");
        String anNssiId = value(execution, "anNssiId");
        String oofRequest =
                oofUtils.buildTerminateNxiRequest(requestId, anNssiId, "NSSI", messageType, serviceInstanceId);
        execution.setVariable("oofAnNssiPayload", oofRequest);
        logger.debug("Finish prepareOOFTerminationRequest");

    }

    public void performOofAnNSSITerminationCall(DelegateExecution execution) throws IOException {
        boolean terminateAnNSSI = callOofAdapter(execution, execution.getVariable("oofAnNssiPayload"));
        execution.setVariable("terminateAnNSSI", terminateAnNSSI);
    }

    /**
     * @param execution
     */
    public void prepareOOFAnNfNssiTerminationRequest(DelegateExecution execution) {
        logger.debug("Start prepareOOFAnNfNssiTerminationRequest");
        String requestId = value(execution, "msoRequestId");
        String messageType = "AN_NF_NSSITermination";
        String timeout = UrnPropertiesReader.getVariable("mso.adapters.oof.timeout", execution);
        String serviceInstanceId = value(execution, "anNssiId");

        String anNfNssiId = getInstanceIdByWorkloadContext(relatedInstances(execution, "relatedNssis"), AN_NF);
        execution.setVariable("anNfNssiId", anNfNssiId);

        String oofRequest =
                oofUtils.buildTerminateNxiRequest(requestId, anNfNssiId, "NSSI", messageType, serviceInstanceId);
        execution.setVariable("oofAnNfNssiPayload", oofRequest);
        logger.debug("Finish prepareOOFAnNfNssiTerminationRequest");

    }

    public void performOofAnNfNSSITerminationCall(DelegateExecution execution) throws IOException {
        boolean terminateAnNfNSSI = callOofAdapter(execution, execution.getVariable("oofAnNfNssiPayload"));
        execution.setVariable("terminateAnNfNSSI", terminateAnNfNSSI);
        if (!terminateAnNfNSSI) {
            execution.setVariable("modifyAction", "deallocate");
        }
    }

    public void prepareSdnrRequest(DelegateExecution execution) {

        String anNfNssiId = value(execution, "anNfNssiId");
        String sNssai = Objects.toString(((List<?>) execution.getVariable("sNssaiList")).get(0), null);
        String sliceProfileId = value(execution, "anNfSliceProfileId");
        String reqId = value(execution, "msoRequestId");
        String messageType = "SDNRTerminateResponse";
        StringBuilder callbackURL =
                new StringBuilder(UrnPropertiesReader.getVariable("mso.workflow.message.endpoint", execution));
        callbackURL.append("/").append(messageType).append("/").append(reqId);

        JsonObject input = new JsonObject();
        input.addProperty("RANNFNSSIId", anNfNssiId);
        input.addProperty("callbackURL", callbackURL.toString());
        input.addProperty("sNSSAI", sNssai);
        input.addProperty("globalSubscriberId", value(execution, "globalSubscriberId"));
        input.addProperty("subscriptionServiceType", value(execution, "subscriptionServiceType"));
        input.addProperty("sliceProfileId", sliceProfileId);
        input.add("additionalproperties", new JsonObject());

        JsonObject Payload = new JsonObject();

        JsonObject wrapinput = new JsonObject();
        wrapinput.addProperty("action", "deallocate");

        JsonObject CommonHeader = new JsonObject();
        CommonHeader.addProperty("timestamp", formatSdnrTime());
        CommonHeader.addProperty("api-ver", "1.0");
        CommonHeader.addProperty("originator-id", "testing");
        CommonHeader.addProperty("request-id", reqId);
        CommonHeader.addProperty("sub-request-id", "1");
        CommonHeader.add("flags", new JsonObject());

        JsonObject body = new JsonObject();

        JsonObject sdnrRequest = new JsonObject();
        Payload.add("input", input);
        wrapinput.addProperty("payload", Payload.toString());
        wrapinput.add("common-header", CommonHeader);
        body.add("input", wrapinput);
        sdnrRequest.add("body", body);
        sdnrRequest.addProperty("version", "1.0");
        sdnrRequest.addProperty("rpc-name", "terminateRANSliceInstance");
        sdnrRequest.addProperty("correlation-id", reqId);
        sdnrRequest.addProperty("type", "request");

        String json = sdnrRequest.toString();
        execution.setVariable("sdnrRequest", json);
        execution.setVariable("SDNR_messageType", messageType);
        execution.setVariable("SDNR_timeout", "PT10M");

    }

    public void processSdnrResponse(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(("%s processing SdnrResponse").formatted(prefix));
        Map<String, Object> resMap =
                objectMapper.readValue(value(execution, "SDNR_Response"), new TypeReference<Map<String, Object>>() {});
        String status = Objects.toString(resMap.get("status"), null);
        String reason = Objects.toString(resMap.get("reason"), null);
        if ("success".equalsIgnoreCase(status)) {
            execution.setVariable("isAnNfTerminated", true);
        } else {
            execution.setVariable("isAnNfTerminated", false);
            logger.debug(("AN NF Termination failed with reason %s").formatted(reason));
        }
        logger.debug(("%s processed SdnrResponse").formatted(prefix));
    }

    /**
     * @param execution
     * @param oofRequest - Request payload to be sent to adapter
     * @return
     */
    public boolean callOofAdapter(DelegateExecution execution, Object oofRequest) throws IOException {
        logger.debug("Start callOofAdapter");
        String requestId = value(execution, "msoRequestId");
        String oofAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.oof.endpoint", execution);
        URL requestUrl = new URL(oofAdapterEndpoint);
        OofRequest oofPayload = new OofRequest();
        oofPayload.setApiPath("/api/oof/terminate/nxi/v1");
        oofPayload.setRequestDetails(oofRequest);
        String requestJson = objectMapper.writeValueAsString(oofPayload);
        logger.debug(("Calling OOF adapter  : %s with payload : %s").formatted(requestUrl, requestJson));
        HttpClient httpClient = new HttpClientFactory().newJsonClient(requestUrl, ONAPComponents.EXTERNAL);
        Response httpResponse = httpClient.post(requestJson);
        int responseCode = httpResponse.getStatus();
        logger.debug("OOF sync response code is: " + responseCode);
        if (responseCode < 200 || responseCode >= 300) {
            logger.debug("OOF request failed with reason : " + httpResponse);
            exceptionUtil.buildAndThrowWorkflowException(execution, responseCode,
                    "Received a Bad Sync Response from OOF.");
            return false;
        } else {
            Map<String, Object> response = readOofResponse(httpResponse.getEntity());
            boolean terminateResponse = DefaultTypeTransformation.castToBoolean(response.get("terminateResponse"));
            if (!terminateResponse) {
                logger.debug("Terminate response is false because " + response.get("reason"));
            }
            return terminateResponse;
        }
    }

    public void deallocateAnNfNssi(DelegateExecution execution) {
        logger.debug(("%s - call deallocateAnNfNssi ").formatted(prefix));
        String anNfNssiId = getInstanceIdByWorkloadContext(relatedInstances(execution, "relatedNssis"), AN_NF);
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");

        AAIResourcesClient client = new AAIResourcesClient();
        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType).serviceInstance(anNfNssiId));
        if (!client.exists(uri)) {
            logger.debug(("AN NF Service Instance was not found in aai : %s").formatted(anNfNssiId));
        } else {
            client.delete(uri);
        }
    }

    /**
     * Removes relationship between AN NSSI and AN_NF NSSI
     *
     * @param execution
     */
    public void dissociateAnNfNssi(DelegateExecution execution) {
        logger.debug(("%s - call dissociateAnNfNssi ").formatted(prefix));
        String anNfNssiId = getInstanceIdByWorkloadContext(relatedInstances(execution, "relatedNssis"), AN_NF);
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");

        AAIResourcesClient client = new AAIResourcesClient();
        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType).serviceInstance(anNfNssiId));
        if (!client.exists(uri)) {
            logger.debug(("AN NF Service Instance was not found in aai : %s").formatted(anNfNssiId));
        } else {
            client.delete(uri);
        }
    }

    /**
     * Method to prepare request for AN NSSI modification Call Modify AN NSSI in case OOF sends Terminate NSSI=False
     *
     * @param execution
     */
    public void preparejobForANNSSIModification(DelegateExecution execution) throws JsonProcessingException {

        String modificationJobId = UUID.randomUUID().toString();
        execution.setVariable("modificationJobId", modificationJobId);

        Map<String, Object> sliceParams = objectMapper.readValue(value(execution, "sliceParams"), Map.class);
        sliceParams.put("modifyAction", "deallocate");
        execution.setVariable("modificationsliceParams", objectMapper.writeValueAsString(sliceParams));

        String serviceId = value(execution, "serviceInstanceID");
        String nsiId = value(execution, "nsiId");
        logger.debug(
                "Generated new job for Service Instance serviceId:" + serviceId + " operationId:" + modificationJobId);

        ResourceOperationStatus initStatus = new ResourceOperationStatus();
        initStatus.setServiceId(nsiId);
        initStatus.setOperationId(modificationJobId);
        initStatus.setResourceTemplateUUID(serviceId);
        initStatus.setOperType("Modify-Deallocate");
        requestDBUtil.prepareInitResourceOperationStatus(execution, initStatus);

        logger.debug(prefix + "prepareInitOperationStatus Exit");
    }

    public void prepareQueryJobStatus(DelegateExecution execution, String jobId, String networkType,
            String instanceId) {

        String responseId = "1";
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");
        String anNssiId = value(execution, "anNssiId");

        JsonObject esrInfo = new JsonObject();
        esrInfo.addProperty("networkType", networkType);
        esrInfo.addProperty("vendor", "ONAP_internal");

        JsonObject serviceInfo = new JsonObject();
        if (networkType.equals(SubnetType.AN.getSubnetType())) {
            serviceInfo.addProperty("nsiId", value(execution, "nsiId"));
        } else {
            serviceInfo.addProperty("nsiId", anNssiId);
        }
        serviceInfo.addProperty("nssiId", instanceId);
        serviceInfo.addProperty("globalSubscriberId", globalSubscriberId);
        serviceInfo.addProperty("subscriptionServiceType", subscriptionServiceType);

        execution.setVariable(("%s_esrInfo").formatted(networkType), esrInfo.toString());
        execution.setVariable(("%s_responseId").formatted(networkType), responseId);
        execution.setVariable(("%s_serviceInfo").formatted(networkType), serviceInfo.toString());

    }

    public void validateJobStatus(DelegateExecution execution, String responseDescriptor) {
        logger.debug(("validateJobStatus %s").formatted(responseDescriptor));
        String status = jsonUtil.getJsonValue(responseDescriptor, "status");
        String statusDescription = jsonUtil.getJsonValue(responseDescriptor, "statusDescription");
        if ("finished".equalsIgnoreCase(status)) {
            execution.setVariable("isSuccess", true);
        } else {
            execution.setVariable("isSuccess", false);
        }
    }

    public void prepareUpdateJobStatus(DelegateExecution execution, String status, String progress,
            String statusDescription) {
        String nssiId = value(execution, "anNssiId");
        String jobId = value(execution, "jobId");
        String nsiId = value(execution, "nsiId");

        ResourceOperationStatus roStatus = new ResourceOperationStatus();
        roStatus.setServiceId(nsiId);
        roStatus.setOperationId(jobId);

        roStatus.setResourceInstanceID(nssiId);
        roStatus.setOperType("DeAllocate");
        roStatus.setProgress(progress);
        roStatus.setStatus(status);
        roStatus.setStatusDescription(statusDescription);
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, roStatus);
    }

    public void terminateTNFHNssi(DelegateExecution execution) throws MalformedURLException {
        logger.debug(("Start terminateTNFHNssi in %s").formatted(prefix));
        String nssmfRequest = buildDeallocateNssiRequest(execution, TN_FH);
        String nssiId = getInstanceIdByWorkloadContext(relatedInstances(execution, "relatedNssis"), TN_FH);
        execution.setVariable("tnFHNSSIId", nssiId);
        String urlString = "/api/rest/provMns/v1/NSS/SliceProfiles/" + nssiId;
        String nssmfResponse = nssmfAdapterUtils.sendPostRequestNSSMF(execution, urlString, nssmfRequest);
        if (nssmfResponse != null) {
            String jobId = jsonUtil.getJsonValue(nssmfResponse, "jobId");
            execution.setVariable("TN_FH_jobId", jobId);
        } else {
            logger.error("received error message from NSSMF : " + nssmfResponse);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Received a Bad Sync Response from NSSMF.");
        }
        logger.debug(("Exit terminateTNFHNssi in %s").formatted(prefix));
    }

    public void terminateTNMHNssi(DelegateExecution execution) throws MalformedURLException {
        logger.debug(("Start terminateTNMHNssi in %s").formatted(prefix));
        String nssmfRequest = buildDeallocateNssiRequest(execution, TN_MH);
        String nssiId = getInstanceIdByWorkloadContext(relatedInstances(execution, "relatedNssis"), TN_MH);
        execution.setVariable("tnMHNSSIId", nssiId);
        String urlString = "/api/rest/provMns/v1/NSS/SliceProfiles/" + nssiId;
        String nssmfResponse = nssmfAdapterUtils.sendPostRequestNSSMF(execution, urlString, nssmfRequest);
        if (nssmfResponse != null) {
            String jobId = jsonUtil.getJsonValue(nssmfResponse, "jobId");
            execution.setVariable("TN_MH_jobId", jobId);
        } else {
            logger.error("received error message from NSSMF : " + nssmfResponse);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Received a Bad Sync Response from NSSMF.");
        }
        logger.debug(("Exit terminateTNMHNssi in %s").formatted(prefix));
    }

    public void deleteRanNfSliceProfileInAAI(DelegateExecution execution) {
        logger.debug(("%s delete Ran NF SliceProfile In AAI").formatted(prefix));
        String spId = value(execution, "anNfSliceProfileId");
        deleteServiceInstanceInAAI(execution, spId);
    }

    public void deleteTNSliceProfileInAAI(DelegateExecution execution) {
        logger.debug(("%s delete TN FH SliceProfile In AAI").formatted(prefix));
        String fhSP = getInstanceIdByWorkloadContext(relatedInstances(execution, "relatedSPs"), TN_FH);
        deleteServiceInstanceInAAI(execution, fhSP);
        logger.debug(("%s delete TN MH SliceProfile In AAI").formatted(prefix));
        String mhSP = getInstanceIdByWorkloadContext(relatedInstances(execution, "relatedSPs"), TN_MH);
        deleteServiceInstanceInAAI(execution, mhSP);
    }

    public void deleteANNSSI(DelegateExecution execution) {
        logger.debug(("%s delete AN NSSI").formatted(prefix));
        String nssiId = value(execution, "anNssiId");
        deleteServiceInstanceInAAI(execution, nssiId);
    }

    /**
     * Fetches a collection of service instances with the specific role and maps it based on workload context
     * (AN-NF,TN-FH,TN-MH)
     *
     * @param execution
     * @param role - nssi/slice profile instance
     * @param instanceId - id to which the related list to be found
     * @return
     */
    private Map<String, ServiceInstance> getRelatedInstancesByRole(DelegateExecution execution, String role,
            String instanceId) {
        logger.debug(("%s - Fetching related %s from AAI").formatted(prefix, role));
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");

        if (isBlank(role) || isBlank(instanceId)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Role and instanceId are mandatory");
        }

        Map<String, ServiceInstance> relatedInstances = new HashMap<>();

        AAIResourcesClient client = getAAIClient();
        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType).serviceInstance(instanceId));
        if (!client.exists(uri)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    ("Service Instance was not found in aai : %s").formatted(instanceId));
        }
        AAIResultWrapper wrapper = client.get(uri, NotFoundException.class);
        Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
        if (si.isPresent()) {
            List<Relationship> relationshipList = si.get().getRelationshipList().getRelationship();
            for (Relationship relationship : relationshipList) {
                String relatedTo = relationship.getRelatedTo();
                if ("service-instance".equals(relatedTo.toLowerCase())) {
                    String relatioshipurl = relationship.getRelatedLink();
                    String serviceInstanceId =
                            relatioshipurl.substring(relatioshipurl.lastIndexOf("/") + 1, relatioshipurl.length());
                    uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                            .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));
                    if (!client.exists(uri)) {
                        exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                                ("Service Instance was not found in aai: %s related to %s").formatted(serviceInstanceId,
                                        instanceId));
                    }
                    AAIResultWrapper wrapper01 = client.get(uri, NotFoundException.class);
                    Optional<ServiceInstance> serviceInstance = wrapper01.asBean(ServiceInstance.class);
                    if (serviceInstance.isPresent()) {
                        ServiceInstance instance = serviceInstance.get();
                        if (role.equalsIgnoreCase(instance.getServiceRole())) {
                            relatedInstances.put(instance.getWorkloadContext(), instance);
                        }
                    }
                }
            }
        }
        logger.debug(("Found %s %s related to %s ").formatted(relatedInstances.size(), role, instanceId));
        return relatedInstances;
    }

    private String getInstanceIdByWorkloadContext(Map<String, ServiceInstance> instances, String workloadContext) {
        String instanceId = instances.get(workloadContext).getServiceInstanceId();
        if (instanceId == null) {
            throw (BpmnError) InvokerHelper.invokeConstructorOf(BpmnError.class,
                    new Object[] {2500, ("%s NSSI ID is not found.").formatted(workloadContext)});
        }
        return instanceId;
    }

    /**
     * Method to handle deallocation of RAN NSSI constituents(TN_FH/TN_MH)
     *
     * @param execution
     * @param serviceFunction - TN_FH/TN_MH
     * @return
     */
    private String buildDeallocateNssiRequest(DelegateExecution execution, String serviceFunction) {
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");
        Map<String, ServiceInstance> relatedNssis = relatedInstances(execution, "relatedNssis");

        String anNssiId = value(execution, "anNssiId");
        List<String> sNssaiList = (List<String>) execution.getVariable("sNssaiList");

        Map<String, ServiceInstance> relatedSPs = relatedInstances(execution, "relatedSPs");

        DeAllocateNssi deallocateNssi = new DeAllocateNssi();
        deallocateNssi.setNsiId(anNssiId);
        ServiceInstance tnNssi = relatedNssis.get(serviceFunction);
        String nssiId = tnNssi.getServiceInstanceId();

        deallocateNssi.setNssiId(nssiId);
        deallocateNssi.setScriptName("TN1");
        deallocateNssi.setSnssaiList(sNssaiList);
        deallocateNssi.setSliceProfileId(relatedSPs.get(serviceFunction).getServiceInstanceId());

        JsonObject esrInfo = new JsonObject();
        esrInfo.addProperty("networkType", "tn");
        esrInfo.addProperty("vendor", "ONAP_internal");

        ServiceInfo serviceInfo = new ServiceInfo();
        serviceInfo.setServiceInvariantUuid(tnNssi.getModelInvariantId());
        serviceInfo.setServiceUuid(tnNssi.getModelVersionId());
        serviceInfo.setGlobalSubscriberId(globalSubscriberId);
        serviceInfo.setSubscriptionServiceType(subscriptionServiceType);
        serviceInfo.setNssiId(nssiId);
        serviceInfo.setNssiName(tnNssi.getServiceInstanceName());

        JsonObject json = new JsonObject();
        Gson jsonConverter = new Gson();
        json.add("deAllocateNssi", jsonConverter.toJsonTree(deallocateNssi));
        json.add("esrInfo", esrInfo);
        json.add("serviceInfo", jsonConverter.toJsonTree(serviceInfo));
        return json.toString();

    }

    private void deleteServiceInstanceInAAI(DelegateExecution execution, String instanceId) {
        try {
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri serviceInstanceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(value(execution, "globalSubscriberId"))
                    .serviceSubscription(value(execution, "subscriptionServiceType")).serviceInstance(instanceId));
            client.delete(serviceInstanceUri);
            logger.debug(("%s Exited deleteServiceInstance").formatted(prefix));
        } catch (Exception e) {
            logger.debug("Error occured within deleteServiceInstance method: " + e);
        }
    }


    private static String value(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static String formatSdnrTime() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.sss'Z'");
        format.setTimeZone(TimeZone.getDefault());
        return format.format(new Date());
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

    public RequestDBUtil getRequestDBUtil() {
        return requestDBUtil;
    }

    public void setRequestDBUtil(RequestDBUtil requestDBUtil) {
        this.requestDBUtil = requestDBUtil;
    }

    public OofUtils getOofUtils() {
        return oofUtils;
    }

    public void setOofUtils(OofUtils oofUtils) {
        this.oofUtils = oofUtils;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ServiceInstance> relatedInstances(DelegateExecution execution, String name) {
        return (Map<String, ServiceInstance>) execution.getVariable(name);
    }

    private Map<String, Object> readOofResponse(Object entity) throws IOException {
        TypeReference<Map<String, Object>> type = new TypeReference<Map<String, Object>>() {};
        if (entity instanceof InputStream) {
            return objectMapper.readValue((InputStream) entity, type);
        }
        if (entity instanceof byte[]) {
            return objectMapper.readValue((byte[]) entity, type);
        }
        return objectMapper.readValue(Objects.toString(entity, null), type);
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().preProcessRequest(execution);
        }
    }

    public static final class GetRelatedInstances implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().getRelatedInstances(execution);
        }
    }

    public static final class PrepareOOFAnNssiTerminationRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareOOFAnNssiTerminationRequest(execution);
        }
    }

    public static final class PerformOofAnNSSITerminationCall implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoDeAllocateAccessNSSI().performOofAnNSSITerminationCall(execution);
        }
    }

    public static final class PrepareOOFAnNfNssiTerminationRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareOOFAnNfNssiTerminationRequest(execution);
        }
    }

    public static final class PerformOofAnNfNSSITerminationCall implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoDeAllocateAccessNSSI().performOofAnNfNSSITerminationCall(execution);
        }
    }

    public static final class DeallocateAnNfNssi implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().deallocateAnNfNssi(execution);
        }
    }

    public static final class ReportRanNfDeallocated implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareUpdateJobStatus(execution, "processing", "40",
                    "AN NF NSSI deallocated");
        }
    }

    public static final class ReportRanNfDeleted implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareUpdateJobStatus(execution, "processing", "40", "AN NF NSSI deleted");
        }
    }

    public static final class ValidateAnJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().validateJobStatus(execution, value(execution, "an_responseDescriptor"));
        }
    }

    public static final class ReportComplete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareUpdateJobStatus(execution, "finished", "100",
                    "Deallocated successfully");
        }
    }

    public static final class ReportModification implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareUpdateJobStatus(execution, "processing", "20",
                    "callingmodifyNSSI modifyAction-deallocate");
        }
    }

    public static final class ReportTnFhTermination implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareUpdateJobStatus(execution, "processing", "60", "TN-FH terminated");
        }
    }

    public static final class TerminateTNFHNssi implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoDeAllocateAccessNSSI().terminateTNFHNssi(execution);
        }
    }

    public static final class TerminateTNMHNssi implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoDeAllocateAccessNSSI().terminateTNMHNssi(execution);
        }
    }

    public static final class ReportFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareUpdateJobStatus(execution, "failed", "0", "Job Failed");
        }
    }

    public static final class PrepareSdnrRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareSdnrRequest(execution);
        }
    }

    public static final class ProcessSdnrResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoDeAllocateAccessNSSI().processSdnrResponse(execution);
        }
    }

    public static final class PreparejobForANNSSIModification implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoDeAllocateAccessNSSI().preparejobForANNSSIModification(execution);
        }
    }

    public static final class PrepareAnJobQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareQueryJobStatus(execution, value(execution, "modificationJobId"), "an",
                    value(execution, "serviceInstanceID"));
        }
    }

    public static final class ValidateTnFhJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().validateJobStatus(execution, value(execution, "tnFh_responseDescriptor"));
        }
    }

    public static final class ValidateTnMhJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().validateJobStatus(execution, value(execution, "tnMh_responseDescriptor"));
        }
    }

    public static final class PrepareTnMhJobQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareQueryJobStatus(execution, value(execution, "TN_MH_jobId"), "tn",
                    value(execution, "tnMHNSSIId"));
        }
    }

    public static final class PrepareTnFhJobQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().prepareQueryJobStatus(execution, value(execution, "TN_FH_jobId"), "tn",
                    value(execution, "tnFHNSSIId"));
        }
    }

    public static final class DeleteRanNfSliceProfileInAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().deleteRanNfSliceProfileInAAI(execution);
        }
    }

    public static final class DeleteTNSliceProfileInAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().deleteTNSliceProfileInAAI(execution);
        }
    }

    public static final class DeleteANNSSI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeAllocateAccessNSSI().deleteANNSSI(execution);
        }
    }
}
