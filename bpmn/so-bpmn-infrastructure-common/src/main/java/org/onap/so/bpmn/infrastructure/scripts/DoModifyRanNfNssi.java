/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ # Copyright (c) 2020, Wipro Limited.
 * Modifications Copyright (C) 2026 Deutsche Telekom AG. # # Licensed under the Apache License, Version 2.0 (the
 * "License") # you may not use this file except in compliance with the License. # You may obtain a copy of the License
 * at # # http://www.apache.org/licenses/LICENSE-2.0 # # Unless required by applicable law or agreed to in writing,
 * software # distributed under the License is distributed on an "AS IS" BASIS, # WITHOUT WARRANTIES OR CONDITIONS OF
 * ANY KIND, either express or implied. # See the License for the specific language governing permissions and #
 * limitations under the License. ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.infrastructure.scripts;

import static org.apache.commons.lang3.StringUtils.isBlank;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.camunda.bpm.engine.ProcessEngineException;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoModifyRanNfNssi extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(DoModifyRanNfNssi.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private String prefix = "MANNFNSS_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private AnNssmfUtils anNssmfUtils = new AnNssmfUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + "preProcessRequest Start");
        execution.setVariable("prefix", prefix);
        execution.setVariable("startTime", System.currentTimeMillis());
        String msg;
        try {

            logger.debug("input variables : msoRequestId - " + execution.getVariable("msoRequestId")
                    + " globalSubscriberId - " + execution.getVariable("globalSubscriberId") + " serviceInstanceID - "
                    + execution.getVariable("serviceInstanceID") + " subscriptionServiceType - "
                    + execution.getVariable("subscriptionServiceType") + " sliceProfileId - "
                    + execution.getVariable("sliceProfileId") + " snssaiList - " + execution.getVariable("snssaiList")
                    + " modifyAction - " + execution.getVariable("modifyAction"));

            // validate RAN NF slice subnet inputs

            String modifyAction = Objects.toString(execution.getVariable("modifyAction"), null);
            if (isBlank(modifyAction)) {
                msg = "Input modifyAction is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("modifyAction", modifyAction);
                switch (modifyAction) {
                    case "allocate":
                    case "deallocate":
                        execution.setVariable("sliceProfile",
                                Objects.toString(execution.getVariable("additionalProperties"), null));
                        break;
                    case "reconfigure":
                        String resourceConfig = Objects.toString(execution.getVariable("additionalProperties"), null);
                        execution.setVariable("resourceConfig", resourceConfig);
                        break;
                    default:
                        logger.debug("Invalid modify Action");
                        exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                                "Invalid modify Action : " + modifyAction);
                }
            }
            @SuppressWarnings("unchecked")
            List<String> snssaiList = (List<String>) execution.getVariable("snssaiList");
            String sliceProfileId = Objects.toString(execution.getVariable("sliceProfileId"), null);
            if (isBlank(sliceProfileId) || snssaiList.isEmpty()) {
                msg = "Mandatory fields are empty";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("sliceProfileId", sliceProfileId);
                execution.setVariable("snssaiList", snssaiList);
                execution.setVariable("snssai", snssaiList.get(0));
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in DoModifyAccessNssi.preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "preProcessRequest Exit");
    }

    public void createSdnrRequest(DelegateExecution execution) {
        logger.debug(prefix + "createSdnrRequest method start");
        String callbackUrl = UrnPropertiesReader.getVariable("mso.workflow.message.endpoint") + "/AsyncSdnrResponse/"
                + execution.getVariable("msoRequestId");
        String modifyAction = Objects.toString(execution.getVariable("modifyAction"), null);
        String sdnrRequest = buildSdnrAllocateRequest(execution, modifyAction, "instantiateRANSlice", callbackUrl);
        execution.setVariable("createNSSI_sdnrRequest", sdnrRequest);
        execution.setVariable("createNSSI_timeout", "PT10M");
        execution.setVariable("createNSSI_correlator", execution.getVariable("msoRequestId"));
        execution.setVariable("createNSSI_messageType", "AsyncSdnrResponse");
    }

    public void processSdnrResponse(DelegateExecution execution) {
        logger.debug(prefix + "processSdnrResponse method start");
        String sdnrResponse = Objects.toString(execution.getVariable("SDNR_asyncCallbackResponse"), null);
        String status = jsonUtil.getJsonValue(sdnrResponse, "status");
        if (status == null) {
            throw new ProcessEngineException("SDNR callback is missing a status");
        }
        if (status.equalsIgnoreCase("success")) {
            String nfIds = jsonUtil.getJsonValue(sdnrResponse, "nfIds");
            execution.setVariable("ranNfIdsJson", nfIds);
            execution.setVariable("ranNfStatus", status);
        } else {
            String reason = jsonUtil.getJsonValue(sdnrResponse, "reason");
            logger.error("received failed status from SDNR " + reason);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "received failed status from SDNR " + reason);
        }
        logger.debug("response from SDNR " + sdnrResponse);
    }

    private String buildSdnrAllocateRequest(DelegateExecution execution, String action, String rpcName,
            String callbackUrl) {

        String requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
        Instant time = Instant.now();
        Map<String, Object> sliceProfile = new HashMap<>();
        JsonObject response = new JsonObject();
        JsonObject body = new JsonObject();
        JsonObject input = new JsonObject();
        JsonObject commonHeader = new JsonObject();
        JsonObject payload = new JsonObject();
        JsonObject payloadInput = new JsonObject();
        if (action.equals("allocate")) {
            sliceProfile = parseProfile(Objects.toString(execution.getVariable("sliceProfile"), null));
            sliceProfile.put("sliceProfileId", execution.getVariable("sliceProfileId"));
            sliceProfile.put("maxNumberofConns", sliceProfile.get("maxNumberofPDUSession"));
            sliceProfile.put("uLThptPerSlice", sliceProfile.get("expDataRateUL"));
            sliceProfile.put("dLThptPerSlice", sliceProfile.get("expDataRateDL"));
            action = "modify-" + action;
            payloadInput.add("additionalproperties", new JsonObject());
        } else if (action.equals("deallocate")) {
            action = "modify-" + action;
            sliceProfile.put("sliceProfileId", execution.getVariable("sliceProfileId"));
            sliceProfile.put("sNSSAI", execution.getVariable("snssai"));
            payloadInput.add("additionalproperties", new JsonObject());
        } else if (action.equals("reconfigure")) {
            sliceProfile.put("sliceProfileId", execution.getVariable("sliceProfileId"));
            sliceProfile.put("sNSSAI", execution.getVariable("snssai"));
            JsonObject resourceConfig = new JsonObject();
            resourceConfig.add("resourceConfig", JsonParser
                    .parseString(Objects.toString(execution.getVariable("resourceConfig"), null)).getAsJsonObject());
            payloadInput.add("additionalproperties", resourceConfig);
        }
        commonHeader.addProperty("timestamp", time.toString());
        commonHeader.addProperty("api-ver", "1.0");
        commonHeader.addProperty("request-id", requestId);
        commonHeader.addProperty("sub-request-id", "1");
        commonHeader.add("flags", new JsonObject());
        Gson jsonConverter = new Gson();
        payloadInput.add("sliceProfile", jsonConverter.toJsonTree(sliceProfile));
        payloadInput.addProperty("RANNFNSSIId", Objects.toString(execution.getVariable("serviceInstanceID"), null));
        payloadInput.addProperty("callbackURL", callbackUrl);
        payloadInput.addProperty("globalSubscriberId",
                Objects.toString(execution.getVariable("globalSubscriberId"), null));
        payloadInput.addProperty("subscriptionServiceType",
                Objects.toString(execution.getVariable("subscriptionServiceType"), null));
        payload.add("input", payloadInput);
        input.add("common-header", commonHeader);
        input.addProperty("action", action);
        input.addProperty("payload", payload.toString());
        body.add("input", input);
        response.add("body", body);
        response.addProperty("version", "1.0");
        response.addProperty("rpc-name", rpcName);
        response.addProperty("correlation-id", requestId + "-1");
        response.addProperty("type", "request");
        return response.toString();
    }

    private static Map<String, Object> parseProfile(String profile) {
        try {
            return MAPPER.readValue(profile, new TypeReference<Map<String, Object>>() {});
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e.getMessage(), e);
        }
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

    public AnNssmfUtils getAnNssmfUtils() {
        return anNssmfUtils;
    }

    public void setAnNssmfUtils(AnNssmfUtils anNssmfUtils) {
        this.anNssmfUtils = anNssmfUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyRanNfNssi().preProcessRequest(execution);
        }
    }

    public static final class CreateSdnrRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyRanNfNssi().createSdnrRequest(execution);
        }
    }

    public static final class ProcessSdnrResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoModifyRanNfNssi().processSdnrResponse(execution);
        }
    }
}
