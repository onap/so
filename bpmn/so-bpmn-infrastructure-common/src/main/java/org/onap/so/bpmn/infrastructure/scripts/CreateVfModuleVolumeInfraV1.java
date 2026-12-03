/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
 * ================================================================================
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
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

import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CreateVfModuleVolumeInfraV1 extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(CreateVfModuleVolumeInfraV1.class);
    public static final String prefix = "CVMVINFRAV1_";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Perform initial processing, such as request validation, initialization of variables, etc. * @param execution
     */
    public void preProcessRequest(DelegateExecution execution) {
        Object isDebugEnabled = execution.getVariable("isDebugLogEnabled");
        setBasicDBAuthHeader(execution, isDebugEnabled);
        preProcessRequest(execution, isDebugEnabled);
    }

    /**
     * Perform initial processing, such as request validation, initialization of variables, etc.
     *
     * @param execution
     * @param isDebugEnabled
     */
    public void preProcessRequest(DelegateExecution execution, Object isDebugEnabled) {

        execution.setVariable("prefix", prefix);
        setSuccessIndicator(execution, false);
        execution.setVariable(prefix + "syncResponseSent", false);

        String createVolumeIncoming = validateRequest(execution, "vnfId");
        logger.debug(createVolumeIncoming);

        try {
            Map<String, Object> reqMap =
                    MAPPER.readValue(createVolumeIncoming, new TypeReference<Map<String, Object>>() {});
            setupVariables(execution, reqMap, isDebugEnabled);
            logger.debug("XML request:\n" + createVolumeIncoming);
        } catch (JsonProcessingException je) {
            (new ExceptionUtil()).buildAndThrowWorkflowException(execution, 2500,
                    "Request is not a valid JSON document");
        }

        // For rollback in this flow
        setBasicDBAuthHeader(execution, isDebugEnabled);
        setRollbackEnabled(execution, isDebugEnabled);
    }


    /**
     * Set up variables that will be passed to the BB DoCreatevfModuleVolume flow
     *
     * @param execution
     * @param requestMap
     * @param serviceInstanceId
     * @param isDebugLogEnabled
     */
    public void setupVariables(DelegateExecution execution, Map<?, ?> requestMap, Object isDebugLogEnabled) {
        String volumeGroupId = UUID.randomUUID().toString();
        execution.setVariable("volumeGroupId", volumeGroupId);
        logger.debug("Generated volumeGroupId: {}", volumeGroupId);

        Map<?, ?> details = (Map<?, ?>) requestMap.get("requestDetails");
        Map<?, ?> requestInfo = childMap(details, "requestInfo");
        Object instanceName = requestInfo.get("instanceName");
        execution.setVariable("volumeGroupName", instanceName == null ? "" : instanceName);
        execution.setVariable("vfModuleModelInfo", json(details.get("modelInfo")));

        Map<?, ?> cloud = (Map<?, ?>) details.get("cloudConfiguration");
        execution.setVariable("lcpCloudRegionId", cloud.get("lcpCloudRegionId"));
        execution.setVariable("cloudOwner", cloud.get("cloudOwner"));
        execution.setVariable("tenantId", cloud.get("tenantId"));
        execution.setVariable(prefix + "source", requestInfo.get("source"));

        Object serviceName = "";
        Object serviceModelVersion = "";
        Object modelCustomizationName = "";
        List<?> relatedInstances = (List<?>) details.get("relatedInstanceList");
        if (relatedInstances != null) {
            for (Object entry : relatedInstances) {
                Map<?, ?> related = (Map<?, ?>) ((Map<?, ?>) entry).get("relatedInstance");
                Map<?, ?> model = childMap(related, "modelInfo");
                if ("service".equals(model.get("modelType"))) {
                    serviceName = model.get("modelName");
                    serviceModelVersion = model.get("modelVersion");
                }
                if ("vnf".equals(model.get("modelType"))) {
                    modelCustomizationName = model.get("modelCustomizationName");
                }
            }
        }
        execution.setVariable("vnfType", serviceName + "/" + modelCustomizationName);
        execution.setVariable("asdcServiceModelVersion", serviceModelVersion);

        Map<String, String> inputs = new LinkedHashMap<>();
        List<?> userParams = (List<?>) childMap(details, "requestParameters").get("userParams");
        if (userParams != null) {
            for (Object entry : userParams) {
                Map<?, ?> parameter = (Map<?, ?>) entry;
                inputs.put((String) parameter.get("name"), String.valueOf(parameter.get("value")));
            }
        }
        execution.setVariable("vfModuleInputParams", inputs);
        execution.setVariable("disableRollback", ((Map<?, ?>) details.get("requestInfo")).get("suppressRollback"));
    }

    private static Map<?, ?> childMap(Map<?, ?> parent, String key) {
        Object value = parent.get(key);
        return value == null ? Map.of() : (Map<?, ?>) value;
    }

    private static String json(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    public void sendSyncResponse(DelegateExecution execution, Object isDebugEnabled) {
        Object volumeGroupId = execution.getVariable("volumeGroupId");
        Object requestId = execution.getVariable("mso-request-id");
        Object serviceInstanceId = execution.getVariable("serviceInstanceId");
        String syncResponse = "{\"requestReferences\":{\"instanceId\":\"%s\",\"requestId\":\"%s\"}}"
                .formatted(volumeGroupId, requestId);

        logger.debug("Sync Response: " + "\n" + syncResponse);
        sendWorkflowResponse(execution, 200, syncResponse);

        execution.setVariable(prefix + "syncResponseSent", true);
    }

    public void sendSyncError(DelegateExecution execution, Object isDebugEnabled) {
        WorkflowException we = (WorkflowException) execution.getVariable("WorkflowException");
        Integer errorCode = we == null ? null : we.getErrorCode();
        String errorMessage = we == null ? null : we.getErrorMessage();
        // default to 400 since only invalid request will trigger this method
        sendWorkflowResponse(execution, 400, errorMessage);
    }

    /**
     * Create a WorkflowException
     *
     * @param execution
     * @param isDebugEnabled
     */
    public void buildWorkflowException(DelegateExecution execution, int errorCode, Object errorMessage,
            Object isDebugEnabled) {
        logger.debug("{}", errorMessage);
        (new ExceptionUtil()).buildWorkflowException(execution, 2500, (String) errorMessage);
    }

    /**
     * Build Infra DB Request
     * @param execution
     * @param isDebugEnabled
     */
    public void prepareDbInfraSuccessRequest(DelegateExecution execution, Object isDebugEnabled) {
        Object dbVnfOutputs = execution.getVariable(prefix+"volumeOutputs");
        Object requestId = execution.getVariable("mso-request-id");
        String statusMessage = "VolumeGroup successfully created.";
        String requestStatus = "COMPLETED";
        String progress = "100";

        /*
        from: $gVolumeGroup/aai:volume-group-id/text();
        to: vnfreq:volume-outputs/vnfreq:volume-group-id;
        */
        // for now assume, generated volumeGroupId is accepted
        Object volumeGroupId = execution.getVariable(prefix+"volumeGroupId");
        String dbRequest =
            """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
                    <soapenv:Header/>
                    <soapenv:Body>
                        <ns:updateInfraRequest xmlns:ns="http://org.onap.so/requestsdb">
                            <requestId>%s</requestId>
                            <lastModifiedBy>BPMN</lastModifiedBy>
                            <statusMessage>%s</statusMessage>
                            <responseBody></responseBody>
                            <requestStatus>%s</requestStatus>
                            <progress>%s</progress>
                            <vnfOutputs>%s</vnfOutputs>
                            <volumeGroupId>%s</volumeGroupId>
                        </ns:updateInfraRequest>
                    </soapenv:Body>
                </soapenv:Envelope>""".formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(statusMessage), MsoUtils.xmlEscape(requestStatus), MsoUtils.xmlEscape(progress), MsoUtils.xmlEscape(dbVnfOutputs), MsoUtils.xmlEscape(volumeGroupId));

        String buildDBRequestAsString = utils.formatXml(dbRequest);
        execution.setVariable(prefix+"createDBRequest", buildDBRequestAsString);
        logger.debug("DB Infra Request: " + buildDBRequestAsString);
    }

    /**
     * Build CommpleteMsoProcess request
     * @param execution
     * @param isDebugEnabled
     */
    public void postProcessResponse (DelegateExecution execution, Object isDebugEnabled) {

        Object dbReturnCode = execution.getVariable(prefix+"dbReturnCode");
        Object createDBResponse = execution.getVariable(prefix+"createDBResponse");
        logger.debug("DB return code: " + dbReturnCode);
        logger.debug("DB response: " + createDBResponse);

        Object requestId = execution.getVariable("mso-request-id");
        Object source = execution.getVariable(prefix+"source");
        String msoCompletionRequest =
            """
                <aetgt:MsoCompletionRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                    xmlns:ns="http://org.onap/so/request/types/v1">
                    <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                        <request-id>%s</request-id>
                        <action>CREATE</action>
                        <source>%s</source>
                    </request-info>
                    <aetgt:status-message>Volume Group has been created successfully.</aetgt:status-message>
                    <aetgt:mso-bpel-name>BPMN VF Module Volume action: CREATE</aetgt:mso-bpel-name>
                </aetgt:MsoCompletionRequest>""".formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source));

        String xmlMsoCompletionRequest = utils.formatXml(msoCompletionRequest);

        execution.setVariable(prefix+"Success", true);
        execution.setVariable(prefix+"CompleteMsoProcessRequest", xmlMsoCompletionRequest);
        logger.debug(" Overall SUCCESS Response going to CompleteMsoProcess - " + "\n" + xmlMsoCompletionRequest);

    }

    public void prepareFalloutHandlerRequest(DelegateExecution execution, Object isDebugEnabled) {

        WorkflowException we = (WorkflowException) execution.getVariable("WorkflowException");
        Integer errorCode = we == null ? null : we.getErrorCode();
        String errorMessage = we == null ? null : we.getErrorMessage();

        Object requestId = execution.getVariable("mso-request-id");
        Object source = execution.getVariable(prefix+"source");
        String falloutHandlerRequest =
            """
                <aetgt:FalloutHandlerRequest xmlns:aetgt="http://org.onap/so/workflow/schema/v1"
                    xmlns:ns="http://org.onap/so/request/types/v1"
                    xmlns:wfsch="http://org.onap/so/workflow/schema/v1">
                    <request-info xmlns="http://org.onap/so/infra/vnf-request/v1">
                        <request-id>%s</request-id>
                        <action>CREATE</action>
                        <source>%s</source>
                    </request-info>
                    <aetgt:WorkflowException>
                        <aetgt:ErrorMessage>%s</aetgt:ErrorMessage>
                        <aetgt:ErrorCode>%s</aetgt:ErrorCode>
                    </aetgt:WorkflowException>
                </aetgt:FalloutHandlerRequest>""".formatted(MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(source), MsoUtils.xmlEscape(errorMessage), MsoUtils.xmlEscape(errorCode));

        // Format Response
        String xmlHandlerRequest = utils.formatXml(falloutHandlerRequest);

        execution.setVariable(prefix+"FalloutHandlerRequest", xmlHandlerRequest);
        logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(), "Overall Error Response " +
                "going to FalloutHandler", "BPMN", ErrorCode.UnknownError.getValue(), "\n" + xmlHandlerRequest);
    }

    /**
     * Query AAI service instance
     *
     * @param execution
     * @param isDebugEnabled
     */
    public void callRESTQueryAAIServiceInstance(DelegateExecution execution, Object isDebugEnabled) {

        Object request = execution.getVariable(prefix + "Request");
        String serviceInstanceId = (String) utils.getNodeText(request, "service-instance-id");
        ExceptionUtil exceptionUtil = new ExceptionUtil();
        try {

            AAIResourceUri uri = AAIUriFactory.createNodesUri(Types.SERVICE_INSTANCE.getFragment(serviceInstanceId));
            if (getAAIClient().exists(uri)) {
                logger.debug("Service instance " + serviceInstanceId + " found in AAI.");
            } else {
                String message = "Service instance " + serviceInstanceId + " was not found in AAI. Return code: 404.";
                logger.debug(message);
                exceptionUtil.buildAndThrowWorkflowException(execution, 2500, message);
            }
        } catch (BpmnError bpmnError) {
            throw bpmnError;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, ex.getMessage());
        }
    }

    public void logAndSaveOriginalException(DelegateExecution execution, Object isDebugLogEnabled) {
        logWorkflowException(execution, "CreateVfModuleVolumeInfraV1 caught an event");
        saveWorkflowException(execution, "CVMVINFRAV1_originalWorkflowException");
    }

    public void validateRollbackResponse(DelegateExecution execution, Object isDebugLogEnabled) {

        Object originalException = execution.getVariable("CVMVINFRAV1_originalWorkflowException");
        execution.setVariable("WorkflowException", originalException);
        execution.setVariable("RollbackCompleted", true);

    }

    private void runTask(DelegateExecution execution, Runnable operation) {
        try {
            operation.run();
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            logger.debug("Unexpected volume workflow error", ex);
            new ExceptionUtil().buildAndThrowWorkflowException(execution, 9999, ex.getMessage());
        }
    }

    public static final class SendSyncError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            CreateVfModuleVolumeInfraV1 processor = new CreateVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.sendSyncError(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class PrepareFalloutHandlerRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            CreateVfModuleVolumeInfraV1 processor = new CreateVfModuleVolumeInfraV1();
            processor.runTask(execution, () -> processor.prepareFalloutHandlerRequest(execution,
                    execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class LogAndSaveOriginalException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            CreateVfModuleVolumeInfraV1 processor = new CreateVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.logAndSaveOriginalException(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class ValidateRollbackResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            CreateVfModuleVolumeInfraV1 processor = new CreateVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.validateRollbackResponse(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            CreateVfModuleVolumeInfraV1 processor = new CreateVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.preProcessRequest(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            CreateVfModuleVolumeInfraV1 processor = new CreateVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.sendSyncResponse(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class BuildWorkflowException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            CreateVfModuleVolumeInfraV1 processor = new CreateVfModuleVolumeInfraV1();
            processor.runTask(execution, () -> processor.buildWorkflowException(execution, 2500,
                    "Volume group name not present in request.", execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class SetSuccessIndicator implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            CreateVfModuleVolumeInfraV1 processor = new CreateVfModuleVolumeInfraV1();
            processor.runTask(execution, () -> processor.setSuccessIndicator(execution, true));
        }
    }

    public static final class PostProcessResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            CreateVfModuleVolumeInfraV1 processor = new CreateVfModuleVolumeInfraV1();
            processor.runTask(execution,
                    () -> processor.postProcessResponse(execution, execution.getVariable("isDebugLogEnabled")));
        }
    }

    public static final class PrepareDbInfraSuccessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            CreateVfModuleVolumeInfraV1 processor = new CreateVfModuleVolumeInfraV1();
            processor.runTask(execution, () -> processor.prepareDbInfraSuccessRequest(execution,
                    execution.getVariable("isDebugLogEnabled")));
        }
    }
}
