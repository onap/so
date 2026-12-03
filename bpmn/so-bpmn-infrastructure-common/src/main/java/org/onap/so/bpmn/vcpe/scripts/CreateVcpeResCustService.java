/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ Copyright (C) 2017 AT&T Intellectual
 * Property. All rights reserved. ================================================================================
 * Modifications Copyright (c) 2019 Samsung
 * ================================================================================ Licensed under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except in compliance with the License. You may obtain a copy
 * of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 * ============LICENSE_END=========================================================
 */
package org.onap.so.bpmn.vcpe.scripts;

import static org.apache.commons.lang3.StringUtils.isBlank;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.AllottedResource;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

public class CreateVcpeResCustService extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(CreateVcpeResCustService.class);
    private static final ObjectMapper REQUEST_MAPPER =
            new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    private String prefix = "CVRCS_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);

    private void initializeProcessVariables(DelegateExecution execution) {
        for (String variable : List.of("createVcpeServiceRequest", "globalSubscriberId", "serviceInstanceName",
                "msoRequestId", "productFamilyId", "brgWanMacAddress", "customerLocation", "homingService",
                "cloudOwner", "cloudRegionId", "homingModelIds")) {
            execution.setVariable(variable, "");
        }
        execution.setVariable(prefix + "VnfsCreatedCount", 0);
        execution.setVariable("sdncVersion", "1707");
    }

    public void preProcessRequest(DelegateExecution execution) {
        Object debugEnabled = execution.getVariable("isDebugLogEnabled");
        execution.setVariable("prefix", prefix);
        try {
            initializeProcessVariables(execution);
            String distributionDelay = UrnPropertiesReader.getVariable("aai.workflowAaiDistributionDelay", execution);
            if (isBlank(distributionDelay)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "workflowAaiDistributionDelay is null");
            }
            execution.setVariable("aaiDistDelay", distributionDelay);

            String request = (String) execution.getVariable("bpmnRequest");
            logger.debug("createVcpeServiceRequest: {}", request);
            execution.setVariable("createVcpeServiceRequest", request);
            String requestId = (String) execution.getVariable("mso-request-id");
            execution.setVariable("msoRequestId", requestId);

            String serviceInstanceId = (String) execution.getVariable("serviceInstanceId");
            if (serviceInstanceId == null || serviceInstanceId.isEmpty()) {
                serviceInstanceId = UUID.randomUUID().toString();
            }
            execution.setVariable("serviceInstanceId", UriUtils.encode(serviceInstanceId, StandardCharsets.UTF_8));
            execution.setVariable("serviceInstanceName", JsonUtils.getJsonValue(request, "requestDetails.requestInfo.instanceName"));
            execution.setVariable("requestAction", execution.getVariable("requestAction"));
            setBasicDBAuthHeader(execution, debugEnabled);

            String source = JsonUtils.getJsonValue(request, "requestDetails.requestInfo.source");
            if (source == null || source.isEmpty()) {
                source = "VID";
            }
            execution.setVariable("source", source);
            String subscriber = JsonUtils.getJsonValue(request, "requestDetails.subscriberInfo.globalSubscriberId");
            if (subscriber == null || subscriber.isEmpty()) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, " Element 'globalSubscriberId' is missing. ");
            } else {
                execution.setVariable("globalSubscriberId", subscriber);
                execution.setVariable("globalCustomerId", subscriber);
            }
            execution.setVariable("subscriptionServiceType", JsonUtils.getJsonValue(request, "requestDetails.requestParameters.subscriptionServiceType"));
            execution.setVariable("disableRollback", JsonUtils.getJsonValue(request, "requestDetails.requestInfo.suppressRollback"));
            execution.setVariable("productFamilyId", JsonUtils.getJsonValue(request, "requestDetails.requestInfo.productFamilyId"));
            execution.setVariable("subscriberInfo", JsonUtils.getJsonValue(request, "requestDetails.subscriberInfo"));

            applyCloudRegion(execution, request, false);
            JsonNode parameters = REQUEST_MAPPER.readTree(request).path("requestDetails").path("requestParameters").path("userParams");
            execution.setVariable("serviceInputParams", readUserParameters(execution, parameters));
            if ("".equals(execution.getVariable("homingService"))) {
                execution.setVariable("homingService", "oof");
            }

            String requestInfo = """
                    <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                                        <request-id>%s</request-id>
                                        <action>CREATE</action>
                                        <source>%s</source>
                                       </request-info>
                    """.formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source)).stripTrailing();
            execution.setVariable(prefix + "requestInfo", requestInfo);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "Unexpected from method preProcessRequest() - ", error);
        }
    }

    private static void applyCloudRegion(DelegateExecution execution, String request, boolean alsoSetLcpRegion) {
        String vimId = JsonUtils.getJsonValue(request, "requestDetails.cloudConfiguration.lcpCloudRegionId");
        String[] parts = vimId.split("_");
        String cloudRegionId = vimId;
        if (parts.length == 2) {
            execution.setVariable("cloudOwner", parts[0]);
            cloudRegionId = parts[1];
        } else {
            String owner = JsonUtils.getJsonValue(request, "requestDetails.cloudConfiguration.cloudOwner");
            if (!"".equals(owner)) {
                execution.setVariable("cloudOwner", owner);
            }
        }
        execution.setVariable("cloudRegionId", cloudRegionId);
        if (alsoSetLcpRegion) {
            execution.setVariable("lcpCloudRegionId", cloudRegionId);
        }
    }

    private static Map<String, Object> readUserParameters(DelegateExecution execution, JsonNode parameters) {
        Map<String, Object> inputs = new LinkedHashMap<>();
        if (!parameters.isArray()) {
            return inputs;
        }
        for (JsonNode parameter : parameters) {
            String name = parameter.path("name").asText(null);
            JsonNode value = parameter.path("value");
            if ("Customer_Location".equals(name)) {
                Map<String, Object> location = new LinkedHashMap<>();
                value.fields().forEachRemaining(entry -> location.put(entry.getKey(), rawValue(entry.getValue())));
                inputs.putAll(location);
                execution.setVariable("customerLocation", location);
            } else if ("Homing_Model_Ids".equals(name)) {
                List<Object> modelIds = new ArrayList<>();
                value.elements().forEachRemaining(item -> modelIds.add(rawValue(item)));
                execution.setVariable("homingModelIds", modelIds);
            } else if ("BRG_WAN_MAC_Address".equals(name)) {
                execution.setVariable("brgWanMacAddress", rawValue(value));
                inputs.put(name, rawValue(value));
            } else if ("Homing_Solution".equals(name)) {
                execution.setVariable("homingService", rawValue(value));
                execution.setVariable("callHoming", true);
                inputs.put(name, rawValue(value));
            } else if ("Orchestrator".equalsIgnoreCase(name)) {
                execution.setVariable("orchestrator", rawValue(value));
                inputs.put("orchestrator", rawValue(value));
            } else if ("VfModuleNames".equals(name)) {
                Map<String, String> vfModuleNames = new LinkedHashMap<>();
                for (JsonNode module : value) {
                    String invariant = module.path("VfModuleModelInvariantUuid").asText(null);
                    String moduleName = module.path("VfModuleName").asText(null);
                    if (invariant != null && !invariant.isEmpty() && moduleName != null && !moduleName.isEmpty()) {
                        vfModuleNames.put(invariant, moduleName);
                    }
                }
                execution.setVariable("vfModuleNames", vfModuleNames);
            }
        }
        return inputs;
    }

    private static Object rawValue(JsonNode value) {
        return value.isMissingNode() ? null : REQUEST_MAPPER.convertValue(value, Object.class);
    }

    public void sendSyncResponse(DelegateExecution execution) {
        try {
            String serviceInstanceId = (String) execution.getVariable("serviceInstanceId");
            String requestId = (String) execution.getVariable("mso-request-id");
            String response = "{\"requestReferences\":{\"instanceId\":\"%s\",\"requestId\":\"%s\"}}"
                    .formatted(serviceInstanceId, requestId);
            sendWorkflowResponse(execution, 202, response);
        } catch (Exception error) {
            fail(execution, "Unexpected from method sendSyncResponse() - ", error);
        }
    }

    public void prepareDecomposeService(DelegateExecution execution) {
        try {
            String request = (String) execution.getVariable("createVcpeServiceRequest");
            execution.setVariable("serviceModelInfo", JsonUtils.getJsonValue(request, "requestDetails.modelInfo"));
        } catch (Exception error) {
            fail(execution, "Unexpected Error from method prepareDecomposeService() - ", error);
        }
    }

    public void prepareCreateServiceInstance(DelegateExecution execution) {
        try {
            String request = (String) execution.getVariable("createVcpeServiceRequest");
            execution.setVariable("serviceInstanceName",
                    JsonUtils.getJsonValue(request, "requestDetails.requestInfo.instanceName"));
            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            execution.setVariable("serviceDecompositionString", decomposition.toJsonStringNoRootName());
        } catch (Exception error) {
            fail(execution, "Unexpected Error from method prepareCreateServiceInstance() - ", error);
        }
    }

    public void postProcessServiceInstanceCreate(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".postProcessServiceInstanceCreate(execution=" + execution.getId() + ")";
        String requestId = (String) execution.getVariable("mso-request-id");
        String serviceInstanceId = (String) execution.getVariable("serviceInstanceId");
        String serviceInstanceName = (String) execution.getVariable("serviceInstanceName");
        try {
            String payload = """
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:req="http://org.onap.so/requestsdb">
                    <soapenv:Header/>
                    <soapenv:Body>
                    <req:updateInfraRequest>
                        <requestId>%s</requestId>
                        <lastModifiedBy>BPEL</lastModifiedBy>
                        <serviceInstanceId>%s</serviceInstanceId>
                        <serviceInstanceName>%s</serviceInstanceName>
                    </req:updateInfraRequest>
                    </soapenv:Body>
                    </soapenv:Envelope>
                    """.formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(serviceInstanceId),
                    MsoUtils.xmlEscape(serviceInstanceName));
            payload = "\n" + payload.indent(12) + " ".repeat(12);
            execution.setVariable(prefix + "setUpdateDbInstancePayload", payload);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2000, "Internal Error - Occured in" + method);
        }
    }

    public void processDecomposition(DelegateExecution execution) {
        try {
            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            List<VnfResource> vnfs = decomposition.getVnfResources();
            filterVnfs(vnfs);
            decomposition.setVnfResources(vnfs);

            execution.setVariable("vnfList", vnfs);
            execution.setVariable("vnfListString", String.valueOf(vnfs));
            int count = vnfs == null ? 0 : vnfs.size();
            execution.setVariable(prefix + "VNFsCount", count);
            String modelInfo =
                    count == 0 ? "" : JsonUtils.getJsonValue(vnfs.get(0).getModelInfo().toString(), "modelInfo");
            execution.setVariable("vnfModelInfo", modelInfo);
            execution.setVariable("vnfModelInfoString", modelInfo);
        } catch (Exception error) {
            sendSyncError(execution);
            fail(execution, "processDecomposition() - ", error);
        }
    }

    private void filterVnfs(List<VnfResource> vnfs) {
        if (vnfs == null) {
            return;
        }
        Iterator<VnfResource> iterator = vnfs.iterator();
        while (iterator.hasNext()) {
            String role = iterator.next().getNfRole();
            if ("BRG".equals(role) || "TunnelXConn".equals(role) || "Tunnel XConn".equals(role)) {
                iterator.remove();
            }
        }
    }

    public void prepareCreateAllottedResourceTXC(DelegateExecution execution) {
        prepareAllottedResource(execution, "TXC");
    }

    public void prepareCreateAllottedResourceBRG(DelegateExecution execution) {
        prepareAllottedResource(execution, "BRG");
    }

    private void prepareAllottedResource(DelegateExecution execution, String family) {
        try {
            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            List<AllottedResource> resources = decomposition.getAllottedResources();
            if (resources != null) {
                for (AllottedResource resource : resources) {
                    String type = resource.getAllottedResourceType();
                    boolean matches = "BRG".equals(family) ? "BRG".equalsIgnoreCase(type)
                            : "TunnelXConn".equalsIgnoreCase(type) || "Tunnel XConn".equalsIgnoreCase(type);
                    if (matches) {
                        execution.setVariable("create" + family + "AR", true);
                        execution.setVariable("allottedResourceModelInfo" + family,
                                resource.getModelInfo().toJsonStringNoRootName());
                        execution.setVariable("allottedResourceRole" + family, resource.getAllottedResourceRole());
                        execution.setVariable("allottedResourceType" + family, type);
                        execution.setVariable("parentServiceInstanceId" + family,
                                resource.getHomingSolution().getServiceInstanceId());
                    }
                }
            }
            execution.setVariable("allottedResourceId" + family, execution.getVariable("allottedResourceId"));
        } catch (Exception error) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Bpmn error encountered in prepareCreateAllottedResource" + family
                            + " flow. Unexpected Error from method prepareCreateServiceInstance() - "
                            + error.getMessage());
        }
    }

    public void prepareVnfAndModulesCreate(DelegateExecution execution) {
        try {
            String request = (String) execution.getVariable("createVcpeServiceRequest");
            execution.setVariable("productFamilyId",
                    JsonUtils.getJsonValue(request, "requestDetails.requestInfo.productFamilyId"));
            List<?> vnfs = (List<?>) execution.getVariable("vnfList");
            Integer created = (Integer) execution.getVariable(prefix + "VnfsCreatedCount");
            if (vnfs == null || vnfs.isEmpty()) {
                logger.debug("VNF model info: {}", execution.getVariable("vnfModelInfo"));
            } else {
                VnfResource resource = (VnfResource) vnfs.get(created);
                logger.debug("VNF model info: {}", resource.getModelInfo().toString());
            }

            applyCloudRegion(execution, request, true);
            execution.setVariable("tenantId",
                    JsonUtils.getJsonValue(request, "requestDetails.cloudConfiguration.tenantId"));
            logger.debug("sdncVersion: {}", execution.getVariable("sdncVersion"));
        } catch (Exception error) {
            fail(execution, "Unexpected Error from method prepareVnfAndModulesCreate() - ", error);
        }
    }

    public void validateVnfCreate(DelegateExecution execution) {
        try {
            Integer created = (Integer) execution.getVariable(prefix + "VnfsCreatedCount");
            execution.setVariable(prefix + "VnfsCreatedCount", created + 1);
        } catch (Exception error) {
            fail(execution, "Unexpected Error from method validateVnfCreate() - ", error);
        }
    }

    public void postProcessResponse(DelegateExecution execution) {
        try {
            String source = (String) execution.getVariable("source");
            String requestId = (String) execution.getVariable("mso-request-id");
            String serviceInstanceId = (String) execution.getVariable("serviceInstanceId");
            String completion = """
                    <aetgt:MsoCompletionRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                                        xmlns:ns="http://org.onap/so/request/types/v1">
                                                <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                                                    <request-id>%s</request-id>
                                                    <action>CREATE</action>
                                                    <source>%s</source>
                                                </request-info>
                                                <status-message>Service Instance has been created successfully via macro orchestration</status-message>
                                                <serviceInstanceId>%s</serviceInstanceId>
                                                <mso-bpel-name>BPMN macro create</mso-bpel-name>
                                            </aetgt:MsoCompletionRequest>
                    """.formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceInstanceId)).stripTrailing();
            String payload = utils.formatXml(completion);
            execution.setVariable(prefix + "Success", true);
            execution.setVariable(prefix + "CompleteMsoProcessRequest", payload);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "Unexpected Error from method postProcessResponse() - ", error);
        }
    }

    public void preProcessRollback(DelegateExecution execution) {
        try {
            Object error = execution.getVariable("WorkflowException");
            if (error instanceof WorkflowException) {
                execution.setVariable("prevWorkflowException", error);
            }
        } catch (Exception error) {
            logger.debug("Exception in preProcessRollback", error);
        }
    }

    public void postProcessRollback(DelegateExecution execution) {
        try {
            Object error = execution.getVariable("prevWorkflowException");
            if (error instanceof WorkflowException) {
                execution.setVariable("WorkflowException", error);
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            logger.debug("Exception in postProcessRollback", error);
        }
    }

    public void prepareFalloutRequest(DelegateExecution execution) {
        try {
            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            logger.debug("Incoming Workflow Exception: {}", String.valueOf(workflowException));
            String requestInfo = (String) execution.getVariable(prefix + "requestInfo");
            String falloutRequest = exceptionUtil.processMainflowsBPMNException(execution, requestInfo);
            execution.setVariable(prefix + "falloutRequest", falloutRequest);
        } catch (Exception error) {
            logger.debug("Error Occured in CreateVcpeResCustService prepareFalloutRequest Process", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in CreateVcpeResCustService prepareFalloutRequest Process");
        }
    }

    @Override
    public void sendSyncError(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            Object error = execution.getVariable("WorkflowException");
            String errorMessage = error instanceof WorkflowException
                    ? ((WorkflowException) error).getErrorMessage() : "Sending Sync Error.";
            String response = """
                    <aetgt:WorkflowException xmlns:aetgt="http://org.onap/so/workflow/schema/v1">
                                        <aetgt:ErrorMessage>%s</aetgt:ErrorMessage>
                                        <aetgt:ErrorCode>7000</aetgt:ErrorCode>
                                        </aetgt:WorkflowException>
                    """.formatted(MsoUtils.xmlEscape(errorMessage)).stripTrailing();
            sendWorkflowResponse(execution, 500, response);
        } catch (Exception error) {
            logger.debug("Sending Sync Error Activity Failed", error);
        }
    }

    public void processJavaException(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            logger.debug("Variables List: {}", execution.getVariables());
            execution.setVariable(prefix + "unexpectedError", "Caught a Java Lang Exception");
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Caught a Java Lang Exception");
        } catch (BpmnError error) {
            logger.error(LoggingAnchor.FOUR, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Rethrowing MSOWorkflowException", "BPMN", ErrorCode.UnknownError.getValue());
            throw error;
        } catch (Exception error) {
            execution.setVariable(prefix + "unexpectedError", "Exception in processJavaException method");
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Exception in processJavaException method");
        }
    }

    private void fail(DelegateExecution execution, String context, Exception error) {
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                "Bpmn error encountered in CreateVcpeResCustService flow. " + context + error.getMessage());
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

    public VidUtils getVidUtils() {
        return vidUtils;
    }

    public void setVidUtils(VidUtils vidUtils) {
        this.vidUtils = vidUtils;
    }

    public static final class SendSyncAck implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().sendSyncResponse(execution);
        }
    }

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().preProcessRequest(execution);
        }
    }

    public static final class PostProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().postProcessResponse(execution);
        }
    }

    public static final class MarkSuccess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("CreateVcpeResCustServiceSuccessIndicator", true);
        }
    }

    public static final class PrepareFallout implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().prepareFalloutRequest(execution);
        }
    }

    public static final class PreProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().preProcessRollback(execution);
        }
    }

    public static final class PostProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().postProcessRollback(execution);
        }
    }

    public static final class PrepareCreateServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().prepareCreateServiceInstance(execution);
        }
    }

    public static final class SetPointOfNoReturn implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("PONR", true);
        }
    }

    public static final class PostProcessServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().postProcessServiceInstanceCreate(execution);
        }
    }

    public static final class PrepareDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().prepareDecomposeService(execution);
        }
    }

    public static final class PrepareTunnelResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().prepareCreateAllottedResourceTXC(execution);
        }
    }

    public static final class PrepareBrgResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().prepareCreateAllottedResourceBRG(execution);
        }
    }

    public static final class PrepareVnfCreate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().prepareVnfAndModulesCreate(execution);
        }
    }

    public static final class ProcessDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().processDecomposition(execution);
        }
    }

    public static final class ValidateVnfCreate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVcpeResCustService().validateVnfCreate(execution);
        }
    }
}
