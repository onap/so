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

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.net.URL;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.logging.ref.slf4j.ONAPLogConstants;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ExternalAPIUtil {
    private static final Logger logger = LoggerFactory.getLogger(ExternalAPIUtil.class);
    private static final Pattern PLACEHOLDER = Pattern.compile("<.*>");

    private String prefix = "EXTAPI_";
    private final HttpClientFactory httpClientFactory;
    private final MsoUtils utils;
    private final ExceptionUtil exceptionUtil;

    public static final String PostServiceOrderRequestsTemplate =
            "{\n" + "\t\"externalId\": <externalId>,\n" + "\t\"category\": <category>,\n"
                    + "\t\"description\": <description>,\n" + "\t\"requestedStartDate\": <requestedStartDate>,\n"
                    + "\t\"requestedCompletionDate\": <requestedCompletionDate>,\n" + "\t\"priority\": <priority>,\n"
                    + "\t\"@type\": null,\n" + "\t\"@baseType\": null,\n" + "\t\"@schemaLocation\": null,\n"
                    + "\t\"relatedParty\": [{\n" + "\t\t\"id\": <subscriberId>, \n" + "\t\t\"href\": null, \n"
                    + "\t\t\"role\": <customerRole>, \n" + "\t\t\"name\": <subscriberName>, \n"
                    + "\t\t\"@referredType\": <referredType> \n" + "}], \n" + "\t\"orderItem\": [{\n"
                    + "\t\t\"id\": <orderItemId>,\n" + "\t\t\"action\": <action>,\n" + "\t\t\"service\": {\n"
                    + "\t\t\t\"serviceState\": <serviceState>,\n" + "\t\t\t\"id\": <serviceId>,\n"
                    + "\t\t\t\"name\": <serviceName>,\n" + "\t\t\t\"serviceSpecification\": { \n"
                    + "\t\t\t\t\"id\": <serviceUuId> \n" + "\t\t\t},\n" + "\t\t\t\"serviceCharacteristic\": [ \n"
                    + "<_requestInputs_> \n" + "\t\t\t]  \n" + "\t\t}\n" + "\t}]\n" + "}";

    public static final String RequestInputsTemplate = "{ \n" + "\t\"name\": <inputName>, \n" + "\t\"value\": { \n"
            + "\t\t\"serviceCharacteristicValue\": <inputValue> \n" + "\t} \n" + "}";

    public ExternalAPIUtil(HttpClientFactory httpClientFactory, MsoUtils utils, ExceptionUtil exceptionUtil) {
        this.httpClientFactory = httpClientFactory;
        this.utils = utils;
        this.exceptionUtil = exceptionUtil;
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public String setTemplate(String template, Map<String, String> valueMap) {
        StringBuilder result = new StringBuilder();
        Matcher matcher = PLACEHOLDER.matcher(template);
        while (matcher.find()) {
            String key = template.substring(matcher.start() + 1, matcher.end() - 1);
            matcher.appendReplacement(result, valueMap.getOrDefault(key, "\"TBD\""));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    public Response executeExternalAPIGetCall(DelegateExecution execution, String url) {
        try {
            String requestId = utils.getRequestID();
            HttpClient client = httpClientFactory.newJsonClient(new URL(url), ONAPComponents.EXTERNAL);
            addPartnerHeaders(client, execution);
            client.addAdditionalHeader(ONAPLogConstants.Headers.REQUEST_ID, requestId);
            client.addAdditionalHeader("Accept", MediaType.APPLICATION_JSON);
            return client.get();
        } catch (Exception e) {
            logger.debug("Exception while executing ExternalAPI GET", e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 9999, e.getMessage());
            return null;
        }
    }

    public Response executeExternalAPIPostCall(DelegateExecution execution, String url, String payload) {
        try {
            logger.debug("ExternalAPI POST request ID {}", utils.getRequestID());
            HttpClient client = httpClientFactory.newJsonClient(new URL(url), ONAPComponents.AAI);
            addPartnerHeaders(client, execution);
            return client.post(payload);
        } catch (Exception e) {
            logger.error("Exception while executing ExternalAPI POST", e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 9999, e.getMessage());
            return null;
        }
    }

    private void addPartnerHeaders(HttpClient client, DelegateExecution execution) {
        client.addBasicAuthHeader((String) execution.getVariable("URN_externalapi_auth"),
                (String) execution.getVariable("URN_mso_msoKey"));
        client.addAdditionalHeader("X-FromAppId", "MSO");
        client.addAdditionalHeader("Target", (String) execution.getVariable("SPPartnerUrl"));
    }
}
