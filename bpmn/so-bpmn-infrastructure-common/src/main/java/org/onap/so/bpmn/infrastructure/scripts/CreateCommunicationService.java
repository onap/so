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

import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.bpmn.core.xml.XmlTool;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.LinkedHashMap;
import java.math.BigDecimal;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import org.json.JSONObject;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.RequestDBUtil;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.ServiceInfo;
import org.onap.so.bpmn.core.domain.ServiceProxy;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.db.request.beans.OperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriUtils;
import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * This groovy class supports the <class>DoCreateCommunicationService.bpmn</class> process. AlaCarte flow for 1702
 * ServiceInstance Create
 *
 */
public class CreateCommunicationService extends AbstractServiceTaskProcessor {

    private String prefix = "CCS_";

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private RequestDBUtil requestDBUtil = new RequestDBUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private AAIResourcesClient client = getAAIClient();

    private static final ObjectReader REQUEST_READER =
            new ObjectMapper().readerFor(new TypeReference<Map<String, Object>>() {})
                    .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    private static final Logger logger = LoggerFactory.getLogger(CreateCommunicationService.class);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        logger.debug(prefix + "preProcessRequest Start");
        execution.setVariable("prefix", prefix);
        execution.setVariable("startTime", System.currentTimeMillis());
        String msg;
        // execution.setVariable("bpmnRequest", InputString)
        try {
            // get request input
            String siRequest = stringVariable(execution, "bpmnRequest");
            logger.debug(siRequest);

            // String requestId = stringVariable(execution, "mso-request-id")
            String requestId = stringVariable(execution, "mso-request-id");
            execution.setVariable("msoRequestId", requestId);
            logger.debug("Input Request:" + siRequest + " reqId:" + requestId);

            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            if (isBlank(serviceInstanceId)) {
                serviceInstanceId = UUID.randomUUID().toString();
            }
            logger.debug("Generated new Service Instance:" + serviceInstanceId);
            serviceInstanceId = UriUtils.encode(serviceInstanceId, "UTF-8");
            execution.setVariable("serviceInstanceId", serviceInstanceId);

            // subscriberInfo
            String globalSubscriberId =
                    JsonUtils.getJsonValue(siRequest, "requestDetails.subscriberInfo.globalSubscriberId");
            if (isBlank(globalSubscriberId)) {
                msg = "Input globalSubscriberId' is null";
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("globalSubscriberId", globalSubscriberId);
            }

            // requestInfo
            execution.setVariable("source", JsonUtils.getJsonValue(siRequest, "requestDetails.requestInfo.source"));
            execution.setVariable("serviceInstanceName",
                    JsonUtils.getJsonValue(siRequest, "requestDetails.requestInfo.instanceName"));
            execution.setVariable("disableRollback",
                    JsonUtils.getJsonValue(siRequest, "requestDetails.requestInfo.suppressRollback"));
            String productFamilyId = JsonUtils.getJsonValue(siRequest, "requestDetails.requestInfo.productFamilyId");
            if (isBlank(productFamilyId)) {
                msg = "Input productFamilyId is null";
                logger.debug(msg);
                // exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg)
            } else {
                execution.setVariable("productFamilyId", productFamilyId);
            }

            // modelInfo
            String serviceModelInfo = JsonUtils.getJsonValue(siRequest, "requestDetails.modelInfo");
            if (isBlank(serviceModelInfo)) {
                msg = "Input serviceModelInfo is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                execution.setVariable("csServiceModelInfo", serviceModelInfo);
            }

            logger.debug("modelInfo: " + serviceModelInfo);

            // requestParameters, subscriptionServiceType is 5G
            String subscriptionServiceType =
                    JsonUtils.getJsonValue(siRequest, "requestDetails.requestParameters.subscriptionServiceType");
            if (isBlank(subscriptionServiceType)) {
                msg = "Input subscriptionServiceType is null";
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            } else {
                // todo: in create e2e interface, this value is write "MOG", so write it as "5G"
                execution.setVariable("subscriptionServiceType", "5G");
            }

            /*
             * Extracting User Parameters from incoming Request and converting into a Map
             */
            Map<String, Object> request = REQUEST_READER.readValue(siRequest);
            Map<String, Object> inputMap = getUserParameters(request);

            logger.debug("User Input Parameters map: " + inputMap.toString());
            execution.setVariable("serviceInputParams", inputMap);
            execution.setVariable("uuiRequest", inputMap.get("UUIRequest"));
            execution.setVariable("isAllNSMFFinished", "false");
            String operationId = UUID.randomUUID().toString();
            execution.setVariable("operationId", operationId);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in CreateCommunicationService.preProcessRequest " + ex.getMessage();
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

        String serviceId = stringVariable(execution, "serviceInstanceId");
        // operationId is generated
        String operationId = stringVariable(execution, "operationId");
        logger.debug(
                "Generated new operation for Service Instance serviceId:" + serviceId + " operationId:" + operationId);

        OperationStatus initStatus = new OperationStatus();
        initStatus.setServiceId(serviceId);
        initStatus.setOperationId(operationId);
        initStatus.setOperation("CREATE");
        initStatus.setUserId(stringVariable(execution, "globalSubscriberId"));
        initStatus.setResult("processing");
        initStatus.setProgress("0");
        initStatus.setReason("");
        initStatus.setOperationContent("communication service create operation start");

        requestDBUtil.prepareUpdateOperationStatus(execution, initStatus);

        logger.debug(prefix + "prepareInitOperationStatus Exit");
    }

    /**
     * return sync response
     */
    public void sendSyncResponse(DelegateExecution execution) {
        logger.debug(prefix + "sendSyncResponse Start");
        try {
            String operationId = stringVariable(execution, "operationId");
            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            String createServiceRestRequest = ("\n" + "                    {\n"
                    + "                        \"service\": {\n" + "                            \"serviceId\":\"%s\",\n"
                    + "                            \"operationId\":\"%s\"\n" + "                        }\n"
                    + "                    }\n" + "                    ").formatted(serviceInstanceId, operationId)
                            .trim().replaceAll(" ", "");

            logger.debug("sendSyncResponse to APIH:" + "\n" + createServiceRestRequest);
            sendWorkflowResponse(execution, 202, createServiceRestRequest);

            execution.setVariable("sentSyncResponse", true);
        } catch (Exception ex) {
            String msg = "Exceptuion in sendSyncResponse:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "sendSyncResponse Exit");
    }

    /**
     * query e2e service
     *
     * @param execution
     */
    public void prepareDoComposeE2E(DelegateExecution execution) {
        logger.debug(prefix + "prepareDoComposeE2E Start");
        try {
            ServiceDecomposition serviceDecomposition =
                    (ServiceDecomposition) execution.getVariable("csServiceDecomposition");

            logger.debug("serviceDecomposition is:" + serviceDecomposition.toJsonString());

            List<ServiceProxy> serviceProxies = serviceDecomposition.getServiceProxy();
            String sourceModelUuid = serviceProxies.get(0).getSourceModelUuid();

            JSONObject queryJson = new JSONObject();
            queryJson.put("modelUuid", sourceModelUuid);

            execution.setVariable("e2eServiceModelInfo", queryJson.toString());
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in CreateCommunicationService.prepareDoComposeE2E. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.debug(prefix + "prepareDoComposeE2E Exit");
    }

    /**
     * parse communication service params from request
     *
     * @param execution
     */
    public void parseCSParamsFromReq(DelegateExecution execution) {
        logger.debug(prefix + "parseCSParamsFromReq Start");
        try {
            // 1. CMS info

            String modelInfo = stringVariable(execution, "csServiceModelInfo");
            String modelInvariantUuid = JsonUtils.getJsonValue(modelInfo, "modelInvariantUuid");
            String modelUuid = JsonUtils.getJsonValue(modelInfo, "modelUuid");

            // String modelInvariantUuid = stringVariable(execution, "modelInvariantId")
            // String modelUuid = stringVariable(execution, "modelUuid")
            String uuiRequest = stringVariable(execution, "uuiRequest");
            String useInterval = JsonUtils.getJsonValue(uuiRequest, "service.parameters.requestInputs.useInterval");
            String csServiceName = JsonUtils.getJsonValue(uuiRequest, "service.name");
            String csServiceDescription = JsonUtils.getJsonValue(uuiRequest, "service.description");

            execution.setVariable("modelInvariantUuid", modelInvariantUuid);
            execution.setVariable("modelUuid", modelUuid);
            execution.setVariable("useInterval", useInterval);
            execution.setVariable("csServiceName", csServiceName);
            execution.setVariable("csServiceDescription", csServiceDescription);

            // 2. profile info
            Integer expDataRateDL =
                    toInteger(JsonUtils.getJsonValue(uuiRequest, "service.parameters.requestInputs.expDataRateDL"));
            Integer expDataRateUL =
                    toInteger(JsonUtils.getJsonValue(uuiRequest, "service.parameters.requestInputs.expDataRateUL"));
            Integer latency = toInteger(JsonUtils.getJsonValue(uuiRequest, "service.parameters.requestInputs.latency"));
            Integer maxNumberOfUEs =
                    toInteger(JsonUtils.getJsonValue(uuiRequest, "service.parameters.requestInputs.maxNumberofUEs"));
            String uEMobilityLevel =
                    JsonUtils.getJsonValue(uuiRequest, "service.parameters.requestInputs.uEMobilityLevel");
            String resourceSharingLevel =
                    JsonUtils.getJsonValue(uuiRequest, "service.parameters.requestInputs.resourceSharingLevel");
            String coverageArea =
                    JsonUtils.getJsonValue(uuiRequest, "service.parameters.requestInputs.coverageAreaList");

            // from template construct input map
            // String cstTemplate = stringVariable(execution, "cstTemplate")
            ServiceDecomposition csServiceDecomposition =
                    (ServiceDecomposition) execution.getVariable("csServiceDecomposition");
            // String csServiceType = JsonUtils.getJsonValue(cstTemplate, "serviceResources.serviceType")
            String csServiceType = csServiceDecomposition.getServiceType();
            execution.setVariable("csServiceType", csServiceType);

            // String cstTemplateInfo = JsonUtils.getJsonValue(cstTemplate, "serviceResources.serviceInfo.serviceInput")
            ServiceInfo csServiceInfo = csServiceDecomposition.getServiceInfo();
            String cstTemplateInfo = csServiceInfo.getServiceProperties();

            List<String> csInputs = jsonUtil.StringArrayToList(cstTemplateInfo);

            Map<String, Object> csInputMap = new HashMap<>();
            for (String csInput : csInputs) {
                String key = JsonUtils.getJsonValue(csInput, "name");
                String value = JsonUtils.getJsonValue(csInput, "default");
                csInputMap.put(key, getDefaultPropertiesByType(value, key));
            }
            csInputMap.put("expDataRateDL", expDataRateDL);
            csInputMap.put("expDataRateUL", expDataRateUL);
            csInputMap.put("latency", latency);
            csInputMap.put("maxNumberofUEs", maxNumberOfUEs);
            csInputMap.put("uEMobilityLevel", uEMobilityLevel);
            csInputMap.put("resourceSharingLevel", resourceSharingLevel);
            csInputMap.put("coverageAreaTAList", coverageArea);
            csInputMap.put("useInterval", useInterval);

            execution.setVariable("csInputMap", csInputMap);
            logger.debug(prefix + "csInputMap is = " + csInputMap.toString());
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in CreateCommunicationService.parseCSParamsFromReq. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "parseCSParamsFromReq Exit");
    }

    /**
     * get E2EST id through CST id and change communication profile to E2E service profile 1. get E2EST id from cst 1.1
     * source service id 1.2 source service 1.3 source service input, init e2e profile
     */
    public void generateE2EServiceProfile(DelegateExecution execution) {
        logger.debug(prefix + "generateE2EServiceProfile Start");
        try {
            ServiceDecomposition e2eServiceDecomposition =
                    (ServiceDecomposition) execution.getVariable("e2eServiceDecomposition");
            String e2estTemplateInfo = e2eServiceDecomposition.getServiceInfo().getServiceProperties();

            List<String> e2eInputs = jsonUtil.StringArrayToList(e2estTemplateInfo);

            Map<?, ?> csInputMap = (Map<?, ?>) execution.getVariable("csInputMap");
            Map<String, Object> e2eInputMap = new HashMap<>();

            for (String e2eInput : e2eInputs) {
                String key = JsonUtils.getJsonValue(e2eInput, "name");
                String type = JsonUtils.getJsonValue(e2eInput, "type");
                Object value;
                if (csInputMap.containsKey(key)) {
                    value = csInputMap.get(key);
                } else {
                    value = JsonUtils.getJsonValue(e2eInput, "default");

                }
                e2eInputMap.put(key, getDefaultPropertiesByType(value, type));
            }

            // TODO temp solution
            e2eInputMap.put("sNSSAI", execution.getVariable("sNSSAI_id"));
            e2eInputMap.put("sST", execution.getVariable("csServiceType"));

            Integer activityFactor = Integer.parseInt(e2eInputMap.get("activityFactor").toString());
            Integer random = new Random().nextInt(5) + 2;
            Integer dLThptPerUE = Integer.parseInt(csInputMap.get("expDataRateDL").toString());
            Integer uLThptPerUE = Integer.parseInt(csInputMap.get("expDataRateUL").toString());
            Integer maxNumberofUEs = Integer.parseInt(e2eInputMap.get("maxNumberofUEs").toString());
            Integer dLThptPerSlice = dLThptPerUE * maxNumberofUEs * activityFactor * random;
            Integer uLThptPerSlice = uLThptPerUE * maxNumberofUEs * activityFactor * random;
            Integer maxNumberofConns = maxNumberofUEs * activityFactor * 3;

            e2eInputMap.put("jitter", 10);
            e2eInputMap.put("dLThptPerUE", dLThptPerUE);
            e2eInputMap.put("uLThptPerUE", uLThptPerUE);
            e2eInputMap.put("dLThptPerSlice", dLThptPerSlice);
            e2eInputMap.put("uLThptPerSlice", uLThptPerSlice);
            e2eInputMap.put("maxNumberofConns", maxNumberofConns);
            // TODO temp solution - service to slice profile mapping
            e2eInputMap.put("expDataRateDL", dLThptPerSlice);
            e2eInputMap.put("expDataRateUL", uLThptPerSlice);
            e2eInputMap.put("maxNumberofPDUSession", maxNumberofConns);

            execution.setVariable("e2eInputMap", e2eInputMap);
            execution.setVariable("e2eServiceType", e2eServiceDecomposition.getServiceType());
            execution.setVariable("e2eModelInvariantUuid",
                    e2eServiceDecomposition.getModelInfo().getModelInvariantUuid());
            execution.setVariable("e2eModelUuid", e2eServiceDecomposition.getModelInfo().getModelUuid());
            logger.debug(prefix + "e2eInputMap is = " + e2eInputMap.toString());
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in DoCreateE2EServiceInstance.createRelationShipInAAI. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.debug(prefix + "generateE2EServiceProfile Exit");
    }

    public static Object getDefaultPropertiesByType(Object value, String type) {

        Object defaultValue;
        switch (Objects.toString(type, "")) {
            case "string":
                defaultValue = "";
                break;
            case "integer":
                defaultValue = 0;
                break;
            case "float":
                defaultValue = new BigDecimal("0.0");
                break;
            default:
                defaultValue = null;
                break;
        }
        return StringUtils.isEmpty(value) ? defaultValue : value;
    }

    /**
     * call createE2EService get operation id, created/processing
     */
    public Object preRequestSend2NSMF(DelegateExecution execution) {
        logger.debug(prefix + "preRequestSend2NSMF Start");
        try {

            // String NSMF_endpoint = "/onap/so/infra/e2eServiceInstances/v3"
            String NSMF_endpoint = UrnPropertiesReader.getVariable("mso.infra.endpoint.url", execution);
            String url = NSMF_endpoint + "/e2eServiceInstances/v3";
            execution.setVariable("NSMF_endpoint", url);
            // get from model catalog inputs
            String payload = ("\n" + "                {\n" + "                    \"service\":{\n"
                    + "                        \"name\": \"%s\",\n"
                    + "                        \"description\": \"e2eService of %s\",\n"
                    + "                        \"serviceInvariantUuid\": \"%s\",\n"
                    + "                        \"serviceUuid\": \"%s\",\n"
                    + "                        \"globalSubscriberId\": \"%s\",\n"
                    + "                        \"serviceType\": \"%s\",\n"
                    + "                        \"parameters\":{\n"
                    + "                            \"requestInputs\": %s\n" + "                        }\n"
                    + "                    }\n" + "                }\n" + "            ").formatted(
                            execution.getVariable("csServiceName"), execution.getVariable("modelUuid"),
                            execution.getVariable("e2eModelInvariantUuid"), execution.getVariable("e2eModelUuid"),
                            execution.getVariable("globalSubscriberId"),
                            execution.getVariable("subscriptionServiceType"),
                            jsonObjectVariable(execution, "e2eInputMap"));
            execution.setVariable("CSMF_NSMFRequest", payload.replaceAll("\\s+", ""));
            logger.debug(prefix + "Sent to NSMF Request = " + payload);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in CreateCommunicationService.preRequestSend2NSMF. " + ex.getMessage();
            logger.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }

        logger.debug(prefix + "preRequestSend2NSMF Exit");
        return null;
    }

    public void processNSMFResponse(DelegateExecution execution) {
        logger.debug(prefix + "processNSMFResponse Start");
        // oof
        try {
            Integer nsmfResponseCode = responseCode(execution);
            if (nsmfResponseCode != null && nsmfResponseCode >= 200 && nsmfResponseCode < 400) {
                String CSMF_NSMFResponse = stringVariable(execution, "CSMF_NSMFResponse");
                String e2eServiceInstanceId = JsonUtils.getJsonValue(CSMF_NSMFResponse, "service.serviceId");
                String e2eOperationId = JsonUtils.getJsonValue(CSMF_NSMFResponse, "service.operationId");

                execution.setVariable("e2eServiceInstanceId", e2eServiceInstanceId);
                execution.setVariable("e2eOperationId", e2eOperationId);
                execution.setVariable("ProcessNsmfSuccess", "OK");
            } else {
                execution.setVariable("ProcessNsmfSuccess", "ERROR");
                execution.setVariable("operationStatus", "error");
                execution.setVariable("operationContent",
                        "communication service create operation error: nsmf response fail");
                execution.setVariable("orchestrationStatus", "error");
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in " + prefix + "processOOFResponse. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "processNSMFResponse Exit");
    }

    /**
     * create communication service and e2e service relationship
     *
     */
    public void createCSAndSSRelationship(DelegateExecution execution) {
        logger.debug(prefix + "createCSAndSSRelationship Start");
        String msg = "";
        try {
            String e2eServiceInstanceId = stringVariable(execution, "e2eServiceInstanceId");
            String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
            String subscriptionServiceType = stringVariable(execution, "subscriptionServiceType");

            Relationship relationship = new Relationship();
            String relatedLink =
                    "aai/v16/business/customers/customer/%s/service-subscriptions/service-subscription/%s/service-instances/service-instance/%s"
                            .formatted(globalSubscriberId, subscriptionServiceType, e2eServiceInstanceId);
            relationship.setRelatedLink(relatedLink);

            // create CS and SS relationship in AAI
            createRelationShipInAAI(execution, relationship);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {

            msg = "Exception in DoCreateE2EServiceInstance.createCustomRelationship. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "createCSAndSSRelationship Exit");
    }

    /**
     * prepare update operation status to 50% after create relationship in aai
     *
     * @param execution
     */
    public void prepareUpdateOperationStatus(DelegateExecution execution) {
        logger.debug(prefix + "prepareUpdateOperationStatus Start");
        // update status creating
        OperationStatus status = new OperationStatus();
        status.setServiceId(stringVariable(execution, "serviceInstanceId"));
        status.setOperationId(stringVariable(execution, "operationId"));
        status.setOperation("CREATE");
        status.setResult("processing");
        status.setProgress("20");
        status.setOperationContent(
                "communication service create operation processing: waiting nsmf service create finished");
        status.setUserId(stringVariable(execution, "globalSubscriberId"));

        requestDBUtil.prepareUpdateOperationStatus(execution, status);
        logger.debug(prefix + "prepareUpdateOperationStatus Exit");
    }

    /**
     * create relationship in AAI
     */
    private void createRelationShipInAAI(DelegateExecution execution, Relationship relationship) {
        logger.debug(prefix + "createRelationShipInAAI Start");
        String msg;
        try {
            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            AAIResourceUri uri = AAIUriFactory.createResourceUri(
                    AAIFluentTypeBuilder.business().customer(stringVariable(execution, "globalSubscriberId"))
                            .serviceSubscription(stringVariable(execution, "subscriptionServiceType"))
                            .serviceInstance(serviceInstanceId))
                    .relationshipAPI();
            client.create(uri, relationship);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in CreateCommunicationService.createRelationShipInAAI. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "createRelationShipInAAI Exit");

    }

    public void prepareCallCheckProcessStatus(DelegateExecution execution) {
        logger.debug(prefix + "prepareCallCheckProcessStatus Start");

        List<String> successConditions = new ArrayList<>();
        successConditions.add("finished");
        execution.setVariable("successConditions", successConditions);

        List<String> errorConditions = new ArrayList<>();
        errorConditions.add("error");
        execution.setVariable("errorConditions", errorConditions);

        execution.setVariable("processServiceType", "communication service");

        execution.setVariable("subOperationType", "CREATE");

        execution.setVariable("timeOut", 3 * 60 * 60 * 1000);

        Map<String, Object> successParamMap = new HashMap<>();
        successParamMap.put("orchestrationStatus", "deactivated");

        execution.setVariable("successParamMap", successParamMap);

        Map<String, Object> errorParamMap = new HashMap<>();
        errorParamMap.put("orchestrationStatus", "error");

        execution.setVariable("errorParamMap", errorParamMap);

        Map<String, Object> timeOutParamMap = new HashMap<>();
        timeOutParamMap.put("orchestrationStatus", "error");

        execution.setVariable("timeOutParamMap", timeOutParamMap);

        execution.setVariable("initProgress", 20);
        execution.setVariable("endProgress", 90);

        logger.debug(prefix + "prepareCallCheckProcessStatus Exit");
    }

    /**
     * prepare update operation status to complete after NSMF process success
     *
     * @param execution
     */
    public void prepareCompleteStatus(DelegateExecution execution) {
        logger.debug(prefix + "prepareCompleteStatus Start");
        OperationStatus status = new OperationStatus();
        status.setServiceId(stringVariable(execution, "serviceInstanceId"));
        status.setOperationId(stringVariable(execution, "operationId"));
        status.setOperation("CREATE");
        status.setResult(stringVariable(execution, "operationStatus"));
        status.setProgress("100");
        status.setOperationContent(stringVariable(execution, "operationContent"));
        status.setUserId(stringVariable(execution, "globalSubscriberId"));

        requestDBUtil.prepareUpdateOperationStatus(execution, status);
        logger.debug("prepareCompleteStatus end, serviceInstanceId: " + execution.getVariable("serviceInstanceId")
                + ", operationId: " + execution.getVariable("operationId"));
        logger.debug(prefix + "prepareCompleteStatus Exit");
    }

    /**
     * update NSMF complete status to AAI when the NSMF process finished
     *
     * @param execution
     */
    public void updateFinishStatusInAAI(DelegateExecution execution) {
        logger.debug(prefix + "updateFinishStatusInAAI Start");
        String msg;
        try {

            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            String subscriptionServiceType = stringVariable(execution, "subscriptionServiceType");
            String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
            String orchestrationStatus = stringVariable(execution, "orchestrationStatus");
            // create service
            ServiceInstance csi = new ServiceInstance();
            csi.setOrchestrationStatus(orchestrationStatus);
            AAIResourceUri uri =
                    AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                            .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));
            client.update(uri, csi);
            logger.debug(prefix + "updateFinishStatusInAAI update communication service status to deactivated");

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in complete communication service " + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(prefix + "updateFinishStatusInAAI Exit");
    }

    public void sendSyncError(DelegateExecution execution) {
        logger.debug("sendSyncError Start");
        try {
            String errorMessage;
            if (execution.getVariable("WorkflowException") instanceof WorkflowException) {
                WorkflowException wfe = (WorkflowException) execution.getVariable("WorkflowException");
                errorMessage = wfe.getErrorMessage();
            } else {
                errorMessage = "Sending Sync Error.";
            }

            String buildWorkflowException =
                    ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                            + "\t\t\t\t\t<aetgt:ErrorMessage>%s</aetgt:ErrorMessage>\n"
                            + "\t\t\t\t\t<aetgt:ErrorCode>7000</aetgt:ErrorCode>\n"
                            + "\t\t\t\t   </aetgt:WorkflowException>").formatted(XmlTool.encode(errorMessage));

            logger.debug(buildWorkflowException);
            sendWorkflowResponse(execution, 500, buildWorkflowException);

        } catch (Exception ex) {
            logger.debug("Sending Sync Error Activity Failed. " + "\n" + ex.getMessage());
        }
        logger.debug(prefix + "sendSyncError Exit");
    }


    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static Integer responseCode(DelegateExecution execution) {
        Object code = execution.getVariable("CSMF_NSMFResponseCode");
        if (code instanceof Number) {
            return ((Number) code).intValue();
        }
        return code == null ? null : Integer.valueOf(code.toString().trim());
    }

    private static Map<String, Object> getUserParameters(Map<String, Object> request) {
        Map<String, Object> input = new LinkedHashMap<>();
        Map<?, ?> details = (Map<?, ?>) request.get("requestDetails");
        Map<?, ?> parameters = details == null ? null : (Map<?, ?>) details.get("requestParameters");
        List<?> userParameters = parameters == null ? null : (List<?>) parameters.get("userParams");
        if (userParameters != null) {
            for (Object group : userParameters) {
                ((Map<?, ?>) group).forEach((key, value) -> input.put((String) key, value));
            }
        }
        return input;
    }

    private static Integer toInteger(String value) {
        return value == null ? null : Integer.valueOf(value.trim());
    }

    private static JSONObject jsonObjectVariable(DelegateExecution execution, String name) {
        Object value = execution.getVariable(name);
        if (value instanceof Map<?, ?>) {
            return new JSONObject((Map<?, ?>) value);
        }
        return (JSONObject) value;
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

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public RequestDBUtil getRequestDBUtil() {
        return requestDBUtil;
    }

    public void setRequestDBUtil(RequestDBUtil requestDBUtil) {
        this.requestDBUtil = requestDBUtil;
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
            new CreateCommunicationService().preProcessRequest(execution);
        }
    }

    public static final class PrepareInitOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().prepareInitOperationStatus(execution);
        }
    }

    public static final class GenerateE2EServiceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().generateE2EServiceProfile(execution);
        }
    }

    public static final class PreRequestSend2NSMF implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().preRequestSend2NSMF(execution);
        }
    }

    public static final class CreateCSAndSSRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().createCSAndSSRelationship(execution);
        }
    }

    public static final class UpdateFinishStatusInAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().updateFinishStatusInAAI(execution);
        }
    }

    public static final class PrepareCompleteStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().prepareCompleteStatus(execution);
        }
    }

    public static final class PrepareUpdateOperationStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().prepareUpdateOperationStatus(execution);
        }
    }

    public static final class PrepareDoComposeE2E implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().prepareDoComposeE2E(execution);
        }
    }

    public static final class SendSyncError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().sendSyncError(execution);
        }
    }

    public static final class ProcessNSMFResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().processNSMFResponse(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().sendSyncResponse(execution);
        }
    }

    public static final class ParseCSParamsFromReq implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().parseCSParamsFromReq(execution);
        }
    }

    public static final class PrepareCallCheckProcessStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateCommunicationService().prepareCallCheckProcessStatus(execution);
        }
    }
}
