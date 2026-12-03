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

package org.onap.so.bpmn.common.scripts;

import jakarta.ws.rs.NotFoundException;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aai.domain.yang.VfModule;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.so.bpmn.core.WorkflowException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PrepareUpdateAAIVfModule extends VfModuleBase {
    private static final Logger logger = LoggerFactory.getLogger(PrepareUpdateAAIVfModule.class);
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", "PUAAIVfMod_");
        execution.setVariable("PUAAIVfMod_vnfId", null);
        execution.setVariable("PUAAIVfMod_vfModuleId", null);
        execution.setVariable("PUAAIVfMod_vnfName", null);
        execution.setVariable("PUAAIVfMod_orchestrationStatus", null);
        execution.setVariable("PUAAIVfMod_vfModule", null);
        execution.setVariable("PUAAIVfMod_vfModuleOK", false);
        execution.setVariable("PUAAIVfMod_vfModuleValidationError", null);
        execution.setVariable("PUAAIVfMod_getVnfResponseCode", null);
        execution.setVariable("PUAAIVfMod_getVnfResponse", "");
        execution.setVariable("PUAAIVfMod_updateVfModuleResponseCode", null);
        execution.setVariable("PUAAIVfMod_updateVfModuleResponse", "");
        execution.setVariable("PUAAIVfMod_outVfModule", null);
    }

    public void preProcessRequest(DelegateExecution execution) {
        try {
            String request = (String) execution.getVariable("PrepareUpdateAAIVfModuleRequest");
            initProcessVariables(execution);
            execution.setVariable("PUAAIVfMod_vnfId", getRequiredNodeText(execution, request, "vnf-id"));
            execution.setVariable("PUAAIVfMod_vfModuleId", getRequiredNodeText(execution, request, "vf-module-id"));
            execution.setVariable("PUAAIVfMod_orchestrationStatus",
                    getRequiredNodeText(execution, request, "orchestration-status"));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "preProcessRequest", error);
        }
    }

    public void getGenericVnf(DelegateExecution execution) {
        try {
            String vnfId = (String) execution.getVariable("PUAAIVfMod_vnfId");
            try {
                AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId));
                GenericVnf vnf = new AAIResourcesClient().get(uri.depth(Depth.ONE), NotFoundException.class)
                        .asBean(GenericVnf.class).get();
                execution.setVariable("PUAAIVfMod_getVnfResponse", vnf);
                execution.setVariable("PUAAIVfMod_getVnfResponseCode", 200);
            } catch (Exception error) {
                logger.debug("Exception occurred while executing AAI GET", error);
                execution.setVariable("PUAAIVfMod_getVnfResponseCode", 500);
                execution.setVariable("PUAAIVfMod_getVnfResponse", "AAI GET Failed:" + error.getMessage());
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "getGenericVnf", error);
        }
    }

    public void validateVfModule(DelegateExecution execution) {
        try {
            GenericVnf vnf = (GenericVnf) execution.getVariable("PUAAIVfMod_getVnfResponse");
            String vnfId = (String) execution.getVariable("PUAAIVfMod_vnfId");
            String moduleId = (String) execution.getVariable("PUAAIVfMod_vfModuleId");
            execution.setVariable("PUAAIVfMod_vnfName", vnf.getVnfName());
            AAIResourceUri uri = moduleUri(vnfId, moduleId);
            AAIResourcesClient client = new AAIResourcesClient();
            if (!client.exists(uri)) {
                rejectModule(execution, "VF Module '" + moduleId + "' does not exist in Generic VNF '" + vnfId + "'");
                return;
            }

            VfModule module = client.get(uri, NotFoundException.class).asBean(VfModule.class).get();
            execution.getVariable("PUAAIVfMod_orchestrationStatus");
            if (Boolean.TRUE.equals(module.isIsBaseVfModule()) && vnf.getVfModules().getVfModule().size() > 1
                    && "pending-delete".equals(module.getOrchestrationStatus())) {
                rejectModule(execution, "Orchestration status for VF Module '" + moduleId
                        + "' cannot be set to 'pending-delete' since it is the base VF Module and it's not the only VF Module in Generic VNF '"
                        + vnfId + "'");
            } else {
                execution.setVariable("PUAAIVfMod_vfModule", module);
                execution.setVariable("PUAAIVfMod_vfModuleOK", true);
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "validateVfModule", error);
        }
    }

    private static void rejectModule(DelegateExecution execution, String reason) {
        execution.setVariable("PUAAIVfMod_vfModuleValidationError", reason);
        execution.setVariable("PUAAIVfMod_vfModuleOK", false);
    }

    public void updateVfModule(DelegateExecution execution) {
        try {
            String vnfId = (String) execution.getVariable("PUAAIVfMod_vnfId");
            String moduleId = (String) execution.getVariable("PUAAIVfMod_vfModuleId");
            String orchestration = (String) execution.getVariable("PUAAIVfMod_orchestrationStatus");
            VfModule module = (VfModule) execution.getVariable("PUAAIVfMod_vfModule");
            module.setVfModuleId(moduleId);
            module.setOrchestrationStatus(orchestration);
            new AAIResourcesClient().update(moduleUri(vnfId, moduleId), module);
            execution.setVariable("PUAAIVfMod_updateVfModuleResponseCode", 200);
            execution.setVariable("PUAAIVfMod_outVfModule", module);
            logger.debug("Output PUAAIVfMod_vnfName set to {}", execution.getVariable("PUAAIVfMod_vnfName"));
            execution.setVariable("WorkflowResponse", module);
            execution.setVariable("PUAAIVfMod_heatStackId", module.getHeatStackId());
        } catch (BpmnError error) {
            execution.setVariable("PUAAIVfMod_updateVfModuleResponseCode", 500);
            throw error;
        } catch (Exception error) {
            execution.setVariable("PUAAIVfMod_updateVfModuleResponseCode", 500);
            fail(execution, "updateVfModule", error);
        }
    }

    public void handleVnfNotFound(DelegateExecution execution) {
        logger.error("Error occurred attempting to query AAI, Response Code {}",
                execution.getVariable("PUAAIVfMod_getVnfResponseCode"));
        recordError(execution, (String) execution.getVariable("PUAAIVfMod_getVnfResponse"));
    }

    public void handleVfModuleValidationError(DelegateExecution execution) {
        recordError(execution,
                "VF Module validation error: " + execution.getVariable("PUAAIVfMod_vfModuleValidationError"));
    }

    public void handleUpdateVfModuleFailure(DelegateExecution execution) {
        logger.error("Error occurred attempting to update VF Module in AAI, Response Code {}",
                execution.getVariable("PUAAIVfMod_updateVfModuleResponseCode"));
        recordError(execution, (String) execution.getVariable("PUAAIVfMod_updateVfModuleResponse"));
    }

    private void recordError(DelegateExecution execution, String message) {
        execution.setVariable("WorkflowException", new WorkflowException(getProcessKey(execution), 5000, message));
    }

    private static AAIResourceUri moduleUri(String vnfId, String moduleId) {
        return AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId).vfModule(moduleId));
    }

    private void fail(DelegateExecution execution, String method, Exception error) {
        logger.error("Error in {}", method, error);
        exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                "Error in " + method + "(): " + error.getMessage());
    }


    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public static final class QueryGenericVnf implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new PrepareUpdateAAIVfModule().getGenericVnf(execution);
        }
    }

    public static final class ValidateVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new PrepareUpdateAAIVfModule().validateVfModule(execution);
        }
    }

    public static final class HandleVnfNotFound implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new PrepareUpdateAAIVfModule().handleVnfNotFound(execution);
        }
    }

    public static final class HandleValidationError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new PrepareUpdateAAIVfModule().handleVfModuleValidationError(execution);
        }
    }

    public static final class HandleUpdateFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new PrepareUpdateAAIVfModule().handleUpdateVfModuleFailure(execution);
        }
    }

    public static final class UpdateVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new PrepareUpdateAAIVfModule().updateVfModule(execution);
        }
    }

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new PrepareUpdateAAIVfModule().preProcessRequest(execution);
        }
    }
}
