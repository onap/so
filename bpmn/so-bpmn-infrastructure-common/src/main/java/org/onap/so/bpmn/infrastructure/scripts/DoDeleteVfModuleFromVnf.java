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
import groovy.util.Node;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.NetworkPolicies;
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.aai.domain.yang.VfModule;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.common.scripts.VfModuleBase;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoDeleteVfModuleFromVnf extends VfModuleBase {
    private static final Logger logger = LoggerFactory.getLogger(DoDeleteVfModuleFromVnf.class);
    private static final String DEACTIVATE_RESPONSE = "DDVMFV_deactivateSDNCAdapterResponse";
    private static final String NETWORK_POLICY_FQDNS = "DDVFMV_contrailNetworkPolicyFqdnList";

    private String prefix = "DDVFMV_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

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

    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        execution.setVariable(NETWORK_POLICY_FQDNS, null);
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        initProcessVariables(execution);
        try {
            String requestId = value(execution, "msoRequestId");
            execution.setVariable("mso-request-id", requestId);
            execution.setVariable("requestId", requestId);
            execution.setVariable("cloudSiteId", value(execution, "lcpCloudRegionId"));
            execution.setVariable("cloudOwner", value(execution, "cloudOwner"));
            execution.setVariable("source", "VID");
            execution.setVariable("isVidRequest", "true");
            execution.setVariable("srvInstId", "");
            execution.setVariable("serviceId", "");
            String serviceInstanceId = value(execution, "serviceInstanceId");
            execution.setVariable(prefix + "serviceInstanceIdToSdnc",
                    serviceInstanceId == null || serviceInstanceId.isEmpty() ? value(execution, "vfModuleId")
                            : serviceInstanceId);
            execution.setVariable(prefix + "sdncVersion",
                    Objects.toString(execution.getVariable("sdncVersion"), "1707"));
            String callback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (callback == null || callback.trim().isEmpty()) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2000,
                        "Required variable 'mso.workflow.sdncadapter.callback' is missing");
            }
            execution.setVariable("sdncCallbackUrl", callback);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception exception) {
            logger.debug("Error in preProcessRequest", exception);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2000,
                    "Internal Error encountered in PreProcess method!");
        }
    }

    public void queryAAIForVfModule(DelegateExecution execution) {
        try {
            String vnfId = value(execution, "vnfId");
            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId)).depth(Depth.ONE);
            try {
                Optional<GenericVnf> genericVnf = getAAIClient().get(GenericVnf.class, uri);
                if (genericVnf.isPresent()) {
                    execution.setVariable("DDVMFV_getVnfResponseCode", 200);
                    execution.setVariable("DDVMFV_getVnfResponse", genericVnf.get());
                } else {
                    execution.setVariable("DDVMFV_getVnfResponseCode", 404);
                    execution.setVariable("DDVMFV_getVnfResponse", "Generic Vnf not found!");
                }
            } catch (Exception exception) {
                logger.debug("Exception occurred while executing AAI GET", exception);
                execution.setVariable("DDVMFV_getVnfResponseCode", 500);
                execution.setVariable("DDVFMV_getVnfResponse", "AAI GET Failed:" + exception.getMessage());
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception exception) {
            fail(execution, "Error in queryAAIForVfModule(): ", exception);
        }
    }

    public void validateVfModule(DelegateExecution execution) {
        try {
            GenericVnf genericVnf = (GenericVnf) execution.getVariable("DDVMFV_getVnfResponse");
            String vnfId = value(execution, "_vnfId");
            Object vfModuleId = execution.getVariable("vfModuleId");
            List<VfModule> modules =
                    genericVnf.getVfModules() == null ? List.of() : genericVnf.getVfModules().getVfModule();
            Optional<VfModule> selected =
                    modules.stream().filter(module -> Objects.equals(module.getVfModuleId(), vfModuleId)).findFirst();
            if (selected.isEmpty()) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                        "VF Module '" + vfModuleId + "' does not exist in Generic VNF '" + vnfId + "'");
                return;
            }

            VfModule module = selected.get();
            if (Boolean.TRUE.equals(module.isIsBaseVfModule()) && modules.size() != 1) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                        "Cannot delete VF Module '" + vfModuleId
                                + "'since it is the base VF Module and it's not the only VF Module in Generic VNF '"
                                + vnfId + "'");
            }
            execution.setVariable("DDVMFV_heatStackId", module.getHeatStackId());
        } catch (BpmnError error) {
            throw error;
        } catch (Exception exception) {
            fail(execution, "Error in validateVfModule(): ", exception);
        }
    }

    public void preProcessSDNCDeactivateRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String request = buildSDNCRequest(execution, value(execution, "serviceInstanceId"), "deactivate");
            execution.setVariable("DDVMFV_deactivateSDNCRequest", utils.formatXml(request));
        } catch (Exception exception) {
            fail(execution, "Error Occurred during preProcessSDNCDeactivateRequest Method:\n", exception);
        }
    }

    public void preProcessSDNCUnassignRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String request = buildSDNCRequest(execution, value(execution, "serviceInstanceId"), "unassign");
            execution.setVariable("DDVMFV_unassignSDNCRequest", request);
        } catch (Exception exception) {
            fail(execution, "Error Occured during  preProcessSDNCUnassignRequest Method:\n", exception);
        }
    }

    public String buildSDNCRequest(DelegateExecution execution, String serviceInstanceId, String action) {
        String uuid = value(execution, "testReqId");
        String requestId = value(execution, "msoRequestId");
        if (uuid == null) {
            uuid = requestId + "-" + System.currentTimeMillis();
        }
        return ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                + "\t   <sdncadapter:RequestHeader>\n" + "\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                + "\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                + "\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                + "\t\t\t\t<sdncadapter:SvcOperation>vf-module-topology-operation</sdncadapter:SvcOperation>\n"
                + "\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                + "\t\t\t\t<sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                + "\t\t</sdncadapter:RequestHeader>\n" + "\t<sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t<request-information>\n" + "\t\t\t<request-id>%s</request-id>\n"
                + "\t\t\t<request-action>DeleteVfModuleInstance</request-action>\n" + "\t\t\t<source>%s</source>\n"
                + "\t\t\t<notification-url/>\n" + "\t\t\t<order-number/>\n" + "\t\t\t<order-version/>\n"
                + "\t\t</request-information>\n" + "\t\t<service-information>\n" + "\t\t\t<service-id/>\n"
                + "\t\t\t<subscription-service-type/>\n" + "\t\t\t<service-instance-id>%s</service-instance-id>\n"
                + "\t\t\t<global-customer-id/>\n" + "\t\t</service-information>\n" + "\t\t<vnf-information>\n"
                + "\t\t\t<vnf-id>%s</vnf-id>\n" + "\t\t\t<vnf-type/>\n" + "\t\t</vnf-information>\n"
                + "\t\t<vf-module-information>\n" + "\t\t\t<vf-module-id>%s</vf-module-id>\n"
                + "\t\t</vf-module-information>\n" + "\t\t<vf-module-request-input/>\n"
                + "\t</sdncadapterworkflow:SDNCRequestData>\n" + "\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>")
                        .formatted(MsoUtils.xmlEscape(uuid), MsoUtils.xmlEscape(serviceInstanceId),
                                MsoUtils.xmlEscape(action), escape(execution, "sdncCallbackUrl"),
                                MsoUtils.xmlEscape(requestId), escape(execution, "source"),
                                escape(execution, "serviceInstanceId"), escape(execution, "vnfId"),
                                escape(execution, "vfModuleId"));
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        execution.setVariable("prefix", prefix);
        WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
        boolean successful = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));
        new SDNCAdapterUtils().validateSDNCResponse(execution, response, workflowException, successful);
        if (!Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
            logger.debug("Received a bad response from SDNC Adapter for {} call", method);
            throw new BpmnError("MSOWorkflowException");
        }
    }

    public void prepVNFAdapterRequest(DelegateExecution execution) {
        String originalRequestId = value(execution, "requestId");
        String messageId = originalRequestId + "-" + System.currentTimeMillis();
        String notificationUrl = createCallbackURL(execution, "VNFAResponse", messageId);
        if ("true".equals(UrnPropertiesReader.getVariable("mso.use.qualified.host", execution))) {
            notificationUrl = utils.getQualifiedHostNameForCallback(notificationUrl);
        }

        String request = ("\n" + "\t\t\t<deleteVfModuleRequest>\n" + "\t\t\t    <cloudSiteId>%s</cloudSiteId>\n"
                + "\t\t\t    <cloudOwner>%s</cloudOwner>\n" + "\t\t\t    <tenantId>%s</tenantId>\n"
                + "\t\t\t    <vnfId>%s</vnfId>\n" + "\t\t\t    <vfModuleId>%s</vfModuleId>\n"
                + "\t\t\t    <vfModuleStackId>%s</vfModuleStackId>\n" + "\t\t\t    <skipAAI>true</skipAAI>\n"
                + "\t\t\t    <msoRequest>\n" + "\t\t\t        <requestId>%s</requestId>\n"
                + "\t\t\t        <serviceInstanceId>%s</serviceInstanceId>\n" + "\t\t\t    </msoRequest>\n"
                + "\t\t\t    <messageId>%s</messageId>\n" + "\t\t\t    <notificationUrl>%s</notificationUrl>\n"
                + "\t\t\t</deleteVfModuleRequest>\n" + "\t\t\t").formatted(escape(execution, "cloudSiteId"),
                        escape(execution, "cloudOwner"), escape(execution, "tenantId"), escape(execution, "vnfId"),
                        escape(execution, "vfModuleId"), escape(execution, "DDVMFV_heatStackId"),
                        MsoUtils.xmlEscape(originalRequestId), escape(execution, "serviceInstanceId"),
                        MsoUtils.xmlEscape(messageId), MsoUtils.xmlEscape(notificationUrl));
        execution.setVariable("vnfAdapterTaskRequest", request);
    }

    public void handleDoDeleteVfModuleFailure(DelegateExecution execution) {
        String response = value(execution, "DDVFMV_deleteGenericVnfResponse");
        logger.error("AAI error occurred deleting the Generic Vnf: {}", response);
        execution.setVariable("WorkflowException", new WorkflowException(getProcessKey(execution), 5000, response));
    }

    public void postProcessVNFAdapterRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String response = value(execution, "DDVMFV_doDeleteVfModuleResponse");
            if (response == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Empty response from VNF Adapter");
                return;
            }
            if (!response.contains("deleteVfModuleResponse")) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "VNF Adapter Error");
                return;
            }
            execution.setVariable("DDVFMV_vnfVfModuleDeleteCompleted", true);
            saveAdapterOutputs(execution, response);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception exception) {
            logger.debug("Internal Error Occured in PostProcess Method", exception);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Internal Error Occured in PostProcess Method");
        }
    }

    private void saveAdapterOutputs(DelegateExecution execution, String response) {
        String output = (String) utils.getNodeXml(response, "vfModuleOutputs");
        if (isBlank(output)) {
            return;
        }
        String entries = utils.removeXmlNamespaces(output);
        List<String> policyFqdns = new ArrayList<>();
        for (Object entry : (List<?>) utils.getMultNodeObjects(entries, "entry")) {
            Node node = (Node) entry;
            String key = utils.getChildNodeText(node, "key");
            if (key == null) {
                continue;
            }
            if (key.endsWith("contrail_network_policy_fqdn")) {
                policyFqdns.add(utils.getChildNodeText(node, "value"));
            } else if ("oam_management_v4_address".equals(key)) {
                execution.setVariable(prefix + "oamManagementV4Address", utils.getChildNodeText(node, "value"));
            } else if ("oam_management_v6_address".equals(key)) {
                execution.setVariable(prefix + "oamManagementV6Address", utils.getChildNodeText(node, "value"));
            }
        }
        if (!policyFqdns.isEmpty()) {
            execution.setVariable(NETWORK_POLICY_FQDNS, policyFqdns);
        }
    }

    public void deleteNetworkPoliciesFromAAI(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            List<?> fqdns = (List<?>) execution.getVariable(NETWORK_POLICY_FQDNS);
            if (fqdns == null) {
                return;
            }
            execution.setVariable("DDVFMV_networkPolicyFqdnCount", fqdns.size());
            for (Object fqdn : fqdns) {
                deleteNetworkPolicy(execution, Objects.toString(fqdn, null));
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception exception) {
            String message = "Bpmn error encountered in DoDeletVfModule flow. deleteNetworkPoliciesFromAAI() - "
                    + exception.getMessage();
            logger.debug(message, exception);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    private void deleteNetworkPolicy(DelegateExecution execution, String fqdn) {
        AAIPluralResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkPolicies());
        uri.queryParam("network-policy-fqdn", fqdn);
        try {
            Optional<NetworkPolicies> policies = getAAIClient().get(NetworkPolicies.class, uri);
            if (policies.isEmpty() || policies.get().getNetworkPolicy().isEmpty()) {
                execution.setVariable("DCVFM_aaiQueryNetworkPolicyByFqdnReturnCode", 404);
                return;
            }
            NetworkPolicy policy = policies.get().getNetworkPolicy().get(0);
            execution.setVariable("DCVFM_aaiQueryNetworkPolicyByFqdnReturnCode", 200);
            try {
                AAIResourceUri deleteUri = AAIUriFactory
                        .createResourceUri(AAIFluentTypeBuilder.network().networkPolicy(policy.getNetworkPolicyId()));
                getAAIClient().delete(deleteUri);
                execution.setVariable("DDVFMV_aaiDeleteNetworkPolicyReturnCode", 200);
            } catch (Exception exception) {
                String message = "Unable to delete network-policy to AAI deleteNetworkPoliciesFromAAI - "
                        + exception.getMessage();
                logger.debug(message, exception);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, message);
            }
        } catch (Exception exception) {
            String message = "Unexpected Response from deleteNetworkPoliciesFromAAI - " + exception.getMessage();
            logger.debug(message, exception);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, message);
        }
    }

    public void prepDeleteAAIVfModule(DelegateExecution execution) {
        String request = ("<DeleteAAIVfModuleRequest>\n" + "\t\t\t\t\t\t\t\t<vnf-id>%s</vnf-id>\n"
                + "\t\t\t\t\t\t\t\t<vf-module-id>%s</vf-module-id>\n" + "\t\t\t\t\t\t\t</DeleteAAIVfModuleRequest>")
                        .formatted(escape(execution, "vnfId"), escape(execution, "vfModuleId"));
        execution.setVariable("DeleteAAIVfModuleRequest", request);
    }

    private void fail(DelegateExecution execution, String message, Exception exception) {
        logger.debug(message, exception);
        exceptionUtil.buildAndThrowWorkflowException(execution, 1002, message + exception.getMessage());
    }

    private static String value(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static String escape(DelegateExecution execution, String name) {
        return MsoUtils.xmlEscape(value(execution, name));
    }


    public static final class PrepVNFAdapterRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVfModuleFromVnf().prepVNFAdapterRequest(execution);
        }
    }


    public static final class PreProcessSDNCUnassignRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVfModuleFromVnf().preProcessSDNCUnassignRequest(execution);
        }
    }


    public static final class ValidateUnassign implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            // The original unassign task validates the saved deactivation response.
            new DoDeleteVfModuleFromVnf().validateSDNCResponse(execution, value(execution, DEACTIVATE_RESPONSE),
                    "unassign");
        }
    }


    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVfModuleFromVnf().preProcessRequest(execution);
        }
    }


    public static final class DeleteNetworkPoliciesFromAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVfModuleFromVnf().deleteNetworkPoliciesFromAAI(execution);
        }
    }


    public static final class PostProcessVNFAdapterRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVfModuleFromVnf().postProcessVNFAdapterRequest(execution);
        }
    }


    public static final class PreProcessSDNCDeactivateRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVfModuleFromVnf().preProcessSDNCDeactivateRequest(execution);
        }
    }


    public static final class ValidateDeactivate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVfModuleFromVnf().validateSDNCResponse(execution, value(execution, DEACTIVATE_RESPONSE),
                    "deactivate");
        }
    }


    public static final class QueryAAIForVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVfModuleFromVnf().queryAAIForVfModule(execution);
        }
    }


    public static final class ValidateVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVfModuleFromVnf().validateVfModule(execution);
        }
    }


    public static final class PrepDeleteAAIVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVfModuleFromVnf().prepDeleteAAIVfModule(execution);
        }
    }
}
