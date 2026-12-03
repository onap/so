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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.WorkflowVariables;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.xml.XmlTool;

public class DeleteGenericALaCarteServiceInstance extends GenericALaCarteService {
    private static final String PROCESS = "DeleteGenericALaCarteServiceInstance";
    private static final String DB_REQUEST =
            "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                    + "<soapenv:Header/><soapenv:Body>"
                    + "<ns:updateInfraRequest xmlns:ns=\"http://org.onap.so/requestsdb\">"
                    + "<requestId>%s</requestId><lastModifiedBy>BPMN</lastModifiedBy>"
                    + "<statusMessage>%s</statusMessage><responseBody></responseBody>"
                    + "<requestStatus>%s</requestStatus>%s"
                    + "</ns:updateInfraRequest></soapenv:Body></soapenv:Envelope>";
    private VidUtils vidUtils = new VidUtils(this);

    public DeleteGenericALaCarteServiceInstance() {
        super(PROCESS, "DELSI_", "DELETE", "deleted", "CreateServiceInstance");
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
            setIfPresent(execution, request, "serviceModelInfo", "requestDetails.modelInfo");
            setIfPresent(execution, request, "productFamilyId", "requestDetails.requestInfo.productFamilyId");
            execution.setVariable("source", JsonUtils.getJsonValue(request, "requestDetails.requestInfo.source"));
            setIfPresent(execution, request, "globalSubscriberId", "requestDetails.subscriberInfo.globalSubscriberId");
            setIfPresent(execution, request, "subscriptionServiceType",
                    "requestDetails.requestParameters.subscriptionServiceType");

            Map<String, String> input = new LinkedHashMap<>();
            for (Object entry : userParameters(request)) {
                Map<?, ?> parameter = (Map<?, ?>) entry;
                Object value = parameter.get("value");
                // Preserve the serialized strings from existing Groovy requests, including nested lists.
                String text = value instanceof List ? WorkflowVariables.formatValue(value) : String.valueOf(value);
                input.put((String) parameter.get("name"), text);
            }
            execution.setVariable("serviceInputParams", input);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in preProcessRequest " + ex.getMessage());
        }
    }

    private void setIfPresent(DelegateExecution execution, String request, String name, String path) {
        String value = JsonUtils.getJsonValue(request, path);
        if (!isBlank(value)) {
            execution.setVariable(name, value);
        }
    }

    public void sendSyncResponse(DelegateExecution execution) {
        sendAcceptedResponse(execution);
    }

    public void prepareDBRequest(DelegateExecution execution) {
        execution.setVariable("prefix", getPrefix());
        try {
            String request = buildDbRequest(execution, "Service Instance successfully deleted.", "COMPLETED",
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
                    : "Encountered Error during DeleteGenericALaCarteServiceInstance proccessing. ";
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
            new DeleteGenericALaCarteServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class PrepareCompletionRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteGenericALaCarteServiceInstance().prepareCompletionRequest(execution);
        }
    }

    public static final class PrepareFalloutRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteGenericALaCarteServiceInstance().prepareFalloutRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteGenericALaCarteServiceInstance().sendSyncResponse(execution);
        }
    }
}
