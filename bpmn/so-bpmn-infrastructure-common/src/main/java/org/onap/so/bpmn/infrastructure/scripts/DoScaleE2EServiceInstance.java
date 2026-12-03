/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2018 CMCC All rights reserved. *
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
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

public class DoScaleE2EServiceInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoScaleE2EServiceInstance.class);
    private static final String REQUESTS_DB = "http://mso.mso.testlab.openecomp.org:8080/dbadapters/RequestsDbAdapter";
    private static final String RESOURCE_STATUS =
            "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\""
                    + " xmlns:ns=\"http://org.onap.so/requestsdb\">"
                    + "<soapenv:Header/><soapenv:Body><ns:initResourceOperationStatus>"
                    + "<serviceId>%s</serviceId><operationId>%s</operationId><operationType>SCALE</operationType>"
                    + "<resourceTemplateUUIDs>%s</resourceTemplateUUIDs>"
                    + "</ns:initResourceOperationStatus></soapenv:Body></soapenv:Envelope>";

    private String prefix = "DCRESI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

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

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        try {
            execution.setVariable("prefix", prefix);
            String serviceType = stringVariable(execution, "serviceType");
            String instanceName = stringVariable(execution, "serviceInstanceName");
            String instanceId = stringVariable(execution, "serviceInstanceId");
            execution.setVariable("serviceType", serviceType);

            String request = stringVariable(execution, "bpmnRequest");
            JSONArray resources = new JSONObject(request).getJSONObject("service").getJSONArray("resources");
            StringBuilder resourceIds = new StringBuilder();
            for (int i = 0; i < resources.length(); i++) {
                resourceIds.append(resources.getJSONObject(i).getString("resourceInstanceId")).append(':');
            }
            execution.setVariable("resourceTemplateUUIDs", resourceIds.toString());
            if (instanceName == null) {
                execution.setVariable("serviceInstanceName", "");
            }
            if (isBlank(instanceId)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input serviceInstanceId is null");
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in preProcessRequest " + ex.getMessage());
        }
    }

    public void preInitResourcesOperStatus(DelegateExecution execution) {
        try {
            String instanceId = stringVariable(execution, "serviceInstanceId");
            String operationId = stringVariable(execution, "operationId");
            String resourceIds = stringVariable(execution, "resourceTemplateUUIDs");
            String serviceId = UriUtils.encode(instanceId, StandardCharsets.UTF_8);
            execution.setVariable("serviceInstanceId", serviceId);
            execution.setVariable("operationId", operationId);
            execution.setVariable("operationType", "SCALE");
            execution.setVariable("URN_mso_openecomp_adapters_db_endpoint", REQUESTS_DB);

            String payload = XmlTool.normalize(RESOURCE_STATUS.formatted(XmlTool.encode(serviceId),
                    XmlTool.encode(operationId), XmlTool.encode(resourceIds)));
            execution.setVariable("CVFMI_initResOperStatusRequest", payload);
            logger.debug("Outgoing initResourceOperationStatus: {}", payload);
        } catch (Exception ex) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception Occured Processing preInitResourcesOperStatus.", "BPMN",
                    ErrorCode.UnknownError.getValue(), ex);
            execution.setVariable("CVFMI_ErrorResponse",
                    "Error Occurred during preInitResourcesOperStatus Method:\n" + ex.getMessage());
        }
    }

    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoScaleE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class PreInitResourcesOperStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoScaleE2EServiceInstance().preInitResourcesOperStatus(execution);
        }
    }
}
