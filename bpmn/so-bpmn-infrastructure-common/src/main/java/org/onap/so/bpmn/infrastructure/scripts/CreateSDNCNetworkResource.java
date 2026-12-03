/*-
 * ============LICENSE_START=======================================================
 * OPENECOMP - SO
 * ================================================================================
 * Copyright (C) 2018 Huawei Technologies Co., Ltd. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONObject;
import org.json.XML;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aai.domain.yang.ServiceInstances;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.common.recipe.ResourceInput;
import org.onap.so.bpmn.common.resource.ResourceRequestBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/** Prepares SDNC network creation and operation status requests. */
public class CreateSDNCNetworkResource extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(CreateSDNCNetworkResource.class);
    private String prefix = "CRESDNCRES_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private MsoUtils msoUtils = new MsoUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {

        logger.info(" ***** Started preProcessRequest *****");
        try {

            // get bpmn inputs from resource request.
            String requestId = Objects.toString(execution.getVariable("mso-request-id"), null);
            String requestAction = Objects.toString(execution.getVariable("requestAction"), null);
            logger.info("The requestAction is: " + requestAction);
            String recipeParamsFromRequest = Objects.toString(execution.getVariable("recipeParams"), null);
            logger.info("The recipeParams is: " + recipeParamsFromRequest);
            String resourceInput = Objects.toString(execution.getVariable("resourceInput"), null);
            logger.info("The resourceInput is: " + resourceInput);
            // Get ResourceInput Object
            ResourceInput resourceInputObj = ResourceRequestBuilder.getJsonObject(resourceInput, ResourceInput.class);
            execution.setVariable(prefix + "resourceInput", resourceInputObj.toString());

            // Deal with recipeParams
            String recipeParamsFromWf = Objects.toString(execution.getVariable("recipeParamXsd"), null);

            // For sdnc requestAction default is "createNetworkInstance"
            String operationType = "Network";
            if (!StringUtils.isBlank(recipeParamsFromRequest)) {
                // the operationType from worflow(first node) is second priority.
                operationType = jsonUtil.getJsonValue(recipeParamsFromRequest, "operationType");
            }
            if (!StringUtils.isBlank(recipeParamsFromWf)) {
                // the operationType from worflow(first node) is highest priority.
                operationType = jsonUtil.getJsonValue(recipeParamsFromWf, "operationType");
            }
            String operationTypeFromConfig = UrnPropertiesReader.getVariable(
                    "resource-config." + resourceInputObj.getResourceModelInfo().getModelName() + ".operation-type");
            if (StringUtils.isNotEmpty(operationTypeFromConfig)) {
                // highest priority if operation type configured
                operationType = operationTypeFromConfig;
            }

            String serviceAction = "create";
            String sdncRequestAction = StringUtils.capitalize(serviceAction) + operationType + "Instance";
            String isActivateRequired = UrnPropertiesReader.getVariable("resource-config."
                    + resourceInputObj.getResourceModelInfo().getModelName() + ".activation-required");
            execution.setVariable("isActivateRequired", isActivateRequired);

            execution.setVariable(prefix + "svcAction", serviceAction);
            execution.setVariable(prefix + "requestAction", sdncRequestAction);
            execution.setVariable(prefix + "serviceInstanceId", resourceInputObj.getServiceInstanceId());
            execution.setVariable("mso-request-id", requestId);
            execution.setVariable("mso-service-instance-id", resourceInputObj.getServiceInstanceId());
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public String customizeResourceParam(String networkInputParametersJson) {
        List<Map<String, Object>> paramList = new ArrayList<>();
        JSONObject jsonObject = new JSONObject(networkInputParametersJson);
        Iterator<String> iterator = jsonObject.keys();
        while (iterator.hasNext()) {
            String key = iterator.next();
            Map<String, Object> parameter = new HashMap<>();
            parameter.put("name", key);
            parameter.put("value", jsonObject.get(key));
            paramList.add(parameter);
        }
        Map<String, List<Map<String, Object>>> paramMap = new HashMap<>();
        paramMap.put("param", paramList);

        return new JSONObject(paramMap).toString();
    }

    /**
     * This method updates the resource input by collecting required info from AAI
     *
     * @param execution
     */
    public ResourceInput updateResourceInput(DelegateExecution execution) {
        ResourceInput resourceInputObj = ResourceRequestBuilder.getJsonObject(
                Objects.toString(execution.getVariable(prefix + "resourceInput"), null), ResourceInput.class);
        String modelName = resourceInputObj.getResourceModelInfo().getModelName();


        String resourceInputTmp = Objects.toString(execution.getVariable(prefix + "resourceInput"), null);
        String serInput = jsonUtil.getJsonValue(resourceInputTmp, "requestsInputs");

        String name = Objects.toString(modelName, "");
        if (name.contains("OLT") || name.contains("AccessConnectivity")) {
            // get the required properties and update in resource input

            String resourceInput = resourceInputObj.getResourceParameters();
            String incomingRequest = resourceInputObj.getRequestsInputs();
            String serviceParameters = JsonUtils.getJsonValue(incomingRequest, "service.parameters");
            String requestInputs = JsonUtils.getJsonValue(serviceParameters, "requestInputs");
            String cvlan = jsonUtil.getJsonValue(serInput, "service.parameters.requestInputs.cvlan");
            String svlan = jsonUtil.getJsonValue(serInput, "service.parameters.requestInputs.svlan");
            String remoteId = jsonUtil.getJsonValue(serInput,
                    "service.parameters.requestInputs.edgeinternetprofile_ip_remote_id");
            String manufacturer =
                    jsonUtil.getJsonValue(serInput, "service.parameters.requestInputs.ont_ont_manufacturer");
            String ontsn = jsonUtil.getJsonValue(serInput, "service.parameters.requestInputs.ont_ont_serial_num");

            String uResourceInput = jsonUtil.addJsonValue(resourceInput, "requestInputs.CVLAN", cvlan);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.SVLAN", svlan);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.remote_id", remoteId);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.manufacturer", manufacturer);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.ONTSN", ontsn);
            logger.debug("old resource input:" + resourceInputObj.toString());
            resourceInputObj.setResourceParameters(uResourceInput);
            execution.setVariable(prefix + "resourceInput", resourceInputObj.toString());
            logger.debug("new resource Input :" + resourceInputObj.toString());

        } else if (name.contains("EdgeInternetProfile") || name.contains("InternetProfile")) {
            // get the required properties and update in resource input
            String resourceInput = resourceInputObj.getResourceParameters();
            String incomingRequest = resourceInputObj.getRequestsInputs();
            String serviceParameters = JsonUtils.getJsonValue(incomingRequest, "service.parameters");
            String requestInputs = JsonUtils.getJsonValue(serviceParameters, "requestInputs");
            JSONObject inputParameters = new JSONObject(requestInputs);

            String cvlan = jsonUtil.getJsonValue(serInput, "service.parameters.requestInputs.cvlan");
            String svlan = jsonUtil.getJsonValue(serInput, "service.parameters.requestInputs.svlan");
            String manufacturer =
                    jsonUtil.getJsonValue(serInput, "service.parameters.requestInputs.ont_ont_manufacturer");
            String remoteId = jsonUtil.getJsonValue(serInput,
                    "service.parameters.requestInputs.edgeinternetprofile_ip_remote_id");
            String ontsn = jsonUtil.getJsonValue(serInput, "service.parameters.requestInputs.ont_ont_serial_num");
            String serviceType = jsonUtil.getJsonValue(serInput,
                    "service.parameters.requestInputs.edgeinternetprofile_ip_service_type");
            String macAddr = jsonUtil.getJsonValue(serInput,
                    "service.parameters.requestInputs.edgeinternetprofile_ip_rg_mac_addr");
            String upStream = jsonUtil.getJsonValue(serInput,
                    "service.parameters.requestInputs.edgeinternetprofile_ip_upstream_speed");
            String downStream = jsonUtil.getJsonValue(serInput,
                    "service.parameters.requestInputs.edgeinternetprofile_ip_downstream_speed");

            String uResourceInput = jsonUtil.addJsonValue(resourceInput, "requestInputs.c_vlan", cvlan);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.s_vlan", svlan);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.manufacturer", manufacturer);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.ip_remote_id", remoteId);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.ont_sn", ontsn);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.ip_service_type", serviceType);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.ip_rg_mac_addr", macAddr);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.ip_upstream_speed", upStream);
            uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.ip_downstream_speed", downStream);
            logger.debug("old resource input:" + resourceInputObj.toString());
            resourceInputObj.setResourceParameters(uResourceInput);
            execution.setVariable(prefix + "resourceInput", resourceInputObj.toString());
            logger.debug("new resource Input :" + resourceInputObj.toString());

        } else if (name.contains("SOTNConnectivity")) {
            String resourceInput = resourceInputObj.getResourceParameters();
            String incomingRequest = resourceInputObj.getRequestsInputs();
            String serviceParameters = JsonUtils.getJsonValue(incomingRequest, "service.parameters");
            String requestInputs = JsonUtils.getJsonValue(serviceParameters, "requestInputs");
            JSONObject inputParameters = new JSONObject(requestInputs);
            if (inputParameters.has("local-access-provider-id")) {
                String uResourceInput = jsonUtil.addJsonValue(resourceInput, "requestInputs.access-provider-id",
                        inputParameters.getString("local-access-provider-id"));
                uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.access-client-id",
                        inputParameters.getString("local-access-client-id"));
                uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.access-topology-id",
                        inputParameters.getString("local-access-topology-id"));
                uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.access-ltp-id",
                        inputParameters.getString("local-access-ltp-id"));
                uResourceInput = jsonUtil.addJsonValue(uResourceInput, "requestInputs.access-node-id",
                        inputParameters.getString("local-access-node-id"));
                resourceInputObj.setResourceParameters(uResourceInput);
                execution.setVariable(prefix + "resourceInput", resourceInputObj.toString());
            }

        } else if (name.contains("UNI")) {
            String resourceInput = resourceInputObj.getResourceParameters();
            String incomingRequest = resourceInputObj.getRequestsInputs();
            String serviceParameters = JsonUtils.getJsonValue(incomingRequest, "service.parameters");
            String requestInputs = JsonUtils.getJsonValue(serviceParameters, "requestInputs");
            JSONObject inputParameters = new JSONObject(requestInputs);
            String uResourceInput = jsonUtil.addJsonValue(resourceInput, "requestInputs.service-name",
                    inputParameters.getString("name"));
            resourceInputObj.setResourceParameters(uResourceInput);
            execution.setVariable(prefix + "resourceInput", resourceInputObj.toString());
            execution.setVariable("isAsyncRequired", "Yes");

        } else if (name.contains("sdwanvpnattachment") || name.contains("sotnvpnattachment")
                || name.contains("SOTN-Attachment")) {
            // fill attachment TP in networkInputParamJson
            String vpnName = StringUtils.containsIgnoreCase(modelName, "sotnvpnattachment")
                    ? "sotnvpnattachmentvf_sotncondition_sotnVpnName"
                    : (StringUtils.containsIgnoreCase(modelName, "SOTN-Attachment")
                            ? "elinesotnattachmentvf0_elinesotnattachmentvfc0_sotnVpnName"
                            : "sdwanvpnattachmentvf_sdwancondition_sdwanVpnName");
            fillAttachmentTPInfo(resourceInputObj, execution, vpnName);

        } else {
            // Special case for handling alloted resource types
            // in case name is different as expected
            if ("ALLOTTED_RESOURCE".equals(resourceInputObj.getResourceModelInfo().getModelType())) {
                String vpnName = modelName + "_sotnVpnName";
                fillAttachmentTPInfo(resourceInputObj, execution, vpnName);
            }

        }
        return resourceInputObj;
    }

    private void fillAttachmentTPInfo(ResourceInput resourceInputObj, DelegateExecution execution, String vpnName) {

        String parentServiceName = jsonUtil.getJsonValueForKey(resourceInputObj.getRequestsInputs(), vpnName);

        AAIResourcesClient client = new AAIResourcesClient();
        logger.info("sending request to resolve vpn-name:" + vpnName);
        var uri = AAIUriFactory.createNodesUri(Types.SERVICE_INSTANCES.getFragment())
                .queryParam("service-instance-name", parentServiceName);
        Optional<ServiceInstances> serviceInstancesOpt = client.get(ServiceInstances.class, uri);

        if (serviceInstancesOpt.isPresent()) {
            List<ServiceInstance> serviceInstanceList = serviceInstancesOpt.get().getServiceInstance();
            logger.info("response from aai:" + serviceInstanceList.toString());
            if (serviceInstanceList.size() > 0) {
                ServiceInstance si = serviceInstanceList.get(0);
                String parentServiceInstanceId = si.getServiceInstanceId();
                execution.setVariable("parentServiceInstanceId", parentServiceInstanceId);
                logger.info("setting parentService id:" + parentServiceInstanceId);
            } else {
                logger.error("No service instance found for given name.");
            }
        } else {
            logger.error("No nodes found with this name" + vpnName);
        }
    }

    /**
     * Pre Process the BPMN Flow Request
     * Includes:
     * generate the nsOperationKey
     * generate the nsParameters
     */
    public void prepareSDNCRequest (DelegateExecution execution) {
        logger.info(" ***** Started prepareSDNCRequest *****");

        try {
            // get variables
            String serviceAction = Objects.toString(execution.getVariable(prefix + "svcAction"), null);
            String sdncRequestAction = Objects.toString(execution.getVariable(prefix + "requestAction"), null);

            String parentServiceInstanceId = Objects.toString(execution.getVariable("parentServiceInstanceId"), null);
            String hdrRequestId = Objects.toString(execution.getVariable("mso-request-id"), null);
            String serviceInstanceId = Objects.toString(execution.getVariable(prefix + "serviceInstanceId"), null);
            String source = Objects.toString(execution.getVariable("source"), null);
            ResourceInput resourceInputObj = ResourceRequestBuilder.getJsonObject(Objects.toString(execution.getVariable(prefix + "resourceInput"), null), ResourceInput.class);
            String serviceType = resourceInputObj.getServiceType();
            String serviceModelInvariantUuid = resourceInputObj.getServiceModelInfo().getModelInvariantUuid();
            String serviceModelUuid = resourceInputObj.getServiceModelInfo().getModelUuid();
            String serviceModelVersion = resourceInputObj.getServiceModelInfo().getModelVersion();
            String serviceModelName = resourceInputObj.getServiceModelInfo().getModelName();
            String globalCustomerId = resourceInputObj.getGlobalSubscriberId();
            String modelInvariantUuid = resourceInputObj.getResourceModelInfo().getModelInvariantUuid();
            String modelCustomizationUuid = resourceInputObj.getResourceModelInfo().getModelCustomizationUuid();
            String modelUuid = resourceInputObj.getResourceModelInfo().getModelUuid();
            String modelName = resourceInputObj.getResourceModelInfo().getModelName();
            String modelVersion = resourceInputObj.getResourceModelInfo().getModelVersion();
            String resourceInputParameters = resourceInputObj.getResourceParameters();
            String networkInputParametersJson = jsonUtil.getJsonValue(resourceInputParameters, "requestInputs");
            //here convert json string to xml string
            String networkInputParameters = XML.toString(new JSONObject(customizeResourceParam(networkInputParametersJson)));
            // 1. prepare assign topology via SDNC Adapter SUBFLOW call
            String requestXml;

            String modelType = resourceInputObj.getResourceModelInfo().getModelType();

            switch (Objects.toString(modelType, "")) {
                case "VNF" :
					if(modelName.contains("UNI") && "MDONS_OTN".equals(serviceType)){
						source = "SO";
						requestXml = """
                    <aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                                     xmlns:sdncadapter="http://org.onap.so/workflow/sdnc/adapter/schema/v1"
                                                     xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1">
                        <sdncadapter:RequestHeader>
                           <sdncadapter:RequestId>%s</sdncadapter:RequestId>
                           <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                           <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>
                           <sdncadapter:SvcOperation>optical-service-create</sdncadapter:SvcOperation>
                           <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>
                           <sdncadapter:MsoAction>opticalservice</sdncadapter:MsoAction>
                        </sdncadapter:RequestHeader>
                        <sdncadapterworkflow:SDNCRequestData>
                           <request-id>%s</request-id>
                           <global-customer-id>%s</global-customer-id>
                           <service-type>%s</service-type>
                           <notification-url>sdncCallback</notification-url>
                           <source>%s</source>
                           <service-id>%s</service-id>
                            <payload>
                                %s
                            </payload>
                       </sdncadapterworkflow:SDNCRequestData>
                    </aetgt:SDNCAdapterWorkflowRequest>
                    """.formatted(MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceAction), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(serviceType), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceInstanceId), networkInputParameters).stripTrailing();
					} else{
                    requestXml = """
                    <aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                                     xmlns:sdncadapter="http://org.onap.so/workflow/sdnc/adapter/schema/v1"
                                                     xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1">
                        <sdncadapter:RequestHeader>
                           <sdncadapter:RequestId>%s</sdncadapter:RequestId>
                           <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                           <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>
                           <sdncadapter:SvcOperation>vnf-topology-operation</sdncadapter:SvcOperation>
                           <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>
                           <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>
                        </sdncadapter:RequestHeader>
                        <sdncadapterworkflow:SDNCRequestData>
                            <request-information>
                               <request-id>%s</request-id>
                               <request-action>%s</request-action>
                               <source>%s</source>
                               <notification-url></notification-url>
                               <order-number></order-number>
                               <order-version></order-version>
                            </request-information>
                            <service-information>
                               <service-id>%s</service-id>
                               <subscription-service-type>%s</subscription-service-type>
                               <onap-model-information>
                                    <model-invariant-uuid>%s</model-invariant-uuid>
                                    <model-uuid>%s</model-uuid>
                                    <model-version>%s</model-version>
                                    <model-name>%s</model-name>
                               </onap-model-information>
                               <service-instance-id>%s</service-instance-id>
                               <global-customer-id>%s</global-customer-id>
                               <subscriber-name>%s</subscriber-name>
                            </service-information>
                            <vnf-information>
                               <vnf-type></vnf-type>
                               <onap-model-information>
                                    <model-invariant-uuid>%s</model-invariant-uuid>
                                    <model-customization-uuid>%s</model-customization-uuid>
                                    <model-uuid>%s</model-uuid>
                                    <model-version>%s</model-version>
                                    <model-name>%s</model-name>
                               </onap-model-information>
                            </vnf-information>
                            <vnf-request-input>
                                <vnf-input-parameters>
                                  %s
                                </vnf-input-parameters>
                                <request-version></request-version>
                                <vnf-name></vnf-name>
                                <vnf-networks>
                               </vnf-networks>
                             </vnf-request-input>
                       </sdncadapterworkflow:SDNCRequestData>
                    </aetgt:SDNCAdapterWorkflowRequest>
                    """.formatted(MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceAction), MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(sdncRequestAction), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceType), MsoUtils.xmlEscape(serviceModelInvariantUuid), MsoUtils.xmlEscape(serviceModelUuid), MsoUtils.xmlEscape(serviceModelVersion), MsoUtils.xmlEscape(serviceModelName), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(modelInvariantUuid), MsoUtils.xmlEscape(modelCustomizationUuid), MsoUtils.xmlEscape(modelUuid), MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName), networkInputParameters).stripTrailing();
					}
                    break;
                case "GROUP" :
                    String vnfid = resourceInputObj.getVnfId();
                    ModelInfo vfModelInfo = resourceInputObj.getVfModelInfo();
                    String vnfmodelInvariantUuid = vfModelInfo.getModelInvariantUuid();
                    String vnfmodelCustomizationUuid = vfModelInfo.getModelCustomizationUuid();
                    String vnfmodelUuid = vfModelInfo.getModelUuid();
                    String vnfmodelVersion = vfModelInfo.getModelVersion();
                    String vnfmodelName = vfModelInfo.getModelName();
                    requestXml = """
                    <aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                                     xmlns:sdncadapter="http://org.onap.so/workflow/sdnc/adapter/schema/v1"
                                                     xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1">
                        <sdncadapter:RequestHeader>
                           <sdncadapter:RequestId>%s</sdncadapter:RequestId>
                           <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                           <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>
                           <sdncadapter:SvcOperation>vf-module-topology-operation</sdncadapter:SvcOperation>
                           <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>
                           <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>
                        </sdncadapter:RequestHeader>
                        <sdncadapterworkflow:SDNCRequestData>
                            <request-information>
                               <request-id>%s</request-id>
                               <request-action>%s</request-action>
                               <source>%s</source>
                               <notification-url></notification-url>
                               <order-number></order-number>
                               <order-version></order-version>
                            </request-information>
                            <service-information>
                               <service-id>%s</service-id>
                               <subscription-service-type>%s</subscription-service-type>
                               <onap-model-information>
                                    <model-invariant-uuid>%s</model-invariant-uuid>
                                    <model-uuid>%s</model-uuid>
                                    <model-version>%s</model-version>
                                    <model-name>%s</model-name>
                               </onap-model-information>
                               <service-instance-id>%s</service-instance-id>
                               <global-customer-id>%s</global-customer-id>
                               <subscriber-name>%s</subscriber-name>
                            </service-information>
                            <vnf-information>
                               <onap-model-information>
                                    <model-invariant-uuid>%s</model-invariant-uuid>
                                    <model-customization-uuid>%s</model-customization-uuid>
                                    <model-uuid>%s</model-uuid>
                                    <model-version>%s</model-version>
                                    <model-name>%s</model-name>
                               </onap-model-information>
                               <vnf-id>%s</vnf-id>
                            </vnf-information>
                            <vf-module-information>
                               <from-preload>false</from-preload>
                               <onap-model-information>
                                   <model-invariant-uuid>%s</model-invariant-uuid>
                                    <model-customization-uuid>%s</model-customization-uuid>
                                    <model-uuid>%s</model-uuid>
                                    <model-version>%s</model-version>
                                    <model-name>%s</model-name>
                               </onap-model-information>
                            </vf-module-information>
                            <vf-module-request-input>
                                <vf-module-input-parameters>
                                  %s
                                </vf-module-input-parameters>
                             </vf-module-request-input>
                       </sdncadapterworkflow:SDNCRequestData>
                    </aetgt:SDNCAdapterWorkflowRequest>
                    """.formatted(MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceAction), MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(sdncRequestAction), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceType), MsoUtils.xmlEscape(serviceModelInvariantUuid), MsoUtils.xmlEscape(serviceModelUuid), MsoUtils.xmlEscape(serviceModelVersion), MsoUtils.xmlEscape(serviceModelName), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(vnfmodelInvariantUuid), MsoUtils.xmlEscape(vnfmodelCustomizationUuid), MsoUtils.xmlEscape(vnfmodelUuid), MsoUtils.xmlEscape(vnfmodelVersion), MsoUtils.xmlEscape(vnfmodelName), MsoUtils.xmlEscape(vnfid), MsoUtils.xmlEscape(modelInvariantUuid), MsoUtils.xmlEscape(modelCustomizationUuid), MsoUtils.xmlEscape(modelUuid), MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName), networkInputParameters).stripTrailing();
                    break;

                // sdwanvpnattachment or sotnvpnattachment
                case "ALLOTTED_RESOURCE" :
                    requestXml = """
                    <aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                                     xmlns:sdncadapter="http://org.onap.so/workflow/sdnc/adapter/schema/v1"
                                                     xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1">
                        <sdncadapter:RequestHeader>
                           <sdncadapter:RequestId>%s</sdncadapter:RequestId>
                           <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                           <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>
                           <sdncadapter:SvcOperation>connection-attachment-topology-operation</sdncadapter:SvcOperation>
                           <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>
                           <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>
                        </sdncadapter:RequestHeader>
                        <sdncadapterworkflow:SDNCRequestData>
                            <request-information>
                               <request-id>%s</request-id>
                               <request-action>%s</request-action>
                               <source>%s</source>
                               <notification-url></notification-url>
                               <order-number></order-number>
                               <order-version></order-version>
                            </request-information>
                            <service-information>
                               <service-id>%s</service-id>
                               <subscription-service-type>%s</subscription-service-type>
                               <onap-model-information>
                                    <model-invariant-uuid>%s</model-invariant-uuid>
                                    <model-uuid>%s</model-uuid>
                                    <model-version>%s</model-version>
                                    <model-name>%s</model-name>
                               </onap-model-information>
                               <service-instance-id>%s</service-instance-id>
                               <global-customer-id>%s</global-customer-id>
                               <subscriber-name>%s</subscriber-name>
                            </service-information>
                            <allotted-resource-information>
                               <allotted-resource-id></allotted-resource-id>
                               <allotted-resource-type></allotted-resource-type>
                               <parent-service-instance-id>%s</parent-service-instance-id>
                               <onap-model-information>
                                    <model-invariant-uuid>%s</model-invariant-uuid>
                                    <model-customization-uuid>%s</model-customization-uuid>
                                    <model-uuid>%s</model-uuid>
                                    <model-version>%s</model-version>
                                    <model-name>%s</model-name>
                               </onap-model-information>
                            </allotted-resource-information>
                            <connection-attachment-request-input>
                              %s
                            </connection-attachment-request-input>
                       </sdncadapterworkflow:SDNCRequestData>
                    </aetgt:SDNCAdapterWorkflowRequest>
                    """.formatted(MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceAction), MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(sdncRequestAction), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceType), MsoUtils.xmlEscape(serviceModelInvariantUuid), MsoUtils.xmlEscape(serviceModelUuid), MsoUtils.xmlEscape(serviceModelVersion), MsoUtils.xmlEscape(serviceModelName), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(globalCustomerId), parentServiceInstanceId, MsoUtils.xmlEscape(modelInvariantUuid), MsoUtils.xmlEscape(modelCustomizationUuid), MsoUtils.xmlEscape(modelUuid), MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName), networkInputParameters).stripTrailing();

                    break;

                // for SDWANConnectivity and SOTNConnectivity:
                default:
                    requestXml = """
                    <aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                     xmlns:sdncadapter="http://org.onap.so/workflow/sdnc/adapter/schema/v1"
                                     xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1">
                        <sdncadapter:RequestHeader>
                           <sdncadapter:RequestId>%s</sdncadapter:RequestId>
                           <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                           <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>
                           <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>
                           <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>
                           <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>
                        </sdncadapter:RequestHeader>
                        <sdncadapterworkflow:SDNCRequestData>
                            <request-information>
                               <request-id>%s</request-id>
                               <request-action>%s</request-action>
                               <source>%s</source>
                               <notification-url></notification-url>
                               <order-number></order-number>
                               <order-version></order-version>
                            </request-information>
                            <service-information>
                               <service-id>%s</service-id>
                               <subscription-service-type>%s</subscription-service-type>
                               <onap-model-information>
                                    <model-invariant-uuid>%s</model-invariant-uuid>
                                    <model-uuid>%s</model-uuid>
                                    <model-version>%s</model-version>
                                    <model-name>%s</model-name>
                               </onap-model-information>
                               <service-instance-id>%s</service-instance-id>
                               <global-customer-id>%s</global-customer-id>
                            </service-information>
                            <network-information>
                               <onap-model-information>
                                    <model-invariant-uuid>%s</model-invariant-uuid>
                                    <model-customization-uuid>%s</model-customization-uuid>
                                    <model-uuid>%s</model-uuid>
                                    <model-version>%s</model-version>
                                    <model-name>%s</model-name>
                               </onap-model-information>
                            </network-information>
                            <network-request-input>
                              <network-input-parameters>%s</network-input-parameters>
                            </network-request-input>
                       </sdncadapterworkflow:SDNCRequestData>
                    </aetgt:SDNCAdapterWorkflowRequest>
                    """.formatted(hdrRequestId, MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceAction), MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(sdncRequestAction), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceType), MsoUtils.xmlEscape(serviceModelInvariantUuid), MsoUtils.xmlEscape(serviceModelUuid), MsoUtils.xmlEscape(serviceModelVersion), MsoUtils.xmlEscape(serviceModelName), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(modelInvariantUuid), MsoUtils.xmlEscape(modelCustomizationUuid), MsoUtils.xmlEscape(modelUuid), MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName), networkInputParameters).stripTrailing();


            }

            String createRequest = utils.formatXml(requestXml);
            execution.setVariable("sdncAdapterWorkflowRequest", createRequest);
            logger.debug("sdncAdapterWorkflowRequest - " + "\n" +  createRequest);

        } catch (Exception ex) {
            String exceptionMessage = " Bpmn error encountered in CreateSDNCCNetworkResource flow. prepareSDNCRequest() - " + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }
        logger.info(" ***** Exit prepareSDNCRequest *****");
    }

    private void setProgressUpdateVariables(DelegateExecution execution, String body) {
        Object dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
        execution.setVariable("CVFMI_dbAdapterEndpoint", dbAdapterEndpoint);
        execution.setVariable("CVFMI_updateResOperStatusRequest", body);
    }

    public void prepareUpdateBeforeCreateSDNCResource(DelegateExecution execution) {
        ResourceInput resourceInputObj = ResourceRequestBuilder.getJsonObject(Objects.toString(execution.getVariable(prefix + "resourceInput"), null), ResourceInput.class);
        String operType = resourceInputObj.getOperationType();
        String resourceCustomizationUuid = resourceInputObj.getResourceModelInfo().getModelCustomizationUuid();
        String serviceInstanceId = resourceInputObj.getServiceInstanceId();
        String operationId = resourceInputObj.getOperationId();
        String progress = "20";
        String status = "processing";
        String statusDescription = "SDCN resource creation invoked";


        String body = """
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                            xmlns:ns="http://org.onap.so/requestsdb">
                            <soapenv:Header/>
                    <soapenv:Body>
                        <ns:updateResourceOperationStatus>
                                   <operType>%s</operType>
                                   <operationId>%s</operationId>
                                   <progress>%s</progress>
                                   <resourceTemplateUUID>%s</resourceTemplateUUID>
                                   <serviceId>%s</serviceId>
                                   <status>%s</status>
                                   <statusDescription>%s</statusDescription>
                        </ns:updateResourceOperationStatus>
                    </soapenv:Body>
                    </soapenv:Envelope>
                    """.formatted(MsoUtils.xmlEscape(operType), MsoUtils.xmlEscape(operationId), MsoUtils.xmlEscape(progress), MsoUtils.xmlEscape(resourceCustomizationUuid), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(status), MsoUtils.xmlEscape(statusDescription)).stripTrailing();

        setProgressUpdateVariables(execution, body);

    }

    public void prepareUpdateAfterCreateSDNCResource(DelegateExecution execution) {
        ResourceInput resourceInputObj = ResourceRequestBuilder.getJsonObject(Objects.toString(execution.getVariable(prefix + "resourceInput"), null), ResourceInput.class);
        String operType = resourceInputObj.getOperationType();
        String resourceCustomizationUuid = resourceInputObj.getResourceModelInfo().getModelCustomizationUuid();
        String serviceInstanceId = resourceInputObj.getServiceInstanceId();
        String operationId = resourceInputObj.getOperationId();
        String progress = "100";
        String status = "finished";
        String statusDescription = "SDCN resource creation and activation completed";


        String body = """
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                            xmlns:ns="http://org.onap.so/requestsdb">
                            <soapenv:Header/>
                    <soapenv:Body>
                        <ns:updateResourceOperationStatus>
                                   <operType>%s</operType>
                                   <operationId>%s</operationId>
                                   <progress>%s</progress>
                                   <resourceTemplateUUID>%s</resourceTemplateUUID>
                                   <serviceId>%s</serviceId>
                                   <status>%s</status>
                                   <statusDescription>%s</statusDescription>
                        </ns:updateResourceOperationStatus>
                    </soapenv:Body>
                    </soapenv:Envelope>
                    """.formatted(MsoUtils.xmlEscape(operType), MsoUtils.xmlEscape(operationId), MsoUtils.xmlEscape(progress), MsoUtils.xmlEscape(resourceCustomizationUuid), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(status), MsoUtils.xmlEscape(statusDescription)).stripTrailing();

        setProgressUpdateVariables(execution, body);
    }

    public void afterCreateSDNCCall(DelegateExecution execution) {
        logger.info(" ***** Started prepareSDNCRequest *****");
        String responseCode = Objects.toString(execution.getVariable(prefix + "sdncCreateReturnCode"), null);
        String responseObj = Objects.toString(execution.getVariable(prefix + "SuccessIndicator"), null);

        String instanceId = getInstanceId(execution);
        execution.setVariable("resourceInstanceId", instanceId);

        logger.info("response from sdnc, response code :" + responseCode + "  response object :" + responseObj);
        logger.info(" ***** Exit prepareSDNCRequest *****");
    }

    private String getInstanceId(DelegateExecution execution) {
        String response = Objects.toString(execution.getVariable("CRENWKI_createSDNCResponse"), null);
        String modelType = ResourceRequestBuilder.getJsonObject(
                Objects.toString(execution.getVariable(prefix + "resourceInput"), null), ResourceInput.class)
                .getResourceModelInfo().getModelType();
        String responseElement = switch (Objects.toString(modelType, "")) {
            case "VNF" -> "vnf-response-information";
            case "GROUP" -> "vf-module-response-information";
            case "ALLOTTED_RESOURCE" -> "connection-attachment-response-information";
            default -> "network-response-information";
        };

        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(response)));
            String path = "/*/*[local-name()='response-data']/*[local-name()='RequestData']"
                    + "/*[local-name()='output']/*[local-name()='" + responseElement + "']"
                    + "/*[local-name()='instance-id']";
            var ids = (NodeList) XPathFactory.newInstance().newXPath().evaluate(path, document, XPathConstants.NODESET);
            var value = new StringBuilder();
            for (int i = 0; i < ids.getLength(); i++) {
                String id = ids.item(i).getTextContent();
                if (!id.trim().isEmpty()) {
                    value.append(id);
                }
            }
            return value.toString();
        } catch (Exception error) {
            throw new IllegalArgumentException("Invalid SDNC create response", error);
        }
    }

    public void sendSyncResponse(DelegateExecution execution) {
        logger.debug(" *** sendSyncResponse *** ");

        try {
            String operationStatus = "finished";
            // RESTResponse for main flow
            String vnfid = Objects.toString(execution.getVariable("resourceInstanceId"), null);
            String resourceOperationResp =
                    "{\"operationStatus\":\"%s\",\"vnf-id\":\"%s\"}".formatted(operationStatus, vnfid);
            logger.debug(" sendSyncResponse to APIH:" + "\n" + resourceOperationResp);
            sendWorkflowResponse(execution, 202, resourceOperationResp);
            execution.setVariable("sentSyncResponse", true);

        } catch (Exception ex) {
            String msg = "Exception in sendSyncResponse:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(" ***** Exit sendSyncResponse *****");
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

    public MsoUtils getMsoUtils() {
        return msoUtils;
    }

    public void setMsoUtils(MsoUtils msoUtils) {
        this.msoUtils = msoUtils;
    }

    public static final class PrepareSDNCRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateSDNCNetworkResource().prepareSDNCRequest(execution);
        }
    }

    public static final class InitializeRecipeParameters implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("recipeParamXsd", "");
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateSDNCNetworkResource().preProcessRequest(execution);
        }
    }

    public static final class PrepareUpdateBeforeCreateSDNCResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateSDNCNetworkResource().prepareUpdateBeforeCreateSDNCResource(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateSDNCNetworkResource().sendSyncResponse(execution);
        }
    }

    public static final class PrepareUpdateAfterCreateSDNCResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateSDNCNetworkResource().prepareUpdateAfterCreateSDNCResource(execution);
        }
    }

    public static final class UpdateResourceInput implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateSDNCNetworkResource().updateResourceInput(execution);
        }
    }

    public static final class AfterCreateSDNCCall implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateSDNCNetworkResource().afterCreateSDNCCall(execution);
        }
    }
}
