/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.OwningEntity;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.CatalogDbUtils;
import org.onap.so.bpmn.common.scripts.CatalogDbUtilsFactory;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.ServiceInstance;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.infrastructure.aai.groovyflows.AAICreateResources;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Creates an AAI service instance and prepares the corresponding SDNC assignment and rollback. */
public class DoCreateServiceInstance extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(DoCreateServiceInstance.class);
    private static final String SERVICE_INSTANCE_ROLLBACK = "SERVICEINSTANCE";

    private String prefix = "DCRESI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private CatalogDbUtils catalogDbUtils = new CatalogDbUtilsFactory().create();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        try {
            execution.setVariable("prefix", prefix);
            Object rollbackData = execution.getVariable("rollbackData");
            execution.setVariable("rollbackData", rollbackData == null ? new RollbackData() : rollbackData);
            setBasicDBAuthHeader(execution, execution.getVariable("isDebugLogEnabled"));

            requireInput(execution, variable(execution, "globalSubscriberId"), "Input globalSubscriberId is null");
            requireInput(execution, variable(execution, "subscriptionServiceType"),
                    "Input subscriptionServiceType is null");
            if (execution.getVariable("productFamilyId") == null) {
                execution.setVariable("productFamilyId", "");
            }

            String callbackUrl = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            requireInput(execution, callbackUrl, "mso.workflow.sdncadapter.callback is null");
            execution.setVariable("sdncCallbackUrl", callbackUrl);

            String serviceInstanceName = "";
            String serviceInstanceId = "";
            String serviceType = "";
            String serviceRole = "";
            String modelInvariantUuid = "";
            String modelVersion = "";
            String modelUuid = "";
            String modelName = "";

            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            if (decomposition != null) {
                serviceType = Objects.toString(decomposition.getServiceType(), "");
                serviceRole = Objects.toString(decomposition.getServiceRole(), "");
                ServiceInstance instance = decomposition.getServiceInstance();
                if (instance != null) {
                    serviceInstanceId = Objects.toString(instance.getInstanceId(), "");
                    serviceInstanceName = Objects.toString(instance.getInstanceName(), "");
                    execution.setVariable("serviceInstanceId", serviceInstanceId);
                    execution.setVariable("serviceInstanceName", serviceInstanceName);
                }

                ModelInfo model = decomposition.getModelInfo();
                if (model == null) {
                    exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input serviceModelInfo is null");
                } else {
                    modelInvariantUuid = Objects.toString(model.getModelInvariantUuid(), "");
                    modelVersion = Objects.toString(model.getModelVersion(), "");
                    modelUuid = Objects.toString(model.getModelUuid(), "");
                    modelName = Objects.toString(model.getModelName(), "");
                }
            } else {
                serviceInstanceName = Objects.toString(execution.getVariable("serviceInstanceName"), "");
                serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), "");
                String model = variable(execution, "serviceModelInfo");
                requireInput(execution, model, "Input serviceModelInfo is null");
                modelInvariantUuid = Objects.toString(JsonUtils.getJsonValue(model, "modelInvariantUuid"), "");
                modelVersion = Objects.toString(JsonUtils.getJsonValue(model, "modelVersion"), "");
                modelUuid = Objects.toString(JsonUtils.getJsonValue(model, "modelUuid"), "");
                modelName = Objects.toString(JsonUtils.getJsonValue(model, "modelName"), "");
            }

            execution.setVariable("serviceType", serviceType);
            execution.setVariable("serviceRole", serviceRole);
            execution.setVariable("serviceInstanceName", serviceInstanceName);
            execution.setVariable("modelInvariantUuid", modelInvariantUuid);
            execution.setVariable("modelVersion", modelVersion);
            execution.setVariable("modelUuid", modelUuid);
            execution.setVariable("modelName", modelName);

            configureSdnc(execution, serviceType);
            execution.setVariable("checkAAI", false);
            if (!isBlank(variable(execution, "serviceInstanceName"))) {
                execution.setVariable("checkAAI", true);
            }
            requireInput(execution, serviceInstanceId, "Input serviceInstanceId is null");
            execution.setVariable("siParamsXml", serviceInputParameters(execution));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            documentError(execution, "Exception in preProcessRequest ", ex);
        }
    }

    private void configureSdnc(DelegateExecution execution, String serviceType) {
        String serviceTypes = Objects.toString(UrnPropertiesReader.getVariable("sdnc.si.svc.types", execution), "");
        boolean isSdncService = Arrays.stream(serviceTypes.split("\\s*,\\s*")).anyMatch(serviceType::equalsIgnoreCase);
        execution.setVariable("sendToSDNC", true);
        if ("1610".equals(execution.getVariable("sdncVersion")) && !isSdncService) {
            execution.setVariable("sendToSDNC", false);
            requireInput(execution, variable(execution, "serviceInstanceName"),
                    "Input serviceInstanceName must be provided for alacarte");
        }
    }

    private String serviceInputParameters(DelegateExecution execution) {
        Map<?, ?> parameters = (Map<?, ?>) execution.getVariable("serviceInputParams");
        if (parameters == null) {
            return "";
        }

        StringBuilder xml = new StringBuilder("<service-input-parameters>");
        for (Map.Entry<?, ?> entry : parameters.entrySet()) {
            String name = Objects.toString(entry.getKey(), null);
            String value = Objects.toString(entry.getValue(), null);
            xml.append(("\t<param>\n" + "\t\t\t\t\t\t\t<name>%s</name>\n" + "\t\t\t\t\t\t\t<value>%s</value>\n"
                    + "\t\t\t\t\t\t\t</param>\n" + "\t\t\t\t\t\t\t").formatted(MsoUtils.xmlEscape(name),
                            MsoUtils.xmlEscape(value)));
        }
        return xml.append("</service-input-parameters>").toString();
    }

    private void requireInput(DelegateExecution execution, String value, String message) {
        if (isBlank(value)) {
            logger.debug(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, message);
        }
    }

    public void getAAICustomerById(DelegateExecution execution) {
        try {
            String globalCustomerId = variable(execution, "globalSubscriberId");
            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalCustomerId));
            if (!getAAIClient().exists(uri)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "GlobalCustomerId:" + globalCustomerId + " not found (404) in AAI");
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            documentError(execution, "Exception in getAAICustomerById. ", ex);
        }
    }

    public void putServiceInstance(DelegateExecution execution) {
        String instanceId = variable(execution, "serviceInstanceId");
        try {
            String serviceType = variable(execution, "serviceType");
            String status = variable(execution, "initialStatus");
            if ("TRANSPORT".equalsIgnoreCase(serviceType)) {
                status = "Created";
            } else if (status == null || status.isEmpty()) {
                status = "Active";
            }
            String invariant = variable(execution, "modelInvariantUuid");

            String environmentContext = "";
            String workloadContext = "";
            try {
                String resourceData =
                        catalogDbUtils.getServiceResourcesByServiceModelInvariantUuidString(execution, invariant);
                environmentContext = Objects
                        .toString(JsonUtils.getJsonValue(resourceData, "serviceResources.environmentContext"), "");
                workloadContext =
                        Objects.toString(JsonUtils.getJsonValue(resourceData, "serviceResources.workloadContext"), "");
            } catch (BpmnError error) {
                throw error;
            } catch (Exception ex) {
                documentError(execution, "Exception in preProcessRequest ", ex);
            }

            org.onap.aai.domain.yang.ServiceInstance instance = new org.onap.aai.domain.yang.ServiceInstance();
            instance.setServiceInstanceName(variable(execution, "serviceInstanceName"));
            instance.setServiceType(serviceType);
            instance.setServiceRole(variable(execution, "serviceRole"));
            instance.setOrchestrationStatus(status);
            instance.setModelInvariantId(invariant);
            instance.setModelVersionId(variable(execution, "modelUuid"));
            instance.setEnvironmentContext(environmentContext);
            instance.setWorkloadContext(workloadContext);

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(variable(execution, "globalSubscriberId"))
                    .serviceSubscription(variable(execution, "subscriptionServiceType")).serviceInstance(instanceId));
            client.create(uri, instance);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            if (rollbackData == null) {
                rollbackData = new RollbackData();
            }
            rollbackData.put(SERVICE_INSTANCE_ROLLBACK, "disableRollback",
                    Objects.toString(execution.getVariable("disableRollback")));
            rollbackData.put(SERVICE_INSTANCE_ROLLBACK, "rollbackAAI", "true");
            rollbackData.put(SERVICE_INSTANCE_ROLLBACK, "serviceInstanceId", instanceId);
            rollbackData.put(SERVICE_INSTANCE_ROLLBACK, "subscriptionServiceType",
                    variable(execution, "subscriptionServiceType"));
            rollbackData.put(SERVICE_INSTANCE_ROLLBACK, "globalSubscriberId",
                    variable(execution, "globalSubscriberId"));
            execution.setVariable("rollbackData", rollbackData);
            documentError(execution, "Exception in DoCreateServiceInstance.putServiceInstance. ", ex);
        }
    }

    public void preProcessSDNCAssignRequest(DelegateExecution execution) {
        try {
            Object instanceId = execution.getVariable("serviceInstanceId");
            String requestId = UUID.randomUUID().toString();
            String msoAction = "TRANSPORT".equalsIgnoreCase(variable(execution, "serviceType")) ? "TRANSPORT" : "";
            String request =
                    ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                            + "\t\t\t\t   <sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:SvcAction>assign</sdncadapter:SvcAction>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:SvcOperation>service-topology-operation</sdncadapter:SvcOperation>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:MsoAction>%s</sdncadapter:MsoAction>\n"
                            + "\t\t\t\t\t</sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t<sdncadapterworkflow:SDNCRequestData>\n" + "\t\t\t\t\t<request-information>\n"
                            + "\t\t\t\t\t\t<request-id>%s</request-id>\n" + "\t\t\t\t\t\t<source>MSO</source>\n"
                            + "\t\t\t\t\t\t<notification-url/>\n" + "\t\t\t\t\t\t<order-number/>\n"
                            + "\t\t\t\t\t\t<order-version/>\n"
                            + "\t\t\t\t\t\t<request-action>CreateServiceInstance</request-action>\n"
                            + "\t\t\t\t\t</request-information>\n" + "\t\t\t\t\t<service-information>\n"
                            + "\t\t\t\t\t\t<service-id>%s</service-id>\n"
                            + "\t\t\t\t\t\t<subscription-service-type>%s</subscription-service-type>\n"
                            + "\t\t\t\t\t\t<onap-model-information>\n"
                            + "\t\t\t\t\t         <model-invariant-uuid>%s</model-invariant-uuid>\n"
                            + "\t\t\t\t\t         <model-uuid>%s</model-uuid>\n"
                            + "\t\t\t\t\t         <model-version>%s</model-version>\n"
                            + "\t\t\t\t\t         <model-name>%s</model-name>\n"
                            + "\t\t\t\t\t    </onap-model-information>\n"
                            + "\t\t\t\t\t\t<service-instance-id>%s</service-instance-id>\n"
                            + "\t\t\t\t\t\t<subscriber-name/>\n"
                            + "\t\t\t\t\t\t<global-customer-id>%s</global-customer-id>\n"
                            + "\t\t\t\t\t</service-information>\n" + "\t\t\t\t\t<service-request-input>\n"
                            + "\t\t\t\t\t\t<service-instance-name>%s</service-instance-name>\n" + "\t\t\t\t\t\t%s\n"
                            + "\t\t\t\t\t</service-request-input>\n"
                            + "\t\t\t\t</sdncadapterworkflow:SDNCRequestData>\n"
                            + "\t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(
                                    MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(instanceId),
                                    escapedVariable(execution, "sdncCallbackUrl"), MsoUtils.xmlEscape(msoAction),
                                    escapedVariable(execution, "msoRequestId"),
                                    escapedVariable(execution, "productFamilyId"),
                                    escapedVariable(execution, "subscriptionServiceType"),
                                    escapedVariable(execution, "modelInvariantUuid"),
                                    escapedVariable(execution, "modelUuid"), escapedVariable(execution, "modelVersion"),
                                    escapedVariable(execution, "modelName"), MsoUtils.xmlEscape(instanceId),
                                    escapedVariable(execution, "globalSubscriberId"),
                                    escapedVariable(execution, "serviceInstanceName"),
                                    execution.getVariable("siParamsXml"));
            String assign = utils.formatXml(request);
            execution.setVariable("sdncAssignRequest", assign);

            String deleteId = UUID.randomUUID().toString();
            String delete =
                    assign.replace(">assign<", ">delete<").replace(">CreateServiceInstance<", ">DeleteServiceInstance<")
                            .replace(">" + requestId + "<", ">" + deleteId + "<");
            String deactivateId = UUID.randomUUID().toString();
            String deactivate =
                    delete.replace(">delete<", ">deactivate<").replace(">" + deleteId + "<", ">" + deactivateId + "<");
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            if (rollbackData != null) {
                rollbackData.put(SERVICE_INSTANCE_ROLLBACK, "sdncDeactivate", deactivate);
                rollbackData.put(SERVICE_INSTANCE_ROLLBACK, "sdncDelete", delete);
                execution.setVariable("rollbackData", rollbackData);
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            documentError(execution, "Exception in preProcessSDNCAssignRequest. ", ex);
        }
    }

    public void postProcessSDNCAssign(DelegateExecution execution) {
        WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
        boolean successful = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));
        String response = variable(execution, "sdncAdapterResponse");

        SDNCAdapterUtils adapter = new SDNCAdapterUtils();
        adapter.validateSDNCResponse(execution, response, workflowException, successful);
        if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            if (rollbackData != null) {
                rollbackData.put(SERVICE_INSTANCE_ROLLBACK, "rollbackSDNC", "true");
                execution.setVariable("rollbackData", rollbackData);
            }
        } else {
            logger.debug("Bad Response from SDNC Adapter for service-instance assign");
            throw new BpmnError("MSOWorkflowException");
        }
    }

    public void postProcessAAIGET2(DelegateExecution execution) {
        try {
            String serviceInstanceName = variable(execution, "serviceInstanceName");
            if (!Boolean.TRUE.equals(execution.getVariable("GENGS_SuccessIndicator"))) {
                // A failed lookup previously hit the unary-plus expression in the logging statement.
                String detail = serviceInstanceName == null ? "Cannot invoke method positive() on null object"
                        : "No signature of method: java.lang.String.positive() is applicable for argument types: () values: []";
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                        "Exception in DoCreateServiceInstance.postProcessAAIGET2 " + detail);
            } else if (Boolean.TRUE.equals(execution.getVariable("GENGS_FoundIndicator"))) {
                String aaiService = variable(execution, "GENGS_service");
                if (!isBlank(aaiService)
                        && Boolean.TRUE.equals(utils.nodeExists(aaiService, "service-instance-name"))) {
                    execution.setVariable("serviceInstanceName",
                            utils.getNodeText(aaiService, "service-instance-name"));
                }
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            documentError(execution, "Exception in DoCreateServiceInstance.postProcessAAIGET2 ", ex);
        }
    }

    public void preProcessRollback(DelegateExecution execution) {
        try {
            Object error = execution.getVariable("WorkflowException");
            if (error instanceof WorkflowException) {
                execution.setVariable("prevWorkflowException", error);
            }
        } catch (Exception ex) {
            logger.debug("Exception in preProcessRollback", ex);
        }
    }

    public void postProcessRollback(DelegateExecution execution) {
        try {
            Object error = execution.getVariable("prevWorkflowException");
            if (error instanceof WorkflowException) {
                execution.setVariable("WorkflowException", error);
            }
            execution.setVariable("rollbackData", null);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            logger.debug("Exception in postProcessRollback", ex);
        }
    }

    public void createProject(DelegateExecution execution) {
        String request = variable(execution, "requestJson");
        String projectName = JsonUtils.getJsonValue(request, "requestDetails.project.projectName");
        String instance = variable(execution, "serviceInstanceId");
        if (projectName == null || projectName.isEmpty()) {
            logger.debug("Project Name was not found in input. Skipping task...");
            return;
        }

        try {
            new AAICreateResources().createAAIProject(projectName, instance);
        } catch (Exception ex) {
            logger.error("Could not create project {}", projectName, ex);
            documentError(execution, "Exception in createProject. ", ex);
        }
    }

    public void createOwningEntity(DelegateExecution execution) {
        String request = variable(execution, "requestJson");
        String entityId = JsonUtils.getJsonValue(request, "requestDetails.owningEntity.owningEntityId");
        String entityName = JsonUtils.getJsonValue(request, "requestDetails.owningEntity.owningEntityName");
        String instance = variable(execution, "serviceInstanceId");
        String message = "";
        try {
            AAICreateResources resources = new AAICreateResources();
            if (entityId == null || entityId.isEmpty()) {
                message = "Exception in createOwningEntity. OwningEntityId is null in input.";
                throw new IllegalStateException(message);
            }
            if (resources.existsOwningEntity(entityId)) {
                resources.connectOwningEntityandServiceInstance(entityId, instance);
                return;
            }
            if (entityName == null || entityName.isEmpty()) {
                message =
                        "Exception in createOwningEntity. Can't create an owningEntity without an owningEntityName in input.";
                throw new IllegalStateException(message);
            }
            Optional<OwningEntity> existing = resources.getOwningEntityNames(entityName);
            if (existing.isPresent()) {
                message = "Exception in createOwningEntity. Can't create OwningEntity as name already exists in AAI "
                        + "associated with a different owning-entity-id (name must be unique).";
                throw new IllegalStateException(message);
            }
            resources.createAAIOwningEntity(entityId, entityName, instance);
        } catch (Exception ex) {
            logger.error("Could not create owning entity {}", entityId, ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    public void processJavaException(DelegateExecution execution) {
        try {
            String message = "Caught a Java Lang Exception in DoCreateServiceInstance";
            execution.setVariable("UnexpectedError", message);
            exceptionUtil.buildWorkflowException(execution, 500, message);
        } catch (Exception ex) {
            logger.debug("Caught Exception during processJavaException Method", ex);
            execution.setVariable("UnexpectedError", "Exception in processJavaException");
            exceptionUtil.buildWorkflowException(execution, 500, "Exception in processJavaException method");
        }
    }

    private void documentError(DelegateExecution execution, String stage, Exception ex) {
        String message = stage + ex.getMessage();
        logger.debug(message);
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
    }

    private static String variable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static String escapedVariable(DelegateExecution execution, String name) {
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

    public CatalogDbUtils getCatalogDbUtils() {
        return catalogDbUtils;
    }

    public void setCatalogDbUtils(CatalogDbUtils catalogDbUtils) {
        this.catalogDbUtils = catalogDbUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class GetAAICustomerById implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstance().getAAICustomerById(execution);
        }
    }

    public static final class PutServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstance().putServiceInstance(execution);
        }
    }

    public static final class CreateProject implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstance().createProject(execution);
        }
    }

    public static final class CreateOwningEntity implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstance().createOwningEntity(execution);
        }
    }

    public static final class PreProcessSDNCAssignRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstance().preProcessSDNCAssignRequest(execution);
        }
    }

    public static final class PostProcessSDNCAssign implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstance().postProcessSDNCAssign(execution);
        }
    }

    public static final class PreProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstance().preProcessRollback(execution);
        }
    }

    public static final class PostProcessRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstance().postProcessRollback(execution);
        }
    }

    public static final class ProcessJavaException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstance().processJavaException(execution);
        }
    }
}
