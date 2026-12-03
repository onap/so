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

import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.bpmn.core.WorkflowException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoCreateServiceInstanceRollback extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateServiceInstanceRollback.class);
    private static final String SERVICE = "SERVICEINSTANCE";
    private final ExceptionUtil exceptionUtil = new ExceptionUtil();
    private String prefix = "DCRESIRB_";

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        execution.setVariable("rollbackAAI", false);
        execution.setVariable("rollbackSDNC", false);
        try {
            RollbackData rollback = (RollbackData) execution.getVariable("rollbackData");
            if (rollback != null && rollback.hasType(SERVICE)) {
                for (String name : new String[] {"serviceInstanceId", "subscriptionServiceType",
                        "globalSubscriberId"}) {
                    execution.setVariable(name, rollback.get(SERVICE, name));
                }
                boolean rollbackAai = "true".equals(rollback.get(SERVICE, "rollbackAAI"));
                boolean rollbackSdnc = "true".equals(rollback.get(SERVICE, "rollbackSDNC"));
                if (rollbackAai) {
                    execution.setVariable("rollbackAAI", true);
                }
                if (rollbackSdnc) {
                    execution.setVariable("rollbackSDNC", true);
                }
                if (!rollbackAai && !rollbackSdnc) {
                    execution.setVariable("skipRollback", true);
                }
                execution.setVariable("sdncDelete", rollback.get(SERVICE, "sdncDelete"));
                execution.setVariable("sdncDeactivate", rollback.get(SERVICE, "sdncDeactivate"));
            } else {
                execution.setVariable("skipRollback", true);
            }
            if ("true".equals(execution.getVariable("disableRollback"))) {
                execution.setVariable("skipRollback", true);
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in Create ServiceInstance Rollback preProcessRequest " + error.getMessage());
        }
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        try {
            WorkflowException workflowException = (WorkflowException) execution.getVariable("WorkflowException");
            boolean success = Boolean.TRUE.equals(execution.getVariable("SDNCA_SuccessIndicator"));
            new SDNCAdapterUtils().validateSDNCResponse(execution, response, workflowException, success);
            if (Boolean.TRUE.equals(execution.getVariable(prefix + "sdncResponseSuccess"))) {
                logger.debug("SDNC Adapter service-instance rollback successful for {}", method);
            } else {
                execution.setVariable("rolledBack", false);
                execution.setVariable("rollbackError",
                        "Error Response from SDNC Adapter service-instance rollback for " + method);
                throw new BpmnError("MSOWorkflowException");
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in Create ServiceInstance rollback for " + method + " Exception:" + error.getMessage());
        }
    }

    public void postProcessRequest(DelegateExecution execution) {
        try {
            execution.setVariable("rollbackData", null);
            boolean rollbackAai = Boolean.TRUE.equals(execution.getVariable("rollbackAAI"));
            boolean rollbackSdnc = Boolean.TRUE.equals(execution.getVariable("rollbackSDNC"));
            if (rollbackAai || rollbackSdnc) {
                execution.setVariable("rolledBack", true);
            }
            if (rollbackAai && !Boolean.TRUE.equals(execution.getVariable("GENDS_SuccessIndicator"))) {
                execution.setVariable("rolledBack", false);
                execution.setVariable("rollbackError", "Error deleting service-instance in AAI for rollback");
            }
        } catch (Exception error) {
            logger.debug("Exception in Create ServiceInstance Rollback postProcessRequest. {}", error.getMessage());
        }
    }

    public void processRollbackException(DelegateExecution execution) {
        try {
            execution.setVariable("rollbackData", null);
            execution.setVariable("rollbackError", "Caught exception in ServiceInstance Create Rollback");
            execution.setVariable("WorkflowException", null);
        } catch (Exception error) {
            logger.debug("Caught Exception during processRollbackExceptions Method", error);
        }
    }

    public void processRollbackJavaException(DelegateExecution execution) {
        try {
            execution.setVariable("rollbackData", null);
            execution.setVariable("rollbackError", "Caught Java exception in ServiceInstance Create Rollback");
        } catch (Exception error) {
            logger.debug("Caught Exception in processRollbackJavaException", error);
        }
    }

    public static class Prepare implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstanceRollback().preProcessRequest(execution);
        }
    }

    public static class ValidateDeactivation implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            String response = Objects.toString(execution.getVariable("sdncDeactivateResponse"), null);
            new DoCreateServiceInstanceRollback().validateSDNCResponse(execution, response, "deactivate");
        }
    }

    public static class Complete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstanceRollback().postProcessRequest(execution);
        }
    }

    public static class WorkflowError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstanceRollback().processRollbackException(execution);
        }
    }

    public static class JavaError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateServiceInstanceRollback().processRollbackJavaException(execution);
        }
    }
}
