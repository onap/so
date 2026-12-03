/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2018 Huawei Technologies Co., Ltd. All rights reserved.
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

import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.RollbackData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Restores the original E2E service inventory and resource lists during update rollback. */
public class DoUpdateE2EServiceInstanceRollback extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoUpdateE2EServiceInstanceRollback.class);

    private String prefix = "DUPDSIRB_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", prefix);
        String msg = "";
        logger.trace("preProcessRequest ");
        execution.setVariable("rollbackAAI", false);
        execution.setVariable("rollbackAdded", false);
        execution.setVariable("rollbackDeleted", false);

        Object addResourceList = execution.getVariable("addResourceList");
        Object delResourceList = execution.getVariable("delResourceList");
        execution.setVariable("addResourceList_o", addResourceList);
        execution.setVariable("delResourceList_o", delResourceList);
        // exchange add and delete resource list
        execution.setVariable("addResourceList", delResourceList);
        execution.setVariable("delResourceList", addResourceList);

        try {
            RollbackData rollbackData = (RollbackData) execution.getVariable("rollbackData");
            logger.debug("RollbackData:" + rollbackData);

            if (rollbackData != null) {
                if (rollbackData.hasType("SERVICEINSTANCE")) {

                    var serviceInstanceId = rollbackData.get("SERVICEINSTANCE", "serviceInstanceId");
                    execution.setVariable("serviceInstanceId", serviceInstanceId);

                    var subscriptionServiceType = rollbackData.get("SERVICEINSTANCE", "subscriptionServiceType");
                    execution.setVariable("subscriptionServiceType", subscriptionServiceType);

                    var globalSubscriberId = rollbackData.get("SERVICEINSTANCE", "globalSubscriberId");
                    execution.setVariable("globalSubscriberId", globalSubscriberId);

                    Object rollbackAAI = rollbackData.get("SERVICEINSTANCE", "rollbackAAI");
                    if ("true".equals(rollbackAAI)) {
                        execution.setVariable("rollbackAAI", true);
                    }

                    Object rollbackAdded = rollbackData.get("SERVICEINSTANCE", "rollbackAdded");
                    if ("true".equals(rollbackAdded)) {
                        execution.setVariable("rollbackAdded", true);
                    }

                    Object rollbackDeleted = rollbackData.get("SERVICEINSTANCE", "rollbackDeleted");
                    if ("true".equals(rollbackDeleted)) {
                        execution.setVariable("rollbackDeleted", true);
                    }

                    if (!Boolean.TRUE.equals(execution.getVariable("rollbackAAI"))
                            && !Boolean.TRUE.equals(execution.getVariable("rollbackAdded"))
                            && !Boolean.TRUE.equals(execution.getVariable("rollbackDeleted"))) {
                        execution.setVariable("skipRollback", true);
                    }

                } else {
                    execution.setVariable("skipRollback", true);
                }
            } else {
                execution.setVariable("skipRollback", true);
            }
            if (Objects.requireNonNull(execution.getVariable("disableRollback"), "disableRollback").equals("true")) {
                execution.setVariable("skipRollback", true);
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in Update ServiceInstance Rollback preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit preProcessRequest ");
    }

    public void postProcessRequest(DelegateExecution execution) {
        logger.trace("postProcessRequest ");
        String msg = "";
        try {
            execution.setVariable("rollbackData", null);
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            boolean rollbackAAI = Boolean.TRUE.equals(execution.getVariable("rollbackAAI"));
            boolean rollbackAdded = Boolean.TRUE.equals(execution.getVariable("rollbackAdded"));
            boolean rollbackDeleted = Boolean.TRUE.equals(execution.getVariable("rollbackDeleted"));

            Object addResourceList = execution.getVariable("addResourceList_o");
            Object delResourceList = execution.getVariable("delResourceList_o");
            execution.setVariable("addResourceList", addResourceList);
            execution.setVariable("delResourceList", delResourceList);

            if (rollbackAAI || rollbackAdded || rollbackDeleted) {
                execution.setVariable("rolledBack", true);
            }
            if (rollbackAAI) {
                boolean succInAAI = Boolean.TRUE.equals(execution.getVariable("GENDS_SuccessIndicator"));
                if (!succInAAI) {
                    execution.setVariable("rolledBack", false); // both sdnc and aai must be successful to declare
                                                                // rollback Succesful
                    execution.setVariable("rollbackError", "Error deleting service-instance in AAI for rollback");
                    logger.debug("Error deleting service-instance in AAI for rollback {}", serviceInstanceId);
                }
            }
            logger.trace("Exit postProcessRequest ");

        } catch (BpmnError e) {
            msg = "Exception in Create ServiceInstance Rollback postProcessRequest. " + e.getMessage();
            logger.debug(msg);
        } catch (Exception ex) {
            msg = "Exception in Create ServiceInstance Rollback postProcessRequest. " + ex.getMessage();
            logger.debug(msg);
        }
    }

    public void preProcessForAddResource(DelegateExecution execution) {}

    public void postProcessForAddResource(DelegateExecution execution) {}

    public void preProcessForDeleteResource(DelegateExecution execution) {}

    public void postProcessForDeleteResource(DelegateExecution execution) {}

    public void preProcessAAIPUT(DelegateExecution execution) {
        var method = getClass().getSimpleName() + ".preProcessAAIPUT(execution=" + execution.getId() + ")";
        logger.info("Entered " + method);
        logger.trace("preProcessAAIPUT ");

        // requestDetails.modelInfo.for AAI PUT servieInstanceData
        // requestDetails.requestInfo. for AAI GET/PUT serviceInstanceData
        String serviceInstanceName = Objects.toString(execution.getVariable("serviceInstanceName"), null);
        String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
        // aai serviceType and Role can be setted as fixed value now.
        String aaiServiceType = "E2E Service";
        String aaiServiceRole = "E2E Service";
        String modelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
        String modelUuid = Objects.toString(execution.getVariable("model-version-id-original"), null);

        ServiceInstance si = new ServiceInstance();
        si.setServiceInstanceId(serviceInstanceId);
        si.setServiceInstanceName(serviceInstanceName);
        si.setServiceType(aaiServiceType);
        si.setServiceRole(aaiServiceRole);
        si.setModelInvariantId(modelInvariantUuid);
        si.setModelVersionId(modelUuid);

        execution.setVariable("serviceInstanceData", si);

        logger.info("Exited " + method);
    }

    public void updateServiceInstance(DelegateExecution execution) {
        logger.trace("updateServiceInstance ");
        String msg = "";
        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            ServiceInstance si = (ServiceInstance) execution.getVariable("serviceInstanceData");

            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri =
                    AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));
            client.update(uri, si);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in DoCreateServiceInstance.updateServiceInstance. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit updateServiceInstance ");
    }

    public void processRollbackException(DelegateExecution execution) {
        logger.trace("processRollbackException ");
        try {
            logger.debug("Caught an Exception in DoUpdateE2EServiceInstanceRollback");
            execution.setVariable("rollbackData", null);
            execution.setVariable("rollbackError", "Caught exception in ServiceInstance Update Rollback");
            execution.setVariable("WorkflowException", null);

        } catch (BpmnError b) {
            logger.debug("BPMN Error during processRollbackExceptions Method: ");
        } catch (Exception e) {
            logger.debug("Caught Exception during processRollbackExceptions Method: " + e.getMessage());
        }

        logger.debug(" Exit processRollbackException");
    }

    public void processRollbackJavaException(DelegateExecution execution) {
        logger.trace("processRollbackJavaException ");
        try {
            execution.setVariable("rollbackData", null);
            execution.setVariable("rollbackError", "Caught Java exception in ServiceInstance Update Rollback");
            logger.debug("Caught Exception in processRollbackJavaException");

        } catch (Exception e) {
            logger.debug("Caught Exception in processRollbackJavaException " + e.getMessage());
        }
        logger.trace("Exit processRollbackJavaException ");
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
