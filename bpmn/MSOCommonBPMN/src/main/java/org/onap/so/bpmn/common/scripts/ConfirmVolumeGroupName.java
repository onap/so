/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright 2018 Nokia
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

import static org.apache.commons.lang3.StringUtils.isNotEmpty;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.VolumeGroup;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.constants.Defaults;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;

public class ConfirmVolumeGroupName extends AbstractServiceTaskProcessor {
    public static final String Prefix = "CVGN_";
    private static final Logger logger = LoggerFactory.getLogger(ConfirmVolumeGroupName.class);
    private final ExceptionUtil exceptionUtil;

    public ConfirmVolumeGroupName(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public static String getPrefix() {
        return Prefix;
    }

    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", Prefix);
        execution.setVariable("CVGN_volumeGroupId", null);
        execution.setVariable("CVGN_volumeGroupName", null);
        execution.setVariable("CVGN_aicCloudRegion", null);
        execution.setVariable("CVGN_volumeGroupGetEndpoint", null);
        execution.setVariable("CVGN_volumeGroupNameMatches", false);
        execution.setVariable("CVGN_queryVolumeGroupResponseCode", null);
        execution.setVariable("CVGN_queryVolumeGroupResponse", "");
        execution.setVariable("CVGN_ResponseCode", null);
        execution.setVariable("RollbackData", null);
    }

    public void preProcessRequest(DelegateExecution execution) {
        String volumeGroupId = (String) execution.getVariable("ConfirmVolumeGroupName_volumeGroupId");
        String volumeGroupName = (String) execution.getVariable("ConfirmVolumeGroupName_volumeGroupName");
        String cloudRegion = (String) execution.getVariable("ConfirmVolumeGroupName_aicCloudRegion");
        initProcessVariables(execution);
        execution.setVariable("CVGN_volumeGroupId", volumeGroupId);
        execution.setVariable("CVGN_volumeGroupName", volumeGroupName);
        execution.setVariable("CVGN_aicCloudRegion", cloudRegion);
        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                .cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion).volumeGroup(volumeGroupId));
        execution.setVariable("CVGN_volumeGroupGetEndpoint", uri);
    }

    public void queryAAIForVolumeGroupId(DelegateExecution execution) {
        AAIResourceUri uri = (AAIResourceUri) execution.getVariable("CVGN_volumeGroupGetEndpoint");
        try {
            Optional<VolumeGroup> result = getAAIClient().get(VolumeGroup.class, uri);
            if (result.isPresent()) {
                execution.setVariable("CVGN_queryVolumeGroupResponseCode", HttpStatus.OK.value());
                execution.setVariable("CVGN_queryVolumeGroupResponse", result.get());
            } else {
                execution.setVariable("CVGN_queryVolumeGroupResponseCode", HttpStatus.NOT_FOUND.value());
                execution.setVariable("CVGN_queryVolumeGroupResponse", "Volume Group not Found!");
            }
        } catch (Exception error) {
            logger.debug("Exception occurred while executing AAI GET", error);
            execution.setVariable("CVGN_queryVolumeGroupResponseCode", HttpStatus.INTERNAL_SERVER_ERROR.value());
            execution.setVariable("CVGN_queryVolumeGroupResponse", "AAI GET Failed:" + error.getMessage());
            exceptionUtil.buildAndThrowWorkflowException(execution, HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "AAI GET Failed");
        }
    }

    public void checkAAIQueryResult(DelegateExecution execution) {
        String inventoryName = "";
        Object status = execution.getVariable("CVGN_queryVolumeGroupResponseCode");
        if (Integer.valueOf(HttpStatus.OK.value()).equals(status)) {
            VolumeGroup result = (VolumeGroup) execution.getVariable("CVGN_queryVolumeGroupResponse");
            inventoryName = result.getVolumeGroupName();
        }
        execution.setVariable("CVGN_volumeGroupNameMatches", false);
        if (isNotEmpty(inventoryName) && inventoryName.equals(execution.getVariable("CVGN_volumeGroupName"))) {
            execution.setVariable("CVGN_volumeGroupNameMatches", true);
        }
    }

    public void handleAAIQueryFailure(DelegateExecution execution) {
        logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                "Error occurred attempting to query AAI, Response Code "
                        + execution.getVariable("CVGN_queryVolumeGroupResponseCode"),
                "BPMN", ErrorCode.UnknownError.getValue(),
                "ErrorResponse is:\n" + execution.getVariable("CVGN_queryVolumeGroupResponse"));
    }

    public void handleVolumeGroupNameNoMatch(DelegateExecution execution) {
        String message = "Error occurred - volume group id " + execution.getVariable("CVGN_volumeGroupId")
                + " is not associated with " + execution.getVariable("CVGN_volumeGroupName");
        logger.error(LoggingAnchor.FOUR, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), message, "BPMN",
                ErrorCode.UnknownError.getValue());
        exceptionUtil.buildAndThrowWorkflowException(execution, 1002, message);
    }

    public void reportSuccess(DelegateExecution execution) {
        execution.setVariable("WorkflowResponse", "");
    }


    public static final class HandleQueryFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ConfirmVolumeGroupNameFactory().create().handleAAIQueryFailure(execution);
        }
    }

    public static final class QueryVolumeGroup implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ConfirmVolumeGroupNameFactory().create().queryAAIForVolumeGroupId(execution);
        }
    }

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ConfirmVolumeGroupNameFactory().create().preProcessRequest(execution);
        }
    }

    public static final class CheckResult implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ConfirmVolumeGroupNameFactory().create().checkAAIQueryResult(execution);
        }
    }

    public static final class HandleNameMismatch implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ConfirmVolumeGroupNameFactory().create().handleVolumeGroupNameNoMatch(execution);
        }
    }
}
