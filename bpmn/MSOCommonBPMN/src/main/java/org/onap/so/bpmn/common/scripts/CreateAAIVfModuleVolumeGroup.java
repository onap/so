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

import java.util.Optional;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.VfModule;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CreateAAIVfModuleVolumeGroup extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(CreateAAIVfModuleVolumeGroup.class);
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", "CAAIVfModVG_");
        execution.setVariable("CAAIVfModVG_vnfId", null);
        execution.setVariable("CAAIVfModVG_vfModuleId", null);
        execution.setVariable("CAAIVfModVG_aicCloudRegion", null);
        execution.setVariable("CAAIVfModVG_volumeGroupId", null);
        execution.setVariable("CAAIVfModVG_getVfModuleResponseCode", null);
        execution.setVariable("CAAIVfModVG_getVfModuleResponse", "");
        execution.setVariable("CAAIVfModVG_updateVfModuleResponseCode", null);
        execution.setVariable("CAAIVfModVG_updateVfModuleResponse", "");
    }

    public void preProcessRequest(DelegateExecution execution) {
        try {
            String request = (String) execution.getVariable("CreateAAIVfModuleVolumeGroupRequest");
            initProcessVariables(execution);
            execution.setVariable("CAAIVfModVG_vnfId", getRequiredNodeText(execution, request, "vnf-id"));
            execution.setVariable("CAAIVfModVG_vfModuleId", getRequiredNodeText(execution, request, "vf-module-id"));
            execution.setVariable("CAAIVfModVG_aicCloudRegion",
                    getRequiredNodeText(execution, request, "aic-cloud-region"));
            execution.setVariable("CAAIVfModVG_cloudOwner", getRequiredNodeText(execution, request, "cloud-owner"));
            execution.setVariable("CAAIVfModVG_volumeGroupId",
                    getRequiredNodeText(execution, request, "volume-group-id"));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            logger.error("Error in preProcessRequest", error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in preProcessRequest(): " + error.getMessage());
        }
    }

    public void getVfModule(DelegateExecution execution) {
        try {
            String vnfId = (String) execution.getVariable("CAAIVfModVG_vnfId");
            String moduleId = (String) execution.getVariable("CAAIVfModVG_vfModuleId");
            try {
                Optional<VfModule> module = getAAIClient().get(VfModule.class, moduleUri(vnfId, moduleId));
                if (module.isPresent()) {
                    execution.setVariable("CAAIVfModVG_getVfModuleResponseCode", 200);
                    execution.setVariable("CAAIVfModVG_getVfModuleResponse", module.get());
                } else {
                    execution.setVariable("CAAIVfModVG_getVfModuleResponseCode", 404);
                    execution.setVariable("CAAIVfModVG_getVfModuleResponse", "VF-Module Not found!!");
                }
            } catch (Exception error) {
                logger.debug("Exception occurred while executing AAI GET", error);
                execution.setVariable("CAAIVfModVG_getVfModuleResponseCode", 500);
                execution.setVariable("CAAIVfModVG_getVfModuleResponse", "AAI GET Failed:" + error.getMessage());
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in getVfModule(): " + error.getMessage());
        }
    }

    public void updateVfModule(DelegateExecution execution) {
        try {
            String vnfId = (String) execution.getVariable("CAAIVfModVG_vnfId");
            String moduleId = (String) execution.getVariable("CAAIVfModVG_vfModuleId");
            VfModule module = (VfModule) execution.getVariable("CAAIVfModVG_getVfModuleResponse");
            if (module.getResourceVersion() == null) {
                throw new IllegalStateException(
                        "Can't update VF Module " + moduleId + " since 'resource-version' is missing");
            }
            String cloudRegion = (String) execution.getVariable("CAAIVfModVG_aicCloudRegion");
            String cloudOwner = (String) execution.getVariable("CAAIVfModVG_cloudOwner");
            String volumeGroupId = (String) execution.getVariable("CAAIVfModVG_volumeGroupId");
            try {
                AAIResourceUri moduleUri = moduleUri(vnfId, moduleId);
                AAIResourceUri volumeUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                        .cloudRegion(cloudOwner, cloudRegion).volumeGroup(volumeGroupId));
                logger.debug("Creating relationship between VF module {} and volume group {}", moduleUri.build(),
                        volumeUri.build());
                getAAIClient().connect(moduleUri, volumeUri);
                execution.setVariable("CAAIVfModVG_updateVfModuleResponseCode", 200);
                execution.setVariable("CAAIVfModVG_updateVfModuleResponse", "Success");
            } catch (Exception error) {
                logger.debug("Exception occurred while executing AAI PUT", error);
                execution.setVariable("CAAIVfModVG_updateVfModuleResponseCode", 500);
                execution.setVariable("CAAIVfModVG_updateVfModuleResponse", "AAI PUT Failed:" + error.getMessage());
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error in updateVfModule(): " + error.getMessage());
        }
    }

    private static AAIResourceUri moduleUri(String vnfId, String moduleId) {
        return AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId).vfModule(moduleId));
    }

    public void handleAAIQueryFailure(DelegateExecution execution) {
        logger.error("Error occurred attempting to query AAI, Response Code {}",
                execution.getVariable("CAAIVfModVG_getVfModuleResponseCode"));
        new ExceptionUtil().buildWorkflowException(execution, 5000,
                (String) execution.getVariable("CAAIVfModVG_getVfModuleResponse"));
    }

    public void handleUpdateVfModuleFailure(DelegateExecution execution) {
        logger.error("Error occurred attempting to update VF Module in AAI, Response Code {}",
                execution.getVariable("CAAIVfModVG_updateVfModuleResponseCode"));
        new ExceptionUtil().buildWorkflowException(execution, 5000,
                (String) execution.getVariable("CAAIVfModVG_updateVfModuleResponse"));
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
            new CreateAAIVfModuleVolumeGroup().getVfModule(execution);
        }
    }

    public static final class HandleQueryFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModuleVolumeGroup().handleAAIQueryFailure(execution);
        }
    }

    public static final class HandleUpdateFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModuleVolumeGroup().handleUpdateVfModuleFailure(execution);
        }
    }

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModuleVolumeGroup().preProcessRequest(execution);
        }
    }

    public static final class UpdateVfModule implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateAAIVfModuleVolumeGroup().updateVfModule(execution);
        }
    }
}
