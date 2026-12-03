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

import static org.apache.commons.lang3.StringUtils.isBlank;
import com.fasterxml.jackson.core.JsonProcessingException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

public class CreateGenericALaCarteServiceInstance extends GenericALaCarteService {
    private static final String PROCESS = "CreateGenericALaCarteServiceInstance";
    private static final Logger logger = LoggerFactory.getLogger(CreateGenericALaCarteServiceInstance.class);
    private static final String CUSTOMER_LOCATION = "Customer_Location";
    private static final String HOMING_SOLUTION = "Homing_Solution";

    public CreateGenericALaCarteServiceInstance() {
        super(PROCESS, "CRESI_", "CREATE", "created", PROCESS);
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", getPrefix());
        try {
            String request = stringVariable(execution, "bpmnRequest");
            execution.setVariable("msoRequestId", stringVariable(execution, "mso-request-id"));
            String instanceId = stringVariable(execution, "serviceInstanceId");
            if (isBlank(instanceId)) {
                instanceId = UUID.randomUUID().toString();
            }
            execution.setVariable("serviceInstanceId", UriUtils.encode(instanceId, StandardCharsets.UTF_8));

            String subscriber = JsonUtils.getJsonValue(request, "requestDetails.subscriberInfo.globalSubscriberId");
            require(execution, subscriber, "Input globalSubscriberId' is null");
            execution.setVariable("globalSubscriberId", subscriber);
            execution.setVariable("source", JsonUtils.getJsonValue(request, "requestDetails.requestInfo.source"));
            execution.setVariable("serviceInstanceName",
                    JsonUtils.getJsonValue(request, "requestDetails.requestInfo.instanceName"));
            execution.setVariable("disableRollback",
                    JsonUtils.getJsonValue(request, "requestDetails.requestInfo.suppressRollback"));
            String productFamily = JsonUtils.getJsonValue(request, "requestDetails.requestInfo.productFamilyId");
            if (!isBlank(productFamily)) {
                execution.setVariable("productFamilyId", productFamily);
            }
            String modelInfo = JsonUtils.getJsonValue(request, "requestDetails.modelInfo");
            require(execution, modelInfo, "Input serviceModelInfo is null");
            execution.setVariable("serviceModelInfo", modelInfo);
            String subscription =
                    JsonUtils.getJsonValue(request, "requestDetails.requestParameters.subscriptionServiceType");
            require(execution, subscription, "Input subscriptionServiceType is null");
            execution.setVariable("subscriptionServiceType", subscription);
            applyUserParameters(execution, request);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in preProcessRequest " + ex.getMessage());
        }
    }

    private void require(DelegateExecution execution, String value, String message) {
        if (isBlank(value)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, message);
        }
    }

    private void applyUserParameters(DelegateExecution execution, String request) throws JsonProcessingException {
        Map<String, Object> input = new LinkedHashMap<>();
        for (Object entry : userParameters(request)) {
            Map<?, ?> parameter = (Map<?, ?>) entry;
            String name = (String) parameter.get("name");
            Object value = parameter.get("value");
            if (CUSTOMER_LOCATION.equals(name)) {
                Map<String, Object> location = new LinkedHashMap<>();
                if (value != null) {
                    ((Map<?, ?>) value).forEach((key, item) -> location.put((String) key, item));
                }
                execution.setVariable("customerLocation", location);
                input.putAll(location);
            } else {
                input.put(name, value);
                if (HOMING_SOLUTION.equals(name)) {
                    execution.setVariable("homingService", value);
                    execution.setVariable("callHoming", true);
                }
                if ("Orchestrator".equalsIgnoreCase(name)) {
                    execution.setVariable("orchestrator", value);
                    input.put("orchestrator", value);
                }
            }
        }
        if (!input.isEmpty()) {
            execution.setVariable("serviceInputParams", input);
        }
    }

    public void sendSyncResponse(DelegateExecution execution) {
        try {
            sendAcceptedResponse(execution);
            execution.setVariable("sentSyncResponse", true);
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exceptuion in sendSyncResponse:" + ex.getMessage());
        }
    }

    public void prepareDecomposeService(DelegateExecution execution) {
        try {
            String request = stringVariable(execution, "bpmnRequest");
            execution.setVariable("serviceModelInfo", JsonUtils.getJsonValue(request, "requestDetails.modelInfo"));
        } catch (Exception ex) {
            unexpectedError(execution, "prepareDecomposeService", ex);
        }
    }

    public void processDecomposition(DelegateExecution execution) {
        try {
            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            List<VnfResource> vnfs = decomposition.getVnfResources();
            decomposition.setVnfResources(vnfs);
            execution.setVariable("vnfList", vnfs);
            execution.setVariable("vnfListString", String.valueOf(vnfs));
            execution.setVariable(getPrefix() + "VNFsCount", vnfs == null ? 0 : vnfs.size());
            String model = "";
            if (vnfs != null && !vnfs.isEmpty()) {
                model = JsonUtils.getJsonValue(String.valueOf(vnfs.get(0).getModelInfo()), "modelInfo");
            }
            execution.setVariable("vnfModelInfo", model);
            execution.setVariable("vnfModelInfoString", model);
        } catch (Exception ex) {
            sendSyncError(execution);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Bpmn error encountered in " + PROCESS + " flow. processDecomposition() - " + ex.getMessage());
        }
    }

    public void prepareCreateServiceInstance(DelegateExecution execution) {
        try {
            String request = stringVariable(execution, "bpmnRequest");
            applyUserParameters(execution, request);
            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            String name = JsonUtils.getJsonValue(request, "requestDetails.requestInfo.instanceName");
            decomposition.getServiceInstance().setInstanceId(stringVariable(execution, "serviceInstanceId"));
            decomposition.getServiceInstance().setInstanceName(name);
            execution.setVariable("serviceInstanceName", name);
            execution.setVariable("serviceDecomposition", decomposition);
            execution.setVariable("serviceDecompositionString", decomposition.toJsonString());
        } catch (Exception ex) {
            unexpectedError(execution, "prepareCreateServiceInstance", ex);
        }
    }

    private void unexpectedError(DelegateExecution execution, String method, Exception ex) {
        String message = "Bpmn error encountered in " + PROCESS + " flow. Unexpected Error from method " + method
                + "() - " + ex.getMessage();
        logger.debug(message, ex);
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateGenericALaCarteServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class PrepareCompletionRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateGenericALaCarteServiceInstance().prepareCompletionRequest(execution);
        }
    }

    public static final class PrepareFalloutRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateGenericALaCarteServiceInstance().prepareFalloutRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateGenericALaCarteServiceInstance().sendSyncResponse(execution);
        }
    }

    public static final class PrepareDecomposeService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateGenericALaCarteServiceInstance().prepareDecomposeService(execution);
        }
    }

    public static final class PrepareCreateServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateGenericALaCarteServiceInstance().prepareCreateServiceInstance(execution);
        }
    }

    public static final class ProcessDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateGenericALaCarteServiceInstance().processDecomposition(execution);
        }
    }
}
