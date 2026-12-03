/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020 Huawei Technologies Co., Ltd. All rights reserved.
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

import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isNotBlank;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.aai.domain.yang.AllottedResources;
import org.onap.aai.domain.yang.LogicalLink;
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.AAIVersion;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.Relationships;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.GraphInventoryObjectName;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ServiceIntentUtils {
    public static final String AAI_VERSION = AAIVersion.LATEST.toString();
    private static final Logger logger = LoggerFactory.getLogger(ServiceIntentUtils.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private MsoUtils msoUtils = new MsoUtils();
    private SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();

    public void setCommonExecutionVars(DelegateExecution execution) {
        setCommonExecutionVars(execution, true);
    }

    public void setCommonExecutionVars(DelegateExecution execution, boolean exceptionOnErr) {
        String msg;
        try {
            // get request input
            String bpmnRequestStr = stringVariable(execution, "bpmnRequest");
            logger.debug("Input Request: " + bpmnRequestStr);

            String requestId = stringVariable(execution, "mso-request-id");
            execution.setVariable("msoRequestId", requestId);
            logger.debug("requestId: " + requestId);

            // subscriberInfo
            String globalSubscriberId = JsonUtils.getJsonValue(bpmnRequestStr, "globalSubscriberId");
            if (isBlank(globalSubscriberId) && exceptionOnErr) {
                msg = "Input globalSubscriberId' is null";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("globalSubscriberId", globalSubscriberId);
            }

            String serviceType = JsonUtils.getJsonValue(bpmnRequestStr, "serviceType");
            if (isBlank(serviceType) && exceptionOnErr) {
                msg = "Input serviceType is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("serviceType", serviceType);
            }

            String servicename = JsonUtils.getJsonValue(bpmnRequestStr, "name");
            if (isNotBlank(servicename)) {
                execution.setVariable("servicename", servicename);
            } else {
                logger.debug("erviceIntentUtils.setCommonExecutionVars: servicename is NOT set");
            }

            // requestParameters, subscriptionServiceType is 5G
            String subscriptionServiceType = JsonUtils.getJsonValue(bpmnRequestStr, "subscriptionServiceType");
            if (isBlank(subscriptionServiceType)) {
                msg = "Input subscriptionServiceType is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("subscriptionServiceType", subscriptionServiceType);
            }

            String jobId = UUID.randomUUID().toString();
            execution.setVariable("jobId", jobId);

            String sliceParams = JsonUtils.getJsonValue(bpmnRequestStr, "additionalProperties");
            execution.setVariable("serviceIntentParams", sliceParams);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in ServiceIntentUtils.setCommonExecutionVars: " + ex.getMessage();
            logger.debug(msg);
            if (exceptionOnErr) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }
        }
    }

    public void setSdncCallbackUrl(DelegateExecution execution, boolean exceptionOnErr) {
        setSdncCallbackUrl(execution, "sdncCallbackUrl", exceptionOnErr);
    }

    public void setSdncCallbackUrl(DelegateExecution execution, String variableName, boolean exceptionOnErr) {
        String sdncCallbackUrl =
                (String) UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);

        if (isBlank(sdncCallbackUrl) && exceptionOnErr) {
            String msg = "mso.workflow.sdncadapter.callback is null";
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        } else {
            execution.setVariable(variableName, sdncCallbackUrl);
        }
    }

    public String buildSDNCRequest(DelegateExecution execution, String svcInstId, String svcAction) {
        String reqAction;
        switch (Objects.toString(svcAction, "")) {
            case "create":
                reqAction = "CreateCloudLeasedLineInstanceByEline";
                break;
            case "delete":
                reqAction = "DeleteCloudLeasedLineInstanceByEline";
                break;
            case "activate":
                reqAction = "ActivateCloudLeasedLineInstanceByEline";
                break;
            case "deactivate":
                reqAction = "DeactivateCloudLeasedLineInstanceByEline";
                break;
            case "update":
                reqAction = "ModifyCloudLeasedLineInstanceByEline";
                break;
            default:
                reqAction = svcAction;
        }

        return buildSDNCRequest(execution, svcInstId, svcAction, reqAction);
    }

    public String buildSDNCRequest(DelegateExecution execution, String svcInstId, String svcAction, String reqAction) {

        String uuid = stringVariable(execution, "testReqId"); // for junits
        if (uuid == null) {
            uuid = stringVariable(execution, "msoRequestId") + "-" + System.currentTimeMillis();
        }

        Object callbackURL = execution.getVariable("sdncCallbackUrl");
        Object requestId = execution.getVariable("msoRequestId");
        Object serviceId = execution.getVariable("sliceServiceInstanceId");
        Object subServiceType = execution.getVariable("subscriptionServiceType");
        Object vnfType = execution.getVariable("serviceType");
        Object vnfName = execution.getVariable("sliceServiceInstanceName");
        Object tenantId = execution.getVariable("sliceServiceInstanceId");
        Object source = execution.getVariable("sliceServiceInstanceId");
        String vnfId = stringVariable(execution, "sliceServiceInstanceId");
        Object cloudSiteId = execution.getVariable("sliceServiceInstanceId");
        String serviceModelInfo = stringVariable(execution, "serviceModelInfo");
        String vnfModelInfo = stringVariable(execution, "serviceModelInfo");
        Object globalSubscriberId = execution.getVariable("globalSubscriberId");

        String vnfNameString = ("<vnf-name>%s</vnf-name>").formatted(MsoUtils.xmlEscape(vnfName));
        String serviceEcompModelInformation = sdncAdapterUtils.modelInfoToEcompModelInformation(serviceModelInfo);
        String vnfEcompModelInformation = sdncAdapterUtils.modelInfoToEcompModelInformation(vnfModelInfo);

        String sdncVNFParamsXml = "";

        if (Boolean.TRUE.equals(execution.getVariable("vnfParamsExistFlag"))) {
            sdncVNFParamsXml = buildSDNCParamsXml(execution);
        } else {
            sdncVNFParamsXml = buildDefaultVnfInputParams(vnfId);
        }

        String sdncRequest =
                ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                        + "                                                    xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                        + "                                                    xmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                        + "         <sdncadapter:RequestHeader>\n"
                        + "            <sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                        + "            <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                        + "            <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                        + "            <sdncadapter:SvcOperation>vnf-topology-operation</sdncadapter:SvcOperation>\n"
                        + "            <sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                        + "            <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                        + "         </sdncadapter:RequestHeader>\n" + "    <sdncadapterworkflow:SDNCRequestData>\n"
                        + "        <request-information>\n" + "            <request-id>%s</request-id>\n"
                        + "            <request-action>%s</request-action>\n" + "            <source>%s</source>\n"
                        + "            <notification-url/>\n" + "            <order-number/>\n"
                        + "            <order-version/>\n" + "        </request-information>\n"
                        + "        <service-information>\n" + "            <service-id>%s</service-id>\n"
                        + "            <subscription-service-type>%s</subscription-service-type>\n" + "            %s\n"
                        + "            <service-instance-id>%s</service-instance-id>\n"
                        + "            <global-customer-id>%s</global-customer-id>\n"
                        + "        </service-information>\n" + "        <vnf-information>\n"
                        + "            <vnf-id>%s</vnf-id>\n" + "            <vnf-type>%s</vnf-type>\n"
                        + "            %s\n" + "        </vnf-information>\n" + "        <vnf-request-input>\n"
                        + "            %s\n" + "            <tenant>%s</tenant>\n"
                        + "            <aic-cloud-region>%s</aic-cloud-region>\n" + "            %s\n"
                        + "        </vnf-request-input>\n" + "    </sdncadapterworkflow:SDNCRequestData>\n"
                        + "    </sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(MsoUtils.xmlEscape(uuid),
                                MsoUtils.xmlEscape(svcInstId), MsoUtils.xmlEscape(svcAction),
                                MsoUtils.xmlEscape(callbackURL), MsoUtils.xmlEscape(requestId),
                                MsoUtils.xmlEscape(reqAction), MsoUtils.xmlEscape(source),
                                MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(subServiceType),
                                serviceEcompModelInformation, MsoUtils.xmlEscape(svcInstId),
                                MsoUtils.xmlEscape(globalSubscriberId), MsoUtils.xmlEscape(vnfId),
                                MsoUtils.xmlEscape(vnfType), vnfEcompModelInformation, vnfNameString,
                                MsoUtils.xmlEscape(tenantId), MsoUtils.xmlEscape(cloudSiteId), sdncVNFParamsXml);

        logger.debug("sdncRequest:  " + sdncRequest);
        return sdncRequest;
    }

    public String buildDefaultVnfInputParams(String vnfName) {
        String res = ("<vnf-input-parameters>\n" + "                      <param>\n"
                + "                          <name>%s</name>\n" + "                      </param>\n"
                + "                   </vnf-input-parameters>").formatted(MsoUtils.xmlEscape(vnfName));

        return res;
    }

    public String buildSDNCParamsXml(DelegateExecution execution) {
        StringBuilder sb = new StringBuilder();
        @SuppressWarnings("unchecked")
        Map<String, String> paramsMap = (Map<String, String>) execution.getVariable("TNNSSMF_vnfParamsMap");

        for (Map.Entry<String, String> entry : paramsMap.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            sb.append("<").append(key).append(">").append(value).append("</").append(key).append(">");
        }
        return sb.toString();
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        validateSDNCResponse(execution, response, method, true);
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method,
            boolean exceptionOnErr) {
        logger.debug("STARTED ValidateSDNCResponse Process");

        String msg;

        String prefix = stringVariable(execution, "prefix");
        if (isBlank(prefix)) {
            if (exceptionOnErr) {
                msg = "validateSDNCResponse: prefix is null";
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }
            return;
        }

        WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
        boolean successIndicator = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));

        logger.debug("ServiceIntentUtils.validateSDNCResponse: SDNCResponse: " + response);
        logger.debug("ServiceIntentUtils.validateSDNCResponse: workflowException: " + workflowException);

        sdncAdapterUtils.validateSDNCResponse(execution, response, workflowException, successIndicator);

        String sdncResponse = response;
        if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
            logger.debug("Received a Good Response from SDNC Adapter for " + method + " SDNC Call.  Response is: \n"
                    + sdncResponse);
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            if (rollbackData == null) {
                rollbackData = new RollbackData();
            }

            if (method.equals("allocate")) {
                rollbackData.put("VNFMODULE", "rollbackSDNCRequestAllocate", "true");
            } else if (method.equals("deallocate")) {
                rollbackData.put("VNFMODULE", "rollbackSDNCRequestDeallocate", "true");
            } else if (method.equals("activate")) {
                rollbackData.put("VNFMODULE", "rollbackSDNCRequestActivate", "true");
            } else if (method.equals("deactivate")) {
                rollbackData.put("VNFMODULE", "rollbackSDNCRequestDeactivate", "true");
            } else if (method.equals("modify")) {
                rollbackData.put("VNFMODULE", "rollbackSDNCRequestModify", "true");
            }
            execution.setVariable("rollbackData", rollbackData);
        } else {
            if (exceptionOnErr) {
                msg = "ServiceIntentUtils.validateSDNCResponse: bad Response from SDNC Adapter for " + method
                        + " SDNC Call.";
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }
        }

        logger.debug("COMPLETED ValidateSDNCResponse Process");
    }

    public String getExecutionInputParams(DelegateExecution execution) {
        String res = "\n msoRequestId=" + execution.getVariable("msoRequestId") + "\n modelInvariantUuid="
                + execution.getVariable("modelInvariantUuid") + "\n modelUuid=" + execution.getVariable("modelUuid")
                + "\n serviceInstanceID=" + execution.getVariable("serviceInstanceID") + "\n operationType="
                + execution.getVariable("operationType") + "\n globalSubscriberId="
                + execution.getVariable("globalSubscriberId") + "\n dummyServiceId="
                + execution.getVariable("dummyServiceId") + "\n nsiId=" + execution.getVariable("nsiId")
                + "\n serviceType=" + execution.getVariable("serviceType") + "\n subscriptionServiceType="
                + execution.getVariable("subscriptionServiceType") + "\n jobId=" + execution.getVariable("jobId")
                + "\n serviceIntentParams=" + execution.getVariable("serviceIntentParams") + "\n servicename="
                + execution.getVariable("servicename");

        return res;
    }

    public String getFirstSnssaiFromSliceProfile(String sliceProfileStr) {
        String snssaiListStr = JsonUtils.getJsonValue(sliceProfileStr, "snssaiList");
        String snssai = jsonUtil.StringArrayToList(snssaiListStr).get(0);

        return snssai;
    }

    public String getFirstPlmnIdFromSliceProfile(String sliceProfileStr) {
        String plmnListStr = JsonUtils.getJsonValue(sliceProfileStr, "pLMNIdList");
        String res = jsonUtil.StringArrayToList(plmnListStr).get(0);

        return res;
    }

    public void createRelationShipInAAI(DelegateExecution execution, AAIResourceUri uri, Relationship relationship) {
        logger.debug("createRelationShipInAAI Start");
        String msg;
        AAIResourcesClient client = new AAIResourcesClient();
        try {
            if (!client.exists(uri)) {
                logger.info("ERROR: createRelationShipInAAI: not exist: uri={}", uri);
                return;
            }
            AAIResourceUri from = ((AAIResourceUri) (uri.clone())).relationshipAPI();
            client.create(from, relationship);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in createRelationShipInAAI. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug("createRelationShipInAAI Exit");
    }

    public void attachLogicalLinkToAllottedResource(DelegateExecution execution, String aaiVersion,
            AAIResourceUri arUri, String logicalLinkId) {

        String toLink = ("aai/%s/network/logical-links/logical-link/%s").formatted(aaiVersion, logicalLinkId);

        Relationship relationship = new Relationship();
        relationship.setRelatedLink(toLink);
        relationship.setRelatedTo("logical-link");
        relationship.setRelationshipLabel("org.onap.relationships.inventory.ComposedOf");

        createRelationShipInAAI(execution, arUri, relationship);
    }

    public void attachNetworkPolicyToAllottedResource(DelegateExecution execution, String aaiVersion,
            AAIResourceUri aaiResourceUri, String networkPolicyId) {

        String toLink = ("aai/%s/network/network-policies/network-policy/%s").formatted(aaiVersion, networkPolicyId);

        Relationship relationship = new Relationship();
        relationship.setRelatedLink(toLink);
        relationship.setRelatedTo("network-policy");
        relationship.setRelationshipLabel("org.onap.relationships.inventory.Uses");

        createRelationShipInAAI(execution, aaiResourceUri, relationship);

    }

    public ResourceOperationStatus buildRoStatus(String nsstId, String nssiId, String jobId, String nsiId,
            String action, String status, String progress, String statusDescription) {
        ResourceOperationStatus roStatus = new ResourceOperationStatus();
        roStatus.setResourceTemplateUUID(nsstId);
        roStatus.setResourceInstanceID(nssiId);
        roStatus.setServiceId(nsiId);
        roStatus.setOperationId(jobId);
        roStatus.setOperType(action);
        roStatus.setProgress(progress);
        roStatus.setStatus(status);
        roStatus.setStatusDescription(statusDescription);

        return roStatus;
    }

    public void setEnableSdncConfig(DelegateExecution execution) {
        String enableSdnc = UrnPropertiesReader.getVariable("mso.workflow.TnNssmf.enableSDNCNetworkConfig");
        if (isBlank(enableSdnc)) {
            logger.debug("mso.workflow.TnNssmf.enableSDNCNetworkConfig is undefined, so use default value (true)");
            enableSdnc = "true";
        }

        logger.debug("setEnableSdncConfig: enableSdnc=" + enableSdnc);

        execution.setVariable("enableSdnc", enableSdnc);
    }

    public String setExecVarFromJsonIfExists(DelegateExecution execution, String jsonStr, String jsonKey,
            String varName) {
        return setExecVarFromJsonStr(execution, jsonStr, jsonKey, varName, false);
    }

    public String setExecVarFromJsonStr(DelegateExecution execution, String jsonStr, String jsonKey, String varName,
            boolean exceptionOnErr) {
        String msg = "";
        String valueStr = JsonUtils.getJsonValue(jsonStr, jsonKey);
        if (isBlank(valueStr)) {
            if (exceptionOnErr) {
                msg = "cannot find " + jsonKey + " in " + jsonStr;
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }
        } else {
            execution.setVariable(varName, valueStr);
        }

        return valueStr;
    }

    public ServiceInstance getServiceInstanceFromAai(String serviceInstanceId) {
        if (isBlank(serviceInstanceId)) {
            logger.error("ERROR: getServiceInstanceFromAai: serviceInstanceId is blank");
            return null;
        }

        ServiceInstance nssi = null;
        AAIResourcesClient client = new AAIResourcesClient();
        AAIResourceUri uri = AAIClientUriFactory
                .createResourceUri(AAIFluentTypeBuilder.Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));
        Optional<ServiceInstance> nssiOpt = client.get(ServiceInstance.class, uri);

        if (nssiOpt.isPresent()) {
            nssi = nssiOpt.get();
            return nssi;
        } else {
            String msg = String.format("ERROR: getServiceInstanceFromAai: NSSI %s not found in AAI", serviceInstanceId);
            logger.error(msg);
        }

        return nssi;
    }

    public String getModelUuidFromServiceInstance(String serviceInstanceId) {
        ServiceInstance si = getServiceInstanceFromAai(serviceInstanceId);
        if (si == null) {
            String msg = String.format("ERROR: getModelUuidFromServiceInstance: getServiceInstanceFromAai() failed. "
                    + "serviceInstanceId=%s", serviceInstanceId);
            logger.error(msg);
            return null;
        }

        return si.getModelVersionId();
    }

    public AAIResourceUri buildNetworkPolicyUri(String networkPolicyId) {
        AAIResourceUri networkPolicyUri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkPolicy(networkPolicyId));

        return networkPolicyUri;
    }

    public AAIResourceUri buildAllottedResourceUri(DelegateExecution execution, String serviceInstanceId,
            String allottedResourceId) {

        AAIResourceUri allottedResourceUri = AAIUriFactory.createResourceUri(
                AAIFluentTypeBuilder.business().customer(stringVariable(execution, "globalSubscriberId"))
                        .serviceSubscription(stringVariable(execution, "subscriptionServiceType"))
                        .serviceInstance(serviceInstanceId).allottedResource(allottedResourceId));

        return allottedResourceUri;
    }

    public AAIPluralResourceUri buildAllottedResourcesUri(DelegateExecution execution, String serviceInstanceId) {

        AAIPluralResourceUri arsUri = AAIUriFactory.createResourceUri(
                AAIFluentTypeBuilder.business().customer(stringVariable(execution, "globalSubscriberId"))
                        .serviceSubscription(stringVariable(execution, "subscriptionServiceType"))
                        .serviceInstance(serviceInstanceId).allottedResources());

        return arsUri;
    }

    public AllottedResources getAllottedResourcesFromAai(DelegateExecution execution, String serviceInstanceId,
            boolean exceptionOnErr) {
        AllottedResources res = null;
        try {
            AAIResourcesClient client = new AAIResourcesClient();

            AAIPluralResourceUri arsUri = buildAllottedResourcesUri(execution, serviceInstanceId);

            Optional<AllottedResources> arsOpt = client.get(AllottedResources.class, arsUri);
            if (arsOpt.isPresent()) {
                res = arsOpt.get();
                return res;
            } else {
                String msg = String.format("ERROR: getAllottedResourcesFromAai: ars not found. nssiId=%s",
                        serviceInstanceId);
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
            }
        } catch (BpmnError e) {
            if (exceptionOnErr) {
                throw e;
            }
        } catch (Exception ex) {
            if (exceptionOnErr) {
                String msg = String.format("ERROR: getAllottedResourcesFromAai: %s", ex.getMessage());
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
            }
        }

        return res;
    }

    public String getPolicyIdFromAr(DelegateExecution execution, String serviceInstanceId, String arId,
            boolean exceptionOnErr) {
        String res = null;
        try {
            AAIResourcesClient client = new AAIResourcesClient();

            AAIResourceUri arUri = buildAllottedResourceUri(execution, serviceInstanceId, arId);
            List<AAIResourceUri> policyUriList = getRelationshipUriListInAai(execution, arUri,
                    AAIFluentTypeBuilder.Types.NETWORK_POLICY, exceptionOnErr);
            for (AAIResourceUri policyUri : policyUriList) {
                Optional<NetworkPolicy> policyOpt = client.get(NetworkPolicy.class, policyUri);
                if (policyOpt.isPresent()) {
                    NetworkPolicy policy = policyOpt.get();
                    return policy.getNetworkPolicyId();
                } else {
                    String msg = String.format("ERROR: getPolicyIdFromAr: arUri=%s", policyUri);
                    logger.error(msg);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
                }
            }
        } catch (BpmnError e) {
            if (exceptionOnErr) {
                throw e;
            }
        } catch (Exception ex) {
            if (exceptionOnErr) {
                String msg = String.format("ERROR: getPolicyIdFromAr: %s", ex.getMessage());
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
            }
        }

        return res;
    }

    public List<AAIResourceUri> getRelationshipUriListInAai(DelegateExecution execution, AAIResourceUri uri,
            Object info, boolean exceptionOnErr) {
        AAIResourcesClient client = new AAIResourcesClient();
        AAIResultWrapper wrapper = client.get(uri);
        Optional<Relationships> relationships = wrapper.getRelationships();
        if (relationships.isPresent()) {
            return relationships.get().getRelatedUris((GraphInventoryObjectName) info);
        } else {
            if (exceptionOnErr) {
                String msg = "ERROR: getRelationshipUriListInAai: No relationship found";
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
            }
        }

        return null;
    }

    public List<String> getLogicalLinkNamesFromAr(DelegateExecution execution, String serviceInstanceId, String arId,
            boolean exceptionOnErr) {
        List<String> res = new ArrayList<>();
        try {
            AAIResourcesClient client = new AAIResourcesClient();

            AAIResourceUri arUri = buildAllottedResourceUri(execution, serviceInstanceId, arId);
            List<AAIResourceUri> logicalLinkUriList = getRelationshipUriListInAai(execution, arUri,
                    AAIFluentTypeBuilder.Types.LOGICAL_LINK, exceptionOnErr);
            for (AAIResourceUri logicalLinkUri : logicalLinkUriList) {
                Optional<LogicalLink> logicalLinkOpt = client.get(LogicalLink.class, logicalLinkUri);
                if (logicalLinkOpt.isPresent()) {
                    LogicalLink logicalLink = logicalLinkOpt.get();
                    res.add(logicalLink.getLinkName());
                } else {
                    String msg = String.format("ERROR: getLogicalLinkNamesFromAr: logicalLinkUri=%s", logicalLinkUri);
                    logger.error(msg);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
                }
            }
        } catch (BpmnError e) {
            if (exceptionOnErr) {
                throw e;
            }
        } catch (Exception ex) {
            if (exceptionOnErr) {
                String msg = String.format("ERROR: getLogicalLinkNamesFromAr: %s", ex.getMessage());
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
            }
        }

        return res;
    }

    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    public static String getAAI_VERSION() {
        return AAI_VERSION;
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

    public MsoUtils getMsoUtils() {
        return msoUtils;
    }

    public void setMsoUtils(MsoUtils msoUtils) {
        this.msoUtils = msoUtils;
    }

    public SDNCAdapterUtils getSdncAdapterUtils() {
        return sdncAdapterUtils;
    }

    public void setSdncAdapterUtils(SDNCAdapterUtils sdncAdapterUtils) {
        this.sdncAdapterUtils = sdncAdapterUtils;
    }
}
