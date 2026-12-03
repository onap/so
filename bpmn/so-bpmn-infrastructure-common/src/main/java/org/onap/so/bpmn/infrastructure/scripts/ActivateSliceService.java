/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2019 Huawei Technologies Co., Ltd. All rights reserved.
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

import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.core.xml.XmlTool;
import java.util.Objects;
import java.util.Optional;
import java.util.List;
import java.util.Queue;
import java.util.LinkedList;
import org.onap.aai.domain.yang.AllottedResource;
import org.onap.aai.domain.yang.AllottedResources;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.beans.nsmf.CustomerInfo;
import org.onap.so.beans.nsmf.NetworkType;
import org.onap.so.beans.nsmf.NssInstance;
import org.onap.so.beans.nsmf.OperationType;
import org.onap.so.beans.nsmf.OrchestrationStatusEnum;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.OperationStatus;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.ws.rs.NotFoundException;
import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * This groovy class supports the <class>ActivateSliceService.bpmn</class> process. AlaCarte flow for 1702 slice service
 * activate
 *
 */

public class ActivateSliceService extends AbstractServiceTaskProcessor {

    private String prefix = "ACTSS_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private RequestDBUtil requestDBUtil = new RequestDBUtil();

    private AAIResourcesClient client = getAAIClient();

    private static final Logger logger = LoggerFactory.getLogger(ActivateSliceService.class);

    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + "preProcessRequest Start");
        execution.setVariable("prefix", prefix);
        String msg;

        try {
            // check for incoming json message/input
            String siRequest = Objects.requireNonNull(stringVariable(execution, "bpmnRequest"));
            logger.debug(siRequest);

            String requestId = stringVariable(execution, "mso-request-id");
            execution.setVariable("msoRequestId", requestId);
            logger.info("Input Request:" + siRequest + " reqId:" + requestId);

            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            if (isBlank(serviceInstanceId)) {
                msg = "Input serviceInstanceId' is null";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }
            String source = JsonUtils.getJsonValue(siRequest, "source");
            execution.setVariable("source", source);

            // subscriberInfo
            String globalSubscriberId = JsonUtils.getJsonValue(siRequest, "globalSubscriberId");
            if (isBlank(globalSubscriberId)) {
                msg = "Input globalSubscriberId' is null";
                logger.info(msg);
                execution.setVariable("globalSubscriberId", "5GCustomer");
            } else {
                execution.setVariable("globalSubscriberId", globalSubscriberId);
            }

            // requestParameters
            String subscriptionServiceType = JsonUtils.getJsonValue(siRequest, "serviceType");
            if (isBlank(subscriptionServiceType)) {
                msg = "Input subscriptionServiceType is null";
                logger.debug(msg);
                execution.setVariable("subscriptionServiceType", "5G");
            } else {
                execution.setVariable("subscriptionServiceType", subscriptionServiceType);
            }
            String operationId = Objects.requireNonNull(JsonUtils.getJsonValue(siRequest, "operationId"));
            execution.setVariable("operationId", operationId);

            String operationType = Objects.requireNonNull(stringVariable(execution, "operationType"));
            logger.info("operationType is " + execution.getVariable("operationType"));

            CustomerInfo customerInfo = CustomerInfo.builder().operationId(operationId)
                    .operationType(Objects.requireNonNull(OperationType.getOperationType(operationType)))
                    .globalSubscriberId(globalSubscriberId).serviceInstanceId(serviceInstanceId)
                    .subscriptionServiceType(subscriptionServiceType).build();

            execution.setVariable("customerInfo", customerInfo);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "preProcessRequest Exit");
    }

    /**
     * Init the service Operation Status
     */
    public void prepareInitServiceOperationStatus(DelegateExecution execution) {
        logger.debug(prefix + "prepareActivateServiceOperationStatus Start");
        try {
            CustomerInfo customerInfo = (CustomerInfo) execution.getVariable("customerInfo");
            String serviceId = customerInfo.getServiceInstanceId();
            String operationId = customerInfo.getOperationId();
            String operationType = customerInfo.getOperationType().getType();
            String userId = customerInfo.getGlobalSubscriberId();
            String result = "processing";
            String progress = "0";
            String reason = "";
            String operationContent = "Prepare service activation";

            execution.setVariable("e2eserviceInstanceId", serviceId);
            // execution.setVariable("operationType", operationType)

            OperationStatus initStatus = new OperationStatus();
            initStatus.setServiceId(serviceId);
            initStatus.setOperationId(operationId);
            initStatus.setOperation(operationType);
            initStatus.setUserId(userId);
            initStatus.setResult(result);
            initStatus.setProgress(progress);
            initStatus.setReason(reason);
            initStatus.setOperationContent(operationContent);

            requestDBUtil.prepareUpdateOperationStatus(execution, initStatus);

        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing prepareInitServiceOperationStatus.", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            execution.setVariable("CVFMI_ErrorResponse",
                    "Error Occurred during prepareInitServiceOperationStatus Method:\n" + e.getMessage());
        }
        logger.debug(prefix + "prepareInitServiceOperationStatus Exit");
    }

    public void sendSyncResponse(DelegateExecution execution) {
        logger.debug(prefix + "sendSyncResponse Start");
        try {
            CustomerInfo customerInfo = (CustomerInfo) execution.getVariable("customerInfo");
            String operationId = customerInfo.getOperationId();

            // RESTResponse for API Handler (APIH) Reply Task
            String Activate5GsliceServiceRestRequest = ("{\"operationId\":\"%s\"}").formatted(operationId).trim();
            logger.debug(" sendSyncResponse to APIH:" + "\n" + Activate5GsliceServiceRestRequest);

            sendWorkflowResponse(execution, 202, Activate5GsliceServiceRestRequest);
            execution.setVariable("sentSyncResponse", true);
        } catch (Exception ex) {
            String msg = "Exceptuion in sendSyncResponse:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "sendSyncResponse Exit");
    }

    public void sendSyncError(DelegateExecution execution) {
        logger.debug("sendSyncError Start");
        try {
            String errorMessage;
            if (execution.getVariable("WorkflowException") instanceof WorkflowException) {
                WorkflowException wfe = (WorkflowException) execution.getVariable("WorkflowException");
                errorMessage = wfe.getErrorMessage();
            } else {
                errorMessage = "Sending Sync Error.";
            }

            String buildWorkflowException =
                    ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                            + "\t\t\t\t\t<aetgt:ErrorMessage>%s</aetgt:ErrorMessage>\n"
                            + "\t\t\t\t\t<aetgt:ErrorCode>7000</aetgt:ErrorCode>\n"
                            + "\t\t\t\t   </aetgt:WorkflowException>").formatted(XmlTool.encode(errorMessage));

            logger.debug(buildWorkflowException);
            sendWorkflowResponse(execution, 500, buildWorkflowException);

        } catch (Exception ex) {
            logger.debug("Sending Sync Error Activity Failed. " + "\n" + ex.getMessage());
        }
        logger.debug(prefix + "sendSyncError Exit");
    }

    public void checkAAIOrchStatusOfE2ESlice(DelegateExecution execution) {
        logger.debug(prefix + "CheckAAIOrchStatus Start");
        execution.setVariable("isContinue", "false");
        CustomerInfo customerInfo = (CustomerInfo) execution.getVariable("customerInfo");
        String msg;
        String serviceInstanceId = customerInfo.getServiceInstanceId();
        String globalSubscriberId = customerInfo.getGlobalSubscriberId();
        String subscriptionServiceType = customerInfo.getSubscriptionServiceType();

        logger.debug("serviceInstanceId: " + serviceInstanceId);

        // check the e2e slice status
        try {
            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                            .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));

            AAIResultWrapper wrapper = client.get(uri, NotFoundException.class);
            Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
            ServiceInstance serviceInstance = si.orElseThrow();

            boolean isContinue = handleOperation(customerInfo, serviceInstance);
            execution.setVariable("isContinue", isContinue);
            customerInfo.setSnssai(serviceInstance.getEnvironmentContext());

            execution.setVariable("customerInfo", customerInfo);
            execution.setVariable("ssInstance", serviceInstance);
            execution.setVariable("ssiUri", uri);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            execution.setVariable("isContinue", "false");
            msg = "Exception in org.onap.so.bpmn.common.scripts.CompleteMsoProcess.CheckAAIOrchStatus, "
                    + "Requested e2eservice does not exist: " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.debug(prefix + "CheckAAIOrchStatus Exit");
    }

    public static boolean handleOperation(CustomerInfo customerInfo, ServiceInstance serviceInstance) {
        OperationType operationType = customerInfo.getOperationType();
        OrchestrationStatusEnum status =
                OrchestrationStatusEnum.getStatus(Objects.requireNonNull(serviceInstance.getOrchestrationStatus()));

        return ((OrchestrationStatusEnum.ACTIVATED == status && OperationType.DEACTIVATE == operationType)
                || (OrchestrationStatusEnum.DEACTIVATED == status && OperationType.ACTIVATE == operationType));
    }

    public void checkAAIOrchStatusOfAllocates(DelegateExecution execution) {
        logger.debug(prefix + "CheckAAIOrchStatus Start");
        CustomerInfo customerInfo = (CustomerInfo) execution.getVariable("customerInfo");
        String msg;
        String serviceInstanceId = customerInfo.getServiceInstanceId();
        String globalSubscriberId = customerInfo.getGlobalSubscriberId();
        String subscriptionServiceType = customerInfo.getSubscriptionServiceType();

        logger.debug("serviceInstanceId: " + serviceInstanceId);

        // check the NSI is exist or the status of NSI is active or de-active
        try {

            // get the allotted-resources by e2e slice id
            AAIPluralResourceUri uriAllotted = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType)
                    .serviceInstance(serviceInstanceId).allottedResources());

            AAIResultWrapper wrapperAllotted = client.get(uriAllotted, NotFoundException.class);
            Optional<AllottedResources> allAllotted = wrapperAllotted.asBean(AllottedResources.class);

            AllottedResources allottedResources = allAllotted.get();
            List<AllottedResource> AllottedResourceList = allottedResources.getAllottedResource();
            if (AllottedResourceList.isEmpty()) {
                execution.setVariable("isContinue", "false");
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "allottedResources in aai is empty");
            }
            AllottedResource ar = AllottedResourceList.get(0);
            String relatedLink = ar.getRelationshipList().getRelationship().get(0).getRelatedLink();
            String nsiServiceId = relatedLink.substring(relatedLink.lastIndexOf("/") + 1, relatedLink.length());
            customerInfo.setNsiId(nsiServiceId);
            execution.setVariable("customerInfo", customerInfo);
            logger.info("the NSI ID is:" + nsiServiceId);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            logger.info("NSI Service doesnt exist");
            execution.setVariable("isContinue", "false");
            msg = "Exception in org.onap.so.bpmn.common.scripts.CompleteMsoProcess.CheckAAIOrchStatus "
                    + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "CheckAAIOrchStatus Exit");
    }

    public void checkAAIOrchStatusOfNSI(DelegateExecution execution) {

        logger.debug(prefix + "CheckAAIOrchStatus Start");
        CustomerInfo customerInfo = (CustomerInfo) execution.getVariable("customerInfo");
        String msg = "";
        String globalSubscriberId = customerInfo.getGlobalSubscriberId();
        String subscriptionServiceType = customerInfo.getSubscriptionServiceType();
        String nsiServiceId = customerInfo.getNsiId();

        logger.debug("network slice instance id: " + nsiServiceId);

        // check the NSI is exist or the status of NSI is active or de-active
        try {
            // Query nsi by nsi id

            // get the NSI id by e2e slice id
            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                            .serviceSubscription(subscriptionServiceType).serviceInstance(nsiServiceId));

            AAIResultWrapper wrapper = client.get(uri, NotFoundException.class);
            Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);

            ServiceInstance nsInstance = si.get();
            if (!"nsi".equalsIgnoreCase(nsInstance.getServiceRole().toLowerCase())) {
                logger.info("the service id" + nsInstance.getServiceInstanceId() + "is " + nsInstance.getServiceRole());
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }
            execution.setVariable("nsInstance", nsInstance);
            execution.setVariable("nsiUri", uri);
            boolean isContinue = handleOperation(customerInfo, nsInstance);
            execution.setVariable("isContinue", isContinue);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            logger.info("NSI Service doesnt exist");
            execution.setVariable("isActivate", "false");
            execution.setVariable("isContinue", "false");
            msg = "Exception in org.onap.so.bpmn.common.scripts.CompleteMsoProcess.CheckAAIOrchStatus "
                    + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "CheckAAIOrchStatus Exit");
    }

    public void prepareActivation(DelegateExecution execution) {
        logger.debug(prefix + "prepareActivation Start");

        CustomerInfo customerInfo = (CustomerInfo) execution.getVariable("customerInfo");
        String globalSubscriberId = customerInfo.getGlobalSubscriberId();
        String subscriptionServiceType = customerInfo.getSubscriptionServiceType();

        logger.debug(" ***** prepare active NSI/AN/CN/TN slice ***** ");

        Queue<NssInstance> nssInstances = new LinkedList<>();
        ServiceInstance nsInstance = (ServiceInstance) execution.getVariable("nsInstance");
        try {
            // get the TN NSSI id by NSI id, active NSSI TN slicing
            List<Relationship> relatedList = nsInstance.getRelationshipList().getRelationship();
            for (Relationship relationship : relatedList) {
                String relatedTo = relationship.getRelatedTo();
                if (!"service-instance".equalsIgnoreCase(relatedTo)) {
                    continue;
                }
                String relatioshipurl = relationship.getRelatedLink();
                String nssiserviceid =
                        relatioshipurl.substring(relatioshipurl.lastIndexOf("/") + 1, relatioshipurl.length());

                AAIResourceUri nsiUri =
                        AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                                .serviceSubscription(subscriptionServiceType).serviceInstance(nssiserviceid));
                if (!client.exists(nsiUri)) {
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                            "Service Instance was not found in aai");
                }
                AAIResultWrapper wrapper01 = client.get(nsiUri, NotFoundException.class);
                Optional<ServiceInstance> nssiSi = wrapper01.asBean(ServiceInstance.class);
                nssiSi.ifPresent(instance -> {
                    String env = Objects.requireNonNull(instance.getEnvironmentContext());
                    NssInstance nssi = NssInstance.builder().nssiId(instance.getServiceInstanceId())
                            .modelInvariantId(instance.getModelInvariantId())
                            .modelVersionId(instance.getModelVersionId()).networkType(NetworkType.fromString(env))
                            .operationType(customerInfo.getOperationType()).snssai(customerInfo.getSnssai())
                            .serviceType(instance.getServiceType()).build();
                    nssInstances.offer(nssi);
                });
            }
            execution.setVariable("nssInstances", nssInstances);
            execution.setVariable("nssInstanceInfos", nssInstances);
        } catch (Exception e) {
            String msg = "Requested service does not exist:" + e.getMessage();
            logger.info("Service doesnt exist");
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.debug(prefix + "prepareActivation Exit");
    }

    public void isOperationFinished(DelegateExecution execution) {
        Queue<NssInstance> nssInstances = nssiQueue(execution);
        if (nssInstances.isEmpty()) {
            execution.setVariable("isOperationFinished", "true");
        }
    }

    public void updateStatusSNSSAIandNSIandNSSI(DelegateExecution execution) {
        logger.debug(prefix + "updateStatusSNSSAIandNSIandNSSI Start");
        logger.debug(" ***** update SNSSAI NSI NSSI slicing ***** ");
        ServiceInstance ssInstance = (ServiceInstance) execution.getVariable("ssInstance");
        AAIResourceUri ssUri = (AAIResourceUri) execution.getVariable("ssiUri");

        CustomerInfo customerInfo = (CustomerInfo) execution.getVariable("customerInfo");
        OperationType operationType = customerInfo.getOperationType();

        updateStratus(execution, ssInstance, operationType, ssUri);
        // update the nsi
        ServiceInstance nsInstance = (ServiceInstance) execution.getVariable("nsInstance");
        AAIResourceUri nsiUri = (AAIResourceUri) execution.getVariable("nsiUri");

        updateStratus(execution, nsInstance, operationType, nsiUri);

        logger.debug(prefix + "updateStatusSNSSAIandNSIandNSSI Exit");
    }

    public void updateStratus(DelegateExecution execution, ServiceInstance serviceInstance, OperationType operationType,
            AAIResourceUri uri) {

        logger.debug(prefix + "updateStratus Start");

        try {
            if (OperationType.ACTIVATE == operationType) {
                serviceInstance.setOrchestrationStatus(OrchestrationStatusEnum.ACTIVATED.getValue());
            } else {
                serviceInstance.setOrchestrationStatus(OrchestrationStatusEnum.DEACTIVATED.getValue());
            }
            client.update(uri, serviceInstance);
        } catch (Exception e) {
            logger.info("Service is already in active state");
            String msg = "Service is already in active state, " + e.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.debug(prefix + "updateStratus Exit");
    }

    public void prepareCompletionRequest(DelegateExecution execution) {
        logger.debug(prefix + "prepareCompletionRequest Start");
        CustomerInfo customerInfo = (CustomerInfo) execution.getVariable("customerInfo");
        String serviceId = customerInfo.getServiceInstanceId();
        String operationId = customerInfo.getOperationId();
        String userId = customerInfo.getGlobalSubscriberId();

        String result = "finished";
        String progress = "100";
        String reason = "";
        String operationContent = "action finished success";
        String operationType = customerInfo.getOperationType().getType();

        OperationStatus initStatus = new OperationStatus();
        initStatus.setServiceId(serviceId);
        initStatus.setOperationId(operationId);
        initStatus.setOperation(operationType);
        initStatus.setUserId(userId);
        initStatus.setResult(result);
        initStatus.setProgress(progress);
        initStatus.setReason(reason);
        initStatus.setOperationContent(operationContent);

        requestDBUtil.prepareUpdateOperationStatus(execution, initStatus);

        logger.debug(prefix + "prepareCompletionRequest Exit");
    }

    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    @SuppressWarnings("unchecked")
    private static Queue<NssInstance> nssiQueue(DelegateExecution execution) {
        return (Queue<NssInstance>) execution.getVariable("nssInstances");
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

    public RequestDBUtil getRequestDBUtil() {
        return requestDBUtil;
    }

    public void setRequestDBUtil(RequestDBUtil requestDBUtil) {
        this.requestDBUtil = requestDBUtil;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new ActivateSliceService().preProcessRequest(execution);
        }
    }

    public static final class PrepareInitServiceOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new ActivateSliceService().prepareInitServiceOperationStatus(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new ActivateSliceService().sendSyncResponse(execution);
        }
    }

    public static final class CheckAAIOrchStatusOfE2ESlice implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new ActivateSliceService().checkAAIOrchStatusOfE2ESlice(execution);
        }
    }

    public static final class PrepareActivation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new ActivateSliceService().prepareActivation(execution);
        }
    }

    public static final class UpdateStatusSNSSAIandNSIandNSSI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new ActivateSliceService().updateStatusSNSSAIandNSIandNSSI(execution);
        }
    }

    public static final class PrepareCompletionRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new ActivateSliceService().prepareCompletionRequest(execution);
        }
    }

    public static final class CheckAAIOrchStatusOfAllocates implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new ActivateSliceService().checkAAIOrchStatusOfAllocates(execution);
        }
    }

    public static final class CheckAAIOrchStatusOfNSI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new ActivateSliceService().checkAAIOrchStatusOfNSI(execution);
        }
    }

    public static final class IsOperationFinished implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new ActivateSliceService().isOperationFinished(execution);
        }
    }
}
