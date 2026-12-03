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

import java.io.Serializable;
import java.util.Map;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Coordinates compensation of a VNF and its VF modules. */
public class DoCreateVnfAndModulesRollback extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateVnfAndModulesRollback.class);

    private String prefix = "DCVAMR_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            execution.setVariable("rolledBack", null);
            execution.setVariable("rollbackError", null);
            if ("true".equals(execution.getVariable("disableRollback"))) {
                execution.setVariable("skipRollback", true);
            }

            execution.setVariable("DCVAMR_vnfId", Objects.toString(rollbackData.get("VNF", "vnfId"), null));
            execution.setVariable("mso-request-id", execution.getVariable("msoRequestId"));
            execution.setVariable("DCVAMR_rollbackSDNCAssign", rollbackData.get("VNF", "rollbackSDNCAssign"));
            execution.setVariable("DCVAMR_rollbackSDNCActivate", rollbackData.get("VNF", "rollbackSDNCActivate"));
            execution.setVariable("DCVAMR_rollbackVnfCreate", rollbackData.get("VNF", "rollbackVnfCreate"));
            for (String key : new String[] {"sdncCallbackUrl", "tenantId", "source", "serviceInstanceId",
                    "cloudSiteId"}) {
                execution.setVariable("DCVAMR_" + key, Objects.toString(rollbackData.get("VNF", key), null));
            }

            String created = (String) rollbackData.get("VNFANDMODULES", "numOfCreatedAddOnModules");
            int addOnModules = created == null ? 0 : Integer.parseInt(created);
            execution.setVariable("DCVAMR_numOfAddOnModules", addOnModules);
            execution.setVariable("DCVAMR_numOfModulesToDelete",
                    rollbackData.get("VFMODULE_BASE") == null ? 0 : addOnModules + 1);
            execution.setVariable("DCVAMR_aLaCarte", false);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            logger.debug("Error in DoCreateVnfAndModulesRollback preProcessRequest", ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DoCreateVnfAndModulesRollback PreProcessRequest");
        }
    }

    public void preProcessCreateVfModuleRollback(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            int count = modulesToDelete(execution);
            String key = count > 1 ? "VFMODULE_ADDON_" + (count - 1) : "VFMODULE_BASE";
            Map<String, Serializable> module = rollbackData.get(key);

            RollbackData moduleRollback = new RollbackData();
            if (module != null) {
                module.forEach(
                        (name, value) -> moduleRollback.put("VFMODULE", String.valueOf(name), String.valueOf(value)));
            }
            execution.setVariable("DCVAMR_RollbackData", moduleRollback);
        } catch (Exception ex) {
            fail(execution, "Error Occurred during preProcessCreateVfModuleRollback Method:\n", ex);
        }
    }

    public void postProcessCreateVfModuleRollback(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        Object rolledBack = false;
        try {
            rolledBack = execution.getVariable("DCVM_rolledBack");
            execution.setVariable("DCVAMR_numOfModulesToDelete", modulesToDelete(execution) - 1);
        } catch (Exception ex) {
            fail(execution, "Error Occurred during postProcessCreateVfModuleRollback Method:\n", ex);
        }
        if (Boolean.FALSE.equals(rolledBack)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occurred during rollback of DoCreateVfModule");
        }
    }

    private int modulesToDelete(DelegateExecution execution) {
        return ((Number) execution.getVariable("DCVAMR_numOfModulesToDelete")).intValue();
    }

    public void preProcessSDNCDeactivateRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        String serviceInstanceId = text(execution, "serviceInstanceId");
        try {
            String request = buildSDNCRequest(execution, serviceInstanceId, "deactivate");
            execution.setVariable(prefix + "deactivateSDNCRequest", utils.formatXml(request));
        } catch (Exception ex) {
            fail(execution, "Error Occurred during preProcessSDNCDeactivateRequest Method:\n", ex);
        }
    }

    public void preProcessSDNCUnassignRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String request = buildSDNCRequest(execution, text(execution, "serviceInstanceId"), "unassign");
            execution.setVariable(prefix + "unassignSDNCRequest", request);
        } catch (Exception ex) {
            fail(execution, "Error Occured during  preProcessSDNCUnassignRequest Method:\n", ex);
        }
    }

    public String buildSDNCRequest(DelegateExecution execution, String serviceInstanceId, String action) {
        String requestId = text(execution, "testReqId");
        if (requestId == null) {
            requestId = execution.getVariable("msoRequestId") + "-" + System.currentTimeMillis();
        }
        return ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                + "\t   <sdncadapter:RequestHeader>\n" + "\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                + "\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                + "\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                + "\t\t\t\t<sdncadapter:SvcOperation>vnf-topology-operation</sdncadapter:SvcOperation>\n"
                + "\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                + "\t\t\t\t<sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                + "\t\t</sdncadapter:RequestHeader>\n" + "\t<sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t<request-information>\n" + "\t\t\t<request-id>%s</request-id>\n"
                + "\t\t\t<request-action>DeleteVnfInstance</request-action>\n" + "\t\t\t<source>%s</source>\n"
                + "\t\t\t<notification-url/>\n" + "\t\t\t<order-number/>\n" + "\t\t\t<order-version/>\n"
                + "\t\t</request-information>\n" + "\t\t<service-information>\n" + "\t\t\t<service-id/>\n"
                + "\t\t\t<subscription-service-type/>\t\t\t\n" + "\t\t\t<service-instance-id>%s</service-instance-id>\n"
                + "\t\t\t<global-customer-id/>\n" + "\t\t</service-information>\n" + "\t\t<vnf-information>\n"
                + "\t\t\t<vnf-id>%s</vnf-id>\n" + "\t\t\t<vnf-type/>\t\t\t\n" + "\t\t</vnf-information>\n"
                + "\t\t<vnf-request-input>\t\t\t\n" + "\t\t\t<vnf-name/>\n" + "\t\t\t<tenant>%s</tenant>\n"
                + "\t\t\t<aic-cloud-region>%s</aic-cloud-region>\t\t\t\n" + "\t\t</vnf-request-input>\n"
                + "\t</sdncadapterworkflow:SDNCRequestData>\n" + "\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>")
                        .formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(serviceInstanceId),
                                MsoUtils.xmlEscape(action), escaped(execution, prefix + "sdncCallbackUrl"),
                                escaped(execution, "msoRequestId"), escaped(execution, prefix + "source"),
                                escaped(execution, prefix + "serviceInstanceId"), escaped(execution, prefix + "vnfId"),
                                escaped(execution, prefix + "tenantId"), escaped(execution, prefix + "cloudSiteId"));
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        execution.setVariable("prefix", prefix);
        WorkflowException workflowError = (WorkflowException) execution.getVariable("WorkflowException");
        Object success = execution.getVariable("SDNCA_SuccessIndicator");
        boolean successful = Boolean.TRUE.equals(success)
                || (success instanceof CharSequence && ((CharSequence) success).length() > 0);
        new SDNCAdapterUtils().validateSDNCResponse(execution, response, workflowError, successful);
        if (!Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
            logger.debug("Received a bad response from SDNC Adapter for {}", method);
            throw new BpmnError("MSOWorkflowException");
        }
    }

    public void setSuccessfulRollbackStatus(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            execution.setVariable("rolledBack", true);
            execution.setVariable("rollbackError", null);
        } catch (Exception ex) {
            fail(execution, "Error Occurred during setSuccessfulRollbackStatus Method:\n", ex);
        }
    }

    public void setFailedRollbackStatus(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            execution.setVariable("rolledBack", false);
            if (execution.getVariable("rollbackError") == null) {
                execution.setVariable("rollbackError", "Caught exception in DoCreateVnfAndModulesRollback");
            }
            execution.setVariable("rollbackData", null);
        } catch (Exception ex) {
            fail(execution, "Error Occurred during setFailedRollbackStatus Method:\n", ex);
        }
    }

    private void fail(DelegateExecution execution, String stage, Exception cause) {
        logger.debug(stage, cause);
        exceptionUtil.buildAndThrowWorkflowException(execution, 1002, stage + cause.getMessage());
    }

    private static String text(DelegateExecution execution, String key) {
        return Objects.toString(execution.getVariable(key), null);
    }

    private static String escaped(DelegateExecution execution, String key) {
        return MsoUtils.xmlEscape(execution.getVariable(key));
    }

    public static final class LogSaveWorkflowException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleRollback rollback = new DoCreateVfModuleRollback();
            rollback.logWorkflowException(execution, "DoCreateVfModuleRollback caught an event");
            rollback.saveWorkflowException(execution, "DCVFMR_CaughtWorkflowException1");
        }
    }

    public static final class ValidateDeactivation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            String response = text(execution, "DCVAMR_deactivateSDNCAdapterResponse");
            new DoDeleteVnfAndModules().validateSDNCResponse(execution, response, "deactivate");
        }
    }

    public static final class ValidateUnassignment implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            String response = text(execution, "DCVAMR_unassignSDNCAdapterResponse");
            new DoDeleteVnfAndModules().validateSDNCResponse(execution, response, "unassign");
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

    public static final class SetFailedRollbackStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModulesRollback().setFailedRollbackStatus(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModulesRollback().preProcessRequest(execution);
        }
    }

    public static final class PreProcessCreateVfModuleRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModulesRollback().preProcessCreateVfModuleRollback(execution);
        }
    }

    public static final class PostProcessCreateVfModuleRollback implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModulesRollback().postProcessCreateVfModuleRollback(execution);
        }
    }

    public static final class PreProcessSDNCDeactivateRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModulesRollback().preProcessSDNCDeactivateRequest(execution);
        }
    }

    public static final class PreProcessSDNCUnassignRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModulesRollback().preProcessSDNCUnassignRequest(execution);
        }
    }

    public static final class SetSuccessfulRollbackStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVnfAndModulesRollback().setSuccessfulRollbackStatus(execution);
        }
    }
}
