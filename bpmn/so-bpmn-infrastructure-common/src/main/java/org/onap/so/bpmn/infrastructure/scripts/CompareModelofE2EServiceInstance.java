/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2018 Huawei Technologies Co., Ltd. All rights reserved.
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

import static org.apache.commons.lang3.StringUtils.isBlank;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.CompareModelsResult;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Handles requests and responses for the E2E service model comparison process. */
public class CompareModelofE2EServiceInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(CompareModelofE2EServiceInstance.class);

    private String prefix = "CMPMDSI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(null);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String request = Objects.toString(execution.getVariable("bpmnRequest"), null);
            String requestId = Objects.toString(execution.getVariable("mso-request-id"), null);
            execution.setVariable("msoRequestId", requestId);
            logger.info("Input Request: {} reqId: {}", request, requestId);

            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            if (isBlank(serviceInstanceId)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input serviceInstanceId' is null");
            }

            String subscriber = JsonUtils.getJsonValue(request, "globalSubscriberId");
            if (isBlank(subscriber)) {
                logger.info("Input globalSubscriberId' is null");
            } else {
                execution.setVariable("globalSubscriberId", subscriber);
            }
            requiredJsonVariable(execution, request, "serviceType", "Input subscriptionServiceType is null");
            requiredJsonVariable(execution, request, "modelInvariantIdTarget", "Input modelInvariantIdTarget' is null");
            requiredJsonVariable(execution, request, "modelVersionIdTarget", "Input modelVersionIdTarget is null");
            execution.setVariable("operationType", "CompareModel");
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            String message = "Exception in preProcessRequest " + ex.getMessage();
            logger.info(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    private void requiredJsonVariable(DelegateExecution execution, String request, String key, String errorMessage) {
        String value = JsonUtils.getJsonValue(request, key);
        if (isBlank(value)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, errorMessage);
        } else {
            execution.setVariable(key, value);
        }
    }

    public void sendSyncResponse(DelegateExecution execution) {
        try {
            CompareModelsResult result = (CompareModelsResult) execution.getVariable("compareModelsResult");
            String response = result.toJsonStringNoRootName();
            logger.info("sendSyncResponse: {}", response);
            sendWorkflowResponse(execution, 202, response);
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in sendSyncResponse: " + ex.getMessage());
        }
    }

    @Override
    public void sendSyncError(DelegateExecution execution) {
        try {
            Object error = execution.getVariable("WorkflowException");
            String errorMessage = error instanceof WorkflowException ? ((WorkflowException) error).getErrorMessage()
                    : "Sending Sync Error.";
            String response = ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t<aetgt:ErrorMessage>%s</aetgt:ErrorMessage>\n"
                    + "\t\t\t\t\t<aetgt:ErrorCode>7000</aetgt:ErrorCode>\n" + "\t\t\t\t   </aetgt:WorkflowException>")
                            .formatted(MsoUtils.xmlEscape(errorMessage));
            logger.debug(response);
            sendWorkflowResponse(execution, 500, response);
        } catch (Exception ex) {
            logger.info("Sending Sync Error Activity Failed.", ex);
        }
    }

    public void prepareCompletionRequest(DelegateExecution execution) {
        try {
            String requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
            String source = Objects.toString(execution.getVariable("source"), null);
            String request = ("<aetgt:MsoCompletionRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "\t\t\t\t\t\t\t\txmlns:ns=\"http://org.onap/so/request/types/v1\">\n"
                    + "\t\t\t\t\t\t<request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "\t\t\t\t\t\t\t<request-id>%s</request-id>\n" + "\t\t\t\t\t\t\t<action>COMPAREMODEL</action>\n"
                    + "\t\t\t\t\t\t\t<source>%s</source>\n" + "\t\t\t   \t\t\t</request-info>\n"
                    + "\t\t\t\t\t\t<aetgt:status-message>E2E Service Instance Compare model successfully.</aetgt:status-message>\n"
                    + "\t\t\t   \t\t\t<aetgt:mso-bpel-name>CompareModelofE2EServiceInstance</aetgt:mso-bpel-name>\n"
                    + "\t\t\t\t\t</aetgt:MsoCompletionRequest>").formatted(MsoUtils.xmlEscape(requestId),
                            MsoUtils.xmlEscape(source));
            String completionRequest = utils.formatXml(request);
            execution.setVariable("completionRequest", completionRequest);
            logger.info("Overall SUCCESS Response going to CompleteMsoProcess: {}", completionRequest);
        } catch (Exception ex) {
            String message = " Exception in prepareCompletion:" + ex.getMessage();
            logger.info(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    public void prepareFalloutRequest(DelegateExecution execution) {
        try {
            WorkflowException error = (WorkflowException) execution.getVariable("WorkflowException");
            logger.info(" Input Workflow Exception: {}", error);
            String falloutRequest = exceptionUtil.processMainflowsBPMNException(execution, requestInfo(execution));
            execution.setVariable("falloutRequest", falloutRequest);
        } catch (Exception ex) {
            logger.info("Exception prepareFalloutRequest: {}", ex.getMessage());
            String errorMessage = "  Bpmn error encountered in CompareModelofE2EServiceInstance flow. "
                    + "FalloutHandlerRequest,  buildErrorResponse() - " + ex.getMessage();
            String requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
            String falloutRequest =
                    ("<aetgt:FalloutHandlerRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                            + "\t\t\t\t\t                             xmlns:ns=\"http://org.onap/so/request/types/v1\"\n"
                            + "\t\t\t\t\t                             xmlns:wfsch=\"http://org.onap/so/workflow/schema/v1\">\n"
                            + "\t\t\t\t\t   <request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                            + "\t\t\t\t\t      <request-id>%s</request-id>\n"
                            + "\t\t\t\t\t      <action>COMPAREMODEL</action>\n"
                            + "\t\t\t\t\t      <source>UUI</source>\n" + "\t\t\t\t\t   </request-info>\n"
                            + "\t\t\t\t\t\t<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                            + "\t\t\t\t\t\t\t<aetgt:ErrorMessage>%s</aetgt:ErrorMessage>\n"
                            + "\t\t\t\t\t\t\t<aetgt:ErrorCode>7000</aetgt:ErrorCode>\n"
                            + "\t\t\t\t\t\t</aetgt:WorkflowException>\n" + "\t\t\t\t\t</aetgt:FalloutHandlerRequest>")
                                    .formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(errorMessage));
            execution.setVariable("falloutRequest", falloutRequest);
        }
    }

    private String requestInfo(DelegateExecution execution) {
        String requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
        String source = Objects.toString(execution.getVariable("source"), null);
        return ("<request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                + "\t\t\t\t\t<request-id>%s</request-id>\n" + "\t\t\t\t\t<action>COMPAREMODEL</action>\n"
                + "\t\t\t\t\t<source>%s</source>\n" + "\t\t\t\t   </request-info>")
                        .formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source));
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

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CompareModelofE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class PrepareFalloutRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CompareModelofE2EServiceInstance().prepareFalloutRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CompareModelofE2EServiceInstance().sendSyncResponse(execution);
        }
    }

    public static final class PrepareCompletionRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CompareModelofE2EServiceInstance().prepareCompletionRequest(execution);
        }
    }
}
