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

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.aai.domain.yang.SliceProfile;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

public class DoCreateTnNssiInstance extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(DoCreateTnNssiInstance.class);
    private JsonUtils jsonUtil = new JsonUtils();
    private TnNssmfUtils tnNssmfUtils = new TnNssmfUtils();
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private String prefix = "DCTN_";

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        String msg = "";
        logger.trace("Enter preProcessRequest()");

        execution.setVariable("prefix", prefix);

        String modelInvariantUuid = value(execution, "modelInvariantUuid");
        String modelUuid = value(execution, "modelUuid");

        boolean isDebugLogEnabled = true;
        execution.setVariable("isDebugLogEnabled", isDebugLogEnabled);
        String serviceModelInfo = ("{\n" + "            \"modelInvariantUuid\":\"%s\",\n"
                + "            \"modelUuid\":\"%s\",\n" + "            \"modelVersion\":\"\"\n" + "             }")
                        .formatted(modelInvariantUuid, modelUuid);
        execution.setVariable("serviceModelInfo", serviceModelInfo);

        if (isBlank(value(execution, "enableSdnc"))) {
            tnNssmfUtils.setEnableSdncConfig(execution);
        }

        logger.trace("Exit preProcessRequest");
    }

    public void createSliceProfile(DelegateExecution execution) {

        String ssInstanceId = value(execution, "sliceServiceInstanceId");
        String sliceProfileStr = value(execution, "sliceProfile");
        String sliceProfileId = UUID.randomUUID().toString();
        SliceProfile sliceProfile = new SliceProfile();
        sliceProfile.setProfileId(sliceProfileId);
        sliceProfile.setLatency(Integer.parseInt(jsonUtil.getJsonValue(sliceProfileStr, "latency")));
        sliceProfile.setResourceSharingLevel(jsonUtil.getJsonValue(sliceProfileStr, "resourceSharingLevel"));

        sliceProfile.setMaxBandwidth(Integer.parseInt(jsonUtil.getJsonValue(sliceProfileStr, "maxBandwidth")));

        try {
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIUriFactory
                    .createResourceUri(AAIFluentTypeBuilder.business().customer(value(execution, "globalSubscriberId"))
                            .serviceSubscription(value(execution, "subscriptionServiceType"))
                            .serviceInstance(ssInstanceId).sliceProfile(sliceProfileId));
            client.create(uri, sliceProfile);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateSliceServiceInstance.instantiateSliceService. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void createServiceInstance(DelegateExecution execution) {

        String serviceRole = "nssi";
        String serviceType = value(execution, "subscriptionServiceType");
        String ssInstanceId = value(execution, "sliceServiceInstanceId");
        String sliceProfileStr = value(execution, "sliceProfile");
        String sst = value(execution, "sst");
        try {
            if (sliceProfileStr == null || sliceProfileStr.isEmpty()) {
                String msg = "ERROR: createServiceInstance: sliceProfile is null";
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }

            org.onap.aai.domain.yang.ServiceInstance ss = new org.onap.aai.domain.yang.ServiceInstance();
            ss.setServiceInstanceId(ssInstanceId);
            String sliceInstanceName = value(execution, "sliceServiceInstanceName");
            if (isBlank(sliceInstanceName)) {
                logger.error("ERROR: createServiceInstance: sliceInstanceName is null");
                sliceInstanceName = ssInstanceId;
            }
            ss.setServiceInstanceName(sliceInstanceName);
            ss.setServiceType(sst);
            String serviceStatus = "deactivated";
            ss.setOrchestrationStatus(serviceStatus);
            String modelInvariantUuid = value(execution, "modelInvariantUuid");
            String modelUuid = value(execution, "modelUuid");
            ss.setModelInvariantId(modelInvariantUuid);
            ss.setModelVersionId(modelUuid);
            String serviceInstanceLocationId = tnNssmfUtils.getFirstPlmnIdFromSliceProfile(sliceProfileStr);
            ss.setServiceInstanceLocationId(serviceInstanceLocationId);
            String snssai = tnNssmfUtils.getFirstSnssaiFromSliceProfile(sliceProfileStr);

            ss.setEnvironmentContext("tn");
            ss.setServiceRole(serviceRole);

            String domainTypeStr = jsonUtil.getJsonValue(sliceProfileStr, "domainType");
            if (isNotBlank(domainTypeStr)) {
                ss.setWorkloadContext(domainTypeStr);
            }

            String resourceSharingLevel = jsonUtil.getJsonValue(sliceProfileStr, "resourceSharingLevel");
            if (isNotBlank(resourceSharingLevel)) {
                ss.setServiceFunction(resourceSharingLevel);
            }

            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(value(execution, "globalSubscriberId"))
                    .serviceSubscription(value(execution, "subscriptionServiceType")).serviceInstance(ssInstanceId));
            client.create(uri, ss);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateTnNssiInstance.createServiceInstance: " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void createAllottedResource(DelegateExecution execution) {
        String ssInstanceId = value(execution, "sliceServiceInstanceId");

        try {
            List<String> networkStrList = jsonUtil.StringArrayToList(value(execution, "transportSliceNetworks"));

            for (String networkStr : networkStrList) {
                String allottedResourceId = UUID.randomUUID().toString();
                AAIResourceUri allottedResourceUri = AAIUriFactory.createResourceUri(
                        AAIFluentTypeBuilder.business().customer(value(execution, "globalSubscriberId"))
                                .serviceSubscription(value(execution, "subscriptionServiceType"))
                                .serviceInstance(value(execution, "sliceServiceInstanceId"))
                                .allottedResource(allottedResourceId));
                execution.setVariable("allottedResourceUri", allottedResourceUri);
                String modelInvariantId = value(execution, "modelInvariantUuid");
                String modelVersionId = value(execution, "modelUuid");

                org.onap.aai.domain.yang.AllottedResource resource = new org.onap.aai.domain.yang.AllottedResource();
                resource.setId(allottedResourceId);
                resource.setType("TsciNetwork");
                resource.setAllottedResourceName("network_" + execution.getVariable("sliceServiceInstanceName"));
                getAAIClient().create(allottedResourceUri, resource);

                createNetworkPolicyForAllocatedResource(execution, ssInstanceId, allottedResourceId);

                String linkArrayStr = jsonUtil.getJsonValue(networkStr, "connectionLinks");
                createLogicalLinksForAllocatedResource(execution, linkArrayStr, ssInstanceId, allottedResourceId);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateTnNssiInstance.createAllottedResource: " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void createNetworkPolicy(DelegateExecution execution, String ssInstanceId, String networkPolicyId) {
        try {

            String sliceProfileStr = value(execution, "sliceProfile");
            if (sliceProfileStr == null || sliceProfileStr.isEmpty()) {
                String msg = "ERROR: createNetworkPolicy: sliceProfile is null";
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }

            NetworkPolicy networkPolicy = new NetworkPolicy();
            networkPolicy.setNetworkPolicyId(networkPolicyId);
            networkPolicy.setName("TSCi policy");
            networkPolicy.setType("SLA");
            networkPolicy.setNetworkPolicyFqdn(ssInstanceId);

            String latencyStr = jsonUtil.getJsonValue(sliceProfileStr, "latency");
            if (latencyStr != null && !latencyStr.isEmpty()) {
                networkPolicy.setLatency(Integer.parseInt(latencyStr));
            }

            String bwStr = jsonUtil.getJsonValue(sliceProfileStr, "maxBandwidth");
            if (bwStr != null && !bwStr.isEmpty()) {
                networkPolicy.setMaxBandwidth(Integer.parseInt(bwStr));
            } else {
                logger.debug("ERROR: createNetworkPolicy: maxBandwidth is null");
            }

            AAIResourceUri networkPolicyUri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkPolicy(networkPolicyId));
            getAAIClient().create(networkPolicyUri, networkPolicy);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateSliceServiceInstance.instantiateSliceService. " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void createNetworkPolicyForAllocatedResource(DelegateExecution execution, String ssInstanceId,
            String allottedResourceId) {
        try {
            AAIResourceUri allottedResourceUri = AAIUriFactory
                    .createResourceUri(AAIFluentTypeBuilder.business().customer(value(execution, "globalSubscriberId"))
                            .serviceSubscription(value(execution, "subscriptionServiceType"))
                            .serviceInstance(ssInstanceId).allottedResource(allottedResourceId));

            if (!getAAIClient().exists(allottedResourceUri)) {
                logger.info("ERROR: createLogicalLinksForAllocatedResource: allottedResource not exist: uri={}",
                        allottedResourceUri);
                return;
            }

            String networkPolicyId = UUID.randomUUID().toString();
            createNetworkPolicy(execution, ssInstanceId, networkPolicyId);

            tnNssmfUtils.attachNetworkPolicyToAllottedResource(execution, TnNssmfUtils.getAAI_VERSION(),
                    allottedResourceUri, networkPolicyId);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateSliceServiceInstance.instantiateSliceService. " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void createLogicalLinksForAllocatedResource(DelegateExecution execution, String linkArrayStr,
            String ssInstanceId, String allottedResourceId) {
        try {
            AAIResourceUri allottedResourceUri = AAIUriFactory
                    .createResourceUri(AAIFluentTypeBuilder.business().customer(value(execution, "globalSubscriberId"))
                            .serviceSubscription(value(execution, "subscriptionServiceType"))
                            .serviceInstance(ssInstanceId).allottedResource(allottedResourceId));

            if (!getAAIClient().exists(allottedResourceUri)) {
                logger.info("ERROR: createLogicalLinksForAllocatedResource: allottedResource not exist: uri={}",
                        allottedResourceUri);
                return;
            }

            List<String> linkStrList = jsonUtil.StringArrayToList(linkArrayStr);

            for (String linkStr : linkStrList) {
                String linkId = jsonUtil.getJsonValue(linkStr, "name");
                if (isBlank(linkId)) {
                    linkId = "tn-nssmf-" + UUID.randomUUID().toString();
                }
                logger.debug("createLogicalLinksForAllocatedResource: linkId=" + linkId);

                String epA = jsonUtil.getJsonValue(linkStr, "transportEndpointA");
                String epB = jsonUtil.getJsonValue(linkStr, "transportEndpointB");
                String modelInvariantId = value(execution, "modelInvariantUuid");
                String modelVersionId = value(execution, "modelUuid");

                org.onap.aai.domain.yang.LogicalLink resource = new org.onap.aai.domain.yang.LogicalLink();
                resource.setLinkId(linkId);
                resource.setLinkName(epA);
                resource.setLinkName2(epB);
                resource.setLinkType("TsciConnectionLink");
                resource.setInMaint(false);

                AAIResourceUri logicalLinkUri =
                        AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().logicalLink(epA));
                getAAIClient().create(logicalLinkUri, resource);

                tnNssmfUtils.attachLogicalLinkToAllottedResource(execution, TnNssmfUtils.getAAI_VERSION(),
                        allottedResourceUri, epA);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg =
                    "Exception in DoCreateTnNssiInstance.createLogicalLinksForAllocatedResource: " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void preprocessSdncAllocateTnNssiRequest(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".preProcessSDNCActivateRequest(" + "execution=" + execution.getId() + ")";
        logger.trace("Entered " + method);

        logger.trace("STARTED preProcessSDNCActivateRequest Process");
        try {
            String serviceInstanceId = value(execution, "sliceServiceInstanceId");

            String createSDNCRequest = tnNssmfUtils.buildSDNCRequest(execution, serviceInstanceId, "create");

            execution.setVariable("TNNSSMF_SDNCRequest", createSDNCRequest);
            logger.debug("Outgoing SDNCRequest is: \n" + createSDNCRequest);

        } catch (Exception e) {
            logger.debug("Exception Occured Processing preProcessSDNCActivateRequest. Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during  preProcessSDNCActivateRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED  preProcessSDNCActivateRequest Process");
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        tnNssmfUtils.validateSDNCResponse(execution, response, method);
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

    public TnNssmfUtils getTnNssmfUtils() {
        return tnNssmfUtils;
    }

    public void setTnNssmfUtils(TnNssmfUtils tnNssmfUtils) {
        this.tnNssmfUtils = tnNssmfUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateTnNssiInstance().preProcessRequest(execution);
        }
    }

    public static final class CreateServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateTnNssiInstance().createServiceInstance(execution);
        }
    }

    public static final class CreateAllottedResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateTnNssiInstance().createAllottedResource(execution);
        }
    }

    public static final class PreprocessSdncAllocateTnNssiRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateTnNssiInstance().preprocessSdncAllocateTnNssiRequest(execution);
        }
    }

    public static final class ValidateSDNCResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateTnNssiInstance().validateSDNCResponse(execution,
                    value(execution, "TNNSSMF_SDNCAdapterResponse"), "allocate");
        }
    }
}
