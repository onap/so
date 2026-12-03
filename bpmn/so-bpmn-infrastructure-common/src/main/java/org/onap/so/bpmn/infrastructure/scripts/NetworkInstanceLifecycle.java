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
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Request, completion, and fallout processing shared by network lifecycle workflows. */
public abstract class NetworkInstanceLifecycle extends AbstractServiceTaskProcessor {
    protected enum Action {
        CREATE("created"), UPDATE("updated"), DELETE("deleted");

        private final String completed;

        Action(String completed) {
            this.completed = completed;
        }
    }

    private static final String COMPLETION =
            "<aetgt:MsoCompletionRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                           xmlns:ns=\"http://org.onap/so/request/types/v1\">\n"
                    + "    <request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "        <request-id>%s</request-id>\n" + "        <action>%s</action>\n"
                    + "        <source>VID</source>\n" + "    </request-info>\n"
                    + "    <aetgt:status-message>Network has been %s successfully.</aetgt:status-message>\n"
                    + "    %s\n" + "    <aetgt:mso-bpel-name>BPMN Network action: %s</aetgt:mso-bpel-name>\n"
                    + "</aetgt:MsoCompletionRequest>";
    private static final String FALLOUT =
            "<aetgt:FalloutHandlerRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "\t\t\t\t\t                             xmlns:ns=\"http://org.onap/so/request/types/v1\"\n"
                    + "\t\t\t\t\t                             xmlns:wfsch=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t   <request-info xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "\t\t\t\t\t      <request-id>%s</request-id>\n" + "\t\t\t\t\t      <action>%s</action>\n"
                    + "\t\t\t\t\t      <source>%s</source>\n" + "\t\t\t\t\t   </request-info>\n"
                    + "\t\t\t\t\t\t<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t\t\t<aetgt:ErrorMessage>%s</aetgt:ErrorMessage>\n"
                    + "\t\t\t\t\t\t\t<aetgt:ErrorCode>%s</aetgt:ErrorCode>\n"
                    + "\t\t\t\t\t\t</aetgt:WorkflowException>\n" + "\t\t\t\t\t</aetgt:FalloutHandlerRequest>";

    private final String processName;
    private final Action action;
    private final Logger logger = LoggerFactory.getLogger(getClass());
    private String prefix;
    protected ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    protected NetworkInstanceLifecycle(String processName, String prefix, Action action) {
        this.processName = processName;
        this.prefix = prefix;
        this.action = action;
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

    public Object InitializeProcessVariables(DelegateExecution execution) {
        if (action != Action.DELETE) {
            execution.setVariable(prefix + "source", "");
        }
        execution.setVariable(prefix + "Success", false);
        execution.setVariable(prefix + "CompleteMsoProcessRequest", "");
        execution.setVariable(prefix + "FalloutHandlerRequest", "");
        if (action != Action.UPDATE) {
            execution.setVariable(prefix + "isSilentSuccess", false);
        }
        return null;
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        enterActivity(execution);
        try {
            InitializeProcessVariables(execution);
            String version = stringVariable(execution, "sdncVersion");
            if (version == null || "1610".equals(version)) {
                execution.setVariable("sdncVersion", "1610");
                String request = stringVariable(execution, "bpmnRequest");
                if (request == null) {
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500, " Invalid 'bpmnRequest' request.");
                }
                String suppressRollback =
                        JsonUtils.getJsonValue(request, "requestDetails.requestInfo.suppressRollback");
                execution.setVariable("disableRollback", suppressRollback == null ? Boolean.FALSE : suppressRollback);
            }
            String requestId = stringVariable(execution, "msoRequestId");
            if (requestId == null) {
                requestId = stringVariable(execution, "mso-request-id");
            } else {
                execution.setVariable("mso-request-id", requestId);
            }
            execution.setVariable(prefix + "requestId", requestId);
            if (execution.getVariable("requestId") == null) {
                execution.setVariable("requestId", requestId);
            }
            if (action == Action.DELETE) {
                execution.setVariable("action", "DELETE");
            }
        } catch (Exception ex) {
            if (ex instanceof BpmnError && action != Action.DELETE) {
                throw (BpmnError) ex;
            }
            sendSyncError(execution);
            String message = "Exception Encountered in " + preprocessingErrorProcessName() + ", PreProcessRequest() - "
                    + ex.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    protected String preprocessingErrorProcessName() {
        return processName;
    }

    public void getNetworkModelInfo(DelegateExecution execution) {
        enterActivity(execution);
    }

    public void sendSyncResponse(DelegateExecution execution) {
        enterActivity(execution);
        try {
            sendWorkflowResponse(execution, 202, requestReferences(execution));
        } catch (Exception ex) {
            String prefixMessage = action == Action.DELETE ? "Exception Encountered in  DeleteNetworkInstance, "
                    : "Bpmn error encountered in " + processName + " flow. ";
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    prefixMessage + "sendSyncResponse() - " + ex.getMessage());
        }
    }

    @Override
    public void sendSyncError(DelegateExecution execution) {
        enterActivity(execution);
        try {
            sendWorkflowResponse(execution, 500, requestReferences(execution));
        } catch (Exception ex) {
            logger.debug("Could not send the synchronous error response", ex);
        }
    }

    private String requestReferences(DelegateExecution execution) {
        String requestId = stringVariable(execution, "mso-request-id");
        String instanceId = action == Action.CREATE ? "" : stringVariable(execution, "serviceInstanceId");
        return "{\"requestReferences\":{\"instanceId\":\"%s\",\"requestId\":\"%s\"}}".formatted(instanceId, requestId);
    }

    public void prepareCompletion(DelegateExecution execution) {
        enterActivity(execution);
        try {
            String requestId = XmlTool.encode(stringVariable(execution, "mso-request-id"));
            String networkElement = action == Action.CREATE ? "<aetgt:networkId>"
                    + XmlTool.encode(Objects.toString(execution.getVariable("networkId"), "")) + "</aetgt:networkId>"
                    : "";
            String completion = XmlTool.normalize(
                    COMPLETION.formatted(requestId, action.name(), action.completed, networkElement, action.name()));
            if (action != Action.DELETE) {
                execution.setVariable(prefix + "Success", true);
            }
            execution.setVariable(prefix + "CompleteMsoProcessRequest", completion);
        } catch (Exception ex) {
            String completionProcess = action == Action.DELETE ? "CreateNetworkInstance" : processName;
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, " Bpmn error encountered in "
                    + completionProcess + " flow. prepareCompletion() - " + ex.getMessage());
        }
    }

    public void postProcessResponse(DelegateExecution execution) {
        enterActivity(execution);
        try {
            execution.setVariable(prefix + "Success", "200".equals(execution.getVariable("CMSO_ResponseCode")));
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    " Bpmn error encountered in " + processName + " flow. postProcessResponse() - " + ex.getMessage());
        }
    }

    public void buildErrorResponse(DelegateExecution execution) {
        if (action == Action.CREATE) {
            execution.getVariable("isDebugLogEnabled");
        }
        execution.setVariable("prefix", prefix);
        String requestId = stringVariable(execution, "mso-request-id");
        String source = "VID";
        if (action == Action.DELETE) {
            source = stringVariable(execution, prefix + "source");
            execution.setVariable(prefix + "Success", false);
        }
        try {
            WorkflowException error = (WorkflowException) execution.getVariable("WorkflowException");
            publishFallout(execution, requestId, action.name(), source, error.getErrorMessage(), error.getErrorCode());
        } catch (Exception ex) {
            logger.debug("Could not prepare fallout from the workflow exception", ex);
            if (action == Action.DELETE) {
                String message =
                        "Bpmn error encountered in DeleteNetworkInstance, buildErrorResponse() - " + ex.getMessage();
                publishFallout(execution, requestId, "DELEtE", source, message, 9999);
            } else {
                String message = "  Bpmn error encountered in " + processName
                        + " flow. FalloutHandlerRequest,  buildErrorResponse()"
                        + (action == Action.UPDATE ? " - " : "");
                publishFallout(execution, requestId, action.name(), source, message, 7000);
            }
        }
    }

    private void publishFallout(DelegateExecution execution, String requestId, String operation, String source,
            String message, int code) {
        execution.setVariable(prefix + "FalloutHandlerRequest", FALLOUT.formatted(XmlTool.encode(requestId), operation,
                XmlTool.encode(source), XmlTool.encode(message), code));
    }

    public void processJavaException(DelegateExecution execution) {
        enterActivity(execution);
        String suffix = action == Action.DELETE ? "" : " - " + prefix;
        try {
            logger.debug("Network workflow variables: {}", execution.getVariables());
            execution.setVariable("UnexpectedError", "Caught a Java Lang Exception" + suffix);
            exceptionUtil.buildWorkflowException(execution, 500, "Caught a Java Lang Exception");
        } catch (Exception ex) {
            logger.debug("Exception in processJavaException", ex);
            execution.setVariable("UnexpectedError", "Exception in processJavaException method" + suffix);
            exceptionUtil.buildWorkflowException(execution, 500,
                    "Exception in processJavaException method" + (action == Action.DELETE ? "" : prefix));
        }
    }

    private void enterActivity(DelegateExecution execution) {
        if (action != Action.UPDATE) {
            execution.getVariable("isDebugLogEnabled");
        }
        execution.setVariable("prefix", prefix);
    }

    protected static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }
}
