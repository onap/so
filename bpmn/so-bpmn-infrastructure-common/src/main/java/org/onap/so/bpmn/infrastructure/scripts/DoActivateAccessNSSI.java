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
import java.net.MalformedURLException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TimeZone;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.beans.nsmf.ActDeActNssi;
import org.onap.so.beans.nsmf.ServiceInfo;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.NssmfAdapterUtils;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * Internal AN NSSMF to handle NSSI Activation/Deactivation
 *
 */
public class DoActivateAccessNSSI extends AbstractServiceTaskProcessor {

    private String prefix = "DoActivateAccessNSSI";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private AnNssmfUtils anNssmfUtils = new AnNssmfUtils();
    private NssmfAdapterUtils nssmfAdapterUtils = new NssmfAdapterUtils(getHttpClientFactory(), jsonUtil);

    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final Logger logger = LoggerFactory.getLogger(DoActivateAccessNSSI.class);
    private static final String ROLE_SLICE_PROFILE = "slice-profile-instance";
    private static final String ROLE_NSSI = "nssi";

    private static final String KEY_SLICE_PROFILE = "SliceProfile";
    private static final String KEY_NSSI = "NSSI";

    private static final String AN_NF = "AN_NF";
    private static final String TN_FH = "TN_FH";
    private static final String TN_MH = "TN_MH";

    private static final String ACTIVATE = "activateInstance";
    private static final String DEACTIVATE = "deactivateInstance";

    private static final String VENDOR_ONAP = "ONAP_internal";

    enum orchStatusMap {
        activateInstance("activated"), deactivateInstance("deactivated");

        private String value;

        private orchStatusMap(String value) {
            this.value = value;
        }
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(("%s - Start preProcessRequest").formatted(prefix));

        String sliceParams = value(execution, "sliceParams");
        List<String> sNssaiList = jsonUtil.StringArrayToList(jsonUtil.getJsonValue(sliceParams, "snssaiList"));
        String anSliceProfileId = jsonUtil.getJsonValue(sliceParams, "sliceProfileId");
        String nsiId = value(execution, "nsiId");
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");
        String anNssiId = value(execution, "serviceInstanceID");
        String operationType = value(execution, "operationType");

        if ((sNssaiList.isEmpty()) || isBlank(anSliceProfileId) || isBlank(nsiId)) {
            String msg = "Input fields cannot be null : Mandatory attributes : [snssaiList, sliceProfileId, nsiId]";
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        }

        if (isBlank(anNssiId) || isBlank(globalSubscriberId) || isBlank(subscriptionServiceType)
                || isBlank(operationType)) {
            String msg =
                    "Missing Input fields from main process : [serviceInstanceID, globalSubscriberId, subscriptionServiceType, operationType]";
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

        execution.setVariable("relatedSPs",
                getRelatedInstancesByRole(execution, ROLE_SLICE_PROFILE, KEY_SLICE_PROFILE, anSliceProfileId));

        Map<String, ServiceInstance> relatedNssis = getRelatedInstancesByRole(execution, ROLE_NSSI, KEY_NSSI, anNssiId);
        execution.setVariable("relatedNssis", relatedNssis);
        if (relatedNssis.size() == 1) {
            execution.setVariable("IsRANNfAlonePresent", true);
        }
        logger.trace(("%s - Exit Get Related instances").formatted(prefix));
    }

    /**
     * Method to check Slice profile orchestration status
     *
     * @param execution
     */
    public void getSPOrchStatus(DelegateExecution execution) {
        logger.debug(("%s - Start getSPOrchStatus").formatted(prefix));
        ServiceInstance sliceProfileInstance = (ServiceInstance) execution.getVariable(KEY_SLICE_PROFILE);
        String orchStatus = sliceProfileInstance.getOrchestrationStatus();
        String operationType = value(execution, "operationType");
        if (orchStatusMap.valueOf(operationType).toString().equalsIgnoreCase(orchStatus)) {
            execution.setVariable("shouldChangeSPStatus", false);
        } else {
            execution.setVariable("shouldChangeSPStatus", true);

        }
        logger.debug(("%s -  SPOrchStatus  : %s").formatted(prefix, orchStatus));
    }

    /**
     * Method to check AN NF's Slice profile instance orchestration status
     *
     * @param execution
     */
    public void getAnNfSPOrchStatus(DelegateExecution execution) {
        logger.debug(("%s -  getAnNfSPOrchStatus ").formatted(prefix));
        ServiceInstance sliceProfileInstance =
                getInstanceByWorkloadContext(relatedInstances(execution, "relatedSPs"), AN_NF);
        String anNfNssiId = getInstanceIdByWorkloadContext(relatedInstances(execution, "relatedNssis"), AN_NF);
        execution.setVariable("anNfNssiId", anNfNssiId);
        String anNfSPId = sliceProfileInstance.getServiceInstanceId();
        execution.setVariable("anNfSPId", anNfSPId);

        String orchStatus = sliceProfileInstance.getOrchestrationStatus();
        String operationType = value(execution, "operationType");
        if (orchStatusMap.valueOf(operationType).toString().equalsIgnoreCase(orchStatus)) {
            execution.setVariable("shouldChangeAN_NF_SPStatus", false);
        } else {
            execution.setVariable("shouldChangeAN_NF_SPStatus", true);
        }
        logger.debug(("%s -  getAnNfSPOrchStatus AN_NF SP ID:%s  : %s").formatted(prefix, anNfSPId, orchStatus));
    }

    public void prepareSdnrActivationRequest(DelegateExecution execution) {
        logger.debug(("%s - start prepareSdnrActivationRequest").formatted(prefix));
        String operationType = value(execution, "operationType");
        String action = operationType.equalsIgnoreCase(ACTIVATE) ? "activate" : "deactivate";

        String anNfNssiId = value(execution, "anNfNssiId");
        List<String> sNssai = (List<String>) execution.getVariable("sNssaiList");
        String reqId = value(execution, "msoRequestId");
        String messageType = "SDNRActivateResponse";
        StringBuilder callbackURL =
                new StringBuilder(UrnPropertiesReader.getVariable("mso.workflow.message.endpoint", execution));
        callbackURL.append("/").append(messageType).append("/").append(reqId);

        JsonObject input = new JsonObject();
        String sliceProfileId = value(execution, "anNfSPId");
        input.addProperty("sliceProfileId", sliceProfileId);
        input.addProperty("RANNFNSSIId", anNfNssiId);
        input.addProperty("callbackURL", callbackURL.toString());
        input.addProperty("sNSSAI", sNssai.toString());

        JsonObject wrapinput = new JsonObject();
        wrapinput.addProperty("action", action);

        JsonObject CommonHeader = new JsonObject();
        CommonHeader.addProperty("timestamp", formatSdnrTime());
        CommonHeader.addProperty("api-ver", "1.0");
        CommonHeader.addProperty("request-id", reqId);
        CommonHeader.addProperty("sub-request-id", "1");

        JsonObject body = new JsonObject();
        body.add("input", wrapinput);

        JsonObject sdnrRequest = new JsonObject();
        JsonObject payload = new JsonObject();
        payload.add("input", input);
        wrapinput.addProperty("payload", payload.toString());
        wrapinput.add("common-header", CommonHeader);
        body.add("input", wrapinput);
        sdnrRequest.add("body", body);
        sdnrRequest.addProperty("version", "1.0");
        sdnrRequest.addProperty("rpc-name", "activateRANSliceInstance");
        sdnrRequest.addProperty("correlation-id", reqId);
        sdnrRequest.addProperty("type", "request");

        String json = sdnrRequest.toString();
        execution.setVariable("sdnrRequest", json);
        execution.setVariable("SDNR_messageType", messageType);
        execution.setVariable("SDNR_timeout", "PT10M");

        logger.debug(("%s -  Exit prepareSdnrActivationRequest ").formatted(prefix));
    }

    public void processSdnrResponse(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(("%s processing SdnrResponse").formatted(prefix));
        Map<String, Object> resMap =
                objectMapper.readValue(value(execution, "SDNR_Response"), new TypeReference<Map<String, Object>>() {});
        String status = Objects.toString(resMap.get("status"), null);
        String reason = Objects.toString(resMap.get("reason"), null);
        if ("success".equalsIgnoreCase(status)) {
            execution.setVariable("isANactivationSuccess", true);
        } else {
            execution.setVariable("isANactivationSuccess", false);
            logger.debug(("AN NF Activation/Deactivation failed with reason %s").formatted(reason));
        }
        logger.debug(("%s processed SdnrResponse").formatted(prefix));
    }

    /**
     * Update AN NF - NSSI and SP Instance status
     *
     * @param execution
     */
    public void updateAnNfStatus(DelegateExecution execution) {
        logger.debug(("%sStart updateAnNfStatus").formatted(prefix));
        String anNfNssiId = value(execution, "anNfNssiId");
        String anNfSPId = value(execution, "anNfSPId");

        updateOrchStatus(execution, anNfSPId);
        updateOrchStatus(execution, anNfNssiId);
        logger.debug(("%sExit  updateAnNfStatus").formatted(prefix));
    }

    /**
     * Method to check AN NF's Slice profile instance orchestration status
     *
     * @param execution
     */
    public void getTnFhSPOrchStatus(DelegateExecution execution) {
        logger.debug(("%s start getTnFhSPOrchStatus ").formatted(prefix));
        ServiceInstance sliceProfileInstance =
                getInstanceByWorkloadContext(relatedInstances(execution, "relatedSPs"), TN_FH);
        String tnFhNssiId = getInstanceIdByWorkloadContext(relatedInstances(execution, "relatedNssis"), TN_FH);
        execution.setVariable("tnFhNssiId", tnFhNssiId);
        String tnFhSPId = sliceProfileInstance.getServiceInstanceId();
        execution.setVariable("tnFhSPId", tnFhSPId);

        String orchStatus = sliceProfileInstance.getOrchestrationStatus();
        String operationType = value(execution, "operationType");
        if (orchStatusMap.valueOf(operationType).toString().equalsIgnoreCase(orchStatus)) {
            execution.setVariable("shouldChangeTN_FH_SPStatus", false);
        } else {
            execution.setVariable("shouldChangeTN_FH_SPStatus", true);
        }

        logger.debug(("%s Exit getTnFhSPOrchStatus TN_FH SP ID:%s  : %s").formatted(prefix, tnFhSPId, orchStatus));
    }

    public void doTnFhNssiActivation(DelegateExecution execution) throws MalformedURLException {
        logger.debug(("Start doTnFhNssiActivation in %s").formatted(prefix));
        String nssmfRequest = buildTNActivateNssiRequest(execution, TN_FH);
        String operationType = value(execution, "operationType");
        String urlOpType = operationType.equalsIgnoreCase(ACTIVATE) ? "activation" : "deactivation";

        List<String> sNssaiList = (List<String>) execution.getVariable("sNssaiList");
        String snssai = sNssaiList.get(0);
        String urlString = "/api/rest/provMns/v1/NSS/" + snssai + "/" + urlOpType;
        String nssmfResponse = nssmfAdapterUtils.sendPostRequestNSSMF(execution, urlString, nssmfRequest);
        if (nssmfResponse != null) {
            String jobId = jsonUtil.getJsonValue(nssmfResponse, "jobId");
            execution.setVariable("TN_FH_jobId", jobId);
        } else {
            logger.error("received error message from NSSMF : " + nssmfResponse);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Received a Bad Sync Response from NSSMF.");
        }
        logger.debug(("Exit doTnFhNssiActivation in %s").formatted(prefix));
    }

    public void getTnMhSPOrchStatus(DelegateExecution execution) {
        logger.debug(("%s Start getTnMhSPOrchStatus ").formatted(prefix));
        ServiceInstance sliceProfileInstance =
                getInstanceByWorkloadContext(relatedInstances(execution, "relatedSPs"), TN_MH);
        String tnFhNssiId = getInstanceIdByWorkloadContext(relatedInstances(execution, "relatedNssis"), TN_MH);
        execution.setVariable("tnMhNssiId", tnFhNssiId);
        String tnFhSPId = sliceProfileInstance.getServiceInstanceId();
        execution.setVariable("tnMhSPId", tnFhSPId);

        String orchStatus = sliceProfileInstance.getOrchestrationStatus();
        String operationType = value(execution, "operationType");
        if (orchStatusMap.valueOf(operationType).toString().equalsIgnoreCase(orchStatus)) {
            execution.setVariable("shouldChangeTN_MH_SPStatus", false);
        } else {
            execution.setVariable("shouldChangeTN_MH_SPStatus", true);
        }
        logger.debug(("%s Exit getTnMhSPOrchStatus TN_MH SP ID:%s  : %s").formatted(prefix, tnFhSPId, orchStatus));
    }

    public void doTnMhNssiActivation(DelegateExecution execution) throws MalformedURLException {
        logger.debug(("Start doTnMhNssiActivation in %s").formatted(prefix));
        String nssmfRequest = buildTNActivateNssiRequest(execution, TN_MH);
        String operationType = value(execution, "operationType");
        String urlOpType = operationType.equalsIgnoreCase(ACTIVATE) ? "activation" : "deactivation";

        List<String> sNssaiList = (List<String>) execution.getVariable("sNssaiList");
        String snssai = sNssaiList.get(0);

        String urlString = "/api/rest/provMns/v1/NSS/" + snssai + "/" + urlOpType;
        String nssmfResponse = nssmfAdapterUtils.sendPostRequestNSSMF(execution, urlString, nssmfRequest);
        if (nssmfResponse != null) {
            String jobId = jsonUtil.getJsonValue(nssmfResponse, "jobId");
            execution.setVariable("TN_MH_jobId", jobId);
        } else {
            logger.error("received error message from NSSMF : " + nssmfResponse);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Received a Bad Sync Response from NSSMF.");
        }
        logger.debug(("Exit doTnMhNssiActivation in %s").formatted(prefix));

    }

    /**
     * Update TN FH - NSSI and SP Instance status
     *
     * @param execution
     */
    public void updateTNFHStatus(DelegateExecution execution) {
        logger.debug(("%s Start updateTNFHStatus").formatted(prefix));

        String tnFhNssiId = value(execution, "tnFhNssiId");
        String tnFhSPId = value(execution, "tnFhSPId");
        updateOrchStatus(execution, tnFhSPId);
        updateOrchStatus(execution, tnFhNssiId);

        logger.debug(("%s Exit updateTNFHStatus").formatted(prefix));

    }

    /**
     * Update TN MH - NSSI and SP Instance status
     *
     * @param execution
     */
    public void updateTNMHStatus(DelegateExecution execution) {
        logger.debug(("%s Start updateTNMHStatus").formatted(prefix));

        String tnMhNssiId = value(execution, "tnMhNssiId");
        String tnMhSPId = value(execution, "tnMhSPId");
        updateOrchStatus(execution, tnMhSPId);
        updateOrchStatus(execution, tnMhNssiId);

        logger.debug(("%s Exit updateTNMHStatus").formatted(prefix));
    }

    /**
     * Update AN - NSSI and SP Instance status
     *
     * @param execution
     */
    public void updateANStatus(DelegateExecution execution) {
        logger.debug(("%s Start updateANStatus").formatted(prefix));
        String anNssiId = value(execution, "anNssiId");
        String anSliceProfileId = value(execution, "anSliceProfileId");
        updateOrchStatus(execution, anNssiId);
        updateOrchStatus(execution, anSliceProfileId);
        logger.debug(("%s Exit updateANStatus").formatted(prefix));
    }

    public void prepareQueryJobStatus(DelegateExecution execution, String jobId, String networkType,
            String instanceId) {
        logger.debug(("%s Start prepareQueryJobStatus : %s").formatted(prefix, jobId));
        String responseId = "1";
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");

        JsonObject esrInfo = new JsonObject();
        esrInfo.addProperty("networkType", networkType);
        esrInfo.addProperty("vendor", VENDOR_ONAP);

        JsonObject serviceInfo = new JsonObject();
        serviceInfo.addProperty("nsiId", value(execution, "nsiId"));
        serviceInfo.addProperty("nssiId", instanceId);
        serviceInfo.addProperty("globalSubscriberId", globalSubscriberId);
        serviceInfo.addProperty("subscriptionServiceType", subscriptionServiceType);

        execution.setVariable(("%s_esrInfo").formatted(networkType), esrInfo.toString());
        execution.setVariable(("%s_responseId").formatted(networkType), responseId);
        execution.setVariable(("%s_serviceInfo").formatted(networkType), serviceInfo.toString());

    }

    public void validateJobStatus(DelegateExecution execution, String responseDescriptor) {
        logger.debug(("validateJobStatus %s").formatted(responseDescriptor));
        String jobResponse = value(execution, "tn_responseDescriptor");
        logger.debug("Job status response " + jobResponse);
        String status = jsonUtil.getJsonValue(jobResponse, "status");
        String statusDescription = jsonUtil.getJsonValue(jobResponse, "statusDescription");
        if ("finished".equalsIgnoreCase(status)) {
            execution.setVariable("isSuccess", true);
        } else {
            execution.setVariable("isSuccess", false);
        }
    }

    private void updateOrchStatus(DelegateExecution execution, String serviceId) {
        logger.debug(("%s Start updateOrchStatus : %s").formatted(prefix, serviceId));
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");
        String operationType = value(execution, "operationType");

        try {
            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                            .serviceSubscription(subscriptionServiceType).serviceInstance(serviceId));
            if (!client.exists(uri)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Service Instance was not found in aai");
            }
            AAIResultWrapper wrapper = client.get(uri, NotFoundException.class);
            Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
            if (si.isPresent()) {
                String orchStatus = si.get().getOrchestrationStatus();
                logger.debug(("Orchestration status of instance %s is %s").formatted(serviceId, orchStatus));
                if (ACTIVATE.equalsIgnoreCase(operationType) && "deactivated".equalsIgnoreCase(orchStatus)) {
                    si.get().setOrchestrationStatus("activated");
                    client.update(uri, si.get());
                } else if (DEACTIVATE.equalsIgnoreCase(operationType) && "activated".equalsIgnoreCase(orchStatus)) {
                    si.get().setOrchestrationStatus("deactivated");
                    client.update(uri, si.get());
                }
            }
        } catch (Exception e) {
            logger.info("Service is already in active state");
            String msg = "Service is already in active state, " + e.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(("%s Exit updateOrchStatus : %s").formatted(prefix, serviceId));
    }

    public void prepareUpdateJobStatus(DelegateExecution execution, String status, String progress,
            String statusDescription) {
        logger.debug(("%s Start prepareUpdateJobStatus : %s").formatted(prefix, statusDescription));
        String nssiId = value(execution, "anNssiId");
        String jobId = value(execution, "jobId");
        String nsiId = value(execution, "nsiId");

        String modelUuid = anNssmfUtils.getModelUuid(execution, nssiId);
        String operationType = value(execution, "operationType");

        ResourceOperationStatus roStatus = new ResourceOperationStatus();
        roStatus.setServiceId(nsiId);
        roStatus.setOperationId(jobId);
        roStatus.setResourceTemplateUUID(modelUuid);
        roStatus.setResourceInstanceID(nssiId);
        roStatus.setOperType(operationType);
        roStatus.setProgress(progress);
        roStatus.setStatus(status);
        roStatus.setStatusDescription(statusDescription);
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, roStatus);
        logger.debug(("%s Exit prepareUpdateJobStatus : %s").formatted(prefix, statusDescription));
    }

    /**
     * Fetches a collection of service instances with the specific role and maps it based on workload context
     * (AN-NF,TN-FH,TN-MH)
     *
     * @param execution
     * @param role - nssi/slice profile instance
     * @param key - NSSI/Sliceprofile corresponding to instanceId
     * @param instanceId - id to which the related list to be found
     * @return
     */
    private Map<String, ServiceInstance> getRelatedInstancesByRole(DelegateExecution execution, String role, String key,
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
            execution.setVariable(key, si.get());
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

    private ServiceInstance getInstanceByWorkloadContext(Map<String, ServiceInstance> instances,
            String workloadContext) {
        ServiceInstance instance = instances.get(workloadContext);
        if (instance == null) {
            throw unsupportedNumericBpmnError();
        }
        return instance;
    }

    private String getInstanceIdByWorkloadContext(Map<String, ServiceInstance> instances, String workloadContext) {
        String instanceId = instances.get(workloadContext).getServiceInstanceId();
        if (instanceId == null) {
            throw unsupportedNumericBpmnError();
        }
        return instanceId;
    }

    private static IllegalArgumentException unsupportedNumericBpmnError() {
        // The legacy Integer argument failed constructor resolution before a BPMN error could be raised.
        return new IllegalArgumentException(
                "Could not find matching constructor for: " + BpmnError.class.getName() + "(Integer, String)");
    }

    /**
     * Method to handle deallocation of RAN NSSI constituents(TN_FH/TN_MH)
     *
     * @param execution
     * @param serviceFunction - TN_FH/TN_MH
     * @return
     */
    private String buildTNActivateNssiRequest(DelegateExecution execution, String serviceFunction) {
        logger.debug(("%s Exit buildTNActivateNssiRequest : %s").formatted(prefix, serviceFunction));
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");
        Map<String, ServiceInstance> relatedNssis = relatedInstances(execution, "relatedNssis");

        String nsiId = value(execution, "nsiId");
        List<String> sNssaiList = (List<String>) execution.getVariable("sNssaiList");

        ServiceInstance tnNssi = relatedNssis.get(serviceFunction);
        String nssiId = tnNssi.getServiceInstanceId();

        Map<String, ServiceInstance> relatedSPs = relatedInstances(execution, "relatedSPs");

        ActDeActNssi actDeactNssi = new ActDeActNssi();
        actDeactNssi.setNssiId(nssiId);
        actDeactNssi.setNsiId(nsiId);
        actDeactNssi.setSliceProfileId(relatedSPs.get(serviceFunction).getServiceInstanceId());
        actDeactNssi.setSnssaiList(sNssaiList);

        JsonObject esrInfo = new JsonObject();
        esrInfo.addProperty("networkType", "tn");
        esrInfo.addProperty("vendor", VENDOR_ONAP);

        ServiceInfo serviceInfo = new ServiceInfo();
        serviceInfo.setServiceInvariantUuid(tnNssi.getModelInvariantId());
        serviceInfo.setServiceUuid(tnNssi.getModelVersionId());
        serviceInfo.setGlobalSubscriberId(globalSubscriberId);
        serviceInfo.setSubscriptionServiceType(subscriptionServiceType);
        serviceInfo.setNssiId(nssiId);

        JsonObject json = new JsonObject();
        Gson jsonConverter = new Gson();
        json.add("actDeActNssi", jsonConverter.toJsonTree(actDeactNssi));
        json.add("esrInfo", esrInfo);
        json.add("serviceInfo", jsonConverter.toJsonTree(serviceInfo));
        return json.toString();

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

    public AnNssmfUtils getAnNssmfUtils() {
        return anNssmfUtils;
    }

    public void setAnNssmfUtils(AnNssmfUtils anNssmfUtils) {
        this.anNssmfUtils = anNssmfUtils;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ServiceInstance> relatedInstances(DelegateExecution execution, String name) {
        return (Map<String, ServiceInstance>) execution.getVariable(name);
    }

    public static final class GetRelatedInstances implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().getRelatedInstances(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().preProcessRequest(execution);
        }
    }

    public static final class GetSPOrchStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().getSPOrchStatus(execution);
        }
    }

    public static final class GetAnNfSPOrchStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().getAnNfSPOrchStatus(execution);
        }
    }

    public static final class PrepareSdnrActivationRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().prepareSdnrActivationRequest(execution);
        }
    }

    public static final class ProcessSdnrResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoActivateAccessNSSI().processSdnrResponse(execution);
        }
    }

    public static final class ReportRanNfProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().prepareUpdateJobStatus(execution, "processing", "40",
                    "AN NF NSSI activation completed");
        }
    }

    public static final class ReportActivationFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().prepareUpdateJobStatus(execution, "failed", "0", "AN NSSI activation Failed");
        }
    }

    public static final class UpdateAnNfStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().updateAnNfStatus(execution);
        }
    }

    public static final class GetTnFhSPOrchStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().getTnFhSPOrchStatus(execution);
        }
    }

    public static final class DoTnFhNssiActivation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoActivateAccessNSSI().doTnFhNssiActivation(execution);
        }
    }

    public static final class PrepareTnFhJobQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().prepareQueryJobStatus(execution, value(execution, "TN_FH_jobId"), "tn",
                    value(execution, "tnFhNssiId"));
        }
    }

    public static final class ValidateJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().validateJobStatus(execution, value(execution, "tn_responseDescriptor"));
        }
    }

    public static final class ReportTnFhProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().prepareUpdateJobStatus(execution, "processing", "60",
                    "TN FH NSSI activation completed");
        }
    }

    public static final class GetTnMhSPOrchStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().getTnMhSPOrchStatus(execution);
        }
    }

    public static final class DoTnMhNssiActivation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoActivateAccessNSSI().doTnMhNssiActivation(execution);
        }
    }

    public static final class PrepareTnMhJobQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().prepareQueryJobStatus(execution, value(execution, "TN_MH_jobId"), "tn",
                    value(execution, "tnMhNssiId"));
        }
    }

    public static final class ReportTnMhProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().prepareUpdateJobStatus(execution, "processing", "80",
                    "TN MH NSSI activation completed");
        }
    }

    public static final class UpdateTNFHStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().updateTNFHStatus(execution);
        }
    }

    public static final class UpdateTNMHStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().updateTNMHStatus(execution);
        }
    }

    public static final class UpdateANStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().updateANStatus(execution);
        }
    }

    public static final class ReportActivationComplete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoActivateAccessNSSI().prepareUpdateJobStatus(execution, "finished", "100",
                    "AN NSSI activation completed");
        }
    }
}
