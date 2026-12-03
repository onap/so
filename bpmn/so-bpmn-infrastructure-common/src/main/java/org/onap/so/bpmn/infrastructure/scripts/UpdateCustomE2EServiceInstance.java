/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2018 Huawei Technologies Co., Ltd. All rights reserved.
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
import jakarta.ws.rs.NotFoundException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.camunda.bpm.engine.runtime.Execution;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

public class UpdateCustomE2EServiceInstance extends CustomE2EService {
    private static final String PROCESS = "UpdateCustomE2EServiceInstance";
    private static final Logger logger = LoggerFactory.getLogger(UpdateCustomE2EServiceInstance.class);
    private static final String STATUS_ELEMENT = "updateServiceOperationStatus";
    private static final String COMPLETION_DETAILS = """
            <status-message>
    Service Instance
    was updated successfully.</status-message><serviceInstanceId>%s</serviceInstanceId><mso-bpel-name>UpdateCustomE2EServiceInstance</mso-bpel-name>""";

    public UpdateCustomE2EServiceInstance() {
        super("UPDSI_", "UPDATE", PROCESS, "UUI");
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", getPrefix());
        try {
            String request = stringVariable(execution, "bpmnRequest");
            execution.setVariable("msoRequestId", stringVariable(execution, "mso-request-id"));
            if (isBlank(stringVariable(execution, "serviceInstanceId"))) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input serviceInstanceId' is null");
            }
            storeCommonRequestDetails(execution, request);
            String userParams = JsonUtils.getJsonValue(request, "requestDetails.requestParameters.userParams");
            List<String> parameters = getJsonUtil().StringArrayToList((Execution) execution, userParams);
            String uuiRequest = requiredValue(execution, parameters.get(0), "UUIRequest", "Input uuiRequest is null");
            execution.setVariable("uuiRequest", uuiRequest);

            execution.setVariable("serviceType",
                    requiredValue(execution, uuiRequest, "service.serviceType", "Input serviceType is null"));
            String invariant = JsonUtils.getJsonValue(uuiRequest, "service.serviceInvariantUuid");
            execution.setVariable("modelInvariantUuid", invariant);
            execution.setVariable("model-invariant-id-target", invariant);
            String version = JsonUtils.getJsonValue(uuiRequest, "service.serviceUuid");
            execution.setVariable("modelUuid", version);
            execution.setVariable("model-version-id-target", version);
            String modelName = JsonUtils.getJsonValue(uuiRequest, "service.parameters.templateName");
            execution.setVariable("serviceModelName", Objects.toString(modelName, ""));
            String operationId = JsonUtils.getJsonValue(request, "operationId");
            execution.setVariable("operationId", isBlank(operationId) ? UUID.randomUUID().toString() : operationId);
            execution.setVariable("operationType", "update");
            execution.setVariable("hasResourcetoUpdate", false);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in preProcessRequest " + ex.getMessage());
        }
    }

    public void getServiceInstance(DelegateExecution execution) {
        try {
            String instanceId = stringVariable(execution, "serviceInstanceId");
            String subscriber = stringVariable(execution, "globalSubscriberId");
            String serviceType = stringVariable(execution, "serviceType");
            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(subscriber)
                    .serviceSubscription(serviceType).serviceInstance(instanceId));
            AAIResultWrapper wrapper = client.get(uri, NotFoundException.class);
            ServiceInstance instance = wrapper.asBean(ServiceInstance.class).orElseThrow();
            execution.setVariable("serviceInstanceName", instance.getServiceInstanceName());
            execution.setVariable("model-invariant-id-original", instance.getModelInvariantId());
            execution.setVariable("model-version-id-original", instance.getModelVersionId());
            JSONArray relationship =
                    new JSONObject(wrapper.getJson()).getJSONObject("relationship-list").getJSONArray("relationship");
            execution.setVariable("serviceInstanceData-original", instance);
            execution.setVariable("serviceRelationShip", relationship.toString());
        } catch (BpmnError error) {
            throw error;
        } catch (NotFoundException ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 404, "Service-instance does not exist AAI");
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Internal Error in getServiceInstance: " + ex.getMessage());
        }
    }

    public void preCompareModelVersions(DelegateExecution execution) {
        // The existing preparation activity did not publish any process variables.
    }

    public void postCompareModelVersions(DelegateExecution execution) {
        List<?> added = (List<?>) execution.getVariable("addResourceList");
        List<?> deleted = (List<?>) execution.getVariable("delResourceList");
        execution.setVariable("hasResourcetoUpdate",
                (added != null && !added.isEmpty()) || (deleted != null && !deleted.isEmpty()));
    }

    public void prepareInitServiceOperationStatus(DelegateExecution execution) {
        try {
            writeStatus(execution, "Prepare service updating", "processing", "0", "");
        } catch (Exception ex) {
            reportStatusPreparationError(execution, ex);
        }
    }

    public void preUpdateServiceOperationStatus(DelegateExecution execution) {
        try {
            String content = "Prepare service : " + execution.getVariable("operationStatus");
            writeStatus(execution, content, stringVariable(execution, "operationResult"),
                    stringVariable(execution, "progress"), stringVariable(execution, "operationReason"));
        } catch (Exception ex) {
            logger.debug("Could not prepare the service operation status update", ex);
            execution.setVariable("CVFMI_ErrorResponse",
                    "Error Occurred during preUpdateServiceOperationStatus Method:\n" + ex.getMessage());
        }
    }

    private void writeStatus(DelegateExecution execution, String content, String result, String progress, String reason)
            throws Exception {
        String serviceId = UriUtils.encode(stringVariable(execution, "serviceInstanceId"), StandardCharsets.UTF_8);
        String operationId = stringVariable(execution, "operationId");
        String operationType = stringVariable(execution, "operationType");
        execution.setVariable("serviceInstanceId", serviceId);
        execution.setVariable("operationId", operationId);
        execution.setVariable("operationType", operationType);
        publishOperationStatus(execution, serviceId, operationId, operationType, content, result, progress, reason,
                STATUS_ELEMENT);
    }

    public void sendSyncResponse(DelegateExecution execution) {
        try {
            if (Boolean.TRUE.equals(execution.getVariable("hasResourcetoUpdate"))) {
                sendAcceptedResponse(execution);
            } else {
                sendWorkflowResponse(execution, 202,
                        "{\"OperationResult\":\"No Resource to Add or Delete or Service Instance not found in AAI.\"}");
            }
            execution.setVariable("sentSyncResponse", true);
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exceptuion in sendSyncResponse:" + ex.getMessage());
        }
    }

    @Override
    protected int responseErrorCode(WorkflowException error) {
        return error == null ? 7000 : error.getErrorCode();
    }

    @Override
    protected String completionDetails(DelegateExecution execution) {
        return COMPLETION_DETAILS.formatted(XmlTool.encode(stringVariable(execution, "serviceInstanceId")));
    }

    @Override
    protected String completionVariable() {
        return "completionRequest";
    }

    public static final class PrepareErrorOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            prepareFinalStatus(execution, "Error", "Exception happened");
        }
    }

    public static final class PrepareNoChangeOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            prepareFinalStatus(execution, "End", "No resource to add or delete");
        }
    }

    private static void prepareFinalStatus(DelegateExecution execution, String result, String reason) {
        execution.setVariable("progress", "100");
        execution.setVariable("operationStatus", "Finished");
        execution.setVariable("operationResult", result);
        execution.setVariable("operationReason", reason);
        new UpdateCustomE2EServiceInstance().preUpdateServiceOperationStatus(execution);
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateCustomE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class PrepareCompletionRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateCustomE2EServiceInstance().prepareCompletionRequest(execution);
        }
    }

    public static final class PrepareFalloutRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateCustomE2EServiceInstance().prepareFalloutRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateCustomE2EServiceInstance().sendSyncResponse(execution);
        }
    }

    public static final class GetServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateCustomE2EServiceInstance().getServiceInstance(execution);
        }
    }

    public static final class PostCompareModelVersions implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateCustomE2EServiceInstance().postCompareModelVersions(execution);
        }
    }

    public static final class PreCompareModelVersions implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateCustomE2EServiceInstance().preCompareModelVersions(execution);
        }
    }

    public static final class PrepareInitServiceOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new UpdateCustomE2EServiceInstance().prepareInitServiceOperationStatus(execution);
        }
    }
}
