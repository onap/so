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

public class ActivateSliceSubnet extends AbstractServiceTaskProcessor {
    private String prefix = "ActivateSliceSubnet_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private AnNssmfUtils anNssmfUtils = new AnNssmfUtils();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();

    private static final Logger logger = LoggerFactory.getLogger(ActivateSliceSubnet.class);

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

            // subscriberInfo
            String globalSubscriberId = JsonUtils.getJsonValue(subnetInstanceReq, "globalSubscriberId");
            if (isBlank(globalSubscriberId)) {
                msg = "Input globalSubscriberId' is null";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("globalSubscriberId", globalSubscriberId);
            }

            // NSSI ID
            String serviceInstanceID = JsonUtils.getJsonValue(subnetInstanceReq, "serviceInstanceID");
            if (isBlank(serviceInstanceID)) {
                msg = "Input serviceInstanceID is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("serviceInstanceID", serviceInstanceID);
            }
            String nsiId = JsonUtils.getJsonValue(subnetInstanceReq, "additionalProperties.nsiId");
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
                execution.setVariable("networkType", networkType.toUpperCase());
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

            // operationType = deactivateInstance/activateInstance
            String operationType = stringVariable(execution, "requestAction");
            if (isBlank(operationType)) {
                msg = "Input operationType is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("operationType", operationType);
            }

            String jobId = UUID.randomUUID().toString();
            execution.setVariable("jobId", jobId);

            String sliceParams = JsonUtils.getJsonValue(subnetInstanceReq, "additionalProperties");
            execution.setVariable("sliceParams", sliceParams);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in ActivateSliceSubnet.preProcessRequest " + ex.getMessage();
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

        String nssiId = stringVariable(execution, "serviceInstanceID");
        String jobId = stringVariable(execution, "jobId");
        String nsiId = stringVariable(execution, "nsiId");
        String operationType = stringVariable(execution, "operationType");
        String modelUuid = anNssmfUtils.getModelUuid(execution, nssiId);
        logger.debug("Generated new job for Service Instance serviceId:" + nsiId + " jobId:" + jobId);

        ResourceOperationStatus initStatus = new ResourceOperationStatus();

        initStatus.setServiceId(nsiId);
        initStatus.setOperationId(jobId);
        initStatus.setResourceTemplateUUID(modelUuid);
        initStatus.setResourceInstanceID(nssiId);
        initStatus.setOperType(operationType);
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
            String activateSyncResponse =
                    "{\"jobId\":\"%s\",\"status\":\"processing\"}".formatted(jobId).replace(" ", "");

            logger.debug("sendSyncResponse to APIH:" + "\n" + activateSyncResponse);
            sendWorkflowResponse(execution, 202, activateSyncResponse);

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

    public AnNssmfUtils getAnNssmfUtils() {
        return anNssmfUtils;
    }

    public void setAnNssmfUtils(AnNssmfUtils anNssmfUtils) {
        this.anNssmfUtils = anNssmfUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateSliceSubnet().preProcessRequest(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateSliceSubnet().sendSyncResponse(execution);
        }
    }

    public static final class PrepareInitOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ActivateSliceSubnet().prepareInitOperationStatus(execution);
        }
    }
}
