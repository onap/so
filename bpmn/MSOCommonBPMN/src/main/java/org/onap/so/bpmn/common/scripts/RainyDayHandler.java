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

import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.policy.PolicyClient;
import org.onap.so.client.policy.PolicyClientImpl;
import org.onap.so.client.policy.entities.DictionaryData;
import org.onap.so.client.policy.entities.PolicyDecision;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RainyDayHandler extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(RainyDayHandler.class);
    private static final String DEFAULT_TREATMENTS = "rollback, skip, manual, abort";
    private static final String ABORT = "Abort";

    // Keep the properties exposed by the previous Groovy class for already-deployed definitions.
    private String prefix = "RDH_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtils = new JsonUtils();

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

    public JsonUtils getJsonUtils() {
        return jsonUtils;
    }

    public void setJsonUtils(JsonUtils jsonUtils) {
        this.jsonUtils = jsonUtils;
    }

    public void preProcessRequest(DelegateExecution execution) {
        logger.trace("preProcessRequest of RainyDayHandler");
        try {
            execution.setVariable("prefix", prefix);
            logger.debug("msoRequestId is: {}", execution.getVariable("msoRequestId"));
            logger.debug("serviceType is: {}", execution.getVariable("serviceType"));
            logger.debug("vnfType is: {}", execution.getVariable("vnfType"));
            logger.debug("currentActivity is: {}", execution.getVariable("currentActivity"));
            logger.debug("workStep is: {}", execution.getVariable("workStep"));
            logger.debug("failedActivity is: {}", execution.getVariable("failedActivity"));
            logger.debug("errorCode is: {}", execution.getVariable("errorCode"));
            logger.debug("errorText is: {}", execution.getVariable("errorText"));

            String disposition = UrnPropertiesReader.getVariable("policy.default.disposition", execution);
            logger.debug("defaultPolicyDisposition is: {}", disposition);
            execution.setVariable("defaultPolicyDisposition", disposition);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception failure) {
            String message = "Exception in preProcessRequest " + failure.getMessage();
            logger.debug(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
        logger.trace("Exit preProcessRequest of RainyDayHandler");
    }

    public void queryPolicy(DelegateExecution execution) {
        logger.trace("queryPolicy of RainyDayHandler");
        try {
            String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
            String vnfType = Objects.toString(execution.getVariable("vnfType"), null);
            Object errorCode = execution.getVariable("errorCode");
            Object bbId = execution.getVariable("currentActivity");
            Object workStep = execution.getVariable("workStep");
            String defaultDisposition = Objects.toString(execution.getVariable("defaultPolicyDisposition"), null);

            String disposition;
            if (defaultDisposition != null && !defaultDisposition.isEmpty()) {
                logger.debug("Using configured default disposition {} and treatments {}", defaultDisposition,
                        DEFAULT_TREATMENTS);
                disposition = defaultDisposition;
                execution.setVariable("validResponses", DEFAULT_TREATMENTS);
            } else {
                disposition = decideDisposition(execution, serviceType, vnfType, bbId, workStep, errorCode);
            }
            execution.setVariable("handlingCode", disposition);
            logger.debug("Disposition: {}", disposition);
        } catch (BpmnError error) {
            logger.debug("BPMN exception: {}", error.getMessage());
            throw error;
        } catch (Exception failure) {
            logger.debug("Exception in queryPolicy {}", failure.getMessage());
        }
        logger.trace("Exit queryPolicy of RainyDayHandler");
    }

    private String decideDisposition(DelegateExecution execution, String serviceType, String vnfType, Object bbId,
            Object workStep, Object errorCode) {
        PolicyDecision decision = null;
        try {
            PolicyClient client = new PolicyClientImpl();
            // Older workflows can supply Groovy strings for these policy arguments.
            String buildingBlock = Objects.toString((CharSequence) bbId, null);
            String step = Objects.toString((CharSequence) workStep, null);
            String code = Objects.toString((CharSequence) errorCode, null);
            decision = client.getDecision(serviceType, vnfType, buildingBlock, step, code);
            DictionaryData dictionary = client.getAllowedTreatments(buildingBlock, step);
            String treatments = dictionary.getTreatments().getString();
            execution.setVariable("validResponses", treatments == null ? null : treatments.toLowerCase());
        } catch (Exception failure) {
            logger.debug("Exception in queryPolicy {}", failure.getMessage());
        }
        return decision == null ? ABORT : Objects.toString(decision.getDetails(), ABORT);
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new RainyDayHandler().preProcessRequest(execution);
        }
    }

    public static final class QueryPolicy implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new RainyDayHandler().queryPolicy(execution);
        }
    }

    public static final class ProcessJavaError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().processJavaException(execution);
        }
    }
}
