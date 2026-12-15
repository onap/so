/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 # Copyright (c) 2020, Wipro Limited.
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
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

package org.onap.so.bpmn.infrastructure.scripts;

import java.util.Objects;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.apache.commons.lang3.StringUtils.isBlank;

public class DeleteServiceIntentInstance extends AbstractServiceTaskProcessor {
    private String prefix = "DCLL_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private ServiceIntentUtils serviceIntentUtils = new ServiceIntentUtils();

    private static final Logger logger = LoggerFactory.getLogger(DeleteServiceIntentInstance.class);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + "preProcessRequest Start");
        execution.setVariable("prefix", prefix);
        execution.setVariable("startTime", System.currentTimeMillis());
        String msg;
        try {
            // get request input
            String subnetInstanceReq = Objects.toString(execution.getVariable("bpmnRequest"), null);
            logger.debug(subnetInstanceReq);

            serviceIntentUtils.setCommonExecutionVars(execution);

            String serviceInstanceID = jsonUtil.getJsonValue(subnetInstanceReq, "serviceInstanceID");
            if (isBlank(serviceInstanceID)) {
                msg = "Input serviceInstanceID is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("serviceInstanceID", serviceInstanceID);
            }

            // A CLL caller must be able to find the operation even if the HTTP response is lost.
            String jobId = "CLL".equals(execution.getVariable("serviceType"))
                    ? Objects.requireNonNull(execution.getVariable("msoRequestId"), "Missing SO request ID").toString()
                    : UUID.randomUUID().toString();
            execution.setVariable("jobId", jobId);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in DeAllocateSliceSubnet.preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "preProcessRequest Exit");
    }


    /**
     * create operation status in request db
     *
     * Init the Operation Status
     */
    public void prepareInitOperationStatus(DelegateExecution execution) {
        logger.debug(prefix + "prepareInitOperationStatus Start");

        String siId = Objects.toString(execution.getVariable("serviceInstanceID"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String nsiId = siId;
        String modelUuid = serviceIntentUtils.getModelUuidFromServiceInstance(siId);
        execution.setVariable("nsiId", nsiId);
        execution.setVariable("modelUuid", modelUuid);
        logger.debug("Generated new job for Service Instance serviceId:" + nsiId + " jobId:" + jobId);

        ResourceOperationStatus initStatus = new ResourceOperationStatus();
        initStatus.setServiceId(nsiId);
        initStatus.setOperationId(jobId);
        initStatus.setResourceTemplateUUID(modelUuid);
        initStatus.setOperType("Delete");
        requestDBUtil.prepareInitResourceOperationStatus(execution, initStatus);

        logger.debug(prefix + "prepareInitOperationStatus Exit");
    }


    /**
     * return sync response
     */
    public void sendSyncResponse(DelegateExecution execution) {
        logger.debug(prefix + "sendSyncResponse Start");
        try {
            String jobId = Objects.toString(execution.getVariable("jobId"), null);
            String deAllocateSyncResponse =
                    "{\"jobId\":\"%s\",\"status\":\"processing\"}".formatted(Objects.toString(jobId).replace(" ", ""));

            logger.debug("sendSyncResponse to APIH:" + "\n" + deAllocateSyncResponse);
            sendWorkflowResponse(execution, 202, deAllocateSyncResponse);

            execution.setVariable("sentSyncResponse", true);
        } catch (Exception ex) {
            String msg = "Exception in sendSyncResponse:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "sendSyncResponse Exit");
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

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteServiceIntentInstance().preProcessRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteServiceIntentInstance().sendSyncResponse(execution);
        }
    }

    public static final class PrepareInitOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DeleteServiceIntentInstance().prepareInitOperationStatus(execution);
        }
    }
}
