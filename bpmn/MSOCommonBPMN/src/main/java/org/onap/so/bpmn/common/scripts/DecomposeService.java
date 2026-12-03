/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.bpmn.common.scripts;

import static org.apache.commons.lang3.StringUtils.isNotEmpty;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONObject;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.json.DecomposeJsonUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DecomposeService extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DecomposeService.class);
    private static final String MODEL_INVARIANT_ID = "DDS_serviceModelInvariantId";
    private static final String MODEL_UUID = "DDS_serviceModelUuid";
    private static final String MODEL_VERSION = "DDS_modelVersion";
    private static final String CATALOG_RESPONSE = "DDS_catalogDbResponse";
    private static final String CATALOG_VERSION = "v2";

    // Groovy property lookup is case-sensitive for the legacy Prefix property.
    private String Prefix = "DDS_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private CatalogDbUtils catalogDbUtils = new CatalogDbUtilsFactory().create();
    private JsonUtils jsonUtils = new JsonUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.trace("preProcessRequest of DecomposeService");
        setBasicDBAuthHeader(execution, execution.getVariable("isDebugLogEnabled"));
        try {
            execution.setVariable("prefix", Prefix);
            String modelInfo = Objects.toString(execution.getVariable("serviceModelInfo"), null);
            String invariantId = null;
            if (JsonUtils.jsonElementExist(modelInfo, "modelInvariantUuid")) {
                invariantId = JsonUtils.getJsonValue(modelInfo, "modelInvariantUuid");
            } else if (JsonUtils.jsonElementExist(modelInfo, "modelInvariantId")) {
                invariantId = JsonUtils.getJsonValue(modelInfo, "modelInvariantId");
            }
            execution.setVariable(MODEL_INVARIANT_ID, invariantId);
            execution.setVariable(MODEL_UUID, JsonUtils.getJsonValue(modelInfo, "modelUuid"));
            execution.setVariable(MODEL_VERSION, JsonUtils.getJsonValue(modelInfo, "modelVersion"));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            fail(execution, "preProcessRequest", ex);
        }
        logger.trace("Exit preProcessRequest of DecomposeService");
    }

    public void queryCatalogDb(DelegateExecution execution) {
        logger.trace("queryCatalogDB of DecomposeService");
        try {
            String invariantId = Objects.toString(execution.getVariable(MODEL_INVARIANT_ID), null);
            String modelUuid = Objects.toString(execution.getVariable(MODEL_UUID), null);
            String modelVersion = Objects.toString(execution.getVariable(MODEL_VERSION), null);
            logger.debug("serviceModelInvariantId: {}", invariantId);
            logger.debug("modelVersion: {}", modelVersion);

            JSONObject response;
            if (isNotEmpty(modelUuid)) {
                response = catalogDbUtils.getServiceResourcesByServiceModelUuid(execution, modelUuid, CATALOG_VERSION);
            } else if (isNotEmpty(modelVersion)) {
                response = catalogDbUtils.getServiceResourcesByServiceModelInvariantUuidAndServiceModelVersion(
                        execution, invariantId, modelVersion, CATALOG_VERSION);
            } else {
                response = catalogDbUtils.getServiceResourcesByServiceModelInvariantUuid(execution, invariantId,
                        CATALOG_VERSION);
            }

            String responseBody = Objects.toString(response, null);
            if (responseBody == null || "null".equalsIgnoreCase(responseBody)) {
                String message = "No data found in Catalog DB";
                logger.debug(message);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
            }

            execution.setVariable(CATALOG_RESPONSE, responseBody);
            logger.debug("catalog DB response string: {}", responseBody);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            fail(execution, "queryCatalogDb", ex);
        }
        logger.trace("Exit queryCatalogDb of DecomposeService");
    }

    public void actuallyDecomposeService(DelegateExecution execution) {
        logger.trace("actuallyDecomposeService of DecomposeService");
        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            String responseBody = Objects.toString(execution.getVariable(CATALOG_RESPONSE), null);
            ServiceDecomposition decomposition =
                    DecomposeJsonUtil.jsonToServiceDecomposition(responseBody, serviceInstanceId);
            execution.setVariable("serviceDecomposition", decomposition);
            String decompositionJson = decomposition.toJsonString();
            execution.setVariable("serviceDecompositionString", decompositionJson);
            logger.debug("service decomposition: {}", decompositionJson);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            fail(execution, "actuallyDecomposeService", ex);
        }
        logger.trace("Exit actuallyDecomposeService of DecomposeService");
    }

    private void fail(DelegateExecution execution, String operation, Exception ex) {
        String message = "Exception in " + operation + " " + ex.getMessage();
        logger.debug(message);
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
    }

    public String getPrefix() {
        return Prefix;
    }

    public void setPrefix(String prefix) {
        this.Prefix = prefix;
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

    public JsonUtils getJsonUtils() {
        return jsonUtils;
    }

    public void setJsonUtils(JsonUtils jsonUtils) {
        this.jsonUtils = jsonUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DecomposeService().preProcessRequest(execution);
        }
    }

    public static final class QueryCatalogDb implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DecomposeService().queryCatalogDb(execution);
        }
    }

    public static final class DecomposeServiceModel implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DecomposeService().actuallyDecomposeService(execution);
        }
    }

    public static final class ProcessJavaError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().processJavaException(execution);
        }
    }
}
