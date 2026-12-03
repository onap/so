/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 - 2019 Huawei Intellectual Property. All rights reserved.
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

package org.onap.so.bpmn.infrastructure.scripts;

import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.recipe.ResourceInput;
import org.onap.so.bpmn.common.resource.ResourceRequestBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.infrastructure.pnf.delegate.ExecutionVariableNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class HandlePNF extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(HandlePNF.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private MsoUtils msoUtils = new MsoUtils();
    private String Prefix = "CRESI_";

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("Start preProcess for HandlePNF");
        // set correlation ID
        String resourceInput = Objects.toString(execution.getVariable("resourceInput"), null);
        String serInput = jsonUtil.getJsonValue(resourceInput, "requestsInputs");
        String correlationId = jsonUtil.getJsonValue(serInput, "service.parameters.requestInputs.ont_ont_pnf_name");
        if (!StringUtils.isEmpty(correlationId)) {
            execution.setVariable(ExecutionVariableNames.PNF_CORRELATION_ID, correlationId);
            logger.debug("Found correlation id : " + correlationId);
        } else {
            logger.error("== correlation id is empty ==");
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "correlation id is not provided");
        }

        String serviceInstanceID = jsonUtil.getJsonValue(resourceInput, ExecutionVariableNames.SERVICE_INSTANCE_ID);
        if (!StringUtils.isEmpty(serviceInstanceID)) {
            execution.setVariable(ExecutionVariableNames.SERVICE_INSTANCE_ID, serviceInstanceID);
            logger.debug("found serviceInstanceID: " + serviceInstanceID);
        } else {
            logger.error("== serviceInstance ID is empty ==");
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "serviceInstance ID is not provided");
        }

        // next task will set the uuid
        logger.debug("exit preProcess for HandlePNF");
    }

    public void postProcessRequest(DelegateExecution execution) {
        logger.debug("start postProcess for HandlePNF");
        ResourceInput resourceInputObj = ResourceRequestBuilder.getJsonObject(Objects.toString(execution.getVariable("resourceInput"), null), ResourceInput.class);
        String operType = resourceInputObj.getOperationType();
        String resourceCustomizationUuid = resourceInputObj.getResourceModelInfo().getModelCustomizationUuid();
        String serviceInstanceId = resourceInputObj.getServiceInstanceId();
        String operationId = resourceInputObj.getOperationId();
        String progress = "100";
        String status = "finished";
        String statusDescription = "SDCN resource creation and activation completed";

        String body = """
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                            xmlns:ns="http://org.onap.so/requestsdb">
                            <soapenv:Header/>
                    <soapenv:Body>
                        <ns:updateResourceOperationStatus>
                                   <operType>%s</operType>
                                   <operationId>%s</operationId>
                                   <progress>%s</progress>
                                   <resourceTemplateUUID>%s</resourceTemplateUUID>
                                   <serviceId>%s</serviceId>
                                   <status>%s</status>
                                   <statusDescription>%s</statusDescription>
                        </ns:updateResourceOperationStatus>
                    </soapenv:Body>
                    </soapenv:Envelope>
                    """.formatted(MsoUtils.xmlEscape(operType), MsoUtils.xmlEscape(operationId), MsoUtils.xmlEscape(progress), MsoUtils.xmlEscape(resourceCustomizationUuid), MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(status), MsoUtils.xmlEscape(statusDescription)).stripTrailing();
        logger.debug("body: "+body);
        setProgressUpdateVariables(execution, body);
        logger.debug("exit postProcess for HandlePNF");
    }

    public void sendSyncResponse(DelegateExecution execution) {
        logger.debug(" *** sendSyncResponse *** ");

        try {
            String operationStatus = "finished";
            // RESTResponse for main flow
            String resourceOperationResp = "{\"operationStatus\":\"%s\"}".formatted(operationStatus);
            logger.debug(" sendSyncResponse to APIH:" + "\n" + resourceOperationResp);
            sendWorkflowResponse(execution, 202, resourceOperationResp);
            execution.setVariable("sentSyncResponse", true);

        } catch (Exception ex) {
            String msg = "Exception in sendSyncResponse:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(" ***** Exit sendSyncResponse *****");
    }

    private void setProgressUpdateVariables(DelegateExecution execution, String body) {
        Object dbAdapterEndpoint = UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution);
        execution.setVariable("CVFMI_dbAdapterEndpoint", dbAdapterEndpoint);
        execution.setVariable("CVFMI_updateResOperStatusRequest", body);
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

    public MsoUtils getMsoUtils() {
        return msoUtils;
    }

    public void setMsoUtils(MsoUtils msoUtils) {
        this.msoUtils = msoUtils;
    }

    public String getPrefix() {
        return Prefix;
    }

    public void setPrefix(String value) {
        this.Prefix = value;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new HandlePNF().preProcessRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new HandlePNF().sendSyncResponse(execution);
        }
    }

    public static final class PostProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new HandlePNF().postProcessRequest(execution);
        }
    }
}
