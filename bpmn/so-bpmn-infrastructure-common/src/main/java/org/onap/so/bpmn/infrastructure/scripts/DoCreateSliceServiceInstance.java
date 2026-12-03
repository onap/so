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

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.AllottedResource;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aai.domain.yang.ServiceProfile;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.beans.nsmf.SliceTaskParamsAdapter;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;



public class DoCreateSliceServiceInstance extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(DoCreateSliceServiceInstance.class);

    private JsonUtils jsonUtil = new JsonUtils();

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private AAIResourcesClient client = getAAIClient();

    /** Enable workflow debugging for the service profile creation steps. */
    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.trace("Enter preProcessRequest()");
        // here modelVersion is not set, we use modelUuid to decompose the service.
        execution.setVariable("isDebugLogEnabled", true);

        logger.trace("Exit preProcessRequest");
    }

    /**
     * prepare decompose service profile instance template
     *
     * @param execution
     */
    public void prepareDecomposeService(DelegateExecution execution) {

        String uuiRequest = Objects.toString(execution.getVariable("uuiRequest"), null);
        String modelInvariantUuid = jsonUtil.getJsonValue(uuiRequest, "service.serviceInvariantUuid");
        String modelUuid = jsonUtil.getJsonValue(uuiRequest, "service.serviceUuid");
        String serviceModelInfo = "{\n" + "            \"modelInvariantUuid\":\"" + modelInvariantUuid + "\",\n"
                + "            \"modelUuid\":\"" + modelUuid + "\",\n" + "            \"modelVersion\":\"\"\n"
                + "             }";
        execution.setVariable("serviceModelInfo", serviceModelInfo);
    }

    /**
     * create service-profile instance in aai
     *
     * @param execution
     */
    public void createServiceProfileInstance(DelegateExecution execution) {

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        ServiceDecomposition serviceDecomposition =
                (ServiceDecomposition) execution.getVariable("serviceProfileDecomposition");
        ModelInfo modelInfo = serviceDecomposition.getModelInfo();

        String serviceRole = "service-profile";
        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        Map<String, Object> serviceProfile = sliceParams.getServiceProfile();
        String ssInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
        try {
            ServiceInstance ss = new ServiceInstance();
            ss.setServiceInstanceId(ssInstanceId);
            String sliceInstanceName = Objects.toString(execution.getVariable("serviceInstanceName"), null);
            ss.setServiceInstanceName(sliceInstanceName);
            ss.setServiceType(Objects.toString(serviceProfile.get("sST"), null));
            String serviceStatus = "deactivated";
            ss.setOrchestrationStatus(serviceStatus);
            String modelInvariantUuid = modelInfo.getModelInvariantUuid();
            String modelUuid = modelInfo.getModelUuid();
            ss.setModelInvariantId(modelInvariantUuid);
            ss.setModelVersionId(modelUuid);
            String serviceInstanceLocationid = Objects.toString(serviceProfile.get("pLMNIdList"), null);
            ss.setServiceInstanceLocationId(serviceInstanceLocationid);
            String snssai = Objects.toString(serviceProfile.get("sNSSAI"), null);
            ss.setEnvironmentContext(snssai);
            ss.setServiceRole(serviceRole);

            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                            .serviceSubscription(subscriptionServiceType).serviceInstance(ssInstanceId));
            client.create(uri, ss);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateSliceServiceInstance.instantiateSliceService. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }


        RollbackData rollbackData = (RollbackData) execution.getVariable("RollbackData");
        if (rollbackData == null) {
            rollbackData = new RollbackData();
        }

        rollbackData.put("SERVICEINSTANCE", "rollbackAAI", "true");
        rollbackData.put("SERVICEINSTANCE", "serviceInstanceId", ssInstanceId);
        rollbackData.put("SERVICEINSTANCE", "subscriptionServiceType", subscriptionServiceType);
        rollbackData.put("SERVICEINSTANCE", "globalSubscriberId", globalSubscriberId);
        execution.setVariable("rollbackData", rollbackData);
        execution.setVariable("RollbackData", rollbackData);
        logger.debug("RollbackData:" + rollbackData);

    }

    /**
     * create service profile in aai
     *
     * @param execution
     */
    public void createServiceProfile(DelegateExecution execution) {

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        Map<String, Object> serviceProfileMap = sliceParams.getServiceProfile();

        String serviceProfileInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
        String serviceProfileId = UUID.randomUUID().toString();
        serviceProfileMap.put("profileId", serviceProfileId);

        ServiceProfile serviceProfile = new ServiceProfile();
        serviceProfile.setProfileId(serviceProfileId);
        serviceProfile.setLatency(Integer.parseInt(Objects.toString(serviceProfileMap.get("latency"))));
        serviceProfile.setMaxNumberOfUEs(Integer.parseInt(Objects.toString(serviceProfileMap.get("maxNumberofUEs"))));
        serviceProfile.setCoverageAreaTAList(Objects.toString(serviceProfileMap.get("coverageAreaTAList")));
        serviceProfile.setUeMobilityLevel(Objects.toString(serviceProfileMap.get("uEMobilityLevel")));
        serviceProfile.setResourceSharingLevel(Objects.toString(serviceProfileMap.get("resourceSharingLevel")));
        serviceProfile.setDlThptPerSlice(Integer.parseInt(Objects.toString(serviceProfileMap.get("dLThptPerSlice"))));
        serviceProfile.setDlThptPerUE(Integer.parseInt(Objects.toString(serviceProfileMap.get("dLThptPerUE"))));
        serviceProfile.setUlThptPerSlice(Integer.parseInt(Objects.toString(serviceProfileMap.get("uLThptPerSlice"))));
        serviceProfile.setUlThptPerUE(Integer.parseInt(Objects.toString(serviceProfileMap.get("uLThptPerUE"))));
        serviceProfile.setActivityFactor(Integer.parseInt(Objects.toString(serviceProfileMap.get("activityFactor"))));
        serviceProfile
                .setMaxNumberOfConns(Integer.parseInt(Objects.toString(serviceProfileMap.get("maxNumberofConns"))));

        serviceProfile.setJitter(Integer.parseInt(Objects.toString(serviceProfileMap.get("jitter"))));
        serviceProfile.setSurvivalTime("0");
        serviceProfile.setReliability("");
        try {
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType)
                    .serviceInstance(serviceProfileInstanceId).serviceProfile(serviceProfileId));
            client.create(uri, serviceProfile);
            execution.setVariable("sliceTaskParams", sliceParams);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateSliceServiceInstance.instantiateSliceService. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    /**
     * create allotted resource todo: unfinished
     *
     * @param execution
     */
    public void createAllottedResource(DelegateExecution execution) {

        try {
            String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
            String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
            ServiceDecomposition serviceDecomposition =
                    (ServiceDecomposition) execution.getVariable("serviceProfileDecomposition");
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);

            List<org.onap.so.bpmn.core.domain.AllottedResource> allottedResourceList =
                    serviceDecomposition.getAllottedResources();
            for (org.onap.so.bpmn.core.domain.AllottedResource allottedResource : allottedResourceList) {
                String allottedResourceId = UUID.randomUUID().toString();

                AAIResourceUri allottedResourceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                        .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType)
                        .serviceInstance(serviceInstanceId).allottedResource(allottedResourceId));

                execution.setVariable("allottedResourceUri", allottedResourceUri);
                String arType = allottedResource.getAllottedResourceType();
                String arRole = allottedResource.getAllottedResourceRole();
                String modelInvariantId = allottedResource.getModelInfo().getModelInvariantUuid();
                String modelVersionId = allottedResource.getModelInfo().getModelUuid();

                AllottedResource resource = new AllottedResource();
                resource.setId(allottedResourceId);
                resource.setType(arType);
                resource.setAllottedResourceName("Allotted_" + execution.getVariable("serviceInstanceName"));
                resource.setRole(arRole);
                resource.setModelInvariantId(modelInvariantId);
                resource.setModelVersionId(modelVersionId);

                client.create(allottedResourceUri, resource);

                execution.setVariable("allottedResourceId", allottedResourceId);
            }

        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in createAaiAR " + ex.getMessage());
        }
    }


    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public AAIResourcesClient getClient() {
        return client;
    }

    public void setClient(AAIResourcesClient client) {
        this.client = client;
    }

    public static final class CreateServiceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceInstance().createServiceProfile(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class CreateServiceProfileInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceInstance().createServiceProfileInstance(execution);
        }
    }

    public static final class CreateAllottedResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceInstance().createAllottedResource(execution);
        }
    }

    public static final class PrepareDecomposeService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateSliceServiceInstance().prepareDecomposeService(execution);
        }
    }
}
