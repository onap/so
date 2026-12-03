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
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

public class DoCloudLeasedLineCreate extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(DoCloudLeasedLineCreate.class);
    private JsonUtils jsonUtil = new JsonUtils();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private ServiceIntentUtils serviceIntentUtils = new ServiceIntentUtils();
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private String prefix = "CLLC_";

    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("Start preProcessRequest");
        execution.setVariable("prefix", prefix);
        String msg = "";

        try {
            execution.setVariable("startTime", System.currentTimeMillis());

            msg = serviceIntentUtils.getExecutionInputParams(execution);
            logger.debug("Create CLL input parameters: " + msg);

            serviceIntentUtils.setSdncCallbackUrl(execution, true);
            logger.debug("SDNC Callback URL: " + execution.getVariable("sdncCallbackUrl"));

            String additionalPropJsonStr = stringVariable(execution, "serviceIntentParams");

            String cllId = JsonUtils.getJsonValue(additionalPropJsonStr, "serviceInstanceID"); // for debug
            if (isBlank(cllId)) {
                cllId = UUID.randomUUID().toString();
            }

            String operationId = UUID.randomUUID().toString();
            execution.setVariable("operationId", operationId);

            logger.debug("Generate new CLL ID:" + cllId);
            cllId = UriUtils.encode(cllId, "UTF-8");
            execution.setVariable("cllId", cllId);

            String cllName = stringVariable(execution, "servicename");
            execution.setVariable("cllName", cllName);

            String sst = stringVariable(execution, "sst");
            execution.setVariable("sst", sst);

            String transportNetworks = JsonUtils.getJsonValue(additionalPropJsonStr, "transportNetworks");
            if (isBlank(transportNetworks)) {
                msg = "ERROR: preProcessRequest: Input transportNetworks is null";
                logger.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("transportNetworks", transportNetworks);
            }
            logger.debug("transportNetworks: " + transportNetworks);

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

    public void updateAAIOrchStatus(DelegateExecution execution) {
        logger.debug("Start updateAAIOrchStatus");
        String cllId = stringVariable(execution, "cllId");
        String orchStatus = stringVariable(execution, "orchestrationStatus");

        try {
            ServiceInstance si = new ServiceInstance();
            si.setOrchestrationStatus(orchStatus);
            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIClientUriFactory
                    .createResourceUri(AAIFluentTypeBuilder.Types.SERVICE_INSTANCE.getFragment(cllId));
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
        String operType = "CREATE";

        ResourceOperationStatus roStatus = serviceIntentUtils.buildRoStatus(modelUuid, cllId, jobId, nsiId, operType,
                status, progress, statusDescription);

        logger.debug("prepareUpdateJobStatus: roStatus={}", roStatus);
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, roStatus);
    }

    public void createServiceInstance(DelegateExecution execution) {

        String serviceRole = "cll";
        String serviceType = stringVariable(execution, "serviceType");
        String cllId = stringVariable(execution, "cllId");
        try {
            org.onap.aai.domain.yang.ServiceInstance ss = new org.onap.aai.domain.yang.ServiceInstance();
            ss.setServiceInstanceId(cllId);
            String cllName = stringVariable(execution, "cllName");
            if (isBlank(cllName)) {
                logger.error("ERROR: createServiceInstance: cllName is null");
                cllName = cllId;
            }
            ss.setServiceInstanceName(cllName);
            ss.setServiceType(serviceType);
            String serviceStatus = "created";
            ss.setOrchestrationStatus(serviceStatus);
            String modelInvariantUuid = stringVariable(execution, "modelInvariantUuid");
            String modelUuid = stringVariable(execution, "modelUuid");
            ss.setModelInvariantId(modelInvariantUuid);
            ss.setModelVersionId(modelUuid);
            ss.setEnvironmentContext("cll");
            ss.setServiceRole(serviceRole);

            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(stringVariable(execution, "globalSubscriberId"))
                    .serviceSubscription(stringVariable(execution, "subscriptionServiceType")).serviceInstance(cllId));
            client.create(uri, ss);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCloudLeasedLineCreate.createServiceInstance: " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void createAllottedResource(DelegateExecution execution) {
        String cllId = stringVariable(execution, "cllId");

        try {
            List<String> networkStrList = jsonUtil.StringArrayToList(stringVariable(execution, "transportNetworks"));

            for (String networkStr : networkStrList) {
                String networkId = JsonUtils.getJsonValue(networkStr, "id");
                String allottedResourceId = isBlank(networkId) ? UUID.randomUUID().toString() : networkId;

                AAIResourceUri allottedResourceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                        .customer(stringVariable(execution, "globalSubscriberId"))
                        .serviceSubscription(stringVariable(execution, "subscriptionServiceType"))
                        .serviceInstance(stringVariable(execution, "cllId")).allottedResource(allottedResourceId));
                execution.setVariable("allottedResourceUri", allottedResourceUri);
                String modelInvariantId = stringVariable(execution, "modelInvariantUuid");
                String modelVersionId = stringVariable(execution, "modelUuid");

                String slaStr = JsonUtils.getJsonValue(networkStr, "sla");
                if (slaStr == null || slaStr.isEmpty()) {
                    String msg = "ERROR: createNetworkPolicy: SLA is null";
                    logger.error(msg);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
                }

                org.onap.aai.domain.yang.AllottedResource resource = new org.onap.aai.domain.yang.AllottedResource();
                resource.setId(allottedResourceId);
                resource.setType("TsciNetwork");
                resource.setAllottedResourceName("network_" + allottedResourceId);
                getAAIClient().create(allottedResourceUri, resource);

                createNetworkPolicyForAllocatedResource(execution, cllId, allottedResourceId, slaStr);

                String linkArrayStr = JsonUtils.getJsonValue(networkStr, "connectionLinks");
                createLogicalLinksForAllocatedResource(execution, linkArrayStr, cllId, allottedResourceId);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCloudLeasedLineCreate.createAllottedResource: " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void createNetworkPolicy(DelegateExecution execution, String cllId, String networkPolicyId, String slaStr) {
        try {

            NetworkPolicy networkPolicy = new NetworkPolicy();
            networkPolicy.setNetworkPolicyId(networkPolicyId);
            networkPolicy.setName("TSCi policy");
            networkPolicy.setType("SLA");
            networkPolicy.setNetworkPolicyFqdn(cllId);

            String latencyStr = JsonUtils.getJsonValue(slaStr, "latency");
            if (latencyStr != null && !latencyStr.isEmpty()) {
                networkPolicy.setLatency(Integer.parseInt(latencyStr));
            }

            String bwStr = JsonUtils.getJsonValue(slaStr, "maxBandwidth");
            if (bwStr != null && !bwStr.isEmpty()) {
                networkPolicy.setMaxBandwidth(Integer.parseInt(bwStr));
            } else {
                logger.debug("ERROR: createNetworkPolicy: maxBandwidth is null");
            }

            // networkPolicy.setReliability(new Object())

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

    public void createNetworkPolicyForAllocatedResource(DelegateExecution execution, String cllId,
            String allottedResourceId, String slaStr) {
        try {
            AAIResourceUri allottedResourceUri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.business().customer(stringVariable(execution, "globalSubscriberId"))
                            .serviceSubscription(stringVariable(execution, "subscriptionServiceType"))
                            .serviceInstance(cllId).allottedResource(allottedResourceId));

            if (!getAAIClient().exists(allottedResourceUri)) {
                logger.info("ERROR: createLogicalLinksForAllocatedResource: allottedResource not exist: uri={}",
                        allottedResourceUri);
                return;
            }

            String networkPolicyId = UUID.randomUUID().toString();
            createNetworkPolicy(execution, cllId, networkPolicyId, slaStr);

            serviceIntentUtils.attachNetworkPolicyToAllottedResource(execution, ServiceIntentUtils.getAAI_VERSION(),
                    allottedResourceUri, networkPolicyId);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateSliceServiceInstance.instantiateSliceService. " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void createLogicalLinksForAllocatedResource(DelegateExecution execution, String linkArrayStr, String cllId,
            String allottedResourceId) {
        try {
            AAIResourceUri allottedResourceUri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.business().customer(stringVariable(execution, "globalSubscriberId"))
                            .serviceSubscription(stringVariable(execution, "subscriptionServiceType"))
                            .serviceInstance(cllId).allottedResource(allottedResourceId));

            if (!getAAIClient().exists(allottedResourceUri)) {
                logger.info("ERROR: createLogicalLinksForAllocatedResource: allottedResource not exist: uri={}",
                        allottedResourceUri);
                return;
            }

            List<String> linkStrList = jsonUtil.StringArrayToList(linkArrayStr);

            for (String linkStr : linkStrList) {
                String linkId = JsonUtils.getJsonValue(linkStr, "name");
                if (isBlank(linkId)) {
                    linkId = "cll-" + UUID.randomUUID().toString();
                }
                logger.debug("createLogicalLinksForAllocatedResource: linkId=" + linkId);

                String epA = JsonUtils.getJsonValue(linkStr, "transportEndpointA");
                String epB = JsonUtils.getJsonValue(linkStr, "transportEndpointB");
                String epBProtect = JsonUtils.getJsonValue(linkStr, "transportEndpointBProtection");
                String modelInvariantId = stringVariable(execution, "modelInvariantUuid");
                String modelVersionId = stringVariable(execution, "modelUuid");

                org.onap.aai.domain.yang.LogicalLink resource = new org.onap.aai.domain.yang.LogicalLink();
                resource.setLinkId(linkId);
                resource.setLinkName(epA);
                resource.setLinkName2(epB);
                if (isNotBlank(epBProtect)) {
                    resource.setSegmentId(epBProtect);
                }
                resource.setLinkType("TsciConnectionLink");
                resource.setInMaint(false);

                // epA is link-name
                AAIResourceUri logicalLinkUri =
                        AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().logicalLink(epA));
                getAAIClient().create(logicalLinkUri, resource);

                serviceIntentUtils.attachLogicalLinkToAllottedResource(execution, ServiceIntentUtils.getAAI_VERSION(),
                        allottedResourceUri, epA);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg =
                    "Exception in DoCloudLeasedLineCreate.createLogicalLinksForAllocatedResource: " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void preprocessSdncCreateCllRequest(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".preProcessSDNCActivateRequest(" + "execution=" + execution.getId() + ")";
        execution.getVariable("isDebugLogEnabled");
        logger.trace("Entered " + method);

        logger.trace("STARTED preProcessSDNCActivateRequest Process");
        try {
            String serviceInstanceId = stringVariable(execution, "cllId");

            String createSDNCRequest = serviceIntentUtils.buildSDNCRequest(execution, serviceInstanceId, "create");

            execution.setVariable("CLL_SDNCRequest", createSDNCRequest);
            logger.debug("Outgoing SDNCRequest is: \n" + createSDNCRequest);

        } catch (Exception e) {
            logger.debug("Exception Occured Processing preProcessSDNCActivateRequest. Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during  preProcessSDNCActivateRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED  preProcessSDNCActivateRequest Process");
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        serviceIntentUtils.validateSDNCResponse(execution, response, method);
    }

    private static String stringVariable(DelegateExecution execution, String name) {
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

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineCreate().preProcessRequest(execution);
        }
    }

    public static final class PrepareInitialJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineCreate().prepareUpdateJobStatus(execution, "INPROGRESS", "10",
                    "Create Cloud Leased Line started");
        }
    }

    public static final class PrepareFinishedJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineCreate().prepareUpdateJobStatus(execution, "FINISHED", "100",
                    "Created CLL successfully");
        }
    }

    public static final class UpdateAAIOrchStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("orchestrationStatus", "created");
            new DoCloudLeasedLineCreate().updateAAIOrchStatus(execution);
        }
    }

    public static final class CreateServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineCreate().createServiceInstance(execution);
        }
    }

    public static final class CreateAllottedResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineCreate().createAllottedResource(execution);
        }
    }

    public static final class PreprocessSdncCreateCllRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineCreate().preprocessSdncCreateCllRequest(execution);
        }
    }

    public static final class ValidateSDNCResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineCreate().validateSDNCResponse(execution,
                    stringVariable(execution, "CLL_SDNCAdapterResponse"), "allocate");
        }
    }
}
