/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 # Copyright (c) 2019, CMCC Technologies Co., Ltd.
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

import static org.apache.commons.lang3.StringUtils.isBlank;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.CommunicationServiceProfile;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Supports the DoCreateCommunicationService BPMN process. AlaCarte flow for 1702 ServiceInstance Create
 *
 */
public class DoCreateCommunicationService extends AbstractServiceTaskProcessor {
    private String prefix = "DCCS_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private AAIResourcesClient client = new AAIResourcesClient();

    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Logger logger = LoggerFactory.getLogger(DoCreateCommunicationService.class);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.trace("start preProcessRequest");
        execution.setVariable("prefix", prefix);
        String msg;
        try {
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            if (isBlank(serviceInstanceId)) {
                msg = "Input serviceInstanceId' is null";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
            if (isBlank(globalSubscriberId)) {
                msg = "Input globalSubscriberId' is null";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

            String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
            if (isBlank(subscriptionServiceType)) {
                msg = "Input subscriptionServiceType' is null";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit preProcessRequest");
    }

    /**
     * create communication service, generate S-NSSAI Id and communication service profile 1.create communication
     * service profile
     *
     */
    public void createCommunicationServiceProfile(DelegateExecution execution) {
        logger.trace("createCSandServiceProfile");
        String msg;
        String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
        try {
            // create communication service profile
            String profileId = UUID.randomUUID().toString();
            execution.setVariable("communicationProfileId", profileId);

            Map<?, ?> csInputMap = (Map<?, ?>) execution.getVariable("csInputMap");
            Integer latency = asInteger(csInputMap.get("latency"));
            Integer maxNumberOfUEs = asInteger(csInputMap.get("maxNumberofUEs"));
            Integer expDataRateDL = asInteger(csInputMap.get("expDataRateDL"));
            Integer expDataRateUL = asInteger(csInputMap.get("expDataRateUL"));
            String coverageArea = Objects.toString(csInputMap.get("coverageAreaTAList"), null);
            String uEMobilityLevel = Objects.toString(csInputMap.get("uEMobilityLevel"), null);
            String resourceSharingLevel = Objects.toString(csInputMap.get("resourceSharingLevel"), null);

            CommunicationServiceProfile csp = new CommunicationServiceProfile();
            csp.setProfileId(profileId);

            csp.setLatency(latency);
            csp.setMaxNumberOfUEs(maxNumberOfUEs);
            csp.setUeMobilityLevel(uEMobilityLevel);
            csp.setResourceSharingLevel(resourceSharingLevel);
            csp.setExpDataRateDL(expDataRateDL);
            csp.setExpDataRateUL(expDataRateUL);
            csp.setCoverageAreaList(coverageArea);

            execution.setVariable("communicationServiceInstanceProfile", csp);

            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType)
                    .serviceInstance(serviceInstanceId).communicationServiceProfile(profileId));
            client.create(uri, csp);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in createCSandServiceProfile " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("exit createCSandServiceProfile");
    }

    /**
     * create communication service, generate S-NSSAI Id 1.generate S-NSSAI Id 2.create communication service
     *
     */
    public void createCommunicationService(DelegateExecution execution) {
        logger.trace("create communication service");
        String msg;
        String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
        String csServiceType = Objects.toString(execution.getVariable("csServiceType"), null);
        try {
            // generate S-NSSAI Id and communication service profile
            String sNSSAI_id = generateNSSAI(serviceInstanceId, csServiceType);

            execution.setVariable("sNSSAI_id", sNSSAI_id);
            // create communication service
            String serviceInstanceName = Objects.toString(execution.getVariable("serviceInstanceName"), null);
            String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
            String aaiServiceRole = "communication-service";

            String oStatus = "processing";
            String uuiRequest = Objects.toString(execution.getVariable("uuiRequest"), null);
            String modelInvariantUuid = Objects.toString(execution.getVariable("modelInvariantUuid"), null);
            String modelUuid = Objects.toString(execution.getVariable("modelUuid"), null);
            String useInterval = Objects.toString(execution.getVariable("useInterval"), null);
            String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);

            // create service
            ServiceInstance csi = new ServiceInstance();
            csi.setServiceInstanceName(serviceInstanceName);
            csi.setServiceType(csServiceType);
            csi.setServiceRole(aaiServiceRole);
            csi.setOrchestrationStatus(oStatus);
            csi.setModelInvariantId(modelInvariantUuid);
            csi.setModelVersionId(modelUuid);
            csi.setInputParameters(uuiRequest);
            csi.setWorkloadContext(useInterval);
            csi.setEnvironmentContext(sNSSAI_id);

            // timestamp format YYYY-MM-DD hh:mm:ss
            csi.setCreatedAt(LocalDateTime.now().format(TIMESTAMP_FORMAT));

            execution.setVariable("communicationServiceInstance", csi);

            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                            .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));
            client.create(uri, csi);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in communication service " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("exit communication service");
    }

    private static String generateNSSAI(final String instanceId, String csServiceType) {
        int h, res;
        String nssai = null;
        res = (instanceId == null) ? 0 : (h = instanceId.hashCode()) ^ (h >>> 16);
        res = res >>> 8;
        if ("embb".equalsIgnoreCase(csServiceType)) {
            nssai = "01-" + String.format("%06x", res).toUpperCase();
        } else if ("urllc".equalsIgnoreCase(csServiceType)) {
            nssai = "02-" + String.format("%06x", res).toUpperCase();
        } else if ("miot".equalsIgnoreCase(csServiceType)) {
            nssai = "03-" + String.format("%06x", res).toUpperCase();
        }
        return nssai;
    }

    private static Integer asInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return Integer.valueOf(value.toString().trim());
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

    public AAIResourcesClient getClient() {
        return client;
    }

    public void setClient(AAIResourcesClient client) {
        this.client = client;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateCommunicationService().preProcessRequest(execution);
        }
    }

    public static final class CreateCommunicationServiceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateCommunicationService().createCommunicationServiceProfile(execution);
        }
    }

    public static final class CreateCommunicationService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateCommunicationService().createCommunicationService(execution);
        }
    }
}
