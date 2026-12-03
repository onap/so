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

import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isEmpty;

public class DoActivateTnNssi extends AbstractServiceTaskProcessor {
    private String prefix = "TNACT_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private TnNssmfUtils tnNssmfUtils = new TnNssmfUtils();
    private static final Logger logger = LoggerFactory.getLogger(DoActivateTnNssi.class);


    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug("Start preProcessRequest");

        execution.setVariable("startTime", System.currentTimeMillis());
        String msg = tnNssmfUtils.getExecutionInputParams(execution);
        logger.debug("Activate TN NSSI input parameters: " + msg);

        execution.setVariable("prefix", prefix);

        tnNssmfUtils.setSdncCallbackUrl(execution, true);
        logger.debug("SDNC Callback URL: " + execution.getVariable("sdncCallbackUrl"));

        String modelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        if (isEmpty(modelUuid)) {
            modelUuid = tnNssmfUtils.getModelUuidFromServiceInstance(
                    Objects.toString(execution.getVariable("serviceInstanceID"), null));
        }
        execution.setVariable("isDebugLogEnabled", true);
        String serviceModelInfo = "{\n            \"modelInvariantUuid\":\"%s\","
                + "\n            \"modelUuid\":\"%s\",\n            \"modelVersion\":\"\"\n             }";
        execution.setVariable("serviceModelInfo", serviceModelInfo.formatted(modelInvariantUuid, modelUuid));

        String sliceServiceInstanceId = Objects.toString(execution.getVariable("serviceInstanceID"), null);
        execution.setVariable("sliceServiceInstanceId", sliceServiceInstanceId);

        String sliceServiceInstanceName = Objects.toString(execution.getVariable("servicename"), null);
        execution.setVariable("sliceServiceInstanceName", sliceServiceInstanceName);

        String operationType = Objects.toString(execution.getVariable("operationType"), null);
        String actionType = "activateInstance".equals(operationType) ? "activate" : "deactivate";
        execution.setVariable("actionType", actionType);

        String additionalPropJsonStr = Objects.toString(execution.getVariable("sliceParams"), null);
        if (isBlank(additionalPropJsonStr) || isBlank(tnNssmfUtils.setExecVarFromJsonIfExists(execution,
                additionalPropJsonStr, "enableSdnc", "enableSdnc"))) {
            tnNssmfUtils.setEnableSdncConfig(execution);
        }

        logger.debug("Finish preProcessRequest");
    }

    public void preprocessSdncActOrDeactTnNssiRequest(DelegateExecution execution) {
        logger.trace("Preparing the transport NSSI SDNC request");

        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);
            String actionType = Objects.toString(execution.getVariable("actionType"), null);

            String sdncRequest = tnNssmfUtils.buildSDNCRequest(execution, serviceInstanceId, actionType);

            execution.setVariable("TNNSSMF_SDNCRequest", sdncRequest);
            logger.debug("Outgoing SDNCRequest is: \n" + sdncRequest);

        } catch (Exception e) {
            logger.debug("Exception Occured Processing preprocessSdncDeallocateTnNssiRequest. Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002,
                    "Error Occured during  preProcessSDNCActivateRequest Method:\n" + e.getMessage());
        }
        logger.trace("COMPLETED preprocessSdncActivateTnNssiRequest Process");
    }


    public void validateSDNCResponse(DelegateExecution execution, String response) {
        String actionType = Objects.toString(execution.getVariable("actionType"), null);
        tnNssmfUtils.validateSDNCResponse(execution, response, actionType);
    }


    public String getOrchStatusBasedOnActionType(String actionType) {
        String res = "unknown";
        if ("activate".equals(actionType)) {
            res = "activated";
        } else if ("deactivate".equals(actionType)) {
            res = "deactivated";
        } else {
            logger.error("ERROR: getOrchStatusBasedOnActionType bad actionType= \n" + actionType);
        }

        return res;
    }

    public void updateAAIOrchStatus(DelegateExecution execution) {
        logger.debug("Start updateAAIOrchStatus");
        String tnNssiId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);
        String orchStatus = Objects.toString(execution.getVariable("orchestrationStatus"), null);

        try {
            ServiceInstance si = new ServiceInstance();
            si.setOrchestrationStatus(orchStatus);
            AAIResourcesClient client = getAAIClient();
            AAIResourceUri uri = AAIClientUriFactory.createResourceUri(Types.SERVICE_INSTANCE.getFragment(tnNssiId));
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
        String ssInstanceId = Objects.toString(execution.getVariable("sliceServiceInstanceId"), null);
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String nsiId = Objects.toString(execution.getVariable("nsiId"), null);
        String operType = Objects.toString(execution.getVariable("actionType"), null);
        operType = operType.toUpperCase();


        ResourceOperationStatus roStatus = tnNssmfUtils.buildRoStatus(modelUuid, ssInstanceId, jobId, nsiId, operType,
                status, progress, statusDescription);

        requestDBUtil.prepareUpdateResourceOperationStatus(execution, roStatus);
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

    public TnNssmfUtils getTnNssmfUtils() {
        return tnNssmfUtils;
    }

    public void setTnNssmfUtils(TnNssmfUtils tnNssmfUtils) {
        this.tnNssmfUtils = tnNssmfUtils;
    }

    public static final class PrepareSuccessStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoActivateTnNssi processor = new DoActivateTnNssi();
            processor.prepareUpdateJobStatus(execution, "FINISHED", "100", "Activate or Deactivate successfully");
        }
    }

    public static final class UpdateInventoryStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoActivateTnNssi processor = new DoActivateTnNssi();
            String action = Objects.toString(execution.getVariable("actionType"), null);
            execution.setVariable("orchestrationStatus", processor.getOrchStatusBasedOnActionType(action));
            processor.updateAAIOrchStatus(execution);
        }
    }

    public static final class PrepareSdncRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoActivateTnNssi processor = new DoActivateTnNssi();
            processor.preprocessSdncActOrDeactTnNssiRequest(execution);
        }
    }

    public static final class ValidateSdncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoActivateTnNssi processor = new DoActivateTnNssi();
            String response = Objects.toString(execution.getVariable("TNNSSMF_SDNCAdapterResponse"), null);
            processor.validateSDNCResponse(execution, response);
        }
    }

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            DoActivateTnNssi processor = new DoActivateTnNssi();
            processor.preProcessRequest(execution);
        }
    }
}
