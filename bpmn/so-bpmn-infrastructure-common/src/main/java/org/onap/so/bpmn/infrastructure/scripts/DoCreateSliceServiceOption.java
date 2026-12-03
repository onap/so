/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 # Copyright (c) 2020, CMCC Technologies Co., Ltd.
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
 #
 # Licensed under the Apache License, Version 2.0 (the "License")
 # you may not use this file except in compliance with the License.
 # You may obtain a copy of the License at
 #
 #       http://www.apache.org/licenses/LICENSE-2.0
 #
 # Unless required by applicable law or agreed to in writing, software
 # distributed under the License is distributed on an "AS IS" BASIS,
 # WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 # See the License for the specific language governing permissions and
 # limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.infrastructure.scripts;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.MalformedURLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.codehaus.groovy.runtime.typehandling.DefaultTypeTransformation;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.so.beans.nsmf.EsrInfo;
import org.onap.so.beans.nsmf.NetworkType;
import org.onap.so.beans.nsmf.NssmfAdapterNBIRequest;
import org.onap.so.beans.nsmf.QuerySubnetCapability;
import org.onap.so.beans.nsmf.SliceProfileAdapter;
import org.onap.so.beans.nsmf.SliceTaskInfo;
import org.onap.so.beans.nsmf.SliceTaskParamsAdapter;
import org.onap.so.beans.nsmf.oof.SubnetCapability;
import org.onap.so.beans.nsmf.oof.SubnetType;
import org.onap.so.beans.nsmf.oof.TemplateInfo;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.NssmfAdapterUtils;
import org.onap.so.bpmn.common.scripts.OofUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.domain.AllottedResource;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

public class DoCreateSliceServiceOption extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(DoCreateSliceServiceOption.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private OofUtils oofUtils = new OofUtils(this);

    private AAISliceUtil aaiSliceUtil = new AAISliceUtil();

    private static final ObjectMapper objectMapper = new ObjectMapper();

    private NssmfAdapterUtils nssmfAdapterUtils = new NssmfAdapterUtils(getHttpClientFactory(), jsonUtil);

    private static final String QUERY_SUB_NET_CAPABILITY = "/api/rest/provMns/v1/NSS/subnetCapabilityQuery";

    private static final String QUERY_NSSI_SELECTION_CAPABILITY = "/api/rest/provMns/v1/NSS/NSSISelectionCapability";

    @Override
    public void preProcessRequest(DelegateExecution execution) {}

    /**
     * prepare the params for decompose nst
     *
     * @param execution
     */
    public void prepareDecomposeNST(DelegateExecution execution) {

        SliceTaskParamsAdapter sliceTaskParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        String modelUuid = sliceTaskParams.getNSTInfo().getUUID();
        String modelInvariantUuid = sliceTaskParams.getNSTInfo().getInvariantUUID();

        String serviceModelInfo = ("{\n" + "            \"modelInvariantUuid\":\"%s\",\n"
                + "            \"modelUuid\":\"%s\",\n" + "            \"modelVersion\":\"\"\n" + "             }")
                        .formatted(modelInvariantUuid, modelUuid);
        execution.setVariable("nstServiceModelInfo", serviceModelInfo);
    }

    /**
     * process the result of NST Decomposition
     *
     * @param execution
     */
    public void processDecompositionNST(DelegateExecution execution) {

        List<TemplateInfo> nsstInfos = new ArrayList<>();
        ServiceDecomposition nstServiceDecomposition =
                (ServiceDecomposition) (ServiceDecomposition) execution.getVariable("nstServiceDecomposition");

        List<AllottedResource> allottedResources = nstServiceDecomposition.getAllottedResources();
        for (AllottedResource allottedResource : allottedResources) {
            TemplateInfo nsstInfo = new TemplateInfo();
            nsstInfo.setUUID(allottedResource.getProvidingServiceModelUuid());
            nsstInfo.setInvariantUUID(allottedResource.getProvidingServiceModelInvariantUuid());
            nsstInfo.setName(allottedResource.getProvidingServiceModelName());
            nsstInfos.add(nsstInfo);
        }
        execution.setVariable("nsstInfos", nsstInfos);

        execution.setVariable("maxNsstIndex", allottedResources.size() - 1);
        execution.setVariable("currentNsstIndex", 0);

        List<ServiceDecomposition> nsstServiceDecompositions = new ArrayList<>();
        execution.setVariable("nsstServiceDecompositions", nsstServiceDecompositions);
    }

    /**
     * prepare the params for decompose nsst
     *
     * @param execution
     */
    public void prepareDecomposeNSST(DelegateExecution execution) {

        List<TemplateInfo> nsstInfos = (List<TemplateInfo>) execution.getVariable("nsstInfos");
        int index = DefaultTypeTransformation.intUnbox(execution.getVariable("currentNsstIndex"));

        String modelUuid = nsstInfos.get(index).getUUID();
        String modelInvariantUuid = nsstInfos.get(index).getInvariantUUID();

        String serviceModelInfo = ("{\n" + "            \"modelInvariantUuid\":\"%s\",\n"
                + "            \"modelUuid\":\"%s\",\n" + "            \"modelVersion\":\"\"\n" + "             }")
                        .formatted(modelInvariantUuid, modelUuid);
        execution.setVariable("nsstServiceModelInfo", serviceModelInfo);
    }

    /**
     * process the result of NSST Decomposition
     *
     * @param execution
     */
    public void processDecompositionNSST(DelegateExecution execution) {
        List<ServiceDecomposition> nsstServiceDecompositions =
                (List<ServiceDecomposition>) execution.getVariable("nsstServiceDecompositions");

        ServiceDecomposition nsstServiceDecomposition =
                (ServiceDecomposition) (ServiceDecomposition) execution.getVariable("nsstServiceDecomposition");

        nsstServiceDecompositions.add(nsstServiceDecomposition);

        execution.setVariable("nsstServiceDecompositions", nsstServiceDecompositions);

        int num = DefaultTypeTransformation.intUnbox(execution.getVariable("maxNsstIndex"));
        int index = DefaultTypeTransformation.intUnbox(execution.getVariable("currentNsstIndex"));

        List<TemplateInfo> nsstInfos = (List<TemplateInfo>) execution.getVariable("nsstInfos");
        nsstInfos.get(index).setName(nsstServiceDecomposition.getModelInfo().getModelName());
        execution.setVariable("nsstInfos", nsstInfos);
        execution.setVariable("currentNsstIndex", index + 1);

        if (index >= num) {
            execution.setVariable("nsstHandleContinue", false);
        } else {
            execution.setVariable("nsstHandleContinue", true);
        }
    }

    /**
     * set nsst info to sliceTaskParams by type
     *
     * @param execution
     */
    public void handleNsstByType(DelegateExecution execution) throws IOException {

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        List<ServiceDecomposition> nsstServiceDecompositions =
                (List<ServiceDecomposition>) execution.getVariable("nsstServiceDecompositions");

        List<SubnetCapability> subnetCapabilities = new ArrayList<>();

        if (nsstServiceDecompositions == null) {
            nsstServiceDecompositions = List.of();
        }
        for (ServiceDecomposition serviceDecomposition : nsstServiceDecompositions) {
            handleByType(execution, serviceDecomposition, sliceParams, subnetCapabilities);
        }

        execution.setVariable("sliceTaskParams", sliceParams);
        execution.setVariable("subnetCapabilities", subnetCapabilities);
        execution.setVariable("queryNsiFirst", true);
        logger.debug("sliceTaskParams= " + sliceParams.toString());
    }

    private void handleByType(DelegateExecution execution, ServiceDecomposition serviceDecomposition,
            SliceTaskParamsAdapter sliceParams, List<SubnetCapability> subnetCapabilities) throws IOException {
        ModelInfo modelInfo = serviceDecomposition.getModelInfo();
        String vendor = serviceDecomposition.getServiceRole();
        SubnetType subnetType = convertServiceCategory(serviceDecomposition.getServiceCategory());

        if (subnetType == null) {
            String message = "Get subnetType failed, modelUUId=" + modelInfo.getModelUuid();
            logger.error(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, message);
        }
        SliceTaskInfo<SliceProfileAdapter> task = taskInfo(sliceParams, subnetType);
        task.setVendor(vendor);
        task.setSubnetType(subnetType);
        task.setNetworkType(subnetType.getNetworkType());
        task.getNSSTInfo().setUUID(modelInfo.getModelUuid());
        task.getNSSTInfo().setInvariantUUID(modelInfo.getModelInvariantUuid());
        task.getNSSTInfo().setName(modelInfo.getModelName());
        String response = querySubnetCapability(execution, vendor, subnetType);
        if (!StringUtils.isEmpty(response)) {
            SubnetCapability subnetCapability = new SubnetCapability();
            Map<String, Object> result = objectMapper.readValue(response, new TypeReference<Map<String, Object>>() {});
            for (Map.Entry<String, Object> entry : result.entrySet()) {
                subnetCapability.setDomainType(entry.getKey());
                subnetCapability.setCapabilityDetails(entry.getValue());
            }
            subnetCapabilities.add(subnetCapability);
        }
    }

    /**
     * get subnetType from serviceCategory
     *
     * @return
     */
    private SubnetType convertServiceCategory(String serviceCategory) {
        if (serviceCategory != null && serviceCategory.matches("CN.*")) {
            return SubnetType.CN;
        }
        if (serviceCategory != null && serviceCategory.matches("AN.*")) {
            return SubnetType.AN;
        }
        if (serviceCategory != null && serviceCategory.matches("TN.*BH.*")) {
            return SubnetType.TN_BH;
        }
        if (serviceCategory != null && serviceCategory.matches("TN.*MH.*")) {
            return SubnetType.TN_MH;
        }
        if (serviceCategory != null && serviceCategory.matches("TN.*FH.*")) {
            return SubnetType.TN_FH;
        }

        return null;
    }

    /**
     * query Subnet Capability of TN AN CN
     *
     * @param execution
     */
    private String querySubnetCapability(DelegateExecution execution, String vendor, SubnetType subnetType)
            throws MalformedURLException {

        String response = nssmfAdapterUtils.sendPostRequestNSSMF(execution, QUERY_SUB_NET_CAPABILITY,
                buildQuerySubnetCapRequest(vendor, subnetType));
        return response;
    }

    /**
     * build request body for querying Subnet Capability
     *
     * @param vendor
     * @param subnetTypes
     * @param networkType
     * @return
     */
    private static NssmfAdapterNBIRequest buildQuerySubnetCapRequest(String vendor, SubnetType subnetType) {
        NssmfAdapterNBIRequest request = new NssmfAdapterNBIRequest();

        List<String> subnetTypes = new ArrayList<>();
        subnetTypes.add(subnetType.getSubnetType());

        QuerySubnetCapability req = new QuerySubnetCapability();
        req.setSubnetTypes(subnetTypes);

        request.setSubnetCapabilityQuery(req);

        EsrInfo esrInfo = new EsrInfo();
        esrInfo.setVendor(vendor);
        esrInfo.setNetworkType(subnetType.getNetworkType());
        request.setEsrInfo(esrInfo);

        return request;
    }

    /**
     * todo: need rewrite prepare select nsi request
     *
     * @param execution
     */
    public void preNSIRequest(DelegateExecution execution) {
        boolean preferReuse =
                DefaultTypeTransformation.castToBoolean(execution.getVariable("needQuerySliceProfile")) ? false : true;

        String urlString = UrnPropertiesReader.getVariable("mso.oof.endpoint", execution);
        logger.debug("get NSI option OOF Url: " + urlString);

        String requestId = value(execution, "msoRequestId");
        String messageType = "NSISelectionResponse";

        execution.setVariable("nsiSelectionUrl", "/api/oof/selection/nsi/v1");
        execution.setVariable("nsiSelection_messageType", messageType);
        execution.setVariable("nsiSelection_correlator", requestId);
        String timeout = UrnPropertiesReader.getVariable("mso.adapters.oof.timeout", execution);
        execution.setVariable("nsiSelection_timeout", timeout);

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        Map<String, Object> profileInfo = sliceParams.getServiceProfile();
        profileInfo.remove("profileId");
        TemplateInfo nstInfo = sliceParams.getNSTInfo();

        List<TemplateInfo> nsstInfos = (List<TemplateInfo>) execution.getVariable("nsstInfos");

        List<SubnetCapability> subnetCapabilities =
                (List<SubnetCapability>) execution.getVariable("subnetCapabilities");

        String oofRequest = oofUtils.buildSelectNSIRequest(requestId, nstInfo, nsstInfos, messageType, profileInfo,
                subnetCapabilities, 600, preferReuse);

        execution.setVariable("nsiSelection_oofRequest", oofRequest);
        logger.debug("Sending request to OOF: " + oofRequest);
    }

    /**
     * process select nsi response
     *
     * @param execution
     */
    public void processNSIResp(DelegateExecution execution) throws JsonProcessingException {

        SliceTaskParamsAdapter sliceTaskParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        String oofResponse = value(execution, "nsiSelection_oofResponse");
        logger.debug("NSI oofResponse is: " + oofResponse);
        execution.setVariable("oofResponse", oofResponse);

        Map<String, Object> resMap = objectMapper.readValue(oofResponse, new TypeReference<Map<String, Object>>() {});
        String requestStatus = Objects.toString(resMap.get("requestStatus"), null);
        if (!StringUtils.isEmpty(requestStatus) && "error".equals(requestStatus)) {
            exceptionUtil.buildWorkflowException(execution, 7000, "get nsi from oof error: " + oofResponse);
            return;
        }

        List<Map<String, Object>> nsiSolutions = (List<Map<String, Object>>) resMap.get("solutions");

        Map<String, Object> solution = nsiSolutions == null ? null : nsiSolutions.get(0);

        if (solution != null) {
            if (DefaultTypeTransformation.castToBoolean(execution.getVariable("queryNsiFirst"))) {
                if (DefaultTypeTransformation.castToBoolean(solution.get("existingNSI"))) {
                    processSharedNSI(solution, sliceTaskParams, execution);
                    execution.setVariable("needQuerySliceProfile", true);
                } else {
                    processNewSliceProfiles(solution, sliceTaskParams);
                    execution.setVariable("needQuerySliceProfile", false);
                }
                execution.setVariable("queryNsiFirst", false);
            } else {
                processNewSliceProfiles(solution, sliceTaskParams);
                execution.setVariable("needQuerySliceProfile", false);
            }
        }
        execution.setVariable("sliceTaskParams", sliceTaskParams);
        logger.debug("after req to oof for nis select, sliceTaskParams = " + sliceTaskParams);
        logger.debug("*** Completed options Call to OOF ***");
    }

    private void processSharedNSI(Map<String, Object> solution, SliceTaskParamsAdapter sliceParams,
            DelegateExecution execution) {
        Map<?, ?> sharedNSISolution = (Map<?, ?>) solution.get("sharedNSISolution");
        String nsiId = Objects.toString(sharedNSISolution.get("NSIId"), null);
        sliceParams.setSuggestNsiId(nsiId);
        sliceParams.setSuggestNsiName(Objects.toString(sharedNSISolution.get("NSIName"), null));

        List<String> nssiIds = aaiSliceUtil.getNSSIIdList(execution, nsiId);
        List<ServiceInstance> nssiInstances = aaiSliceUtil.getNSSIListFromAAI(execution, nssiIds);
        Map<String, Object> nssiSolution = new HashMap<>();
        for (ServiceInstance instance : nssiInstances) {
            nssiSolution.put("NSSIId", instance.getServiceInstanceId());
            nssiSolution.put("NSSIName", instance.getServiceInstanceName());
            String workloadContext = instance.getWorkloadContext();
            SubnetType subnetType = workloadContext == null ? null : SubnetType.valueOf(workloadContext);
            processNssiResult(sliceParams, subnetType, nssiSolution);
        }
    }

    private void processNewSliceProfiles(Map<String, Object> solution, SliceTaskParamsAdapter sliceParams)
            throws JsonProcessingException {
        Map<String, Object> newNSISolution = (Map<String, Object>) solution.get("newNSISolution");
        List<Map> sliceProfiles = (List<Map>) newNSISolution.get("sliceProfiles");
        handleSliceProfiles(sliceProfiles, sliceParams);
    }

    public static Object handleSliceProfiles(List<Map> sliceProfiles, SliceTaskParamsAdapter sliceParams)
            throws JsonProcessingException {
        if (sliceProfiles == null) {
            return null;
        }
        for (Map<?, ?> sliceProfile : sliceProfiles) {
            String domainType = Objects.toString(sliceProfile.get("domainType"), null);
            sliceProfile.remove("domainType");
            SliceProfileAdapter profile = objectMapper.readValue(objectMapper.writeValueAsString(sliceProfile),
                    SliceProfileAdapter.class);
            SubnetType subnetType = switch (domainType.toLowerCase()) {
                case "tn_bh" -> SubnetType.TN_BH;
                case "tn_fh" -> SubnetType.TN_FH;
                case "tn_mh" -> SubnetType.TN_MH;
                case "an_nf" -> SubnetType.AN_NF;
                case "an" -> SubnetType.AN;
                case "cn" -> SubnetType.CN;
                default -> null;
            };
            if (subnetType != null) {
                taskInfo(sliceParams, subnetType).setSliceProfile(profile);
            }
        }
        return null;
    }

    /**
     * get NSSI Selection Capability for AN
     *
     * @param execution
     */
    public void getNSSISelectionCap4AN(DelegateExecution execution) throws IOException {

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        String vendor = sliceParams.getAnSliceTaskInfo().getVendor();

        String strRequest = buildNSSISelectionReq(vendor, NetworkType.ACCESS);

        String response =
                nssmfAdapterUtils.sendPostRequestNSSMF(execution, QUERY_NSSI_SELECTION_CAPABILITY, strRequest);

        Map<String, Object> resMap = objectMapper.readValue(response, new TypeReference<Map<String, Object>>() {});

        String selection = Objects.toString(resMap.get("selection"), null);

        if ("NSMF".equalsIgnoreCase(selection)) {
            execution.setVariable("NEED_AN_NSSI_SELECTION", true);
        }
    }

    /**
     * get NSSI Selection Capability for TN
     *
     * @param execution
     */
    public void getNSSISelectionCap4TN(DelegateExecution execution) throws IOException {

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        String vendor = sliceParams.getTnBHSliceTaskInfo().getVendor();

        String strRequest = buildNSSISelectionReq(vendor, NetworkType.TRANSPORT);

        String response =
                nssmfAdapterUtils.sendPostRequestNSSMF(execution, QUERY_NSSI_SELECTION_CAPABILITY, strRequest);

        Map<String, Object> resMap = objectMapper.readValue(response, new TypeReference<Map<String, Object>>() {});

        String selection = Objects.toString(resMap.get("selection"), null);

        if ("NSMF".equalsIgnoreCase(selection)) {
            execution.setVariable("NEED_TN_NSSI_SELECTION", true);
        }
    }

    /**
     * get NSSI Selection Capability for CN
     *
     * @param execution
     */
    public void getNSSISelectionCap4CN(DelegateExecution execution) throws IOException {

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        String vendor = sliceParams.getCnSliceTaskInfo().getVendor();

        String strRequest = buildNSSISelectionReq(vendor, NetworkType.CORE);

        String response =
                nssmfAdapterUtils.sendPostRequestNSSMF(execution, QUERY_NSSI_SELECTION_CAPABILITY, strRequest);

        Map<String, Object> resMap = objectMapper.readValue(response, new TypeReference<Map<String, Object>>() {});

        String selection = Objects.toString(resMap.get("selection"), null);

        if ("NSMF".equalsIgnoreCase(selection)) {

        }
    }

    /**
     * build NSSI Selection Capability Request body to nssmf adapter
     *
     * @param vendor
     * @param networkType
     * @return
     */
    private static String buildNSSISelectionReq(String vendor, NetworkType networkType) throws JsonProcessingException {
        NssmfAdapterNBIRequest request = new NssmfAdapterNBIRequest();
        EsrInfo esrInfo = new EsrInfo();
        esrInfo.setVendor(vendor);
        esrInfo.setNetworkType(networkType);
        request.setEsrInfo(esrInfo);

        return objectMapper.writeValueAsString(request);
    }

    /**
     * if exist nssi need to select
     *
     * @param execution
     */
    public void handleNssiSelect(DelegateExecution execution) {

        SliceTaskParamsAdapter sliceTaskParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        boolean needCnNssiSelection =
                DefaultTypeTransformation.castToBoolean(execution.getVariable("NEED_CN_NSSI_SELECTION"));
        boolean needAnNssiSelection =
                DefaultTypeTransformation.castToBoolean(execution.getVariable("NEED_AN_NSSI_SELECTION"));
        boolean needTnNssiSelection =
                DefaultTypeTransformation.castToBoolean(execution.getVariable("NEED_TN_NSSI_SELECTION"));

        List<Map> nssiNeedHandlerInfos = new ArrayList<>();
        // The existing workflow queues references to this same map for each selected domain.
        Map<String, Object> nssiNeedHandlerMap = new HashMap<>();

        if (needCnNssiSelection) {
            nssiNeedHandlerMap.put("subnetType", sliceTaskParams.getCnSliceTaskInfo().getSubnetType());
            nssiNeedHandlerMap.put("nsstInfo", sliceTaskParams.getCnSliceTaskInfo().getNSSTInfo());
            nssiNeedHandlerMap.put("sliceProfile", sliceTaskParams.getCnSliceTaskInfo().getSliceProfile());
            nssiNeedHandlerInfos.add(nssiNeedHandlerMap);
        }
        if (needAnNssiSelection) {
            nssiNeedHandlerMap.clear();
            nssiNeedHandlerMap.put("subnetType", sliceTaskParams.getAnSliceTaskInfo().getSubnetType());
            nssiNeedHandlerMap.put("nsstInfo", sliceTaskParams.getAnSliceTaskInfo().getNSSTInfo());
            nssiNeedHandlerMap.put("sliceProfile", sliceTaskParams.getAnSliceTaskInfo().getSliceProfile());
            nssiNeedHandlerInfos.add(nssiNeedHandlerMap);
        }
        if (needTnNssiSelection) {
            nssiNeedHandlerMap.clear();
            nssiNeedHandlerMap.put("subnetType", sliceTaskParams.getTnBHSliceTaskInfo().getSubnetType());
            nssiNeedHandlerMap.put("nsstInfo", sliceTaskParams.getTnBHSliceTaskInfo().getNSSTInfo());
            nssiNeedHandlerMap.put("sliceProfile", sliceTaskParams.getTnBHSliceTaskInfo().getSliceProfile());
            nssiNeedHandlerInfos.add(nssiNeedHandlerMap);

            nssiNeedHandlerMap.clear();
            nssiNeedHandlerMap.put("subnetType", sliceTaskParams.getTnMHSliceTaskInfo().getSubnetType());
            nssiNeedHandlerMap.put("nsstInfo", sliceTaskParams.getTnMHSliceTaskInfo().getNSSTInfo());
            nssiNeedHandlerMap.put("sliceProfile", sliceTaskParams.getTnMHSliceTaskInfo().getSliceProfile());
            nssiNeedHandlerInfos.add(nssiNeedHandlerMap);

            nssiNeedHandlerMap.clear();
            nssiNeedHandlerMap.put("subnetType", sliceTaskParams.getTnFHSliceTaskInfo().getSubnetType());
            nssiNeedHandlerMap.put("nsstInfo", sliceTaskParams.getTnFHSliceTaskInfo().getNSSTInfo());
            nssiNeedHandlerMap.put("sliceProfile", sliceTaskParams.getTnFHSliceTaskInfo().getSliceProfile());
            nssiNeedHandlerInfos.add(nssiNeedHandlerMap);

        }

        if (nssiNeedHandlerInfos.size() > 0) {
            execution.setVariable("needSelectNssi", true);
            execution.setVariable("currNssiIndex", 0);
            execution.setVariable("nssiNeedHandlerInfos", nssiNeedHandlerInfos);
        } else {
            execution.setVariable("needSelectNssi", false);
        }

        execution.setVariable("sliceTaskParams", sliceTaskParams);
    }

    /**
     * prepare select nssi request
     *
     * @param execution
     */
    public void preNSSIRequest(DelegateExecution execution) {

        List<Map> nssiNeedHandlerInfos = (List<Map>) execution.getVariable("nssiNeedHandlerInfos");

        int currNssiIndex = DefaultTypeTransformation.intUnbox(execution.getVariable("currNssiIndex"));
        Map nssiNeedHandlerInfo = nssiNeedHandlerInfos.get(currNssiIndex);

        TemplateInfo nsstInfo = (TemplateInfo) nssiNeedHandlerInfo.get("nsstInfo");
        SliceProfileAdapter sliceProfileInfo = (SliceProfileAdapter) nssiNeedHandlerInfo.get("sliceProfile");

        Map profileInfo = objectMapper.convertValue(sliceProfileInfo, new TypeReference<Map<String, Object>>() {});
        profileInfo.values().removeIf(Objects::isNull);

        String urlString = UrnPropertiesReader.getVariable("mso.oof.endpoint", execution);
        logger.debug("get NSI option OOF Url: " + urlString);

        String requestId = value(execution, "msoRequestId");
        String messageType = "NSSISelectionResponse";

        execution.setVariable("nssiSelectionUrl", "/api/oof/selection/nssi/v1");
        execution.setVariable("nssiSelection_messageType", messageType);
        execution.setVariable("nssiSelection_correlator", requestId);
        String timeout = UrnPropertiesReader.getVariable("mso.adapters.oof.timeout", execution);
        execution.setVariable("nssiSelection_timeout", timeout);

        String oofRequest = oofUtils.buildSelectNSSIRequest(requestId, messageType, nsstInfo.getUUID(),
                nsstInfo.getInvariantUUID(), nsstInfo.getName(), profileInfo);

        execution.setVariable("nssiSelection_oofRequest", oofRequest);
        logger.debug("Sending request to OOF: " + oofRequest);
    }

    /**
     * process select nssi response
     *
     * @param execution
     */
    public void processNSSIResp(DelegateExecution execution) throws JsonProcessingException {

        List<Map> nssiNeedHandlerInfos = (List<Map>) execution.getVariable("nssiNeedHandlerInfos");

        int currNssiIndex = DefaultTypeTransformation.intUnbox(execution.getVariable("currNssiIndex"));
        Map nssiNeedHandlerInfo = nssiNeedHandlerInfos.get(currNssiIndex);
        SubnetType subnetType = (SubnetType) nssiNeedHandlerInfo.get("subnetType");

        SliceTaskParamsAdapter sliceTaskParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        String OOFResponse = value(execution, "nssiSelection_oofResponse");
        logger.debug("NSI OOFResponse is: " + OOFResponse);
        execution.setVariable("OOFResponse", OOFResponse);

        Map<String, Object> resMap = objectMapper.readValue(OOFResponse, new TypeReference<Map<String, Object>>() {});
        List<Map<String, Object>> nsiSolutions = (List<Map<String, Object>>) resMap.get("solutions");

        if (nsiSolutions.size() >= 1) {
            Map<String, Object> solution = nsiSolutions.get(0);
            processNssiResult(sliceTaskParams, subnetType, solution);
        }

        execution.setVariable("sliceTaskParams", sliceTaskParams);

        logger.debug("*** Completed options Call to OOF ***");

        logger.debug("start parseServiceProfile");

        logger.debug("end parseServiceProfile");

        if (currNssiIndex >= nssiNeedHandlerInfos.size() - 1) {
            execution.setVariable("needSelectNssi", false);
        } else {
            execution.setVariable("currNssiIndex", currNssiIndex + 1);
            execution.setVariable("needSelectNssi", true);
        }

    }

    private void processNssiResult(SliceTaskParamsAdapter sliceTaskParams, SubnetType subnetType,
            Map<String, Object> solution) {
        if (subnetType == null || subnetType == SubnetType.AN_NF) {
            return;
        }
        SliceTaskInfo<SliceProfileAdapter> task = taskInfo(sliceTaskParams, subnetType);
        task.setSuggestNssiId(Objects.toString(solution.get("NSSIId"), null));
        task.setSuggestNssiName(Objects.toString(solution.get("NSSIName"), null));
    }

    private static SliceTaskInfo<SliceProfileAdapter> taskInfo(SliceTaskParamsAdapter sliceParams, SubnetType type) {
        return switch (type) {
            case TN_BH -> sliceParams.getTnBHSliceTaskInfo();
            case TN_MH -> sliceParams.getTnMHSliceTaskInfo();
            case TN_FH -> sliceParams.getTnFHSliceTaskInfo();
            case AN_NF -> sliceParams.getAnNFSliceTaskInfo();
            case AN -> sliceParams.getAnSliceTaskInfo();
            case CN -> sliceParams.getCnSliceTaskInfo();
        };
    }

    private static String value(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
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

    public OofUtils getOofUtils() {
        return oofUtils;
    }

    public void setOofUtils(OofUtils oofUtils) {
        this.oofUtils = oofUtils;
    }

    public AAISliceUtil getAaiSliceUtil() {
        return aaiSliceUtil;
    }

    public void setAaiSliceUtil(AAISliceUtil aaiSliceUtil) {
        this.aaiSliceUtil = aaiSliceUtil;
    }

    public static final class PrepareDecomposeNST implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceOption().prepareDecomposeNST(execution);
        }
    }

    public static final class ProcessDecompositionNST implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceOption().processDecompositionNST(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceOption().preProcessRequest(execution);
        }
    }

    public static final class GetNSSISelectionCap4TN implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoCreateSliceServiceOption().getNSSISelectionCap4TN(execution);
        }
    }

    public static final class GetNSSISelectionCap4CN implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoCreateSliceServiceOption().getNSSISelectionCap4CN(execution);
        }
    }

    public static final class GetNSSISelectionCap4AN implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoCreateSliceServiceOption().getNSSISelectionCap4AN(execution);
        }
    }

    public static final class PreNSSIRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceOption().preNSSIRequest(execution);
        }
    }

    public static final class ProcessNSSIResp implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoCreateSliceServiceOption().processNSSIResp(execution);
        }
    }

    public static final class PrepareDecomposeNSST implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceOption().prepareDecomposeNSST(execution);
        }
    }

    public static final class ProcessDecompositionNSST implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceOption().processDecompositionNSST(execution);
        }
    }

    public static final class HandleNsstByType implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoCreateSliceServiceOption().handleNsstByType(execution);
        }
    }

    public static final class ProcessNSIResp implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoCreateSliceServiceOption().processNSIResp(execution);
        }
    }

    public static final class PreNSIRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceOption().preNSIRequest(execution);
        }
    }

    public static final class HandleNssiSelect implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceOption().handleNssiSelect(execution);
        }
    }
}
