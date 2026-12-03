/*-
 * ============LICENSE_START=======================================================
 * OPENECOMP - SO
 * ================================================================================
 * Copyright (C) 2018 Huawei Technologies Co., Ltd. All rights reserved.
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
import jakarta.ws.rs.core.Response;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.json.JSONObject;
import org.onap.so.bpmn.common.recipe.ResourceInput;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.ExternalAPIUtil;
import org.onap.so.bpmn.common.scripts.ExternalAPIUtilFactory;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Common progress and order handling for third-party ONAP service workflows. */
abstract class ThirdPartyOnapServiceInstance extends AbstractServiceTaskProcessor {
    private final Logger logger = LoggerFactory.getLogger(getClass());

    protected String prefix = "CRE3rdONAPESI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    private final String operation;

    ThirdPartyOnapServiceInstance(String operation) {
        this.operation = operation;
    }

    protected ResourceInput resourceInput(DelegateExecution execution) {
        return (ResourceInput) execution.getVariable(prefix + "ResourceInput");
    }

    public void prepareUpdateProgress(DelegateExecution execution) {
        ResourceInput input = resourceInput(execution);
        String operationType = input.getOperationType();
        String customizationId = input.getResourceModelInfo().getModelCustomizationUuid();
        String instanceId = input.getServiceInstanceId();
        String operationId = input.getOperationId();
        String progress = variable(execution, "progress");
        String status = variable(execution, "status");
        String description = variable(execution, "statusDescription");

        String body = ("\n"
                + "                <soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                + "                        <soapenv:Header/>\n" + "                <soapenv:Body>\n"
                + "                    <ns:updateResourceOperationStatus>\n"
                + "                               <operType>%s</operType>\n"
                + "                               <operationId>%s</operationId>\n"
                + "                               <progress>%s</progress>\n"
                + "                               <resourceTemplateUUID>%s</resourceTemplateUUID>\n"
                + "                               <serviceId>%s</serviceId>\n"
                + "                               <status>%s</status>\n"
                + "                               <statusDescription>%s</statusDescription>\n"
                + "                    </ns:updateResourceOperationStatus>\n" + "                </soapenv:Body>\n"
                + "                </soapenv:Envelope>").formatted(operationType, operationId, progress,
                        customizationId, instanceId, status, description);
        execution.setVariable("CVFMI_dbAdapterEndpoint",
                UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution));
        execution.setVariable("CVFMI_updateResOperStatusRequest", body);
    }

    protected Map<String, String> orderValues(DelegateExecution execution, String action) {
        Map<String, String> values = new HashMap<>();
        values.put("externalId", quoted(variable(execution, "resourceName")));
        values.put("category", quoted("E2E Service"));
        values.put("description", quoted("Service Order from SPPartner"));
        values.put("requestedStartDate", quoted(utils.generateCurrentTimeInUtc()));
        values.put("requestedCompletionDate", quoted(utils.generateCurrentTimeInUtc()));
        values.put("priority", quoted("1"));
        values.put("subscriberId", quoted(variable(execution, "globalSubscriberId")));
        values.put("customerRole", quoted("ONAPcustomer"));
        values.put("subscriberName", quoted(variable(execution, "serviceType")));
        values.put("referredType", quoted("Consumer"));
        values.put("orderItemId", quoted("1"));
        values.put("action", quoted(action));
        values.put("serviceState", quoted("active"));
        return values;
    }

    protected void postServiceOrder(DelegateExecution execution) {
        try {
            String path = variable(execution, "ExternalAPIURL");
            String payload = variable(execution, prefix + "Payload");
            ExternalAPIUtil external = new ExternalAPIUtilFactory().create();
            execution.setVariable("ServiceOrderId", "");

            Response response = external.executeExternalAPIPostCall(execution, path, payload);
            int status = response.getStatus();
            execution.setVariable(prefix + "PostServiceOrderResponseCode", status);
            String responseBody = response.readEntity(String.class);
            JSONObject order = new JSONObject(responseBody);
            execution.setVariable(prefix + "PostServiceOrderResponse", responseBody);

            if (successful(status)) {
                String orderId = jsonText(order, "id");
                execution.setVariable(prefix + "SuccessIndicator", true);
                execution.setVariable("ServiceOrderId", orderId);
            } else {
                logger.error("Post ServiceOrder Received a Bad Response Code. Response Code is: {}", status);
            }
        } catch (Exception ex) {
            logger.error("Could not post {} service order", operation, ex);
        }
    }

    public void getE2ESIProgressin3rdONAP(DelegateExecution execution) {
        try {
            String path = variable(execution, "ExternalAPIURL") + "/" + execution.getVariable("ServiceOrderId");
            Response response = new ExternalAPIUtilFactory().create().executeExternalAPIGetCall(execution, path);

            int status = response.getStatus();
            execution.setVariable(prefix + "GetServiceOrderResponseCode", status);
            String responseBody = response.readEntity(String.class);
            JSONObject order = new JSONObject(responseBody);
            execution.setVariable(prefix + "GetServiceOrderResponse", responseBody);

            if (!successful(status)) {
                setProgress(execution, 100, "error", "Get " + operation + " ServiceOrder Received a bad response");
                return;
            }
            if ("REJECTED".equalsIgnoreCase(jsonText(order, "state"))) {
                setProgress(execution, 100, "error", operation + " Service Order Status is REJECTED");
                return;
            }

            JSONObject item = order.getJSONArray("orderItem").getJSONObject(0);
            String partnerServiceId = jsonText(item.getJSONObject("service"), "id");
            if (partnerServiceId == null || "null".equals(partnerServiceId)) {
                setProgress(execution, 100, "error", operation + " Service Order Status get null sppartnerServiceId");
                return;
            }
            execution.setVariable(prefix + "SppartnerServiceId", partnerServiceId);

            String state = jsonText(item, "state");
            execution.setVariable(prefix + "SuccessIndicator", true);
            execution.setVariable("ServiceOrderState", state);
            updateOrderProgress(execution, state);
        } catch (Exception ex) {
            setProgress(execution, 100, "error", "Get " + operation + " ServiceOrder Exception");
            logger.error("Could not read {} service order progress", operation, ex);
        }
    }

    private void updateOrderProgress(DelegateExecution execution, String state) {
        String description = operation + " Service Order Status is ";
        if ("ACKNOWLEDGED".equalsIgnoreCase(state)) {
            setProgress(execution, 15, "processing", description + state);
        } else if ("INPROGRESS".equalsIgnoreCase(state)) {
            setProgress(execution, 40, "processing", description + state);
        } else if ("COMPLETED".equalsIgnoreCase(state)) {
            setProgress(execution, 100, "finished", description + state);
        } else if ("FAILED".equalsIgnoreCase(state)) {
            setProgress(execution, 100, "error", description + state);
        } else {
            setProgress(execution, 100, "error", description + "unknown");
        }
    }

    public void timeDelay(DelegateExecution execution) {
        try {
            Thread.sleep(5000);
        } catch (InterruptedException ex) {
            logger.error("Time Delay exception", ex);
        }
    }

    public void postProcess(DelegateExecution execution) {
        logger.info("Response from AAI for put sppartner, response code: {} response object: {}",
                execution.getVariable(prefix + "PutSppartnerResponseCode"),
                execution.getVariable(prefix + "PutSppartnerResponse"));
    }

    public void sendSyncResponse(DelegateExecution execution) {
        try {
            sendWorkflowResponse(execution, 202, "{\"operationStatus\":\"finished\"}");
            execution.setVariable("sentSyncResponse", true);
        } catch (Exception ex) {
            logger.debug("Exception in sendSyncResponse", ex);
        }
    }

    protected void setInput(DelegateExecution execution, String key, String value, String label) {
        if (isBlank(value)) {
            logger.error("Input {} is null", label);
        }
        execution.setVariable(key, value);
    }

    protected static void setProgress(DelegateExecution execution, Object progress, String status, String description) {
        execution.setVariable("progress", progress);
        execution.setVariable("status", status);
        execution.setVariable("statusDescription", description);
    }

    protected static boolean successful(int status) {
        return status == 200 || status == 201 || status == 202;
    }

    protected static String variable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    protected static String jsonText(JSONObject object, String name) {
        return Objects.toString(object.get(name), null);
    }

    protected static String quoted(String value) {
        return "\"" + value + "\"";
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

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }
}
