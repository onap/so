/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ Copyright (C) 2017 AT&T Intellectual
 * Property. All rights reserved. ================================================================================
 * Modifications Copyright (c) 2019 Samsung Modifications Copyright (C) 2026 Deutsche Telekom AG.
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

package org.onap.so.bpmn.infrastructure.scripts;

import jakarta.ws.rs.NotFoundException;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.VolumeGroups;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.RollbackData;
import org.onap.so.constants.Defaults;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoCreateVfModuleVolumeRollback extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateVfModuleVolumeRollback.class);

    private String prefix = "DCVFMODVOLRBK_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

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

    /**
     * This method is executed during the preProcessRequest task of the
     * <class>DoCreateVfModuleVolumeRollback.bpmn</class> process.
     *
     * @param execution
     */
    public Object InitializeProcessVariables(DelegateExecution execution) {
        /* Initialize all the process variables in this block */

        execution.setVariable(prefix + "volumeGroupName", null);
        execution.setVariable(prefix + "lcpCloudRegionId", null);
        execution.setVariable(prefix + "rollbackVnfARequest", null);
        return null;

    }

    // **************************************************
    // Pre or Prepare Request Section
    // **************************************************
    /**
     * This method is executed during the preProcessRequest task of the
     * <class>DoCreateVfModuleVolumeRollback.bpmn</class> process.
     *
     * @param execution
     */
    public void preProcessRequest(DelegateExecution execution) {

        InitializeProcessVariables(execution);
        RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");

        String volumeGroupName = (String) rollbackData.get("DCVFMODULEVOL", "volumeGroupName");
        execution.setVariable("DCVFMODVOLRBK_volumeGroupName", volumeGroupName);

        String lcpCloudRegionId = (String) rollbackData.get("DCVFMODULEVOL", "aiccloudregion");
        execution.setVariable("DCVFMODVOLRBK_lcpCloudRegionId", lcpCloudRegionId);

        execution.setVariable("DCVFMODVOLRBK_rollbackVnfARequest",
                rollbackData.get("DCVFMODULEVOL", "rollbackVnfARequest"));
        execution.setVariable("DCVFMODVOLRBK_backoutOnFailure", rollbackData.get("DCVFMODULEVOL", "backoutOnFailure"));
        execution.setVariable("DCVFMODVOLRBK_isCreateVnfRollbackNeeded",
                rollbackData.get("DCVFMODULEVOL", "isCreateVnfRollbackNeeded"));
        execution.setVariable("DCVFMODVOLRBK_isAAIRollbackNeeded",
                rollbackData.get("DCVFMODULEVOL", "isAAIRollbackNeeded"));

    }

    /**
     * Query AAI volume group by name
     *
     * @param execution
     * @param cloudRegion
     * @return
     */
    private String callRESTQueryAAIVolGrpName(DelegateExecution execution, String cloudRegion) {

        String volumeGroupName = (String) execution.getVariable("DCVFMODVOLRBK_volumeGroupName");

        String testVolumeGroupName = (String) execution.getVariable("test-volume-group-name");
        if (testVolumeGroupName != null && testVolumeGroupName.length() > 0) {
            volumeGroupName = testVolumeGroupName;
        }

        AAIPluralResourceUri uri = AAIUriFactory
                .createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                        .cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion).volumeGroups())
                .queryParam("volume-group-name", volumeGroupName);
        try {
            Optional<VolumeGroups> volumeGroups = getAAIClient().get(VolumeGroups.class, uri);
            if (volumeGroups.isPresent()) {
                return volumeGroups.get().getVolumeGroup().get(0).getVolumeGroupId();
            } else {
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                        "Volume group " + volumeGroupName + " not found in AAI. Response code: 404");
            }
        } catch (Exception e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, e.getMessage());
        }
        return null;
    }

    public void callRESTDeleteAAIVolumeGroup(DelegateExecution execution, Object isDebugEnabled) {

        String cloudRegion = (String) execution.getVariable("DCVFMODVOLRBK_lcpCloudRegionId");
        String volumeGroupId = callRESTQueryAAIVolGrpName(execution, cloudRegion);

        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                .cloudRegion(Defaults.CLOUD_OWNER.toString(), cloudRegion).volumeGroup(volumeGroupId));
        try {
            getAAIClient().delete(uri);
        } catch (NotFoundException ignored) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Volume group " + volumeGroupId + " not found for delete in AAI Response code: 404");
        } catch (Exception e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, e.getMessage());
        }
    }

    // *******************************
    // Build Error Section
    // *******************************

    public void processJavaException(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);

        try {
            logger.debug("Caught a Java Exception in " + prefix);
            logger.debug("Started processJavaException Method");
            logger.debug("Variables List: " + execution.getVariables());
            execution.setVariable("UnexpectedError", "Caught a Java Lang Exception - " + prefix); // Adding this line
                                                                                                  // temporarily until
                                                                                                  // this flows error
                                                                                                  // handling gets
                                                                                                  // updated
            exceptionUtil.buildWorkflowException(execution, 500, "Caught a Java Lang Exception");

        } catch (Exception e) {
            logger.debug("Caught Exception during processJavaException Method: " + e);
            execution.setVariable("UnexpectedError", "Exception in processJavaException method - " + prefix); // Adding
                                                                                                              // this
                                                                                                              // line
                                                                                                              // temporarily
                                                                                                              // until
                                                                                                              // this
                                                                                                              // flows
                                                                                                              // error
                                                                                                              // handling
                                                                                                              // gets
                                                                                                              // updated
            exceptionUtil.buildWorkflowException(execution, 500, "Exception in processJavaException method" + prefix);
        }
        logger.debug("Completed processJavaException Method in " + prefix);
    }

    private void runTask(DelegateExecution execution, Runnable operation) {
        try {
            operation.run();
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            logger.debug("Unexpected volume workflow error", ex);
            new ExceptionUtil().buildAndThrowWorkflowException(execution, 9999, ex.getMessage());
        }
    }

    public static final class ProcessJavaException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeRollback processor = new DoCreateVfModuleVolumeRollback();
            processor.processJavaException(execution);
        }
    }

    public static final class CallRESTDeleteAAIVolumeGroup implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeRollback processor = new DoCreateVfModuleVolumeRollback();
            processor.runTask(execution, () -> processor.callRESTDeleteAAIVolumeGroup(execution,
                    execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoCreateVfModuleVolumeRollback processor = new DoCreateVfModuleVolumeRollback();
            processor.preProcessRequest(execution);
        }
    }
}
