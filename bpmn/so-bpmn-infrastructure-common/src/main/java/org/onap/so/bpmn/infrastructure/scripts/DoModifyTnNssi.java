/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020 Huawei Technologies Co., Ltd. All rights reserved.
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

import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.AllottedResource;
import org.onap.aai.domain.yang.AllottedResources;
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aai.domain.yang.SliceProfile;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isEmpty;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

public class DoModifyTnNssi extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoModifyTnNssi.class);
    private String prefix = "TNMOD_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private TnNssmfUtils tnNssmfUtils = new TnNssmfUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("Start preProcessRequest");
        execution.setVariable("prefix", prefix);
        String msg = "";

        try {
            execution.setVariable("startTime", System.currentTimeMillis());
            msg = tnNssmfUtils.getExecutionInputParams(execution);
            logger.debug("Modify TN NSSI input parameters: " + msg);

            execution.setVariable("prefix", prefix);

            tnNssmfUtils.setSdncCallbackUrl(execution, true);
            logger.debug("SDNC Callback URL: " + execution.getVariable("sdncCallbackUrl"));

            String additionalPropJsonStr = Objects.toString(execution.getVariable("sliceParams"), null);
            if (isBlank(additionalPropJsonStr)) {
                msg = "ERROR: additionalPropJsonStr is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            String sliceServiceInstanceId = Objects.toString(execution.getVariable("serviceInstanceID"), null);
            if (isBlank(sliceServiceInstanceId)) {
                msg = "ERROR: sliceServiceInstanceId is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }
            execution.setVariable("sliceServiceInstanceId", sliceServiceInstanceId);

            String sliceServiceInstanceName = Objects.toString(execution.getVariable("servicename"), null);
            execution.setVariable("sliceServiceInstanceName", sliceServiceInstanceName);

            String operationId = UUID.randomUUID().toString();
            execution.setVariable("operationId", operationId);

            String modelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
            String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
            if (isEmpty(modelUuid)) {
                modelUuid = tnNssmfUtils.getModelUuidFromServiceInstance(sliceServiceInstanceId);
            }

            execution.setVariable("isDebugLogEnabled", true);
            String serviceModelInfo = ("{\n            \"modelInvariantUuid\":\"%s\","
                    + "\n            \"modelUuid\":\"%s\",\n            \"modelVersion\":\"\"\n             }")
                            .formatted(modelInvariantUuid, modelUuid);
            execution.setVariable("serviceModelInfo", serviceModelInfo);

            tnNssmfUtils.setExecVarFromJsonStr(execution, additionalPropJsonStr, "sliceProfile", "sliceProfile", true);

            tnNssmfUtils.setExecVarFromJsonStr(execution, additionalPropJsonStr, "transportSliceNetworks",
                    "transportSliceNetworks", true);
            logger.debug("transportSliceNetworks: " + execution.getVariable("transportSliceNetworks"));

            tnNssmfUtils.setExecVarFromJsonStr(execution, additionalPropJsonStr, "nsiInfo", "nsiInfo", true);

            if (isBlank(tnNssmfUtils.setExecVarFromJsonIfExists(execution, additionalPropJsonStr, "enableSdnc",
                    "enableSdnc"))) {
                tnNssmfUtils.setEnableSdncConfig(execution);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug("Finish preProcessRequest");
    }

    public void deleteServiceInstance(DelegateExecution execution) {
        try {
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(Objects.toString(execution.getVariable("globalSubscriberId"), null))
                    .serviceSubscription(Objects.toString(execution.getVariable("subscriptionServiceType"), null))
                    .serviceInstance(Objects.toString(execution.getVariable("serviceInstanceID"), null)));
            client.delete(uri);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoDeallocateTnNssi.deleteServiceInstance. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void getExistingServiceInstance(DelegateExecution execution) {
        String serviceInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);

        AAIResourcesClient resourceClient = getAAIClient();
        AAIResourceUri ssServiceuri =
                AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));

        try {
            Optional<ServiceInstance> ssOpt = resourceClient.get(ServiceInstance.class, ssServiceuri);
            if (ssOpt.isPresent()) {
                ServiceInstance ss = ssOpt.get();
                AllottedResources ars = tnNssmfUtils.getAllottedResourcesFromAai(execution, serviceInstanceId, true);
                if (ars != null) {
                    List<AllottedResource> arList = ars.getAllottedResource();
                    List<String> arIdList = new ArrayList<>();
                    Map<String, String> policyMap = new HashMap<>();
                    Map<String, List<String>> logicalLinksMap = new HashMap<>();
                    for (AllottedResource ar : arList) {
                        String arId = ar.getId();
                        arIdList.add(arId);
                        String policyId = tnNssmfUtils.getPolicyIdFromAr(execution, serviceInstanceId, arId, true);
                        policyMap.put(arId, policyId);
                        List<String> logicalLinkList =
                                tnNssmfUtils.getLogicalLinkNamesFromAr(execution, serviceInstanceId, arId, true);
                        logicalLinksMap.put(arId, logicalLinkList);
                    }
                    execution.setVariable("arIdList", arIdList);
                    execution.setVariable("arPolicyMap", policyMap);
                    execution.setVariable("arLogicalLinkMap", logicalLinksMap);
                } else {
                    logger.error("getExistingServiceInstance: getAllottedResources() returned null. ss={}", ss);
                }
            } else {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "Service instance was not found in aai to " + "associate allotted resource for service :"
                                + serviceInstanceId);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in getExistingServiceInstance. " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void updateTnNssiInAAI(DelegateExecution execution) {
        getExistingServiceInstance(execution);
        updateTsciNetworks(execution);
    }

    public void updateServiceInstance(DelegateExecution execution) {
        String ssInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);
        try {
            ServiceInstance ss = new ServiceInstance();
            // ss.setServiceInstanceId(ssInstanceId)
            String serviceStatus = "modified";
            ss.setOrchestrationStatus(serviceStatus);
            ss.setEnvironmentContext("tn");
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(Objects.toString(execution.getVariable("globalSubscriberId"), null))
                    .serviceSubscription(Objects.toString(execution.getVariable("subscriptionServiceType"), null))
                    .serviceInstance(ssInstanceId));
            client.update(uri, ss);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateTnNssiInstance.createServiceInstance. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void updateSliceProfile(DelegateExecution execution) {

        String sliceserviceInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);
        String sliceProfileStr = Objects.toString(execution.getVariable("sliceProfile"), null);
        String sliceProfileId = Objects.toString(execution.getVariable("sliceProfileId"), null);
        SliceProfile sliceProfile = new SliceProfile();
        sliceProfile.setProfileId(sliceProfileId);
        sliceProfile.setLatency(Integer.parseInt(jsonUtil.getJsonValue(sliceProfileStr, "latency")));
        sliceProfile.setResourceSharingLevel(jsonUtil.getJsonValue(sliceProfileStr, "resourceSharingLevel"));
        setOptionalProfileField(sliceProfile, "setSNssai", String.class,
                tnNssmfUtils.getFirstSnssaiFromSliceProfile(sliceProfileStr));

        setOptionalProfileField(sliceProfile, "setE2ELatency", Integer.class,
                Integer.parseInt(jsonUtil.getJsonValue(sliceProfileStr, "latency")));
        sliceProfile.setMaxBandwidth(Integer.parseInt(jsonUtil.getJsonValue(sliceProfileStr, "maxBandwidth")));

        setOptionalProfileField(sliceProfile, "setReliability", Object.class, new Object());
        try {
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(Objects.toString(execution.getVariable("globalSubscriberId"), null))
                    .serviceSubscription(Objects.toString(execution.getVariable("subscriptionServiceType"), null))
                    .serviceInstance(sliceserviceInstanceId).sliceProfile(sliceProfileId));
            client.update(uri, sliceProfile);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in updateSliceProfile. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    private static void setOptionalProfileField(SliceProfile profile, String setter, Class<?> type, Object value) {
        try {
            // This compatibility method previously resolved these model setters at runtime.
            SliceProfile.class.getMethod(setter, type).invoke(profile, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("A&AI SliceProfile does not support " + setter, e);
        }
    }

    public String getValidArId(DelegateExecution execution, String arIdStr) {
        @SuppressWarnings("unchecked")
        List<String> arIdList = (List<String>) execution.getVariable("arIdList");
        /*
         * If arId is not specified by the caller, then we assume the caller wants to modify the first network (i.e.,
         * allotted resource) in the TSCi tree.
         */
        String arId = isBlank(arIdStr) ? arIdList.get(0) : arIdStr;

        return arId;
    }

    public void updateLogicalLinksInAr(DelegateExecution execution, String arId, String linkArrayJsonStr) {
        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);

            /*
             * Each TSCi connection-link in linkArrayJsonStr is considered as an "ADD" new link to allotted-resource.
             * So, if the link already exists under AR, then do nothing. Otherwise, create logical-link.
             */
            List<String> linkStrList = jsonUtil.StringArrayToList(linkArrayJsonStr);
            for (String linkStr : linkStrList) {
                if (logicalLinkExists(execution, arId, linkStr)) {
                    continue;
                }

                createLogicalLinkForAllocatedResource(execution, linkStr, serviceInstanceId, arId);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in updateLogicalLinksInAr" + ex.getMessage());
        }
    }

    public void updateLogicalLinksInNetwork(DelegateExecution execution, String networkJsonStr) {
        try {
            String arId = getValidArId(execution, jsonUtil.getJsonValue(networkJsonStr, "id"));
            String linkArrayStr = jsonUtil.getJsonValue(networkJsonStr, "connectionLinks");
            updateLogicalLinksInAr(execution, arId, linkArrayStr);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = String.format("ERROR: updateLogicalLinksInNetwork: exception: %s", ex.getMessage());
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void updateTsciNetworks(DelegateExecution execution) {
        try {
            List<String> networkStrList =
                    jsonUtil.StringArrayToList(Objects.toString(execution.getVariable("transportSliceNetworks"), null));
            for (String networkStr : networkStrList) {
                updateLogicalLinksInNetwork(execution, networkStr);
                updateNetworkPolicy(execution, networkStr);
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in updateTsciNetworks" + ex.getMessage());
        }
    }

    public int getMaxBw(DelegateExecution execution) {
        int maxBw = 0;
        try {
            String sliceProfileStr = Objects.toString(execution.getVariable("sliceProfile"), null);
            if (isBlank(sliceProfileStr)) {
                String msg = "ERROR: getMaxBw: sliceProfile is null";
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }
            String bwStr = jsonUtil.getJsonValue(sliceProfileStr, "maxBandwidth");
            if (isNotBlank(bwStr)) {
                maxBw = Integer.parseInt(bwStr);
            } else {
                logger.error("ERROR: getMaxBw: maxBandwidth is null");
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Exception in getMaxBw" + ex.getMessage());
        }

        return maxBw;
    }

    public void updatePolicyMaxBandwidthInAAI(DelegateExecution execution, String policyId, int maxBw) {
        try {
            NetworkPolicy networkPolicy = new NetworkPolicy();
            networkPolicy.setMaxBandwidth(maxBw);
            AAIResourceUri networkPolicyUri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkPolicy(policyId));
            getAAIClient().update(networkPolicyUri, networkPolicy);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateTnNssiInstance.createServiceInstance. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void updateNetworkPolicy(DelegateExecution execution, String networkJsonStr) {
        try {
            int maxBw = getMaxBw(execution);

            String arId = getValidArId(execution, jsonUtil.getJsonValue(networkJsonStr, "id"));
            @SuppressWarnings("unchecked")
            Map<String, String> policyMap = (Map<String, String>) execution.getVariable("arPolicyMap");
            String policyId = policyMap.get(arId);
            if (isBlank(policyId)) {
                String msg = String.format("ERROR: updateNetworkPolicy: policyId not found. arId=%s", arId);
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }

            updatePolicyMaxBandwidthInAAI(execution, policyId, maxBw);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = String.format("ERROR: updateNetworkPolicy: exception: %s", ex.getMessage());
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void createLogicalLinkForAllocatedResource(DelegateExecution execution, String linkJsonStr,
            String ssInstanceId, String allottedResourceId) {
        try {
            AAIResourceUri allottedResourceUri =
                    tnNssmfUtils.buildAllottedResourceUri(execution, ssInstanceId, allottedResourceId);

            if (!getAAIClient().exists(allottedResourceUri)) {
                logger.info("ERROR: createLogicalLinksForAllocatedResource: allottedResource not exist: uri={}",
                        allottedResourceUri);
                return;
            }

            String linkId = jsonUtil.getJsonValue(linkJsonStr, "id");
            if (isBlank(linkId)) {
                linkId = "tn-nssmf-" + UUID.randomUUID().toString();
            }
            logger.debug("createLogicalLinkForAllocatedResource: linkId=" + linkId);

            String epA = jsonUtil.getJsonValue(linkJsonStr, "transportEndpointA");
            String epB = jsonUtil.getJsonValue(linkJsonStr, "transportEndpointB");
            String modelInvariantId = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
            String modelVersionId = Objects.toString(execution.getVariable("modelUuid"), null);

            org.onap.aai.domain.yang.LogicalLink resource = new org.onap.aai.domain.yang.LogicalLink();
            resource.setLinkId(linkId);
            resource.setLinkName(epA);
            resource.setLinkName2(epB);
            resource.setLinkType("TsciConnectionLink");
            resource.setInMaint(false);

            // epA is link-name
            AAIResourceUri logicalLinkUri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().logicalLink(epA));
            getAAIClient().create(logicalLinkUri, resource);

            tnNssmfUtils.attachLogicalLinkToAllottedResource(execution, TnNssmfUtils.getAAI_VERSION(),
                    allottedResourceUri, epA);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg =
                    "Exception in DoCreateTnNssiInstance.createLogicalLinksForAllocatedResource: " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void preprocessSdncModifyTnNssiRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preprocessSdncModifyTnNssiRequest(" + "execution="
                + execution.getId() + ")";
        logger.trace("Entered " + method);

        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);

            String sdncRequest = tnNssmfUtils.buildSDNCRequest(execution, serviceInstanceId, "update");

            execution.setVariable("TNNSSMF_SDNCRequest", sdncRequest);
            logger.debug("Outgoing SDNCRequest is: \n" + sdncRequest);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.debug("Exception Occured Processing preprocessSdncModifyTnNssiRequest. Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during  preProcessSDNCActivateRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preprocessSdncModifyTnNssiRequest Process");
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        tnNssmfUtils.validateSDNCResponse(execution, response, method);
    }

    public void updateAAIOrchStatus(DelegateExecution execution) {
        logger.debug("Start updateAAIOrchStatus");
        String sliceServiceInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);
        String orchStatus = Objects.toString(execution.getVariable("orchestrationStatus"), null);

        try {
            ServiceInstance si = new ServiceInstance();
            si.setOrchestrationStatus(orchStatus);
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri =
                    AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(sliceServiceInstanceId));
            client.update(uri, si);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in CreateSliceService.updateAAIOrchStatus " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.debug("Finish updateAAIOrchStatus");
    }

    public void prepareUpdateJobStatus(DelegateExecution execution, String status, String progress,
            String statusDescription) {
        String ssInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String nsiId = Objects.toString(execution.getVariable("nsiId"), null);
        String operType = "MODIFY";

        ResourceOperationStatus roStatus = tnNssmfUtils.buildRoStatus(modelUuid, ssInstanceId, jobId, nsiId, operType,
                status, progress, statusDescription);

        logger.debug("prepareUpdateJobStatus: roStatus={}", roStatus);
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, roStatus);
    }

    public boolean logicalLinkExists(DelegateExecution execution, String arIdStr, String linkJsonStr) {
        if (isBlank(arIdStr)) {
            logger.error("ERROR: logicalLinkExists: arIdStr is empty");
            return false;
        }
        if (isBlank(linkJsonStr)) {
            logger.error("ERROR: logicalLinkExists: linkJsonStr is empty");
            return false;
        }

        @SuppressWarnings("unchecked")
        Map<String, List<String>> logicalLinksMap =
                (Map<String, List<String>>) execution.getVariable("arLogicalLinkMap");
        if (logicalLinksMap == null) {
            logger.error("ERROR: logicalLinkExists: logicalLinksMap is null");
            return false;
        }

        List<String> logicalLinkNameList = logicalLinksMap.get(arIdStr);
        if (logicalLinksMap == null) {
            logger.error("ERROR: logicalLinkExists: logicalLinkNameList is null. arIdStr=" + arIdStr);
            return false;
        }

        String linkName = jsonUtil.getJsonValue(linkJsonStr, "transportEndpointA");
        if (isBlank(linkName)) {
            logger.error("ERROR: logicalLinkExists: epA is empty");
            return false;
        }

        return logicalLinkNameList.contains(linkName);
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

    public TnNssmfUtils getTnNssmfUtils() {
        return tnNssmfUtils;
    }

    public void setTnNssmfUtils(TnNssmfUtils tnNssmfUtils) {
        this.tnNssmfUtils = tnNssmfUtils;
    }

    public static final class PrepareUpdateJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyTnNssi().prepareUpdateJobStatus(execution, "FINISHED", "100", "Modified TN NSSI successfully");
        }
    }

    public static final class UpdateAAIOrchStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("orchestrationStatus", "modified");
            new DoModifyTnNssi().updateAAIOrchStatus(execution);
        }
    }

    public static final class UpdateTnNssiInAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyTnNssi().updateTnNssiInAAI(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyTnNssi().preProcessRequest(execution);
        }
    }

    public static final class PreprocessSdncModifyTnNssiRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyTnNssi().preprocessSdncModifyTnNssiRequest(execution);
        }
    }

    public static final class ValidateSDNCResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyTnNssi().validateSDNCResponse(execution,
                    (String) execution.getVariable("TNNSSMF_SDNCAdapterResponse"), "modify");
        }
    }
}
