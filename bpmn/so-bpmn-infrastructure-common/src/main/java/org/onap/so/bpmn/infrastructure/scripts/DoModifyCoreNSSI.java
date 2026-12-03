/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020  Telecom Italia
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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.v19.AllottedResource;
import org.onap.aai.domain.yang.v19.ServiceInstance;
import org.onap.aai.domain.yang.v19.SliceProfile;
import org.onap.aai.domain.yang.v19.SliceProfiles;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import static org.apache.commons.lang3.StringUtils.isBlank;

public class DoModifyCoreNSSI extends DoCommonCoreNSSI {

    private static final Logger LOGGER = LoggerFactory.getLogger(DoModifyCoreNSSI.class);
    private static final ObjectMapper mapper = new ObjectMapper();
    private static final String PREFIX = "DoModifyCoreNSSI";
    private static final String ACTION = "Modify";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start preProcessRequest");

        super.preProcessRequest(execution);

        String modifyAction =
                jsonUtil.getJsonValue(Objects.toString(execution.getVariable("sliceParams"), null), "modifyAction");
        if (isBlank(modifyAction)) {
            String msg = "modifyAction is mandatory parameter";
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        } else {
            String createSliceProfileInstance = "";
            if (modifyAction.equals("allocate")) { // In case Slice Profile should be created
                createSliceProfileInstance = "true";
            } else if (modifyAction.equals("deallocate")) { // In case Slice Profile should be created
                createSliceProfileInstance = "false";
            } else {
                String msg = "Value of modifyAction parameter should be either allocate or deallocate";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            execution.setVariable("isCreateSliceProfileInstance", createSliceProfileInstance);
        }

        execution.setVariable("operationType", "MODIFY");

        LOGGER.debug(getPrefix() + " Exit preProcessRequest");
    }

    /**
     * Prepares Slice Profile
     *
     * @param execution
     * @return SLice Profile
     */
    public SliceProfile prepareSliceProfile(DelegateExecution execution) {
        LOGGER.debug(PREFIX + " Start prepareSliceProfile");

        Map<String, Object> currentNSSI = currentNssi(execution);

        String givenSliceProfileId = Objects.toString(currentNSSI.get("sliceProfileId"), null); // UUID.randomUUID().toString()
        Map<String, Object> sliceProfileMap;
        try {
            sliceProfileMap = mapper.readValue(Objects.toString(currentNSSI.get("sliceProfile"), null),
                    new TypeReference<Map<String, Object>>() {});
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e.getMessage(), e);
        }

        SliceProfile sliceProfile = new SliceProfile();
        sliceProfile.setServiceAreaDimension("");
        sliceProfile.setPayloadSize(0);
        sliceProfile.setJitter(0);
        sliceProfile.setSurvivalTime(0);
        sliceProfile.setExpDataRate(0);
        sliceProfile.setTrafficDensity(0);
        sliceProfile.setConnDensity(0);
        sliceProfile.setSNssai(Objects.toString(currentNSSI.get("S-NSSAI"), null));

        if (sliceProfileMap.get("expDataRateUL") != null) {
            sliceProfile.setExpDataRateUL(Integer.parseInt(sliceProfileMap.get("expDataRateUL").toString()));
        }

        if (sliceProfileMap.get("expDataRateDL") != null) {
            sliceProfile.setExpDataRateDL(Integer.parseInt(sliceProfileMap.get("expDataRateDL").toString()));
        }

        if (sliceProfileMap.get("activityFactor") != null) {
            sliceProfile.setActivityFactor(Integer.parseInt(sliceProfileMap.get("activityFactor").toString()));
        }

        if (sliceProfileMap.get("resourceSharingLevel") != null) {
            sliceProfile.setResourceSharingLevel(sliceProfileMap.get("resourceSharingLevel").toString());
        }

        if (sliceProfileMap.get("uEMobilityLevel") != null) {
            sliceProfile.setUeMobilityLevel(sliceProfileMap.get("uEMobilityLevel").toString());
        }

        if (sliceProfileMap.get("coverageAreaTAList") != null) {
            sliceProfile.setCoverageAreaTAList(sliceProfileMap.get("coverageAreaTAList").toString());
        }

        if (sliceProfileMap.get("maxNumberOfUEs") != null) {
            sliceProfile.setMaxNumberOfUEs(Integer.parseInt(sliceProfileMap.get("maxNumberOfUEs").toString()));
        }

        if (sliceProfileMap.get("latency") != null) {
            sliceProfile.setLatency(Integer.parseInt(sliceProfileMap.get("latency").toString()));
        }

        sliceProfile.setProfileId(givenSliceProfileId);
        sliceProfile.setE2ELatency(0);

        LOGGER.debug(PREFIX + " Exit prepareSliceProfile");

        return sliceProfile;
    }

    /**
     * Prepares Slice Profile Instance
     *
     * @param execution
     * @return Slice Profile Instance
     */
    public ServiceInstance prepareSliceProfileInstance(DelegateExecution execution) {
        LOGGER.debug(PREFIX + " Start prepareSliceProfileInstance");

        Map<String, Object> currentNSSI = currentNssi(execution);

        ServiceInstance sliceProfileInstance = new ServiceInstance();
        String sliceProfileInstanceId = UUID.randomUUID().toString();
        sliceProfileInstance.setServiceInstanceId(sliceProfileInstanceId);

        String sliceInstanceName = "sliceprofile_" + sliceProfileInstanceId;
        sliceProfileInstance.setServiceInstanceName(sliceInstanceName);

        String serviceType = jsonUtil.getJsonValue(Objects.toString(currentNSSI.get("sliceProfile"), null), "sST");
        sliceProfileInstance.setServiceType(serviceType);

        String serviceStatus = "deactivated";
        sliceProfileInstance.setOrchestrationStatus(serviceStatus);

        String serviceInstanceLocationid =
                jsonUtil.getJsonValue(Objects.toString(currentNSSI.get("sliceProfile"), null), "pLMNIdList");
        sliceProfileInstance.setServiceInstanceLocationId(serviceInstanceLocationid);

        String serviceRole = "slice-profile-instance";
        sliceProfileInstance.setServiceRole(serviceRole);
        @SuppressWarnings("unchecked")
        List<String> snssaiList = (List<String>) currentNSSI.get("S-NSSAIs");
        String snssai = snssaiList.get(0);

        sliceProfileInstance.setEnvironmentContext(snssai);
        sliceProfileInstance.setWorkloadContext("CN-NF");

        // TO DO: Model info

        LOGGER.debug(PREFIX + " Exit prepareSliceProfileInstance");

        return sliceProfileInstance;
    }

    /**
     * Creates Slice Profile Instance
     *
     * @param execution
     */
    public void createSliceProfileInstance(DelegateExecution execution) {
        LOGGER.debug(PREFIX + " Start createSliceProfileInstance");

        Map<String, Object> currentNSSI = currentNssi(execution);

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        SliceProfile sliceProfile = prepareSliceProfile(execution);

        ServiceInstance sliceProfileInstance = prepareSliceProfileInstance(execution);

        SliceProfiles sliceProfiles = new SliceProfiles();
        sliceProfiles.getSliceProfile().add(sliceProfile);
        sliceProfileInstance.setSliceProfiles(sliceProfiles);

        try {
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType)
                    .serviceInstance(sliceProfileInstance.getServiceInstanceId()));
            client.create(uri, sliceProfileInstance);

            currentNSSI.put("createdSliceProfileInstanceId", sliceProfileInstance.getServiceInstanceId());
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 25000,
                    "Exception occurred while Slice Profile create call:" + ex.getMessage());
        }

        LOGGER.debug(PREFIX + " Exit createSliceProfileInstance");
    }

    /**
     * Creates Allotted Resource
     *
     * @param execution
     * @return AllottedResource
     */
    public AllottedResource createAllottedResource(DelegateExecution execution) {
        LOGGER.debug(PREFIX + " Start createAllottedResource");

        Map<String, Object> currentNSSI = currentNssi(execution);

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
        String sliceProfileInstanceId = Objects.toString(currentNSSI.get("createdSliceProfileInstanceId"), null);

        AllottedResource allottedResource = new AllottedResource();

        String allottedResourceId = UUID.randomUUID().toString();

        allottedResource.setId(allottedResourceId);

        // TO DO: No other info

        try {
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri allottedResourceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType)
                    .serviceInstance(sliceProfileInstanceId).allottedResource(allottedResourceId));

            client.create(allottedResourceUri, allottedResource);

            currentNSSI.put("allottedResourceUri", allottedResourceUri);
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 25000,
                    "Exception occurred while Allotted Resource create call:" + ex.getMessage());
        }

        LOGGER.debug(PREFIX + " Exit createAllottedResource");

        return allottedResource;
    }

    /**
     * Creates Slice Profile association with NSSI
     *
     * @param execution
     */
    public void associateSliceProfileInstanceWithNSSI(DelegateExecution execution) {
        LOGGER.debug(PREFIX + " Start associateSliceProfileInstanceWithNSSI");

        Map<String, Object> currentNSSI = currentNssi(execution);

        String nssiId = Objects.toString(currentNSSI.get("nssiId"), null);

        String sliceProfileInstanceId = Objects.toString(currentNSSI.get("createdSliceProfileInstanceId"), null);

        AAIResourcesClient client = getAAIClient();

        // Creates Allotted Resource
        createAllottedResource(execution);
        AAIResourceUri allottedResourceUri = (AAIResourceUri) currentNSSI.get("allottedResourceUri");

        // Associates Allotted Resource with Slice Profile Instance
        try {
            AAIResourceUri sliceProfileInstanceUri =
                    AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(sliceProfileInstanceId));
            Optional<ServiceInstance> sliceProfileInstanceOpt =
                    client.get(ServiceInstance.class, sliceProfileInstanceUri);
            if (sliceProfileInstanceOpt.isPresent()) {

                client.connect(sliceProfileInstanceUri, allottedResourceUri);
            } else {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                        "No slice profile instance found with id = " + sliceProfileInstanceId);
            }

        } catch (Exception e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 25000,
                    "Exception occured while Slice Profile Instance update call: " + e.getMessage());
        }

        // Associates NSSI with Allotted Resource
        try {
            AAIResourceUri nssiUri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(nssiId));
            client.connect(allottedResourceUri, nssiUri);
        } catch (Exception e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 25000,
                    "Exception occured while NSSI with Allotted Resource connect call: " + e.getMessage());
        }

        LOGGER.debug(PREFIX + " Exit associateSliceProfileInstanceWithNSSI");
    }

    @Override
    public void checkAssociatedProfiles(DelegateExecution execution, List<SliceProfile> associatedProfiles,
            ServiceInstance nssi) {
        LOGGER.debug(PREFIX + " Start checkAssociatedProfiles");

        LOGGER.debug("associatedProfiles == null = " + (associatedProfiles == null));
        if (associatedProfiles == null || associatedProfiles.isEmpty()) {
            String isCreateSliceProfileInstanceVar =
                    Objects.toString(execution.getVariable("isCreateSliceProfileInstance"), null);
            boolean isCreateSliceProfileInstance = Boolean.parseBoolean(isCreateSliceProfileInstanceVar);

            if (!isCreateSliceProfileInstance) { // New Slice Profile Instance should not be created
                String msg =
                        String.format("No associated profiles found for NSSI %s in AAI", nssi.getServiceInstanceId());
                LOGGER.error(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
            }
        }

        LOGGER.debug(PREFIX + " Exit checkAssociatedProfiles");
    }

    /**
     * Calculates a final list of S-NSSAI
     *
     * @param execution
     */
    public void calculateSNSSAI(DelegateExecution execution) {
        LOGGER.debug(getPrefix() + " Start calculateSNSSAI");

        Map<String, Object> currentNSSI = currentNssi(execution);

        @SuppressWarnings("unchecked")
        List<SliceProfile> associatedProfiles = (List<SliceProfile>) currentNSSI.get("associatedProfiles");

        String currentSNSSAI = Objects.toString(currentNSSI.get("S-NSSAI"), null);

        String givenSliceProfileId = Objects.toString(currentNSSI.get("sliceProfileId"), null);

        List<String> snssais = new ArrayList<>();

        String isCreateSliceProfileInstanceVar =
                Objects.toString(execution.getVariable("isCreateSliceProfileInstance"), null);

        boolean isCreateSliceProfileInstance = Boolean.parseBoolean(isCreateSliceProfileInstanceVar);

        if (isCreateSliceProfileInstance) { // Slice Profile Instance has to be created
            for (SliceProfile associatedProfile : associatedProfiles) {
                snssais.add(associatedProfile.getSNssai());
            }

            snssais.add(currentSNSSAI);
        } else { // Slice profile instance has to be deleted
            if (associatedProfiles != null) {
                for (SliceProfile associatedProfile : associatedProfiles) {
                    if (!Objects.equals(associatedProfile.getProfileId(), givenSliceProfileId)) { // not given profile
                                                                                                  // id
                        LOGGER.debug("calculateSNSSAI: associatedProfile.getSNssai()" + associatedProfile.getSNssai());
                        snssais.add(associatedProfile.getSNssai());
                    } else {
                        currentNSSI.put("sliceProfileS-NSSAI", associatedProfile);
                    }
                }
            }
        }

        currentNSSI.put("S-NSSAIs", snssais);

        LOGGER.debug(getPrefix() + " Exit calculateSNSSAI");
    }

    private String getPrefix() {
        return PREFIX;
    }

    @Override
    public String getAction() {
        return ACTION;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> currentNssi(DelegateExecution execution) {
        return (Map<String, Object>) execution.getVariable("currentNSSI");
    }

    public static final class GetNetworkServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().getNetworkServiceInstance(execution);
        }
    }

    public static final class GetConstituteVNFFromNetworkServiceInst implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().getConstituteVNFFromNetworkServiceInst(execution);
        }
    }

    public static final class GetNSSIAssociatedProfiles implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().getNSSIAssociatedProfiles(execution);
        }
    }

    public static final class PrepareUpdateResourceOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().prepareUpdateResourceOperationStatus(execution);
        }
    }

    public static final class CreateSliceProfileInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().createSliceProfileInstance(execution);
        }
    }

    public static final class AssociateSliceProfileInstanceWithNSSI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().associateSliceProfileInstanceWithNSSI(execution);
        }
    }

    public static final class RemoveSPAssociationWithNSSI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().removeSPAssociationWithNSSI(execution);
        }
    }

    public static final class DeleteSliceProfileInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().deleteSliceProfileInstance(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().preProcessRequest(execution);
        }
    }

    public static final class PrepareFailedOperationStatusUpdate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().prepareFailedOperationStatusUpdate(execution);
        }
    }

    public static final class CalculateSNSSAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().calculateSNSSAI(execution);
        }
    }

    public static final class InvokePUTServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().invokePUTServiceInstance(execution);
        }
    }

    public static final class GetPUTServiceInstanceProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().getPUTServiceInstanceProgress(execution);
        }
    }

    public static final class TimeDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().timeDelay(execution);
        }
    }

    public static final class PostProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyCoreNSSI().postProcessRequest(execution);
        }
    }
}
