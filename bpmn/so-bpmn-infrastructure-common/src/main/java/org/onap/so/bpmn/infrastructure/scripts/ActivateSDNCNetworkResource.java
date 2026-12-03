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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONObject;
import org.json.XML;
import org.onap.so.bpmn.common.recipe.ResourceInput;
import org.onap.so.bpmn.common.resource.ResourceRequestBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Prepares SDNC activation requests and records resource-operation progress. */
public class ActivateSDNCNetworkResource extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(ActivateSDNCNetworkResource.class);

    private String prefix = "ACTSDNCRES_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();

    private MsoUtils msoUtils = new MsoUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.info(" ***** Started preProcessRequest *****");

        try {
            // get bpmn inputs from resource request.
            String requestId = Objects.toString(execution.getVariable("mso-request-id"), null);
            String recipeParamsFromRequest = Objects.toString(execution.getVariable("recipeParams"), null);
            String resourceInput = Objects.toString(execution.getVariable("resourceInput"), null);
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

            String serviceAction = "activate";
            String sdncRequestAction = StringUtils.capitalize(serviceAction) + operationType + "Instance";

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

    public void prepareUpdateAfterActivateSDNCResource(DelegateExecution execution) {
        logger.info("started prepareUpdateAfterActivateSDNCResource ");

        ResourceInput resourceInputObj = ResourceRequestBuilder.getJsonObject(Objects.toString(execution.getVariable(prefix + "resourceInput"), null), ResourceInput.class);
        String operType = resourceInputObj.getOperationType();
        String resourceCustomizationUuid = resourceInputObj.getResourceModelInfo().getModelCustomizationUuid();
        String serviceInstanceId = resourceInputObj.getServiceInstanceId();
        String operationId = resourceInputObj.getOperationId();
        String progress = "80";
        String status = "activated";
        String statusDescription = "SDCN resource activation completed";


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

    private void setProgressUpdateVariables(DelegateExecution execution, String body) {
        Object dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
        execution.setVariable("CVFMI_dbAdapterEndpoint", dbAdapterEndpoint);
        execution.setVariable("CVFMI_updateResOperStatusRequest", body);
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

    public void prepareSDNCRequest (DelegateExecution execution) {
        logger.info("Started prepareSDNCRequest ");

        try {
            // get variables
            String serviceAction = Objects.toString(execution.getVariable(prefix + "svcAction"), null);
            String sdncRequestAction = Objects.toString(execution.getVariable(prefix + "requestAction"), null);

            String parentServiceInstanceId = Objects.toString(execution.getVariable("parentServiceInstanceId"), null);
            String hdrRequestId = Objects.toString(execution.getVariable("mso-request-id"), null);
            String serviceInstanceId = Objects.toString(execution.getVariable(prefix + "serviceInstanceId"), null);
            String source = Objects.toString(execution.getVariable("source"), null);
            ResourceInput resourceInputObj = ResourceRequestBuilder.getJsonObject(Objects.toString(execution.getVariable(prefix + "resourceInput"), null), ResourceInput.class);
            String resourceInstanceId = Objects.toString(execution.getVariable("resourceInstanceId"), null);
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
                               <vnf-id>%s</vnf-id>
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
                    """.formatted(MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceAction), MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(sdncRequestAction), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceType), MsoUtils.xmlEscape(serviceModelInvariantUuid), MsoUtils.xmlEscape(serviceModelUuid), MsoUtils.xmlEscape(serviceModelVersion), MsoUtils.xmlEscape(serviceModelName), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(resourceInstanceId), MsoUtils.xmlEscape(modelInvariantUuid), MsoUtils.xmlEscape(modelCustomizationUuid), MsoUtils.xmlEscape(modelUuid), MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName), networkInputParameters).stripTrailing();
                    break;

                case "GROUP" :
                    //When a new resource creation request reaches SO, the parent resources information needs to be provided
                    //while creating the child resource.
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
                               <vf-module-id>%s</vf-module-id>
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
                    """.formatted(MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceAction), MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(sdncRequestAction), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceType), MsoUtils.xmlEscape(serviceModelInvariantUuid), MsoUtils.xmlEscape(serviceModelUuid), MsoUtils.xmlEscape(serviceModelVersion), MsoUtils.xmlEscape(serviceModelName), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(vnfmodelInvariantUuid), MsoUtils.xmlEscape(vnfmodelCustomizationUuid), MsoUtils.xmlEscape(vnfmodelUuid), MsoUtils.xmlEscape(vnfmodelVersion), MsoUtils.xmlEscape(vnfmodelName), MsoUtils.xmlEscape(vnfid), MsoUtils.xmlEscape(resourceInstanceId), MsoUtils.xmlEscape(modelInvariantUuid), MsoUtils.xmlEscape(modelCustomizationUuid), MsoUtils.xmlEscape(modelUuid), MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName), networkInputParameters).stripTrailing();
                    break;

                // sdwanvpnattachment or sotnvpnattachment
                case "ALLOTTED_RESOURCE" :
                    requestXml =
                            """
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
                            </service-information>
                            <allotted-resource-information>
                               <allotted-resource-id>%s</allotted-resource-id>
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
                    """.formatted(MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceAction), MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(sdncRequestAction), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceType), MsoUtils.xmlEscape(serviceModelInvariantUuid), MsoUtils.xmlEscape(serviceModelUuid), MsoUtils.xmlEscape(serviceModelVersion), MsoUtils.xmlEscape(serviceModelName), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(resourceInstanceId), parentServiceInstanceId, MsoUtils.xmlEscape(modelInvariantUuid), MsoUtils.xmlEscape(modelCustomizationUuid), MsoUtils.xmlEscape(modelUuid), MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName), networkInputParameters).stripTrailing();

                    break;

            // for SDWANConnectivity and SOTN Connectivity
                default:
                    requestXml =
                            """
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
                               <network-id>%s</network-id>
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
                    """.formatted(MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceAction), MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(sdncRequestAction), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(serviceType), MsoUtils.xmlEscape(serviceModelInvariantUuid), MsoUtils.xmlEscape(serviceModelUuid), MsoUtils.xmlEscape(serviceModelVersion), MsoUtils.xmlEscape(serviceModelName), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalCustomerId), MsoUtils.xmlEscape(resourceInstanceId), MsoUtils.xmlEscape(modelInvariantUuid), MsoUtils.xmlEscape(modelCustomizationUuid), MsoUtils.xmlEscape(modelUuid), MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName), networkInputParameters).stripTrailing();

            }

            String activationRequest = utils.formatXml(requestXml);
            execution.setVariable("sdncAdapterWorkflowRequest", activationRequest);

        } catch (Exception ex) {
            String exceptionMessage = " Bpmn error encountered in CreateSDNCCNetworkResource flow. prepareSDNCRequest() - " + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }
        logger.info(" ***** Exit prepareSDNCRequest *****");
    }

    public void postActivateSDNCCall(DelegateExecution execution) {
        logger.info("started postCreateSDNCCall ");

        String responseCode = Objects.toString(execution.getVariable(prefix + "sdncCreateReturnCode"), null);
        String responseObj = Objects.toString(execution.getVariable(prefix + "SuccessIndicator"), null);

        logger.info("response from sdnc, response code :" + responseCode + "  response object :" + responseObj);
    }

    public void sendSyncResponse(DelegateExecution execution) {
        logger.info("started sendsyncResp");

        try {
            // RESTResponse for main flow
            String resourceOperationResp = "{\"operationStatus\":\"finished\"}";
            logger.debug(" sendSyncResponse to APIH:" + "\n" + resourceOperationResp);
            sendWorkflowResponse(execution, 202, resourceOperationResp);
            execution.setVariable("sentSyncResponse", true);

        } catch (Exception ex) {
            String msg = "Exception in sendSyncResponse:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.info("exited send sync Resp");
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

    public SDNCAdapterUtils getSdncAdapterUtils() {
        return sdncAdapterUtils;
    }

    public void setSdncAdapterUtils(SDNCAdapterUtils sdncAdapterUtils) {
        this.sdncAdapterUtils = sdncAdapterUtils;
    }

    public MsoUtils getMsoUtils() {
        return msoUtils;
    }

    public void setMsoUtils(MsoUtils msoUtils) {
        this.msoUtils = msoUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateSDNCNetworkResource().preProcessRequest(execution);
        }
    }

    public static final class PrepareUpdateAfterActivateSDNCResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateSDNCNetworkResource().prepareUpdateAfterActivateSDNCResource(execution);
        }
    }

    public static final class PrepareSDNCRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateSDNCNetworkResource().prepareSDNCRequest(execution);
        }
    }
}
