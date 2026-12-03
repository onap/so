/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020  Tech Mahindra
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

import org.apache.commons.collections.map.HashedMap;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.CatalogDbUtils;
import org.onap.so.bpmn.common.scripts.CatalogDbUtilsFactory;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.apache.commons.lang3.StringUtils.isBlank;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.onap.so.bpmn.common.scripts.OofUtils;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;

public class DoAllocateCoreNSSI extends AbstractServiceTaskProcessor {
    private String prefix = "DACNSSI_";
    private static final Logger logger = LoggerFactory.getLogger(DoAllocateCoreNSSI.class);
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private CatalogDbUtils catalogDbUtils = new CatalogDbUtilsFactory().create();
    private JsonUtils jsonUtil = new JsonUtils();
    private RequestDBUtil requestDBUtil = new RequestDBUtil();
    private static final ObjectMapper mapper = new ObjectMapper();
    private OofUtils oofUtils = new OofUtils(this);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreNSSI ::: preProcessRequest ****");
        execution.setVariable("prefix", prefix);
        // The workflow receives the slice profile in the parent request.
        String sliceProfile =
                jsonUtil.getJsonValue(Objects.toString(execution.getVariable("sliceParams"), null), "sliceProfile");
        if (isBlank(sliceProfile)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Slice Profile is null");
        } else {
            execution.setVariable("sliceProfile", sliceProfile);
        }
        String coreServiceInstanceId = UUID.randomUUID().toString();
        execution.setVariable("coreServiceInstanceId", coreServiceInstanceId);
        logger.debug(prefix + " **** Exit DoAllocateCoreNSSI ::: preProcessRequest ****");
    }

    public void getNSSTName(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreNSSI ::: getNSSTName ****");
        String nsstModelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
        try {
            String json = catalogDbUtils.getServiceResourcesByServiceModelInvariantUuidString(execution,
                    nsstModelInvariantUuid);
            logger.debug("***** JSON Response is: " + json);
            String nsstName = Objects.toString(jsonUtil.getJsonValue(json, "serviceResources.modelInfo.modelName"), "");
            List<String> serviceProxyList =
                    jsonUtil.StringArrayToList(jsonUtil.getJsonValue(json, "serviceResources.serviceProxy"));
            String networkServiceModelInfo = serviceProxyList.get(0);
            execution.setVariable("networkServiceModelInfo", networkServiceModelInfo);
            logger.debug("***** nsstName is: " + nsstName);
            execution.setVariable("nsstName", nsstName);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + " **** Exit DoAllocateCoreNSSI ::: getNSSTName ****");
    }

    public void prepareOOFRequest(DelegateExecution execution) throws IOException {
        logger.debug(prefix + " **** Enter DoAllocateCoreNSSI ::: prepareOOFRequest ****");
        // API Path
        String apiPath = "/api/oof/selection/nssi/v1";
        logger.debug("API path for DoAllocateCoreNSSI: " + apiPath);
        execution.setVariable("NSSI_apiPath", apiPath);
        // Setting correlator as requestId
        String requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
        execution.setVariable("NSSI_correlator", requestId);
        // Setting messageType for all Core slice as cn
        String messageType = "cn";
        execution.setVariable("NSSI_messageType", messageType);
        String timeout = "PT30M";
        execution.setVariable("NSSI_timeout", timeout);
        Map<String, Object> profileInfo =
                mapper.readValue(Objects.toString(execution.getVariable("sliceProfile"), null),
                        new TypeReference<Map<String, Object>>() {});
        String nsstModelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        String nsstModelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
        String nsstName = Objects.toString(execution.getVariable("nsstName"), null);
        String oofRequest = oofUtils.buildSelectNSSIRequest(requestId, messageType, nsstModelUuid,
                nsstModelInvariantUuid, nsstName, profileInfo);
        logger.debug("**** OOfRequest for Core Slice: " + oofRequest);
        execution.setVariable("NSSI_oofRequest", oofRequest);
        logger.debug(prefix + " **** Exit DoAllocateCoreNSSI ::: prepareOOFRequest ****");
    }

    public void processOOFAsyncResponse(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreNSSI ::: processOOFAsyncResponse ****");
        String OOFResponse = Objects.toString(execution.getVariable("NSSI_asyncCallbackResponse"), null);
        String requestStatus = jsonUtil.getJsonValue(OOFResponse, "requestStatus");
        logger.debug("NSSI OOFResponse is: " + OOFResponse);
        execution.setVariable("OOFResponse", OOFResponse);
        String solutions = "";
        if ("completed".equals(requestStatus)) {
            List<String> solutionsList = jsonUtil.StringArrayToList(jsonUtil.getJsonValue(OOFResponse, "solutions"));
            if (solutionsList != null && !solutionsList.isEmpty()) {
                solutions = solutionsList.get(0);
            }
        } else {
            String statusMessage = jsonUtil.getJsonValue(OOFResponse, "statusMessage");
            logger.error("received failed status from oof " + statusMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Received a failed Async Response from OOF : " + statusMessage);
        }
        execution.setVariable("solutions", solutions);
        logger.debug(prefix + " **** Exit DoAllocateCoreNSSI ::: processOOFAsyncResponse ****");
    }

    public void prepareFailedOperationStatusUpdate(DelegateExecution execution) {
        logger.debug(prefix + " **** Enter DoAllocateCoreNSSI ::: prepareFailedOperationStatusUpdate ****");
        String serviceId = Objects.toString(execution.getVariable("nsiId"), null);
        String jobId = Objects.toString(execution.getVariable("jobId"), null);
        String nsiId = Objects.toString(execution.getVariable("nsiId"), null);
        String operationType = "ALLOCATE";
        logger.debug("serviceId: " + serviceId + " jobId: " + jobId + " nsiId: " + nsiId + " operationType: "
                + operationType);
        String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
        ResourceOperationStatus resourceOperationStatus = new ResourceOperationStatus();
        resourceOperationStatus.setServiceId(serviceId);
        resourceOperationStatus.setJobId(jobId);
        resourceOperationStatus.setOperationId(jobId);
        resourceOperationStatus.setResourceTemplateUUID(modelUuid);
        resourceOperationStatus.setOperType(operationType);
        resourceOperationStatus.setProgress("0");
        resourceOperationStatus.setStatus("failed");
        resourceOperationStatus.setStatusDescription("Core NSSI Allocate Failed");
        requestDBUtil.prepareUpdateResourceOperationStatus(execution, resourceOperationStatus);
        logger.debug(prefix + " **** Exit DoAllocateCoreNSSI ::: prepareFailedOperationStatusUpdate ****");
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

    public CatalogDbUtils getCatalogDbUtils() {
        return catalogDbUtils;
    }

    public void setCatalogDbUtils(CatalogDbUtils catalogDbUtils) {
        this.catalogDbUtils = catalogDbUtils;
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

    public OofUtils getOofUtils() {
        return oofUtils;
    }

    public void setOofUtils(OofUtils oofUtils) {
        this.oofUtils = oofUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreNSSI().preProcessRequest(execution);
        }
    }

    public static final class GetNSSTName implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreNSSI().getNSSTName(execution);
        }
    }

    public static final class PrepareOOFRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoAllocateCoreNSSI().prepareOOFRequest(execution);
        }
    }

    public static final class ProcessOOFAsyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreNSSI().processOOFAsyncResponse(execution);
        }
    }

    public static final class PrepareFailedOperationStatusUpdate implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateCoreNSSI().prepareFailedOperationStatusUpdate(execution);
        }
    }
}
