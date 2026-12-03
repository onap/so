/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2018 CMCC. All rights reserved.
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
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.onap.so.utils.UUIDChecker;
import org.springframework.web.util.UriUtils;

public class ScaleCustomE2EServiceInstance extends CustomE2EService {
    private static final String LEGACY_COMPLETION_NAME = "ScaleGenericALaCarteServiceInstance";
    private static final String COMPLETION_DETAILS =
            "<status-message>Service Instance was scaled successfully.</status-message>"
                    + "<serviceInstanceId>%s</serviceInstanceId><mso-bpel-name>%s</mso-bpel-name>";

    public ScaleCustomE2EServiceInstance() {
        super("CRESI_", "SCALE", LEGACY_COMPLETION_NAME, "UUI");
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        execution.setVariable("prefix", getPrefix());
        try {
            String request = stringVariable(execution, "bpmnRequest");
            execution.setVariable("msoRequestId", stringVariable(execution, "mso-request-id"));
            String instanceId = stringVariable(execution, "serviceInstanceId");
            String encodedInstance = UriUtils.encode(isBlank(instanceId) ? "NULL" : instanceId, StandardCharsets.UTF_8);
            execution.setVariable("serviceInstanceId", encodedInstance);
            execution.setVariable("serviceId", encodedInstance);
            execution.setVariable("serviceInstanceName",
                    JsonUtils.getJsonValue(request, "service.serviceInstanceName"));
            execution.setVariable("serviceType", JsonUtils.getJsonValue(request, "service.serviceType"));
            execution.setVariable("operationId", JsonUtils.getJsonValue(request, "operationId"));
            execution.setVariable("resources", JsonUtils.getJsonValue(request, "service.resources"));
            execution.setVariable("nodeTemplateUUID", UUIDChecker.getUUID());

            String subscriber = JsonUtils.getJsonValue(request, "service.globalSubscriberId");
            if (isBlank(subscriber)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input globalSubscriberId' is null");
            }
            execution.setVariable("globalSubscriberId", subscriber);
            execution.setVariable("requestDescription", "request description for test");
            execution.setVariable("URN_mso_adapters_openecomp_db_endpoint",
                    "http://mso.mso.testlab.openecomp.org:8080/dbadapters/RequestsDbAdapter");
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in preProcessRequest " + ex.getMessage());
        }
    }

    public void sendSyncResponse(DelegateExecution execution) {
        try {
            sendAcceptedResponse(execution);
            execution.setVariable("sentSyncResponse", true);
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exceptuion in sendSyncResponse:" + ex.getMessage());
        }
    }

    @Override
    protected String completionDetails(DelegateExecution execution) {
        return COMPLETION_DETAILS.formatted(XmlTool.encode(stringVariable(execution, "serviceInstanceId")),
                LEGACY_COMPLETION_NAME);
    }

    @Override
    protected String completionVariable() {
        return "CompleteMsoProcessRequest";
    }

    public void prepareInitServiceOperationStatus(DelegateExecution execution) {
        try {
            String serviceId = stringVariable(execution, "serviceInstanceId");
            String operationId = stringVariable(execution, "operationId");
            execution.setVariable("serviceInstanceId", serviceId);
            execution.setVariable("operationId", operationId);
            execution.setVariable("operationType", "SCALE");
            publishOperationStatus(execution, serviceId, operationId, "Prepare service scaling");
        } catch (Exception ex) {
            reportStatusPreparationError(execution, ex);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ScaleCustomE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ScaleCustomE2EServiceInstance().sendSyncResponse(execution);
        }
    }

    public static final class PrepareCompletionRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ScaleCustomE2EServiceInstance().prepareCompletionRequest(execution);
        }
    }

    public static final class PrepareFalloutRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ScaleCustomE2EServiceInstance().prepareFalloutRequest(execution);
        }
    }

    public static final class SendSyncError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ScaleCustomE2EServiceInstance().sendSyncError(execution);
        }
    }

    public static final class PrepareInitServiceOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ScaleCustomE2EServiceInstance().prepareInitServiceOperationStatus(execution);
        }
    }
}
