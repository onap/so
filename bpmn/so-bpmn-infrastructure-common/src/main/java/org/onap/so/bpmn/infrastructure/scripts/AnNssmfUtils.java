/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ # Copyright (c) 2020, Wipro Limited.
 * Modifications Copyright (C) 2026 Deutsche Telekom AG. # # Licensed under the Apache License, Version 2.0 (the
 * "License") # you may not use this file except in compliance with the License. # You may obtain a copy of the License
 * at # # http://www.apache.org/licenses/LICENSE-2.0 # # Unless required by applicable law or agreed to in writing,
 * software # distributed under the License is distributed on an "AS IS" BASIS, # WITHOUT WARRANTIES OR CONDITIONS OF
 * ANY KIND, either express or implied. # See the License for the specific language governing permissions and #
 * limitations under the License. ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.infrastructure.scripts;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import groovy.lang.MissingMethodException;
import jakarta.ws.rs.NotFoundException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.codehaus.groovy.runtime.typehandling.DefaultTypeTransformation;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aai.domain.yang.SliceProfile;
import org.onap.aai.domain.yang.SliceProfiles;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.beans.nsmf.DeAllocateNssi;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AnNssmfUtils {

    private static final Logger logger = LoggerFactory.getLogger(AnNssmfUtils.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    public String buildSelectRANNSSIRequest(String requestId, String messageType, String UUID, String invariantUUID,
            String name, Map<String, Object> profileInfo, List<String> nsstInfoList, JsonArray capabilitiesList,
            Boolean preferReuse) {

        String transactionId = requestId;
        logger.debug("transactionId is: " + transactionId);
        String correlator = requestId;
        String callbackUrl = UrnPropertiesReader.getVariable("mso.adapters.oof.callback.endpoint") + "/" + messageType
                + "/" + correlator;
        String profileJson = writeJson(profileInfo);
        writeJson(nsstInfoList);

        JsonObject requestInfo = new JsonObject();
        requestInfo.addProperty("transactionId", transactionId);
        requestInfo.addProperty("requestId", requestId);
        requestInfo.addProperty("callbackUrl", callbackUrl);
        requestInfo.addProperty("sourceId", "SO");
        requestInfo.addProperty("timeout", 600);
        requestInfo.addProperty("numSolutions", 1);

        JsonObject ranNsstInfo = new JsonObject();
        ranNsstInfo.addProperty("UUID", UUID);
        ranNsstInfo.addProperty("invariantUUID", invariantUUID);
        ranNsstInfo.addProperty("name", name);

        JsonObject json = new JsonObject();
        json.add("requestInfo", requestInfo);
        json.add("NSTInfo", ranNsstInfo);
        json.add("serviceProfile", jsonObject(profileJson));

        json.add("subnetCapabilities", capabilitiesList);
        json.addProperty("preferReuse", preferReuse);

        return json.toString();
    }

    public String buildCreateTNNSSMFSubnetCapabilityRequest() {
        JsonObject esrInfo = new JsonObject();
        esrInfo.addProperty("networkType", "tn");
        esrInfo.addProperty("vendor", "ONAP_internal");

        JsonArray subnetTypes = new JsonArray();
        subnetTypes.add("TN_FH");
        subnetTypes.add("TN_MH");
        JsonObject response = new JsonObject();
        JsonObject subnetTypesObj = new JsonObject();
        subnetTypesObj.add("subnetTypes", subnetTypes);
        response.add("subnetCapabilityQuery", subnetTypesObj);
        response.add("esrInfo", esrInfo);
        return response.toString();
    }

    public String buildCreateANNFNSSMFSubnetCapabilityRequest() {
        JsonObject esrInfo = new JsonObject();
        esrInfo.addProperty("networkType", "an");
        esrInfo.addProperty("vendor", "ONAP_internal");

        JsonArray subnetTypes = new JsonArray();
        subnetTypes.add("AN_NF");
        JsonObject response = new JsonObject();
        JsonObject subnetTypesObj = new JsonObject();
        subnetTypesObj.add("subnetTypes", subnetTypes);
        response.add("subnetCapabilityQuery", subnetTypesObj);
        response.add("esrInfo", esrInfo);
        return response.toString();
    }

    public void createDomainWiseSliceProfiles(List<String> ranConstituentSliceProfiles, DelegateExecution execution) {
        if (ranConstituentSliceProfiles == null) {
            return;
        }

        for (String profile : ranConstituentSliceProfiles) {
            String domainType = jsonUtil.getJsonValue(profile, "domainType");
            switch (Objects.toString(domainType, "")) {
                case "AN_NF":
                    execution.setVariable("ranNfSliceProfile", profile);
                    break;
                case "TN_FH":
                    execution.setVariable("tnFhSliceProfile", profile);
                    break;
                case "TN_MH":
                    execution.setVariable("tnMhSliceProfile", profile);
                    break;
                default:
                    logger.debug("No expected match found for current domainType");
                    logger.error("No expected match found for current domainType " + domainType);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 1000,
                            "No expected match found for current domainType " + domainType);
            }

        }
    }

    public void createSliceProfilesInAai(DelegateExecution execution) {

        if (DefaultTypeTransformation.castToBoolean(execution.getVariable("IsRANNfAlonePresent"))) {
            ServiceInstance ANNF_sliceProfileInstance = new ServiceInstance();
            String ANNF_sliceProfileInstanceId = UUID.randomUUID().toString();
            String ANNF_sliceProfileId = UUID.randomUUID().toString();
            execution.setVariable("ANNF_sliceProfileInstanceId", ANNF_sliceProfileInstanceId);
            execution.setVariable("ANNF_sliceProfileId", ANNF_sliceProfileId);
            SliceProfiles ANNF_SliceProfiles = new SliceProfiles();
            SliceProfile ANNF_SliceProfile = createSliceProfile("AN_NF", execution);
            ANNF_SliceProfiles.getSliceProfile().add(ANNF_SliceProfile);
            logger.debug("sliceProfiles : 1. " + ANNF_SliceProfiles.toString());

            ANNF_sliceProfileInstance.setServiceInstanceId(ANNF_sliceProfileInstanceId);
            String sliceInstanceName = "sliceprofile_" + ANNF_sliceProfileId;
            ANNF_sliceProfileInstance.setServiceInstanceName(sliceInstanceName);
            String serviceType = variable(execution, "sst");
            ANNF_sliceProfileInstance.setServiceType(serviceType);
            String serviceStatus = "deactivated";
            ANNF_sliceProfileInstance.setOrchestrationStatus(serviceStatus);
            String serviceInstanceLocationid =
                    jsonUtil.getJsonValue(variable(execution, "ranNfSliceProfile"), "pLMNIdList");
            ANNF_sliceProfileInstance
                    .setServiceInstanceLocationId(jsonUtil.StringArrayToList(serviceInstanceLocationid).get(0));
            String serviceRole = "slice-profile-instance";
            ANNF_sliceProfileInstance.setServiceRole(serviceRole);
            List<String> snssaiList = jsonUtil.StringArrayToList(variable(execution, "snssaiList"));
            String snssai = snssaiList.get(0);
            ANNF_sliceProfileInstance.setEnvironmentContext(snssai);
            ANNF_sliceProfileInstance.setWorkloadContext("AN_NF");
            ANNF_sliceProfileInstance.setSliceProfiles(ANNF_SliceProfiles);
            String serviceFunctionAnnf =
                    jsonUtil.getJsonValue(variable(execution, "ranNfSliceProfile"), "resourceSharingLevel");
            ANNF_sliceProfileInstance.setServiceFunction(serviceFunctionAnnf);
            logger.debug("completed ANNF sliceprofileinstance build : " + ANNF_sliceProfileInstance.toString());
            String msg = "";
            try {

                AAIResourcesClient client = new AAIResourcesClient();
                AAIResourceUri sliceProfileUri = AAIUriFactory.createResourceUri(
                        AAIFluentTypeBuilder.business().customer(variable(execution, "globalSubscriberId"))
                                .serviceSubscription(variable(execution, "subscriptionServiceType"))
                                .serviceInstance(ANNF_sliceProfileInstanceId));
                client.create(sliceProfileUri, ANNF_sliceProfileInstance);
            } catch (BpmnError e) {
                throw e;
            } catch (Exception ex) {
                msg = "Exception in AnNssmfUtils.createSliceProfilesInAai " + ex.getMessage();
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }
        } else {
            ServiceInstance ANNF_sliceProfileInstance = new ServiceInstance();
            ServiceInstance TNFH_sliceProfileInstance = new ServiceInstance();
            ServiceInstance TNMH_sliceProfileInstance = new ServiceInstance();

            String ANNF_sliceProfileInstanceId = UUID.randomUUID().toString();
            String ANNF_sliceProfileId = UUID.randomUUID().toString();
            String TNFH_sliceProfileInstanceId = UUID.randomUUID().toString();
            String TNFH_sliceProfileId = UUID.randomUUID().toString();
            String TNMH_sliceProfileInstanceId = UUID.randomUUID().toString();
            String TNMH_sliceProfileId = UUID.randomUUID().toString();
            execution.setVariable("ANNF_sliceProfileInstanceId", ANNF_sliceProfileInstanceId);
            execution.setVariable("ANNF_sliceProfileId", ANNF_sliceProfileId);
            execution.setVariable("TNFH_sliceProfileInstanceId", TNFH_sliceProfileInstanceId);
            execution.setVariable("TNFH_sliceProfileId", TNFH_sliceProfileId);
            execution.setVariable("TNMH_sliceProfileInstanceId", TNMH_sliceProfileInstanceId);
            execution.setVariable("TNMH_sliceProfileId", TNMH_sliceProfileId);

            SliceProfiles ANNF_SliceProfiles = new SliceProfiles();
            SliceProfiles TNFH_SliceProfiles = new SliceProfiles();
            SliceProfiles TNMH_SliceProfiles = new SliceProfiles();
            SliceProfile ANNF_SliceProfile = new SliceProfile();
            SliceProfile TNFH_SliceProfile = new SliceProfile();
            SliceProfile TNMH_SliceProfile = new SliceProfile();
            ANNF_SliceProfile = createSliceProfile("AN_NF", execution);
            TNFH_SliceProfile = createSliceProfile("TN_FH", execution);
            TNMH_SliceProfile = createSliceProfile("TN_MH", execution);

            ANNF_SliceProfiles.getSliceProfile().add(ANNF_SliceProfile);
            TNFH_SliceProfiles.getSliceProfile().add(TNFH_SliceProfile);
            TNMH_SliceProfiles.getSliceProfile().add(TNMH_SliceProfile);

            logger.debug("sliceProfiles : 1. " + ANNF_SliceProfiles.toString() + "\n 2. "
                    + TNFH_SliceProfiles.toString() + "\n 3. " + TNMH_SliceProfiles.toString());

            ANNF_sliceProfileInstance.setServiceInstanceId(ANNF_sliceProfileInstanceId);
            String sliceInstanceName = "sliceprofile_" + ANNF_sliceProfileId;
            ANNF_sliceProfileInstance.setServiceInstanceName(sliceInstanceName);
            String serviceType = jsonUtil.getJsonValue(variable(execution, "ranNfSliceProfile"), "sST");
            ANNF_sliceProfileInstance.setServiceType(serviceType);
            String serviceStatus = "deactivated";
            ANNF_sliceProfileInstance.setOrchestrationStatus(serviceStatus);
            String serviceInstanceLocationid =
                    jsonUtil.getJsonValue(variable(execution, "ranNfSliceProfile"), "pLMNIdList");
            ANNF_sliceProfileInstance
                    .setServiceInstanceLocationId(jsonUtil.StringArrayToList(serviceInstanceLocationid).get(0));
            String serviceRole = "slice-profile-instance";
            ANNF_sliceProfileInstance.setServiceRole(serviceRole);
            List<String> snssaiList = jsonUtil.StringArrayToList(variable(execution, "snssaiList"));
            String snssai = snssaiList.get(0);
            ANNF_sliceProfileInstance.setEnvironmentContext(snssai);
            ANNF_sliceProfileInstance.setWorkloadContext("AN_NF");
            ANNF_sliceProfileInstance.setSliceProfiles(ANNF_SliceProfiles);
            String serviceFunctionAnnf =
                    jsonUtil.getJsonValue(variable(execution, "ranNfSliceProfile"), "resourceSharingLevel");
            ANNF_sliceProfileInstance.setServiceFunction(serviceFunctionAnnf);
            logger.debug("completed ANNF sliceprofileinstance build :  " + ANNF_sliceProfileInstance.toString());

            TNFH_sliceProfileInstance.setServiceInstanceId(TNFH_sliceProfileInstanceId);
            sliceInstanceName = "sliceprofile_" + TNFH_sliceProfileId;
            TNFH_sliceProfileInstance.setServiceInstanceName(sliceInstanceName);
            serviceType = jsonUtil.getJsonValue(variable(execution, "tnFhSliceProfile"), "sST");
            TNFH_sliceProfileInstance.setServiceType(serviceType);
            TNFH_sliceProfileInstance.setOrchestrationStatus(serviceStatus);
            serviceInstanceLocationid = jsonUtil.getJsonValue(variable(execution, "tnFhSliceProfile"), "pLMNIdList");
            TNFH_sliceProfileInstance
                    .setServiceInstanceLocationId(jsonUtil.StringArrayToList(serviceInstanceLocationid).get(0));
            TNFH_sliceProfileInstance.setServiceRole(serviceRole);
            TNFH_sliceProfileInstance.setEnvironmentContext(snssai);
            TNFH_sliceProfileInstance.setWorkloadContext("TN_FH");
            TNFH_sliceProfileInstance.setSliceProfiles(TNFH_SliceProfiles);
            String serviceFunctionTnFH =
                    jsonUtil.getJsonValue(variable(execution, "tnFhSliceProfile"), "resourceSharingLevel");
            TNFH_sliceProfileInstance.setServiceFunction(serviceFunctionTnFH);
            logger.debug("completed TNFH sliceprofileinstance build :   " + TNFH_sliceProfileInstance);

            TNMH_sliceProfileInstance.setServiceInstanceId(TNMH_sliceProfileInstanceId);
            sliceInstanceName = "sliceprofile_" + TNMH_sliceProfileId;
            TNMH_sliceProfileInstance.setServiceInstanceName(sliceInstanceName);
            serviceType = jsonUtil.getJsonValue(variable(execution, "tnMhSliceProfile"), "sST");
            TNMH_sliceProfileInstance.setServiceType(serviceType);
            TNMH_sliceProfileInstance.setOrchestrationStatus(serviceStatus);
            serviceInstanceLocationid = jsonUtil.getJsonValue(variable(execution, "tnMhSliceProfile"), "pLMNIdList");
            TNMH_sliceProfileInstance
                    .setServiceInstanceLocationId(jsonUtil.StringArrayToList(serviceInstanceLocationid).get(0));
            TNMH_sliceProfileInstance.setServiceRole(serviceRole);
            TNMH_sliceProfileInstance.setEnvironmentContext(snssai);
            TNMH_sliceProfileInstance.setWorkloadContext("TN_MH");
            TNMH_sliceProfileInstance.setSliceProfiles(TNMH_SliceProfiles);
            String serviceFunctionTnMH =
                    jsonUtil.getJsonValue(variable(execution, "tnMhSliceProfile"), "resourceSharingLevel");
            TNMH_sliceProfileInstance.setServiceFunction(serviceFunctionTnMH);
            logger.debug("completed TNMH sliceprofileinstance build :   " + TNMH_sliceProfileInstance);

            String msg = "";
            try {

                AAIResourcesClient client = new AAIResourcesClient();
                AAIResourceUri sliceProfileUri = AAIUriFactory.createResourceUri(
                        AAIFluentTypeBuilder.business().customer(variable(execution, "globalSubscriberId"))
                                .serviceSubscription(variable(execution, "subscriptionServiceType"))
                                .serviceInstance(ANNF_sliceProfileInstanceId));
                client.create(sliceProfileUri, ANNF_sliceProfileInstance);

                AAIResourceUri sliceProfileUri1 = AAIUriFactory.createResourceUri(
                        AAIFluentTypeBuilder.business().customer(variable(execution, "globalSubscriberId"))
                                .serviceSubscription(variable(execution, "subscriptionServiceType"))
                                .serviceInstance(TNFH_sliceProfileInstanceId));
                client.create(sliceProfileUri1, TNFH_sliceProfileInstance);

                AAIResourceUri sliceProfileUri2 = AAIUriFactory.createResourceUri(
                        AAIFluentTypeBuilder.business().customer(variable(execution, "globalSubscriberId"))
                                .serviceSubscription(variable(execution, "subscriptionServiceType"))
                                .serviceInstance(TNMH_sliceProfileInstanceId));
                client.create(sliceProfileUri2, TNMH_sliceProfileInstance);

            } catch (BpmnError e) {
                throw e;
            } catch (Exception ex) {
                msg = "Exception in AnNssmfUtils.createSliceProfilesInAai " + ex.getMessage();
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }
        }

    }

    private SliceProfile createSliceProfile(String domainType, DelegateExecution execution) {

        SliceProfile result = new SliceProfile();
        Map<String, Object> profile;
        switch (Objects.toString(domainType, "")) {
            case "AN_NF":
                profile = readProfile(variable(execution, "ranNfSliceProfile"));
                result.setJitter(integer(profile.get("jitter")));
                result.setLatency(integer(profile.get("latency")));
                result.setMaxBandwidth(integer(profile.get("maxbandwidth")));
                result.setResourceSharingLevel(string(profile.get("resourceSharingLevel")));
                result.setUeMobilityLevel(string(profile.get("uEMobilityLevel")));
                // Preserve the legacy profile failure when the loaded inventory model lacks this setter.
                InvokerHelper.invokeMethod(result, "setMaxNumberOfUEs", new Object[] {profile.get("maxNumberofUEs")});
                result.setActivityFactor(integer(profile.get("activityFactor")));
                result.setCoverageAreaTAList(InvokerHelper.toString(profile.get("coverageAreaTAList")));
                result.setExpDataRateDL(integer(profile.get("expDataRateDL")));
                result.setExpDataRateUL(integer(profile.get("expDataRateUL")));
                result.setSurvivalTime(
                        (Float) DefaultTypeTransformation.castToType(profile.get("survivalTime"), Float.class));
                result.setMaxNumberOfPDUSession(integer(profile.get("maxNumberofPDUSession")));
                result.setAreaTrafficCapDL(integer(profile.get("areaTrafficCapDL")));
                result.setAreaTrafficCapUL(integer(profile.get("areaTrafficCapUL")));
                result.setOverallUserDensity(integer(profile.get("overallUserDensity")));
                result.setTransferIntervalTarget(string(profile.get("transferIntervalTarget")));
                result.setExpDataRate(integer(profile.get("expDataRate")));
                result.setProfileId(variable(execution, "ANNF_sliceProfileId"));
                break;
            case "TN_FH":
                profile = readProfile(variable(execution, "tnFhSliceProfile"));
                result.setJitter(integer(profile.get("jitter")));
                result.setLatency(integer(profile.get("latency")));
                result.setMaxBandwidth(integer(profile.get("maxbandwidth")));
                result.setResourceSharingLevel(string(profile.get("resourceSharingLevel")));
                result.setProfileId(variable(execution, "TNFH_sliceProfileId"));
                break;
            case "TN_MH":
                profile = readProfile(variable(execution, "tnMhSliceProfile"));
                result.setJitter(integer(profile.get("jitter")));
                result.setLatency(integer(profile.get("latency")));
                result.setMaxBandwidth(integer(profile.get("maxbandwidth")));
                result.setResourceSharingLevel(string(profile.get("resourceSharingLevel")));
                result.setProfileId(variable(execution, "TNMH_sliceProfileId"));
                break;
            default:
                logger.debug("No expected match found for current domainType");
                logger.error("No expected match found for current domainType " + domainType);
                exceptionUtil.buildAndThrowWorkflowException(execution, 1000,
                        "No expected match found for current domainType " + domainType);
        }
        return result;
    }

    /**
     * create relationship in AAI
     */
    public void createRelationShipInAAI(DelegateExecution execution, Relationship relationship, String instanceId) {
        logger.debug("createRelationShipInAAI Start");
        String msg;
        AAIResourcesClient client = new AAIResourcesClient();
        try {
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(variable(execution, "globalSubscriberId"))
                    .serviceSubscription(variable(execution, "subscriptionServiceType")).serviceInstance(instanceId))
                    .relationshipAPI();
            client.create(uri, relationship);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in AN NSSMF Utils : CreateRelationShipInAAI. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug("createRelationShipInAAI Exit");

    }

    public void processRanNfModifyRsp(DelegateExecution execution) {
        String status = variable(execution, "ranNfStatus");
        if ("success".equals(status)) {
            logger.debug("completed Ran NF NSSI modification ... proceeding with the flow");
        } else {
            logger.error("failed to modify ran Nf nssi");
            exceptionUtil.buildAndThrowWorkflowException(execution, 1000, "modify ran nf nssi not successfull");
        }
    }

    public String buildCreateNSSMFRequest(DelegateExecution execution, String domainType, String action) {
        JsonObject esrInfo = new JsonObject();
        esrInfo.addProperty("networkType", "tn");
        esrInfo.addProperty("vendor", "ONAP_internal");
        JsonObject response = new JsonObject();
        JsonObject allocateTnNssi = new JsonObject();
        JsonObject serviceInfo = new JsonObject();
        JsonArray transportSliceNetworksList = new JsonArray();
        JsonArray connectionLinksList = new JsonArray();
        JsonObject connectionLinks = new JsonObject();
        Gson jsonConverter = new Gson();
        String TNFH_nssiInstanceId = UUID.randomUUID().toString();
        String TNMH_nssiInstanceId = UUID.randomUUID().toString();

        if ("allocate".equals(action)) {
            JsonObject endpoints = new JsonObject();
            if ("TN_FH".equals(domainType)) {
                addProperty(serviceInfo, "serviceInvariantUuid", execution.getVariable("TNFH_modelInvariantUuid"));
                addProperty(serviceInfo, "serviceUuid", execution.getVariable("TNFH_modelUuid"));
                serviceInfo.addProperty("nssiName", "nssi_tn_fh_" + TNFH_nssiInstanceId);
                addProperty(serviceInfo, "sst", execution.getVariable("sst"));
                addProperty(allocateTnNssi, "nsstId", execution.getVariable("TNFH_modelUuid"));
                addProperty(allocateTnNssi, "nssiName", execution.getVariable("TNFH_modelName"));
                Map<String, Object> sliceProfile = readProfile(variable(execution, "tnFhSliceProfile"));
                sliceProfile.put("sliceProfileId", execution.getVariable("TNFH_sliceProfileInstanceId"));
                allocateTnNssi.add("sliceProfile", jsonConverter.toJsonTree(sliceProfile));
                addProperty(endpoints, "transportEndpointA", execution.getVariable("tranportEp_ID_RU"));
                addProperty(endpoints, "transportEndpointB", execution.getVariable("tranportEp_ID_DUIN"));
                connectionLinksList.add(endpoints);
            } else if ("TN_MH".equals(domainType)) {
                addProperty(serviceInfo, "serviceInvariantUuid", execution.getVariable("TNMH_modelInvariantUuid"));
                addProperty(serviceInfo, "serviceUuid", execution.getVariable("TNMH_modelUuid"));
                serviceInfo.addProperty("nssiName", "nssi_tn_mh_" + TNMH_nssiInstanceId);
                addProperty(serviceInfo, "sst", execution.getVariable("sst"));
                addProperty(allocateTnNssi, "nsstId", execution.getVariable("TNMH_modelUuid"));
                addProperty(allocateTnNssi, "nssiName", execution.getVariable("TNMH_modelName"));
                Map<String, Object> sliceProfile = readProfile(variable(execution, "tnMhSliceProfile"));
                sliceProfile.put("sliceProfileId", execution.getVariable("TNMH_sliceProfileInstanceId"));
                allocateTnNssi.add("sliceProfile", jsonConverter.toJsonTree(sliceProfile));
                addProperty(endpoints, "transportEndpointA", execution.getVariable("tranportEp_ID_DUEG"));
                addProperty(endpoints, "transportEndpointB", execution.getVariable("tranportEp_ID_CUIN"));
                connectionLinksList.add(endpoints);
            }
        } else if ("modify-allocate".equals(action)) {
            JsonObject endpoints = new JsonObject();
            if ("TN_FH".equals(domainType)) {
                addProperty(allocateTnNssi, "nssiName", execution.getVariable("TNFH_nssiName"));
                addProperty(allocateTnNssi, "sliceProfileId", execution.getVariable("TNFH_sliceProfileInstanceId"));
                addProperty(allocateTnNssi, "nssiId", execution.getVariable("TNFH_NSSI"));
                addProperty(serviceInfo, "nssiId", execution.getVariable("TNFH_NSSI"));
                addProperty(serviceInfo, "nssiName", execution.getVariable("TNFH_nssiName"));
                Map<String, Object> sliceProfile = readProfile(variable(execution, "tnFhSliceProfile"));
                sliceProfile.put("sliceProfileId", execution.getVariable("TNFH_sliceProfileInstanceId"));
                allocateTnNssi.add("sliceProfile", jsonConverter.toJsonTree(sliceProfile));
                addProperty(endpoints, "transportEndpointA", execution.getVariable("tranportEp_ID_RU"));
                addProperty(endpoints, "transportEndpointB", execution.getVariable("tranportEp_ID_DUIN"));
                connectionLinksList.add(endpoints);
            } else if ("TN_MH".equals(domainType)) {
                addProperty(allocateTnNssi, "nssiName", execution.getVariable("TNMH_nssiName"));
                addProperty(allocateTnNssi, "sliceProfileId", execution.getVariable("TNMH_sliceProfileInstanceId"));
                addProperty(allocateTnNssi, "nssiId", execution.getVariable("TNMH_NSSI"));
                addProperty(serviceInfo, "nssiId", execution.getVariable("TNMH_NSSI"));
                addProperty(serviceInfo, "nssiName", execution.getVariable("TNMH_nssiName"));
                Map<String, Object> sliceProfile = readProfile(variable(execution, "tnMhSliceProfile"));
                sliceProfile.put("sliceProfileId", execution.getVariable("TNMH_sliceProfileInstanceId"));
                allocateTnNssi.add("sliceProfile", jsonConverter.toJsonTree(sliceProfile));
                addProperty(endpoints, "transportEndpointA", execution.getVariable("tranportEp_ID_DUEG"));
                addProperty(endpoints, "transportEndpointB", execution.getVariable("tranportEp_ID_CUIN"));
                connectionLinksList.add(endpoints);
            }
        }

        connectionLinks.add("connectionLinks", connectionLinksList);
        transportSliceNetworksList.add(connectionLinks);
        allocateTnNssi.add("transportSliceNetworks", transportSliceNetworksList);

        String nsiInfo = jsonUtil.getJsonValue(variable(execution, "sliceParams"), "nsiInfo");
        allocateTnNssi.add("nsiInfo", jsonObject(nsiInfo));
        allocateTnNssi.addProperty("scriptName", "TN1");
        addProperty(serviceInfo, "nsiId", execution.getVariable("nsiId"));
        addProperty(serviceInfo, "globalSubscriberId", execution.getVariable("globalSubscriberId"));
        addProperty(serviceInfo, "subscriptionServiceType", execution.getVariable("subscriptionServiceType"));
        response.add("esrInfo", esrInfo);
        response.add("serviceInfo", serviceInfo);
        response.add("allocateTnNssi", allocateTnNssi);
        return response.toString();
    }

    @SuppressWarnings("unchecked")
    public String buildDeallocateNssiRequest(DelegateExecution execution, String domainType) {
        String globalSubscriberId = variable(execution, "globalSubscriberId");
        String subscriptionServiceType = variable(execution, "subscriptionServiceType");

        List<String> sNssaiList = (List<String>) execution.getVariable("snssaiList");

        DeAllocateNssi deallocateNssi = new DeAllocateNssi();
        deallocateNssi.setNsiId(variable(execution, "nsiId"));
        deallocateNssi.setScriptName("TN1");
        deallocateNssi.setSnssaiList(sNssaiList);
        deallocateNssi.setTerminateNssiOption(0);

        JsonObject esrInfo = new JsonObject();
        esrInfo.addProperty("networkType", "tn");
        esrInfo.addProperty("vendor", "ONAP_internal");

        JsonObject serviceInfo = new JsonObject();
        serviceInfo.addProperty("globalSubscriberId", globalSubscriberId);
        serviceInfo.addProperty("subscriptionServiceType", subscriptionServiceType);
        serviceInfo.addProperty("modifyAction", true);

        if ("TN_FH".equals(domainType)) {
            deallocateNssi.setNssiId(variable(execution, "TNFH_NSSI"));
            deallocateNssi.setSliceProfileId(variable(execution, "TNFH_sliceProfileInstanceId"));
            serviceInfo.addProperty("nssiId", variable(execution, "TNFH_NSSI"));
        } else if ("TN_MH".equals(domainType)) {
            deallocateNssi.setNssiId(variable(execution, "TNMH_NSSI"));
            deallocateNssi.setSliceProfileId(variable(execution, "TNMH_sliceProfileInstanceId"));
            serviceInfo.addProperty("nssiId", variable(execution, "TNMH_NSSI"));
        }

        JsonObject json = new JsonObject();
        Gson jsonConverter = new Gson();
        json.add("deAllocateNssi", jsonConverter.toJsonTree(deallocateNssi));
        json.add("esrInfo", esrInfo);
        json.add("serviceInfo", serviceInfo);
        return json.toString();

    }

    public String getModelUuid(DelegateExecution execution, String instanceId) {
        String globalSubscriberId = variable(execution, "globalSubscriberId");
        String subscriptionServiceType = variable(execution, "subscriptionServiceType");
        ServiceInstance serviceInstance = new ServiceInstance();
        AAIResourcesClient client = new AAIResourcesClient();
        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType).serviceInstance(instanceId));
        if (!client.exists(uri)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Service Instance was not found in aai : " + instanceId);
        }
        AAIResultWrapper wrapper = client.get(uri, NotFoundException.class);
        Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);

        if (si.isPresent()) {
            serviceInstance = si.get();
        }
        return serviceInstance.getModelVersionId();
    }

    private static JsonObject jsonObject(String json) {
        return (JsonObject) DefaultTypeTransformation.castToType(JsonParser.parseString(json), JsonObject.class);
    }

    private static String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return ExceptionUtils.rethrow(e);
        }
    }

    private static Map<String, Object> readProfile(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (JsonProcessingException e) {
            return ExceptionUtils.rethrow(e);
        }
    }

    private static void addProperty(JsonObject target, String name, Object value) {
        if (value instanceof Number) {
            target.addProperty(name, (Number) value);
        } else if (value instanceof Boolean) {
            target.addProperty(name, (Boolean) value);
        } else if (value instanceof Character) {
            target.addProperty(name, (Character) value);
        } else if (value == null || value instanceof CharSequence) {
            target.addProperty(name, string(value));
        } else {
            throw new MissingMethodException("addProperty", JsonObject.class, new Object[] {name, value});
        }
    }

    private static Integer integer(Object value) {
        return (Integer) DefaultTypeTransformation.castToType(value, Integer.class);
    }

    private static String variable(DelegateExecution execution, String name) {
        return string(execution.getVariable(name));
    }

    private static String string(Object value) {
        return Objects.toString(value, null);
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
}
