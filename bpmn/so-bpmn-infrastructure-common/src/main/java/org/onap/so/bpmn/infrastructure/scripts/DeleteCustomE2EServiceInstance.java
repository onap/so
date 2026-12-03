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

import static org.apache.commons.lang3.StringUtils.isBlank;
import java.nio.charset.StandardCharsets;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.springframework.web.util.UriUtils;

public class DeleteCustomE2EServiceInstance extends CustomE2EService {
    private static final String PROCESS = "DeleteCustomE2EServiceInstance";
    private static final String COMPLETION_DETAILS =
            "<aetgt:status-message>E2E Service Instance was deleted successfully.</aetgt:status-message>\n"
                    + "<aetgt:mso-bpel-name>DeleteCustomE2EServiceInstance</aetgt:mso-bpel-name>";
    private static final String DB_REQUEST =
            "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                    + "<soapenv:Header/><soapenv:Body>"
                    + "<ns:updateInfraRequest xmlns:ns=\"http://org.onap.so/requestsdb\">"
                    + "<requestId>%s</requestId><lastModifiedBy>BPMN</lastModifiedBy>"
                    + "<statusMessage>%s</statusMessage><responseBody></responseBody>"
                    + "<requestStatus>%s</requestStatus>%s"
                    + "</ns:updateInfraRequest></soapenv:Body></soapenv:Envelope>";
    private VidUtils vidUtils = new VidUtils(this);

    public DeleteCustomE2EServiceInstance() {
        super("DELSI_", "DELETE", "CreateServiceInstance", "VID");
    }

    public VidUtils getVidUtils() {
        return vidUtils;
    }

    public void setVidUtils(VidUtils vidUtils) {
        this.vidUtils = vidUtils;
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", getPrefix());
        try {
            String request = stringVariable(execution, "bpmnRequest");
            execution.setVariable("msoRequestId", stringVariable(execution, "mso-request-id"));
            if (isBlank(stringVariable(execution, "serviceInstanceId"))) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input serviceInstanceId' is null");
            }
            execution.setVariable("source", JsonUtils.getJsonValue(request, "source"));
            String subscriber = JsonUtils.getJsonValue(request, "globalSubscriberId");
            if (!isBlank(subscriber)) {
                execution.setVariable("globalSubscriberId", subscriber);
            }
            String subscription = JsonUtils.getJsonValue(request, "serviceType");
            if (!isBlank(subscription)) {
                execution.setVariable("subscriptionServiceType", subscription);
            }
            execution.setVariable("operationId", JsonUtils.getJsonValue(request, "operationId"));
            execution.setVariable("operationType", "DELETE");
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in preProcessRequest " + ex.getMessage());
        }
    }

    public void sendSyncResponse(DelegateExecution execution) {
        sendAcceptedResponse(execution);
    }

    @Override
    protected String completionDetails(DelegateExecution execution) {
        return COMPLETION_DETAILS;
    }

    @Override
    protected String completionVariable() {
        return "completionRequest";
    }

    public void prepareInitServiceOperationStatus(DelegateExecution execution) {
        try {
            String serviceId = UriUtils.encode(stringVariable(execution, "serviceInstanceId"), StandardCharsets.UTF_8);
            String operationId = stringVariable(execution, "operationId");
            publishOperationStatus(execution, serviceId, operationId, "Prepare service creation");
        } catch (Exception ex) {
            reportStatusPreparationError(execution, ex);
        }
    }

    public void processJavaException(DelegateExecution execution) {
        // Retained for callers of the legacy no-op method.
    }

    public void prepareDBRequest(DelegateExecution execution) {
        execution.setVariable("prefix", getPrefix());
        try {
            String request = buildDbRequest(execution, "E2E Service Instance successfully deleted.", "COMPLETED",
                    "<progress>100</progress>");
            execution.setVariable("DELSI_createDBRequest", request);
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, dbError("prepareDBRequest", ex));
        }
    }

    public void prepareDBRequestError(DelegateExecution execution) {
        execution.setVariable("prefix", getPrefix());
        try {
            Object error = execution.getVariable("WorkflowException");
            String status = error instanceof WorkflowException ? ((WorkflowException) error).getErrorMessage()
                    : "Encountered Error during DeleteCustomE2EServiceInstance proccessing. ";
            String request = buildDbRequest(execution, status, "FAILED", "");
            execution.setVariable("DELSI_createDBInfraErrorRequest", request);
        } catch (Exception ex) {
            exceptionUtil.buildWorkflowException(execution, 7000, dbError("prepareDBRequestError", ex));
        }
    }

    private String buildDbRequest(DelegateExecution execution, String message, String status, String progress)
            throws Exception {
        String requestId = XmlTool.encode(stringVariable(execution, "DELSI_requestId"));
        return XmlTool.normalize(DB_REQUEST.formatted(requestId, XmlTool.encode(message), status, progress));
    }

    private String dbError(String method, Exception ex) {
        return "Bpmn error encountered in " + PROCESS + " flow. Unexpected Error from method " + method + "() - "
                + ex.getMessage();
    }


    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteCustomE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class PrepareCompletionRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteCustomE2EServiceInstance().prepareCompletionRequest(execution);
        }
    }

    public static final class PrepareFalloutRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteCustomE2EServiceInstance().prepareFalloutRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteCustomE2EServiceInstance().sendSyncResponse(execution);
        }
    }

    public static final class PrepareInitServiceOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteCustomE2EServiceInstance().prepareInitServiceOperationStatus(execution);
        }
    }
}
