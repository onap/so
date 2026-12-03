/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020 Wipro Limited.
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

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONObject;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class QueryJobStatus extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(QueryJobStatus.class);
    private static final ObjectReader JSON_OBJECT =
            new ObjectMapper().readerFor(new TypeReference<HashMap<String, Object>>() {})
                    .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private static final long DEFAULT_TIMEOUT_MILLIS = TimeUnit.MINUTES.toMillis(10);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    // Keep the bean property exposed to existing Groovy definitions.
    private JsonUtils jsonUtil = new JsonUtils();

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

    public void preProcessRequest(DelegateExecution execution) {
        try {
            logger.debug("QueryJobStatus request ID: {}", execution.getVariable("msoRequestId"));
            String responseId = Objects.toString(execution.getVariable("responseId"));
            String jobId = Objects.toString(execution.getVariable("jobId"));
            Map<String, Object> esrInfo =
                    JSON_OBJECT.readValue(((CharSequence) execution.getVariable("esrInfo")).toString());
            Map<String, Object> serviceInfo =
                    JSON_OBJECT.readValue(((CharSequence) execution.getVariable("serviceInfo")).toString());

            execution.setVariable("esrInfo", esrInfo);
            execution.setVariable("serviceInfo", serviceInfo);

            String nssmfEndpoint = UrnPropertiesReader.getVariable("mso.adapters.nssmf.endpoint", execution);
            execution.setVariable("NSSMF_AdapterEndpoint", nssmfEndpoint + "/api/rest/provMns/v1/NSS/jobs/" + jobId);
            String payload = new JSONObject().put("responseId", responseId).put("esrInfo", jsonObjectOrNull(esrInfo))
                    .put("serviceInfo", jsonObjectOrNull(serviceInfo)).toString();
            execution.setVariable("NSSMF_AdapterRequest", payload.replaceAll("\\s+", ""));
            execution.setVariable("startTime", System.currentTimeMillis());
        } catch (Exception ex) {
            String message = "Exception in QueryJobStatus.preProcessRequest " + ex.getMessage();
            logger.error(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
    }

    public void checkJobStatus(DelegateExecution execution) {
        logger.debug("NSSMF_ResponseCode: {}", execution.getVariable("NSSMF_ResponseCode"));
        String response = Objects.toString(execution.getVariable("NSSMF_Response"), null);
        String status = JsonUtils.getJsonValue(response, "responseDescriptor.status");
        Long startTime = asLong(execution.getVariable("startTime"));
        Long timeout = asLong(execution.getVariable("timeout"));
        long timeoutMillis = timeout == null ? DEFAULT_TIMEOUT_MILLIS : timeout * 60_000;

        if (response == null) {
            execution.setVariable("JobStatusCompleted", "TRUE");
            // Keep the legacy error payload for callers of old process versions.
            String descriptor = failedDescriptor("Exception while querying job status").toString();
            execution.setVariable("NSSMF_Response",
                    ("{\"responseDescriptor\":\"" + descriptor + "\"}").replaceAll("\\s+", ""));
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Received a Bad Response from NSSMF.");
        } else if (status.equalsIgnoreCase("processing") && System.currentTimeMillis() - startTime > timeoutMillis) {
            execution.setVariable("JobStatusCompleted", "TRUE");
            execution.setVariable("NSSMF_Response",
                    new JSONObject().put("responseDescriptor", failedDescriptor("timeout")).toString());
        } else {
            boolean completed = status.equalsIgnoreCase("finished") || status.equalsIgnoreCase("failed");
            execution.setVariable("JobStatusCompleted", completed ? "TRUE" : "FALSE");
        }
    }

    public void updateJobStatusDetails(DelegateExecution execution) {
        String response = Objects.toString(execution.getVariable("NSSMF_Response"), null);
        execution.setVariable("responseDescriptor", JsonUtils.getJsonValue(response, "responseDescriptor"));
    }

    private static Object jsonObjectOrNull(Map<String, Object> input) {
        return input == null ? JSONObject.NULL : new JSONObject(input);
    }

    private static Long asLong(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof Number ? ((Number) value).longValue() : Long.valueOf(value.toString().trim());
    }

    private static JSONObject failedDescriptor(String description) {
        return new JSONObject().put("status", "failed").put("statusDescription", description);
    }

    public static class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new QueryJobStatus().preProcessRequest(execution);
        }
    }

    public static class CheckJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new QueryJobStatus().checkJobStatus(execution);
        }
    }

    public static class UpdateJobStatusDetails implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new QueryJobStatus().updateJobStatusDetails(execution);
        }
    }
}
