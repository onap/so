/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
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

import static org.onap.so.bpmn.common.scripts.GenericUtils.isBlank;
import jakarta.ws.rs.core.Response;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CNFAdapterAsync extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(CNFAdapterAsync.class);
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("Start preProcessRequest");

        requireInput(execution, "apiPath", "API PATH");
        requireInput(execution, "cnfRequestPayload", "cnfRequestPayload");
        requireInput(execution, "correlator", "correlator");
        requireInput(execution, "messageType", "messageType");

        String timeout = UrnPropertiesReader.getVariable("mso.adapters.cnf.timeout", execution);
        if (isBlank(timeout)) {
            logger.debug("Setting CNF Adapter timeout to default : PT30M");
            timeout = "PT30M";
        }
        execution.setVariable("timeout", timeout);
        logger.debug("Enter preProcessRequest: {}", execution.getVariable("messageType"));
    }

    private void requireInput(DelegateExecution execution, String name, String description) {
        String value = Objects.toString(execution.getVariable(name), null);
        if (isBlank(value)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                    "Cannot process CNF adapter call : " + description + " is null");
        }
    }

    public void callCnfAdapter(DelegateExecution execution) throws MalformedURLException {
        logger.debug("Start callCnfAdapter");
        URL requestUrl = new URL(Objects.toString(execution.getVariable("apiPath"), null));
        String request = Objects.toString(execution.getVariable("cnfRequestPayload"), null);
        logger.debug("cnfRequest : {}", request);

        HttpClient httpClient = new HttpClientFactory().newJsonClient(requestUrl, ONAPComponents.EXTERNAL);
        Response response = httpClient.post(request);
        int status = response.getStatus();
        logger.debug("CNF sync response code is: {}", status);
        if (status < 200 || status >= 300) {
            exceptionUtil.buildAndThrowWorkflowException(execution, status, "Received a Bad Sync Response from CNF.");
        }
        logger.debug("End callCnfAdapter");
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CNFAdapterAsync().preProcessRequest(execution);
        }
    }

    public static final class CallCnfAdapter implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws MalformedURLException {
            new CNFAdapterAsync().callCnfAdapter(execution);
        }
    }
}
