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

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.AllottedResource;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.RelationshipData;
import org.onap.so.bpmn.common.recipe.ResourceInput;
import org.onap.so.bpmn.common.resource.ResourceRequestBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.ResourceType;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.ws.rs.NotFoundException;

/**
 * This groovy class supports the <class>DeleteSDNCCNetworkResource.bpmn</class> process. flow for SDNC Network Resource
 */
public class DeleteSDNCNetworkResource extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DeleteSDNCNetworkResource.class);

    private String prefix = "DELSDNCRES_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();

    private MsoUtils msoUtils = new MsoUtils();

    public void preProcessRequest(DelegateExecution execution) {
        logger.info(" ***** Started preProcessRequest *****");
        try {

            // get bpmn inputs from resource request.
            String requestId = stringVariable(execution, "mso-request-id");
            String requestAction = stringVariable(execution, "requestAction");
            logger.info("The requestAction is: " + requestAction);
            String recipeParamsFromRequest = stringVariable(execution, "recipeParams");
            logger.info("The recipeParams is: " + recipeParamsFromRequest);
            String resourceInput = stringVariable(execution, "resourceInput");
            logger.info("The resourceInput is: " + resourceInput);
            // Get ResourceInput Object
            ResourceInput resourceInputObj = ResourceRequestBuilder.getJsonObject(resourceInput, ResourceInput.class);
            execution.setVariable(prefix + "resourceInput", resourceInputObj);

            // Deal with recipeParams
            String recipeParamsFromWf = stringVariable(execution, "recipeParamXsd");
            String resourceModelName = resourceInputObj.getResourceModelInfo().getModelName();
            String resourceInstanceId = resourceInputObj.getResourceInstancenUuid();
            String globalCustomerId = resourceInputObj.getGlobalSubscriberId();
            String serviceType = resourceInputObj.getServiceType();
            String serviceInstanceId = resourceInputObj.getServiceInstanceId();

            // fetch parent instance id for allotted resources
            String modelType = resourceInputObj.getResourceModelInfo().getModelType();
            switch (Objects.toString(modelType, "")) {
                // sdwanvpnattachment or sotnvpnattachment
                case "ALLOTTED_RESOURCE":
                    String parentServiceId = fetchParentServiceInstance(globalCustomerId, serviceType,
                            serviceInstanceId, resourceInstanceId);
                    if (null != parentServiceId) {
                        execution.setVariable("allotedParentServiceInstanceId", parentServiceId);
                    } else {
                        logger.warn("Alloted Resource ParentServiceInstanceId not found in AAI response for allotedId: "
                                + resourceInstanceId);
                    }
                    break;
                default:
                    break;
            }

            // For sdnc requestAction default is "NetworkInstance"
            String operationType = "Network";
            if (!StringUtils.isBlank(recipeParamsFromRequest) && !"null".equals(recipeParamsFromRequest)) {
                // the operationType from worflow(first node) is second priority.
                operationType = JsonUtils.getJsonValue(recipeParamsFromRequest, "operationType");
            }
            if (!StringUtils.isBlank(recipeParamsFromWf)) {
                // the operationType from worflow(first node) is highest priority.
                operationType = JsonUtils.getJsonValue(recipeParamsFromWf, "operationType");
            }
            String operationTypeFromConfig =
                    UrnPropertiesReader.getVariable("resource-config." + resourceModelName + ".operation-type");
            if (StringUtils.isNotEmpty(operationTypeFromConfig)) {
                // highest priority if operation type configured
                operationType = operationTypeFromConfig;
            }

            // For sdnc, generate svc_action and request_action
            String sdnc_svcAction = "delete";
            String sdnc_requestAction = StringUtils.capitalize(sdnc_svcAction) + operationType + "Instance";
            String isActivateRequired =
                    UrnPropertiesReader.getVariable("resource-config." + resourceModelName + ".activation-required");
            execution.setVariable("isActivateRequired", isActivateRequired);
            execution.setVariable(prefix + "svcAction", sdnc_svcAction);
            execution.setVariable(prefix + "requestAction", sdnc_requestAction);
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
        logger.info(" ***** Exit preProcessRequest *****");
    }

    private String fetchParentServiceInstance(String globalCustId, String serviceType, String serviceInstanceId,
            String allotedResourceId) {
        logger.trace("Entered fetchParentServiceInstance");
        try {
            AAIResourcesClient resourceClient = new AAIResourcesClient();
            AAIResourceUri serviceInstanceUri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.business().customer(globalCustId).serviceSubscription(serviceType)
                            .serviceInstance(serviceInstanceId).allottedResource(allotedResourceId));
            AAIResultWrapper aaiResult = resourceClient.get(serviceInstanceUri, NotFoundException.class);
            Optional<AllottedResource> si = aaiResult.asBean(AllottedResource.class);
            if ((si.isPresent()) && (null != si.get().getRelationshipList())
                    && (null != si.get().getRelationshipList().getRelationship())) {
                logger.debug("SI Data relationship-list exists");
                List<Relationship> relationshipList = si.get().getRelationshipList().getRelationship();
                for (Relationship relationship : relationshipList) {
                    String rt = relationship.getRelatedTo();
                    List<RelationshipData> rl_datas = relationship.getRelationshipData();
                    if (rt.equals("service-instance")) {
                        for (RelationshipData rl_data : rl_datas) {
                            String eKey = rl_data.getRelationshipKey();
                            String eValue = rl_data.getRelationshipValue();
                            if (eKey.equals("service-instance.service-instance-id")
                                    && (!eValue.equals(serviceInstanceId))) {
                                return eValue;
                            }
                        }
                    }
                }
            }

            logger.trace("Exited fetchParentServiceInstance");
        } catch (Exception e) {
            logger.debug("Error occured within deleteServiceInstance method: " + e);
            throw e;
        }
        return null;
    }

    /**
     * Pre Process the BPMN Flow Request Includes: generate the nsOperationKey generate the nsParameters
     */
    public void prepareSDNCRequest(DelegateExecution execution) {
        logger.info(" ***** Started prepareSDNCRequest *****");

        try {
            // get variables
            String sdnc_svcAction = stringVariable(execution, prefix + "svcAction");
            String sdnc_requestAction = stringVariable(execution, prefix + "requestAction");
            String sdncCallback = stringVariable(execution, "URN_mso_workflow_sdncadapter_callback");

            String hdrRequestId = stringVariable(execution, "mso-request-id");
            String serviceInstanceId = stringVariable(execution, prefix + "serviceInstanceId");
            String source = stringVariable(execution, "source");
            String resourceInput = stringVariable(execution, prefix + "resourceInput");
            logger.info("The resourceInput is: " + resourceInput);
            String allotedParentServiceInstanceId = stringVariable(execution, "allotedParentServiceInstanceId");
            ResourceInput resourceInputObj = readResourceInput(execution, prefix + "resourceInput");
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
            String resourceInstnaceId = resourceInputObj.getResourceInstancenUuid();
            String modelType = resourceInputObj.getResourceModelInfo().getModelType();

            // 1. prepare assign topology via SDNC Adapter SUBFLOW call
            String sdncTopologyDeleteRequest = "";

            switch (Objects.toString(modelType, "")) {
                case "VNF":
                    if (modelName.contains("UNI") && "MDONS_OTN".equals(serviceType)) {
                        String serviceInstanceName = resourceInputObj.getResourceInstanceName();
                        sdncTopologyDeleteRequest =
                                ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                                        + "                                                              xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\" \n"
                                        + "                                                              xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                                        + "                                 <sdncadapter:RequestHeader>\n"
                                        + "                                    <sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                                        + "                                    <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                                        + "                                    <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                                        + "                                    <sdncadapter:SvcOperation>optical-service-delete</sdncadapter:SvcOperation>\n"
                                        + "                                    <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                                        + "                                    <sdncadapter:MsoAction>opticalservice</sdncadapter:MsoAction>\n"
                                        + "                                 </sdncadapter:RequestHeader>\n"
                                        + "                                 <sdncadapterworkflow:SDNCRequestData>\n"
                                        + "                                 <request-id>%s</request-id>\n"
                                        + "                                     <payload>\n"
                                        + "                                       <param>\n"
                                        + "                                         <name>service-name</name>\n"
                                        + "\t\t\t\t\t\t\t\t\t\t <value>%s</value>\n"
                                        + "                                       </param>\n"
                                        + "                                     </payload>\n"
                                        + "                                </sdncadapterworkflow:SDNCRequestData>\n"
                                        + "                             </aetgt:SDNCAdapterWorkflowRequest>").formatted(
                                                XmlTool.encode(hdrRequestId), XmlTool.encode(serviceInstanceId),
                                                XmlTool.encode(sdnc_svcAction), XmlTool.encode(serviceInstanceId),
                                                XmlTool.encode(serviceInstanceName)).trim();
                    } else {
                        sdncTopologyDeleteRequest =
                                ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                                        + "                                                              xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\" \n"
                                        + "                                                              xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                                        + "                                 <sdncadapter:RequestHeader>\n"
                                        + "                                    <sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                                        + "                                    <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                                        + "                                    <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                                        + "                                    <sdncadapter:SvcOperation>vnf-topology-operation</sdncadapter:SvcOperation>\n"
                                        + "                                    <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                                        + "                                    <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                                        + "                                 </sdncadapter:RequestHeader>\n"
                                        + "                                 <sdncadapterworkflow:SDNCRequestData>\n"
                                        + "                                     <request-information>\n"
                                        + "                                        <request-id>%s</request-id>\n"
                                        + "                                        <request-action>%s</request-action>\n"
                                        + "                                        <source>%s</source>\n"
                                        + "                                        <notification-url></notification-url>\n"
                                        + "                                        <order-number></order-number>\n"
                                        + "                                        <order-version></order-version>\n"
                                        + "                                     </request-information>\n"
                                        + "                                     <service-information>\n"
                                        + "                                        <service-id>%s</service-id>\n"
                                        + "                                        <subscription-service-type>%s</subscription-service-type>\n"
                                        + "                                        <onap-model-information>\n"
                                        + "                                             <model-invariant-uuid>%s</model-invariant-uuid>\n"
                                        + "                                             <model-uuid>%s</model-uuid>\n"
                                        + "                                             <model-version>%s</model-version>\n"
                                        + "                                             <model-name>%s</model-name>\n"
                                        + "                                        </onap-model-information>\n"
                                        + "                                        <service-instance-id>%s</service-instance-id>\n"
                                        + "                                        <global-customer-id>%s</global-customer-id>\n"
                                        + "                                        <subscriber-name>%s</subscriber-name>\n"
                                        + "                                     </service-information>\n"
                                        + "                                     <vnf-information>\n"
                                        + "                                        <vnf-id>%s</vnf-id>\n"
                                        + "                                        <vnf-type></vnf-type>\n"
                                        + "                                        <onap-model-information>\n"
                                        + "                                             <model-invariant-uuid>%s</model-invariant-uuid>\n"
                                        + "                                             <model-customization-uuid>%s</model-customization-uuid>\n"
                                        + "                                             <model-uuid>%s</model-uuid>\n"
                                        + "                                             <model-version>%s</model-version>\n"
                                        + "                                             <model-name>%s</model-name>\n"
                                        + "                                        </onap-model-information>\n"
                                        + "                                     </vnf-information>\n"
                                        + "                                     <vnf-request-input>\n"
                                        + "                                         <vnf-input-parameters>\n"
                                        + "                                         </vnf-input-parameters>\n"
                                        + "                                         <request-version></request-version>\n"
                                        + "                                         <vnf-name></vnf-name>\n"
                                        + "                                         <vnf-networks>\n"
                                        + "                                        </vnf-networks>\n"
                                        + "                                      </vnf-request-input>\n"
                                        + "                                </sdncadapterworkflow:SDNCRequestData>\n"
                                        + "                             </aetgt:SDNCAdapterWorkflowRequest>").formatted(
                                                XmlTool.encode(hdrRequestId), XmlTool.encode(serviceInstanceId),
                                                XmlTool.encode(sdnc_svcAction), XmlTool.encode(hdrRequestId),
                                                XmlTool.encode(sdnc_requestAction), XmlTool.encode(source),
                                                XmlTool.encode(serviceInstanceId), XmlTool.encode(serviceType),
                                                XmlTool.encode(serviceModelInvariantUuid),
                                                XmlTool.encode(serviceModelUuid), XmlTool.encode(serviceModelVersion),
                                                XmlTool.encode(serviceModelName), XmlTool.encode(serviceInstanceId),
                                                XmlTool.encode(globalCustomerId), XmlTool.encode(globalCustomerId),
                                                resourceInstnaceId, XmlTool.encode(modelInvariantUuid),
                                                XmlTool.encode(modelCustomizationUuid), XmlTool.encode(modelUuid),
                                                XmlTool.encode(modelVersion), XmlTool.encode(modelName)).trim();
                    }
                    break;
                case "GROUP":
                    // When a new resource creation request reaches SO, the parent resources information needs to be
                    // provided
                    // while creating the child resource.
                    String vnfid = resourceInputObj.getVnfId();
                    ModelInfo vfModelInfo = resourceInputObj.getVfModelInfo();
                    String vnfmodelInvariantUuid = vfModelInfo.getModelInvariantUuid();
                    String vnfmodelCustomizationUuid = vfModelInfo.getModelCustomizationUuid();
                    String vnfmodelUuid = vfModelInfo.getModelUuid();
                    String vnfmodelVersion = vfModelInfo.getModelVersion();
                    String vnfmodelName = vfModelInfo.getModelName();

                    sdncTopologyDeleteRequest =
                            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\" \n"
                                    + "                                                        xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\" \n"
                                    + "                                                        xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                                    + "                                  <sdncadapter:RequestHeader>\n"
                                    + "                                    <sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                                    + "                                    <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                                    + "                                    <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                                    + "                                    <sdncadapter:SvcOperation>vf-module-topology-operation</sdncadapter:SvcOperation>\n"
                                    + "                                    <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                                    + "                                    <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                                    + "                                  </sdncadapter:RequestHeader>\n"
                                    + "                                  <sdncadapterworkflow:SDNCRequestData>\n"
                                    + "                                    <request-information>\n"
                                    + "                                      <request-id>%s</request-id>\n"
                                    + "                                      <request-action>%s</request-action>\n"
                                    + "                                      <source>%s</source>\n"
                                    + "                                      <notification-url></notification-url>\n"
                                    + "                                      <order-number></order-number>\n"
                                    + "                                      <order-version></order-version>\n"
                                    + "                                    </request-information>\n"
                                    + "                                    <service-information>\n"
                                    + "                                      <service-id>%s</service-id>\n"
                                    + "                                      <subscription-service-type>%s</subscription-service-type>\n"
                                    + "                                      <onap-model-information>\n"
                                    + "                                        <model-invariant-uuid>%s</model-invariant-uuid>\n"
                                    + "                                        <model-uuid>%s</model-uuid>\n"
                                    + "                                        <model-version>%s</model-version>\n"
                                    + "                                        <model-name>%s</model-name>\n"
                                    + "                                      </onap-model-information>\n"
                                    + "                                      <service-instance-id>%s</service-instance-id>\n"
                                    + "                                      <global-customer-id>%s</global-customer-id>\n"
                                    + "                                      <subscriber-name>%s</subscriber-name>\n"
                                    + "                                    </service-information>\n"
                                    + "                                    <vnf-information>\n"
                                    + "                                      <vnf-id>%s</vnf-id>\n"
                                    + "                                      <vnf-type></vnf-type>\n"
                                    + "                                      <onap-model-information>\n"
                                    + "                                        <model-invariant-uuid>%s</model-invariant-uuid>\n"
                                    + "                                        <model-customization-uuid>%s</model-customization-uuid>\n"
                                    + "                                        <model-uuid>%s</model-uuid>\n"
                                    + "                                        <model-version>%s</model-version>\n"
                                    + "                                        <model-name>%s</model-name>\n"
                                    + "                                      </onap-model-information>\n"
                                    + "                                    </vnf-information>\n"
                                    + "                                    <vf-module-information>\n"
                                    + "                                      <vf-module-id>%s</vf-module-id>\n"
                                    + "                                      <vf-module-type></vf-module-type>\n"
                                    + "                                      <from-preload>false</from-preload>\n"
                                    + "                                      <onap-model-information>\n"
                                    + "                                        <model-invariant-uuid>%s</model-invariant-uuid>\n"
                                    + "                                        <model-customization-uuid>%s</model-customization-uuid>\n"
                                    + "                                        <model-uuid>%s</model-uuid>\n"
                                    + "                                        <model-version>%s</model-version>\n"
                                    + "                                        <model-name>%s</model-name>\n"
                                    + "                                      </onap-model-information>\n"
                                    + "                                    </vf-module-information>\n"
                                    + "                                    <vf-module-request-input>\n"
                                    + "                                      <vf-module-input-parameters>\n"
                                    + "                                      </vf-module-input-parameters>\n"
                                    + "                                    </vf-module-request-input>\n"
                                    + "                                  </sdncadapterworkflow:SDNCRequestData>\n"
                                    + "                                </aetgt:SDNCAdapterWorkflowRequest>").formatted(
                                            XmlTool.encode(hdrRequestId), XmlTool.encode(serviceInstanceId),
                                            XmlTool.encode(sdnc_svcAction), XmlTool.encode(hdrRequestId),
                                            XmlTool.encode(sdnc_requestAction), XmlTool.encode(source),
                                            XmlTool.encode(serviceInstanceId), XmlTool.encode(serviceType),
                                            XmlTool.encode(serviceModelInvariantUuid), XmlTool.encode(serviceModelUuid),
                                            XmlTool.encode(serviceModelVersion), XmlTool.encode(serviceModelName),
                                            XmlTool.encode(serviceInstanceId), XmlTool.encode(globalCustomerId),
                                            XmlTool.encode(globalCustomerId), vnfid,
                                            XmlTool.encode(vnfmodelInvariantUuid),
                                            XmlTool.encode(vnfmodelCustomizationUuid), XmlTool.encode(vnfmodelUuid),
                                            XmlTool.encode(vnfmodelVersion), XmlTool.encode(vnfmodelName),
                                            resourceInstnaceId, XmlTool.encode(modelInvariantUuid),
                                            XmlTool.encode(modelCustomizationUuid), XmlTool.encode(modelUuid),
                                            XmlTool.encode(modelVersion), XmlTool.encode(modelName)).trim();
                    break;

                // sdwanvpnattachment or sotnvpnattachment
                case "ALLOTTED_RESOURCE":
                    sdncTopologyDeleteRequest =
                            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                                    + "                                                              xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\" \n"
                                    + "                                                              xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                                    + "                                 <sdncadapter:RequestHeader>\n"
                                    + "                                    <sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                                    + "                                    <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                                    + "                                    <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                                    + "                                    <sdncadapter:SvcOperation>connection-attachment-topology-operation</sdncadapter:SvcOperation>\n"
                                    + "                                    <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                                    + "                                    <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                                    + "                                 </sdncadapter:RequestHeader>\n"
                                    + "                                 <sdncadapterworkflow:SDNCRequestData>\n"
                                    + "                                     <request-information>\n"
                                    + "                                        <request-id>%s</request-id>\n"
                                    + "                                        <request-action>%s</request-action>\n"
                                    + "                                        <source>%s</source>\n"
                                    + "                                        <notification-url></notification-url>\n"
                                    + "                                        <order-number></order-number>\n"
                                    + "                                        <order-version></order-version>\n"
                                    + "                                     </request-information>\n"
                                    + "                                     <service-information>\n"
                                    + "                                        <service-id>%s</service-id>\n"
                                    + "                                        <subscription-service-type>%s</subscription-service-type>\n"
                                    + "                                        <onap-model-information>\n"
                                    + "                                             <model-invariant-uuid>%s</model-invariant-uuid>\n"
                                    + "                                             <model-uuid>%s</model-uuid>\n"
                                    + "                                             <model-version>%s</model-version>\n"
                                    + "                                             <model-name>%s</model-name>\n"
                                    + "                                        </onap-model-information>\n"
                                    + "                                        <service-instance-id>%s</service-instance-id>\n"
                                    + "                                        <global-customer-id>%s</global-customer-id>\n"
                                    + "                                        <subscriber-name></subscriber-name>\n"
                                    + "                                     </service-information>\n"
                                    + "                                     <allotted-resource-information>\n"
                                    + "                                        <allotted-resource-id>%s</allotted-resource-id>\n"
                                    + "                                        <allotted-resource-type></allotted-resource-type>\n"
                                    + "                                        <parent-service-instance-id>%s</parent-service-instance-id>\n"
                                    + "                                        <onap-model-information>\n"
                                    + "                                             <model-invariant-uuid>%s</model-invariant-uuid>\n"
                                    + "                                             <model-customization-uuid>%s</model-customization-uuid>\n"
                                    + "                                             <model-uuid>%s</model-uuid>\n"
                                    + "                                             <model-version>%s</model-version>\n"
                                    + "                                             <model-name>%s</model-name>\n"
                                    + "                                        </onap-model-information>\n"
                                    + "                                     </allotted-resource-information>\n"
                                    + "                                     <connection-attachment-request-input>\n"
                                    + "                                     </connection-attachment-request-input>\n"
                                    + "                                </sdncadapterworkflow:SDNCRequestData>\n"
                                    + "                             </aetgt:SDNCAdapterWorkflowRequest>")
                                            .formatted(XmlTool.encode(hdrRequestId), XmlTool.encode(serviceInstanceId),
                                                    XmlTool.encode(sdnc_svcAction), XmlTool.encode(hdrRequestId),
                                                    XmlTool.encode(sdnc_requestAction), XmlTool.encode(source),
                                                    XmlTool.encode(serviceInstanceId), XmlTool.encode(serviceType),
                                                    XmlTool.encode(serviceModelInvariantUuid),
                                                    XmlTool.encode(serviceModelUuid),
                                                    XmlTool.encode(serviceModelVersion),
                                                    XmlTool.encode(serviceModelName), XmlTool.encode(serviceInstanceId),
                                                    XmlTool.encode(globalCustomerId), resourceInstnaceId,
                                                    allotedParentServiceInstanceId, XmlTool.encode(modelInvariantUuid),
                                                    XmlTool.encode(modelCustomizationUuid), XmlTool.encode(modelUuid),
                                                    XmlTool.encode(modelVersion), XmlTool.encode(modelName))
                                            .trim();

                    break;

                // for SDWANConnectivity and SOTNConnectivity:
                default:
                    sdncTopologyDeleteRequest =
                            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                                    + "                                                              xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\" \n"
                                    + "                                                              xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                                    + "                                 <sdncadapter:RequestHeader>\n"
                                    + "                                    <sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                                    + "                                    <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                                    + "                                    <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                                    + "                                    <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>\n"
                                    + "                                    <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                                    + "                                    <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                                    + "                                 </sdncadapter:RequestHeader>\n"
                                    + "                                 <sdncadapterworkflow:SDNCRequestData>\n"
                                    + "                                     <request-information>\n"
                                    + "                                        <request-id>%s</request-id>\n"
                                    + "                                        <request-action>%s</request-action>\n"
                                    + "                                        <source>%s</source>\n"
                                    + "                                        <notification-url></notification-url>\n"
                                    + "                                        <order-number></order-number>\n"
                                    + "                                        <order-version></order-version>\n"
                                    + "                                     </request-information>\n"
                                    + "                                     <service-information>\n"
                                    + "                                        <service-id>%s</service-id>\n"
                                    + "                                        <subscription-service-type>%s</subscription-service-type>\n"
                                    + "                                        <onap-model-information>\n"
                                    + "                                             <model-invariant-uuid>%s</model-invariant-uuid>\n"
                                    + "                                             <model-uuid>%s</model-uuid>\n"
                                    + "                                             <model-version>%s</model-version>\n"
                                    + "                                             <model-name>%s</model-name>\n"
                                    + "                                        </onap-model-information>\n"
                                    + "                                        <service-instance-id>%s</service-instance-id>\n"
                                    + "                                        <global-customer-id>%s</global-customer-id>\n"
                                    + "                                     </service-information>\n"
                                    + "                                     <network-information>\n"
                                    + "                                        <network-id>%s</network-id>\n"
                                    + "                                        <onap-model-information>\n"
                                    + "                                             <model-invariant-uuid>%s</model-invariant-uuid>\n"
                                    + "                                             <model-customization-uuid>%s</model-customization-uuid>\n"
                                    + "                                             <model-uuid>%s</model-uuid>\n"
                                    + "                                             <model-version>%s</model-version>\n"
                                    + "                                             <model-name>%s</model-name>\n"
                                    + "                                        </onap-model-information>\n"
                                    + "                                     </network-information>\n"
                                    + "                                     <network-request-input>\n"
                                    + "                                       <network-input-parameters></network-input-parameters>\n"
                                    + "                                     </network-request-input>\n"
                                    + "                                </sdncadapterworkflow:SDNCRequestData>\n"
                                    + "                             </aetgt:SDNCAdapterWorkflowRequest>").formatted(
                                            XmlTool.encode(hdrRequestId), XmlTool.encode(serviceInstanceId),
                                            XmlTool.encode(sdnc_svcAction), XmlTool.encode(hdrRequestId),
                                            XmlTool.encode(sdnc_requestAction), XmlTool.encode(source),
                                            XmlTool.encode(serviceInstanceId), XmlTool.encode(serviceType),
                                            XmlTool.encode(serviceModelInvariantUuid), XmlTool.encode(serviceModelUuid),
                                            XmlTool.encode(serviceModelVersion), XmlTool.encode(serviceModelName),
                                            XmlTool.encode(serviceInstanceId), XmlTool.encode(globalCustomerId),
                                            resourceInstnaceId, XmlTool.encode(modelInvariantUuid),
                                            XmlTool.encode(modelCustomizationUuid), XmlTool.encode(modelUuid),
                                            XmlTool.encode(modelVersion), XmlTool.encode(modelName)).trim();
            }

            String sdncTopologyDeleteRequesAsString = utils.formatXml(sdncTopologyDeleteRequest);
            execution.setVariable("sdncAdapterWorkflowRequest", sdncTopologyDeleteRequesAsString);
            logger.info("sdncAdapterWorkflowRequest - " + "\n" + sdncTopologyDeleteRequesAsString);

        } catch (Exception ex) {
            String exceptionMessage =
                    " Bpmn error encountered in DeleteSDNCCNetworkResource flow. prepareSDNCRequest() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);

        }
        logger.info(" ***** Exit prepareSDNCRequest *****");
    }

    private void setProgressUpdateVariables(DelegateExecution execution, String body) {
        String dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
        execution.setVariable("CVFMI_dbAdapterEndpoint", dbAdapterEndpoint);
        execution.setVariable("CVFMI_updateResOperStatusRequest", body);
    }

    public void prepareUpdateBeforeDeleteSDNCResource(DelegateExecution execution) {
        logger.debug(" *** prepareUpdateBeforeDeleteSDNCResource *** ");
        ResourceInput resourceInputObj = readResourceInput(execution, prefix + "resourceInput");
        String operType = resourceInputObj.getOperationType();
        String resourceCustomizationUuid = resourceInputObj.getResourceModelInfo().getModelCustomizationUuid();
        String serviceInstanceId = resourceInputObj.getServiceInstanceId();
        String operationId = resourceInputObj.getOperationId();
        String progress = "20";
        String status = "processing";
        String statusDescription = "SDCN resource delete invoked";

        // String operationId = stringVariable(execution, "operationId")

        String body = ("\n"
                + "                <soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                        <soapenv:Header/>\n" + "                <soapenv:Body>\n"
                + "                    <ns:updateResourceOperationStatus>\n"
                + "                               <operType>%s</operType>\n"
                + "                               <operationId>%s</operationId>\n"
                + "                               <progress>%s</progress>\n"
                + "                               <resourceTemplateUUID>%s</resourceTemplateUUID>\n"
                + "                               <serviceId>%s</serviceId>\n"
                + "                               <status>%s</status>\n"
                + "                               <statusDescription>%s</statusDescription>\n"
                + "                    </ns:updateResourceOperationStatus>\n" + "                </soapenv:Body>\n"
                + "                </soapenv:Envelope>").formatted(XmlTool.encode(operType),
                        XmlTool.encode(operationId), XmlTool.encode(progress),
                        XmlTool.encode(resourceCustomizationUuid), XmlTool.encode(serviceInstanceId),
                        XmlTool.encode(status), XmlTool.encode(statusDescription));

        setProgressUpdateVariables(execution, body);
        logger.debug(" ***** Exit prepareUpdateBeforeDeleteSDNCResource *****");

    }

    public void prepareUpdateAfterDeleteSDNCResource(DelegateExecution execution) {
        logger.debug(" *** prepareUpdateAfterDeleteSDNCResource *** ");
        ResourceInput resourceInputObj = readResourceInput(execution, prefix + "resourceInput");
        String operType = resourceInputObj.getOperationType();
        String resourceCustomizationUuid = resourceInputObj.getResourceModelInfo().getModelCustomizationUuid();
        String serviceInstanceId = resourceInputObj.getServiceInstanceId();
        String operationId = resourceInputObj.getOperationId();
        String progress = "100";
        String status = "finished";
        String statusDescription = "SDCN resource delete and deactivation completed";

        // String operationId = stringVariable(execution, "operationId")

        String body = ("\n"
                + "                <soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                        <soapenv:Header/>\n" + "                <soapenv:Body>\n"
                + "                    <ns:updateResourceOperationStatus>\n"
                + "                               <operType>%s</operType>\n"
                + "                               <operationId>%s</operationId>\n"
                + "                               <progress>%s</progress>\n"
                + "                               <resourceTemplateUUID>%s</resourceTemplateUUID>\n"
                + "                               <serviceId>%s</serviceId>\n"
                + "                               <status>%s</status>\n"
                + "                               <statusDescription>%s</statusDescription>\n"
                + "                    </ns:updateResourceOperationStatus>\n" + "                </soapenv:Body>\n"
                + "                </soapenv:Envelope>").formatted(XmlTool.encode(operType),
                        XmlTool.encode(operationId), XmlTool.encode(progress),
                        XmlTool.encode(resourceCustomizationUuid), XmlTool.encode(serviceInstanceId),
                        XmlTool.encode(status), XmlTool.encode(statusDescription));

        setProgressUpdateVariables(execution, body);
        logger.debug(" ***** Exit prepareUpdateAfterDeleteSDNCResource *****");
    }

    public void postDeleteSDNCCall(DelegateExecution execution) {
        logger.info(" ***** Started postDeleteSDNCCall *****");
        String responseCode = stringVariable(execution, prefix + "sdncDeleteReturnCode");
        String responseObj = stringVariable(execution, prefix + "SuccessIndicator");

        logger.info("response from sdnc, response code :" + responseCode + "  response object :" + responseObj);
        logger.info(" ***** Exit postDeleteSDNCCall *****");
    }

    public void sendSyncResponse(DelegateExecution execution) {
        logger.debug(" *** sendSyncResponse *** ");

        try {
            String operationStatus = "finished";
            // RESTResponse for main flow
            String resourceOperationResp = ("{\"operationStatus\":\"%s\"}").formatted(operationStatus).trim();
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

    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static ResourceInput readResourceInput(DelegateExecution execution, String name) {
        Object resource = execution.getVariable(name);
        if (resource instanceof ResourceInput) {
            return (ResourceInput) resource;
        }
        return ResourceRequestBuilder.getJsonObject(Objects.toString(resource, null), ResourceInput.class);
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

    public SDNCAdapterUtils getSdncAdapterUtils() {
        return sdncAdapterUtils;
    }

    public void setSdncAdapterUtils(SDNCAdapterUtils sdncAdapterUtils) {
        this.sdncAdapterUtils = sdncAdapterUtils;
    }

    public static final class PrepareSDNCRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteSDNCNetworkResource().prepareSDNCRequest(execution);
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
            new DeleteSDNCNetworkResource().preProcessRequest(execution);
        }
    }

    public static final class PrepareUpdateBeforeDeleteSDNCResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteSDNCNetworkResource().prepareUpdateBeforeDeleteSDNCResource(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteSDNCNetworkResource().sendSyncResponse(execution);
        }
    }

    public static final class PrepareUpdateAfterDeleteSDNCResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteSDNCNetworkResource().prepareUpdateAfterDeleteSDNCResource(execution);
        }
    }
}
