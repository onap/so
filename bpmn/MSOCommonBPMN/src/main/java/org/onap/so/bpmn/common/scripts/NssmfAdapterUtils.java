/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 # Copyright (c) 2019, CMCC Technologies Co., Ltd.
 #
 # Licensed under the Apache License, Version 2.0 (the "License")
 # you may not use this file except in compliance with the License.
 # You may obtain a copy of the License at
 #
 #       http://www.apache.org/licenses/LICENSE-2.0
 #
 # Unless required by applicable law or agreed to in writing, software
 # distributed under the License is distributed on an "AS IS" BASIS,
 # WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 # See the License for the specific language governing permissions and
 # limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.common.scripts;

import jakarta.ws.rs.core.Response;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.beans.nsmf.NssmfAdapterNBIRequest;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Sends requests from slicing workflows to the NSSMF adapter. */
public class NssmfAdapterUtils {
    private static final Logger logger = LoggerFactory.getLogger(NssmfAdapterUtils.class);
    private final HttpClientFactory httpClientFactory;

    public NssmfAdapterUtils(HttpClientFactory httpClientFactory, JsonUtils jsonUtils) {
        this.httpClientFactory = httpClientFactory;
    }

    public <T> T sendPostRequestNSSMF(DelegateExecution execution, String endpoint, String request, Class<T> entityType)
            throws MalformedURLException {
        return post(execution, endpoint, request, entityType);
    }

    public String sendPostRequestNSSMF(DelegateExecution execution, String endpoint, String request)
            throws MalformedURLException {
        return post(execution, endpoint, request, String.class);
    }

    public String sendPostRequestNSSMF(DelegateExecution execution, String endpoint, NssmfAdapterNBIRequest request)
            throws MalformedURLException {
        return post(execution, endpoint, request, String.class);
    }

    private <T> T post(DelegateExecution execution, String endpoint, Object request, Class<T> entityType)
            throws MalformedURLException {
        String baseUrl = UrnPropertiesReader.getVariable("mso.adapters.nssmf.endpoint", execution);
        HttpClient client = httpClientFactory.newJsonClient(new URL(baseUrl + endpoint), ONAPComponents.EXTERNAL);
        String existingAuth = Objects.toString(execution.getVariable("BasicAuthHeaderValue"), null);
        String dbAuth = UrnPropertiesReader.getSoBasicAuthHeader(execution);
        execution.setVariable("BasicAuthHeaderValue", dbAuth);
        client.addAdditionalHeader("Authorization", StringUtils.defaultIfEmpty(existingAuth, dbAuth));

        logger.debug("Sending POST to NSSMF endpoint {}", endpoint);
        Response response = client.post(request);
        T responseData = response.readEntity(entityType);
        int status = response.getStatus();
        logger.debug("NSSMF response code: {}", status);
        return status >= 200 && status < 300 ? responseData : null;
    }
}
