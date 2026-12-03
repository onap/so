/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (c) 2019, CMCC Technologies Co., Ltd.
 *
 * Licensed under the Apache License, Version 2.0 (the "License")
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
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
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.NotFoundException;
import java.net.MalformedURLException;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.SliceProfile;
import org.onap.aai.domain.yang.SliceProfiles;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.beans.nsmf.DeAllocateNssi;
import org.onap.so.beans.nsmf.EsrInfo;
import org.onap.so.beans.nsmf.NetworkType;
import org.onap.so.beans.nsmf.NssiResponse;
import org.onap.so.beans.nsmf.ServiceInfo;
import org.onap.so.beans.nsmf.oof.SubnetType;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.NssmfAdapterUtils;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.OperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoDeallocateNSSI extends AbstractServiceTaskProcessor {
    private static final Logger LOGGER = LoggerFactory.getLogger(DoDeallocateNSSI.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String BAD_NSSMF_RESPONSE = "Received a Bad Response from NSSMF.";

    private final ExceptionUtil exceptionUtil = new ExceptionUtil();
    private final RequestDBUtil requestDBUtil = new RequestDBUtil();
    private final NssmfAdapterUtils nssmfAdapterUtils = new NssmfAdapterUtils(getHttpClientFactory(), new JsonUtils());

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        Object currentNssi = execution.getVariable("currentNSSI");
        if (currentNssi == null || currentNssi instanceof Map && ((Map<?, ?>) currentNssi).isEmpty()) {
            LOGGER.error("currentNSSI is null");
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "currentNSSI is null");
        }
    }

    public void prepareDecomposeService(DelegateExecution execution) {
        try {
            Map<String, Object> nssi = currentNssi(execution);
            String invariantId = Objects.toString(nssi.get("modelInvariantId"));
            String versionId = Objects.toString(nssi.get("modelVersionId"));
            String serviceModelInfo =
                    toJson(Map.of("modelInvariantUuid", invariantId, "modelUuid", versionId, "modelVersion", ""));
            execution.setVariable("serviceModelInfo", serviceModelInfo);
        } catch (Exception failure) {
            String message = "Bpmn error encountered in deallocate nssi. Unexpected Error from method "
                    + "prepareDecomposeService() - " + failure.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    public void processDecomposition(DelegateExecution execution) {
        try {
            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            String vendor = decomposition.getServiceRole();
            NetworkType domain = convertServiceCategory(decomposition.getServiceCategory());

            Map<String, Object> nssi = currentNssi(execution);
            nssi.put("vendor", vendor);
            nssi.put("domainType", domain);
            LOGGER.info("processDecomposition, current vendor-domainType: {}-{}", vendor, domain);
        } catch (Exception failure) {
            String message =
                    "Bpmn error encountered in deallocate nssi. processDecomposition() - " + failure.getMessage();
            LOGGER.debug(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    private NetworkType convertServiceCategory(String category) {
        if (category == null) {
            return null;
        }
        if (category.matches("CN.*")) {
            return SubnetType.CN.getNetworkType();
        }
        if (category.matches("AN.*")) {
            return SubnetType.AN.getNetworkType();
        }
        if (category.matches("TN.*BH.*")) {
            return SubnetType.TN_BH.getNetworkType();
        }
        if (category.matches("TN.*MH.*")) {
            return SubnetType.TN_MH.getNetworkType();
        }
        if (category.matches("TN.*FH.*")) {
            return SubnetType.TN_FH.getNetworkType();
        }
        return null;
    }

    public void sendRequestToNSSMF(DelegateExecution execution) {
        Map<String, Object> nssi = currentNssi(execution);
        String profileId = text(nssi, "profileId");
        String nssiId = text(nssi, "nssiServiceInstanceId");
        String nsiId = text(nssi, "nsiServiceInstanceId");

        DeAllocateNssi request = new DeAllocateNssi();
        request.setNsiId(nsiId);
        request.setNssiId(nssiId);
        request.setTerminateNssiOption(0);
        request.setSnssaiList(Arrays.asList(text(nssi, "snssai")));
        request.setScriptName(Objects.toString(execution.getVariable("scriptName"), null));
        request.setSliceProfileId(profileId);

        ServiceInfo serviceInfo = new ServiceInfo();
        serviceInfo.setServiceInvariantUuid(text(nssi, "modelInvariantId"));
        serviceInfo.setServiceUuid(text(nssi, "modelVersionId"));
        serviceInfo.setNsiId(nsiId);
        serviceInfo.setNssiId(nssiId);
        serviceInfo.setGlobalSubscriberId(text(nssi, "globalSubscriberId"));
        serviceInfo.setSubscriptionServiceType(text(nssi, "serviceType"));
        String serviceInfoJson = toJson(serviceInfo);

        EsrInfo esrInfo = new EsrInfo();
        esrInfo.setNetworkType((NetworkType) nssi.get("domainType"));
        esrInfo.setVendor(text(nssi, "vendor"));
        String esrInfoJson = toJson(esrInfo);

        execution.setVariable("deAllocateNssi", request);
        execution.setVariable("esrInfo", esrInfoJson);
        execution.setVariable("serviceInfo", serviceInfoJson);

        String endpoint = "/api/rest/provMns/v1/NSS/SliceProfiles/" + profileId;
        String payload = "{\"deAllocateNssi\":" + toJson(request) + ",\"esrInfo\":" + esrInfoJson + ",\"serviceInfo\":"
                + serviceInfoJson + "}";
        NssiResponse response;
        try {
            response = nssmfAdapterUtils.sendPostRequestNSSMF(execution, endpoint, payload, NssiResponse.class);
        } catch (MalformedURLException failure) {
            throw new IllegalStateException("Invalid NSSMF adapter endpoint", failure);
        }
        if (response == null) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, BAD_NSSMF_RESPONSE);
        } else {
            nssi.put("jobId", Objects.toString(response.getJobId(), ""));
            nssi.put("jobProgress", 0);
            execution.setVariable("currentNSSI", nssi);
        }
    }

    public void prepareJobStatusRequest(DelegateExecution execution) {
        execution.setVariable("jobId", text(currentNssi(execution), "jobId"));
    }

    public void handleJobStatus(DelegateExecution execution) {
        try {
            String response = Objects.toString(execution.getVariable("responseDescriptor"), null);
            String status = JsonUtils.getJsonValue(response, "status");
            String description = JsonUtils.getJsonValue(response, "statusDescription");
            String progress = JsonUtils.getJsonValue(response, "progress");
            if (status.equalsIgnoreCase("failed")) {
                execution.setVariable("isNeedUpdateDB", "true");
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, BAD_NSSMF_RESPONSE);
                return;
            }
            if (progress == null || progress.isEmpty()) {
                LOGGER.error("job progress is null or empty!");
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                        "Received a Bad Job progress from NSSMF.");
            }
            Map<String, Object> nssi = currentNssi(execution);
            int oldProgress = ((Number) nssi.get("jobProgress")).intValue();
            int currentProgress = Integer.parseInt(progress);

            execution.setVariable("isNSSIDeAllocated", currentProgress == 100);
            execution.setVariable("isNeedUpdateDB", oldProgress != currentProgress);
            nssi.put("jobProgress", currentProgress);
            nssi.put("status", status);
            nssi.put("statusDescription", description);
            LOGGER.debug("job status result: nsiId = {}, nssiId = {}, oldProgress = {}, progress = {}",
                    nssi.get("nsiServiceInstanceId"), nssi.get("nssiServiceInstanceId"), oldProgress, currentProgress);
        } catch (Exception failure) {
            LOGGER.error("Failed to handle NSSMF job status", failure);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    BAD_NSSMF_RESPONSE + " cause-" + failure.getCause());
        }
    }

    public void prepareUpdateOperationStatus(DelegateExecution execution) {
        Map<String, Object> nssi = currentNssi(execution);
        int currentProgress = ((Number) nssi.get("jobProgress")).intValue();
        Object proportion = nssi.get("proportion");
        int progress = currentProgress == 0 ? 0 : (int) ((long) currentProgress * asInt(proportion) / 100);

        OperationStatus operationStatus = new OperationStatus();
        operationStatus.setServiceId(text(nssi, "e2eServiceInstanceId"));
        operationStatus.setOperationId(text(nssi, "operationId"));
        operationStatus.setOperation("DELETE");
        operationStatus.setResult("processing");
        operationStatus.setProgress(String.valueOf(progress));
        operationStatus.setOperationContent(nssi.get("domainType") + " " + nssi.get("status"));
        requestDBUtil.prepareUpdateOperationStatus(execution, operationStatus);
        LOGGER.debug("update operation, currentProgress = {}, proportion = {}, progress = {}", currentProgress,
                proportion, progress);
    }

    public void delSliceProfileServiceFromAAI(DelegateExecution execution) {
        Map<String, Object> nssi = currentNssi(execution);
        String subscriberId = text(nssi, "globalSubscriberId");
        String serviceType = text(nssi, "serviceType");
        String profileId = text(nssi, "profileId");

        try {
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(subscriberId)
                    .serviceSubscription(serviceType).serviceInstance(profileId));
            if (!getAAIClient().exists(uri)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Service Instance was not found in aai");
            }
            getAAIClient().delete(uri);
        } catch (Exception failure) {
            LOGGER.error("Failed to delete slice profile service from AAI", failure);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "delete slice profile from aai failed! cause-" + failure.getCause());
        }
    }

    public void delSliceProfileFromAAI(DelegateExecution execution) {
        Map<String, Object> nssi = currentNssi(execution);
        String subscriberId = text(nssi, "globalSubscriberId");
        String serviceType = text(nssi, "serviceType");
        String profileInstanceId = text(nssi, "profileId");

        try {
            AAIPluralResourceUri resourceUri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(subscriberId)
                            .serviceSubscription(serviceType).serviceInstance(profileInstanceId).sliceProfiles());
            AAIResultWrapper wrapper = getAAIClient().get(resourceUri, NotFoundException.class);
            Optional<SliceProfiles> profiles = wrapper.asBean(SliceProfiles.class);
            String profileId = null;
            if (profiles.isPresent()) {
                SliceProfile profile = profiles.get().getSliceProfile().get(0);
                profileId = profile == null ? "" : profile.getProfileId();
            }
            if (profileId != null && !profileId.isEmpty()) {
                AAIResourceUri profileUri = AAIUriFactory.createResourceUri(
                        AAIFluentTypeBuilder.business().customer(subscriberId).serviceSubscription(serviceType)
                                .serviceInstance(profileInstanceId).sliceProfile(profileId));
                if (!getAAIClient().exists(profileUri)) {
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                            "Service Instance was not found in aai");
                }
                getAAIClient().delete(profileUri);
            }
        } catch (Exception failure) {
            LOGGER.error("Failed to delete slice profile from AAI", failure);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "delete service profile from aai failed! cause-" + failure.getCause());
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> currentNssi(DelegateExecution execution) {
        return (Map<String, Object>) execution.getVariable("currentNSSI");
    }

    private static String text(Map<String, Object> nssi, String name) {
        return Objects.toString(nssi.get(name), null);
    }

    private static int asInt(Object value) {
        return value instanceof CharSequence ? Integer.parseInt(value.toString().trim()) : ((Number) value).intValue();
    }

    private static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("Could not serialize NSSI request", failure);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateNSSI().preProcessRequest(execution);
        }
    }

    public static final class PrepareDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateNSSI().prepareDecomposeService(execution);
        }
    }

    public static final class ProcessDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateNSSI().processDecomposition(execution);
        }
    }

    public static final class SendRequestToNssmf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateNSSI().sendRequestToNSSMF(execution);
        }
    }

    public static final class PrepareJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateNSSI().prepareJobStatusRequest(execution);
        }
    }

    public static final class HandleJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateNSSI().handleJobStatus(execution);
        }
    }

    public static final class PrepareOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateNSSI().prepareUpdateOperationStatus(execution);
        }
    }

    public static final class DeleteSliceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateNSSI().delSliceProfileFromAAI(execution);
        }
    }

    public static final class DeleteSliceProfileService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateNSSI().delSliceProfileServiceFromAAI(execution);
        }
    }
}
