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
import groovy.lang.Closure;
import java.net.MalformedURLException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.codehaus.groovy.runtime.typehandling.DefaultTypeTransformation;
import org.json.JSONArray;
import org.onap.aai.domain.yang.NetworkRoute;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.NssmfAdapterUtils;
import org.onap.so.bpmn.common.scripts.OofUtils;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.ServiceInstance;
import org.onap.so.bpmn.core.domain.ServiceProxy;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.apache.commons.lang3.StringUtils.isBlank;

public class DoAllocateAccessNSSI extends AbstractServiceTaskProcessor {

    private String prefix = "AASS_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private OofUtils oofUtils = new OofUtils(this);
    private AnNssmfUtils anNssmfUtils = new AnNssmfUtils();
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private NssmfAdapterUtils nssmfAdapterUtils = new NssmfAdapterUtils(getHttpClientFactory(), jsonUtil);

    private static final Logger logger = LoggerFactory.getLogger(DoAllocateAccessNSSI.class);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + "preProcessRequest Start");
        execution.setVariable("prefix", prefix);
        execution.setVariable("startTime", System.currentTimeMillis());
        String msg;
        try {

            logger.debug("input variables : msoRequestId - " + execution.getVariable("msoRequestId")
                    + " modelInvariantUuid - " + execution.getVariable("modelInvariantUuid") + " modelUuid - "
                    + execution.getVariable("modelUuid") + " globalSubscriberId - "
                    + execution.getVariable("globalSubscriberId") + " dummyServiceId - "
                    + execution.getVariable("dummyServiceId") + " nsiId - " + execution.getVariable("nsiId")
                    + " networkType - " + execution.getVariable("networkType") + " subscriptionServiceType - "
                    + execution.getVariable("subscriptionServiceType") + " jobId - " + execution.getVariable("jobId")
                    + " sliceParams - " + execution.getVariable("sliceParams") + " servicename - "
                    + execution.getVariable("servicename") + " sst - " + execution.getVariable("sst"));

            String sliceParams = value(execution, "sliceParams");
            String sliceProfile = jsonUtil.getJsonValue(sliceParams, "sliceProfile");
            if (isBlank(sliceProfile)) {
                msg = "Input sliceProfile is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("sliceProfile", sliceProfile);
            }
            String sliceProfileId = jsonUtil.getJsonValue(sliceProfile, "sliceProfileId");
            List<String> snssaiList = jsonUtil.StringArrayToList(jsonUtil.getJsonValue(sliceProfile, "snssaiList"));
            List<String> plmnIdList = jsonUtil.StringArrayToList(jsonUtil.getJsonValue(sliceProfile, "pLMNIdList"));
            String jsonArray = jsonUtil.getJsonValue(sliceProfile, "coverageAreaTAList");
            List<Integer> list = new ArrayList<>();
            JSONArray arr = new JSONArray(jsonArray);
            for (int i = 0; i < arr.length(); i++) {
                int s = DefaultTypeTransformation.intUnbox(arr.get(i));
                list.add(s);
            }
            List<Integer> coverageAreaTAList = list;

            if (isBlank(sliceProfileId) || (snssaiList.isEmpty()) || (plmnIdList.isEmpty())
                    || (coverageAreaTAList.isEmpty())) {

                msg = "Mandatory slice profile fields are empty";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("sliceProfileId", sliceProfileId);
                execution.setVariable("snssaiList", snssaiList);
                execution.setVariable("pLMNIdList", plmnIdList);
                execution.setVariable("coverageAreaTAList", coverageAreaTAList);
            }
            String nsiName = jsonUtil.getJsonValue(sliceParams, "nsiInfo.nsiName");
            String scriptName = jsonUtil.getJsonValue(sliceParams, "scriptName");
            execution.setVariable("nsiName", nsiName);
            execution.setVariable("scriptName", scriptName);

            String RANServiceInstanceId = UUID.randomUUID().toString();
            String RANNFServiceInstanceId = UUID.randomUUID().toString();
            logger.debug("RAN serviceInstance Id " + RANServiceInstanceId);
            logger.debug("RAN NF serviceInstance Id " + RANNFServiceInstanceId);
            execution.setVariable("RANServiceInstanceId", RANServiceInstanceId);
            execution.setVariable("RANNFServiceInstanceId", RANNFServiceInstanceId);
            execution.setVariable("ranNssiPreferReuse", true);
            execution.setVariable("ranNfNssiPreferReuse", true);
            execution.setVariable("job_timeout", 10);

            String BH_endPoints = jsonUtil.getJsonValue(sliceParams, "endPoint");
            logger.debug("BH end points list : " + BH_endPoints);
            if (isBlank(BH_endPoints)) {
                msg = "End point info is empty";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("bh_endpoint", BH_endPoints);
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in DoAllocateAccessNSSI.preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "preProcessRequest Exit");
    }

    /*
     * Prepare request params for decomposing RAN NSST
     */

    public void prepareDecomposeService(DelegateExecution execution) {
        logger.debug(prefix + "prepareDecomposeService method start");
        String RANServiceInstanceId = value(execution, "RANServiceInstanceId");
        String modelInvariantUuid = value(execution, "modelInvariantUuid");
        String modelUuid = value(execution, "modelUuid");
        String serviceModelInfo = ("{\n" + "            \"modelInvariantUuid\":\"%s\",\n"
                + "            \"modelUuid\":\"%s\",\n" + "            \"modelVersion\":\"\"\n" + "             }")
                        .formatted(modelInvariantUuid, modelUuid);
        execution.setVariable("serviceModelInfo", serviceModelInfo);
        execution.setVariable("serviceInstanceId", RANServiceInstanceId);
        logger.debug("serviceModelInfo : " + serviceModelInfo);
        logger.debug("Finish RAN NSST prepareDecomposeService");
    }

    /*
     * process the decompose service(RAN NSST) response
     *
     */
    public void processDecomposition(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "processDecomposition method start");
        ServiceDecomposition ranNsstServiceDecomposition =
                (ServiceDecomposition) execution.getVariable("ranNsstServiceDecomposition");
        logger.debug("ranNsstServiceDecomposition : " + ranNsstServiceDecomposition.toString());

        String ranModelVersion = ranNsstServiceDecomposition.getModelInfo().getModelVersion();
        String ranModelName = ranNsstServiceDecomposition.getModelInfo().getModelName();
        String serviceCategory = ranNsstServiceDecomposition.getServiceCategory();
        logger.debug("serviceCategory : " + serviceCategory);
        List<ServiceProxy> serviceProxyList = ranNsstServiceDecomposition.getServiceProxy();
        if (serviceProxyList == null) {
            serviceProxyList = List.of();
        }
        List<String> nsstInfoList = new ArrayList<>();
        for (ServiceProxy serviceProxy : serviceProxyList) {
            String nsstModelUuid = serviceProxy.getSourceModelUuid();
            String nsstModelInvariantUuid = serviceProxy.getModelInfo().getModelInvariantUuid();
            String name = serviceProxy.getModelInfo().getModelName();
            String nsstServiceModelInfo = ("{\n" + "                               \"UUID\":\"%s\",\n"
                    + "                               \"invariantUUID\":\"%s\",\n"
                    + "                               \"name\":\"%s\"\n" + "                        }")
                            .formatted(nsstModelUuid, nsstModelInvariantUuid, name);
            nsstInfoList.add(nsstServiceModelInfo);
        }
        int currentIndex = 0;
        int maxIndex = nsstInfoList.size();
        if (maxIndex < 1) {
            String msg = "Exception in RAN NSST processDecomposition. There is no NSST associated with RAN NSST ";
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        if (maxIndex == 1) {
            logger.info("RAN NSST have only RAN NF NSST");
            execution.setVariable("ranNfSliceProfile", execution.getVariable("sliceProfile"));
            execution.setVariable("IsRANNfAlonePresent", true);
        }
        execution.setVariable("ranNsstInfoList", objectMapper.writeValueAsString(nsstInfoList));
        execution.setVariable("currentIndex", currentIndex);
        execution.setVariable("maxIndex", maxIndex);
        execution.setVariable("ranModelVersion", ranModelVersion);
        execution.setVariable("ranModelName", ranModelName);
        logger.debug(prefix + "processDecomposition maxIndex value - " + maxIndex);

        execution.setVariable("serviceCategory", serviceCategory);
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
                objectMapper.readValue(value(execution, "sliceProfile"), new TypeReference<Map<String, Object>>() {});
        profileInfo.put("sST", execution.getVariable("sst"));
        String modelUuid = value(execution, "modelUuid");
        String modelInvariantUuid = value(execution, "modelInvariantUuid");
        String modelName = value(execution, "ranModelName");
        String timeout = UrnPropertiesReader.getVariable("mso.adapters.oof.timeout", execution);
        List<String> nsstInfoList =
                objectMapper.readValue(value(execution, "ranNsstInfoList"), new TypeReference<List<String>>() {});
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
        logger.debug("Sending request to OOF: " + oofRequest);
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
            logger.debug("solutions value : " + solutions);
            JsonParser parser = new JsonParser();
            JsonArray solution = parser.parse(solutions).getAsJsonArray();
            JsonObject sol = solution.get(0).getAsJsonObject();
            boolean existingNSI = sol.get("existingNSI").getAsBoolean();
            logger.debug("existingNSI value : " + existingNSI);
            if (existingNSI) {
                JsonObject sharedNSISolution = sol.get("sharedNSISolution").getAsJsonObject();
                execution.setVariable("sharedRanNSSISolution", sharedNSISolution.toString());
                logger.debug("sharedRanNSSISolution from OOF " + sharedNSISolution);
                String RANServiceInstanceId = sharedNSISolution.get("NSIId").getAsString();
                execution.setVariable("RANServiceInstanceId", RANServiceInstanceId);
                ServiceInstance serviceInstance = new ServiceInstance();
                serviceInstance.setInstanceId(RANServiceInstanceId);
                ServiceDecomposition serviceDecomposition =
                        (ServiceDecomposition) execution.getVariable("ranNsstServiceDecomposition");
                serviceDecomposition.setServiceInstance(serviceInstance);
                execution.setVariable("ranNsstServiceDecomposition", serviceDecomposition);
                execution.setVariable("isRspRanNssi", true);
            } else {
                JsonObject newNSISolution = sol.get("newNSISolution").getAsJsonObject();
                JsonArray sliceProfiles = newNSISolution.get("sliceProfiles").getAsJsonArray();
                logger.debug("RanConstituentSliceProfiles list from OOF " + sliceProfiles);
                execution.setVariable("RanConstituentSliceProfiles", sliceProfiles.toString());
            }
        } else {
            String statusMessage = jsonUtil.getJsonValue(oofResponse, "statusMessage");
            logger.error("received failed status from oof " + statusMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Received a failed Async Response from OOF : " + statusMessage);
        }

    }

    public void prepareModifyAccessNssiInputs(DelegateExecution execution) {
        logger.debug(prefix + "prepareModifyAccessNssiInputs method start");
        String jobId = UUID.randomUUID().toString();
        execution.setVariable("modifyRanNssiJobId", jobId);
        String snssaiList = value(execution, "snssaiList");
        String sliceParams = value(execution, "sliceParams");
        String sliceProfileId = value(execution, "sliceProfileId");
        String nsiInfo = jsonUtil.getJsonValue(sliceParams, "nsiInfo");
        String scriptName = value(execution, "scriptName");

        JsonObject modifySliceParams = new JsonObject();
        modifySliceParams.addProperty("modifyAction", "allocate");
        modifySliceParams.addProperty("snssaiList", snssaiList);
        modifySliceParams.addProperty("sliceProfileId", sliceProfileId);
        modifySliceParams.addProperty("nsiInfo", nsiInfo);

        execution.setVariable("modifySliceParams", modifySliceParams.toString());

        String nsiId = value(execution, "nsiId");
        String modelUuid = value(execution, "modelUuid");
        logger.debug("Generated new job for Service Instance serviceId:" + nsiId + "jobId:" + jobId);

        ResourceOperationStatus initStatus = new ResourceOperationStatus();
        initStatus.setServiceId(nsiId);
        initStatus.setOperationId(jobId);
        initStatus.setResourceTemplateUUID(modelUuid);
        initStatus.setOperType("Modify");
        requestDBUtil.prepareInitResourceOperationStatus(execution, initStatus);
    }

    public void createModifyNssiQueryJobStatus(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "createModifyNssiQueryJobStatus method start");
        JsonObject esrInfo = new JsonObject();
        esrInfo.addProperty("networkType", "tn");
        esrInfo.addProperty("vendor", "ONAP_internal");

        execution.setVariable("esrInfo", esrInfo.toString());
        JsonObject serviceInfo = new JsonObject();
        serviceInfo.addProperty("nssiId", value(execution, "RANServiceInstanceId"));
        serviceInfo.addProperty("nsiId", value(execution, "nsiId"));
        serviceInfo.addProperty("nssiName", value(execution, "servicename"));
        serviceInfo.addProperty("sST", value(execution, "sst"));
        serviceInfo.addProperty("PLMNIdList", objectMapper.writeValueAsString(execution.getVariable("pLMNIdList")));
        serviceInfo.addProperty("globalSubscriberId", value(execution, "globalSubscriberId"));
        serviceInfo.addProperty("subscriptionServiceType", value(execution, "subscriptionServiceType"));
        serviceInfo.addProperty("serviceInvariantUuid", value(execution, "modelInvariantUuid"));
        serviceInfo.addProperty("serviceUuid", value(execution, "modelUuid"));
        execution.setVariable("serviceInfo", serviceInfo.toString());
        execution.setVariable("responseId", "");
    }

    public void prepareNsstDecomposeService(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "prepareNsstDecomposeService method start");
        List<String> nsstInfoList =
                objectMapper.readValue(value(execution, "ranNsstInfoList"), new TypeReference<List<String>>() {});
        int currentIndex = DefaultTypeTransformation.intUnbox(execution.getVariable("currentIndex"));
        int maxIndex = DefaultTypeTransformation.intUnbox(execution.getVariable("maxIndex"));
        logger.debug(prefix + "prepareNsstDecomposeService : currentIndex value - " + currentIndex + " maxIndex : "
                + maxIndex);
        if (currentIndex < maxIndex) {
            String nsstInfo = nsstInfoList.get(currentIndex);
            String modelInvariantUuid = jsonUtil.getJsonValue(nsstInfo, "invariantUUID");
            String modelUuid = jsonUtil.getJsonValue(nsstInfo, "UUID");

            String serviceModelInfo = ("{\n" + "            \"modelInvariantUuid\":\"%s\",\n"
                    + "            \"modelUuid\":\"%s\",\n" + "            \"modelVersion\":\"\"\n" + "             }")
                            .formatted(modelInvariantUuid, modelUuid);
            execution.setVariable("serviceModelInfo", serviceModelInfo);
            execution.setVariable("serviceInstanceId", "");
            logger.debug("serviceModelInfo : " + serviceModelInfo);
            currentIndex++;
            execution.setVariable("currentIndex", currentIndex);
        } else {
            logger.error("nsstList decomposition error ");
            exceptionUtil.buildAndThrowWorkflowException(execution, 1000, "nsstList decomposition error ");
        }

    }

    public void processNsstDecomposition(DelegateExecution execution) {
        logger.debug(prefix + "processNsstDecomposition method start");
        ServiceDecomposition decomposedNsst = (ServiceDecomposition) execution.getVariable("nsstServiceDecomposition");
        logger.debug("decomposedNsst : " + decomposedNsst.toString());

        String nsstType = decomposedNsst.getServiceCategory(); // domainType
        String modelVersion = decomposedNsst.getModelInfo().getModelVersion();
        String modelName = decomposedNsst.getModelInfo().getModelName();
        String modelUuid = decomposedNsst.getModelInfo().getModelUuid();
        String modelInvariantUuid = decomposedNsst.getModelInfo().getModelInvariantUuid();

        switch (Objects.toString(nsstType, "")) {
            case "AN NF NSST":
                execution.setVariable("ANNF_modelInvariantUuid", modelInvariantUuid);
                execution.setVariable("ANNF_modelUuid", modelUuid);
                execution.setVariable("ANNF_modelVersion", modelVersion);
                execution.setVariable("ANNF_modelName", modelName);
                execution.setVariable("ANNF_ServiceDecomposition", decomposedNsst);
                break;
            case "TN FH NSST":
                execution.setVariable("TNFH_modelInvariantUuid", modelInvariantUuid);
                execution.setVariable("TNFH_modelUuid", modelUuid);
                execution.setVariable("TNFH_modelVersion", modelVersion);
                execution.setVariable("TNFH_modelName", modelName);
                execution.setVariable("TNFH_ServiceDecomposition", decomposedNsst);
                break;
            case "TN MH NSST":
                execution.setVariable("TNMH_modelInvariantUuid", modelInvariantUuid);
                execution.setVariable("TNMH_modelUuid", modelUuid);
                execution.setVariable("TNMH_modelVersion", modelVersion);
                execution.setVariable("TNMH_modelName", modelName);
                execution.setVariable("TNMH_ServiceDecomposition", decomposedNsst);
                break;
            default:
                logger.debug("No expected match found for current nsstType");
                logger.error("No expected match found for current nsstType " + nsstType);
                exceptionUtil.buildAndThrowWorkflowException(execution, 1000,
                        "No expected match found for current nsstType " + nsstType);
        }
        boolean isAllNsstsDecomposed = false;
        int currentIndex = DefaultTypeTransformation.intUnbox(execution.getVariable("currentIndex"));
        int maxIndex = DefaultTypeTransformation.intUnbox(execution.getVariable("maxIndex"));
        if (currentIndex == maxIndex) {
            isAllNsstsDecomposed = true;
        }
        execution.setVariable("isAllNsstsDecomposed", isAllNsstsDecomposed);
    }

    /*
     * prepare OOF request for NF RAN NSSI selection
     */
    public void prepareOofRequestForRanNfNSS(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "prepareOofRequestForRanNfNSS method start");
        String urlString = UrnPropertiesReader.getVariable("mso.oof.endpoint", execution);
        logger.debug("get NSSI option OOF Url: " + urlString);

        boolean ranNfNssiPreferReuse =
                DefaultTypeTransformation.castToBoolean(execution.getVariable("ranNfNssiPreferReuse"));
        String requestId = value(execution, "msoRequestId");
        String serviceCategory = value(execution, "serviceCategory");
        String messageType = "NSSISelectionResponse";
        if (DefaultTypeTransformation.intUnbox(execution.getVariable("maxIndex")) > 1) {
            List<String> ranConstituentSliceProfiles =
                    jsonUtil.StringArrayToList(value(execution, "RanConstituentSliceProfiles"));
            anNssmfUtils.createDomainWiseSliceProfiles(ranConstituentSliceProfiles, execution);
        }
        Map<String, Object> profileInfo = objectMapper.readValue(value(execution, "ranNfSliceProfile"),
                new TypeReference<Map<String, Object>>() {});
        profileInfo.put("sST", execution.getVariable("sst"));
        String modelUuid = value(execution, "ANNF_modelUuid");
        String modelInvariantUuid = value(execution, "ANNF_modelInvariantUuid");
        String modelName = value(execution, "ANNF_modelName");
        String timeout = UrnPropertiesReader.getVariable("mso.adapters.oof.timeout", execution);

        execution.setVariable("nssiSelection_Url", "/api/oof/selection/nssi/v1");
        execution.setVariable("nssiSelection_messageType", messageType);
        execution.setVariable("nssiSelection_correlator", requestId);
        execution.setVariable("nssiSelection_timeout", timeout);

        String oofRequest = oofUtils.buildSelectNSSIRequest(requestId, messageType, modelUuid, modelInvariantUuid,
                modelName, profileInfo);

        execution.setVariable("nssiSelection_oofRequest", oofRequest);
    }

    /*
     * process OOF response for RAN NF NSSI selection
     */
    public void processOofResponseForRanNfNSS(DelegateExecution execution) {
        logger.debug(prefix + "processOofResponseForRanNfNSS method start");
        String oofResponse = value(execution, "nfNssiSelection_asyncCallbackResponse");
        String requestStatus = jsonUtil.getJsonValue(oofResponse, "requestStatus");
        if ("completed".equals(requestStatus)) {
            String solutions = jsonUtil.getJsonValue(oofResponse, "solutions");
            logger.debug("nssi solutions value : " + solutions);
            JsonParser parser = new JsonParser();
            JsonArray solution = parser.parse(solutions).getAsJsonArray();
            if (solution.size() >= 1) {
                JsonObject sol = solution.get(0).getAsJsonObject();
                String ranNfNssiId = sol.get("NSSIId").getAsString();
                String invariantUuid = sol.get("invariantUUID").getAsString();
                String uuid = sol.get("UUID").getAsString();
                String nssiName = sol.get("NSSIName").getAsString();
                execution.setVariable("RANNFServiceInstanceId", ranNfNssiId);
                execution.setVariable("RANNFInvariantUUID", invariantUuid);
                execution.setVariable("RANNFUUID", uuid);
                execution.setVariable("RANNFNssiName", nssiName);
                logger.debug("RANNFServiceInstanceId from OOF " + ranNfNssiId);

                ServiceInstance serviceInstance = new ServiceInstance();
                serviceInstance.setInstanceId(ranNfNssiId);
                ServiceDecomposition serviceDecomposition =
                        (ServiceDecomposition) execution.getVariable("ANNF_ServiceDecomposition");
                serviceDecomposition.setServiceInstance(serviceInstance);
                execution.setVariable("ANNF_ServiceDecomposition", serviceDecomposition);
                execution.setVariable("modifyAction", "allocate");
                execution.setVariable("isRspRanNfNssi", true);
            } else {
                logger.debug("No solutions returned from OOF .. Create new RAN NF NSSI");
            }
        } else {
            String statusMessage = jsonUtil.getJsonValue(oofResponse, "statusMessage");
            logger.error("received failed status from oof " + statusMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Received a failed Async Response from OOF : " + statusMessage);
        }
    }

    public void createSliceProfilesInAai(DelegateExecution execution) {
        logger.debug(prefix + "createSliceProfilesInAai method start");
        anNssmfUtils.createSliceProfilesInAai(execution);
    }

    public void processRanNfModifyRsp(DelegateExecution execution) {
        logger.debug(prefix + "processRanNfModifyRsp method start");
        anNssmfUtils.processRanNfModifyRsp(execution);

        org.onap.aai.domain.yang.ServiceInstance ANServiceInstance = new org.onap.aai.domain.yang.ServiceInstance();

        ANServiceInstance.setServiceInstanceId(value(execution, "RANServiceInstanceId"));
        String sliceInstanceName = value(execution, "servicename");
        ANServiceInstance.setServiceInstanceName(sliceInstanceName);
        String serviceType = jsonUtil.getJsonValue(value(execution, "sliceProfile"), "sST");
        ANServiceInstance.setServiceType(value(execution, "sst"));
        String serviceStatus = "deactivated";
        ANServiceInstance.setOrchestrationStatus(serviceStatus);
        String serviceInstanceLocationid = jsonUtil.getJsonValue(value(execution, "sliceProfile"), "pLMNIdList");
        ANServiceInstance.setServiceInstanceLocationId(jsonUtil.StringArrayToList(serviceInstanceLocationid).get(0));
        String serviceRole = "nssi";
        ANServiceInstance.setServiceRole(serviceRole);
        List<String> snssaiList = (List<String>) execution.getVariable("snssaiList");
        String snssai = snssaiList.get(0);

        String modelInvariantUuid = value(execution, "modelInvariantUuid");
        String modelUuid = value(execution, "modelUuid");
        ANServiceInstance.setModelInvariantId(modelInvariantUuid);
        ANServiceInstance.setModelVersionId(modelUuid);
        ANServiceInstance.setEnvironmentContext(value(execution, "networkType")); // Network Type
        ANServiceInstance.setWorkloadContext("AN"); // domain Type

        logger.debug("completed AN service instance build " + ANServiceInstance.toString());
        String msg = "";
        try {

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri nssiServiceUri = AAIUriFactory
                    .createResourceUri(AAIFluentTypeBuilder.business().customer(value(execution, "globalSubscriberId"))
                            .serviceSubscription(value(execution, "subscriptionServiceType"))
                            .serviceInstance(value(execution, "RANServiceInstanceId")));
            client.create(nssiServiceUri, ANServiceInstance);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in AnNssmfUtils.createSliceProfilesInAai " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        createEndPointsInAai(execution);
    }

    public void createSdnrRequest(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "createSdnrRequest method start");
        String callbackUrl = UrnPropertiesReader.getVariable("mso.workflow.message.endpoint") + "/AsyncSdnrResponse/"
                + execution.getVariable("msoRequestId");
        String sdnrRequest = buildSdnrAllocateRequest(execution, "allocate", "instantiateRANSlice", callbackUrl);
        execution.setVariable("createNSSI_sdnrRequest", sdnrRequest);
        execution.setVariable("createNSSI_timeout", "PT10M");
        execution.setVariable("createNSSI_correlator", execution.getVariable("msoRequestId"));
        execution.setVariable("createNSSI_messageType", "AsyncSdnrResponse");
    }

    public void processSdnrResponse(DelegateExecution execution) {
        logger.debug(prefix + "processSdnrResponse method start");
        String SDNRResponse = value(execution, "SDNR_asyncCallbackResponse");
        String status = jsonUtil.getJsonValue(SDNRResponse, "status");
        if (status.equalsIgnoreCase("success")) {
            String nfIds = jsonUtil.getJsonValue(SDNRResponse, "nfIds");
            execution.setVariable("ranNfIdsJson", nfIds);
        } else {
            String reason = jsonUtil.getJsonValue(SDNRResponse, "reason");
            logger.error("received failed status from SDNR " + reason);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "received failed status from SDNR " + reason);
        }
        logger.debug("response from SDNR " + SDNRResponse);
    }

    public void updateAaiWithRANInstances(DelegateExecution execution) {
        logger.debug(prefix + "updateAaiWithRANInstances method start");

        org.onap.aai.domain.yang.ServiceInstance ANServiceInstance = new org.onap.aai.domain.yang.ServiceInstance();
        org.onap.aai.domain.yang.ServiceInstance ANNFServiceInstance = new org.onap.aai.domain.yang.ServiceInstance();
        String serviceCategory = value(execution, "serviceCategory");
        String serviceStatus = "deactivated";
        String serviceRole = "nssi";

        ANServiceInstance.setServiceInstanceId(value(execution, "RANServiceInstanceId"));
        String sliceInstanceName = value(execution, "servicename");
        ANServiceInstance.setServiceInstanceName(sliceInstanceName);
        ANServiceInstance.setServiceType(value(execution, "sst"));
        ANServiceInstance.setOrchestrationStatus(serviceStatus);
        String serviceInstanceLocationid = jsonUtil.getJsonValue(value(execution, "sliceProfile"), "pLMNIdList");
        ANServiceInstance.setServiceInstanceLocationId(jsonUtil.StringArrayToList(serviceInstanceLocationid).get(0));
        ANServiceInstance.setServiceRole(serviceRole);
        List<String> snssaiList = jsonUtil.StringArrayToList(value(execution, "snssaiList"));
        String snssai = snssaiList.get(0);
        String modelInvariantUuid = value(execution, "modelInvariantUuid");
        String modelUuid = value(execution, "modelUuid");
        ANServiceInstance.setModelInvariantId(modelInvariantUuid);
        ANServiceInstance.setModelVersionId(modelUuid);
        ANServiceInstance.setEnvironmentContext(value(execution, "networkType")); // Network Type
        ANServiceInstance.setWorkloadContext("AN");
        String serviceFunctionAn = jsonUtil.getJsonValue(value(execution, "sliceProfile"), "resourceSharingLevel");
        ANServiceInstance.setServiceFunction(serviceFunctionAn);
        logger.debug("completed AN service instance build " + ANServiceInstance.toString());

        ANNFServiceInstance.setServiceInstanceId(value(execution, "RANNFServiceInstanceId"));
        String ANNF_nssiInstanceId = UUID.randomUUID().toString();
        sliceInstanceName = "nssi_an_nf_" + ANNF_nssiInstanceId;
        ANNFServiceInstance.setServiceInstanceName(sliceInstanceName);
        ANNFServiceInstance.setServiceType(value(execution, "sst"));
        ANNFServiceInstance.setOrchestrationStatus(serviceStatus);
        serviceInstanceLocationid = jsonUtil.getJsonValue(value(execution, "ranNfSliceProfile"), "pLMNIdList");
        ANNFServiceInstance.setServiceInstanceLocationId(jsonUtil.StringArrayToList(serviceInstanceLocationid).get(0));
        ANNFServiceInstance.setServiceRole(serviceRole);
        snssaiList = jsonUtil.StringArrayToList(value(execution, "snssaiList"));
        snssai = snssaiList.get(0);
        ANNFServiceInstance.setEnvironmentContext(value(execution, "networkType"));
        ANNFServiceInstance.setModelInvariantId(value(execution, "ANNF_modelInvariantUuid"));
        ANNFServiceInstance.setModelVersionId(value(execution, "ANNF_modelUuid"));
        ANNFServiceInstance.setWorkloadContext("AN_NF");
        String serviceFunctionAnnf =
                jsonUtil.getJsonValue(value(execution, "ranNfSliceProfile"), "resourceSharingLevel");
        ANNFServiceInstance.setServiceFunction(serviceFunctionAnnf);
        logger.debug("completed AN service instance build " + ANNFServiceInstance.toString());

        String msg = "";
        try {

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri nssiServiceUri = AAIUriFactory
                    .createResourceUri(AAIFluentTypeBuilder.business().customer(value(execution, "globalSubscriberId"))
                            .serviceSubscription(value(execution, "subscriptionServiceType"))
                            .serviceInstance(value(execution, "RANServiceInstanceId")));
            client.create(nssiServiceUri, ANServiceInstance);

            AAIResourceUri nssiServiceUri1 = AAIUriFactory
                    .createResourceUri(AAIFluentTypeBuilder.business().customer(value(execution, "globalSubscriberId"))
                            .serviceSubscription(value(execution, "subscriptionServiceType"))
                            .serviceInstance(value(execution, "RANNFServiceInstanceId")));
            client.create(nssiServiceUri1, ANNFServiceInstance);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in AnNssmfUtils.createSliceProfilesInAai " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        if (!DefaultTypeTransformation.castToBoolean(execution.getVariable("IsRANNfAlonePresent"))) {
            createEndPointsInAai(execution);
        }
    }

    public void prepareTnFhRequest(DelegateExecution execution) throws MalformedURLException {
        logger.debug(prefix + "prepareTnFhRequest method start");

        String nssmfRequest = anNssmfUtils.buildCreateNSSMFRequest(execution, "TN_FH", "allocate");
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

        String nssmfRequest = anNssmfUtils.buildCreateNSSMFRequest(execution, "TN_MH", "allocate");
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
        logger.debug(prefix + "createFhAllocateNssiJobQuery method start");
        createTnAllocateNssiJobQuery(execution, "TN_FH");
    }

    public void createMhAllocateNssiJobQuery(DelegateExecution execution) throws JsonProcessingException {
        logger.debug(prefix + "createMhAllocateNssiJobQuery method start");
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
        serviceInfo.addProperty("sST", value(execution, "sst"));
        serviceInfo.addProperty("PLMNIdList", objectMapper.writeValueAsString(execution.getVariable("pLMNIdList")));
        serviceInfo.addProperty("globalSubscriberId", value(execution, "globalSubscriberId"));
        serviceInfo.addProperty("subscriptionServiceType", value(execution, "subscriptionServiceType"));
        if ("TN_FH".equals(domainType)) {
            serviceInfo.addProperty("nssiName", value(execution, "TNFH_modelName"));
            serviceInfo.addProperty("serviceInvariantUuid", value(execution, "TNFH_modelInvariantUuid"));
            serviceInfo.addProperty("serviceUuid", value(execution, "TNFH_modelUuid"));
        } else if ("TN_MH".equals(domainType)) {
            serviceInfo.addProperty("nssiName", value(execution, "TNMH_modelName"));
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
        String nssi = jsonUtil.getJsonValue(jobResponse, "nssiId");
        if (status.equalsIgnoreCase("finished")) {
            execution.setVariable("TNFH_NSSI", nssi);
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
        String nssi = jsonUtil.getJsonValue(jobResponse, "nssiId");
        if (status.equalsIgnoreCase("finished")) {
            execution.setVariable("TNMH_NSSI", nssi);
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

    public void processModifyJobStatusRsp(DelegateExecution execution) {
        logger.debug(prefix + "processJobStatusRsp method start");
        String jobResponse = value(execution, "jobResponse");
        logger.debug("Job status response " + jobResponse);
        String status = jsonUtil.getJsonValue(jobResponse, "status");
        String nssi = jsonUtil.getJsonValue(jobResponse, "nssiId");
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

    public void updateAairelationships(DelegateExecution execution) {
        logger.debug(prefix + "updateAairelationships Start");
        String serviceCategory = value(execution, "serviceCategory");
        String msg = "";
        if (DefaultTypeTransformation.castToBoolean(execution.getVariable("IsRANNfAlonePresent"))) {
            try {
                String ANNF_serviceInstanceId = value(execution, "RANNFServiceInstanceId");
                String AN_profileInstanceId = value(execution, "sliceProfileId");
                String AN_NSSI = value(execution, "RANServiceInstanceId");
                String ANNF_profileInstanceId = value(execution, "ANNF_sliceProfileInstanceId");
                String globalSubscriberId = value(execution, "globalSubscriberId");
                String subscriptionServiceType = value(execution, "subscriptionServiceType");

                Relationship ANNF_relationship = new Relationship();
                String ANNF_relatedLink =
                        ("aai/v21/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s")
                                .formatted(globalSubscriberId, subscriptionServiceType, ANNF_profileInstanceId);
                String ANNF_NSSI_relatedLink =
                        ("aai/v21/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s")
                                .formatted(globalSubscriberId, subscriptionServiceType, ANNF_serviceInstanceId);
                ANNF_relationship.setRelatedLink(ANNF_relatedLink);
                ANNF_relationship.setRelatedTo("service-instance");
                ANNF_relationship.setRelationshipLabel("org.onap.relationships.inventory.ComposedOf");
                createRelationshipInAai(execution, ANNF_relationship, ANNF_serviceInstanceId);
                createRelationshipInAai(execution, ANNF_relationship, AN_profileInstanceId);
                ANNF_relationship.setRelatedLink(ANNF_NSSI_relatedLink);
                createRelationshipInAai(execution, ANNF_relationship, AN_NSSI);

            } catch (BpmnError e) {
                throw e;
            } catch (Exception ex) {

                msg = "Exception in DoCreateE2EServiceInstance.createCustomRelationship. " + ex.getMessage();
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }
        } else {
            try {
                String ANNF_serviceInstanceId = value(execution, "RANNFServiceInstanceId");
                String TNFH_serviceInstanceId = value(execution, "TNFH_NSSI");
                String TNMH_serviceInstanceId = value(execution, "TNMH_NSSI");
                String AN_profileInstanceId = value(execution, "sliceProfileId");
                String AN_NSSI = value(execution, "RANServiceInstanceId");
                String ANNF_profileInstanceId = value(execution, "ANNF_sliceProfileInstanceId");
                String TNFH_profileInstanceId = value(execution, "TNFH_sliceProfileInstanceId");
                String TNMH_profileInstanceId = value(execution, "TNMH_sliceProfileInstanceId");
                String globalSubscriberId = value(execution, "globalSubscriberId");
                String subscriptionServiceType = value(execution, "subscriptionServiceType");

                Relationship ANNF_relationship = new Relationship();
                Relationship TNFH_relationship = new Relationship();
                Relationship TNMH_relationship = new Relationship();

                String ANNF_relatedLink =
                        ("aai/v21/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s")
                                .formatted(globalSubscriberId, subscriptionServiceType, ANNF_profileInstanceId);
                String TNFH_relatedLink =
                        ("aai/v21/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s")
                                .formatted(globalSubscriberId, subscriptionServiceType, TNFH_profileInstanceId);
                String TNMH_relatedLink =
                        ("aai/v21/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s")
                                .formatted(globalSubscriberId, subscriptionServiceType, TNMH_profileInstanceId);

                String ANNF_NSSI_relatedLink =
                        ("aai/v21/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s")
                                .formatted(globalSubscriberId, subscriptionServiceType, ANNF_serviceInstanceId);
                String TNFH_NSSI_relatedLink =
                        ("aai/v21/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s")
                                .formatted(globalSubscriberId, subscriptionServiceType, TNFH_serviceInstanceId);
                String TNMH_NSSI_relatedLink =
                        ("aai/v21/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s")
                                .formatted(globalSubscriberId, subscriptionServiceType, TNMH_serviceInstanceId);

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

                ANNF_relationship.setRelatedLink(ANNF_NSSI_relatedLink);
                TNFH_relationship.setRelatedLink(TNFH_NSSI_relatedLink);
                TNMH_relationship.setRelatedLink(TNMH_NSSI_relatedLink);
                createRelationshipInAai(execution, ANNF_relationship, AN_NSSI);
                createRelationshipInAai(execution, TNFH_relationship, AN_NSSI);
                createRelationshipInAai(execution, TNMH_relationship, AN_NSSI);

            } catch (BpmnError e) {
                throw e;
            } catch (Exception ex) {

                msg = "Exception in DoCreateE2EServiceInstance.createCustomRelationship. " + ex.getMessage();
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }
        }
    }

    /**
     * update operation status in request db
     *
     */
    public void prepareOperationStatusUpdate(DelegateExecution execution) {
        logger.debug(prefix + "prepareOperationStatusUpdate Start");

        String jobId = value(execution, "jobId");
        String nsiId = value(execution, "nsiId");
        String modelUuid = value(execution, "modelUuid");
        String nssiId = value(execution, "RANServiceInstanceId");
        logger.debug("Service Instance serviceId:" + nsiId + " jobId:" + jobId);

        ResourceOperationStatus updateStatus = new ResourceOperationStatus();
        updateStatus.setServiceId(nsiId);
        updateStatus.setOperationId(jobId);
        updateStatus.setResourceTemplateUUID(modelUuid);
        updateStatus.setResourceInstanceID(nssiId);
        updateStatus.setOperType("Allocate");
        updateStatus.setProgress("100");
        updateStatus.setStatus("finished");
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, updateStatus);

        logger.debug(prefix + "prepareOperationStatusUpdate Exit");
    }

    public void prepareFailedOperationStatusUpdate(DelegateExecution execution) {
        logger.debug(prefix + "prepareFailedOperationStatusUpdate Start");

        String jobId = value(execution, "jobId");
        String nsiId = value(execution, "nsiId");
        String modelUuid = value(execution, "modelUuid");
        String nssiId = value(execution, "RANServiceInstanceId");
        logger.debug("Service Instance serviceId:" + nsiId + " jobId:" + jobId);

        ResourceOperationStatus updateStatus = new ResourceOperationStatus();
        updateStatus.setServiceId(nsiId);
        updateStatus.setOperationId(jobId);
        updateStatus.setResourceTemplateUUID(modelUuid);
        updateStatus.setResourceInstanceID(nssiId);
        updateStatus.setOperType("Allocate");
        updateStatus.setProgress("0");
        updateStatus.setStatus("failed");
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, updateStatus);
    }

    private String buildSdnrAllocateRequest(DelegateExecution execution, String action, String rpcName,
            String callbackUrl) throws JsonProcessingException {

        String requestId = value(execution, "msoRequestId");
        Map<String, Object> sliceProfile = objectMapper.readValue(value(execution, "ranNfSliceProfile"),
                new TypeReference<Map<String, Object>>() {});
        sliceProfile.put("sliceProfileId", execution.getVariable("ANNF_sliceProfileInstanceId"));
        sliceProfile.put("maxNumberofConns", sliceProfile.get("maxNumberofPDUSession"));
        sliceProfile.put("uLThptPerSlice", sliceProfile.get("expDataRateUL"));
        sliceProfile.put("dLThptPerSlice", sliceProfile.get("expDataRateDL"));

        JsonObject response = new JsonObject();
        JsonObject body = new JsonObject();
        JsonObject input = new JsonObject();
        JsonObject commonHeader = new JsonObject();
        JsonObject payload = new JsonObject();
        JsonObject payloadInput = new JsonObject();
        commonHeader.addProperty("timestamp", formatSdnrTime());
        commonHeader.addProperty("api-ver", "1.0");
        commonHeader.addProperty("originator-id", "testing");
        commonHeader.addProperty("request-id", requestId);
        commonHeader.addProperty("sub-request-id", "1");
        commonHeader.add("flags", new JsonObject());
        Gson jsonConverter = new Gson();
        payloadInput.add("sliceProfile", jsonConverter.toJsonTree(sliceProfile));
        payloadInput.addProperty("RANNSSIId", value(execution, "RANServiceInstanceId"));
        payloadInput.addProperty("NSIID", value(execution, "nsiId"));
        payloadInput.addProperty("RANNFNSSIId", value(execution, "RANNFServiceInstanceId"));
        payloadInput.addProperty("callbackURL", callbackUrl);
        payloadInput.addProperty("globalSubscriberId", value(execution, "globalSubscriberId"));
        payloadInput.addProperty("subscriptionServiceType", value(execution, "subscriptionServiceType"));
        payloadInput.add("additionalproperties", new JsonObject());
        payload.add("input", payloadInput);
        input.add("common-header", commonHeader);
        input.addProperty("action", action);
        input.addProperty("payload", payload.toString());
        body.add("input", input);
        response.add("body", body);
        response.addProperty("version", "1.0");
        response.addProperty("rpc-name", rpcName);
        response.addProperty("correlation-id", (requestId + "-1"));
        response.addProperty("type", "request");
        return response.toString();
    }

    private void createEndPointsInAai(DelegateExecution execution) {
        String type = "endpoint";
        String function = "transport_EP";
        int prefixLength = 24;
        String addressFamily = "ipv4";

        String bh_endpoint = value(execution, "bh_endpoint");
        String bh_routeId = UUID.randomUUID().toString();
        execution.setVariable("tranportEp_ID_bh", bh_routeId);
        String role = "CU";
        String CU_IpAddress = jsonUtil.getJsonValue(bh_endpoint, "ipAddress");
        String LogicalLinkId = jsonUtil.getJsonValue(bh_endpoint, "logicInterfaceId");
        String nextHopInfo = jsonUtil.getJsonValue(bh_endpoint, "nextHopInfo");
        NetworkRoute bh_ep = new NetworkRoute();
        bh_ep.setRouteId(bh_routeId);
        bh_ep.setFunction(function);
        bh_ep.setRole(role);
        bh_ep.setType(type);
        bh_ep.setIpAddress(CU_IpAddress);
        bh_ep.setLogicalInterfaceId(LogicalLinkId);
        bh_ep.setNextHop(nextHopInfo);
        bh_ep.setPrefixLength(prefixLength);
        bh_ep.setAddressFamily(addressFamily);

        String RU_routeId = UUID.randomUUID().toString();
        execution.setVariable("tranportEp_ID_RU", RU_routeId);
        role = "RU";
        NetworkRoute RU_ep = new NetworkRoute();
        RU_ep.setRouteId(RU_routeId);
        RU_ep.setFunction(function);
        RU_ep.setRole(role);
        RU_ep.setType(type);
        RU_ep.setIpAddress("192.168.100.4");
        RU_ep.setLogicalInterfaceId("1234");
        RU_ep.setNextHop("networkId-providerId-10-clientId-0-topologyId-2-nodeId-10.1.1.1-ltpId-512");
        RU_ep.setPrefixLength(prefixLength);
        RU_ep.setAddressFamily(addressFamily);

        String DUIN_routeId = UUID.randomUUID().toString();
        execution.setVariable("tranportEp_ID_DUIN", DUIN_routeId);
        role = "DU";
        NetworkRoute DU_ep = new NetworkRoute();
        DU_ep.setRouteId(DUIN_routeId);
        DU_ep.setFunction(function);
        DU_ep.setRole(role);
        DU_ep.setType(type);
        DU_ep.setIpAddress("192.168.100.5");
        DU_ep.setLogicalInterfaceId("1234");
        DU_ep.setNextHop("networkId-providerId-20-clientId-0-topologyId-2-nodeId-10.2.1.2-ltpId-512");
        DU_ep.setPrefixLength(prefixLength);
        DU_ep.setAddressFamily(addressFamily);

        String DUEG_routeId = UUID.randomUUID().toString();
        execution.setVariable("tranportEp_ID_DUEG", DUEG_routeId);
        NetworkRoute DUEG_ep = new NetworkRoute();
        DUEG_ep.setRouteId(DUEG_routeId);
        DUEG_ep.setFunction(function);
        DUEG_ep.setRole(role);
        DUEG_ep.setType(type);
        DUEG_ep.setIpAddress("192.168.100.5");
        DUEG_ep.setLogicalInterfaceId("1234");
        DUEG_ep.setPrefixLength(prefixLength);
        DUEG_ep.setAddressFamily(addressFamily);
        DUEG_ep.setNextHop("networkId-providerId-10-clientId-0-topologyId-2-nodeId-10.1.1.1-ltpId-512");

        String CUIN_routeId = UUID.randomUUID().toString();
        execution.setVariable("tranportEp_ID_CUIN", CUIN_routeId);
        NetworkRoute CUIN_ep = new NetworkRoute();
        CUIN_ep.setRouteId(CUIN_routeId);
        CUIN_ep.setFunction(function);
        CUIN_ep.setRole(role);
        CUIN_ep.setType(type);
        CUIN_ep.setIpAddress("192.168.100.6");
        CUIN_ep.setLogicalInterfaceId("1234");
        CUIN_ep.setNextHop("networkId-providerId-20-clientId-0-topologyId-2-nodeId-10.2.1.2-ltpId-512");
        CUIN_ep.setPrefixLength(prefixLength);
        CUIN_ep.setAddressFamily(addressFamily);
        try {
            AAIResourcesClient client = new AAIResourcesClient();
            logger.debug("creating bh endpoint . ID : " + bh_routeId + " node details : " + bh_ep.toString());
            AAIResourceUri networkRouteUri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkRoute(bh_routeId));
            client.create(networkRouteUri, bh_ep);
            logger.debug("creating RU endpoint . ID : " + RU_routeId + " node details : " + RU_ep.toString());
            networkRouteUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkRoute(RU_routeId));
            client.create(networkRouteUri, RU_ep);
            logger.debug("creating DUIN endpoint . ID : " + DUIN_routeId + " node details : " + DU_ep.toString());
            networkRouteUri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkRoute(DUIN_routeId));
            client.create(networkRouteUri, DU_ep);
            logger.debug("creating DUEG endpoint . ID : " + DUEG_routeId + " node details : " + DUEG_ep.toString());
            networkRouteUri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkRoute(DUEG_routeId));
            client.create(networkRouteUri, DUEG_ep);
            logger.debug("creating CUIN endpoint . ID : " + CUIN_routeId + " node details : " + CUIN_ep.toString());
            networkRouteUri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkRoute(CUIN_routeId));
            client.create(networkRouteUri, CUIN_ep);

            String AN_NSSI = value(execution, "RANServiceInstanceId");
            Relationship relationship = new Relationship();
            String relatedLink = ("aai/v21/network/network-routes/network-route/%s").formatted(bh_routeId);
            relationship.setRelatedLink(relatedLink);
            relationship.setRelatedTo("network-route");
            relationship.setRelationshipLabel("org.onap.relationships.inventory.ComposedOf");
            createRelationshipInAai(execution, relationship, AN_NSSI);
            String ANNF_serviceInstanceId = value(execution, "RANNFServiceInstanceId");
            relatedLink = ("aai/v21/network/network-routes/network-route/%s").formatted(RU_routeId);
            relationship.setRelatedLink(relatedLink);
            createRelationshipInAai(execution, relationship, ANNF_serviceInstanceId);
            relatedLink = ("aai/v21/network/network-routes/network-route/%s").formatted(DUIN_routeId);
            relationship.setRelatedLink(relatedLink);
            createRelationshipInAai(execution, relationship, ANNF_serviceInstanceId);
            relatedLink = ("aai/v21/network/network-routes/network-route/%s").formatted(DUEG_routeId);
            relationship.setRelatedLink(relatedLink);
            createRelationshipInAai(execution, relationship, ANNF_serviceInstanceId);
            relatedLink = ("aai/v21/network/network-routes/network-route/%s").formatted(CUIN_routeId);
            relationship.setRelatedLink(relatedLink);
            createRelationshipInAai(execution, relationship, ANNF_serviceInstanceId);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in createEndPointsInAai " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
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
            new DoAllocateAccessNSSI().preProcessRequest(execution);
        }
    }

    public static final class GetSubnetCapabilities implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoAllocateAccessNSSI().getSubnetCapabilities(execution);
        }
    }

    public static final class PrepareOperationStatusUpdate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().prepareOperationStatusUpdate(execution);
        }
    }

    public static final class PrepareOofRequestForRanNfNSS implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoAllocateAccessNSSI().prepareOofRequestForRanNfNSS(execution);
        }
    }

    public static final class PrepareTnFhRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoAllocateAccessNSSI().prepareTnFhRequest(execution);
        }
    }

    public static final class PrepareTnMhRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoAllocateAccessNSSI().prepareTnMhRequest(execution);
        }
    }

    public static final class ProcessFhAllocateNssiJobStatusRsp implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().processFhAllocateNssiJobStatusRsp(execution);
        }
    }

    public static final class ProcessOofResponseForRanNSS implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().processOofResponseForRanNSS(execution);
        }
    }

    public static final class PrepareOofRequestForRanNSS implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoAllocateAccessNSSI().prepareOofRequestForRanNSS(execution);
        }
    }

    public static final class ProcessOofResponseForRanNfNSS implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().processOofResponseForRanNfNSS(execution);
        }
    }

    public static final class CreateSdnrRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoAllocateAccessNSSI().createSdnrRequest(execution);
        }
    }

    public static final class ProcessSdnrResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().processSdnrResponse(execution);
        }
    }

    public static final class PrepareDecomposeService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().prepareDecomposeService(execution);
        }
    }

    public static final class ProcessMhAllocateNssiJobStatusRsp implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().processMhAllocateNssiJobStatusRsp(execution);
        }
    }

    public static final class ProcessDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoAllocateAccessNSSI().processDecomposition(execution);
        }
    }

    public static final class ProcessRanNfModifyRsp implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().processRanNfModifyRsp(execution);
        }
    }

    public static final class PrepareModifyAccessNssiInputs implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().prepareModifyAccessNssiInputs(execution);
        }
    }

    public static final class ProcessModifyJobStatusRsp implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().processModifyJobStatusRsp(execution);
        }
    }

    public static final class CreateModifyNssiQueryJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoAllocateAccessNSSI().createModifyNssiQueryJobStatus(execution);
        }
    }

    public static final class PrepareNsstDecomposeService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoAllocateAccessNSSI().prepareNsstDecomposeService(execution);
        }
    }

    public static final class ProcessNsstDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().processNsstDecomposition(execution);
        }
    }

    public static final class CreateSliceProfilesInAai implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().createSliceProfilesInAai(execution);
        }
    }

    public static final class CreateFhAllocateNssiJobQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoAllocateAccessNSSI().createFhAllocateNssiJobQuery(execution);
        }
    }

    public static final class CreateMhAllocateNssiJobQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoAllocateAccessNSSI().createMhAllocateNssiJobQuery(execution);
        }
    }

    public static final class UpdateAaiWithRANInstances implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().updateAaiWithRANInstances(execution);
        }
    }

    public static final class PrepareFailedOperationStatusUpdate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().prepareFailedOperationStatusUpdate(execution);
        }
    }

    public static final class UpdateAairelationships implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateAccessNSSI().updateAairelationships(execution);
        }
    }
}
