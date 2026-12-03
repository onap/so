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
import java.util.Objects;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.VfModule;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.core.WorkflowException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class UpdateAAIVfModule extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(UpdateAAIVfModule.class);
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", "UAAIVfMod_");
        execution.setVariable("UAAIVfMod_vnfId", null);
        execution.setVariable("UAAIVfMod_vfModuleId", null);
        execution.setVariable("UAAIVfMod_orchestrationStatus", null);
        execution.setVariable("UAAIVfMod_heatStackId", null);
        execution.setVariable("UAAIVfMod_volumeGroupId", null);
        execution.setVariable("UAAIVfMod_getVfModuleResponseCode", null);
        execution.setVariable("UAAIVfMod_getVfModuleResponse", "");
        execution.setVariable("UAAIVfMod_updateVfModuleResponseCode", null);
        execution.setVariable("UAAIVfMod_updateVfModuleResponse", "");
    }

    public void preProcessRequest(DelegateExecution execution) {
        try {
            String request = (String) execution.getVariable("UpdateAAIVfModuleRequest");
            initProcessVariables(execution);
            execution.setVariable("UAAIVfMod_vnfId", getRequiredNodeText(execution, request, "vnf-id"));
            execution.setVariable("UAAIVfMod_vfModuleId", getRequiredNodeText(execution, request, "vf-module-id"));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "preProcessRequest", error);
        }
    }

    public void getVfModule(DelegateExecution execution) {
        try {
            String vnfId = (String) execution.getVariable("UAAIVfMod_vnfId");
            String moduleId = (String) execution.getVariable("UAAIVfMod_vfModuleId");
            try {
                Optional<VfModule> module = getAAIClient().get(VfModule.class, moduleUri(vnfId, moduleId));
                if (module.isPresent()) {
                    execution.setVariable("UAAIVfMod_getVfModuleResponseCode", 200);
                    execution.setVariable("UAAIVfMod_getVfModuleResponse", module.get());
                } else {
                    execution.setVariable("UAAIVfMod_getVfModuleResponseCode", 404);
                    execution.setVariable("UAAIVfMod_getVfModuleResponse", "VF Module not found in AAI");
                }
            } catch (Exception error) {
                execution.setVariable("UAAIVfMod_getVfModuleResponseCode", 500);
                execution.setVariable("UAAIVfMod_getVfModuleResponse", "AAI GET Failed:" + error.getMessage());
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "getVfModule", error);
        }
    }

    public void updateVfModule(DelegateExecution execution) {
        try {
            String vnfId = (String) execution.getVariable("UAAIVfMod_vnfId");
            String moduleId = (String) execution.getVariable("UAAIVfMod_vfModuleId");
            VfModule inventory = (VfModule) execution.getVariable("UAAIVfMod_getVfModuleResponse");
            String request = (String) execution.getVariable("UpdateAAIVfModuleRequest");

            String requestedModelId = (String) utils.getNodeText(request, "persona-model-id");
            String requestedModelVersion = (String) utils.getNodeText(request, "persona-model-version");
            String personaModelVersion = "";
            if (requestedModelId != null && requestedModelVersion != null) {
                String currentModelId =
                        inventory.getModelInvariantId() == null ? Objects.toString(inventory.getModelVersionId(), "")
                                : inventory.getModelInvariantId();
                if (!requestedModelId.equals(currentModelId)) {
                    // SO-4457: a mismatching model exits the existing workflow before PATCH.
                    throw new PersonaModelMismatch("Can't update VF Module " + moduleId
                            + " since there is 'persona-model-id' mismatch between the current and new values");
                }
                personaModelVersion = updateVfModuleNode(request, "persona-model-version");
            }

            VfModule payload = new VfModule();
            payload.setVfModuleId(moduleId);
            payload.setOrchestrationStatus(updateVfModuleNode(request, "orchestration-status"));
            payload.setHeatStackId(updateVfModuleNode(request, "heat-stack-id"));
            payload.setPersonaModelVersion(personaModelVersion);
            payload.setContrailServiceInstanceFqdn(updateVfModuleNode(request, "contrail-service-instance-fqdn"));

            try {
                getAAIClient().update(moduleUri(vnfId, moduleId), payload);
                execution.setVariable("UAAIVfMod_updateVfModuleResponseCode", 200);
                execution.setVariable("UAAIVfMod_updateVfModuleResponse", "Success");
            } catch (NotFoundException error) {
                execution.setVariable("UAAIVfMod_updateVfModuleResponseCode", 404);
                execution.setVariable("UAAIVfMod_updateVfModuleResponse", error.getMessage());
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "vf-module " + moduleId + " not found for under vnf " + vnfId + " in A&AI!");
            } catch (Exception error) {
                execution.setVariable("UAAIVfMod_updateVfModuleResponseCode", 500);
                execution.setVariable("UAAIVfMod_updateVfModuleResponse", "AAI PATCH Failed:" + error.getMessage());
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "Exception occurred while executing AAI PATCH:" + error.getMessage());
            }
        } catch (BpmnError | PersonaModelMismatch error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "updateVfModule", error);
        }
    }

    private String updateVfModuleNode(String request, String element) {
        if (!Boolean.TRUE.equals(utils.nodeExists(request, element))) {
            return null;
        }
        String value = (String) utils.getNodeText(request, element);
        return "DELETE".equals(value) ? "" : value;
    }

    public void handleAAIQueryFailure(DelegateExecution execution) {
        logger.error("Error occurred attempting to query AAI, Response Code {}",
                execution.getVariable("UAAIVfMod_getVfModuleResponseCode"));
        WorkflowException error = new WorkflowException(getProcessKey(execution), 5000,
                (String) execution.getVariable("UAAIVfMod_getVfModuleResponse"));
        execution.setVariable("WorkflowException", error);
    }

    private static AAIResourceUri moduleUri(String vnfId, String moduleId) {
        return AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId).vfModule(moduleId));
    }

    private void fail(DelegateExecution execution, String method, Exception error) {
        logger.error("Error in {}", method, error);
        exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                "Error in " + method + "(): " + error.getMessage());
    }

    private static final class PersonaModelMismatch extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        private PersonaModelMismatch(String message) {
            super(message);
        }
    }


    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public static final class QueryVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateAAIVfModule().getVfModule(execution);
        }
    }

    public static final class HandleQueryFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateAAIVfModule().handleAAIQueryFailure(execution);
        }
    }

    public static final class UpdateVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateAAIVfModule().updateVfModule(execution);
        }
    }

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateAAIVfModule().preProcessRequest(execution);
        }
    }
}
