/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * Copyright (C) 2017 Huawei Technologies Co., Ltd. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

import static org.apache.commons.lang3.StringUtils.*;
import jakarta.ws.rs.NotFoundException;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIObjectType;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.infrastructure.workflow.service.ServicePluginFactory;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.JavaDelegate;

/** Prepares and creates an E2E service instance, its resources, and rollback metadata. */
public class DoCreateE2EServiceInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateE2EServiceInstance.class);
    private static final ObjectMapper mapper;

    static {
        mapper = new ObjectMapper();
        mapper.configure(SerializationFeature.WRAP_ROOT_VALUE, true);
    }


    private String prefix = "DCRESI_";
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

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        String msg = "";
        logger.trace("preProcessRequest ");

        try {
            execution.setVariable("prefix", prefix);
            // Inputs
            // requestDetails.subscriberInfo. for AAI GET & PUT & SDNC assignToplology
            String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null); // globalCustomerId
            logger.info(" ***** globalSubscriberId *****" + globalSubscriberId);
            // requestDetails.requestParameters. for AAI PUT & SDNC assignTopology
            String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
            logger.info(" ***** serviceType *****" + serviceType);
            // requestDetails.requestParameters. for SDNC assignTopology
            String productFamilyId = Objects.toString(execution.getVariable("productFamilyId"), null); // AAI
                                                                                                       // productFamilyId

            if (isBlank(globalSubscriberId)) {
                msg = "Input globalSubscriberId is null";
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            if (isBlank(serviceType)) {
                msg = "Input serviceType is null";
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            if (productFamilyId == null) {
                execution.setVariable("productFamilyId", "");
            }

            String sdncCallbackUrl = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (isBlank(sdncCallbackUrl)) {
                msg = "URN_mso_workflow_sdncadapter_callback is null";
                logger.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }
            execution.setVariable("sdncCallbackUrl", sdncCallbackUrl);
            logger.info("SDNC Callback URL: " + sdncCallbackUrl);

            // requestDetails.modelInfo.for AAI PUT servieInstanceData
            // requestDetails.requestInfo. for AAI GET/PUT serviceInstanceData
            String serviceInstanceName = Objects.toString(execution.getVariable("serviceInstanceName"), null);
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            String uuiRequest = Objects.toString(execution.getVariable("uuiRequest"), null);
            String modelInvariantUuid = JsonUtils.getJsonValue(uuiRequest, "service.serviceInvariantUuid");
            String modelUuid = JsonUtils.getJsonValue(uuiRequest, "service.serviceUuid");
            String serviceModelName = JsonUtils.getJsonValue(uuiRequest, "service.parameters.templateName");
            execution.setVariable("serviceModelName", serviceModelName);
            // aai serviceType and Role can be setted as fixed value now.
            String aaiServiceType = "E2E Service";
            String aaiServiceRole = "E2E Service";

            execution.setVariable("modelInvariantUuid", modelInvariantUuid);
            execution.setVariable("modelUuid", modelUuid);

            // AAI PUT
            String oStatus = Objects.toString(execution.getVariable("initialStatus"), "");
            if ("TRANSPORT".equalsIgnoreCase(serviceType)) {
                oStatus = "Created";
            }

            ServiceInstance si = new ServiceInstance();
            si.setServiceInstanceName(serviceInstanceName);
            si.setServiceType(aaiServiceType);
            si.setServiceRole(aaiServiceRole);
            si.setOrchestrationStatus(oStatus);
            si.setModelInvariantId(modelInvariantUuid);
            si.setModelVersionId(modelUuid);
            si.setInputParameters(uuiRequest);
            execution.setVariable("serviceInstanceData", si);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit preProcessRequest ");
    }

   public void prepareDecomposeService(DelegateExecution execution) {
        try {
            logger.trace("Inside prepareDecomposeService of create generic e2e service ");
            String modelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
            String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
            //here modelVersion is not set, we use modelUuid to decompose the service.
            String serviceModelInfo = """
                    {
                    "modelInvariantUuid":"%s",
                    "modelUuid":"%s",
                    "modelVersion":""
                     }
                    """.formatted(modelInvariantUuid, modelUuid).stripTrailing();
            execution.setVariable("serviceModelInfo", serviceModelInfo);

            logger.trace("Completed prepareDecomposeService of  create generic e2e service ");
        } catch (Exception ex) {
            // try error in method block
            String exceptionMessage = "Bpmn error encountered in  create generic e2e service flow. Unexpected Error from method prepareDecomposeService() - " + ex.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);
        }
     }

    public void processDecomposition(DelegateExecution execution) {
        logger.trace("Inside processDecomposition() of  create generic e2e service flow ");
        try {
            ServiceDecomposition serviceDecomposition =
                    (ServiceDecomposition) execution.getVariable("serviceDecomposition");
        } catch (Exception ex) {
            String exceptionMessage =
                    "Bpmn error encountered in  create generic e2e service flow. processDecomposition() - "
                            + ex.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);
        }
    }

    public void doServicePreOperation(DelegateExecution execution) {
        // we need a service plugin platform here.
        ServiceDecomposition serviceDecomposition =
                (ServiceDecomposition) execution.getVariable("serviceDecomposition");
        String uuiRequest = Objects.toString(execution.getVariable("uuiRequest"), null);
        String newUuiRequest = ServicePluginFactory.getInstance().preProcessService(serviceDecomposition, uuiRequest);
        execution.setVariable("uuiRequest", newUuiRequest);
    }

    public void doServiceHoming(DelegateExecution execution) {
        // we need a service plugin platform here.
        ServiceDecomposition serviceDecomposition =
                (ServiceDecomposition) execution.getVariable("serviceDecomposition");
        String uuiRequest = Objects.toString(execution.getVariable("uuiRequest"), null);
        String newUuiRequest = ServicePluginFactory.getInstance().doServiceHoming(serviceDecomposition, uuiRequest);
        execution.setVariable("uuiRequest", newUuiRequest);
    }

    public void postProcessAAIGET(DelegateExecution execution) {
        logger.trace("postProcessAAIGET ");
        String msg = "";

        try {
            String serviceInstanceName = Objects.toString(execution.getVariable("serviceInstanceName"), null);
            boolean succInAAI = Boolean.TRUE.equals(execution.getVariable("GENGS_SuccessIndicator"));
            if (!succInAAI) {
                failLookup(execution, serviceInstanceName, "Exception in DoCreateServiceInstance.postProcessAAIGET. ");
            } else {
                boolean foundInAAI = Boolean.TRUE.equals(execution.getVariable("GENGS_FoundIndicator"));
                if (foundInAAI) {
                    logger.info("Found Service-instance in AAI");
                    msg = "ServiceInstance already exists in AAI:" + serviceInstanceName;
                    logger.info(msg);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500, msg);
                }
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in DoCreateServiceInstance.postProcessAAIGET. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit postProcessAAIGET ");
    }

    // TODO use create if not exist
    public void createServiceInstance(DelegateExecution execution) {
        logger.trace("createServiceInstance ");
        String msg = "";
        String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
        try {
            ServiceInstance si = (ServiceInstance) execution.getVariable("serviceInstanceData");

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(Objects.toString(execution.getVariable("globalSubscriberId"), null))
                    .serviceSubscription(Objects.toString(execution.getVariable("serviceType"), null))
                    .serviceInstance(serviceInstanceId));
            client.create(uri, si);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            // start rollback set up
            RollbackData rollbackData = new RollbackData();
            Object disableRollback = execution.getVariable("disableRollback");
            rollbackData.put("SERVICEINSTANCE", "disableRollback", String.valueOf(disableRollback));
            rollbackData.put("SERVICEINSTANCE", "rollbackAAI", "true");
            rollbackData.put("SERVICEINSTANCE", "serviceInstanceId", serviceInstanceId);
            rollbackData.put("SERVICEINSTANCE", "subscriptionServiceType",
                    Objects.toString(execution.getVariable("subscriptionServiceType"), null));
            rollbackData.put("SERVICEINSTANCE", "globalSubscriberId",
                    Objects.toString(execution.getVariable("globalSubscriberId"), null));
            execution.setVariable("rollbackData", rollbackData);

            msg = "Exception in DoCreateServiceInstance.createServiceInstance. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit createServiceInstance ");
    }

    public void createCustomRelationship(DelegateExecution execution) {
        logger.trace("createCustomRelationship ");
        String msg = "";
        try {
            String uuiRequest = Objects.toString(execution.getVariable("uuiRequest"), null);
            String vpnName = isNeedProcessCustomRelationship(uuiRequest);

            if (null != vpnName) {
                logger.debug("fetching resource-link information for the given sotnVpnName:" + vpnName);
                // fetch the service instance to link the relationship
                AAIResourcesClient client = new AAIResourcesClient();
                AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIObjectType.NODES_QUERY)
                        .queryParam("search-node-type", "service-instance")
                        .queryParam("filter", "service-instance-name:EQUALS:" + vpnName);
                AAIResultWrapper aaiResult = client.get(uri, NotFoundException.class);
                Map<String, Object> result = aaiResult.asMap();
                List<Object> resources = (List<Object>) result.getOrDefault("result-data", Collections.emptyList());
                if (resources.size() > 0) {
                    String relationshipUrl =
                            Objects.toString(((Map<?, ?>) resources.get(0)).get("resource-link"), null);

                    final Relationship body = new Relationship();
                    body.setRelatedLink(relationshipUrl);

                    createRelationShipInAAI(execution, body);
                } else {
                    logger.warn("No resource-link found for the given sotnVpnName:" + vpnName);
                }

            } else {
                logger.error("VPNName not found in request input");
            }



        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {

            msg = "Exception in DoCreateE2EServiceInstance.createCustomRelationship. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit createCustomRelationship ");
    }

    private void createRelationShipInAAI(DelegateExecution execution, final Relationship relationship) {
        logger.trace("createRelationShipInAAI ");
        String msg = "";
        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(Objects.toString(execution.getVariable("globalSubscriberId"), null))
                    .serviceSubscription(Objects.toString(execution.getVariable("serviceType"), null))
                    .serviceInstance(serviceInstanceId)).relationshipAPI();
            client.create(uri, relationship);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {

            msg = "Exception in DoCreateE2EServiceInstance.createRelationShipInAAI. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit createRelationShipInAAI ");

    }

    private String isNeedProcessCustomRelationship(String uuiRequest) {
        String requestInput = JsonUtils.getJsonValue(uuiRequest, "service.parameters.requestInputs");
        Map<?, ?> requestInputObject = getJsonObject(requestInput, Map.class);
        if (requestInputObject == null) {
            return null;
        }

        var firstKey = requestInputObject.entrySet().stream()
                .filter(entry -> entry.getKey().toString().contains("_sotnVpnName")).findFirst();
        if (firstKey.isPresent()) {
            return Objects.toString(firstKey.get().getValue(), null);
        }

        return null;
    }

    private static <T> T getJsonObject(String jsonstr, Class<T> type) {
        try {
            return mapper.readValue(jsonstr, type);
        } catch (IOException e) {
            logger.error("{} {} fail to unMarshal json", MessageEnum.RA_NS_EXC.toString(),
                    ErrorCode.BusinessProcessError.getValue(), e);
        }
        return null;
    }


    /**
     * Gets the service instance and its relationships from aai
     */
    public void getServiceInstance(DelegateExecution execution) {
        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
            String serviceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

            AAIResourcesClient resourceClient = new AAIResourcesClient();
            AAIResourceUri serviceInstanceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(serviceInstanceId));
            AAIResultWrapper wrapper = resourceClient.get(serviceInstanceUri, NotFoundException.class);

            Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
            execution.setVariable("serviceInstanceName", si.get().getServiceInstanceName());

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Internal Error in getServiceInstance: " + ex.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void postProcessAAIGET2(DelegateExecution execution) {
        logger.trace("postProcessAAIGET2 ");
        String msg = "";

        try {
            String serviceInstanceName = Objects.toString(execution.getVariable("serviceInstanceName"), null);
            boolean succInAAI = Boolean.TRUE.equals(execution.getVariable("GENGS_SuccessIndicator"));
            if (!succInAAI) {
                failLookup(execution, serviceInstanceName, "Exception in DoCreateServiceInstance.postProcessAAIGET2 ");
            } else {
                boolean foundInAAI = Boolean.TRUE.equals(execution.getVariable("GENGS_FoundIndicator"));
                if (foundInAAI) {
                    String aaiService = Objects.toString(execution.getVariable("GENGS_service"), null);
                    if (!isBlank(aaiService)
                            && Boolean.TRUE.equals(utils.nodeExists(aaiService, "service-instance-name"))) {
                        execution.setVariable("serviceInstanceName",
                                utils.getNodeText(aaiService, "service-instance-name"));
                        logger.info("Found Service-instance in AAI.serviceInstanceName:"
                                + execution.getVariable("serviceInstanceName"));
                    }
                }
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in DoCreateServiceInstance.postProcessAAIGET2 " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit postProcessAAIGET2 ");
    }

    private void failLookup(DelegateExecution execution, String name, String message) {
        // Preserve the workflow error from the old unary-plus expression in the logging statement.
        String detail = name == null ? "Cannot invoke method positive() on null object"
                : "No signature of method: java.lang.String.positive() is applicable for argument types: () values: []";
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message + detail);
    }

    public void preProcessRollback(DelegateExecution execution) {
        logger.trace("preProcessRollback ");
        try {

            Object workflowException = execution.getVariable("WorkflowException");

            if (workflowException instanceof WorkflowException) {
                logger.info("Prev workflowException: " + ((WorkflowException) workflowException).getErrorMessage());
                execution.setVariable("prevWorkflowException", workflowException);
                // execution.setVariable("WorkflowException", null)
            }
        } catch (BpmnError e) {
            logger.info("BPMN Error during preProcessRollback");
        } catch (Exception ex) {
            String msg = "Exception in preProcessRollback. " + ex.getMessage();
            logger.info(msg);
        }
        logger.trace("Exit preProcessRollback ");
    }

    public void postProcessRollback(DelegateExecution execution) {
        logger.trace("postProcessRollback ");
        String msg = "";
        try {
            Object workflowException = execution.getVariable("prevWorkflowException");
            if (workflowException instanceof WorkflowException) {
                logger.info("Setting prevException to WorkflowException: ");
                execution.setVariable("WorkflowException", workflowException);
            }
            execution.setVariable("rollbackData", null);
        } catch (BpmnError b) {
            logger.info("BPMN Error during postProcessRollback");
            throw b;
        } catch (Exception ex) {
            msg = "Exception in postProcessRollback. " + ex.getMessage();
            logger.info(msg);
        }
        logger.trace("Exit postProcessRollback ");
    }

    public void preInitResourcesOperStatus(DelegateExecution execution) {
        logger.trace("STARTED preInitResourcesOperStatus Process ");
        try {
            String serviceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            String operationId = Objects.toString(execution.getVariable("operationId"), null);
            String operationType = Objects.toString(execution.getVariable("operationType"), null);
            String resourceTemplateUUIDs = "";
            logger.info("Generated new operation for Service Instance serviceId:" + serviceId + " operationId:" + operationId + " operationType:" + operationType);
            serviceId = UriUtils.encode(serviceId,"UTF-8");
            execution.setVariable("serviceInstanceId", serviceId);
            execution.setVariable("operationId", operationId);
            execution.setVariable("operationType", operationType);
            ServiceDecomposition serviceDecomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            List<Resource>  resourceList = serviceDecomposition.getServiceResources();

            for (Resource resource : resourceList) {
                    resourceTemplateUUIDs  = resourceTemplateUUIDs + resource.getModelInfo().getModelCustomizationUuid() + ":";
            }

            String dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.db.endpoint");
            execution.setVariable("CVFMI_dbAdapterEndpoint", dbAdapterEndpoint);
            logger.info("DB Adapter Endpoint is: " + dbAdapterEndpoint);

            String payload =
                """
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                        xmlns:ns="http://org.onap.so/requestsdb">
                        <soapenv:Header/>
                        <soapenv:Body>
                            <ns:initResourceOperationStatus xmlns:ns="http://org.onap.so/requestsdb">
                                <serviceId>%s</serviceId>
                                <operationId>%s</operationId>
                                <operationType>%s</operationType>
                                <resourceTemplateUUIDs>%s</resourceTemplateUUIDs>
                            </ns:initResourceOperationStatus>
                        </soapenv:Body>
                    </soapenv:Envelope>
                    """.formatted(MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(operationId), MsoUtils.xmlEscape(operationType), MsoUtils.xmlEscape(resourceTemplateUUIDs)).stripTrailing();

            payload = utils.formatXml(payload);
            execution.setVariable("CVFMI_initResOperStatusRequest", payload);
            logger.info("Outgoing initResourceOperationStatus: \n" + payload);
            logger.debug("CreateVfModuleInfra Outgoing initResourceOperationStatus Request: " + payload);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preInitResourcesOperStatus.", "BPMN",
                    ErrorCode.UnknownError.getValue(), e);
            execution.setVariable("CVFMI_ErrorResponse", "Error Occurred during preInitResourcesOperStatus Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preInitResourcesOperStatus Process ");
    }

    // if site location is in local Operator, create all resources in local ONAP
    // if site location is in 3rd Operator, only process sp-partner to create all resources in 3rd ONAP
    public void doProcessSiteLocation(DelegateExecution execution) {
        logger.trace("======== Start doProcessSiteLocation Process ======== ");
        ServiceDecomposition serviceDecomposition =
                (ServiceDecomposition) execution.getVariable("serviceDecomposition");
        String uuiRequest = Objects.toString(execution.getVariable("uuiRequest"), null);
        uuiRequest = ServicePluginFactory.getInstance().doProcessSiteLocation(serviceDecomposition, uuiRequest);
        execution.setVariable("uuiRequest", uuiRequest);
        execution.setVariable("serviceDecomposition", serviceDecomposition);

        logger.trace("======== COMPLETED doProcessSiteLocation Process ======== ");
    }

    // Allocate cross link TPs(terminal points) for sotn network only
    public void doTPResourcesAllocation(DelegateExecution execution) {
        logger.trace("======== Start doTPResourcesAllocation Process ======== ");
        ServiceDecomposition serviceDecomposition =
                (ServiceDecomposition) execution.getVariable("serviceDecomposition");
        String uuiRequest = Objects.toString(execution.getVariable("uuiRequest"), null);
        uuiRequest = ServicePluginFactory.getInstance().doTPResourcesAllocation(execution, uuiRequest);
        execution.setVariable("uuiRequest", uuiRequest);
        logger.trace("======== COMPLETED doTPResourcesAllocation Process ======== ");
    }

    // prepare input param for using DoCreateResources.bpmn
    public void preProcessForAddResource(DelegateExecution execution) {
        logger.trace("STARTED preProcessForAddResource Process ");

        ServiceDecomposition serviceDecomposition =
                (ServiceDecomposition) execution.getVariable("serviceDecomposition");
        List<Resource> addResourceList = serviceDecomposition.getServiceResources();
        execution.setVariable("addResourceList", addResourceList);

        boolean isCreateResourceListValid = true;
        if (addResourceList == null || addResourceList.isEmpty()) {
            isCreateResourceListValid = false;
        }

        execution.setVariable("isCreateResourceListValid", isCreateResourceListValid);

        logger.trace("COMPLETED preProcessForAddResource Process ");
    }

    public void postProcessForAddResource(DelegateExecution execution) {
        // do nothing now

    }

    public static class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static class PreProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().preProcessRollback(execution);
        }
    }

    public static class PostProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().postProcessRollback(execution);
        }
    }

    public static class CreateServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().createServiceInstance(execution);
        }
    }

    public static class ProcessDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().processDecomposition(execution);
        }
    }

    public static class PrepareDecomposeService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().prepareDecomposeService(execution);
        }
    }

    public static class PreInitResourcesOperStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().preInitResourcesOperStatus(execution);
        }
    }

    public static class PreProcessForAddResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().preProcessForAddResource(execution);
        }
    }

    public static class PostProcessForAddResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().postProcessForAddResource(execution);
        }
    }

    public static class DoProcessSiteLocation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().doProcessSiteLocation(execution);
        }
    }

    public static class DoTPResourcesAllocation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().doTPResourcesAllocation(execution);
        }
    }

    public static class CreateCustomRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateE2EServiceInstance().createCustomRelationship(execution);
        }
    }

}
