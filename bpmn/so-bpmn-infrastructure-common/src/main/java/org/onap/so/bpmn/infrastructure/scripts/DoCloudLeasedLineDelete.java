/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020 Huawei Technologies Co., Ltd. All rights reserved.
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

import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import java.util.Objects;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.OperationStatus;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.onap.so.requestsdb.RequestsDbConstant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isEmpty;

public class DoCloudLeasedLineDelete extends AbstractServiceTaskProcessor {
    private String prefix = "DCLL_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private ServiceIntentUtils serviceIntentUtils = new ServiceIntentUtils();
    private static final Logger logger = LoggerFactory.getLogger(DoCloudLeasedLineDelete.class);

    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("Start preProcessRequest");

        execution.setVariable("startTime", System.currentTimeMillis());
        String msg = serviceIntentUtils.getExecutionInputParams(execution);
        logger.debug("Deallocate CLL input parameters: " + msg);

        execution.setVariable("prefix", prefix);

        serviceIntentUtils.setSdncCallbackUrl(execution, true);
        logger.debug("SDNC Callback URL: " + execution.getVariable("sdncCallbackUrl"));

        String cllId = stringVariable(execution, "serviceInstanceID");
        execution.setVariable("cllId", cllId);

        String cllName = stringVariable(execution, "servicename");
        execution.setVariable("cllName", cllName);

        String modelInvariantUuid = stringVariable(execution, "modelInvariantUuid");
        String modelUuid = stringVariable(execution, "modelUuid");
        if (isEmpty(modelUuid)) {
            try {
                modelUuid = serviceIntentUtils.getModelUuidFromServiceInstance(cllId);
            } catch (RuntimeException e) {
                logger.error("Could not read the service model for CLL deletion {}", cllId, e);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Could not read the CLL service model");
            }
            if (isBlank(modelUuid)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "Missing CLL service model");
            }
            execution.setVariable("modelUuid", modelUuid);
        }
        boolean isDebugLogEnabled = true;
        execution.setVariable("isDebugLogEnabled", isDebugLogEnabled);
        String serviceModelInfo = ("{\n" + "            \"modelInvariantUuid\":\"%s\",\n"
                + "            \"modelUuid\":\"%s\",\n" + "            \"modelVersion\":\"\"\n" + "             }")
                        .formatted(modelInvariantUuid, modelUuid);
        execution.setVariable("serviceModelInfo", serviceModelInfo);

        String additionalPropJsonStr = stringVariable(execution, "serviceIntentParams");
        if (isBlank(additionalPropJsonStr) || isBlank(serviceIntentUtils.setExecVarFromJsonIfExists(execution,
                additionalPropJsonStr, "enableSdnc", "enableSdnc"))) {
            serviceIntentUtils.setEnableSdncConfig(execution);
        }

        logger.debug("Finish preProcessRequest");
    }

    public void preprocessSdncDeleteCllRequest(DelegateExecution execution) {
        String method = getClass().getSimpleName() + ".preprocessSdncDeallocateCllRequest(" + "execution="
                + execution.getId() + ")";
        execution.getVariable("isDebugLogEnabled");
        logger.trace("Entered " + method);

        try {
            String serviceInstanceId = stringVariable(execution, "serviceInstanceID");

            String sdncRequest = serviceIntentUtils.buildSDNCRequest(execution, serviceInstanceId, "delete");

            execution.setVariable("CLL_SDNCRequest", sdncRequest);
            logger.debug("Outgoing SDNCRequest is: \n" + sdncRequest);

        } catch (Exception e) {
            logger.debug("Exception Occurred Processing preprocessSdncDeallocateCllRequest. Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occurred during  preProcessSDNCActivateRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preprocessSdncDeallocateCllRequest Process");
    }

    public void validateSDNCResponse(DelegateExecution execution, String response, String method) {
        serviceIntentUtils.validateSDNCResponse(execution, response, method);
    }

    public void deleteServiceInstance(DelegateExecution execution) {
        try {
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.business().customer(stringVariable(execution, "globalSubscriberId"))
                            .serviceSubscription(stringVariable(execution, "subscriptionServiceType"))
                            .serviceInstance(stringVariable(execution, "serviceInstanceID")));
            client.delete(uri);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoDeallocateCll.deleteServiceInstance. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    public void updateAAIOrchStatus(DelegateExecution execution) {
        logger.debug("Start updateAAIOrchStatus");
        String cllId = stringVariable(execution, "cllId");
        String orchStatus = stringVariable(execution, "orchestrationStatus");

        try {
            ServiceInstance si = new ServiceInstance();
            si.setOrchestrationStatus(orchStatus);
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(cllId));
            client.update(uri, si);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in CreateSliceService.updateAAIOrchStatus " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.debug("Finish updateAAIOrchStatus");
    }

    public void prepareUpdateJobStatus(DelegateExecution execution, String status, String progress,
            String statusDescription) {
        String cllId = stringVariable(execution, "serviceInstanceID");
        String modelUuid = stringVariable(execution, "modelUuid");
        String jobId = stringVariable(execution, "jobId");
        String nsiId = Objects.toString(execution.getVariable("nsiId"), cllId);

        ResourceOperationStatus roStatus = serviceIntentUtils.buildRoStatus(modelUuid, cllId, jobId, nsiId, "DELETE",
                status, progress, statusDescription);

        logger.debug("prepareUpdateJobStatus: roStatus={}", roStatus);
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, roStatus);
    }

    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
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

    public RequestDBUtil getRequestDBUtil() {
        return requestDBUtil;
    }

    public void setRequestDBUtil(RequestDBUtil requestDBUtil) {
        this.requestDBUtil = requestDBUtil;
    }

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    public ServiceIntentUtils getServiceIntentUtils() {
        return serviceIntentUtils;
    }

    public void setServiceIntentUtils(ServiceIntentUtils serviceIntentUtils) {
        this.serviceIntentUtils = serviceIntentUtils;
    }

    public static final class PrepareUpdateJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineDelete().prepareUpdateJobStatus(execution, "FINISHED", "100",
                    "Deleted CLL successfully");
        }
    }

    public static final class PrepareFailedJobStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            OperationStatus status = new OperationStatus(stringVariable(execution, "serviceInstanceID"),
                    stringVariable(execution, "jobId"));
            status.setOperation("DELETE");
            status.setResult(RequestsDbConstant.Status.ERROR);
            status.setProgress("100");
            status.setReason("CLL deletion failed");
            new RequestDBUtil().prepareUpdateOperationStatus(execution, status);
        }
    }

    public static final class ConfirmStatusWrite implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            int status = (Integer) execution.getVariable("NSSMF_dbResponseCode");
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("RequestDB returned HTTP " + status + " for the CLL deletion result");
            }
        }
    }

    public static final class PreprocessSdncDeleteCllRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineDelete().preprocessSdncDeleteCllRequest(execution);
        }
    }

    public static final class ValidateSDNCResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineDelete().validateSDNCResponse(execution,
                    stringVariable(execution, "CLL_SDNCAdapterResponse"), "deallocate");
        }
    }

    public static final class DeleteServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineDelete().deleteServiceInstance(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCloudLeasedLineDelete().preProcessRequest(execution);
        }
    }
}
