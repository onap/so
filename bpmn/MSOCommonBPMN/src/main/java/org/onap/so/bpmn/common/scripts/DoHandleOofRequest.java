/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020 Wipro Limited. All rights reserved.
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

package org.onap.so.bpmn.common.scripts;

import static org.onap.so.bpmn.common.scripts.GenericUtils.isBlank;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.core.Response;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Objects;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.onap.so.client.oof.adapter.beans.payload.OofRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoHandleOofRequest extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoHandleOofRequest.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String REQUEST_PAYLOAD = "oofRequestPayload";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("In Preprocess Oof Request Handler");
        String apiPath = requireInput(execution, "apiPath", "API PATH");
        requireInput(execution, "correlator", "correlator");
        requireInput(execution, "messageType", "messageType");

        // The BPMN passes the original timeout input through. Applying the fallback is tracked by SO-4457.
        if (isBlank(Objects.toString(execution.getVariable("timeout"), null))
                && isBlank(UrnPropertiesReader.getVariable("mso.adapters.oof.timeout", execution))) {
            logger.debug("Setting OOF timeout to default : PT30M");
        }

        OofRequest request = new OofRequest();
        request.setApiPath(apiPath);
        request.setRequestDetails(execution.getVariable("oofRequest"));
        try {
            execution.setVariable(REQUEST_PAYLOAD, MAPPER.writeValueAsString(request));
        } catch (JsonProcessingException ex) {
            ExceptionUtils.rethrow(ex);
        }
    }

    private String requireInput(DelegateExecution execution, String name, String description) {
        String value = Objects.toString(execution.getVariable(name), null);
        if (isBlank(value)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                    "Cannot process OOF adapter call : " + description + " is null");
        }
        return value;
    }

    public void callOofAdapter(DelegateExecution execution) throws MalformedURLException {
        logger.debug("Start callOofAdapter");
        String endpoint = UrnPropertiesReader.getVariable("mso.adapters.oof.endpoint", execution);
        URL requestUrl = new URL(endpoint);
        String request = Objects.toString(execution.getVariable(REQUEST_PAYLOAD), null);
        logger.debug("oofRequest : {}", request);

        HttpClient httpClient = new HttpClientFactory().newJsonClient(requestUrl, ONAPComponents.EXTERNAL);
        Response response = httpClient.post(request);
        int status = response.getStatus();
        logger.debug("OOF sync response code is: {}", status);
        if (status < 200 || status >= 300) {
            exceptionUtil.buildAndThrowWorkflowException(execution, status, "Received a Bad Sync Response from OOF.");
        }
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

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoHandleOofRequest().preProcessRequest(execution);
        }
    }

    public static final class CallOofAdapter implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new DoHandleOofRequest().callOofAdapter(execution);
        }
    }

    public static final class HandleUnexpectedError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().processJavaException(execution);
        }
    }
}
