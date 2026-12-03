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
import java.util.Objects;
import java.util.List;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.util.Optional;
import org.onap.aai.domain.yang.AllottedResource;
import org.onap.aai.domain.yang.AllottedResources;
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.aai.domain.yang.ServiceInstance;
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
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isEmpty;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

public class DoCloudLeasedLineModify extends AbstractServiceTaskProcessor {
    private String prefix = "MCLL_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private ServiceIntentUtils serviceIntentUtils = new ServiceIntentUtils();
    private static final Logger logger = LoggerFactory.getLogger(DoCloudLeasedLineModify.class);

    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("Start preProcessRequest");
        execution.setVariable("prefix", prefix);
        String msg = "";

        try {
            execution.setVariable("startTime", System.currentTimeMillis());
            msg = serviceIntentUtils.getExecutionInputParams(execution);
            logger.debug("Modify CLL input parameters: " + msg);

            execution.setVariable("prefix", prefix);

            serviceIntentUtils.setSdncCallbackUrl(execution, true);
            logger.debug("SDNC Callback URL: " + execution.getVariable("sdncCallbackUrl"));

            String additionalPropJsonStr = stringVariable(execution, "serviceIntentParams");
            if (isBlank(additionalPropJsonStr)) {
                msg = "ERROR: preProcessRequest: additionalPropJsonStr is null";
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            String cllId = stringVariable(execution, "serviceInstanceID");
            if (isBlank(cllId)) {
                msg = "ERROR: cllId is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }
            execution.setVariable("cllId", cllId);

            String cllName = stringVariable(execution, "servicename");
            execution.setVariable("cllName", cllName);

            String operationId = UUID.randomUUID().toString();
            execution.setVariable("operationId", operationId);

            String modelInvariantUuid = stringVariable(execution, "modelInvariantUuid");
            String modelUuid = stringVariable(execution, "modelUuid");
            if (isEmpty(modelUuid)) {
                modelUuid = serviceIntentUtils
                        .getModelUuidFromServiceInstance(stringVariable(execution, "serviceInstanceID"));
            }

            boolean isDebugLogEnabled = true;
            execution.setVariable("isDebugLogEnabled", isDebugLogEnabled);
            String serviceModelInfo = ("{\n" + "            \"modelInvariantUuid\":\"%s\",\n"
                    + "            \"modelUuid\":\"%s\",\n" + "            \"modelVersion\":\"\"\n" + "             }")
                            .formatted(modelInvariantUuid, modelUuid);
            execution.setVariable("serviceModelInfo", serviceModelInfo);

            serviceIntentUtils.setExecVarFromJsonStr(execution, additionalPropJsonStr, "transportNetworks",
                    "transportNetworks", true);
            logger.debug("transportNetworks: " + execution.getVariable("transportNetworks"));

            serviceIntentUtils.setExecVarFromJsonIfExists(execution, additionalPropJsonStr, "modifyAction",
                    "modifyAction");
            if (isNotBlank(stringVariable(execution, "modifyAction"))) {
                logger.debug("modifyAction: " + execution.getVariable("modifyAction"));
            } else {
                logger.debug("modifyAction is not set");
            }

            if (isBlank(serviceIntentUtils.setExecVarFromJsonIfExists(execution, additionalPropJsonStr, "enableSdnc",
                    "enableSdnc"))) {
                serviceIntentUtils.setEnableSdncConfig(execution);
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
            AAIResourceUri uri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.business().customer(stringVariable(execution, "globalSubscriberId"))
                            .serviceSubscription(stringVariable(execution, "subscriptionServiceType"))
                            .serviceInstance(stringVariable(execution, "serviceInstanceID")));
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
        String serviceInstanceId = stringVariable(execution, "cllId");

        AAIResourcesClient resourceClient = getAAIClient();
        AAIResourceUri ssServiceuri =
                AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));

        try {
            Optional<ServiceInstance> ssOpt = resourceClient.get(ServiceInstance.class, ssServiceuri);
            if (ssOpt.isPresent()) {
                ServiceInstance ss = ssOpt.get();
                AllottedResources ars =
                        serviceIntentUtils.getAllottedResourcesFromAai(execution, serviceInstanceId, true);
                if (ars != null) {
                    List<AllottedResource> arList = ars.getAllottedResource();
                    List<String> arIdList = new ArrayList<>();
                    Map<String, String> policyMap = new HashMap<>();
                    Map<String, List<String>> logicalLinksMap = new HashMap<>();
                    for (AllottedResource ar : arList) {
                        String arId = ar.getId();
                        arIdList.add(arId);
                        String policyId =
                                serviceIntentUtils.getPolicyIdFromAr(execution, serviceInstanceId, arId, true);
                        policyMap.put(arId, policyId);
                        List<String> logicalLinkList =
                                serviceIntentUtils.getLogicalLinkNamesFromAr(execution, serviceInstanceId, arId, true);
                        logicalLinksMap.put(arId, logicalLinkList);
                    }
                    execution.setVariable("arIdList", arIdList);
                    execution.setVariable("arPolicyMap", policyMap);
                    execution.setVariable("arLogicalLinkMap", logicalLinksMap);
                } else {
                    logger.error("ERROR: getExistingServiceInstance: getAllottedResources() returned null. ss="
                            + ss.toString());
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

    public void updateServiceInstanceInAAI(DelegateExecution execution) {
        getExistingServiceInstance(execution);
        updateTsciNetworks(execution);
    }

    public void updateServiceInstance(DelegateExecution execution) {
        String cllId = stringVariable(execution, "cllId");
        try {
            ServiceInstance ss = new ServiceInstance();
            // ss.setServiceInstanceId(cllId)
            String serviceStatus = "modified";
            ss.setOrchestrationStatus(serviceStatus);
            ss.setEnvironmentContext("tn");
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(stringVariable(execution, "globalSubscriberId"))
                    .serviceSubscription(stringVariable(execution, "subscriptionServiceType")).serviceInstance(cllId));
            client.update(uri, ss);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoModifyCllInstance.updateServiceInstance. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public String getValidArId(DelegateExecution execution, String arIdStr) {
        List<String> arIdList = typedVariable(execution, "arIdList");
        /*
         * If arId is not specified by the caller, then we assume the caller wants to modify the first network (i.e.,
         * allotted resource) in the TSCi tree.
         */
        String arId = isBlank(arIdStr) ? arIdList.get(0) : arIdStr;

        return arId;
    }

    public void updateLogicalLinksInAr(DelegateExecution execution, String arId, String linkArrayJsonStr) {
        try {
            String serviceInstanceId = stringVariable(execution, "cllId");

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
            String arId = getValidArId(execution, JsonUtils.getJsonValue(networkJsonStr, "id"));
            String linkArrayStr = JsonUtils.getJsonValue(networkJsonStr, "connectionLinks");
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
            if (modifyBandwidthGlobal(execution)) {
                String netStr = jsonUtil.StringArrayToList(stringVariable(execution, "transportNetworks")).get(0);
                int maxBw = getMaxBwFromNetworkJsonStr(execution, netStr);
                updateNetworkPolicyGlobal(execution, maxBw);
                return;
            }
            List<String> networkStrList = jsonUtil.StringArrayToList(stringVariable(execution, "transportNetworks"));
            for (String networkStr : networkStrList) {
                updateTsciNetwork(execution, networkStr);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in updateTsciNetworks" + ex.getMessage());
        }
    }

    public boolean modifyBandwidthGlobal(DelegateExecution execution) {
        String modifyAction = stringVariable(execution, "modifyAction");
        if (isNotBlank(modifyAction) && modifyAction.equals("bandwidth")) {
            return true;
        }

        return false;
    }

    public void updateTsciNetwork(DelegateExecution execution, String networkStr) {
        updateLogicalLinksInNetwork(execution, networkStr);
        updateNetworkPolicy(execution, networkStr);
    }

    public int getMaxBwFromNetworkJsonStr(DelegateExecution execution, String networkJsonStr) {
        int maxBw = 0;
        try {
            if (isBlank(networkJsonStr)) {
                String msg = "ERROR: getMaxBw: networkJsonStr is null";
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }
            String slaStr = JsonUtils.getJsonValue(networkJsonStr, "sla");
            if (isBlank(slaStr)) {
                String msg = "ERROR: getMaxBw: slaStr is null";
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }

            String bwStr = JsonUtils.getJsonValue(slaStr, "maxBandwidth");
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
            String msg = "Exception in DoModifyCllInstance.updatePolicyMaxBandwidthInAAI. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void updateNetworkPolicyGlobal(DelegateExecution execution, int maxBw) {
        try {
            List<String> arIdList = typedVariable(execution, "arIdList");
            for (String arId : arIdList) {
                Map<String, String> policyMap = typedVariable(execution, "arPolicyMap");
                String policyId = policyMap.get(arId);
                if (isBlank(policyId)) {
                    String msg = String.format("ERROR: updateNetworkPolicy: policyId not found. arId=%s", arId);
                    logger.error(msg);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
                }
                updatePolicyMaxBandwidthInAAI(execution, policyId, maxBw);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = String.format("ERROR: updateNetworkPolicy: exception: %s", ex.getMessage());
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void updateNetworkPolicy(DelegateExecution execution, String networkJsonStr) {
        try {
            int maxBw = getMaxBwFromNetworkJsonStr(execution, networkJsonStr);

            String arId = getValidArId(execution, JsonUtils.getJsonValue(networkJsonStr, "id"));
            Map<String, String> policyMap = typedVariable(execution, "arPolicyMap");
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

    public void createLogicalLinkForAllocatedResource(DelegateExecution execution, String linkJsonStr, String cllId,
            String allottedResourceId) {
        try {
            AAIResourceUri allottedResourceUri =
                    serviceIntentUtils.buildAllottedResourceUri(execution, cllId, allottedResourceId);

            if (!getAAIClient().exists(allottedResourceUri)) {
                logger.info("ERROR: createLogicalLinksForAllocatedResource: allottedResource not exist: uri={}",
                        allottedResourceUri);
                return;
            }

            String linkId = JsonUtils.getJsonValue(linkJsonStr, "id");
            if (isBlank(linkId)) {
                linkId = "cll-" + UUID.randomUUID().toString();
            }
            logger.debug("createLogicalLinkForAllocatedResource: linkId=" + linkId);

            String epA = JsonUtils.getJsonValue(linkJsonStr, "transportEndpointA");
            String epB = JsonUtils.getJsonValue(linkJsonStr, "transportEndpointB");
            String modelInvariantId = stringVariable(execution, "modelInvariantUuid");
            String modelVersionId = stringVariable(execution, "modelUuid");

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

            serviceIntentUtils.attachLogicalLinkToAllottedResource(execution, ServiceIntentUtils.getAAI_VERSION(),
                    allottedResourceUri, epA);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoModifyCllInstance.createLogicalLinksForAllocatedResource: " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void preprocessSdncModifyCllRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preprocessSdncModifyCllRequest(" + "execution="
                + execution.getId() + ")";
        execution.getVariable("isDebugLogEnabled");
        logger.trace("Entered " + method);

        try {
            String serviceInstanceId = stringVariable(execution, "cllId");

            String sdncRequest = serviceIntentUtils.buildSDNCRequest(execution, serviceInstanceId, "update");

            execution.setVariable("CLL_SDNCRequest", sdncRequest);
            logger.debug("Outgoing SDNCRequest is: \n" + sdncRequest);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.debug("Exception Occurred Processing preprocessSdncModifyCllRequest. Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occurred during  preProcessSDNCActivateRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preprocessSdncModifyCllRequest Process");
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        serviceIntentUtils.validateSDNCResponse(execution, response, method);
    }

    public void updateAAIOrchStatus(DelegateExecution execution) {
        logger.debug("Start updateAAIOrchStatus");
        String cllId = stringVariable(execution, "cllId");
        String orchStatus = stringVariable(execution, "orchestrationStatus");

        try {
            ServiceInstance si = new ServiceInstance();
            si.setOrchestrationStatus(orchStatus);
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(cllId));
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
        String cllId = stringVariable(execution, "cllId");
        String modelUuid = stringVariable(execution, "modelUuid");
        String jobId = stringVariable(execution, "jobId");
        String nsiId = cllId;
        String operType = "MODIFY";

        ResourceOperationStatus roStatus = serviceIntentUtils.buildRoStatus(modelUuid, cllId, jobId, nsiId, operType,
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

        Map<String, List<String>> logicalLinksMap = typedVariable(execution, "arLogicalLinkMap");
        if (logicalLinksMap == null) {
            logger.error("ERROR: logicalLinkExists: logicalLinksMap is null");
            return false;
        }

        List<String> logicalLinkNameList = logicalLinksMap.get(arIdStr);
        if (logicalLinkNameList == null) {
            logger.error("ERROR: logicalLinkExists: logicalLinkNameList is null. arIdStr=" + arIdStr);
            return false;
        }

        String linkName = JsonUtils.getJsonValue(linkJsonStr, "transportEndpointA");
        if (isBlank(linkName)) {
            logger.error("ERROR: logicalLinkExists: epA is empty");
            return false;
        }

        return logicalLinkNameList.contains(linkName);
    }

    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    @SuppressWarnings("unchecked")
    private static <T> T typedVariable(DelegateExecution execution, String name) {
        return (T) execution.getVariable(name);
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

    public RequestDBUtil getRequestDBUtil() {
        return requestDBUtil;
    }

    public void setRequestDBUtil(RequestDBUtil requestDBUtil) {
        this.requestDBUtil = requestDBUtil;
    }

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    public ServiceIntentUtils getServiceIntentUtils() {
        return serviceIntentUtils;
    }

    public void setServiceIntentUtils(ServiceIntentUtils serviceIntentUtils) {
        this.serviceIntentUtils = serviceIntentUtils;
    }

    public static final class PrepareUpdateJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineModify().prepareUpdateJobStatus(execution, "FINISHED", "100",
                    "Modified CLL successfully");
        }
    }

    public static final class UpdateAAIOrchStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("orchestrationStatus", "modified");
            new DoCloudLeasedLineModify().updateAAIOrchStatus(execution);
        }
    }

    public static final class UpdateServiceInstanceInAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineModify().updateServiceInstanceInAAI(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineModify().preProcessRequest(execution);
        }
    }

    public static final class PreprocessSdncModifyCllRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineModify().preprocessSdncModifyCllRequest(execution);
        }
    }

    public static final class ValidateSDNCResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineModify().validateSDNCResponse(execution,
                    stringVariable(execution, "CLL_SDNCAdapterResponse"), "modify");
        }
    }
}
