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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import groovy.lang.Closure;
import jakarta.ws.rs.NotFoundException;
import java.net.MalformedURLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.codehaus.groovy.runtime.typehandling.DefaultTypeTransformation;
import org.onap.aai.domain.yang.AllottedResource;
import org.onap.aai.domain.yang.AllottedResources;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aai.domain.yang.SliceProfile;
import org.onap.aai.domain.yang.SliceProfiles;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAISimplePluralUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.so.beans.nsmf.PerfReq;
import org.onap.so.beans.nsmf.PerfReqEmbb;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.NssmfAdapterUtils;
import org.onap.so.bpmn.common.scripts.OofUtils;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.apache.commons.lang3.StringUtils.isBlank;

public class DoModifyAccessNSSI extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoModifyAccessNSSI.class);
    private static final ObjectMapper mapper = new ObjectMapper();
    private static final ObjectMapper loggerMapper;

    static {
        loggerMapper = new ObjectMapper();
        loggerMapper.enable(SerializationFeature.INDENT_OUTPUT);
        loggerMapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);
    }

    private String prefix = "MASS_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private OofUtils oofUtils = new OofUtils(this);
    private AnNssmfUtils anNssmfUtils = new AnNssmfUtils();
    private NssmfAdapterUtils nssmfAdapterUtils = new NssmfAdapterUtils(getHttpClientFactory(), jsonUtil);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + "preProcessRequest Start");
        execution.setVariable("prefix", prefix);
        execution.setVariable("startTime", System.currentTimeMillis());
        String msg;
        try {

            logger.debug("input variables : msoRequestId - " + execution.getVariable("msoRequestId")
                    + " globalSubscriberId - " + execution.getVariable("globalSubscriberId") + " serviceInstanceID - "
                    + execution.getVariable("serviceInstanceID") + " nsiId - " + execution.getVariable("nsiId")
                    + " networkType - " + execution.getVariable("networkType") + " subscriptionServiceType - "
                    + execution.getVariable("subscriptionServiceType") + " jobId - " + execution.getVariable("jobId")
                    + " sliceParams - " + execution.getVariable("sliceParams") + " servicename - "
                    + execution.getVariable("servicename"));

            String sliceParams = value(execution, "sliceParams");
            String modifyAction = jsonUtil.getJsonValue(sliceParams, "modifyAction");
            if (isBlank(modifyAction)) {
                msg = "Input modifyAction is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("modifyAction", modifyAction);
                switch (modifyAction) {
                    case "allocate":
                        execution.setVariable("isModifyallocate", true);
                        break;
                    case "deallocate":
                        execution.setVariable("isModifydeallocate", true);
                        break;
                    case "reconfigure":
                        execution.setVariable("isModifyreconfigure", true);
                        String resourceConfig = jsonUtil.getJsonValue(sliceParams, "resourceConfig");
                        execution.setVariable("additionalProperties", resourceConfig);
                        break;
                    default:
                        logger.debug("Invalid modify Action");
                        exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                                "Invalid modify Action : " + modifyAction);
                }
            }
            String modelUuid = value(execution, "modelUuid");
            if (isBlank(modelUuid)) {
                modelUuid = anNssmfUtils.getModelUuid(execution, value(execution, "serviceInstanceID"));
            }
            execution.setVariable("modelUuid", modelUuid);
            List<String> snssaiList = jsonUtil.StringArrayToList(jsonUtil.getJsonValue(sliceParams, "snssaiList"));
            String sliceProfileId = jsonUtil.getJsonValue(sliceParams, "sliceProfileId");
            if (isBlank(sliceProfileId) || (snssaiList.isEmpty())) {
                msg = "Mandatory fields are empty";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("sliceProfileId", sliceProfileId);
                execution.setVariable("snssaiList", snssaiList);
            }
            String nsiName = jsonUtil.getJsonValue(sliceParams, "nsiInfo.nsiName");
            String scriptName = jsonUtil.getJsonValue(sliceParams, "scriptName");
            execution.setVariable("nsiName", nsiName);
            execution.setVariable("scriptName", scriptName);
            execution.setVariable("job_timeout", 10);
            execution.setVariable("ranNssiPreferReuse", false);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in DoModifyAccessNSSI.preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "preProcessRequest Exit");
    }

    public void getSliceProfile(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "getSliceProfiles Start");
        String instanceId = value(execution, "sliceProfileId");
        ServiceInstance sliceProfileInstance = getServiceInstance(execution, instanceId);
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");
        SliceProfile ranSliceProfile = new SliceProfile();
        AAIResourcesClient client = new AAIResourcesClient();
        AAISimplePluralUri uri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                        .serviceSubscription(subscriptionServiceType).serviceInstance(instanceId).sliceProfiles());

        if (!client.exists(uri)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    ("Slice Profiles of service Instance was not found in aai : %s").formatted(instanceId));
        }

        AAIResultWrapper wrapper = client.get(uri, NotFoundException.class);
        Optional<SliceProfiles> si = wrapper.asBean(SliceProfiles.class);
        if (si.isPresent()) {
            ranSliceProfile = si.get().getSliceProfile().get(0);
        }

        logger.debug("RAN slice profile : {}", loggerMapper.writeValueAsString(ranSliceProfile));
        execution.setVariable("RANSliceProfile", loggerMapper.writeValueAsString(ranSliceProfile));
        execution.setVariable("ranSliceProfileInstance", sliceProfileInstance);
    }

    /*
     * Function to subnet capabilities from nssmf adapter
     */
    public void getSubnetCapabilities(DelegateExecution execution) throws MalformedURLException {
        logger.debug(prefix + "getSubnetCapabilities method start");

        String tnNssmfRequest = anNssmfUtils.buildCreateTNNSSMFSubnetCapabilityRequest();

        String urlString = "/api/rest/provMns/v1/NSS/subnetCapabilityQuery";

        String tnNssmfResponse = nssmfAdapterUtils.sendPostRequestNSSMF(execution, urlString, tnNssmfRequest);

        if (tnNssmfResponse != null) {
            String FHCapabilities = jsonUtil.getJsonValue(tnNssmfResponse, "TN_FH");
            String MHCapabilities = jsonUtil.getJsonValue(tnNssmfResponse, "TN_MH");
            execution.setVariable("FHCapabilities", FHCapabilities);
            execution.setVariable("MHCapabilities", MHCapabilities);

        } else {
            logger.error("received error message from NSSMF : " + tnNssmfResponse);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Received a Bad Sync Response from NSSMF.");
        }
        String anNssmfRequest = anNssmfUtils.buildCreateANNFNSSMFSubnetCapabilityRequest();

        String anNssmfResponse = nssmfAdapterUtils.sendPostRequestNSSMF(execution, urlString, anNssmfRequest);

        if (anNssmfResponse != null) {
            String ANNFCapabilities = jsonUtil.getJsonValue(anNssmfResponse, "AN_NF");
            execution.setVariable("ANNFCapabilities", ANNFCapabilities);

        } else {
            logger.error("received error message from NSSMF : " + anNssmfResponse);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Received a Bad Sync Response from NSSMF.");
        }
    }

    /*
     * prepare OOF request for RAN NSSI selection
     */
    public void prepareOofRequestForRanNSS(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "prepareOofRequestForRanNSS method start");

        String urlString = UrnPropertiesReader.getVariable("mso.oof.endpoint", execution);
        logger.debug("get NSSI option OOF Url: " + urlString);
        JsonParser parser = new JsonParser();

        boolean ranNssiPreferReuse =
                DefaultTypeTransformation.castToBoolean(execution.getVariable("ranNssiPreferReuse"));
        String requestId = value(execution, "msoRequestId");
        String messageType = "NSISelectionResponse";
        Map<String, Object> profileInfo =
                mapper.readValue(value(execution, "RANSliceProfile"), new TypeReference<Map<String, Object>>() {});
        ServiceInstance ranSliceProfileInstance = (ServiceInstance) execution.getVariable("ranSliceProfileInstance");
        profileInfo.put("sST", ranSliceProfileInstance.getServiceType());
        profileInfo.put("snssaiList", execution.getVariable("snssaiList"));
        profileInfo.put("pLMNIdList", Arrays.asList(ranSliceProfileInstance.getServiceInstanceLocationId()));
        profileInfo.put("uEMobilityLevel", profileInfo.get("ueMobilityLevel"));
        profileInfo.put("cSAvailabilityTarget", profileInfo.get("csAvailabilityTarget"));
        profileInfo.put("maxNumberofPDUSession", profileInfo.get("maxNumberOfPDUSession"));
        profileInfo.put("maxNumberofUEs", profileInfo.get("maxNumberOfUEs"));

        PerfReq perfReq = new PerfReq();
        List<PerfReqEmbb> perfReqEmbbs = new ArrayList<>();
        PerfReqEmbb perfReqEmbb = new PerfReqEmbb();
        perfReqEmbb.setExpDataRateDL(((Number) profileInfo.get("expDataRateDL")).intValue());
        perfReqEmbb.setExpDataRateUL(((Number) profileInfo.get("expDataRateUL")).intValue());
        perfReqEmbbs.add(perfReqEmbb);
        perfReq.setPerfReqEmbbList(perfReqEmbbs);
        profileInfo.put("perfReq", perfReq);

        profileInfo.remove("maxNumberOfUEs");
        profileInfo.remove("resourceVersion");
        profileInfo.remove("csAvailabilityTarget");
        profileInfo.remove("ueMobilityLevel");
        profileInfo.remove("maxNumberOfPDUSession");
        profileInfo.remove("profileId");
        String modelUuid = ranSliceProfileInstance.getModelVersionId();
        String modelInvariantUuid = ranSliceProfileInstance.getModelInvariantId();
        String modelName = value(execution, "servicename");
        String timeout = UrnPropertiesReader.getVariable("mso.adapters.oof.timeout", execution);
        List<String> nsstInfoList = new ArrayList<>();
        JsonArray capabilitiesList = new JsonArray();
        String FHCapabilities = value(execution, "FHCapabilities");
        String MHCapabilities = value(execution, "MHCapabilities");
        String ANNFCapabilities = value(execution, "ANNFCapabilities");
        JsonObject FH = new JsonObject();
        JsonObject MH = new JsonObject();
        JsonObject ANNF = new JsonObject();
        FH.addProperty("domainType", "TN_FH");
        FH.add("capabilityDetails", (JsonObject) parser.parse(FHCapabilities));
        MH.addProperty("domainType", "TN_MH");
        MH.add("capabilityDetails", (JsonObject) parser.parse(MHCapabilities));
        ANNF.addProperty("domainType", "AN_NF");
        ANNF.add("capabilityDetails", (JsonObject) parser.parse(ANNFCapabilities));
        capabilitiesList.add(FH);
        capabilitiesList.add(MH);
        capabilitiesList.add(ANNF);

        execution.setVariable("nssiSelection_Url", "/api/oof/selection/nsi/v1");
        execution.setVariable("nssiSelection_messageType", messageType);
        execution.setVariable("nssiSelection_correlator", requestId);
        execution.setVariable("nssiSelection_timeout", timeout);
        String oofRequest = anNssmfUtils.buildSelectRANNSSIRequest(requestId, messageType, modelUuid,
                modelInvariantUuid, modelName, profileInfo, nsstInfoList, capabilitiesList, ranNssiPreferReuse);

        execution.setVariable("nssiSelection_oofRequest", oofRequest);
        logger.debug("Sending request to OOF: {}", oofRequest);
    }

    /*
     * process OOF response for RAN NSSI selection
     */
    public void processOofResponseForRanNSS(DelegateExecution execution) {
        logger.debug(prefix + "processOofResponseForRanNSS method start");
        String oofResponse = value(execution, "nssiSelection_asyncCallbackResponse");
        String requestStatus = jsonUtil.getJsonValue(oofResponse, "requestStatus");
        if ("completed".equals(requestStatus)) {
            String solutions = jsonUtil.getJsonValue(oofResponse, "solutions");
            logger.debug("solutions value : {}", solutions);
            JsonParser parser = new JsonParser();
            JsonArray solution = parser.parse(solutions).getAsJsonArray();
            boolean existingNSI = solution.get(0).getAsJsonObject().get("existingNSI").getAsBoolean();
            logger.debug("existingNSI value: {}", existingNSI);
            if (!existingNSI) {
                JsonObject newNSISolution = solution.get(0).getAsJsonObject().get("newNSISolution").getAsJsonObject();
                JsonArray sliceProfiles = newNSISolution.getAsJsonArray("sliceProfiles");
                logger.debug("sliceProfiles: {}", sliceProfiles.toString());
                execution.setVariable("RanConstituentSliceProfiles", sliceProfiles.toString());
                List<String> ranConstituentSliceProfiles = jsonUtil.StringArrayToList(sliceProfiles.toString());
                anNssmfUtils.createDomainWiseSliceProfiles(ranConstituentSliceProfiles, execution);
                logger.debug("RanConstituentSliceProfiles list from OOF {}", sliceProfiles);
            } else {
                String statusMessage = jsonUtil.getJsonValue(oofResponse, "statusMessage");
                logger.error("failed to get slice profiles from oof " + statusMessage);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                        "failed to get slice profiles from oof " + statusMessage);
            }
        } else {
            String statusMessage = jsonUtil.getJsonValue(oofResponse, "statusMessage");
            logger.error("received failed status from oof " + statusMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Received a failed Async Response from OOF : " + statusMessage);
        }

    }

    public void getNssisFromAai(DelegateExecution execution) {
        logger.debug(prefix + "getNssisFromAai method start");
        String instanceId = value(execution, "serviceInstanceID");
        String role = "nssi";
        Map<String, ServiceInstance> ranConstituentNssis = getRelatedInstancesByRole(execution, role, instanceId);
        logger.debug("getNssisFromAai ranConstituentNssis: {}", ranConstituentNssis.toString());
        for (Map.Entry<String, ServiceInstance> entry : ranConstituentNssis.entrySet()) {
            String key = entry.getKey();
            ServiceInstance val = entry.getValue();
            switch (Objects.toString(key, "")) {
                case "AN_NF":
                    execution.setVariable("ANNF_NSSI", val.getServiceInstanceId());
                    execution.setVariable("ANNF_nssiName", val.getServiceInstanceName());
                    execution.setVariable("ANNF_modelInvariantUuid", val.getModelInvariantId());
                    execution.setVariable("ANNF_modelUuid", val.getModelVersionId());
                    break;
                case "TN_FH":
                    execution.setVariable("TNFH_NSSI", val.getServiceInstanceId());
                    execution.setVariable("TNFH_nssiName", val.getServiceInstanceName());
                    execution.setVariable("TNFH_modelInvariantUuid", val.getModelInvariantId());
                    execution.setVariable("TNFH_modelUuid", val.getModelVersionId());
                    getConnectionLinks(execution, key, val);
                    break;
                case "TN_MH":
                    execution.setVariable("TNMH_NSSI", val.getServiceInstanceId());
                    execution.setVariable("TNMH_nssiName", val.getServiceInstanceName());
                    execution.setVariable("TNMH_modelInvariantUuid", val.getModelInvariantId());
                    execution.setVariable("TNMH_modelUuid", val.getModelVersionId());
                    getConnectionLinks(execution, key, val);
                    break;
                default:
                    logger.error("No expected match found for current domainType " + key);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 1000,
                            "No expected match found for current domainType " + key);
            }
        }

    }

    private void getConnectionLinks(DelegateExecution execution, String domainType, ServiceInstance instance) {
        AllottedResources allottedResources = instance.getAllottedResources();
        if (allottedResources == null) {
            String msg = "AllottedResourceFromAAI doesn't exist. " + instance;
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        List<AllottedResource> AllottedResourceList = allottedResources.getAllottedResource();
        for (AllottedResource allottedResource : AllottedResourceList) {
            List<Relationship> relationshipList = allottedResource.getRelationshipList().getRelationship();
            for (Relationship relationship : relationshipList) {
                String relatedTo = relationship.getRelatedTo();
                if (relatedTo.toLowerCase() == "logical-link") {
                    String relatioshipurl = relationship.getRelatedLink();
                    String logicalLinkId =
                            relatioshipurl.substring(relatioshipurl.lastIndexOf("/") + 1, relatioshipurl.length());
                    AAIResourcesClient client = new AAIResourcesClient();
                    AAIResourceUri uri =
                            AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().logicalLink(logicalLinkId));
                    if (!client.exists(uri)) {
                        exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                                ("Resource was not found in aai: %s").formatted(logicalLinkId));
                    }
                    AAIResultWrapper wrapper01 = client.get(uri, NotFoundException.class);
                    Optional<org.onap.aai.domain.yang.LogicalLink> resource =
                            wrapper01.asBean(org.onap.aai.domain.yang.LogicalLink.class);
                    if (resource.isPresent()) {
                        org.onap.aai.domain.yang.LogicalLink logicalLinkInstance = resource.get();
                        if (domainType.equalsIgnoreCase("TN_FH")) {
                            execution.setVariable("tranportEp_ID_RU", logicalLinkInstance.getLinkName());
                            execution.setVariable("tranportEp_ID_DUIN", logicalLinkInstance.getLinkName2());
                        } else if (domainType.equalsIgnoreCase("TN_MH")) {
                            execution.setVariable("tranportEp_ID_DUEG", logicalLinkInstance.getLinkName());
                            execution.setVariable("tranportEp_ID_CUIN", logicalLinkInstance.getLinkName2());
                        }
                    }
                }
            }
        }
    }

    public void createSliceProfiles(DelegateExecution execution) {
        logger.debug(prefix + "createSliceProfiles method start");
        anNssmfUtils.createSliceProfilesInAai(execution);
    }

    public void updateRelationshipInAai(DelegateExecution execution) {
        logger.debug(prefix + "updateRelationshipInAai method start");
        String msg = "";
        try {
            String ANNF_serviceInstanceId = value(execution, "ANNF_NSSI");
            String TNFH_serviceInstanceId = value(execution, "TNFH_NSSI");
            String TNMH_serviceInstanceId = value(execution, "TNMH_NSSI");
            String AN_profileInstanceId = value(execution, "sliceProfileId");
            String ANNF_profileInstanceId = value(execution, "ANNF_sliceProfileInstanceId");
            String TNFH_profileInstanceId = value(execution, "TNFH_sliceProfileInstanceId");
            String TNMH_profileInstanceId = value(execution, "TNMH_sliceProfileInstanceId");
            String globalSubscriberId = value(execution, "globalSubscriberId");
            String subscriptionServiceType = value(execution, "subscriptionServiceType");

            Relationship ANNF_relationship = new Relationship();
            Relationship TNFH_relationship = new Relationship();
            Relationship TNMH_relationship = new Relationship();

            String ANNF_relatedLink =
                    ("aai/v16/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s")
                            .formatted(globalSubscriberId, subscriptionServiceType, ANNF_profileInstanceId);
            String TNFH_relatedLink =
                    ("aai/v16/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s")
                            .formatted(globalSubscriberId, subscriptionServiceType, TNFH_profileInstanceId);
            String TNMH_relatedLink =
                    ("aai/v16/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s")
                            .formatted(globalSubscriberId, subscriptionServiceType, TNMH_profileInstanceId);

            ANNF_relationship.setRelatedLink(ANNF_relatedLink);
            ANNF_relationship.setRelatedTo("service-instance");
            ANNF_relationship.setRelationshipLabel("org.onap.relationships.inventory.ComposedOf");
            TNFH_relationship.setRelatedLink(TNFH_relatedLink);
            TNFH_relationship.setRelatedTo("service-instance");
            TNFH_relationship.setRelationshipLabel("org.onap.relationships.inventory.ComposedOf");
            TNMH_relationship.setRelatedLink(TNMH_relatedLink);
            TNMH_relationship.setRelatedTo("service-instance");
            TNMH_relationship.setRelationshipLabel("org.onap.relationships.inventory.ComposedOf");

            createRelationshipInAai(execution, ANNF_relationship, ANNF_serviceInstanceId);
            createRelationshipInAai(execution, TNFH_relationship, TNFH_serviceInstanceId);
            createRelationshipInAai(execution, TNMH_relationship, TNMH_serviceInstanceId);
            createRelationshipInAai(execution, ANNF_relationship, AN_profileInstanceId);
            createRelationshipInAai(execution, TNFH_relationship, AN_profileInstanceId);
            createRelationshipInAai(execution, TNMH_relationship, AN_profileInstanceId);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {

            msg = "Exception in DoCreateE2EServiceInstance.createCustomRelationship. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void processRanNfModifyRsp(DelegateExecution execution) {
        logger.debug(prefix + "processRanNfModifyRsp method start");
        anNssmfUtils.processRanNfModifyRsp(execution);
    }

    public void prepareTnFhRequest(DelegateExecution execution) throws MalformedURLException {
        logger.debug(prefix + "prepareTnFhRequest method start");

        String nssmfRequest = anNssmfUtils.buildCreateNSSMFRequest(execution, "TN_FH", "modify-allocate");
        String urlString = "/api/rest/provMns/v1/NSS/SliceProfiles";
        String nssmfResponse = nssmfAdapterUtils.sendPostRequestNSSMF(execution, urlString, nssmfRequest);

        if (nssmfResponse != null) {
            execution.setVariable("nssmfResponse", nssmfResponse);
            String jobId = jsonUtil.getJsonValue(nssmfResponse, "jobId");
            execution.setVariable("TNFH_jobId", jobId);
        } else {
            logger.error("received error message from NSSMF : " + nssmfResponse);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Received a Bad Sync Response from NSSMF.");
        }
        logger.debug("Exit prepareTnFhRequest");

    }

    public void prepareTnMhRequest(DelegateExecution execution) throws MalformedURLException {
        logger.debug(prefix + "prepareTnMhRequest method start");

        String nssmfRequest = anNssmfUtils.buildCreateNSSMFRequest(execution, "TN_MH", "modify-allocate");
        String urlString = "/api/rest/provMns/v1/NSS/SliceProfiles";
        String nssmfResponse = nssmfAdapterUtils.sendPostRequestNSSMF(execution, urlString, nssmfRequest);

        if (nssmfResponse != null) {
            execution.setVariable("nssmfResponse", nssmfResponse);
            String jobId = jsonUtil.getJsonValue(nssmfResponse, "jobId");
            execution.setVariable("TNMH_jobId", jobId);
        } else {
            logger.error("received error message from NSSMF : " + nssmfResponse);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Received a Bad Sync Response from NSSMF.");
        }
        logger.debug("Exit prepareTnMhRequest");
    }

    public void createFhAllocateNssiJobQuery(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "createModifyNssiQueryJobStatus method start");
        createTnAllocateNssiJobQuery(execution, "TN_FH");
    }

    public void createMhAllocateNssiJobQuery(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "createModifyNssiQueryJobStatus method start");
        createTnAllocateNssiJobQuery(execution, "TN_MH");
    }

    private void createTnAllocateNssiJobQuery(DelegateExecution execution, String domainType)
            throws JsonProcessingException {
        JsonObject esrInfo = new JsonObject();
        esrInfo.addProperty("networkType", "tn");
        esrInfo.addProperty("vendor", "ONAP_internal");
        execution.setVariable("esrInfo", esrInfo.toString());
        JsonObject serviceInfo = new JsonObject();

        serviceInfo.addProperty("nsiId", value(execution, "nsiId"));
        serviceInfo.addProperty("PLMNIdList", mapper.writeValueAsString(execution.getVariable("plmnIdList")));
        serviceInfo.addProperty("globalSubscriberId", value(execution, "globalSubscriberId"));
        serviceInfo.addProperty("subscriptionServiceType", value(execution, "subscriptionServiceType"));
        if ("TN_FH".equals(domainType)) {
            serviceInfo.addProperty("nssiId", value(execution, "TNFH_NSSI"));
            serviceInfo.addProperty("nssiName", value(execution, "TNFH_nssiName"));
            serviceInfo.addProperty("serviceInvariantUuid", value(execution, "TNFH_modelInvariantUuid"));
            serviceInfo.addProperty("serviceUuid", value(execution, "TNFH_modelUuid"));
        } else if ("TN_MH".equals(domainType)) {
            serviceInfo.addProperty("nssiId", value(execution, "TNMH_NSSI"));
            serviceInfo.addProperty("nssiName", value(execution, "TNMH_nssiName"));
            serviceInfo.addProperty("serviceInvariantUuid", value(execution, "TNMH_modelInvariantUuid"));
            serviceInfo.addProperty("serviceUuid", value(execution, "TNMH_modelUuid"));
        }
        execution.setVariable("serviceInfo", serviceInfo.toString());
        execution.setVariable("responseId", "");
    }

    public void processFhAllocateNssiJobStatusRsp(DelegateExecution execution) {
        logger.debug(prefix + "processJobStatusRsp method start");
        String jobResponse = value(execution, "TNFH_jobResponse");
        logger.debug("Job status response " + jobResponse);
        String status = jsonUtil.getJsonValue(jobResponse, "status");
        String nssi = jsonUtil.getJsonValue(jobResponse, "nssi");
        if (status.equalsIgnoreCase("finished")) {
            logger.debug("Job successfully completed ... proceeding with flow for nssi : " + nssi);
        } else {
            String statusDescription = jsonUtil.getJsonValue(jobResponse, "statusDescription");
            logger.error("received failed status from job status query for nssi : " + nssi
                    + " with status description : " + statusDescription);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "received failed status from job status query for nssi : " + nssi + " with status description : "
                            + statusDescription);
        }
    }

    public void processMhAllocateNssiJobStatusRsp(DelegateExecution execution) {
        logger.debug(prefix + "processJobStatusRsp method start");
        String jobResponse = value(execution, "TNMH_jobResponse");
        logger.debug("Job status response " + jobResponse);
        String status = jsonUtil.getJsonValue(jobResponse, "status");
        String nssi = jsonUtil.getJsonValue(jobResponse, "nssi");
        if (status.equalsIgnoreCase("finished")) {
            logger.debug("Job successfully completed ... proceeding with flow for nssi : " + nssi);
        } else {
            String statusDescription = jsonUtil.getJsonValue(jobResponse, "statusDescription");
            logger.error("received failed status from job status query for nssi : " + nssi
                    + " with status description : " + statusDescription);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "received failed status from job status query for nssi : " + nssi + " with status description : "
                            + statusDescription);
        }
    }

    public void getSliceProfilesFromAai(DelegateExecution execution) {
        logger.debug(prefix + "getSliceProfilesFromAai method start");
        String instanceId = value(execution, "sliceProfileId");
        String role = "slice-profile-instance";
        Map<String, ServiceInstance> ranConstituentSliceProfiles =
                getRelatedInstancesByRole(execution, role, instanceId);
        logger.debug("getSliceProfilesFromAai ranConstituentSliceProfiles : " + ranConstituentSliceProfiles.toString());
        for (Map.Entry<String, ServiceInstance> entry : ranConstituentSliceProfiles.entrySet()) {
            String key = entry.getKey();
            ServiceInstance val = entry.getValue();
            switch (Objects.toString(key, "")) {
                case "AN_NF":
                    execution.setVariable("ANNF_sliceProfileInstanceId", val.getServiceInstanceId());
                    break;
                case "TN_FH":
                    execution.setVariable("TNFH_sliceProfileInstanceId", val.getServiceInstanceId());
                    break;
                case "TN_MH":
                    execution.setVariable("TNMH_sliceProfileInstanceId", val.getServiceInstanceId());
                    break;
                default:
                    logger.error("No expected match found for current domainType " + key);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 1000,
                            "No expected match found for current domainType " + key);
            }
        }
    }

    public void prepareTnFhDeallocateRequest(DelegateExecution execution) throws MalformedURLException {
        logger.debug(prefix + "prepareTnFhDeallocateRequest method start");
        String nssmfRequest = anNssmfUtils.buildDeallocateNssiRequest(execution, "TN_FH");
        String nssiId = value(execution, "TNFH_NSSI");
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
    }

    public void prepareTnMhDeallocateRequest(DelegateExecution execution) throws MalformedURLException {
        logger.debug(prefix + "prepareTnFhDeallocateRequest method start");
        String nssmfRequest = anNssmfUtils.buildDeallocateNssiRequest(execution, "TN_MH");
        String nssiId = value(execution, "TNFH_NSSI");
        execution.setVariable("tnFHNSSIId", nssiId);
        String urlString = "/api/rest/provMns/v1/NSS/SliceProfiles/" + nssiId;
        String nssmfResponse = nssmfAdapterUtils.sendPostRequestNSSMF(execution, urlString, nssmfRequest);
        if (nssmfResponse != null) {
            String jobId = jsonUtil.getJsonValue(nssmfResponse, "jobId");
            execution.setVariable("TN_MH_jobId", jobId);
        } else {
            logger.error("received error message from NSSMF : " + nssmfResponse);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Received a Bad Sync Response from NSSMF.");
        }
    }

    public void createFhDeAllocateNssiJobQuery(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "createModifyNssiQueryJobStatus method start");
        createTnAllocateNssiJobQuery(execution, "TN_FH");
    }

    public void createMhDeAllocateNssiJobQuery(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "createModifyNssiQueryJobStatus method start");
        createTnAllocateNssiJobQuery(execution, "TN_MH");
    }

    public void deleteFhSliceProfile(DelegateExecution execution) {
        logger.debug(prefix + "deleteFhSliceProfile method start");
        deleteServiceInstanceInAAI(execution, value(execution, "TNFH_sliceProfileInstanceId"));
    }

    public void deleteMhSliceProfile(DelegateExecution execution) {
        logger.debug(prefix + "deleteMhSliceProfile method start");
        deleteServiceInstanceInAAI(execution, value(execution, "TNMH_sliceProfileInstanceId"));
    }

    public void deleteAnSliceProfile(DelegateExecution execution) {
        logger.debug(prefix + "deleteAnSliceProfile method start");
        deleteServiceInstanceInAAI(execution, value(execution, "ANNF_sliceProfileInstanceId"));
    }

    /**
     * update operation status in request db
     *
     */
    public void prepareOperationStatusUpdate(DelegateExecution execution) {
        logger.debug(prefix + "prepareOperationStatusUpdate Start");

        String jobId = value(execution, "jobId");
        String nsiId = value(execution, "nsiId");
        String nssiId = value(execution, "serviceInstanceID");
        String modelUuid = value(execution, "modelUuid");
        logger.debug("Service Instance serviceId:" + nsiId + " jobId:" + jobId);

        ResourceOperationStatus updateStatus = new ResourceOperationStatus();
        updateStatus.setServiceId(nsiId);
        updateStatus.setOperationId(jobId);
        updateStatus.setResourceTemplateUUID(modelUuid);
        updateStatus.setResourceInstanceID(nssiId);
        updateStatus.setOperType("Modify");
        updateStatus.setProgress("100");
        updateStatus.setStatus("finished");
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, updateStatus);

        logger.debug(prefix + "prepareOperationStatusUpdate Exit");
    }

    public void prepareFailedOperationStatusUpdate(DelegateExecution execution) {
        logger.debug(prefix + "prepareFailedOperationStatusUpdate Start");
        String jobId = value(execution, "jobId");
        String nsiId = value(execution, "nsiId");
        String nssiId = value(execution, "serviceInstanceID");
        String modelUuid = value(execution, "modelUuid");
        logger.debug("Service Instance serviceId:" + nsiId + " jobId:" + jobId);

        ResourceOperationStatus updateStatus = new ResourceOperationStatus();
        updateStatus.setServiceId(nsiId);
        updateStatus.setOperationId(jobId);
        updateStatus.setResourceTemplateUUID(modelUuid);
        updateStatus.setResourceInstanceID(nssiId);
        updateStatus.setOperType("Modify");
        updateStatus.setProgress("0");
        updateStatus.setStatus("failed");
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, updateStatus);
    }

    /**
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

        Map<String, ServiceInstance> relatedInstances = new HashMap<>();

        AAIResourcesClient client = new AAIResourcesClient();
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

                    AAIResourcesClient client01 = new AAIResourcesClient();
                    AAIResourceUri uri01 =
                            AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                                    .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));
                    if (!client.exists(uri01)) {
                        exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                                ("Service Instance was not found in aai: %s related to %s").formatted(serviceInstanceId,
                                        instanceId));
                    }
                    AAIResultWrapper wrapper01 = client01.get(uri01.depth(Depth.TWO), NotFoundException.class);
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

    private ServiceInstance getServiceInstance(DelegateExecution execution, String instanceId) {
        String globalSubscriberId = value(execution, "globalSubscriberId");
        String subscriptionServiceType = value(execution, "subscriptionServiceType");
        ServiceInstance serviceInstance = new ServiceInstance();
        AAIResourcesClient client = new AAIResourcesClient();
        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType).serviceInstance(instanceId));
        if (!client.exists(uri)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    ("Service Instance was not found in aai : %s").formatted(instanceId));
        }
        AAIResultWrapper wrapper = client.get(uri, NotFoundException.class);
        Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);

        if (si.isPresent()) {
            serviceInstance = si.get();
        }
        return serviceInstance;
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

    public AnNssmfUtils getAnNssmfUtils() {
        return anNssmfUtils;
    }

    public void setAnNssmfUtils(AnNssmfUtils anNssmfUtils) {
        this.anNssmfUtils = anNssmfUtils;
    }

    private void createRelationshipInAai(DelegateExecution execution, Relationship relationship, String instanceId) {
        ((Closure<?>) anNssmfUtils.createRelationShipInAAI).call(execution, relationship, instanceId);
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().preProcessRequest(execution);
        }
    }

    public static final class PrepareOofRequestForRanNSS implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoModifyAccessNSSI().prepareOofRequestForRanNSS(execution);
        }
    }

    public static final class ProcessOofResponseForRanNSS implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().processOofResponseForRanNSS(execution);
        }
    }

    public static final class GetSliceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoModifyAccessNSSI().getSliceProfile(execution);
        }
    }

    public static final class GetNssisFromAai implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().getNssisFromAai(execution);
        }
    }

    public static final class UpdateRelationshipInAai implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().updateRelationshipInAai(execution);
        }
    }

    public static final class CreateSliceProfiles implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().createSliceProfiles(execution);
        }
    }

    public static final class ProcessRanNfModifyRsp implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().processRanNfModifyRsp(execution);
        }
    }

    public static final class PrepareTnFhRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoModifyAccessNSSI().prepareTnFhRequest(execution);
        }
    }

    public static final class CreateFhAllocateNssiJobQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoModifyAccessNSSI().createFhAllocateNssiJobQuery(execution);
        }
    }

    public static final class ProcessFhAllocateNssiJobStatusRsp implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().processFhAllocateNssiJobStatusRsp(execution);
        }
    }

    public static final class PrepareTnMhRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoModifyAccessNSSI().prepareTnMhRequest(execution);
        }
    }

    public static final class CreateMhAllocateNssiJobQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoModifyAccessNSSI().createMhAllocateNssiJobQuery(execution);
        }
    }

    public static final class ProcessMhAllocateNssiJobStatusRsp implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().processMhAllocateNssiJobStatusRsp(execution);
        }
    }

    public static final class PrepareTnFhDeallocateRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoModifyAccessNSSI().prepareTnFhDeallocateRequest(execution);
        }
    }

    public static final class PrepareTnMhDeallocateRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoModifyAccessNSSI().prepareTnMhDeallocateRequest(execution);
        }
    }

    public static final class DeleteMhSliceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().deleteMhSliceProfile(execution);
        }
    }

    public static final class DeleteFhSliceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().deleteFhSliceProfile(execution);
        }
    }

    public static final class DeleteAnSliceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().deleteAnSliceProfile(execution);
        }
    }

    public static final class PrepareFailedOperationStatusUpdate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().prepareFailedOperationStatusUpdate(execution);
        }
    }

    public static final class GetSubnetCapabilities implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoModifyAccessNSSI().getSubnetCapabilities(execution);
        }
    }

    public static final class GetSliceProfilesFromAai implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().getSliceProfilesFromAai(execution);
        }
    }

    public static final class PrepareOperationStatusUpdate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyAccessNSSI().prepareOperationStatusUpdate(execution);
        }
    }
}
