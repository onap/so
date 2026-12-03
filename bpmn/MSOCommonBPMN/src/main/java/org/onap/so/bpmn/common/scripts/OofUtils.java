/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2018 Intel Corp. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

package org.onap.so.bpmn.common.scripts;

import static org.onap.so.bpmn.common.scripts.GenericUtils.isBlank;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import groovy.lang.MissingPropertyException;
import jakarta.ws.rs.core.UriBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.codehaus.groovy.runtime.typehandling.DefaultTypeTransformation;
import org.onap.so.beans.nsmf.oof.NsiReqBody;
import org.onap.so.beans.nsmf.oof.NssiReqBody;
import org.onap.so.beans.nsmf.oof.RequestInfo;
import org.onap.so.beans.nsmf.oof.SubnetCapability;
import org.onap.so.beans.nsmf.oof.TemplateInfo;
import org.onap.so.bpmn.common.util.OofInfraUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.domain.AllottedResource;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.Subscriber;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.catalog.beans.CloudSite;
import org.onap.so.db.catalog.beans.HomingInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class OofUtils {

    private static final Logger logger = LoggerFactory.getLogger(OofUtils.class);
    private static final ObjectMapper mapper = new ObjectMapper();
    private static final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private OofInfraUtils oofInfraUtils = new OofInfraUtils();
    private final AbstractServiceTaskProcessor utils;

    public OofUtils() {
        this(null);
    }

    public OofUtils(AbstractServiceTaskProcessor taskProcessor) {
        this.utils = taskProcessor;
    }

    public String buildRequest(DelegateExecution execution, String requestId, ServiceDecomposition decomposition,
            Map<?, ?> customerLocation) {
        return buildRequest(execution, requestId, decomposition, null, customerLocation);
    }

    public String buildRequest(DelegateExecution execution, String requestId, ServiceDecomposition decomposition,
            Subscriber subscriber, Map<?, ?> customerLocation) {
        return buildRequest(execution, requestId, decomposition, subscriber, customerLocation, null);
    }

    public String buildRequest(DelegateExecution execution, String requestId, ServiceDecomposition decomposition,
            Subscriber subscriber, Map<?, ?> customerLocation, ArrayList<?> existingCandidates) {
        return buildRequest(execution, requestId, decomposition, subscriber, customerLocation, existingCandidates,
                null);
    }

    public String buildRequest(DelegateExecution execution, String requestId, ServiceDecomposition decomposition,
            Subscriber subscriber, Map<?, ?> customerLocation, ArrayList<?> existingCandidates,
            ArrayList<?> excludedCandidates) {
        return buildRequest(execution, requestId, decomposition, subscriber, customerLocation, existingCandidates,
                excludedCandidates, null);
    }

    public String buildRequest(DelegateExecution execution, String requestId, ServiceDecomposition decomposition,
            Subscriber subscriber, Map<?, ?> customerLocation, ArrayList<?> existingCandidates,
            ArrayList<?> excludedCandidates, ArrayList<?> requiredCandidates) {
        logger.debug("Started Building OOF Request");
        String callbackEndpoint = UrnPropertiesReader.getVariable("mso.oof.callbackEndpoint", execution);
        logger.debug("mso.oof.callbackEndpoint is: {}", callbackEndpoint);
        try {
            // Callers can supply a processor with a callback factory outside the base processor API.
            Object callbackUrl = InvokerHelper.invokeMethod(utils, "createHomingCallbackURL",
                    new Object[] {callbackEndpoint, "oofResponse", requestId});
            logger.debug("callbackUrl is: {}", callbackUrl);
            logger.debug("transactionId is: {}", requestId);

            Object serviceInstanceId = execution.getVariable("serviceInstanceId");
            logger.debug("serviceInstanceId is: {}", serviceInstanceId);
            Object serviceName = execution.getVariable("subscriptionServiceType");
            logger.debug("serviceName is: {}", serviceName);
            if (serviceInstanceId == null || "null".equals(serviceInstanceId)) {
                logger.debug("Unable to obtain Service Instance Id");
                exceptionUtil.buildAndThrowWorkflowException(execution, 400, "Internal Error - Unable to "
                        + "obtain Service Instance Id, execution.getVariable(\"serviceInstanceId\") is null");
            }
            if (serviceName == null || "null".equals(serviceName)) {
                logger.debug("Unable to obtain Service Name");
                exceptionUtil.buildAndThrowWorkflowException(execution, 400, "Internal Error - Unable to "
                        + "obtain Service Name, execution.getVariable(\"subscriptionServiceType\") is null");
            }

            ModelInfo model = decomposition.getModelInfo();
            logger.debug("ModelInfo: {}", model.toString());
            String requestType = "create";
            for (Resource resource : decomposition.getServiceResources()) {
                if (resource.getCurrentHomingSolution() != null) {
                    requestType = "speed changed";
                }
            }

            StringBuilder placementDemands = new StringBuilder();
            List<AllottedResource> allottedResources = decomposition.getAllottedResources();
            if (allottedResources == null || allottedResources.isEmpty()) {
                logger.debug("Allotted Resources List is empty - will try to get service VNFs instead.");
            } else {
                for (AllottedResource resource : allottedResources) {
                    logger.debug("Allotted Resource: {}", resource);
                    Object tenantId = execution.getVariable("tenantId");
                    String candidates = createCandidateJson(existingCandidates, excludedCandidates, requiredCandidates);
                    placementDemands.append(placementDemand(resource, tenantId, candidates));
                }
            }

            List<VnfResource> vnfResources = decomposition.getVnfResources();
            if (vnfResources == null || vnfResources.isEmpty()) {
                logger.debug("VNF Resources List is empty");
            } else {
                for (VnfResource resource : vnfResources) {
                    logger.debug("VNF Resource: {}", resource);
                    placementDemands.append(placementDemand(resource, execution.getVariable("tenantId"), ""));
                }
                placementDemands.setLength(placementDemands.length() - 1);
            }

            String request = formatHomingRequest(requestId, callbackUrl, requestType, customerLocation, subscriber,
                    placementDemands, serviceInstanceId, serviceName, model);
            logger.debug("Completed Building OOF Request");
            return request;
        } catch (Exception ex) {
            logger.debug("buildRequest Exception: " + ex);
            return null;
        }
    }

    private static String placementDemand(Resource resource, Object tenantId, String requiredCandidatesJson) {
        String toscaNodeType = resource.getToscaNodeType();
        String resourceModuleName = toscaNodeType.substring(toscaNodeType.lastIndexOf('.') + 1);
        ModelInfo model = resource.getModelInfo();
        return ("      {\n" + "      \"resourceModuleName\": \"%s\",\n" + "      \"serviceResourceId\": \"%s\",\n"
                + "      \"tenantId\": \"%s\",\n" + "      \"resourceModelInfo\": {\n"
                + "        \"modelInvariantId\": \"%s\",\n" + "        \"modelVersionId\": \"%s\",\n"
                + "        \"modelName\": \"%s\",\n" + "        \"modelType\": \"%s\",\n"
                + "        \"modelVersion\": \"%s\",\n" + "        \"modelCustomizationName\": \"\"\n" + "        }%s\n"
                + "      },").formatted(resourceModuleName, resource.getResourceId(), tenantId,
                        model.getModelInvariantUuid(), model.getModelUuid(), model.getModelName(), model.getModelType(),
                        model.getModelVersion(), requiredCandidatesJson);
    }

    private static String formatHomingRequest(String requestId, Object callbackUrl, String requestType,
            Map<?, ?> customerLocation, Subscriber subscriber, StringBuilder placementDemands, Object serviceInstanceId,
            Object serviceName, ModelInfo model) {
        String subscriberId = subscriber == null ? "" : subscriber.getGlobalId();
        String subscriberName = subscriber == null ? "" : subscriber.getName();
        String commonSiteId = subscriber == null ? "" : subscriber.getCommonSiteId();
        return ("{\n" + "  \"requestInfo\": {\n" + "    \"transactionId\": \"%s\",\n" + "    \"requestId\": \"%s\",\n"
                + "    \"callbackUrl\": \"%s\",\n" + "    \"sourceId\": \"so\",\n" + "    \"requestType\": \"%s\","
                + "    \"numSolutions\": 1,\n" + "    \"optimizers\": [\"placement\"],\n" + "    \"timeout\": 600\n"
                + "    },\n" + "  \"placementInfo\": {\n" + "    \"requestParameters\": {\n"
                + "      \"customerLatitude\": \"%s\",\n" + "      \"customerLongitude\": \"%s\",\n"
                + "      \"customerName\": \"%s\"\n" + "    }," + "    \"subscriberInfo\": { \n"
                + "      \"globalSubscriberId\": \"%s\",\n" + "      \"subscriberName\": \"%s\",\n"
                + "      \"subscriberCommonSiteId\": \"%s\"\n" + "    },\n" + "    \"placementDemands\": [\n"
                + "      %s\n" + "      ]\n" + "    },\n" + "  \"serviceInfo\": {\n"
                + "    \"serviceInstanceId\": \"%s\",\n" + "    \"serviceName\": \"%s\",\n" + "    \"modelInfo\": {\n"
                + "      \"modelType\": \"%s\",\n" + "      \"modelInvariantId\": \"%s\",\n"
                + "      \"modelVersionId\": \"%s\",\n" + "      \"modelName\": \"%s\",\n"
                + "      \"modelVersion\": \"%s\",\n" + "      \"modelCustomizationName\": \"\"\n" + "    }\n" + "  }\n"
                + "}").formatted(requestId, requestId, callbackUrl, requestType,
                        customerLocation.get("customerLatitude"), customerLocation.get("customerLongitude"),
                        customerLocation.get("customerName"), subscriberId, subscriberName, commonSiteId,
                        placementDemands, serviceInstanceId, serviceName, model.getModelType(),
                        model.getModelInvariantUuid(), model.getModelUuid(), model.getModelName(),
                        model.getModelVersion());
    }

    public Void validateCallbackResponse(DelegateExecution execution, String response) {
        if (isBlank(response)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000, "OOF Async Callback Response is Empty");
        } else if (JsonUtils.jsonElementExist(response, "solutions.placementSolutions")) {
            String placements = jsonUtil.getJsonValue(response, "solutions.placementSolutions");
            if (isBlank(placements) || placements.equalsIgnoreCase("[]")) {
                String statusMessage = jsonUtil.getJsonValue(response, "statusMessage");
                if (isBlank(statusMessage)) {
                    statusMessage = "OOF Async Callback Response does not contain placement solution.";
                }
                logger.debug("Error Occurred in Homing: {}", statusMessage);
                exceptionUtil.buildAndThrowWorkflowException(execution, 400, statusMessage);
            }
        } else if (response.contains("error") || response.contains("Error")) {
            String errorMessage = requestErrorMessage(response);
            logger.debug("Error Occurred in Homing: {}", errorMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 400, errorMessage);
        } else {
            logger.debug("Error Occurred in Homing: Received an Unknown Async Callback Response from OOF.");
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Received an Unknown Async Callback Response from OOF.");
        }
        return null;
    }

    private String requestErrorMessage(String response) {
        if (response.contains("policyException")) {
            return "OOF Async Callback Response contains a Request Error Policy Exception: "
                    + jsonUtil.getJsonValue(response, "requestError.policyException.text");
        }
        if (response.contains("Unable to find any candidate for demand")) {
            return "OOF Async Callback Response contains error: Unable to find any candidate for "
                    + "demand *** Response: " + response;
        }
        if (response.contains("serviceException")) {
            return "OOF Async Callback Response contains a Request Error Service Exception: "
                    + jsonUtil.getJsonValue(response, "requestError.serviceException.text");
        }
        return "OOF Async Callback Response contains a Request Error. Unable to determine the Request Error Exception.";
    }

    public String createCandidateJson() {
        return createCandidateJson(null, null, null);
    }

    public String createCandidateJson(ArrayList<?> existingCandidates) {
        return createCandidateJson(existingCandidates, null, null);
    }

    public String createCandidateJson(ArrayList<?> existingCandidates, ArrayList<?> excludedCandidates) {
        return createCandidateJson(existingCandidates, excludedCandidates, null);
    }

    public String createCandidateJson(ArrayList<?> existingCandidates, ArrayList<?> excludedCandidates,
            ArrayList<?> requiredCandidates) {
        if (existingCandidates != null || excludedCandidates != null || requiredCandidates != null) {
            // The original method attempted to assign an undeclared builder property for every non-null list.
            throw new MissingPropertyException("sb", OofUtils.class);
        }
        return "";
    }

    public Void createCloudSite(CloudSite cloudSite, DelegateExecution execution) {
        oofInfraUtils.createCloudSite(cloudSite, execution);
        return null;
    }

    public Void createHomingInstance(HomingInstance homingInstance, DelegateExecution execution) {
        oofInfraUtils.createHomingInstance(homingInstance, execution);
        return null;
    }

    public String getMsbHost(DelegateExecution execution) {
        String msbHost = UrnPropertiesReader.getVariable("mso.msb.host", execution, "msb-iag.onap");
        int msbPort = Integer.parseInt(UrnPropertiesReader.getVariable("mso.msb.port", execution, "80").trim());
        return UriBuilder.fromPath("").host(msbHost).port(msbPort).scheme("http").build().toString();
    }

    public String buildSelectNSTRequest(String requestId, String messageType, Map<String, Object> profileInfo) {
        String request = formatSliceRequestInfo(requestId, sliceCallbackUrl(requestId, messageType));
        return "{\n" + request + " \"serviceProfile\":" + profileJson(profileInfo) + "\n}\n";
    }

    public String buildSelectNSSTRequest(String requestId, String messageType, Map<String, Object> profileInfo) {
        String request = formatSliceRequestInfo(requestId, sliceCallbackUrl(requestId, messageType));
        return "{\n" + request + " \"SliceProfile\":" + profileJson(profileInfo) + "\n}\n";
    }

    public String buildSelectNSIRequest(String requestId, String nstInfo, String messageType,
            Map<String, Object> profileInfo) {
        String request = formatSliceRequestInfo(requestId, sliceCallbackUrl(requestId, messageType));
        return "{\n" + request + "  \"serviceInfo\": {\n" + "    \"serviceInstanceId\": \"\",\n"
                + "    \"serviceName\": \"\"\n" + "    },\n" + "  \"NSTInfoList\": [\n" + nstInfo + "\n  ],\n"
                + "\n \"serviceProfile\": \n" + profileJson(profileInfo) + "\n  }\n";
    }

    private static String formatSliceRequestInfo(String requestId, String callbackUrl) {
        return ("  \"requestInfo\": {\n" + "    \"transactionId\": \"%s\",\n" + "    \"requestId\": \"%s\",\n"
                + "    \"sourceId\": \"so\",\n" + "    \"timeout\": 600,\n" + "    \"callbackUrl\": \"%s\"\n"
                + "    },\n").formatted(requestId, requestId, callbackUrl);
    }

    public String buildSelectNSSIRequest(String requestId, String messageType, String uuid, String invariantUuid,
            String name, Map<String, Object> profileInfo) {
        JsonObject requestInfo = compactRequestInfo(requestId, sliceCallbackUrl(requestId, messageType));
        requestInfo.addProperty("numSolutions", 1);

        JsonObject nsstInfo = new JsonObject();
        nsstInfo.addProperty("UUID", uuid);
        nsstInfo.addProperty("invariantUUID", invariantUuid);
        nsstInfo.addProperty("name", name);

        JsonObject json = new JsonObject();
        json.add("requestInfo", requestInfo);
        json.add("NSSTInfo", nsstInfo);
        json.add("sliceProfile", (JsonObject) DefaultTypeTransformation
                .castToType(JsonParser.parseString(profileJson(profileInfo)), JsonObject.class));
        return json.toString();
    }

    public String buildTerminateNxiRequest(String requestId, String nxiId, String nxiType, String messageType,
            String serviceInstanceId) {
        JsonObject requestInfo = compactRequestInfo(requestId, sliceCallbackUrl(requestId, messageType));
        JsonObject additionalArgs = new JsonObject();
        additionalArgs.addProperty("serviceInstanceId", serviceInstanceId);
        requestInfo.add("addtnlArgs", additionalArgs);

        JsonObject json = new JsonObject();
        json.addProperty("type", nxiType);
        json.addProperty("NxIId", nxiId);
        json.add("requestInfo", requestInfo);
        return json.toString();
    }

    private static JsonObject compactRequestInfo(String requestId, String callbackUrl) {
        JsonObject requestInfo = new JsonObject();
        requestInfo.addProperty("transactionId", requestId);
        requestInfo.addProperty("requestId", requestId);
        requestInfo.addProperty("callbackUrl", callbackUrl);
        requestInfo.addProperty("sourceId", "SO");
        requestInfo.addProperty("timeout", 600);
        return requestInfo;
    }

    public String buildSelectNSIRequest(String requestId, TemplateInfo nstInfo, List<TemplateInfo> nsstInfo,
            String messageType, Map<String, Object> serviceProfile, List<SubnetCapability> subnetCapabilities,
            Integer timeOut, boolean preferReuse) {
        NsiReqBody nsiReqBody = new NsiReqBody();
        nsiReqBody.setRequestInfo(sliceRequestInfo(requestId, messageType, timeOut, 1));
        nsiReqBody.setNSTInfo(nstInfo);
        nsiReqBody.setServiceProfile(serviceProfile);
        nsiReqBody.setSubnetCapabilities(subnetCapabilities);
        nsiReqBody.setNSSTInfo(nsstInfo);
        nsiReqBody.setPreferReuse(preferReuse);
        return gson.toJson(nsiReqBody);
    }

    public <T> String buildSelectNSSIRequest(String requestId, TemplateInfo nsstInfo, String messageType,
            T sliceProfile, Integer timeOut) {
        NssiReqBody<T> nssiReqBody = new NssiReqBody<>();
        nssiReqBody.setRequestInfo(sliceRequestInfo(requestId, messageType, timeOut, 100));
        nssiReqBody.setSliceProfile(sliceProfile);
        nssiReqBody.setNSSTInfo(nsstInfo);
        return gson.toJson(nssiReqBody);
    }

    private static RequestInfo sliceRequestInfo(String requestId, String messageType, Integer timeOut,
            int numSolutions) {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setRequestId(requestId);
        requestInfo.setTransactionId(requestId);
        requestInfo.setCallbackUrl(sliceCallbackUrl(requestId, messageType));
        requestInfo.setSourceId("so");
        requestInfo.setTimeout(timeOut);
        requestInfo.setNumSolutions(numSolutions);
        return requestInfo;
    }

    private static String sliceCallbackUrl(String requestId, String messageType) {
        logger.debug("transactionId is: {}", requestId);
        return UrnPropertiesReader.getVariable("mso.adapters.oof.callback.endpoint") + "/" + messageType + "/"
                + requestId;
    }

    private static String profileJson(Map<String, Object> profileInfo) {
        try {
            return mapper.writeValueAsString(profileInfo);
        } catch (JsonProcessingException e) {
            return ExceptionUtils.rethrow(e);
        }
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

    public OofInfraUtils getOofInfraUtils() {
        return oofInfraUtils;
    }

    public void setOofInfraUtils(OofInfraUtils oofInfraUtils) {
        this.oofInfraUtils = oofInfraUtils;
    }
}
