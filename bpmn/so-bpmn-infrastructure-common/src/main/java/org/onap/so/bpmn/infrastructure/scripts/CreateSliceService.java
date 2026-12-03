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

import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.serviceinstancebeans.Service;
import static org.apache.commons.lang3.StringUtils.*;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.core.xml.XmlTool;
import java.util.Objects;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.UUID;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectReader;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.beans.nsmf.SliceTaskParamsAdapter;
import org.onap.so.beans.nsmf.oof.TemplateInfo;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.OofUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.OrchestrationTask;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

public class CreateSliceService extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(CreateSliceService.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final ObjectReader REQUEST_READER =
            objectMapper.readerFor(new TypeReference<Map<String, Object>>() {})
                    .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    private String prefix = "CRESS_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private OofUtils oofUtils = new OofUtils(this);
    private AAIResourcesClient client = getAAIClient();

    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("Start preProcessRequest");
        execution.setVariable("prefix", prefix);
        String msg = "";

        try {
            String ssRequest = stringVariable(execution, "bpmnRequest");
            logger.debug(ssRequest);

            String requestId = stringVariable(execution, "mso-request-id");
            execution.setVariable("msoRequestId", requestId);
            logger.debug("Input Request:" + ssRequest + " reqId:" + requestId);

            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            if (isBlank(serviceInstanceId)) {
                serviceInstanceId = UUID.randomUUID().toString();
            }

            String operationId = UUID.randomUUID().toString();
            execution.setVariable("operationId", operationId);

            logger.debug("Generated new Service Instance:" + serviceInstanceId);
            serviceInstanceId = UriUtils.encode(serviceInstanceId, "UTF-8");
            execution.setVariable("serviceInstanceId", serviceInstanceId);

            // subscriberInfo
            String globalSubscriberId =
                    JsonUtils.getJsonValue(ssRequest, "requestDetails.subscriberInfo.globalSubscriberId");
            if (isBlank(globalSubscriberId)) {
                msg = "Input globalSubscriberId' is null";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("globalSubscriberId", globalSubscriberId);
            }

            // requestInfo
            execution.setVariable("source", JsonUtils.getJsonValue(ssRequest, "requestDetails.requestInfo.source"));
            execution.setVariable("serviceInstanceName",
                    JsonUtils.getJsonValue(ssRequest, "requestDetails.requestInfo.instanceName"));
            execution.setVariable("disableRollback",
                    JsonUtils.getJsonValue(ssRequest, "requestDetails.requestInfo.suppressRollback"));
            String productFamilyId = JsonUtils.getJsonValue(ssRequest, "requestDetails.requestInfo.productFamilyId");
            if (isBlank(productFamilyId)) {
                msg = "Input productFamilyId is null";
                logger.debug(msg);
                // exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg)
            } else {
                execution.setVariable("productFamilyId", productFamilyId);
            }

            // modelInfo
            String serviceModelInfo = JsonUtils.getJsonValue(ssRequest, "requestDetails.modelInfo");
            if (isBlank(serviceModelInfo)) {
                msg = "Input serviceModelInfo is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("serviceModelInfo", serviceModelInfo);
            }

            logger.debug("modelInfo: " + serviceModelInfo);

            // //requestParameters
            // String subscriptionServiceType = JsonUtils.getJsonValue(ssRequest,
            // "requestDetails.requestParameters.subscriptionServiceType")
            // if (isBlank(subscriptionServiceType)) {
            // msg = "Input subscriptionServiceType is null"
            // logger.debug(msg)
            // exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg)
            // } else {
            // subscriptionServiceType = "5G"
            // execution.setVariable("subscriptionServiceType", subscriptionServiceType)
            // }
            // logger.debug("subscriptionServiceType: " + subscriptionServiceType)

            /*
             * Extracting User Parameters from incoming Request and converting into a Map
             */
            Map<String, Object> inputMap = getUserParameters(REQUEST_READER.readValue(ssRequest));
            logger.debug("User Input Parameters map: " + inputMap);
            String uuiRequest = Objects.toString(inputMap.get("UUIRequest"), null);
            Map<String, Object> uui = REQUEST_READER.readValue(uuiRequest);
            Map<?, ?> serviceObject = (Map<?, ?>) uui.get("service");
            Map<?, ?> parameterObject = (Map<?, ?>) serviceObject.get("parameters");
            Map<Object, Object> serviceProfile = new LinkedHashMap<>((Map<?, ?>) parameterObject.get("requestInputs"));

            execution.setVariable("serviceInputParams", inputMap);
            execution.setVariable("uuiRequest", uuiRequest);
            execution.setVariable("serviceProfile", serviceProfile);
            execution.setVariable("subscriptionServiceType", serviceObject.get("serviceType"));

            // TODO
            // execution.setVariable("serviceInputParams", JsonUtils.getJsonValue(siRequest,
            // "requestDetails.requestParameters.userParams"))
            // execution.setVariable("failExists", true)

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug("Finish preProcessRequest");
    }

    /**
     *
     * @param execution
     */
    public void prepareInitServiceOperationStatus(DelegateExecution execution) {
        logger.debug("Start prepareInitServiceOperationStatus");
        try {
            String serviceId = stringVariable(execution, "serviceInstanceId");
            String operationId = stringVariable(execution, "operationId");
            String operationType = "CREATE";
            String userId = stringVariable(execution, "globalSubscriberId");
            String result = "processing";
            String progress = "0";
            String reason = "";
            String operationContent = "Prepare service creation";
            logger.debug("Generated new operation for Service Instance serviceId:" + serviceId + " operationId:"
                    + operationId);
            serviceId = UriUtils.encode(serviceId, "UTF-8");
            execution.setVariable("serviceInstanceId", serviceId);
            execution.setVariable("operationType", operationType);

            String dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
            execution.setVariable("CSSOS_dbAdapterEndpoint", dbAdapterEndpoint);
            logger.debug("DB Adapter Endpoint is: " + dbAdapterEndpoint);
            String dbAdapterAuth = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            Map<String, String> CSSOS_headerMap = new LinkedHashMap<>();
            CSSOS_headerMap.put("content-type", "application/soap+xml");
            CSSOS_headerMap.put("Authorization", dbAdapterAuth);
            execution.setVariable("CSSOS_headerMap", CSSOS_headerMap);
            logger.debug("DB Adapter Header is: " + CSSOS_headerMap);

            String payload = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                    + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                    + "                        <soapenv:Header/>\n" + "                        <soapenv:Body>\n"
                    + "                            <ns:initServiceOperationStatus xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                    + "                            <serviceId>%s</serviceId>\n"
                    + "                            <operationId>%s</operationId>\n"
                    + "                            <operationType>%s</operationType>\n"
                    + "                            <userId>%s</userId>\n"
                    + "                            <result>%s</result>\n"
                    + "                            <operationContent>%s</operationContent>\n"
                    + "                            <progress>%s</progress>\n"
                    + "                            <reason>%s</reason>\n"
                    + "                        </ns:initServiceOperationStatus>\n"
                    + "                    </soapenv:Body>\n" + "                </soapenv:Envelope>").formatted(
                            XmlTool.encode(serviceId), XmlTool.encode(operationId), XmlTool.encode(operationType),
                            XmlTool.encode(userId), XmlTool.encode(result), XmlTool.encode(operationContent),
                            XmlTool.encode(progress), XmlTool.encode(reason));

            payload = utils.formatXml(payload);
            execution.setVariable("CSSOS_updateServiceOperStatusRequest", payload);
            logger.debug("Outgoing updateServiceOperStatusRequest: \n" + payload);
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing prepareInitServiceOperationStatus.", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
        }
        logger.debug("Finish prepareInitServiceOperationStatus");
    }

    /**
     * prepare create OrchestrationTask
     *
     * @param execution
     */
    public void prepareCreateOrchestrationTask(DelegateExecution execution) throws JsonProcessingException {
        logger.debug("Start createOrchestrationTask");
        String taskId = execution.getBusinessKey();
        execution.setVariable("orchestrationTaskId", taskId);
        logger.debug("BusinessKey: " + taskId);
        String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
        String serviceInstanceName = stringVariable(execution, "serviceInstanceName");
        String taskName = "SliceServiceTask";
        String taskStatus = "Planning";
        String isManual = "false";
        String requestMethod = "POST";
        execution.setVariable("CSSOT_taskId", taskId);
        execution.setVariable("CSSOT_name", taskName);
        execution.setVariable("CSSOT_status", taskStatus);
        execution.setVariable("CSSOT_isManual", isManual);
        execution.setVariable("CSSOT_requestMethod", requestMethod);

        Map<String, Object> serviceProfile = mapVariable(execution, "serviceProfile");

        SliceTaskParamsAdapter sliceTaskParams = new SliceTaskParamsAdapter();
        sliceTaskParams.setServiceId(serviceInstanceId);
        sliceTaskParams.setServiceName(serviceInstanceName);
        sliceTaskParams.setServiceProfile(serviceProfile);

        execution.setVariable("sliceTaskParams", sliceTaskParams);

        execution.setVariable("CSSOT_paramJson", objectMapper.writeValueAsString(sliceTaskParams));

        logger.debug("Finish createOrchestrationTask");
    }

    /**
     * send sync response to csmf
     *
     * @param execution
     */
    public void sendSyncResponse(DelegateExecution execution) {
        logger.debug("Start sendSyncResponse");
        try {
            String operationId = stringVariable(execution, "operationId");
            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            // RESTResponse for API Handler (APIH) Reply Task
            String createServiceRestRequest = ("\n" + "                {\n" + "                   \"service\": {\n"
                    + "                        \"serviceId\":\"%s\",\n"
                    + "                        \"operationId\":\"%s\"\n" + "                   }\n"
                    + "                }\n" + "                ").formatted(serviceInstanceId, operationId).trim();

            logger.debug("sendSyncResponse to APIH:" + "\n" + createServiceRestRequest);
            sendWorkflowResponse(execution, 202, createServiceRestRequest);
            execution.setVariable("sentSyncResponse", true);
        } catch (Exception e) {
            String msg = "Exceptuion in sendSyncResponse:" + e.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug("Finish sendSyncResponse");
    }

    public void prepareSelectNSTRequest(DelegateExecution execution) {
        logger.debug("Start prepareSelectNSTRequest");
        String requestId = stringVariable(execution, "msoRequestId");
        String messageType = "NSTSelectionResponse";
        execution.setVariable("nstSelectionUrl", "/api/oof/v1/selection/nst");
        execution.setVariable("nstSelection_messageType", messageType);
        execution.setVariable("nstSelection_correlator", requestId);
        String timeout = UrnPropertiesReader.getVariable("mso.adapters.oof.timeout", execution);
        execution.setVariable("nstSelection_timeout", timeout);

        Map<String, Object> serviceProfile = mapVariable(execution, "serviceProfile");
        serviceProfile.remove("profileId");
        String oofRequest = oofUtils.buildSelectNSTRequest(requestId, messageType, serviceProfile);
        execution.setVariable("nstSelection_oofRequest", oofRequest);
        logger.debug("Finish prepareSelectNSTRequest");

    }

    /**
     * process async response of oof, put the {@solutions} at {@nstSolution}
     *
     * @param execution
     */
    public void processNSTSolutions(DelegateExecution execution) {
        Map<String, Object> nstSolution;
        try {
            logger.debug("Start processing NSTSolutions");
            Map<String, Object> resMap = objectMapper.readValue(stringVariable(execution, "nstSelection_oofResponse"),
                    new TypeReference<Map<String, Object>>() {});

            List<Map<String, Object>> nstSolutions = (List<Map<String, Object>>) resMap.get("solutions");
            nstSolution = nstSolutions.get(0);
            execution.setVariable("nstSolution", nstSolution);

            // set nst info into sliceTaskParams
            SliceTaskParamsAdapter sliceTaskParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
            TemplateInfo nstInfo = new TemplateInfo();
            nstInfo.setUUID(Objects.toString(nstSolution.get("UUID"), null));
            nstInfo.setInvariantUUID(Objects.toString(nstSolution.get("invariantUUID"), null));
            nstInfo.setName(Objects.toString(nstSolution.get("NSTName"), null));

            sliceTaskParams.setNSTInfo(nstInfo);
            sliceTaskParams.setNstId(Objects.toString(nstSolution.get("UUID"), null));
            sliceTaskParams.setNstName(Objects.toString(nstSolution.get("NSTName"), null));

            execution.setVariable("sliceTaskParams", sliceTaskParams);

        } catch (Exception ex) {
            logger.debug("Failed to get NST solution suggested by OOF.");
            exceptionUtil.buildAndThrowWorkflowException(execution, 401,
                    "Failed to get NST solution suggested by OOF.");
        }

    }

    public void prepareUpdateOrchestrationTask(DelegateExecution execution) throws JsonProcessingException {
        logger.debug("Start prepareUpdateOrchestrationTask");
        String requestMethod = "PUT";
        String taskStatus = stringVariable(execution, "taskStatus");
        SliceTaskParamsAdapter sliceTaskParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        Object count = execution.getVariable("nsstCount");
        int nsstCount =
                count instanceof Number ? ((Number) count).intValue() : Integer.parseInt(count.toString().trim());
        nsstCount = nsstCount + 1;
        execution.setVariable("nsstCount", nsstCount);
        execution.setVariable("CSSOT_status", taskStatus);
        execution.setVariable("CSSOT_paramJson", objectMapper.writeValueAsString(sliceTaskParams));
        execution.setVariable("CSSOT_requestMethod", requestMethod);
        logger.debug("Finish prepareUpdateOrchestrationTask");
    }

    public void prepareGetUserOptions(DelegateExecution execution) {
        logger.debug("Start prepareGetUserOptions");
        String requestMethod = "GET";
        execution.setVariable("taskAction", "commit");
        String taskAction = stringVariable(execution, "taskAction");
        logger.debug("task action is: " + taskAction);
        if (!"commit".equals(taskAction) && !"abort".equals(taskAction)) {
            String msg = "Unknown task action: " + taskAction;
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
        }
        execution.setVariable("CSSOT_requestMethod", requestMethod);
        logger.debug("Finish prepareGetUserOptions");
    }

    public void processUserOptions(DelegateExecution execution) throws JsonProcessingException {
        logger.debug("Start processUserOptions");
        String response = stringVariable(execution, "CSSOT_dbResponse");
        OrchestrationTask orchestrationTask = objectMapper.readValue(response, OrchestrationTask.class);
        String paramJson = orchestrationTask.getParams();
        logger.debug("paramJson: " + paramJson);

        SliceTaskParamsAdapter sliceTaskParams = objectMapper.readValue(paramJson, SliceTaskParamsAdapter.class);

        execution.setVariable("sliceTaskParams", sliceTaskParams);
        logger.debug("Finish processUserOptions");
    }

    public void updateAAIOrchStatus(DelegateExecution execution) {
        logger.debug("Start updateAAIOrchStatus");
        String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
        String orchStatus = stringVariable(execution, "orchestrationStatus");

        try {
            ServiceInstance si = new ServiceInstance();
            si.setOrchestrationStatus(orchStatus);

            AAIResourceUri uri =
                    AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));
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

    public void prepareUpdateServiceOperationStatus(DelegateExecution execution) {
        logger.debug("Start preUpdateServiceOperationStatus");
        try {
            String serviceId = stringVariable(execution, "serviceInstanceId");
            String operationId = stringVariable(execution, "operationId");
            String operationType = stringVariable(execution, "operationType");
            String userId = stringVariable(execution, "globalSubscriberId");
            String result = stringVariable(execution, "operationResult");
            String progress = stringVariable(execution, "operationProgress");
            String reason = stringVariable(execution, "operationReason");
            String operationContent = "service: " + result + " progress: " + progress;

            String payload = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                    + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                    + "                        <soapenv:Header/>\n" + "                        <soapenv:Body>\n"
                    + "                            <ns:initServiceOperationStatus xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                    + "                            <serviceId>%s</serviceId>\n"
                    + "                            <operationId>%s</operationId>\n"
                    + "                            <operationType>%s</operationType>\n"
                    + "                            <userId>%s</userId>\n"
                    + "                            <result>%s</result>\n"
                    + "                            <operationContent>%s</operationContent>\n"
                    + "                            <progress>%s</progress>\n"
                    + "                            <reason>%s</reason>\n"
                    + "                        </ns:initServiceOperationStatus>\n"
                    + "                    </soapenv:Body>\n" + "                </soapenv:Envelope>").formatted(
                            XmlTool.encode(serviceId), XmlTool.encode(operationId), XmlTool.encode(operationType),
                            XmlTool.encode(userId), XmlTool.encode(result), XmlTool.encode(operationContent),
                            XmlTool.encode(progress), XmlTool.encode(reason));

            payload = utils.formatXml(payload);
            execution.setVariable("CSSOS_updateServiceOperStatusRequest", payload);
            logger.debug("Outgoing updateServiceOperStatusRequest: \n" + payload);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preUpdateServiceOperationStatus.", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e.getMessage());
        }
        logger.debug("Finish preUpdateServiceOperationStatus");
    }

    public void prepareCompletionRequest(DelegateExecution execution) {
        logger.trace("Start prepareCompletionRequest");
        try {
            String requestId = stringVariable(execution, "msoRequestId");
            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            String source = stringVariable(execution, "source");

            String msoCompletionRequest =
                    ("<aetgt:MsoCompletionRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                            + "                                xmlns:ns=\"http://org.onap/so/request/types/v1\">\n"
                            + "                        <request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                            + "                            <request-id>%s</request-id>\n"
                            + "                            <action>CREATE</action>\n"
                            + "                            <source>%s</source>\n"
                            + "                        </request-info>\n"
                            + "                        <status-message>Service Instance was created successfully.</status-message>\n"
                            + "                        <serviceInstanceId>%s</serviceInstanceId>\n"
                            + "                        <mso-bpel-name>CreateGenericALaCarteServiceInstance</mso-bpel-name>\n"
                            + "                    </aetgt:MsoCompletionRequest>").formatted(XmlTool.encode(requestId),
                                    XmlTool.encode(source), XmlTool.encode(serviceInstanceId));

            // Format Response
            String xmlMsoCompletionRequest = utils.formatXml(msoCompletionRequest);

            execution.setVariable("completionRequest", xmlMsoCompletionRequest);
            logger.debug("Overall SUCCESS Response going to CompleteMsoProcess - " + "\n" + xmlMsoCompletionRequest);

        } catch (Exception ex) {
            String msg = " Exception in prepareCompletion:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Finish prepareCompletionRequest");
    }


    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static Map<String, Object> getUserParameters(Map<String, Object> request) {
        Map<String, Object> input = new LinkedHashMap<>();
        Map<?, ?> details = (Map<?, ?>) request.get("requestDetails");
        Map<?, ?> parameters = details == null ? null : (Map<?, ?>) details.get("requestParameters");
        List<?> userParameters = parameters == null ? null : (List<?>) parameters.get("userParams");
        if (userParameters != null) {
            for (Object group : userParameters) {
                ((Map<?, ?>) group).forEach((key, value) -> input.put((String) key, value));
            }
        }
        return input;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapVariable(DelegateExecution execution, String name) {
        return (Map<String, Object>) execution.getVariable(name);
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

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public AAIResourcesClient getClient() {
        return client;
    }

    public void setClient(AAIResourcesClient client) {
        this.client = client;
    }

    public OofUtils getOofUtils() {
        return oofUtils;
    }

    public void setOofUtils(OofUtils oofUtils) {
        this.oofUtils = oofUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new CreateSliceService().preProcessRequest(execution);
        }
    }

    public static final class ProcessUserOptions implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new CreateSliceService().processUserOptions(execution);
        }
    }

    public static final class PrepareUpdateOrchestrationTaskWaitingToConfirm implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            execution.setVariable("taskStatus", "WaitingToConfirm");
            new CreateSliceService().prepareUpdateOrchestrationTask(execution);
        }
    }

    public static final class PrepareUpdateOrchestrationTaskCompleted implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            execution.setVariable("taskStatus", "Completed");
            new CreateSliceService().prepareUpdateOrchestrationTask(execution);
        }
    }

    public static final class PrepareInitServiceOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new CreateSliceService().prepareInitServiceOperationStatus(execution);
        }
    }

    public static final class PrepareUpdateServiceOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            execution.setVariable("operationProgress", "100");
            execution.setVariable("operationResult", "finished");
            execution.setVariable("operationReason", "Slice completed");
            new CreateSliceService().prepareUpdateServiceOperationStatus(execution);
        }
    }

    public static final class PrepareUpdateOrchestrationTaskCreating implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            execution.setVariable("taskStatus", "Creating");
            new CreateSliceService().prepareUpdateOrchestrationTask(execution);
        }
    }

    public static final class PrepareUpdateOrchestrationTaskAborted implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            execution.setVariable("taskStatus", "Aborted");
            new CreateSliceService().prepareUpdateOrchestrationTask(execution);
        }
    }

    public static final class UpdateAAIOrchStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            execution.setVariable("orchestrationStatus", "deactivated");
            new CreateSliceService().updateAAIOrchStatus(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new CreateSliceService().sendSyncResponse(execution);
        }
    }

    public static final class PrepareCreateOrchestrationTask implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new CreateSliceService().prepareCreateOrchestrationTask(execution);
        }
    }

    public static final class ProcessNSTSolutions implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new CreateSliceService().processNSTSolutions(execution);
        }
    }

    public static final class PrepareGetUserOptions implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new CreateSliceService().prepareGetUserOptions(execution);
        }
    }

    public static final class PrepareSelectNSTRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new CreateSliceService().prepareSelectNSTRequest(execution);
        }
    }
}
