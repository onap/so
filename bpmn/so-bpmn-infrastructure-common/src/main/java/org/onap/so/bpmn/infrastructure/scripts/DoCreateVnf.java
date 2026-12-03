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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.common.util.OofInfraUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.catalog.beans.HomingInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Creates and relates an inventory VNF for an existing service instance. */
public class DoCreateVnf extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateVnf.class);
    private static final String VNF_ROLLBACK = "VNF";

    private String prefix = "DoCVNF_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);
    private SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
    private OofInfraUtils oofInfraUtils = new OofInfraUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        execution.setVariable("SDNCInteractionEnabled", false);
        try {
            RollbackData rollback = rollbackData(execution);
            if (rollback == null) {
                rollback = new RollbackData();
            }

            String model = text(execution, "vnfModelInfo");
            String requestId = text(execution, "msoRequestId");
            execution.setVariable("DoCVNF_requestId", requestId);
            execution.setVariable("mso-request-id", requestId);

            String serviceInstanceId = text(execution, "serviceInstanceId");
            execution.setVariable("DoCVNF_serviceInstanceId", serviceInstanceId);
            rollback.put(VNF_ROLLBACK, "serviceInstanceId", serviceInstanceId);
            execution.setVariable("DoCVNF_vnfType", text(execution, "vnfType"));

            String vnfName = text(execution, "vnfName");
            if ("".equals(vnfName) || "null".equals(vnfName)) {
                AAIResourcesClient client = new AAIResourcesClient();
                if (client.exists(vnfUri(text(execution, "vnfId")))) {
                    exceptionUtil.buildWorkflowException(execution, 5000, "Generic Vnf Already Exist.");
                }
            }
            execution.setVariable("DoCVNF_vnfName", vnfName);
            execution.setVariable("DoCVNF_serviceId", text(execution, "productFamilyId"));

            String source = "VID";
            execution.setVariable("DoCVNF_source", source);
            rollback.put(VNF_ROLLBACK, "source", source);
            execution.setVariable("DoCVNF_suppressRollback", text(execution, "disableRollback"));
            execution.setVariable("DoCVNF_modelInvariantId", JsonUtils.getJsonValue(model, "modelInvariantUuid"));
            execution.setVariable("DoCVNF_modelVersionId",
                    Objects.toString(JsonUtils.getJsonValue(model, "modelUuid"), ""));
            execution.setVariable("DoCVNF_modelVersion", JsonUtils.getJsonValue(model, "modelVersion"));
            execution.setVariable("DoCVNF_modelName", JsonUtils.getJsonValue(model, "modelName"));
            execution.setVariable("DoCVNF_modelCustomizationId",
                    Objects.toString(JsonUtils.getJsonValue(model, "modelCustomizationUuid"), ""));

            String cloudSiteId = text(execution, "lcpCloudRegionId");
            execution.setVariable("DoCVNF_cloudSiteId", cloudSiteId);
            rollback.put(VNF_ROLLBACK, "cloudSiteId", cloudSiteId);
            String tenantId = text(execution, "tenantId");
            execution.setVariable("DoCVNF_tenantId", tenantId);
            rollback.put(VNF_ROLLBACK, "tenantId", tenantId);
            execution.setVariable("DoCVNF_globalSubscriberId",
                    Objects.toString(execution.getVariable("globalSubscriberId"), ""));
            execution.setVariable("DoCVNF_sdncVersion", Objects.toString(execution.getVariable("sdncVersion"), "1702"));

            String requestInfo = ("<request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "\t\t\t\t\t<request-id>%s</request-id>\n" + "\t\t\t\t\t<action>CREATE</action>\n"
                    + "\t\t\t\t\t<source>%s</source>\n" + "\t\t\t\t   </request-info>")
                            .formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source));
            execution.setVariable("DoCVNF_requestInfo", requestInfo);
            execution.setVariable("DoCVNF_orchStatus", "Created");
            execution.setVariable("DoCVNF_equipmentRole", " ");

            String id = text(execution, "testVnfId");
            if (isBlank(id)) {
                id = text(execution, "vnfId");
            }
            execution.setVariable("DoCVNF_vnfId", isBlank(id) ? UUID.randomUUID().toString() : id);
            execution.setVariable("DoCVNF_type", "generic-vnf");
            execution.setVariable("GENGS_type", "service-instance");

            String callback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (callback == null || callback.trim().isEmpty()) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2000,
                        "Required variable 'mso.workflow.sdncadapter.callback' is missing");
            }
            execution.setVariable("DoCVNF_sdncCallbackUrl", callback);
            rollback.put(VNF_ROLLBACK, "sdncCallbackUrl", callback);

            VnfResource resource = (VnfResource) execution.getVariable("vnfResourceDecomposition");
            execution.setVariable("DoCVNF_nfRole", resource.getNfRole());
            execution.setVariable("DoCVNF_nfNamingCode", resource.getNfNamingCode());
            execution.setVariable("DoCVNF_nfType", resource.getNfType());
            execution.setVariable("DoCVNF_nfFunction", resource.getNfFunction());

            updateHoming(execution, serviceInstanceId, rollback);
            rollback.put(VNF_ROLLBACK, "rollbackSDNCAssign", "false");
            rollback.put(VNF_ROLLBACK, "rollbackSDNCActivate", "false");
            rollback.put(VNF_ROLLBACK, "rollbackVnfCreate", "false");
            execution.setVariable("rollbackData", rollback);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            fail(execution, 2500, "Internal Error - Occured in DoCreateVnf PreProcessRequest", ex);
        }
    }

    private void updateHoming(DelegateExecution execution, String serviceInstanceId, RollbackData rollback) {
        try {
            HomingInstance homing = oofInfraUtils.getHomingInstance(serviceInstanceId, execution);
            if (homing != null) {
                String region = homing.getCloudRegionId();
                execution.setVariable("DoCVNF_cloudSiteId", region);
                rollback.put(VNF_ROLLBACK, "cloudSiteId", region);
            }
        } catch (Exception ex) {
            logger.debug("Could not find homing information for service instance {}", serviceInstanceId, ex);
        }
    }

    public void getServiceInstance(DelegateExecution execution) {
        try {
            String id = text(execution, "DoCVNF_serviceInstanceId");
            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(id));
            if (client.exists(uri)) {
                Map<String, String> keys = uri.getURIKeys();
                execution.setVariable("globalCustomerId", keys.get(Types.CUSTOMER.getUriParams().globalCustomerId));
                execution.setVariable("serviceType", keys.get(Types.SERVICE_SUBSCRIPTION.getUriParams().serviceType));
                execution.setVariable("GENGS_siResourceLink", uri.build().toString());
            } else {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Service instance was not found in aai");
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            fail(execution, 7000, "Exception in getServiceInstance. " + ex.getMessage(), ex);
        }
    }

    public void createGenericVnf(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String vnfId = enforced(execution, "DoCVNF_vnfId");
            Map<String, String> payload = new LinkedHashMap<>();
            payload.put("vnf-id", vnfId);
            payload.put("vnf-name", enforced(execution, "DoCVNF_vnfName"));
            payload.put("service-id", enforced(execution, "DoCVNF_serviceId"));
            payload.put("vnf-type", enforced(execution, "DoCVNF_vnfType"));
            payload.put("prov-status", "PREPROV");
            payload.put("orchestration-status", enforced(execution, "DoCVNF_orchStatus"));
            payload.put("model-invariant-id", enforced(execution, "DoCVNF_modelInvariantId"));
            payload.put("model-version-id", enforced(execution, "DoCVNF_modelVersionId"));
            payload.put("model-customization-id", enforced(execution, "DoCVNF_modelCustomizationId"));
            payload.put("nf-type", enforced(execution, "DoCVNF_nfType"));
            payload.put("nf-role", enforced(execution, "DoCVNF_nfRole"));
            payload.put("nf-function", enforced(execution, "DoCVNF_nfFunction"));
            payload.put("nf-naming-code", enforced(execution, "DoCVNF_nfNamingCode"));

            String serviceInstanceId = enforced(execution, "DoCVNF_serviceInstanceId");
            String subscriber = text(execution, "globalCustomerId");
            String serviceType = text(execution, "serviceType");
            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = vnfUri(vnfId);
            client.create(uri, payload);
            AAIResourceUri service = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(subscriber).serviceSubscription(serviceType).serviceInstance(serviceInstanceId));
            client.connect(uri, service);
        } catch (Exception ex) {
            fail(execution, 2500, "Internal Error - Occured in DoCreateVnf CreateGenericVnf Process", ex);
        }
    }

    private static AAIResourceUri vnfUri(String id) {
        return AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(id));
    }

    public void postProcessCreateGenericVnf(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            RollbackData rollback = rollbackData(execution);
            rollback.put(VNF_ROLLBACK, "vnfId", text(execution, "DoCVNF_vnfId"));
            rollback.put(VNF_ROLLBACK, "rollbackVnfCreate", "true");
            execution.setVariable("rollbackData", rollback);
        } catch (Exception ex) {
            fail(execution, 2500, "Internal Error - Occured in DoCreateVnf PostProcessCreateGenericVnf Process", ex);
        }
    }

    public void preProcessSDNCAssignRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        String id = text(execution, "DoCVNF_serviceInstanceId");
        try {
            String request = buildSDNCRequest(execution, id, "assign");
            execution.setVariable("DoCVNF_assignSDNCRequest", utils.formatXml(request));
        } catch (Exception ex) {
            fail(execution, 1002, "Error Occurred during preProcessSDNCAssignRequest Method:\n" + ex.getMessage(), ex);
        }
    }

    public void preProcessSDNCActivateRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String request = buildSDNCRequest(execution, text(execution, "DoCVNF_serviceInstanceId"), "activate");
            execution.setVariable("DoCVNF_activateSDNCRequest", request);
        } catch (Exception ex) {
            fail(execution, 1002, "Error Occured during  preProcessSDNCActivateRequest Method:\n" + ex.getMessage(),
                    ex);
        }
    }

    public String buildSDNCRequest(DelegateExecution execution, String instanceId, String action) {
        String id = requestId(execution, "DoCVNF_requestId");
        Object vnfName = execution.getVariable("DoCVNF_vnfName");
        String vnfNameXml = vnfName == null ? "" : ("<vnf-name>" + MsoUtils.xmlEscape(vnfName) + "</vnf-name>");
        String serviceModel = sdncAdapterUtils.modelInfoToEcompModelInformation(text(execution, "serviceModelInfo"));
        String vnfModel = sdncAdapterUtils.modelInfoToEcompModelInformation(text(execution, "vnfModelInfo"));
        if (Boolean.TRUE.equals(execution.getVariable("DoCVNF_vnfParamsExistFlag"))) {
            // The previous path called buildSDNCParamsXml, which has no implementation.
            throw new IllegalStateException("buildSDNCParamsXml is unavailable");
        }
        String serviceId = escaped(execution, "DoCVNF_serviceId");
        return ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                + "\t   <sdncadapter:RequestHeader>\n" + "\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                + "\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                + "\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                + "\t\t\t\t<sdncadapter:SvcOperation>vnf-topology-operation</sdncadapter:SvcOperation>\n"
                + "\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                + "\t\t\t\t<sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                + "\t\t</sdncadapter:RequestHeader>\n" + "\t<sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t<request-information>\n" + "\t\t\t<request-id>%s</request-id>\n"
                + "\t\t\t<request-action>CreateVnfInstance</request-action>\n" + "\t\t\t<source>%s</source>\n"
                + "\t\t\t<notification-url/>\n" + "\t\t\t<order-number/>\n" + "\t\t\t<order-version/>\n"
                + "\t\t</request-information>\n" + "\t\t<service-information>\n" + "\t\t\t<service-id>%s</service-id>\n"
                + "\t\t\t<subscription-service-type>%s</subscription-service-type>\n" + "\t\t\t%s\n"
                + "\t\t\t<service-instance-id>%s</service-instance-id>\n"
                + "\t\t\t<global-customer-id>%s</global-customer-id>\n" + "\t\t</service-information>\n"
                + "\t\t<vnf-information>\n" + "\t\t\t<vnf-id>%s</vnf-id>\n" + "\t\t\t<vnf-type>%s</vnf-type>\n"
                + "\t\t\t%s\n" + "\t\t</vnf-information>\n" + "\t\t<vnf-request-input>\n" + "\t\t\t%s\n"
                + "\t\t\t<tenant>%s</tenant>\n" + "\t\t\t<aic-cloud-region>%s</aic-cloud-region>\n" + "\t\t\t%s\n"
                + "\t\t</vnf-request-input>\n" + "\t</sdncadapterworkflow:SDNCRequestData>\n"
                + "\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(MsoUtils.xmlEscape(id),
                        MsoUtils.xmlEscape(instanceId), MsoUtils.xmlEscape(action),
                        escaped(execution, "DoCVNF_sdncCallbackUrl"), escaped(execution, "DoCVNF_requestId"),
                        escaped(execution, "DoCVNF_source"), serviceId, serviceId, serviceModel,
                        MsoUtils.xmlEscape(instanceId), escaped(execution, "DoCVNF_globalSubscriberId"),
                        escaped(execution, "DoCVNF_vnfId"), escaped(execution, "DoCVNF_vnfType"), vnfModel, vnfNameXml,
                        escaped(execution, "DoCVNF_tenantId"), escaped(execution, "DoCVNF_cloudSiteId"), "");
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        execution.setVariable("prefix", prefix);
        WorkflowException workflowError = (WorkflowException) execution.getVariable("WorkflowException");
        boolean successful = truthy(execution.getVariable("SDNCA_SuccessIndicator"));
        new SDNCAdapterUtils().validateSDNCResponse(execution, response, workflowError, successful);
        if (!Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
            throw new BpmnError("MSOWorkflowException");
        }

        if ("get".equals(method)) {
            String topology = text(execution, "DoCVNF_getSDNCAdapterResponse");
            Object content = utils.getNodeXml(topology, "response-data");
            String vnfName = Objects.toString(utils.getNodeText(content, "vnf-name"), null);
            execution.setVariable("vnfName", vnfName);
            execution.setVariable("DoCVNF_vnfName", vnfName);
        }
        RollbackData rollback = rollbackData(execution);
        if ("assign".equals(method)) {
            rollback.put(VNF_ROLLBACK, "rollbackSDNCAssign", "true");
        } else if ("activate".equals(method)) {
            rollback.put(VNF_ROLLBACK, "rollbackSDNCActivate", "true");
        }
        execution.setVariable("rollbackData", rollback);
    }

    public void preProcessSDNCGetRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String instanceId = text(execution, "DoCVNF_serviceInstanceId");
            String id = requestId(execution, "mso-request-id");
            Object callback = execution.getVariable("DoCVFM_sdncCallbackUrl");
            Object vnfId = execution.getVariable("DCVFM_vnfId");
            Object target = instanceId == null || instanceId.isEmpty() ? vnfId : instanceId;
            String response = text(execution, "DoCVNF_assignSDNCAdapterResponse");
            Object data = utils.getNodeXml(response, "response-data");
            Object operation = utils.getNodeText(data, "object-path");

            // Allow time for SDNC replication between assign and get.
            Thread.sleep(5000);
            String request =
                    ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                            + "\t\t\t\t\t<sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                            + "\t\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                            + "\t\t\t\t\t<sdncadapter:SvcAction>query</sdncadapter:SvcAction>\n"
                            + "\t\t\t\t\t<sdncadapter:SvcOperation>%s</sdncadapter:SvcOperation>\n"
                            + "\t\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                            + "\t\t\t\t\t<sdncadapter:MsoAction>vfmodule</sdncadapter:MsoAction>\n"
                            + "\t\t\t\t</sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t\t<sdncadapterworkflow:SDNCRequestData></sdncadapterworkflow:SDNCRequestData>\n"
                            + "\t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(
                                    MsoUtils.xmlEscape(id), MsoUtils.xmlEscape(target), MsoUtils.xmlEscape(operation),
                                    MsoUtils.xmlEscape(callback));
            execution.setVariable("DoCVNF_getSDNCRequest", request);
        } catch (Exception ex) {
            fail(execution, 1002, "Error Occured during prepareProvision Method:\n" + ex.getMessage(), ex);
        }
    }

    public void prepUpdateAAIGenericVnf(DelegateExecution execution) {
        try {
            String request = ("\n" + "\t\t\t\t\t<UpdateAAIGenericVnfRequest>\n" + "\t\t\t\t\t\t<vnf-id>%s</vnf-id>\n"
                    + "\t\t\t\t\t\t<orchestration-status>Active</orchestration-status>\n"
                    + "\t\t\t\t\t</UpdateAAIGenericVnfRequest>\n" + "\t\t\t\t")
                            .formatted(escaped(execution, "DoCVNF_vnfId"));
            execution.setVariable("DoCVNF_updateAAIGenericVnfRequest", utils.formatXml(request));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            fail(execution, 1002, "Error in prepUpdateAAIGenericVnf(): " + ex.getMessage(), ex);
        }
    }

    private void fail(DelegateExecution execution, int code, String message, Exception cause) {
        logger.debug(message, cause);
        exceptionUtil.buildAndThrowWorkflowException(execution, code, message);
    }

    private static String requestId(DelegateExecution execution, String fallbackVariable) {
        String id = text(execution, "testReqId");
        return id == null ? execution.getVariable(fallbackVariable) + "-" + System.currentTimeMillis() : id;
    }

    private static RollbackData rollbackData(DelegateExecution execution) {
        return (RollbackData) execution.getVariable("rollbackData");
    }

    private static String enforced(DelegateExecution execution, String name) {
        Object value = execution.getVariable(name);
        return truthy(value) ? value.toString() : "";
    }

    private static boolean truthy(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof CharSequence) {
            return ((CharSequence) value).length() > 0;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0;
        }
        return value != null;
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

    public SDNCAdapterUtils getSdncAdapterUtils() {
        return sdncAdapterUtils;
    }

    public void setSdncAdapterUtils(SDNCAdapterUtils sdncAdapterUtils) {
        this.sdncAdapterUtils = sdncAdapterUtils;
    }

    public OofInfraUtils getOofInfraUtils() {
        return oofInfraUtils;
    }

    public void setOofInfraUtils(OofInfraUtils oofInfraUtils) {
        this.oofInfraUtils = oofInfraUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnf().preProcessRequest(execution);
        }
    }

    public static final class CreateGenericVnf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnf().createGenericVnf(execution);
        }
    }

    public static final class PreProcessSDNCAssignRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnf().preProcessSDNCAssignRequest(execution);
        }
    }

    public static final class ValidateAssignment implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnf().validateSDNCResponse(execution, text(execution, "DoCVNF_assignSDNCAdapterResponse"),
                    "assign");
        }
    }

    public static final class PreProcessSDNCActivateRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnf().preProcessSDNCActivateRequest(execution);
        }
    }

    public static final class ValidateActivation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnf().validateSDNCResponse(execution, text(execution, "DoCVNF_assignSDNCAdapterResponse"),
                    "activate");
        }
    }

    public static final class PostProcessCreateGenericVnf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnf().postProcessCreateGenericVnf(execution);
        }
    }

    public static final class PreProcessSDNCGetRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnf().preProcessSDNCGetRequest(execution);
        }
    }

    public static final class ValidateGet implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnf().validateSDNCResponse(execution, text(execution, "DoCVNF_getSDNCAdapterResponse"), "get");
        }
    }

    public static final class PrepUpdateAAIGenericVnf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnf().prepUpdateAAIGenericVnf(execution);
        }
    }

    public static final class GetServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnf().getServiceInstance(execution);
        }
    }
}
