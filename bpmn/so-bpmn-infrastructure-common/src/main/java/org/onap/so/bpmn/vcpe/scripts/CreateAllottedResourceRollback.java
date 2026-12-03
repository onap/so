/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ Copyright (C) 2017 AT&T Intellectual
 * Property. All rights reserved. ================================================================================
 * Modifications Copyright (c) 2019 Samsung
 * ================================================================================ Licensed under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except in compliance with the License. You may obtain a copy
 * of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.vcpe.scripts;

import static org.apache.commons.lang3.StringUtils.isBlank;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.AllottedResourceUtils;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Compensation for a failed BRG or TXC allotted resource create request. */
public abstract class CreateAllottedResourceRollback extends AbstractServiceTaskProcessor {
    private final Logger logger = LoggerFactory.getLogger(getClass());
    private final String rollbackType;
    private String prefix;
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    protected CreateAllottedResourceRollback(String prefix, String rollbackType) {
        this.prefix = prefix;
        this.rollbackType = rollbackType;
    }

    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            logger.debug("RollbackData: {}", rollbackData);
            if (rollbackData != null && rollbackData.hasType(rollbackType)) {
                execution.setVariable("serviceInstanceId", rollbackData.get(rollbackType, "serviceInstanceId"));
                execution.setVariable("parentServiceInstanceId",
                        rollbackData.get(rollbackType, "parentServiceInstanceId"));
                execution.setVariable("allottedResourceId", rollbackData.get("SERVICEINSTANCE", "allottedResourceId"));
                if ("true".equals(rollbackData.get(rollbackType, "rollbackAAI"))) {
                    execution.setVariable("rollbackAAI", true);
                    execution.setVariable("aaiARPath", rollbackData.get(rollbackType, "aaiARPath"));
                }
                if ("true".equals(rollbackData.get(rollbackType, "rollbackSDNCassign"))) {
                    prepareSdncCompensation(execution, rollbackData);
                }
                if (!Boolean.TRUE.equals(execution.getVariable("rollbackAAI"))
                        && !Boolean.TRUE.equals(execution.getVariable("rollbackSDNC"))) {
                    execution.setVariable("skipRollback", true);
                }
            } else {
                execution.setVariable("skipRollback", true);
            }
            if ("true".equals(execution.getVariable("disableRollback"))) {
                execution.setVariable("skipRollback", true);
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            String message = "Exception in preProcessRequest " + error.getMessage();
            logger.debug(message, error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    private void prepareSdncCompensation(DelegateExecution execution, RollbackData rollbackData) {
        execution.setVariable("rollbackSDNC", true);
        execution.setVariable("deactivateSdnc", rollbackData.get(rollbackType, "rollbackSDNCactivate"));
        execution.setVariable("deleteSdnc", rollbackData.get(rollbackType, "rollbackSDNCcreate"));
        execution.setVariable("unassignSdnc", rollbackData.get(rollbackType, "rollbackSDNCassign"));
        execution.setVariable("sdncDeactivateRequest", rollbackData.get(rollbackType, "sdncActivateRollbackReq"));
        execution.setVariable("sdncDeleteRequest", rollbackData.get(rollbackType, "sdncCreateRollbackReq"));
        execution.setVariable("sdncUnassignRequest", rollbackData.get(rollbackType, "sdncAssignRollbackReq"));
    }

    public void updateAaiAROrchStatus(DelegateExecution execution, String status) {
        AllottedResourceUtils arUtils = new AllottedResourceUtils(this);
        String aaiARPath = (String) execution.getVariable("aaiARPath");
        if (isBlank(aaiARPath) || arUtils.getARbyLink(execution, aaiARPath, "").isEmpty()) {
            String message = "AR not found in AAI at:" + aaiARPath;
            logger.debug(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, message);
        }
        arUtils.updateAROrchStatus(execution, status, aaiARPath);
    }

    public void validateSDNCResp(DelegateExecution execution, String response, String method) {
        try {
            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            boolean successIndicator = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));
            logger.debug("WorkflowException: {}, SDNC {} response: {}", workflowException, method, response);
            new SDNCAdapterUtils().validateSDNCResponse(execution, response, workflowException, successIndicator);
            if (!Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
                throw new BpmnError("MSOWorkflowException");
            }
        } catch (BpmnError error) {
            if (!"404".equals(error.getErrorCode())) {
                throw error;
            }
            logger.debug("SDNC rollback {} returned a 404. Proceeding with rollback", method);
        } catch (Exception error) {
            String message = "Exception in validateSDNCResp. " + error.getMessage();
            logger.debug(message, error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    public void deleteAaiAR(DelegateExecution execution) {
        try {
            String arLink = (String) execution.getVariable("aaiARPath");
            new AllottedResourceUtils(this).deleteAR(execution, arLink);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occurred Processing preProcessSDNCGetRequest.", "BPMN",
                    ErrorCode.UnknownError.getValue(), "Exception is:\n" + error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during SDNC GET Method:\n" + error.getMessage());
        }
    }

    public void postProcessRequest(DelegateExecution execution) {
        try {
            execution.setVariable("rollbackData", null);
            if (!Boolean.TRUE.equals(execution.getVariable("skipRollback"))) {
                execution.setVariable("rolledBack", true);
            }
        } catch (BpmnError error) {
            logger.debug("Bpmn Exception in postProcessRequest", error);
        } catch (Exception error) {
            logger.debug("Exception in postProcessRequest", error);
        }
    }

    public void processRollbackException(DelegateExecution execution) {
        try {
            execution.setVariable("rollbackData", null);
            execution.setVariable("rolledBack", false);
            execution.setVariable("rollbackError", "Caught exception in AllottedResource Create Rollback");
            execution.setVariable("WorkflowException", null);
        } catch (BpmnError error) {
            logger.debug("BPMN Error during processRollbackExceptions Method", error);
        } catch (Exception error) {
            logger.debug("Caught Exception during processRollbackExceptions Method", error);
        }
    }

    public void processRollbackJavaException(DelegateExecution execution) {
        try {
            execution.setVariable("rollbackData", null);
            execution.setVariable("rolledBack", false);
            execution.setVariable("rollbackError", "Caught Java exception in AllottedResource Create Rollback");
        } catch (Exception error) {
            logger.debug("Caught Exception in processRollbackJavaException", error);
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
}
