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
import org.onap.aai.domain.yang.VolumeGroup;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.Relationships;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.constants.Defaults;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ConfirmVolumeGroupTenant extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(ConfirmVolumeGroupTenant.class);

    private String prefix = "CVGT_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            String volumeGroupId = (String) execution.getVariable("volumeGroupId");
            String incomingGroupName = (String) execution.getVariable("volumeGroupName");
            String incomingTenantId = (String) execution.getVariable("tenantId");
            String cloudRegion = (String) execution.getVariable("aicCloudRegion");
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                    .cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion).volumeGroup(volumeGroupId));
            AAIResultWrapper result = getAAIClient().get(uri);
            Optional<VolumeGroup> volume = result.asBean(VolumeGroup.class);
            Optional<Relationships> relationships = result.getRelationships();
            if (volume.isEmpty()) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 1,
                        "Error Searching AAI for Volume Group. Received a Bad Response.");
                return;
            }

            VolumeGroup volumeGroup = volume.get();
            execution.setVariable("queryAAIVolumeGroupResponse", volumeGroup);
            String ownerTenant = "";
            if (relationships.isPresent()) {
                for (AAIResourceUri tenant : relationships.get().getRelatedUris(Types.TENANT)) {
                    ownerTenant = tenant.getURIKeys().get(Types.TENANT.getUriParams().tenantId);
                }
            }
            execution.setVariable("tenantIdsMatch", incomingTenantId != null && incomingTenantId.equals(ownerTenant));
            execution.setVariable("groupNamesMatch", incomingGroupName == null || incomingGroupName.isEmpty()
                    || incomingGroupName.equals(volumeGroup.getVolumeGroupName()));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing queryAAIForVolumeGroup.", "BPMN", ErrorCode.UnknownError.getValue(),
                    error.getMessage());
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000,
                    "Internal Error - Occured in preProcessRequest.");
        }
    }

    public void assignVolumeHeatId(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        try {
            VolumeGroup volume = (VolumeGroup) execution.getVariable("queryAAIVolumeGroupResponse");
            String heatStackId = volume.getHeatStackId();
            execution.setVariable("volumeHeatStackId", heatStackId);
            execution.setVariable("ConfirmVolumeGroupTenantResponse", heatStackId);
            execution.setVariable("WorkflowResponse", heatStackId);
        } catch (Exception error) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing assignVolumeHeatId.", "BPMN", ErrorCode.UnknownError.getValue(),
                    error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000,
                    "Internal Error - Occured in assignVolumeHeatId.");
        }
    }

    public void assignWorkflowException(DelegateExecution execution, String message) {
        execution.setVariable("prefix", prefix);
        getProcessKey(execution);
        try {
            exceptionUtil.buildWorkflowException(execution, 1,
                    "Volume Group " + execution.getVariable("volumeGroupId") + " " + message);
        } catch (Exception error) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing assignWorkflowException.", "BPMN", ErrorCode.UnknownError.getValue(),
                    error);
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

    public static final class QueryVolumeGroup implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ConfirmVolumeGroupTenant().preProcessRequest(execution);
        }
    }

    public static final class HandleTenantMismatch implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ConfirmVolumeGroupTenant().assignWorkflowException(execution, "does not belong to your tenant");
        }
    }

    public static final class AssignHeatId implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ConfirmVolumeGroupTenant().assignVolumeHeatId(execution);
        }
    }

    public static final class HandleNameMismatch implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ConfirmVolumeGroupTenant().assignWorkflowException(execution, "name does not match");
        }
    }
}
