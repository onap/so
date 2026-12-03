/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DeleteVnfInfra extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DeleteVnfInfra.class);
    private String prefix = "DELVI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);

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

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        execution.setVariable("DELVI_SuccessIndicator", false);
        execution.setVariable("DELVI_vnfInUse", false);
        try {
            String request = text(execution, "bpmnRequest");
            execution.setVariable("DELVI_DeleteVnfRequest", request);
            if (request == null) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Incoming Bpmn Request is Null.");
            }

            String requestId = text(execution, "mso-request-id");
            execution.setVariable("DELVI_requestId", requestId);
            execution.setVariable("DELVI_serviceInstanceId", text(execution, "serviceInstanceId"));
            execution.setVariable("DELVI_vnfId", text(execution, "vnfId"));
            String source = JsonUtils.getJsonValue(request, "requestDetails.requestInfo.source");
            execution.setVariable("DELVI_source", source);
            execution.setVariable("DELVI_cloudConfiguration",
                    JsonUtils.getJsonValue(request, "requestDetails.cloudConfiguration"));
            execution.setVariable("DELVI_cascadeDelete", cascadeRequested(request));
            execution.setVariable("DELVI_requestInfo", """
                    <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                    \t\t\t\t\t<request-id>%s</request-id>
                    \t\t\t\t\t<action>DELETE</action>
                    \t\t\t\t\t<source>%s</source>
                    \t\t\t\t   </request-info>
                    """.formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source)).stripTrailing());
            execution.setVariable("DELVI_type", "generic-vnf");
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            logger.debug("Error in DeleteVnfInfra PreProcessRequest", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DeleteVnfInfra PreProcessRequest");
        }
    }

    private static boolean cascadeRequested(String request) {
        Object value;
        try {
            value = new JSONObject(request).optQuery("/requestDetails/requestParameters/cascadeDelete");
        } catch (JSONException error) {
            return false;
        }
        // Match coercion by the legacy Groovy Boolean assignment, including serialized JSON strings.
        if (value instanceof CharSequence) {
            return ((CharSequence) value).length() > 0;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0;
        }
        if (value instanceof JSONArray) {
            return !((JSONArray) value).isEmpty();
        }
        if (value instanceof JSONObject) {
            return !((JSONObject) value).isEmpty();
        }
        return Boolean.TRUE.equals(value);
    }

    public void sendSyncResponse(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String response = "{\"requestReferences\":{\"instanceId\":\"%s\",\"requestId\":\"%s\"}}"
                    .formatted(text(execution, "DELVI_vnfId"), text(execution, "DELVI_requestId"));
            execution.setVariable("DELVI_sentSyncResponse", true);
            sendWorkflowResponse(execution, 202, response);
        } catch (Exception error) {
            logger.debug("Error in DeleteVnfInfra SendSyncResponse", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DeleteVnfInfra SendSyncResponse Process");
        }
    }

    public void prepareCompletionHandlerRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String requestInfo = utils.removeXmlPreamble(text(execution, "DELVI_requestInfo"));
            String vnfId = text(execution, "DELVI_vnfId");
            String request = """
                    <aetgt:MsoCompletionRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                            xmlns:ns="http://org.onap/so/request/types/v1">
                        %s
                        <status-message>Vnf has been deleted successfully.</status-message>
                        <vnfId>%s</vnfId>
                        <mso-bpel-name>DeleteVnfInfra</mso-bpel-name>
                    </aetgt:MsoCompletionRequest>
                    """.formatted(requestInfo, MsoUtils.xmlEscape(vnfId)).stripTrailing();
            execution.setVariable("DELVI_completionHandlerRequest", request);
            execution.setVariable("WorkflowResponse", "Success");
        } catch (Exception error) {
            logger.debug("Error in DeleteVnfInfra PrepareCompletionHandlerRequest", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DeleteVnfInfra PrepareCompletionHandlerRequest Process");
        }
    }

    public void sendErrorResponse(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            if (Boolean.FALSE.equals(execution.getVariable("DELVI_sentSyncResponse"))) {
                WorkflowException error = (WorkflowException) execution.getVariable("WorkflowException");
                sendWorkflowResponse(execution, 500, exceptionUtil.buildErrorResponseXml(error));
            }
        } catch (Exception error) {
            logger.debug("Error in DeleteVnfInfra sendErrorResponse", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DeleteVnfInfra sendErrorResponse Process");
        }
    }

    private static String text(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    public static class Prepare implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVnfInfra().preProcessRequest(execution);
        }
    }

    public static class Acknowledge implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVnfInfra().sendSyncResponse(execution);
        }
    }

    public static class Fail implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVnfInfra().sendErrorResponse(execution);
        }
    }

    public static class PrepareFallout implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            String fallout =
                    new ExceptionUtil().processMainflowsBPMNException(execution, text(execution, "DELVI_requestInfo"));
            execution.setVariable("DELVI_falloutHandlerRequest", fallout);
        }
    }

    public static class PrepareCompletion implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteVnfInfra().prepareCompletionHandlerRequest(execution);
        }
    }
}
