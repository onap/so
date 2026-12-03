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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Request and response handling shared by the default à la carte service workflows. */
public abstract class GenericALaCarteService extends AbstractServiceTaskProcessor {
    private static final ObjectReader REQUEST_READER = new ObjectMapper()
            .readerFor(new TypeReference<Map<String, Object>>() {}).with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private static final String REQUEST_INFO = """
            <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                <request-id>%s</request-id>
                <action>%s</action>
                <source>%s</source>
            </request-info>""";
    private static final String FALLOUT_ERROR = """
            <aetgt:FalloutHandlerRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                        xmlns:ns="http://org.onap/so/request/types/v1"
                                        xmlns:wfsch="http://org.onap/so/workflow/schema/v1">
                %s
                %s
            </aetgt:FalloutHandlerRequest>""";
    private static final String WORKFLOW_ERROR = """
            <aetgt:WorkflowException xmlns:aetgt="http://org.onap/so/workflow/schema/v1">
                <aetgt:ErrorMessage>%s</aetgt:ErrorMessage>
                <aetgt:ErrorCode>7000</aetgt:ErrorCode>
            </aetgt:WorkflowException>""";
    private static final String COMPLETION = """
            <aetgt:MsoCompletionRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                                       xmlns:ns="http://org.onap/so/request/types/v1">
                %s
                <status-message>Service Instance was %s successfully.</status-message>
                <serviceInstanceId>%s</serviceInstanceId>
                <mso-bpel-name>%s</mso-bpel-name>
            </aetgt:MsoCompletionRequest>""";

    private final String processName;
    private final String action;
    private final String completionStatus;
    private final String falloutProcessName;
    private final Logger logger = LoggerFactory.getLogger(getClass());
    private String prefix;
    protected ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    protected GenericALaCarteService(String processName, String prefix, String action, String completionStatus,
            String falloutProcessName) {
        this.processName = processName;
        this.prefix = prefix;
        this.action = action;
        this.completionStatus = completionStatus;
        this.falloutProcessName = falloutProcessName;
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

    protected static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    protected static List<?> userParameters(String request) throws JsonProcessingException {
        Map<String, Object> input = REQUEST_READER.readValue(request);
        Map<?, ?> details = (Map<?, ?>) input.get("requestDetails");
        Map<?, ?> parameters = details == null ? null : (Map<?, ?>) details.get("requestParameters");
        Object userParameters = parameters == null ? null : parameters.get("userParams");
        return userParameters == null ? List.of() : (List<?>) userParameters;
    }

    protected void sendAcceptedResponse(DelegateExecution execution) {
        String requestId = stringVariable(execution, "msoRequestId");
        String instanceId = stringVariable(execution, "serviceInstanceId");
        String response = "{\"requestReferences\":{\"instanceId\":\"%s\",\"requestId\":\"%s\"}}"
                .formatted(instanceId, requestId);
        logger.debug("Sending synchronous acknowledgement to APIH: {}", response);
        sendWorkflowResponse(execution, 202, response);
    }

    @Override
    public void sendSyncError(DelegateExecution execution) {
        try {
            Object error = execution.getVariable("WorkflowException");
            String message = error instanceof WorkflowException ? ((WorkflowException) error).getErrorMessage()
                    : "Sending Sync Error.";
            sendWorkflowResponse(execution, 500, WORKFLOW_ERROR.formatted(XmlTool.encode(message)));
        } catch (Exception ex) {
            logger.debug("Sending sync error activity failed", ex);
        }
    }

    public void prepareCompletionRequest(DelegateExecution execution) {
        try {
            String requestInfo = requestInfo(execution, stringVariable(execution, "source"));
            String instanceId = XmlTool.encode(stringVariable(execution, "serviceInstanceId"));
            String completion = XmlTool.normalize(COMPLETION.formatted(requestInfo, completionStatus, instanceId, processName));
            execution.setVariable("completionRequest", completion);
            logger.debug("Success response to CompleteMsoProcess: {}", completion);
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, " Exception in prepareCompletion:" + ex.getMessage());
        }
    }

    public void prepareFalloutRequest(DelegateExecution execution) {
        try {
            WorkflowException error = (WorkflowException) execution.getVariable("WorkflowException");
            if (error == null) {
                throw new IllegalStateException("Cannot invoke method toString() on null object");
            }
            logger.debug("Input Workflow Exception: {}", error);
            String requestInfo = requestInfo(execution, stringVariable(execution, "source"));
            execution.setVariable("falloutRequest", exceptionUtil.processMainflowsBPMNException(execution, requestInfo));
        } catch (Exception ex) {
            String message = "  Bpmn error encountered in " + falloutProcessName
                    + " flow. FalloutHandlerRequest,  buildErrorResponse() - " + ex.getMessage();
            String error = WORKFLOW_ERROR.formatted(XmlTool.encode(message));
            execution.setVariable("falloutRequest", FALLOUT_ERROR.formatted(requestInfo(execution, "VID"), error));
        }
    }

    private String requestInfo(DelegateExecution execution, String source) {
        return REQUEST_INFO.formatted(XmlTool.encode(stringVariable(execution, "msoRequestId")), action, XmlTool.encode(source));
    }
}
