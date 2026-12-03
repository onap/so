/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ # Copyright (c) 2020, Wipro Limited.
 * Modifications Copyright (C) 2026 Deutsche Telekom AG. # # Licensed under the Apache License, Version 2.0 (the
 * "License") # you may not use this file except in compliance with the License. # You may obtain a copy of the License
 * at # # http://www.apache.org/licenses/LICENSE-2.0 # # Unless required by applicable law or agreed to in writing,
 * software # distributed under the License is distributed on an "AS IS" BASIS, # WITHOUT WARRANTIES OR CONDITIONS OF
 * ANY KIND, either express or implied. # See the License for the specific language governing permissions and #
 * limitations under the License. ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.infrastructure.scripts;

import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import java.util.Objects;
import java.util.UUID;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.apache.commons.lang3.StringUtils.isBlank;

public class AllocateSliceSubnet extends AbstractServiceTaskProcessor {

    private String prefix = "AllocateSliceSubnet_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private static final Logger logger = LoggerFactory.getLogger(AllocateSliceSubnet.class);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + "preProcessRequest Start");
        execution.setVariable("prefix", prefix);
        execution.setVariable("startTime", System.currentTimeMillis());
        String msg;
        try {
            // get request input
            String subnetInstanceReq = stringVariable(execution, "bpmnRequest");
            logger.debug(subnetInstanceReq);

            String requestId = stringVariable(execution, "mso-request-id");
            execution.setVariable("msoRequestId", requestId);
            logger.debug("Input Request:" + subnetInstanceReq + " reqId:" + requestId);

            // modelInfo
            String modelInvariantUuid = JsonUtils.getJsonValue(subnetInstanceReq, "modelInvariantUuid");
            if (isBlank(modelInvariantUuid)) {
                msg = "Input modelInvariantUuid is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("modelInvariantUuid", modelInvariantUuid);
            }

            logger.debug("modelInvariantUuid: " + modelInvariantUuid);

            String modelUuid = JsonUtils.getJsonValue(subnetInstanceReq, "modelUuid");
            if (isBlank(modelUuid)) {
                msg = "Input modelUuid is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("modelUuid", modelUuid);
            }

            logger.debug("modelUuid: " + modelUuid);

            // subscriberInfo
            String globalSubscriberId = JsonUtils.getJsonValue(subnetInstanceReq, "globalSubscriberId");
            if (isBlank(globalSubscriberId)) {
                msg = "Input globalSubscriberId' is null";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("globalSubscriberId", globalSubscriberId);
            }
            String dummyServiceId = new UUID(0, 0).toString();
            execution.setVariable("dummyServiceId", dummyServiceId);
            logger.debug("dummyServiceId: " + dummyServiceId);
            String servicename = JsonUtils.getJsonValue(subnetInstanceReq, "name");
            execution.setVariable("servicename", servicename);

            String sST = JsonUtils.getJsonValue(subnetInstanceReq, "sst");
            execution.setVariable("sst", sST);

            String nsiId = JsonUtils.getJsonValue(subnetInstanceReq, "additionalProperties.nsiInfo.nsiId");
            if (isBlank(nsiId)) {
                msg = "Input nsiId is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("nsiId", nsiId);
            }

            String networkType = JsonUtils.getJsonValue(subnetInstanceReq, "networkType");
            if (isBlank(networkType)) {
                msg = "Input networkType is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("networkType", networkType.toLowerCase());
            }

            // requestParameters, subscriptionServiceType is 5G
            String subscriptionServiceType = JsonUtils.getJsonValue(subnetInstanceReq, "subscriptionServiceType");
            if (isBlank(subscriptionServiceType)) {
                msg = "Input subscriptionServiceType is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("subscriptionServiceType", subscriptionServiceType);
            }

            String jobId = UUID.randomUUID().toString();
            execution.setVariable("jobId", jobId);

            String sliceParams = JsonUtils.getJsonValue(subnetInstanceReq, "additionalProperties");
            execution.setVariable("sliceParams", sliceParams);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in AllocateSliceSubnet.preProcessRequest " + ex.getMessage();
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

        String modelUuid = stringVariable(execution, "modelUuid");
        String jobId = stringVariable(execution, "jobId");
        String nsiId = stringVariable(execution, "nsiId");
        logger.debug("Generated new job for Service Instance serviceId:" + modelUuid + " jobId:" + jobId);

        ResourceOperationStatus initStatus = new ResourceOperationStatus();
        initStatus.setServiceId(nsiId); // set nsiId to this field
        initStatus.setOperationId(jobId); // set jobId to this field
        initStatus.setResourceTemplateUUID(modelUuid); // set modelUuid to this field
        initStatus.setOperType("ALLOCATE");
        // initStatus.setResourceInstanceID() // set nssiId to this field
        requestDBUtil.prepareInitResourceOperationStatus(execution, initStatus);

        logger.debug(prefix + "prepareInitOperationStatus Exit");
    }

    /**
     * return sync response
     */
    public void sendSyncResponse(DelegateExecution execution) {
        logger.debug(prefix + "sendSyncResponse Start");
        try {
            String jobId = stringVariable(execution, "jobId");
            String allocateSyncResponse =
                    "{\"jobId\":\"%s\",\"status\":\"processing\"}".formatted(jobId).replace(" ", "");

            logger.debug("sendSyncResponse to APIH:" + "\n" + allocateSyncResponse);
            sendWorkflowResponse(execution, 202, allocateSyncResponse);

            execution.setVariable("sentSyncResponse", true);
        } catch (Exception ex) {
            String msg = "Exception in sendSyncResponse:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "sendSyncResponse Exit");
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

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    public RequestDBUtil getRequestDBUtil() {
        return requestDBUtil;
    }

    public void setRequestDBUtil(RequestDBUtil requestDBUtil) {
        this.requestDBUtil = requestDBUtil;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new AllocateSliceSubnet().preProcessRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new AllocateSliceSubnet().sendSyncResponse(execution);
        }
    }

    public static final class PrepareInitOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new AllocateSliceSubnet().prepareInitOperationStatus(execution);
        }
    }
}
