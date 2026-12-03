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
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.onap.so.bpmn.common.scripts.OofUtils;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.ServiceProxy;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;
import static org.apache.commons.lang3.StringUtils.isBlank;

public class TnAllocateNssi extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(TnAllocateNssi.class);
    private static final ObjectMapper mapper = new ObjectMapper();
    private String prefix = "TNALLOC_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private OofUtils oofUtils = new OofUtils(this);
    private TnNssmfUtils tnNssmfUtils = new TnNssmfUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("Start preProcessRequest");
        execution.setVariable("prefix", prefix);
        String msg = "";

        try {
            execution.setVariable("startTime", System.currentTimeMillis());

            msg = tnNssmfUtils.getExecutionInputParams(execution);
            logger.debug("Allocate TN NSSI input parameters: " + msg);

            tnNssmfUtils.setSdncCallbackUrl(execution, true);
            logger.debug("SDNC Callback URL: " + execution.getVariable("sdncCallbackUrl"));

            String additionalPropJsonStr = Objects.toString(execution.getVariable("sliceParams"), null);

            String tnNssiId = jsonUtil.getJsonValue(additionalPropJsonStr, "serviceInstanceID");
            if (isBlank(tnNssiId)) {
                tnNssiId = UUID.randomUUID().toString();
            }

            String operationId = UUID.randomUUID().toString();
            execution.setVariable("operationId", operationId);

            logger.debug("Generate new TN NSSI ID:" + tnNssiId);
            tnNssiId = UriUtils.encode(tnNssiId, "UTF-8");
            execution.setVariable("sliceServiceInstanceId", tnNssiId);

            String sliceServiceInstanceName = Objects.toString(execution.getVariable("servicename"), null);
            execution.setVariable("sliceServiceInstanceName", sliceServiceInstanceName);

            String sst = Objects.toString(execution.getVariable("sst"), null);
            execution.setVariable("sst", sst);

            // additional properties
            String sliceProfile = jsonUtil.getJsonValue(additionalPropJsonStr, "sliceProfile");
            if (isBlank(sliceProfile)) {
                msg = "Input sliceProfile is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("sliceProfile", sliceProfile);
            }

            String transportSliceNetworks = jsonUtil.getJsonValue(additionalPropJsonStr, "transportSliceNetworks");
            if (isBlank(transportSliceNetworks)) {
                msg = "Input transportSliceNetworks is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("transportSliceNetworks", transportSliceNetworks);
            }
            logger.debug("transportSliceNetworks: " + transportSliceNetworks);

            String nsiInfoStr = jsonUtil.getJsonValue(additionalPropJsonStr, "nsiInfo");
            if (isBlank(nsiInfoStr)) {
                msg = "Input nsiInfo is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("nsiInfo", nsiInfoStr);
            }

            if (isBlank(tnNssmfUtils.setExecVarFromJsonIfExists(execution, additionalPropJsonStr, "enableSdnc",
                    "enableSdnc"))) {
                tnNssmfUtils.setEnableSdncConfig(execution);
            }

            if (isBlank(additionalPropJsonStr) || isBlank(tnNssmfUtils.setExecVarFromJsonIfExists(execution,
                    additionalPropJsonStr, "enableOof", "enableOof"))) {
                tnNssmfUtils.setEnableOofConfig(execution);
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


    public void prepareDecomposeService(DelegateExecution execution) {
        logger.debug("Start prepareDecomposeService");
        String msg = "";
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        if (isBlank(modelUuid)) {
            msg = "Input modelUuid is null";
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        }

        String modelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
        if (isBlank(modelInvariantUuid)) {
            msg = "Input modelInvariantUuid is null";
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        }

        String serviceModelInfo = "{\n" + "            \"modelInvariantUuid\":\"" + modelInvariantUuid + "\",\n"
                + "            \"modelUuid\":\"" + modelUuid + "\",\n" + "            \"modelVersion\":\"\"\n"
                + "             }";
        execution.setVariable("serviceModelInfo", serviceModelInfo);

        logger.debug("Finish prepareDecomposeService");
    }

    public void processDecomposition(DelegateExecution execution) {
        logger.debug("Start processDecomposition");

        ServiceDecomposition tnNsstServiceDecomposition =
                (ServiceDecomposition) execution.getVariable("tnNsstServiceDecomposition");
        logger.debug("tnNsstServiceDecomposition : " + tnNsstServiceDecomposition.toString());
        // TN NSST decomposition
        String tnModelVersion = tnNsstServiceDecomposition.getModelInfo().getModelVersion();
        String tnModelName = tnNsstServiceDecomposition.getModelInfo().getModelName();

        List<ServiceProxy> serviceProxyList = tnNsstServiceDecomposition.getServiceProxy();
        List<String> nsstInfoList = new ArrayList<>();
        for (ServiceProxy serviceProxy : serviceProxyList) {
            String nsstModelUuid = serviceProxy.getModelInfo().getModelUuid();
            String nsstModelInvariantUuid = serviceProxy.getModelInfo().getModelInvariantUuid();
            String name = serviceProxy.getModelInfo().getModelName();
            String nsstServiceModelInfo = "{\n" + "            \"UUID\":\"" + nsstModelUuid + "\",\n"
                    + "            \"invariantUUID\":\"" + nsstModelInvariantUuid + "\",\n" + "            \"name\":\""
                    + name + "\"\n" + "             }";
            nsstInfoList.add(nsstServiceModelInfo);
        }
        int currentIndex = 0;
        int maxIndex = nsstInfoList.size();
        if (maxIndex < 1) {
            String msg = "Exception in TN NSST processDecomposition. There is no NSST associated with TN NSST ";
            logger.info(msg);
            // exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg)
        } else {
            execution.setVariable("tnNsstInfoList", nsstInfoList);
            execution.setVariable("tnModelVersion", tnModelVersion);
            execution.setVariable("tnModelName", tnModelName);
            execution.setVariable("currentIndex", currentIndex);
            execution.setVariable("maxIndex", maxIndex);
        }

        execution.setVariable("tnNfSliceProfile", execution.getVariable("sliceProfile"));
        execution.setVariable("tnModelName", tnModelName);
        logger.debug("End processDecomposition");
    }

    public void prepareOofSelection(DelegateExecution execution) throws IOException {
        logger.debug("Start prepareOofSelection");

        String urlString = UrnPropertiesReader.getVariable("mso.oof.endpoint", execution);
        logger.debug("get NSSI option OOF Url: " + urlString);
        // build oof request body

        String requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
        String messageType = "NSSISelectionResponse";
        Map<String, Object> profileInfo =
                mapper.readValue(Objects.toString(execution.getVariable("tnNfSliceProfile"), null),
                        new TypeReference<Map<String, Object>>() {});
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        String modelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
        String modelName = Objects.toString(execution.getVariable("tnModelName"), null);
        String timeout = UrnPropertiesReader.getVariable("mso.adapters.oof.timeout", execution);

        execution.setVariable("nssiSelection_Url", "/api/oof/selection/nssi/v1");
        execution.setVariable("nssiSelection_messageType", messageType);
        execution.setVariable("nssiSelection_correlator", requestId);
        execution.setVariable("nssiSelection_timeout", timeout);
        String oofRequest = oofUtils.buildSelectNSSIRequest(requestId, messageType, modelUuid, modelInvariantUuid,
                modelName, profileInfo);
        execution.setVariable("nssiSelection_oofRequest", oofRequest);

        logger.debug("Finish prepareOofSelection");
    }

    public void processOofSelection(DelegateExecution execution) {
        logger.debug(prefix + "processOofSelection method start");
        String oofResponse = Objects.toString(execution.getVariable("nssiSelection_asyncCallbackResponse"), null);
        String requestStatus = jsonUtil.getJsonValue(oofResponse, "requestStatus");
        if ("completed".equals(requestStatus)) {
            String solutions = jsonUtil.getJsonValue(oofResponse, "solutions");
            JsonArray solution = JsonParser.parseString(solutions).getAsJsonArray();
            if (solution.size() >= 1) {
                JsonObject sol = solution.get(0).getAsJsonObject();
                String tnNfNssiId = sol.get("NSSIId").getAsString();
                String invariantUuid = sol.get("invariantUUID").getAsString();
                String uuid = sol.get("UUID").getAsString();
                String nssiName = sol.get("NSSIName").getAsString();
                execution.setVariable("TnServiceInstanceId", tnNfNssiId);
                execution.setVariable("TNNFInvariantUUID", invariantUuid);
                execution.setVariable("TNNFUUID", uuid);
                execution.setVariable("servicename", nssiName);
                logger.debug("TnServiceInstanceId from OOF " + tnNfNssiId);
                execution.setVariable("isOofTnNssiSelected", true);
            } else {
                logger.debug("No solutions returned from OOF .. Create new TN NF NSSI");
                execution.setVariable("isOofTnNssiSelected", false);
            }
        } else {
            String statusMessage = jsonUtil.getJsonValue(oofResponse, "statusMessage");
            logger.error("received failed status from oof " + statusMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Received a failed Async Response from OOF : " + statusMessage);
        }

        logger.debug(prefix + "processOofSelection method finished");
    }

    public void prepareModifyTnNssiInputs(DelegateExecution execution) {
        logger.debug(prefix + "prepareModifyTnNssiInputs method start");
        String additionalPropJsonStr = Objects.toString(execution.getVariable("sliceParams"), null);
        String sliceProfile = Objects.toString(execution.getVariable("sliceProfile"), null);
        String snssaiList = jsonUtil.getJsonValue(sliceProfile, "snssaiList");
        String sliceProfileId = jsonUtil.getJsonValue(sliceProfile, "sliceProfileId");
        String nsiInfo = jsonUtil.getJsonValue(additionalPropJsonStr, "nsiInfo");
        String scriptName = jsonUtil.getJsonValue(additionalPropJsonStr, "scriptName");
        String modelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        String serviceInstanceID = Objects.toString(execution.getVariable("TnServiceInstanceId"), null);
        String servicename = Objects.toString(execution.getVariable("servicename"), null);
        String transportSliceNetworks = jsonUtil.getJsonValue(additionalPropJsonStr, "transportSliceNetworks");

        JsonObject modifySliceParams = new JsonObject();
        modifySliceParams.addProperty("nsiInfo", nsiInfo);
        modifySliceParams.addProperty("serviceInstanceID", serviceInstanceID);
        modifySliceParams.addProperty("servicename", servicename);
        modifySliceParams.addProperty("sliceProfile", sliceProfile);
        modifySliceParams.addProperty("sliceProfileId", sliceProfileId);
        modifySliceParams.addProperty("modelInvariantUuid", modelInvariantUuid);
        modifySliceParams.addProperty("modelUuid", modelUuid);
        modifySliceParams.addProperty("scriptName", scriptName);
        modifySliceParams.addProperty("snssaiList", snssaiList);
        modifySliceParams.addProperty("transportSliceNetworks", transportSliceNetworks);

        execution.setVariable("modifySliceParams", modifySliceParams.toString());

        logger.debug(prefix + "prepareModifyTnNssiInputs method finished");
    }

    public void createModifyNssiQueryJobStatus(DelegateExecution execution) throws IOException {
        logger.debug(prefix + "createModifyNssiQueryJobStatus method start");
        JsonObject esrInfo = new JsonObject();
        esrInfo.addProperty("networkType", "tn");
        esrInfo.addProperty("vendor", "ONAP_internal");

        execution.setVariable("esrInfo", esrInfo.toString());

        JsonObject serviceInfo = new JsonObject();
        serviceInfo.addProperty("nssiId", Objects.toString(execution.getVariable("TnServiceInstanceId"), null));
        serviceInfo.addProperty("nsiId", Objects.toString(execution.getVariable("nsiId"), null));
        serviceInfo.addProperty("nssiName", Objects.toString(execution.getVariable("servicename"), null));
        serviceInfo.addProperty("sST", Objects.toString(execution.getVariable("sst"), null));
        serviceInfo.addProperty("PLMNIdList", mapper.writeValueAsString(execution.getVariable("pLMNIdList")));
        serviceInfo.addProperty("globalSubscriberId",
                Objects.toString(execution.getVariable("globalSubscriberId"), null));
        serviceInfo.addProperty("subscriptionServiceType",
                Objects.toString(execution.getVariable("subscriptionServiceType"), null));
        serviceInfo.addProperty("serviceInvariantUuid",
                Objects.toString(execution.getVariable("modelInvariantUuid"), null));
        serviceInfo.addProperty("serviceUuid", Objects.toString(execution.getVariable("modelUuid"), null));
        execution.setVariable("serviceInfo", serviceInfo.toString());
        execution.setVariable("responseId", "");
    }

    public void processModifyJobStatusRsp(DelegateExecution execution) {
        logger.debug(prefix + "processJobStatusRsp method start");
        String jobResponse = Objects.toString(execution.getVariable("jobResponse"), null);
        logger.debug("Job status response " + jobResponse);
        String status = jsonUtil.getJsonValue(jobResponse, "status");
        String nssi = jsonUtil.getJsonValue(jobResponse, "nssiId");
        if ("finished".equalsIgnoreCase(status)) {
            logger.debug("Job successfully completed ... proceeding with flow for nssi : " + nssi);
        } else {
            String statusDescription = jsonUtil.getJsonValue(jobResponse, "statusDescription");
            logger.error("received failed status from job status query for nssi : " + nssi
                    + " with status description : " + statusDescription);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "received failed status from job status query for nssi : " + nssi + " with status description : "
                            + statusDescription);
        }
    }

    public void updateAAIOrchStatus(DelegateExecution execution) {
        logger.debug("Start updateAAIOrchStatus");
        String sliceServiceInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);
        String orchStatus = Objects.toString(execution.getVariable("orchestrationStatus"), null);

        try {
            ServiceInstance si = new ServiceInstance();
            si.setOrchestrationStatus(orchStatus);
            AAIResourcesClient client = new AAIResourcesClient();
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
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        String ssInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String nsiId = Objects.toString(execution.getVariable("nsiId"), null);

        ResourceOperationStatus roStatus = new ResourceOperationStatus();
        roStatus.setServiceId(nsiId);
        roStatus.setOperationId(jobId);
        roStatus.setResourceTemplateUUID(modelUuid);
        roStatus.setResourceInstanceID(ssInstanceId);
        roStatus.setOperType("ALLOCATE");
        roStatus.setProgress(progress);
        roStatus.setStatus(status);
        roStatus.setStatusDescription(statusDescription);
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

    public TnNssmfUtils getTnNssmfUtils() {
        return tnNssmfUtils;
    }

    public void setTnNssmfUtils(TnNssmfUtils tnNssmfUtils) {
        this.tnNssmfUtils = tnNssmfUtils;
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

    public OofUtils getOofUtils() {
        return oofUtils;
    }

    public void setOofUtils(OofUtils oofUtils) {
        this.oofUtils = oofUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new TnAllocateNssi().preProcessRequest(execution);
        }
    }

    public static final class ProcessOofSelection implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new TnAllocateNssi().processOofSelection(execution);
        }
    }

    public static final class ProcessDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new TnAllocateNssi().processDecomposition(execution);
        }
    }

    public static final class PrepareStartedJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new TnAllocateNssi().prepareUpdateJobStatus(execution, "INPROGRESS", "10", "Allocate TN NSSI started");
        }
    }

    public static final class PrepareFinishedJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new TnAllocateNssi().prepareUpdateJobStatus(execution, "FINISHED", "100", "Allocated TN NSSI successfully");
        }
    }

    public static final class PrepareDecomposeService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new TnAllocateNssi().prepareDecomposeService(execution);
        }
    }

    public static final class PrepareOofSelection implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new TnAllocateNssi().prepareOofSelection(execution);
        }
    }

    public static final class UpdateAAIOrchStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("orchestrationStatus", "deactivated");
            new TnAllocateNssi().updateAAIOrchStatus(execution);
        }
    }

    public static final class PrepareModifyTnNssiInputs implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new TnAllocateNssi().prepareModifyTnNssiInputs(execution);
        }
    }

    public static final class CreateModifyNssiQueryJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new TnAllocateNssi().createModifyNssiQueryJobStatus(execution);
        }
    }

    public static final class ProcessModifyJobStatusRsp implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new TnAllocateNssi().processModifyJobStatusRsp(execution);
        }
    }
}
