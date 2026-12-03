/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (c) 2019, CMCC Technologies Co., Ltd.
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
import jakarta.ws.rs.NotFoundException;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.core.xml.XmlTool;
import java.util.Objects;
import java.util.Optional;
import org.onap.aai.domain.yang.ServiceProfile;
import org.onap.aai.domain.yang.ServiceProfiles;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.OperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DeleteSliceService extends AbstractServiceTaskProcessor {

    private final String PREFIX = "DeleteSliceService";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();

    private static final Logger LOGGER = LoggerFactory.getLogger(DeleteSliceService.class);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", PREFIX);
        String msg = "";

        LOGGER.debug("*****%s preProcessRequest *****".formatted(PREFIX));

        try {
            // check for incoming json message/input
            String siRequest = stringVariable(execution, "bpmnRequest");
            String requestId = stringVariable(execution, "mso-request-id");
            execution.setVariable("msoRequestId", requestId);

            // e2eslice-service instance id
            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            if (isBlank(serviceInstanceId)) {
                msg = "e2eslice-service id is null";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }
            LOGGER.info("Input Request: %s, reqId: %s, e2eslice-service: %s".formatted(siRequest, requestId,
                    serviceInstanceId));

            // subscriberInfo
            checkAndSetRequestParam(siRequest, "globalSubscriberId", false, execution);
            checkAndSetRequestParam(siRequest, "serviceType", false, execution);
            checkAndSetRequestParam(siRequest, "operationId", false, execution);
            checkAndSetRequestParam(siRequest, "scriptName", false, execution);
            // prepare init operation status
            execution.setVariable("progress", "0");
            execution.setVariable("result", "processing");
            execution.setVariable("operationType", "DELETE");
            execution.setVariable("operationContent", "Delete Slice service operation start");
            updateServiceOperationStatus(execution);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            LOGGER.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        LOGGER.debug("*****%s Exit preProcessRequest *****".formatted(PREFIX));
    }

    /**
     * send asynchronous response
     *
     * @param execution
     */
    public void sendAsyncResponse(DelegateExecution execution) {
        LOGGER.trace("%s Start sendSyncResponse ".formatted(PREFIX));

        try {
            String operationId = stringVariable(execution, "operationId");
            String syncResponse = ("{\"operationId\":\"%s\"}").formatted(operationId).trim();
            LOGGER.info("sendSynchResponse: xmlSyncResponse - " + "\n" + syncResponse);
            sendWorkflowResponse(execution, 202, syncResponse);

        } catch (Exception ex) {
            String msg = "Exception in sendSyncResponse: " + ex.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        LOGGER.trace("%s Exit sendSyncResponse".formatted(PREFIX));
    }

    /**
     * Deletes the slice service instance in aai
     */
    public void deleteSliceServiceInstance(DelegateExecution execution) {
        LOGGER.trace("%s Start deleteSliceServiceInstance".formatted(PREFIX));
        try {

            AAIResourceUri serviceInstanceUri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.business().customer(stringVariable(execution, "globalSubscriberId"))
                            .serviceSubscription(stringVariable(execution, "serviceType"))
                            .serviceInstance(stringVariable(execution, "serviceInstanceId")));
            getAAIClient().delete(serviceInstanceUri);

            execution.setVariable("progress", "100");
            execution.setVariable("result", "finished");
            execution.setVariable("operationContent", "NSMF completes slicing service termination.");
            updateServiceOperationStatus(execution);

            LOGGER.trace("%s Exited deleteSliceServiceInstance".formatted(PREFIX));
        } catch (Exception e) {
            LOGGER.debug("Error occured within deleteSliceServiceInstance method: " + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Error occured during deleteSliceServiceInstance from aai");
        }
    }

    /**
     * update operation status
     *
     * @param execution
     */
    private void updateServiceOperationStatus(DelegateExecution execution) {

        OperationStatus operationStatus = new OperationStatus();
        operationStatus.setServiceId(stringVariable(execution, "serviceInstanceId"));
        operationStatus.setOperationId(stringVariable(execution, "operationId"));
        operationStatus.setUserId(stringVariable(execution, "globalSubscriberId"));
        operationStatus.setResult(stringVariable(execution, "result"));
        operationStatus.setProgress(stringVariable(execution, "progress"));
        operationStatus.setOperationContent(stringVariable(execution, "operationContent"));
        operationStatus.setReason(stringVariable(execution, "reason"));
        operationStatus.setOperation(stringVariable(execution, "operationType"));

        requestDBUtil.prepareUpdateOperationStatus(execution, operationStatus);
    }

    /**
     * delete service profile from aai
     *
     * @param execution
     */
    public void delServiceProfileFromAAI(DelegateExecution execution) {
        String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
        String serviceType = stringVariable(execution, "serviceType");
        String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
        String profileId = "";

        try {
            AAIPluralResourceUri resourceUri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                            .serviceSubscription(serviceType).serviceInstance(serviceInstanceId).serviceProfiles());
            AAIResultWrapper wrapper = getAAIClient().get(resourceUri, NotFoundException.class);
            Optional<ServiceProfiles> serviceProfilesOpt = wrapper.asBean(ServiceProfiles.class);
            if (serviceProfilesOpt.isPresent()) {
                ServiceProfiles serviceProfiles = serviceProfilesOpt.get();
                ServiceProfile serviceProfile = serviceProfiles.getServiceProfile().get(0);
                profileId = serviceProfile != null ? serviceProfile.getProfileId() : "";
            }
            AAIResourceUri profileUri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.business().customer(globalSubscriberId).serviceSubscription(serviceType)
                            .serviceInstance(serviceInstanceId).serviceProfile(profileId));
            if (!getAAIClient().exists(profileUri)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Service Instance was not found in aai");
            }
            getAAIClient().delete(profileUri);
        } catch (Exception any) {
            String msg = "delete service profile from aai failed! cause-" + any.getCause();
            LOGGER.error(msg, any);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void sendSyncError(DelegateExecution execution) {
        LOGGER.debug("%s Start sendSyncError".formatted(PREFIX));

        try {
            String errorMessage = "Sending Sync Error.";
            if (execution.getVariable("WorkflowException") instanceof WorkflowException) {
                WorkflowException wfe = (WorkflowException) execution.getVariable("WorkflowException");
                errorMessage = wfe.getErrorMessage();
            }

            String buildworkflowException =
                    ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                            + "\t\t\t\t\t<aetgt:ErrorMessage>%s</aetgt:ErrorMessage>\n"
                            + "\t\t\t\t\t<aetgt:ErrorCode>7000</aetgt:ErrorCode>\n"
                            + "\t\t\t\t   </aetgt:WorkflowException>").formatted(XmlTool.encode(errorMessage));

            LOGGER.debug(buildworkflowException);
            sendWorkflowResponse(execution, 500, buildworkflowException);

        } catch (Exception ex) {
            LOGGER.error("Sending Sync Error Activity Failed. " + "\n" + ex.getMessage());
        }

    }

    public void prepareEndOperationStatus(DelegateExecution execution) {
        LOGGER.debug(" ======== %s STARTED prepareEndOperationStatus Process ======== ".formatted(PREFIX));

        execution.setVariable("progress", "100");
        execution.setVariable("result", "error");
        execution.setVariable("operationContent", "NSSMF Terminate service failure");

        WorkflowException wfex = (WorkflowException) execution.getVariable("WorkflowException");
        String errorMessage = wfex.getErrorMessage();
        errorMessage = errorMessage.length() > 200 ? errorMessage.substring(0, 200) + "......" : errorMessage;
        execution.setVariable("reason", errorMessage);
        updateServiceOperationStatus(execution);

        LOGGER.debug("======== %s COMPLETED prepareEndOperationStatus Process ======== ".formatted(PREFIX));
    }

    /**
     * check parameters from request body set to execution
     *
     * @param siRequest
     * @param paraName
     * @param isErrorException
     * @param execution
     */
    private void checkAndSetRequestParam(String siRequest, String paraName, boolean isErrorException,
            DelegateExecution execution) {
        String msg = "";
        String paramValue = JsonUtils.getJsonValue(siRequest, paraName);
        if (isBlank(paramValue)) {
            msg = "Input %s is null".formatted(paraName);
            LOGGER.error(msg);
            if (isErrorException) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

        } else {
            execution.setVariable(paraName, paramValue);
        }
    }

    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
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

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DeleteSliceService().preProcessRequest(execution);
        }
    }

    public static final class SendAsyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DeleteSliceService().sendAsyncResponse(execution);
        }
    }

    public static final class DeleteSliceServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DeleteSliceService().deleteSliceServiceInstance(execution);
        }
    }

    public static final class DelServiceProfileFromAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DeleteSliceService().delServiceProfileFromAAI(execution);
        }
    }

    public static final class SendSyncError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DeleteCustomE2EServiceInstance().sendSyncError(execution);
        }
    }

    public static final class PrepareEndOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DeleteSliceService().prepareEndOperationStatus(execution);
        }
    }
}
