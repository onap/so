/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 # Copyright (c) 2019, CMCC Technologies Co., Ltd.
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
 #
 # Licensed under the Apache License, Version 2.0 (the "License")
 # you may not use this file except in compliance with the License.
 # You may obtain a copy of the License at
 #
 #       http://www.apache.org/licenses/LICENSE-2.0
 #
 # Unless required by applicable law or agreed to in writing, software
 # distributed under the License is distributed on an "AS IS" BASIS,
 # WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 # See the License for the specific language governing permissions and
 # limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.infrastructure.scripts;

import static org.apache.commons.lang3.StringUtils.isBlank;
import jakarta.ws.rs.NotFoundException;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.core.xml.XmlTool;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.RelationshipData;
import org.onap.aai.domain.yang.RelationshipList;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.OperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ActivateCommunicationService extends AbstractServiceTaskProcessor {

    private String prefix = "ACS_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private RequestDBUtil requestDBUtil = new RequestDBUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private AAIResourcesClient client = getAAIClient();

    private static final Logger logger = LoggerFactory.getLogger(ActivateCommunicationService.class);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + "preProcessRequest Start");
        execution.setVariable("prefix", prefix);
        String msg;

        try {
            // check for incoming json message/input
            String siRequest = stringVariable(execution, "bpmnRequest");
            logger.debug(siRequest);

            String requestId = stringVariable(execution, "mso-request-id");
            execution.setVariable("msoRequestId", requestId);
            logger.info("Input Request:" + siRequest + " reqId:" + requestId);

            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            if (isBlank(serviceInstanceId)) {
                msg = "Input serviceInstanceId' is null";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            String globalSubscriberId = JsonUtils.getJsonValue(siRequest, "globalSubscriberId");
            if (isBlank(globalSubscriberId)) {
                msg = "Input globalSubscriberId' is null";
                logger.info(msg);
                execution.setVariable("globalSubscriberId", "5GCustomer");
            } else {
                execution.setVariable("globalSubscriberId", globalSubscriberId);
            }

            String subscriptionServiceType = JsonUtils.getJsonValue(siRequest, "serviceType");
            if (isBlank(subscriptionServiceType)) {
                msg = "Input subscriptionServiceType is null";
                logger.debug(msg);
                execution.setVariable("subscriptionServiceType", "5G");
            } else {
                execution.setVariable("subscriptionServiceType", subscriptionServiceType);
            }

            String operationId = JsonUtils.getJsonValue(siRequest, "operationId");
            execution.setVariable("operationId", operationId);

            String operationType = stringVariable(execution, "operationType");
            execution.setVariable("operationType", operationType.toUpperCase());

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "preProcessRequest Exit");
    }

    public void checkAAIOrchStatus(DelegateExecution execution) {

        logger.debug(prefix + "checkAAIOrchStatus Start");

        String msg;
        String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
        String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
        String subscriptionServiceType = stringVariable(execution, "subscriptionServiceType");
        String operationType = stringVariable(execution, "operationType");

        logger.debug("serviceInstanceId: " + serviceInstanceId);

        // check the cms status
        try {
            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                            .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));

            if (!client.exists(uri)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Service Instance was not found in aai");
            }

            AAIResultWrapper wrapper = client.get(uri, NotFoundException.class);
            Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
            if (si.isPresent()) {

                if (si.get().getOrchestrationStatus().toLowerCase().equals("activated")
                        && operationType.equalsIgnoreCase("deactivation")) {
                    logger.info("Service is in active state");
                    execution.setVariable("serviceExpectStatus", "deactivated");
                    execution.setVariable("isContinue", "true");
                    execution.setVariable("requestParam", "deactivate");

                } else if (si.get().getOrchestrationStatus().toLowerCase().equals("deactivated")
                        && operationType.equalsIgnoreCase("activation")) {
                    logger.info("Service is  in de-activated state");
                    execution.setVariable("serviceExpectStatus", "activated");
                    execution.setVariable("isContinue", "true");
                    execution.setVariable("requestParam", "activate");

                } else {
                    execution.setVariable("isContinue", "false");
                }

                RelationshipList relationshipList = si.get().getRelationshipList();
                List<Relationship> relationship;
                if (relationshipList != null && (relationship = relationshipList.getRelationship()) != null
                        && relationship.size() > 0) {
                    List<RelationshipData> relationshipDatas = relationship.get(0).getRelationshipData();

                    for (RelationshipData relationshipData : relationshipDatas) {
                        execution.setVariable("e2e_" + relationshipData.getRelationshipKey(),
                                relationshipData.getRelationshipValue());
                    }
                } else {
                    msg = "the communication service has no e2e service";
                    exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
                }
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in " + prefix + "checkAAIOrchStatus: " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.debug(prefix + "checkAAIOrchStatus Exit");
    }

    public void prepareInitOperationStatus(DelegateExecution execution) {
        logger.debug(prefix + "prepareInitOperationStatus Start");

        String serviceId = stringVariable(execution, "serviceInstanceId");

        // 生成 operationId
        String operationId = stringVariable(execution, "operationId");

        String operationType = stringVariable(execution, "operationType");

        OperationStatus initStatus = new OperationStatus();
        initStatus.setServiceId(serviceId);
        initStatus.setOperationId(operationId);
        initStatus.setOperation(operationType);
        initStatus.setUserId(stringVariable(execution, "globalSubscriberId"));
        initStatus.setResult("processing");
        initStatus.setProgress("0");
        initStatus.setReason("");
        initStatus.setOperationContent("communication service active operation start");

        requestDBUtil.prepareUpdateOperationStatus(execution, initStatus);

        logger.debug(prefix + "prepareInitOperationStatus Exit");
    }

    public void sendSyncResponse(DelegateExecution execution) {
        logger.debug(prefix + "sendSyncResponse Start");
        try {
            String operationId = stringVariable(execution, "operationId");

            String restRequest = ("{\"operationId\":\"%s\"}").formatted(operationId).trim();
            logger.debug(" sendSyncResponse to APIH:" + "\n" + restRequest);

            sendWorkflowResponse(execution, 202, restRequest);
            execution.setVariable("sentSyncResponse", true);
        } catch (Exception ex) {
            String msg = "Exceptuion in sendSyncResponse:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "sendSyncResponse Exit");
    }

    public void preRequestSend2NSMF(DelegateExecution execution) {
        logger.debug(prefix + "preRequestSend2NSMF Start");
        try {

            String e2eServiceInstanceId = stringVariable(execution, "e2e_service-instance.service-instance-id");
            execution.setVariable("e2eServiceInstanceId", e2eServiceInstanceId);

            String requestParam = stringVariable(execution, "requestParam");
            // String NSMF_endpoint = "/onap/so/infra/e2eServiceInstances/v3"
            String NSMF_endpoint = UrnPropertiesReader.getVariable("mso.infra.endpoint.url", execution);
            String url = NSMF_endpoint + "/e2eServiceInstances/v3/%s/%s".formatted(e2eServiceInstanceId, requestParam);
            execution.setVariable("NSMF_endpoint", url);

            // get from model catalog inputs
            String payload = ("\n" + "                {\n" + "                    \"globalSubscriberId\": \"%s\",\n"
                    + "                    \"serviceType\": \"%s\"\n" + "                }\n" + "            ")
                            .formatted(execution.getVariable("globalSubscriberId"),
                                    execution.getVariable("subscriptionServiceType"));
            execution.setVariable("CSMF_NSMFRequest", payload.replaceAll("\\s+", ""));

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in " + prefix + "preRequestSend2NSMF. " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.debug(prefix + "preRequestSend2NSMF Exit");
    }

    public void processNSMFResponse(DelegateExecution execution) {
        logger.debug(prefix + "processNSMFResponse Start");
        // oof
        try {
            Integer nsmfResponseCode = responseCode(execution);
            if (nsmfResponseCode != null && nsmfResponseCode >= 200 && nsmfResponseCode < 400) {
                String CSMF_NSMFResponse = stringVariable(execution, "CSMF_NSMFResponse");
                String e2eOperationId = JsonUtils.getJsonValue(CSMF_NSMFResponse, "operationId");

                execution.setVariable("e2eOperationId", e2eOperationId);
                execution.setVariable("ProcessNsmfSuccess", "OK");
            } else {
                execution.setVariable("ProcessNsmfSuccess", "ERROR");
                execution.setVariable("operationStatus", "error");
                execution.setVariable("operationContent", "communication service "
                        + execution.getVariable("operationType") + " operation error: nsmf response fail");
                execution.setVariable("orchestrationStatus", "error");
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in " + prefix + "processOOFResponse. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "processNSMFResponse Exit");
    }

    public void prepareUpdateOperationStatus(DelegateExecution execution) {
        logger.debug(prefix + "prepareUpdateOperationStatus Start");
        // update status creating
        OperationStatus status = new OperationStatus();
        status.setServiceId(stringVariable(execution, "serviceInstanceId"));
        status.setOperationId(stringVariable(execution, "operationId"));
        status.setOperation(stringVariable(execution, "operationType"));
        status.setResult("processing");
        status.setProgress("20");
        status.setOperationContent("communication service " + execution.getVariable("operationType")
                + " operation processing: waiting nsmf service create finished");
        status.setUserId(stringVariable(execution, "globalSubscriberId"));

        requestDBUtil.prepareUpdateOperationStatus(execution, status);
        logger.debug(prefix + "prepareUpdateOperationStatus Exit");
    }

    // todo
    public void prepareCallCheckProcessStatus(DelegateExecution execution) {
        logger.debug(prefix + "prepareCallCheckProcessStatus Start");

        List<String> successConditions = new ArrayList<>();
        successConditions.add("finished");
        execution.setVariable("successConditions", successConditions);

        List<String> errorConditions = new ArrayList<>();
        errorConditions.add("error");
        execution.setVariable("errorConditions", errorConditions);

        execution.setVariable("processServiceType", "communication service");

        execution.setVariable("timeOut", 3 * 60 * 60 * 1000);

        Map<String, Object> successParamMap = new HashMap<>();
        successParamMap.put("orchestrationStatus", execution.getVariable("serviceExpectStatus"));

        execution.setVariable("successParamMap", successParamMap);

        Map<String, Object> errorParamMap = new HashMap<>();
        errorParamMap.put("orchestrationStatus", "error");

        execution.setVariable("errorParamMap", errorParamMap);

        Map<String, Object> timeOutParamMap = new HashMap<>();
        timeOutParamMap.put("orchestrationStatus", "error");

        execution.setVariable("timeOutParamMap", timeOutParamMap);

        execution.setVariable("initProgress", 20);
        execution.setVariable("endProgress", 90);

        logger.debug(prefix + "prepareCallCheckProcessStatus Exit");
    }

    /**
     * prepare update operation status to complete after NSMF process success
     *
     * @param execution
     */
    public void prepareCompleteStatus(DelegateExecution execution) {

        logger.debug(prefix + "prepareCompleteStatus Start");
        String operationType = stringVariable(execution, "operationType");
        OperationStatus status = new OperationStatus();
        status.setServiceId(stringVariable(execution, "serviceInstanceId"));
        status.setOperationId(stringVariable(execution, "operationId"));
        status.setOperation(operationType);
        status.setResult(stringVariable(execution, "operationStatus"));
        status.setProgress("100");
        status.setOperationContent(stringVariable(execution, "operationContent"));
        status.setUserId(stringVariable(execution, "globalSubscriberId"));

        requestDBUtil.prepareUpdateOperationStatus(execution, status);
        logger.debug("prepareCompleteStatus end, serviceInstanceId: " + execution.getVariable("serviceInstanceId")
                + ", operationId: " + execution.getVariable("operationId"));

        logger.debug(prefix + "prepareCompleteStatus Exit");
    }

    /**
     * update NSMF complete status to AAI when the NSMF process finished
     *
     * @param execution
     */
    public void updateFinishStatusInAAI(DelegateExecution execution) {
        logger.debug(prefix + "updateFinishStatusInAAI Start");
        String msg;
        try {

            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            String subscriptionServiceType = stringVariable(execution, "subscriptionServiceType");
            String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
            String orchestrationStatus = stringVariable(execution, "orchestrationStatus");
            // create service
            ServiceInstance csi = new ServiceInstance();
            csi.setOrchestrationStatus(orchestrationStatus);
            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                            .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));
            client.update(uri, csi);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in complete communication service " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "updateFinishStatusInAAI Exit");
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


    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static Integer responseCode(DelegateExecution execution) {
        Object code = execution.getVariable("CSMF_NSMFResponseCode");
        if (code instanceof Number) {
            return ((Number) code).intValue();
        }
        return code == null ? null : Integer.valueOf(code.toString().trim());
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

    public RequestDBUtil getRequestDBUtil() {
        return requestDBUtil;
    }

    public void setRequestDBUtil(RequestDBUtil requestDBUtil) {
        this.requestDBUtil = requestDBUtil;
    }

    public AAIResourcesClient getClient() {
        return client;
    }

    public void setClient(AAIResourcesClient client) {
        this.client = client;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateCommunicationService().preProcessRequest(execution);
        }
    }

    public static final class PrepareInitOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateCommunicationService().prepareInitOperationStatus(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateCommunicationService().sendSyncResponse(execution);
        }
    }

    public static final class CheckAAIOrchStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateCommunicationService().checkAAIOrchStatus(execution);
        }
    }

    public static final class UpdateFinishStatusInAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateCommunicationService().updateFinishStatusInAAI(execution);
        }
    }

    public static final class PrepareCompleteStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateCommunicationService().prepareCompleteStatus(execution);
        }
    }

    public static final class SendSyncError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateCommunicationService().sendSyncError(execution);
        }
    }

    public static final class PrepareUpdateOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateCommunicationService().prepareUpdateOperationStatus(execution);
        }
    }

    public static final class PreRequestSend2NSMF implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateCommunicationService().preRequestSend2NSMF(execution);
        }
    }

    public static final class ProcessNSMFResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateCommunicationService().processNSMFResponse(execution);
        }
    }

    public static final class PrepareCallCheckProcessStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateCommunicationService().prepareCallCheckProcessStatus(execution);
        }
    }
}
