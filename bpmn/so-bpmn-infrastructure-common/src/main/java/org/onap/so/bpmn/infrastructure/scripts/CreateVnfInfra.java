/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.bpmn.infrastructure.scripts;

import static org.apache.commons.lang3.StringUtils.isBlank;
import java.util.Objects;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.CatalogDbUtils;
import org.onap.so.bpmn.common.scripts.CatalogDbUtilsFactory;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.infrastructure.aai.groovyflows.AAICreateResources;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Prepares the infrastructure VNF creation request and its completion or fallout. */
public class CreateVnfInfra extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(CreateVnfInfra.class);

    private String prefix = "CREVI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);
    private CatalogDbUtils catalogDbUtils = new CatalogDbUtilsFactory().create();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        setBasicDBAuthHeader(execution, execution.getVariable("isDebugLogEnabled"));
        execution.setVariable("CREVI_sentSyncResponse", false);

        try {
            String request = text(execution, "bpmnRequest");
            execution.setVariable("CREVI_createVnfRequest", request);
            if (request == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Incoming Bpmn Request is Null.");
                return;
            }

            String requestId = text(execution, "mso-request-id");
            execution.setVariable("CREVI_requestId", requestId);
            execution.setVariable("CREVI_serviceInstanceId", text(execution, "serviceInstanceId"));
            execution.setVariable("CREVI_vnfType", text(execution, "vnfType"));
            execution.setVariable("CREVI_vnfName",
                    JsonUtils.getJsonValue(request, "requestDetails.requestInfo.instanceName"));
            execution.setVariable("CREVI_serviceId",
                    JsonUtils.getJsonValue(request, "requestDetails.requestInfo.productFamilyId"));
            String source = JsonUtils.getJsonValue(request, "requestDetails.requestInfo.source");
            execution.setVariable("CREVI_source", source);
            execution.setVariable("CREVI_suppressRollback",
                    JsonUtils.getJsonValue(request, "requestDetails.requestInfo.suppressRollback"));
            execution.setVariable("CREVI_vnfModelInfo", JsonUtils.getJsonValue(request, "requestDetails.modelInfo"));
            execution.setVariable("CREVI_modelInvariantId",
                    JsonUtils.getJsonValue(request, "requestDetails.modelInfo.modelInvariantUuid"));
            execution.setVariable("CREVI_modelVersion",
                    JsonUtils.getJsonValue(request, "requestDetails.modelInfo.modelVersion"));
            execution.setVariable("CREVI_cloudConfiguration",
                    JsonUtils.getJsonValue(request, "requestDetails.cloudConfiguration"));
            execution.setVariable("CREVI_cloudSiteId",
                    JsonUtils.getJsonValue(request, "requestDetails.cloudConfiguration.lcpCloudRegionId"));
            execution.setVariable("CREVI_tenantId",
                    JsonUtils.getJsonValue(request, "requestDetails.cloudConfiguration.tenantId"));

            String requestInfo = ("<request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "\t\t\t\t\t<request-id>%s</request-id>\n" + "\t\t\t\t\t<action>CREATE</action>\n"
                    + "\t\t\t\t\t<source>%s</source>\n" + "\t\t\t\t   </request-info>")
                            .formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source));
            execution.setVariable("CREVI_requestInfo", requestInfo);
            execution.setVariable("CREVI_orchStatus", "Created");
            execution.setVariable("CREVI_equipmentRole", " ");
            String vnfId = text(execution, "testVnfId");
            execution.setVariable("CREVI_vnfId", isBlank(vnfId) ? UUID.randomUUID().toString() : vnfId);

            execution.setVariable("CREVI_type", "generic-vnf");
            execution.setVariable("GENGS_type", "service-instance");
            String callback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (callback == null || callback.trim().isEmpty()) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2000,
                        "Required variable 'mso.workflow.sdncadapter.callback' is missing");
            }
            execution.setVariable("CREVI_sdncCallbackUrl", callback);

            String userParams = null;
            try {
                userParams = JsonUtils.getJsonValue(request, "requestDetails.requestParameters.userParams");
            } catch (Exception ex) {
                logger.debug("userParams are not present in the request", ex);
            }
            execution.setVariable("CREVI_vnfInputParameters", userParams);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            fail(execution, "Internal Error - Occurred in CreateVnfInfra PreProcessRequest", ex);
        }
    }

    public void sendSyncResponse(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        String response = "{\"requestReferences\":{\"instanceId\":\"%s\",\"requestId\":\"%s\"}}"
                .formatted(text(execution, "CREVI_vnfId"), text(execution, "CREVI_requestId"));
        sendWorkflowResponse(execution, 202, response);
        execution.setVariable("CREVI_sentSyncResponse", true);
    }

    public void preProcessSDNCAssignRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        String instanceId = text(execution, "CREVI_serviceInstanceId");
        try {
            String request = buildSDNCRequest(execution, instanceId, "assign");
            execution.setVariable("CREVI_assignSDNCRequest", utils.formatXml(request));
        } catch (Exception ex) {
            logger.debug("Exception occurred processing preProcessSDNCAssignRequest", ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occurred during prepareProvision Method:\n" + ex.getMessage());
        }
    }

    public void preProcessSDNCActivateRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String request = buildSDNCRequest(execution, text(execution, "CREVI_serviceInstanceId"), "activate");
            execution.setVariable("CREVI_activateSDNCRequest", request);
        } catch (Exception ex) {
            logger.debug("Exception occurred processing preProcessSDNCActivateRequest", ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during  preProcessSDNCActivateRequest Method:\n" + ex.getMessage());
        }
    }

    public String buildSDNCRequest(DelegateExecution execution, String instanceId, String action) {
        if (Boolean.TRUE.equals(execution.getVariable("CREVI_vnfParamsExistFlag"))) {
            // The previous path called buildSDNCParamsXml, which has no implementation.
            throw new IllegalStateException("buildSDNCParamsXml is unavailable");
        }
        String requestId = escaped(execution, "CREVI_requestId");
        String serviceId = escaped(execution, "CREVI_serviceId");
        return ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                + "\t   <sdncadapter:RequestHeader>\n" + "\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                + "\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                + "\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                + "\t\t\t\t<sdncadapter:SvcOperation>vnf-topology-operation</sdncadapter:SvcOperation>\n"
                + "\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                + "\t\t</sdncadapter:RequestHeader>\n" + "\t<sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t<request-information>\n" + "\t\t\t<request-id>%s</request-id>\n"
                + "\t\t\t<request-action>VNFActivateRequest</request-action>\n" + "\t\t\t<source>%s</source>\n"
                + "\t\t\t<notification-url/>\n" + "\t\t</request-information>\n" + "\t\t<service-information>\n"
                + "\t\t\t<service-id>%s</service-id>\n" + "\t\t\t<service-type>%s</service-type>\n"
                + "\t\t\t<service-instance-id>%s</service-instance-id>\n"
                + "\t\t\t<subscriber-name>notsurewecare</subscriber-name>\n" + "\t\t</service-information>\n"
                + "\t\t<vnf-request-information>\t\t\t\n" + "\t\t\t<vnf-id>%s</vnf-id>\n"
                + "\t\t\t<vnf-name>%s</vnf-name>\n" + "\t\t\t<vnf-type>%s</vnf-type>\n"
                + "\t\t\t<aic-cloud-region>%s</aic-cloud-region>\n" + "\t\t\t<tenant>%s</tenant>\n" + "\t\t%s\n"
                + "\t\t</vnf-request-information>\n" + "\t</sdncadapterworkflow:SDNCRequestData>\n"
                + "\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(requestId,
                        MsoUtils.xmlEscape(instanceId), MsoUtils.xmlEscape(action),
                        escaped(execution, "CREVI_sdncCallbackUrl"), requestId, escaped(execution, "CREVI_source"),
                        serviceId, serviceId, MsoUtils.xmlEscape(instanceId), escaped(execution, "CREVI_vnfId"),
                        escaped(execution, "CREVI_vnfName"), escaped(execution, "CREVI_vnfType"),
                        escaped(execution, "CREVI_cloudSiteId"), escaped(execution, "CREVI_tenantId"), "");
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        execution.setVariable("prefix", prefix);
        WorkflowException workflowError = (WorkflowException) execution.getVariable("WorkflowException");
        Object success = execution.getVariable("SDNCA_SuccessIndicator");
        boolean successful = Boolean.TRUE.equals(success)
                || (success instanceof CharSequence && ((CharSequence) success).length() > 0);
        new SDNCAdapterUtils().validateSDNCResponse(execution, response, workflowError, successful);

        if (!Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
            logger.debug("Received a bad response from SDNC Adapter for {}", method);
            throw new BpmnError("MSOWorkflowException");
        }
    }

    public void prepareCompletionHandlerRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String requestInfo = utils.removeXmlPreamble(text(execution, "CREVI_requestInfo"));
            String request = ("<aetgt:MsoCompletionRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "\t\t\t\t\t\t\t\t\txmlns:ns=\"http://org.onap/so/request/types/v1\">\n" + "\t\t\t\t\t\t\t%s\n"
                    + "\t\t\t\t\t\t\t<status-message>Vnf has been created successfully.</status-message>\n"
                    + "\t\t\t\t\t\t\t<vnfId>%s</vnfId>\n"
                    + "\t\t\t\t\t\t\t<mso-bpel-name>CreateVnfInfra</mso-bpel-name>\n"
                    + "\t\t\t\t\t\t</aetgt:MsoCompletionRequest>").formatted(requestInfo,
                            escaped(execution, "CREVI_vnfId"));
            execution.setVariable("CREVI_completionHandlerRequest", request);
            execution.setVariable("WorkflowResponse", "Success");
        } catch (Exception ex) {
            fail(execution, "Internal Error - Occured in CreateVnfInfra PrepareCompletionHandlerRequest Process", ex);
        }
    }

    public void sendErrorResponse(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            if (Boolean.FALSE.equals(execution.getVariable("CREVI_sentSyncResponse"))) {
                WorkflowException error = (WorkflowException) execution.getVariable("WorkflowException");
                sendWorkflowResponse(execution, 500, exceptionUtil.buildErrorResponseXml(error));
            }
        } catch (Exception ex) {
            fail(execution, "Internal Error - Occured in CreateVnfInfra sendErrorResponse Process", ex);
        }
    }

    public void prepareFalloutRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            WorkflowException error = (WorkflowException) execution.getVariable("WorkflowException");
            logger.debug("Incoming workflow exception: {}", error);
            String request =
                    exceptionUtil.processMainflowsBPMNException(execution, text(execution, "CREVI_requestInfo"));
            execution.setVariable("CREVI_falloutRequest", request);
        } catch (Exception ex) {
            fail(execution, "Internal Error - Occured in CreateVnfInfra prepareFalloutRequest Process", ex);
        }
    }

    public void queryCatalogDB(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String customization =
                    JsonUtils.getJsonValueForKey(text(execution, "CREVI_vnfModelInfo"), "modelCustomizationUuid");
            JSONArray results = catalogDbUtils.getAllVnfsByVnfModelCustomizationUuid(execution, customization, "v2");
            if (results == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "No matching VNFs in Catalog DB for vnfModelCustomizationUuid=" + customization);
                return;
            }

            JSONObject record = (JSONObject) results.get(0);
            if (record == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "No matching VNF in Catalog DB for vnfModelCustomizationUuid=" + customization);
                return;
            }
            VnfResource model = new VnfResource();
            model.setNfType(JsonUtils.getJsonValueForKey(record, "nfType"));
            model.setNfRole(JsonUtils.getJsonValueForKey(record, "nfRole"));
            model.setNfFunction(JsonUtils.getJsonValueForKey(record, "nfFunction"));
            model.setNfNamingCode(JsonUtils.getJsonValueForKey(record, "nfNamingCode"));
            execution.setVariable("CREVI_vnfResourceDecomposition", model);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            fail(execution, "Internal Error - Occurred in CreateVnfInfra QueryCatalogDB Process", ex);
        }
    }

    public void createPlatform(DelegateExecution execution) {
        String platform =
                JsonUtils.getJsonValue(text(execution, "bpmnRequest"), "requestDetails.platform.platformName");
        String vnfId = text(execution, "CREVI_vnfId");
        if (platform == null || platform.isEmpty()) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in createPlatform. platformName was not found in the request.");
        } else {
            try {
                new AAICreateResources().createAAIPlatform(platform, vnfId);
            } catch (Exception ex) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                        "Exception in createPlatform. " + ex.getMessage());
            }
        }
    }

    public void createLineOfBusiness(DelegateExecution execution) {
        String name = JsonUtils.getJsonValue(text(execution, "bpmnRequest"),
                "requestDetails.lineOfBusiness.lineOfBusinessName");
        String vnfId = text(execution, "CREVI_vnfId");
        if (name != null && !name.isEmpty()) {
            try {
                new AAICreateResources().createAAILineOfBusiness(name, vnfId);
            } catch (Exception ex) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                        "Exception in LineOfBusiness. " + ex.getMessage());
            }
        }
    }

    private void fail(DelegateExecution execution, String message, Exception cause) {
        logger.debug(message, cause);
        exceptionUtil.buildAndThrowWorkflowException(execution, 2500, message);
    }

    private static String text(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static String escaped(DelegateExecution execution, String name) {
        return MsoUtils.xmlEscape(execution.getVariable(name));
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

    public CatalogDbUtils getCatalogDbUtils() {
        return catalogDbUtils;
    }

    public void setCatalogDbUtils(CatalogDbUtils catalogDbUtils) {
        this.catalogDbUtils = catalogDbUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVnfInfra().preProcessRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVnfInfra().sendSyncResponse(execution);
        }
    }

    public static final class PrepareFalloutRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVnfInfra().prepareFalloutRequest(execution);
        }
    }

    public static final class SendErrorResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVnfInfra().sendErrorResponse(execution);
        }
    }

    public static final class PrepareCompletionHandlerRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVnfInfra().prepareCompletionHandlerRequest(execution);
        }
    }

    public static final class QueryCatalogDB implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVnfInfra().queryCatalogDB(execution);
        }
    }

    public static final class CreatePlatform implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVnfInfra().createPlatform(execution);
        }
    }

    public static final class CreateLineOfBusiness implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVnfInfra().createLineOfBusiness(execution);
        }
    }
}
