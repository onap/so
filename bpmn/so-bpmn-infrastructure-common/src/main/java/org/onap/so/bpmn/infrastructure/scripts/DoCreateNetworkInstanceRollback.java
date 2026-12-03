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

import java.util.Map;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.NetworkUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoCreateNetworkInstanceRollback extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateNetworkInstanceRollback.class);
    private static final String HTTP_OK = "200";
    private static final String ASSIGN = "rollbackSDNC";
    private static final String ACTIVATE = "rollbackActivateSDNC";
    private static final String NETWORK = "rollbackNetwork";

    private String prefix = "CRENWKIR_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private VidUtils vidUtils = new VidUtils(this);
    private NetworkUtils networkUtils = new NetworkUtils(null);
    private SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();
    private Object className = getClass().getSimpleName();

    public Object InitializeProcessVariables(DelegateExecution execution) {
        execution.setVariable(prefix + NETWORK + "Request", null);
        execution.setVariable(prefix + ASSIGN + "Request", null);
        execution.setVariable(prefix + ACTIVATE + "Request", null);
        execution.setVariable(prefix + "WorkflowException", null);
        for (String step : new String[] {NETWORK, ASSIGN, ACTIVATE}) {
            execution.setVariable(prefix + step + "Request", "");
            execution.setVariable(prefix + step + "Response", "");
            execution.setVariable(prefix + step + "ReturnCode", "");
        }
        execution.setVariable(prefix + "Success", false);
        execution.setVariable(prefix + "fullRollback", false);
        execution.setVariable(prefix + "networkId", "");
        execution.setVariable(prefix + "urlRollbackPoNetwork", "");
        return null;
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        enterActivity(execution);
        try {
            InitializeProcessVariables(execution);
            Map<?, ?> rollback = (Map<?, ?>) execution.getVariable("rollbackData");
            for (String step : new String[] {NETWORK, ASSIGN, ACTIVATE}) {
                String key = step + "Request";
                execution.setVariable(prefix + key,
                        rollback == null ? null : Objects.toString(rollback.get(key), null));
            }
            String authorization = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            execution.setVariable("BasicAuthHeaderValuePO", authorization);
            execution.setVariable("BasicAuthHeaderValueSDNC", authorization);
            Object original = execution.getVariable("SavedWorkflowException1");
            if (original == null) {
                original = execution.getVariable("WorkflowException");
            }
            execution.setVariable(prefix + "WorkflowException", original);
            execution.setVariable(prefix + "fullRollback", original == null);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            String message = "Exception Encountered in PreProcessRequest() of " + className + ".groovy ***** : "
                    + ex.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    public void setNetworkAdapterResponseCode(DelegateExecution execution) {
        enterActivity(execution);
        try {
            execution.setVariable(prefix + NETWORK + "ReturnCode", HTTP_OK);
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception Encountered in callPONetworkAdapter() of DoCreateNetworkInstanceRollback flow - "
                            + ex.getMessage());
        }
    }

    public void validateRollbackResponses(DelegateExecution execution) {
        enterActivity(execution);
        try {
            String networkCode = responseCode(execution, NETWORK);
            String networkMessage =
                    hasRequest(execution, NETWORK)
                            ? HTTP_OK.equals(networkCode) ? " + PO Network rollback completed."
                                    : " + PO Network rollback failed. "
                            : "";
            String assignCode = responseCode(execution, ASSIGN);
            String assignMessage = controllerMessage(execution, ASSIGN, "assign", assignCode);
            String activateCode = responseCode(execution, ACTIVATE);
            String activateMessage = controllerMessage(execution, ACTIVATE, "activate", activateCode);
            boolean successful =
                    HTTP_OK.equals(networkCode) && HTTP_OK.equals(assignCode) && HTTP_OK.equals(activateCode);
            if (Boolean.FALSE.equals(execution.getVariable(prefix + "fullRollback"))) {
                WorkflowException original = (WorkflowException) execution.getVariable(prefix + "WorkflowException");
                String detail =
                        original == null ? "See Previous Camunda flows for cause of Error: Undetermined Exception."
                                : original.getErrorMessage();
                int code = original == null ? 7000 : original.getErrorCode();
                execution.setVariable("rolledBack", successful);
                execution.setVariable("wasDeleted", true);
                String message = detail + activateMessage + networkMessage + assignMessage;
                execution.setVariable("workflowException",
                        new WorkflowException(getProcessKey(execution), code, message));
            } else {
                execution.setVariable("rollbackSuccessful", successful);
                execution.setVariable("rollbackError", !successful);
                if (!successful) {
                    exceptionUtil.buildWorkflowException(execution, 7000,
                            "Network Create Rollback was not Successful. ");
                    throw new BpmnError("MSOWorkflowException");
                }
            }
        } catch (Exception ex) {
            String message =
                    " Bpmn error encountered in DoCreateNetworkInstanceRollback flow. validateRollbackResponses() - "
                            + "See Previous Camunda flows for cause of Error: Undetermined Exception.: "
                            + ex.getMessage();
            exceptionUtil.buildWorkflowException(execution, 7000, message);
        }
    }

    private boolean hasRequest(DelegateExecution execution, String step) {
        return execution.getVariable(prefix + step + "Request") != null;
    }

    private String responseCode(DelegateExecution execution, String step) {
        return hasRequest(execution, step) ? Objects.toString(execution.getVariable(prefix + step + "ReturnCode"), null)
                : HTTP_OK;
    }

    private String controllerMessage(DelegateExecution execution, String step, String action, String code) {
        if (!hasRequest(execution, step)) {
            return "";
        }
        String response = Objects.toString(execution.getVariable(prefix + step + "Response"), null).replace("$", "")
                .replace("<?xml version=\"1.0\" encoding=\"UTF-8\"?>", "");
        boolean matched = HTTP_OK.equals(code);
        if (matched && Boolean.TRUE.equals(utils.nodeExists(response, "response-code"))) {
            String innerCode = (String) utils.getNodeText(response, "response-code");
            matched = HTTP_OK.equals(innerCode) || "".equals(innerCode) || "0".equals(innerCode);
        }
        return matched ? " + SNDC " + action + " rollback completed." : " + SDNC " + action + " rollback failed. ";
    }

    public void processJavaException(DelegateExecution execution) {
        enterActivity(execution);
        try {
            logger.debug("Network rollback variables: {}", execution.getVariables());
            execution.setVariable("UnexpectedError", "Caught a Java Lang Exception - " + prefix);
            exceptionUtil.buildWorkflowException(execution, 500, "Caught a Java Lang Exception");
        } catch (Exception ex) {
            logger.debug("Exception in processJavaException", ex);
            execution.setVariable("UnexpectedError", "Exception in processJavaException method - " + prefix);
            exceptionUtil.buildWorkflowException(execution, 500, "Exception in processJavaException method" + prefix);
        }
    }

    private void enterActivity(DelegateExecution execution) {
        execution.getVariable("isDebugLogEnabled");
        execution.setVariable("prefix", prefix);
    }

    public static final class CopyWorkflowException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            execution.setVariable("workflowException", execution.getVariable("WorkflowException"));
        }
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

    public NetworkUtils getNetworkUtils() {
        return networkUtils;
    }

    public void setNetworkUtils(NetworkUtils networkUtils) {
        this.networkUtils = networkUtils;
    }

    public SDNCAdapterUtils getSdncAdapterUtils() {
        return sdncAdapterUtils;
    }

    public void setSdncAdapterUtils(SDNCAdapterUtils sdncAdapterUtils) {
        this.sdncAdapterUtils = sdncAdapterUtils;
    }

    public Object getClassName() {
        return className;
    }

    public void setClassName(Object className) {
        this.className = className;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstanceRollback().preProcessRequest(execution);
        }
    }

    public static final class ValidateRollbackResponses implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstanceRollback().validateRollbackResponses(execution);
        }
    }

    public static final class ProcessJavaException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstanceRollback().processJavaException(execution);
        }
    }

    public static final class SetNetworkAdapterResponseCode implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateNetworkInstanceRollback().setNetworkAdapterResponseCode(execution);
        }
    }
}
