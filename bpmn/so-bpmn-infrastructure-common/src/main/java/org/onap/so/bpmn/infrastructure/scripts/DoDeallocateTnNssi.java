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

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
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
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.common.scripts.OofUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.client.oof.adapter.beans.payload.OofRequest;
import jakarta.ws.rs.core.Response;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.Map;
import java.util.Objects;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isEmpty;

public class DoDeallocateTnNssi extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoDeallocateTnNssi.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private String prefix = "TNDEALLOC_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private TnNssmfUtils tnNssmfUtils = new TnNssmfUtils();
    private OofUtils oofUtils = new OofUtils(this);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("Start preProcessRequest");

        execution.setVariable("startTime", System.currentTimeMillis());
        String msg = tnNssmfUtils.getExecutionInputParams(execution);
        logger.debug("Deallocate TN NSSI input parameters: " + msg);

        execution.setVariable("prefix", prefix);

        tnNssmfUtils.setSdncCallbackUrl(execution, true);
        logger.debug("SDNC Callback URL: " + execution.getVariable("sdncCallbackUrl"));

        String sliceServiceInstanceId = Objects.toString(execution.getVariable("serviceInstanceID"), null);
        execution.setVariable("sliceServiceInstanceId", sliceServiceInstanceId);

        String sliceServiceInstanceName = Objects.toString(execution.getVariable("servicename"), null);
        execution.setVariable("sliceServiceInstanceName", sliceServiceInstanceName);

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

        String additionalPropJsonStr = Objects.toString(execution.getVariable("sliceParams"), null);
        if (isBlank(additionalPropJsonStr) || isBlank(tnNssmfUtils.setExecVarFromJsonIfExists(execution,
                additionalPropJsonStr, "enableSdnc", "enableSdnc"))) {
            tnNssmfUtils.setEnableSdncConfig(execution);
        }
        if (isBlank(additionalPropJsonStr) || isBlank(
                tnNssmfUtils.setExecVarFromJsonIfExists(execution, additionalPropJsonStr, "enableOof", "enableOof"))) {
            tnNssmfUtils.setEnableOofConfig(execution);
        }

        String nsiId = jsonUtil.getJsonValue(additionalPropJsonStr, "nsiId");
        execution.setVariable("nsiId", nsiId);
        logger.debug("Finish preProcessRequest");
    }

    public void prepareOOFNssiTerminationRequest(DelegateExecution execution) {
        logger.debug("Start prepareOOFTnNssiTerminationRequest");
        String requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
        String messageType = "TN_NSSITermination";
        UrnPropertiesReader.getVariable("mso.adapters.oof.timeout", execution);
        String serviceInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);

        String relatedNsiId = Objects.toString(execution.getVariable("nsiId"), null);

        String oofRequest =
                oofUtils.buildTerminateNxiRequest(requestId, serviceInstanceId, "NSSI", messageType, relatedNsiId);
        execution.setVariable("oofTnNssiPayload", oofRequest);
        logger.debug("Finish prepareOOFTnNssiTerminationRequest");
    }

    public void performOofNSSITerminationCall(DelegateExecution execution) {
        boolean terminateTnNSSI = callOofAdapter(execution, execution.getVariable("oofTnNssiPayload"));
        execution.setVariable("terminateTnNSSI", terminateTnNSSI);
    }

    /**
     * @param execution
     * @param oofRequest - Request payload to be sent to adapter
     * @return
     */
    public boolean callOofAdapter(DelegateExecution execution, Object request) {
        String endpoint = UrnPropertiesReader.getVariable("mso.adapters.oof.endpoint", execution);
        OofRequest payload = new OofRequest();
        payload.setApiPath("/api/oof/terminate/nxi/v1");
        payload.setRequestDetails(request);

        try {
            URL url = new URL(endpoint);
            String requestJson = OBJECT_MAPPER.writeValueAsString(payload);
            HttpClient client = getHttpClientFactory().newJsonClient(url, ONAPComponents.EXTERNAL);
            try (Response response = client.post(requestJson)) {
                int status = response.getStatus();
                logger.debug("OOF sync response code is: {}", status);
                if (status < 200 || status >= 300) {
                    exceptionUtil.buildAndThrowWorkflowException(execution, status,
                            "Received a Bad Sync Response from OOF.");
                }
                Map<String, Object> responseBody = OBJECT_MAPPER.readValue(response.readEntity(String.class),
                        new TypeReference<Map<String, Object>>() {});
                Object decision = responseBody.get("terminateResponse");
                boolean terminate = Boolean.TRUE.equals(decision)
                        || decision instanceof CharSequence && ((CharSequence) decision).length() > 0;
                if (!terminate) {
                    logger.debug("Terminate response is false because {}", responseBody.get("reason"));
                }
                return terminate;
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e.getMessage(), e);
        }
    }

    public void preprocessSdncDeallocateTnNssiRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preprocessSdncDeallocateTnNssiRequest(" + "execution="
                + execution.getId() + ")";
        logger.trace("Entered " + method);

        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceID"), null);

            String sdncRequest = tnNssmfUtils.buildSDNCRequest(execution, serviceInstanceId, "delete");

            execution.setVariable("TNNSSMF_SDNCRequest", sdncRequest);
            logger.debug("Outgoing SDNCRequest is: \n" + sdncRequest);

        } catch (Exception e) {
            logger.debug("Exception Occured Processing preprocessSdncDeallocateTnNssiRequest. Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during  preProcessSDNCActivateRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preprocessSdncDeallocateTnNssiRequest Process");
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        tnNssmfUtils.validateSDNCResponse(execution, response, method);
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

    public void updateAAIOrchStatus(DelegateExecution execution) {
        logger.debug("Start updateAAIOrchStatus");
        String tnNssiId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);
        String orchStatus = Objects.toString(execution.getVariable("orchestrationStatus"), null);

        try {
            ServiceInstance si = new ServiceInstance();
            si.setOrchestrationStatus(orchStatus);
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(tnNssiId));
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

        ResourceOperationStatus roStatus = tnNssmfUtils.buildRoStatus(modelUuid, ssInstanceId, jobId, nsiId,
                "DEALLOCATE", status, progress, statusDescription);

        logger.debug("DoDeallocateTnNssi: roStatus={}", roStatus);
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, roStatus);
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

    public OofUtils getOofUtils() {
        return oofUtils;
    }

    public void setOofUtils(OofUtils oofUtils) {
        this.oofUtils = oofUtils;
    }

    public static final class PrepareUpdateJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateTnNssi().prepareUpdateJobStatus(execution, "FINISHED", "100",
                    "Deallocated TN NSSI successfully");
        }
    }

    public static final class PreprocessSdncDeallocateTnNssiRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateTnNssi().preprocessSdncDeallocateTnNssiRequest(execution);
        }
    }

    public static final class ValidateSDNCResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateTnNssi().validateSDNCResponse(execution,
                    (String) execution.getVariable("TNNSSMF_SDNCAdapterResponse"), "deallocate");
        }
    }

    public static final class DeleteServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateTnNssi().deleteServiceInstance(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateTnNssi().preProcessRequest(execution);
        }
    }

    public static final class PrepareOOFNssiTerminationRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateTnNssi().prepareOOFNssiTerminationRequest(execution);
        }
    }

    public static final class PerformOofNSSITerminationCall implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeallocateTnNssi().performOofNSSITerminationCall(execution);
        }
    }
}
