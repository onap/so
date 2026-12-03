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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.VfModule;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.ModuleResource;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Deletes the requested VNF and its VF modules. */
public class DoDeleteVnfAndModules extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoDeleteVnfAndModules.class);

    private String prefix = "DDVAM_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);
    private SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();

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

    public SDNCAdapterUtils getSdncAdapterUtils() {
        return sdncAdapterUtils;
    }

    public void setSdncAdapterUtils(SDNCAdapterUtils sdncAdapterUtils) {
        this.sdncAdapterUtils = sdncAdapterUtils;
    }

    /**
     * This method gets and validates the incoming request.
     *
     * @param execution current workflow execution
     *
     */
    @Override
    public void preProcessRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.trace("STARTED DoDeleteVnfAndModules PreProcessRequest Process");

        try {
            // Get Variables

            String cloudConfiguration = Objects.toString(execution.getVariable("cloudConfiguration"), null);
            logger.debug("Cloud Configuration: " + cloudConfiguration);

            String requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
            execution.setVariable("requestId", requestId);
            execution.setVariable("mso-request-id", requestId);
            logger.debug("Incoming Request Id is: " + requestId);

            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            logger.debug("Incoming Service Instance Id is: " + serviceInstanceId);

            String vnfId = Objects.toString(execution.getVariable("vnfId"), null);
            logger.debug("Incoming Vnf Id is: " + vnfId);

            String source = "VID";
            execution.setVariable("DDVAM_source", source);
            logger.debug("Incoming Source is: " + source);

            execution.setVariable("DDVAM_isVidRequest", "true");

            String sdncVersion = Objects.toString(execution.getVariable("sdncVersion"), null);
            if (sdncVersion == null) {
                sdncVersion = "1702";
            }
            execution.setVariable("DDVAM_sdncVersion", sdncVersion);
            logger.debug("Incoming Sdnc Version is: " + sdncVersion);

            // Set aLaCarte flag to false
            execution.setVariable("aLaCarte", false);

            String sdncCallbackUrl =
                    (String) UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (sdncCallbackUrl == null || sdncCallbackUrl.trim().isEmpty()) {
                String msg = "Required variable 'mso.workflow.sdncadapter.callback' is missing";
                logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), msg, "BPMN",
                        ErrorCode.UnknownError.getValue(), "Exception");
                exceptionUtil.buildAndThrowWorkflowException(execution, 2000, msg);
            }
            execution.setVariable("sdncCallbackUrl", sdncCallbackUrl);
            logger.debug("SDNC callback URL: {}", sdncCallbackUrl);

            if (!sdncVersion.equals("1702")) {

                String serviceId = Objects.toString(execution.getVariable("productFamilyId"), null);
                execution.setVariable("DDVAM_serviceId", serviceId);
                logger.debug("Incoming Service Id is: " + serviceId);

                String cloudSiteId = Objects.toString(execution.getVariable("lcpCloudRegionId"), null);
                execution.setVariable("DDVAM_cloudSiteId", cloudSiteId);
                logger.debug("Incoming Cloud Site Id is: " + cloudSiteId);

                String tenantId = Objects.toString(execution.getVariable("tenantId"), null);
                execution.setVariable("DDVAM_tenantId", tenantId);
                logger.debug("Incoming Tenant Id is: " + tenantId);

                String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
                if (globalSubscriberId == null) {
                    globalSubscriberId = "";
                }
                execution.setVariable("DDVAM_globalSubscriberId", globalSubscriberId);
                logger.debug("Incoming Global Subscriber Id is: " + globalSubscriberId);

            }
            execution.setVariable("DDVAM_vfModulesFromDecomposition", null);
            // Retrieve serviceDecomposition if present
            ServiceDecomposition serviceDecomposition =
                    (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            if (serviceDecomposition != null) {
                logger.debug("Getting Catalog DB data from ServiceDecomposition object: "
                        + serviceDecomposition.toJsonString());
                List<VnfResource> vnfs = serviceDecomposition.getVnfResources();
                logger.debug("Read vnfs");
                if (vnfs == null) {
                    logger.debug("Error - vnfs are empty in serviceDecomposition object");
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                            "Internal Error - Occured in preProcessRequest - vnfs are empty");
                }
                VnfResource vnf = vnfs.isEmpty() ? null : vnfs.get(0);

                if (vnf == null) {
                    logger.debug("Error - vnf is empty in serviceDecomposition object");
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                            "Internal Error - Occured in preProcessRequest - vnf is empty");
                }

                List<ModuleResource> vfModules = vnf.getAllVfModuleObjects();

                execution.setVariable("DDVAM_vfModulesFromDecomposition", vfModules);
            }

            execution.setVariable("DDVAM_moduleCount", 0);
            execution.setVariable("DDVAM_nextModule", 0);

        } catch (BpmnError b) {
            logger.debug("Rethrowing MSOWorkflowException");
            throw b;
        } catch (Exception e) {
            logger.debug(" Error Occured in DoCreateVnfAndModules PreProcessRequest method!" + e.getMessage());
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DoCreateVnf PreProcessRequest");

        }
        logger.trace("COMPLETED DoDeleteVnfAndModules PreProcessRequest Process ");
    }

    public void preProcessAddOnModule(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessAddOnModule ");

        try {
            JSONArray addOnModules = (JSONArray) execution.getVariable("addOnModules");
            int addOnIndex = ((Number) execution.getVariable("addOnModulesDeployed")).intValue();

            JSONObject addOnModule = addOnModules.getJSONObject(addOnIndex);

            String newVfModuleId = UUID.randomUUID().toString();
            execution.setVariable("addOnVfModuleId", newVfModuleId);

            execution.setVariable("instancesOfThisModelDeployed", 0);

            JSONObject addOnVfModuleModelInfoObject =
                    new JSONObject(JsonUtils.getJsonValueForKey(addOnModule, "modelInfo"));
            String addOnVfModuleModelInfo = addOnVfModuleModelInfoObject.toString();
            execution.setVariable("addOnVfModuleModelInfo", addOnVfModuleModelInfo);
            String addOnVfModuleLabel = jsonUtil.getJsonValueForKey(addOnModule, "vfModuleLabel");
            execution.setVariable("addOnVfModuleLabel", addOnVfModuleLabel);
            String addOnPersonaModelId =
                    jsonUtil.getJsonValueForKey(addOnVfModuleModelInfoObject, "modelInvariantUuid");
            execution.setVariable("addOnPersonaModelId", addOnPersonaModelId);
            String addOnInitialCount = jsonUtil.getJsonValueForKey(addOnModule, "initialCount");
            execution.setVariable("initialCount", addOnInitialCount);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preProcessAddOnModule." + e, "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occurred during preProcessAddOnModule Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preProcessSDNCAssignRequest ");
    }

    /**
     * Using the received vnfId and vfModuleId, query AAI to get the corresponding VNF info. A 200 response is expected
     * with the VNF info in the response body. Will find out the base module info.
     *
     * @param execution The flow's execution instance.
     */
    public void queryAAIVfModule(DelegateExecution execution) {

        String method = getClass().getSimpleName() + ".queryAAIVfModule(" + "execution=" + execution.getId() + ")";
        logger.trace("Entered " + method);

        try {
            String vnfId = Objects.toString(execution.getVariable("vnfId"), null);

            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId)).depth(Depth.ONE);

            try {
                Optional<GenericVnf> genericVnfOp = getAAIClient().get(GenericVnf.class, uri);
                // Map<String, String>[] vfModules = new HashMap<String,String>[]
                List<?> vfModulesFromDecomposition =
                        (List<?>) execution.getVariable("DDVAM_vfModulesFromDecomposition");
                List<Map<String, String>> vfModulesList = new ArrayList<>();
                Map<String, String> vfModuleBaseEntry = null;
                if (genericVnfOp.isPresent()) {
                    execution.setVariable("DCVFM_queryAAIVfModuleResponseCode", 200);
                    execution.setVariable("DCVFM_queryAAIVfModuleResponse", genericVnfOp.get());

                    // Parse the VNF record from A&AI to find base module info
                    if (genericVnfOp.get().getVfModules() != null
                            && !genericVnfOp.get().getVfModules().getVfModule().isEmpty()) {
                        List<VfModule> vfModules = genericVnfOp.get().getVfModules().getVfModule();
                        execution.setVariable("DDVAM_moduleCount", vfModules.size());
                        if (vfModulesFromDecomposition != null && vfModulesFromDecomposition.isEmpty()) {
                            throw new IllegalStateException(
                                    "A&AI reports VF modules but the service decomposition contains none");
                        }
                        ModelInfo vfModuleModelInfo = null;
                        for (VfModule vfModule : vfModules) {
                            Map<String, String> vfModuleEntry = new HashMap<String, String>();
                            vfModuleEntry.put("vfModuleId", vfModule.getVfModuleId());
                            vfModuleEntry.put("vfModuleName", vfModule.getVfModuleName());

                            // Find the model for this vf module in decomposition if specified
                            if (vfModulesFromDecomposition != null) {
                                logger.debug("vfModulesFromDecomposition is not null");
                                String vfModuleUuid = vfModule.getModelVersionId();
                                if (vfModuleUuid == null) {
                                    vfModuleUuid = vfModule.getPersonaModelVersion();
                                }
                                logger.debug("vfModule UUID is: " + vfModuleUuid);
                                for (Object entry : vfModulesFromDecomposition) {
                                    ModuleResource mr = (ModuleResource) entry;
                                    if (Objects.equals(mr.getModelInfo().getModelUuid(), vfModuleUuid)) {
                                        logger.debug("Found modelInfo");
                                        vfModuleModelInfo = mr.getModelInfo();
                                        break;
                                    }

                                }
                            }
                            if (vfModuleModelInfo != null) {
                                String vfModuleModelInfoString = vfModuleModelInfo.toString();
                                String vfModuleModelInfoValue =
                                        jsonUtil.getJsonValue(vfModuleModelInfoString, "modelInfo");
                                vfModuleEntry.put("vfModuleModelInfo", vfModuleModelInfoValue);
                            } else {
                                vfModuleEntry.put("vfModuleModelInfo", null);
                            }

                            // Save base vf module for last
                            if (Boolean.TRUE.equals(vfModule.isIsBaseVfModule())) {
                                vfModuleBaseEntry = vfModuleEntry;
                            } else {
                                vfModulesList.add(vfModuleEntry);
                            }
                        }
                        if (vfModuleBaseEntry != null) {
                            vfModulesList.add(vfModuleBaseEntry);
                        }
                    }
                } else {
                    execution.setVariable("DCVFM_queryAAIVfModuleResponseCode", 404);
                    execution.setVariable("DCVFM_queryAAIVfModuleResponse", "Generic Vnf not found");

                }
                execution.setVariable("DDVAM_vfModules", vfModulesList);
            } catch (Exception ex) {
                logger.debug("Exception occurred while executing AAI GET: {}", ex.getMessage(), ex);
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "AAI GET Failed:" + ex.getMessage());
            }
            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in queryAAIVfModule(): " + e.getMessage());
        }
    }

    public void prepareNextModuleToDelete(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.trace("STARTED prepareNextModuleToDelete ");

        try {
            int i = ((Number) execution.getVariable("DDVAM_nextModule")).intValue();
            List<?> vfModules = (List<?>) execution.getVariable("DDVAM_vfModules");
            Map<?, ?> vfModule = (Map<?, ?>) vfModules.get(i);

            Object vfModuleId = vfModule.get("vfModuleId");
            execution.setVariable("DDVAM_vfModuleId", vfModuleId);

            Object vfModuleName = vfModule.get("vfModuleName");
            execution.setVariable("DDVAM_vfModuleName", vfModuleName);

            Object vfModuleModelInfo = vfModule.get("vfModuleModelInfo");
            logger.debug("vfModuleModelInfo for module delete: " + vfModuleModelInfo);
            execution.setVariable("DDVAM_vfModuleModelInfo", vfModuleModelInfo);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preProcessAddOnModule." + e, "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occurred during prepareNextModuleToDelete Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED prepareNextModuleToDelete ");
    }

    public void preProcessSDNCDeactivateRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessSDNCDeactivateRequest ");
        String vnfId = Objects.toString(execution.getVariable("vnfId"), null);
        String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);

        try {
            // Build SDNC Request

            String deactivateSDNCRequest = buildSDNCRequest(execution, serviceInstanceId, "deactivate");

            deactivateSDNCRequest = utils.formatXml(deactivateSDNCRequest);
            execution.setVariable("DDVAM_deactivateSDNCRequest", deactivateSDNCRequest);
            logger.debug("Outgoing DeactivateSDNCRequest is: \n" + deactivateSDNCRequest);
            logger.debug("Outgoing DeactivateSDNCRequest is: \n" + deactivateSDNCRequest);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preProcessSDNCDeactivateRequest." + e, "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occurred during preProcessSDNCDeactivateRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preProcessSDNCDeactivateRequest ");
    }

    public void preProcessSDNCUnassignRequest(DelegateExecution execution) {
        String method =
                getClass().getSimpleName() + ".preProcessSDNCUnassignRequest(" + "execution=" + execution.getId() + ")";

        logger.trace("Entered " + method);
        execution.setVariable("prefix", prefix);
        logger.trace("STARTED preProcessSDNCUnassignRequest Process ");
        try {
            String vnfId = Objects.toString(execution.getVariable("vnfId"), null);
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);

            String unassignSDNCRequest = buildSDNCRequest(execution, serviceInstanceId, "unassign");

            execution.setVariable("DDVAM_unassignSDNCRequest", unassignSDNCRequest);
            logger.debug("Outgoing UnassignSDNCRequest is: \n" + unassignSDNCRequest);
            logger.debug("Outgoing UnassignSDNCRequest is: \n" + unassignSDNCRequest);

        } catch (Exception e) {
            logger.debug("Exception Occured Processing preProcessSDNCUnassignRequest. Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during  preProcessSDNCUnassignRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED  preProcessSDNCUnassignRequest Process ");
    }

    public String buildSDNCRequest(DelegateExecution execution, String svcInstId, String action) {

        String uuid = Objects.toString(execution.getVariable("testReqId"), null); // for junits
        if (uuid == null) {
            uuid = String.valueOf(execution.getVariable("msoRequestId")) + "-" + System.currentTimeMillis();
        }
        String callbackURL = Objects.toString(execution.getVariable("sdncCallbackUrl"), null);
        String requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
        String serviceId = Objects.toString(execution.getVariable("DDVAM_serviceId"), null);
        String tenantId = Objects.toString(execution.getVariable("DDVAM_tenantId"), null);
        String source = Objects.toString(execution.getVariable("DDVAM_source"), null);
        String vnfId = Objects.toString(execution.getVariable("vnfId"), null);
        String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
        String cloudSiteId = Objects.toString(execution.getVariable("DDVAM_cloudSiteId"), null);
        String modelCustomizationId = Objects.toString(execution.getVariable("DDVAM_modelCustomizationId"), null);
        // Object serviceModelInfo = execution.getVariable("serviceModelInfo")
        // Object vnfModelInfo = execution.getVariable("vnfModelInfo")
        String globalSubscriberId = Objects.toString(execution.getVariable("DDVAM_globalSubscriberId"), null);
        String sdncVersion = Objects.toString(execution.getVariable("DDVAM_sdncVersion"), null);

        String sdncRequest =
                ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                        + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                        + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                        + "\t   <sdncadapter:RequestHeader>\n"
                        + "\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                        + "\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                        + "\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                        + "\t\t\t\t<sdncadapter:SvcOperation>vnf-topology-operation</sdncadapter:SvcOperation>\n"
                        + "\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                        + "\t\t\t\t<sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                        + "\t\t</sdncadapter:RequestHeader>\n" + "\t<sdncadapterworkflow:SDNCRequestData>\n"
                        + "\t\t<request-information>\n" + "\t\t\t<request-id>%s</request-id>\n"
                        + "\t\t\t<request-action>DeleteVnfInstance</request-action>\n" + "\t\t\t<source>%s</source>\n"
                        + "\t\t\t<notification-url/>\n" + "\t\t\t<order-number/>\n" + "\t\t\t<order-version/>\n"
                        + "\t\t</request-information>\n" + "\t\t<service-information>\n" + "\t\t\t<service-id/>\n"
                        + "\t\t\t<subscription-service-type/>\t\t\t\n"
                        + "\t\t\t<service-instance-id>%s</service-instance-id>\n" + "\t\t\t<global-customer-id/>\n"
                        + "\t\t</service-information>\n" + "\t\t<vnf-information>\n" + "\t\t\t<vnf-id>%s</vnf-id>\n"
                        + "\t\t\t<vnf-type/>\t\t\t\n" + "\t\t</vnf-information>\n" + "\t\t<vnf-request-input>\t\t\t\n"
                        + "\t\t\t<vnf-name/>\n" + "\t\t\t<tenant>%s</tenant>\n"
                        + "\t\t\t<aic-cloud-region>%s</aic-cloud-region>\t\t\t\n" + "\t\t</vnf-request-input>\n"
                        + "\t</sdncadapterworkflow:SDNCRequestData>\n"
                        + "\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(MsoUtils.xmlEscape(uuid),
                                MsoUtils.xmlEscape(svcInstId), MsoUtils.xmlEscape(action),
                                MsoUtils.xmlEscape(callbackURL), MsoUtils.xmlEscape(requestId),
                                MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceInstanceId),
                                MsoUtils.xmlEscape(vnfId), MsoUtils.xmlEscape(tenantId),
                                MsoUtils.xmlEscape(cloudSiteId));

        logger.debug("sdncRequest:  " + sdncRequest);
        return sdncRequest;
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {

        execution.setVariable("prefix", prefix);
        logger.trace("STARTED ValidateSDNCResponse Process");

        WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
        boolean successIndicator = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));

        logger.debug("workflowException: " + workflowException);

        SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
        sdncAdapterUtils.validateSDNCResponse(execution, response, workflowException, successIndicator);

        logger.debug("SDNCResponse: " + response);

        String sdncResponse = response;
        if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
            logger.debug("Received a Good Response from SDNC Adapter for " + method + " SDNC Call.  Response is: \n"
                    + sdncResponse);
        } else {
            logger.debug("Received a BAD Response from SDNC Adapter for " + method + " SDNC Call.");
            throw new BpmnError("MSOWorkflowException");
        }
        logger.trace("COMPLETED ValidateSDNCResponse Process");
    }

    public static class Prepare implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVnfAndModules().preProcessRequest(execution);
        }
    }

    public static class QueryInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVnfAndModules().queryAAIVfModule(execution);
        }
    }

    public static class NextModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVnfAndModules().prepareNextModuleToDelete(execution);
        }
    }

    public static class PrepareDeactivation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVnfAndModules().preProcessSDNCDeactivateRequest(execution);
        }
    }

    public static class PrepareUnassignment implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVnfAndModules().preProcessSDNCUnassignRequest(execution);
        }
    }

    public static class ValidateDeactivation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVnfAndModules().validateSDNCResponse(execution,
                    response(execution, "DDVAM_deactivateSDNCAdapterResponse"), "deactivate");
        }
    }

    public static class ValidateUnassignment implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVnfAndModules().validateSDNCResponse(execution,
                    response(execution, "DDVAM_unassignSDNCAdapterResponse"), "unassign");
        }
    }

    public static class AdvanceModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            Number index = (Number) execution.getVariable("DDVAM_nextModule");
            execution.setVariable("DDVAM_nextModule", index.intValue() + 1);
        }
    }

    private static String response(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }
}
