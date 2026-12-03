/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * Copyright (C) 2017 Huawei Technologies Co., Ltd. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
 * ================================================================================
 * Licensed under the Apache License, Version 2.0 (the "License")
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
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

public class CreateCustomE2EServiceInstance extends CustomE2EService {
    private static final Logger logger = LoggerFactory.getLogger(CreateCustomE2EServiceInstance.class);
    private static final ObjectReader REQUEST_READER=new ObjectMapper().readerFor(new TypeReference<Map<String,Object>>(){}).with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private static final String COMPLETION_DETAILS = """
            <status-message>
    Service Instance
    was created successfully.</status-message><serviceInstanceId>%s</serviceInstanceId><mso-bpel-name>CreateGenericALaCarteServiceInstance</mso-bpel-name>""";

    public CreateCustomE2EServiceInstance() {
        super("CRESI_", "CREATE", "CreateGenericALaCarteServiceInstance", "UUI");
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
            storeCommonRequestDetails(execution, request);
            execution.setVariable("serviceModelInfo",
                    requiredValue(execution, request, "requestDetails.modelInfo", "Input serviceModelInfo is null"));
            execution.setVariable("subscriptionServiceType",
                    requiredValue(execution, request, "requestDetails.requestParameters.subscriptionServiceType",
                            "Input subscriptionServiceType is null"));
            Map<String, Object> input = readUserParameters(request);
            execution.setVariable("serviceInputParams", input);
            execution.setVariable("uuiRequest", input.get("UUIRequest"));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in preProcessRequest " + ex.getMessage());
        }
    }

    private Map<String, Object> readUserParameters(String request) throws JsonProcessingException {
        Map<String, Object> data = REQUEST_READER.readValue(request);
        Map<?, ?> details = (Map<?, ?>) data.get("requestDetails");
        Map<?, ?> parameters = details == null ? null : (Map<?, ?>) details.get("requestParameters");
        List<?> userParameters = parameters == null ? null : (List<?>) parameters.get("userParams");
        Map<String, Object> input = new LinkedHashMap<>();
        if (userParameters != null) {
            for (Object entry : userParameters) {
                if (entry != null) {
                    ((Map<?, ?>) entry).forEach((key, value) -> input.put((String) key, value));
                }
            }
        }
        return input;
    }

    public void sendSyncResponse(DelegateExecution execution) {
        try {
            String operationId = stringVariable(execution, "operationId");
            String serviceId = stringVariable(execution, "serviceInstanceId");
            String response =
                    "{\"service\":{\"serviceId\":\"%s\",\"operationId\":\"%s\"}}".formatted(serviceId, operationId);
            sendWorkflowResponse(execution, 202, response);
            execution.setVariable("sentSyncResponse", true);
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exceptuion in sendSyncResponse:" + ex.getMessage());
        }
    }

    @Override
    protected String completionDetails(DelegateExecution execution) {
        return COMPLETION_DETAILS.formatted(XmlTool.encode(stringVariable(execution, "serviceInstanceId")));
    }

    @Override
    protected String completionVariable() {
        return "completionRequest";
    }

    public void prepareInitServiceOperationStatus(DelegateExecution execution) {
        try {
            String serviceId = UriUtils.encode(stringVariable(execution, "serviceInstanceId"), StandardCharsets.UTF_8);
            String operationId = UUID.randomUUID().toString();
            execution.setVariable("serviceInstanceId", serviceId);
            execution.setVariable("operationId", operationId);
            execution.setVariable("operationType", "CREATE");
            publishOperationStatus(execution, serviceId, operationId, "Prepare service creation",
                    "initServiceOperationStatus");
        } catch (Exception ex) {
            reportStatusPreparationError(execution, ex);
        }
    }

    public void updateAAIOrchStatus(DelegateExecution execution) {
        String serviceId = stringVariable(execution, "serviceInstanceId");
        ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
        try {
            ServiceInstance instance = (ServiceInstance) execution.getVariable("serviceInstanceData");
            List<VnfResource> vnfs = decomposition.getVnfResources();
            boolean allActive = true;
            if (vnfs != null) {
                for (VnfResource resource : vnfs) {
                    logger.debug("VNF {} orchestration status is {}", resource.getModelInfo().getModelName(),
                            resource.getOrchestrationStatus());
                    if (!"Active".equals(resource.getOrchestrationStatus())) {
                        allActive = false;
                    }
                }
            }
            instance.setOrchestrationStatus(allActive ? "Assigned" : "Pending");
            var uri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceId));
            new AAIResourcesClient().update(uri, instance);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            String message = "Exception in org.onap.so.bpmn.common.scripts.CompleteMsoProcess.updateAAIOrchStatus "
                    + ex.getMessage();
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCustomE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class PrepareCompletionRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCustomE2EServiceInstance().prepareCompletionRequest(execution);
        }
    }

    public static final class PrepareFalloutRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCustomE2EServiceInstance().prepareFalloutRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCustomE2EServiceInstance().sendSyncResponse(execution);
        }
    }

    public static final class PrepareInitServiceOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCustomE2EServiceInstance().prepareInitServiceOperationStatus(execution);
        }
    }

    public static final class UpdateAAIOrchStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCustomE2EServiceInstance().updateAAIOrchStatus(execution);
        }
    }
}
