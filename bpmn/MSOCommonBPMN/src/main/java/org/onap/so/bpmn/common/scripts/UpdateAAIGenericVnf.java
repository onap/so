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

import java.util.Objects;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class UpdateAAIGenericVnf extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(UpdateAAIGenericVnf.class);
    private static final String PREFIX = "UAAIGenVnf_";
    private static final String REQUEST = "UpdateAAIGenericVnfRequest";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public void initProcessVariables(DelegateExecution execution) {
        execution.setVariable("prefix", PREFIX);
        execution.setVariable(PREFIX + "vnfId", null);
        execution.setVariable(PREFIX + "personaModelId", null);
        execution.setVariable(PREFIX + "personaModelVersion", null);
        execution.setVariable(PREFIX + "ipv4OamAddress", null);
        execution.setVariable(PREFIX + "managementV6Address", null);
        execution.setVariable(PREFIX + "orchestrationStatus", null);
        execution.setVariable(PREFIX + "getGenericVnfResponseCode", null);
        execution.setVariable(PREFIX + "getGenericVnfResponse", "");
        execution.setVariable(PREFIX + "updateGenericVnfResponseCode", null);
        execution.setVariable(PREFIX + "updateGenericVnfResponse", "");
    }

    public void preProcessRequest(DelegateExecution execution) {
        try {
            String request = Objects.toString(execution.getVariable(REQUEST), null);
            logger.debug("UpdateAAIGenericVnf Request XML: {}", request);
            initProcessVariables(execution);
            execution.setVariable(PREFIX + "vnfId", getRequiredNodeText(execution, request, "vnf-id"));
            setOptionalField(execution, request, "persona-model-id", "personaModelId");
            setOptionalField(execution, request, "persona-model-version", "personaModelVersion");
            setOptionalField(execution, request, "ipv4-oam-address", "ipv4OamAddress");
            setOptionalField(execution, request, "management-v6-address", "managementV6Address");
            setOptionalField(execution, request, "orchestration-status", "orchestrationStatus");
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            fail(execution, "preProcessRequest", error);
        }
    }

    private void setOptionalField(DelegateExecution execution, String request, String element, String variable) {
        String value = getNodeTextForce(request, element);
        if (!value.isEmpty()) {
            execution.setVariable(PREFIX + variable, value);
        }
    }

    public void getGenericVnf(DelegateExecution execution) {
        try {
            String vnfId = Objects.toString(execution.getVariable(PREFIX + "vnfId"), null);
            AAIResourceUri uri = vnfUri(vnfId);
            uri.depth(Depth.ONE);
            try {
                Optional<GenericVnf> genericVnf = getAAIClient().get(GenericVnf.class, uri);
                if (genericVnf.isPresent()) {
                    execution.setVariable(PREFIX + "getGenericVnfResponseCode", 200);
                    execution.setVariable(PREFIX + "getGenericVnfResponse", genericVnf.get());
                } else {
                    execution.setVariable(PREFIX + "getGenericVnfResponseCode", 404);
                    execution.setVariable(PREFIX + "getGenericVnfResponse",
                            "Generic VNF not found for VNF ID: " + vnfId);
                }
            } catch (Exception error) {
                logger.error("AAI GET failed", error);
                execution.setVariable(PREFIX + "getGenericVnfResponseCode", 500);
                execution.setVariable(PREFIX + "getGenericVnfResponse", "AAI GET Failed:" + error.getMessage());
            }
        } catch (Exception error) {
            fail(execution, "getGenericVnf", error);
        }
    }

    public void updateGenericVnf(DelegateExecution execution) {
        try {
            String vnfId = Objects.toString(execution.getVariable(PREFIX + "vnfId"), null);
            GenericVnf current = (GenericVnf) execution.getVariable(PREFIX + "getGenericVnfResponse");
            String request = Objects.toString(execution.getVariable(REQUEST), null);
            logger.debug("UpdateGenericVnf Request: {}", request);

            GenericVnf payload = new GenericVnf();
            payload.setVnfId(vnfId);
            payload.setPersonaModelVersion(modelVersion(execution, current, vnfId, request));
            payload.setIpv4OamAddress(requestedChange(execution, request, "ipv4OamAddress", "ipv4-oam-address"));
            payload.setManagementV6Address(
                    requestedChange(execution, request, "managementV6Address", "management-v6-address"));
            payload.setOrchestrationStatus(
                    requestedChange(execution, request, "orchestrationStatus", "orchestration-status"));

            AAIResourceUri uri = vnfUri(vnfId);
            try {
                getAAIClient().update(uri, payload);
                execution.setVariable(PREFIX + "updateGenericVnfResponseCode", 200);
                execution.setVariable(PREFIX + "updateGenericVnfResponse", "Success");
            } catch (Exception error) {
                logger.debug("Exception occurred while executing AAI PATCH: {}", error.getMessage(), error);
                execution.setVariable(PREFIX + "updateGenericVnfResponseCode", 500);
                execution.setVariable(PREFIX + "updateGenericVnfResponse", "AAI PATCH Failed:" + error.getMessage());
            }
        } catch (Exception error) {
            fail(execution, "updateGenericVnf", error);
        }
    }

    private String modelVersion(DelegateExecution execution, GenericVnf current, String vnfId, String request) {
        String modelId = Objects.toString(execution.getVariable(PREFIX + "personaModelId"), null);
        if (modelId == null && execution.getVariable(PREFIX + "personaModelVersion") == null) {
            return null;
        }
        if (!Objects.equals(modelId, current.getModelInvariantId())) {
            String message = "Can't update Generic VNF " + vnfId
                    + " since there is 'persona-model-id' mismatch between the current and new values";
            logger.error(LoggingAnchor.FOUR, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), message, "BPMN",
                    ErrorCode.UnknownError.getValue());
            throw new IllegalStateException(message);
        }
        return updateGenericVnfNode(request, "model-version-id");
    }

    private String requestedChange(DelegateExecution execution, String request, String variable, String element) {
        return execution.getVariable(PREFIX + variable) == null ? null : updateGenericVnfNode(request, element);
    }

    public String updateGenericVnfNode(String request, String element) {
        if (!Boolean.TRUE.equals(utils.nodeExists(request, element))) {
            return null;
        }
        String value = (String) utils.getNodeText(request, element);
        return "DELETE".equals(value) ? "" : value;
    }

    public void handleAAIQueryFailure(DelegateExecution execution) {
        logger.error("Error occurred attempting to query AAI, Response Code {}",
                execution.getVariable(PREFIX + "getGenericVnfResponseCode"));
        recordFailure(execution, "getGenericVnfResponse");
    }

    public void handleUpdateGenericVnfFailure(DelegateExecution execution) {
        logger.error("Error occurred attempting to update Generic VNF in AAI, Response Code {}",
                execution.getVariable(PREFIX + "updateGenericVnfResponseCode"));
        recordFailure(execution, "updateGenericVnfResponse");
    }

    private void recordFailure(DelegateExecution execution, String responseVariable) {
        String message = Objects.toString(execution.getVariable(PREFIX + responseVariable), null);
        execution.setVariable("WorkflowException", new WorkflowException(getProcessKey(execution), 5000, message));
    }

    private void fail(DelegateExecution execution, String method, Exception error) {
        logger.error("Error in {}", method, error);
        exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                "Error in " + method + "(): " + error.getMessage());
    }

    private static AAIResourceUri vnfUri(String vnfId) {
        return AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId));
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public static final class QueryInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateAAIGenericVnf().getGenericVnf(execution);
        }
    }

    public static final class HandleUpdateFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateAAIGenericVnf().handleUpdateGenericVnfFailure(execution);
        }
    }

    public static final class UpdateInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateAAIGenericVnf().updateGenericVnf(execution);
        }
    }

    public static final class HandleQueryFailure implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateAAIGenericVnf().handleAAIQueryFailure(execution);
        }
    }

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateAAIGenericVnf().preProcessRequest(execution);
        }
    }
}
