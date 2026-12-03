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

import static org.apache.commons.lang3.StringUtils.isNotBlank;
import static org.onap.so.bpmn.common.scripts.GenericUtils.isBlank;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.StringJoiner;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.so.bpmn.core.domain.HomingSolution;
import org.onap.so.bpmn.core.domain.ModelInfo;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.ServiceInstance;
import org.onap.so.bpmn.core.domain.Subscriber;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SniroUtils {
    private static final Logger logger = LoggerFactory.getLogger(SniroUtils.class);
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private final AbstractServiceTaskProcessor utils;
    public MsoUtils msoUtils = new MsoUtils();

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

    public SniroUtils(AbstractServiceTaskProcessor taskProcessor) {
        this.utils = taskProcessor;
    }

    /**
     * This method builds the service-agnostic
     * sniro json request to get a homing solution
     * and license solution
     *
     * @param execution
     * @param requestId
     * @param decomposition - ServiceDecomposition object
     * @param subscriber - Subscriber information
     * @param homingParams - Homing/Request parameters
     *
     * @return request - sniro v2 payload
     *
     * @author cb645j
     */
    public String buildRequest(DelegateExecution execution, String requestId, ServiceDecomposition decomposition, Subscriber subscriber, String homingParams) {
        logger.debug("Started Building Sniro Request");
        var callbackUrl = utils.createWorkflowMessageAdapterCallbackURL(execution, "SNIROResponse", requestId);
        var transactionId = requestId;
        //ServiceInstance Info
        ServiceInstance serviceInstance = decomposition.getServiceInstance();
        String serviceInstanceId = null;
        if (serviceInstance == null) {
            logger.debug("Unable to obtain Service Instance Id, ServiceInstance Object is null" );
            exceptionUtil.buildAndThrowWorkflowException(execution, 400, "Internal Error - Unable to obtain Service Instance Id, ServiceInstance Object is null");
        } else {
            serviceInstanceId = serviceInstance.getInstanceId();
        }
        String type = decomposition.getServiceType();
        String serviceType = "";
        if (isNotBlank(type)) {
            serviceType = " \"serviceType\": \"%s\", ".formatted(type);
        }
        //Model Info
        ModelInfo model = decomposition.getModelInfo();
        String modelType = model.getModelType();
        String modelInvariantId = model.getModelInvariantUuid();
        String modelVersionId = model.getModelUuid();
        String modelName = model.getModelName();
        String modelVersion = model.getModelVersion();
        //Subscriber Info
        String subscriberId = subscriber.getGlobalId();
        String subscriberName = subscriber.getName();
        String commonSiteId = subscriber.getCommonSiteId();
        //OrderInfo
        String orderInfo = null;
        if (!isBlank(homingParams)) {
            orderInfo = homingParams.replaceAll("\"", "\\\\\"").replaceAll("\n", "").replaceAll("\r", "");
            orderInfo = StringUtils.normalizeSpace(orderInfo);
        }

        //Determine RequestType
        //TODO Implement better way to determine this
        String requestType = "initial";
        for (Resource resource : decomposition.getServiceResources()) {
            HomingSolution current = resource.getCurrentHomingSolution();
            if (current != null && current.getServiceInstanceId() != null) {
                requestType = "speed changed";
                break;
            }
        }

        String timeout = Objects.toString(execution.getVariable("timeout"), null);
        Duration d = Duration.parse(timeout);
        long timeoutSeconds = d.getSeconds();

        List<? extends Resource> placementResources = decomposition.getAllottedResources();
        List<VnfResource> vnfResources = decomposition.getVnfResources();
        // Preserve the legacy placement fallback for deployments with VCE or VPE VNFs.
        if (placementResources.isEmpty() && vnfResources.stream().anyMatch(vnf ->
                StringUtils.containsIgnoreCase(vnf.getNfRole(), "vce")
                        || StringUtils.containsIgnoreCase(vnf.getNfRole(), "vpe"))) {
            placementResources = vnfResources;
        }

        StringJoiner placementDemands = new StringJoiner(",");
        for (Resource resource : placementResources) {
            String placement = """
                    "tenantId": "",
                    "tenantName": ""
                    """;
            HomingSolution currentPlacement = resource.getCurrentHomingSolution();
            if (currentPlacement != null) {
                placement += """
                        , "existingPlacement": {"serviceInstanceId": "%s"}
                        """.formatted(currentPlacement.getServiceInstanceId());
            }
            placementDemands.add(resourceDemand(resource, ", " + placement));
        }

        StringJoiner licenseDemands = new StringJoiner(",");
        for (VnfResource resource : vnfResources) {
            HomingSolution current = resource.getCurrentHomingSolution();
            String license = current == null ? "" : """
                    , "existingLicense": {
                      "entitlementPoolUUID": %s,
                      "licenseKeyGroupUUID": %s
                    }
                    """.formatted(current.getLicense().getEntitlementPoolListAsString(),
                    current.getLicense().getLicenseKeyGroupListAsString());
            licenseDemands.add(resourceDemand(resource, license));
        }

        String request =
                """
                {
                  "requestInfo": {
                          "transactionId": "%s",
                          "requestId": "%s",
                          "callbackUrl": "%s",
                          "sourceId": "mso",
                          "requestType": "%s",
                          "optimizer": [
                              "placement",
                              "license"
                          ],
                          "numSolutions": 1,
                          "timeout": %s
                          },
                  "placementInfo": {
                      %s
                      "serviceModelInfo": {
                          "modelType": "%s",
                          "modelInvariantId": "%s",
                          "modelVersionId": "%s",
                          "modelName": "%s",
                          "modelVersion": "%s"
                          },
                      "subscriberInfo": {
                          "globalSubscriberId": "%s",
                          "subscriberName": "%s",
                          "subscriberCommonSiteId": "%s"
                          },
                      "demandInfo": {
                          "placementDemand": [
                              %s
                          ],
                          "licenseDemand": [
                              %s
                          ]
                      },
                      "policyId": [],
                      "serviceInstanceId": "%s",
                      "orderInfo": "{\\\"requestParameters\\\": %s}"
                  }
                }""".formatted(transactionId, requestId, callbackUrl, requestType, timeoutSeconds, serviceType, modelType, modelInvariantId, modelVersionId, modelName, modelVersion, subscriberId, subscriberName, commonSiteId, placementDemands, licenseDemands, serviceInstanceId, orderInfo);

        logger.debug("Completed Building Sniro Request");
        return request;
    }

    private static String resourceDemand(Resource resource, String details) {
        ModelInfo model = resource.getModelInfo();
        return """
                {
                  "resourceInstanceType": "%s",
                  "serviceResourceId": "%s",
                  "resourceModuleName": "%s",
                  "resourceModelInfo": {
                    "modelCustomizationId": "%s",
                    "modelInvariantId": "%s",
                    "modelName": "%s",
                    "modelVersion": "%s",
                    "modelVersionId": "%s",
                    "modelType": "%s"
                  }
                  %s
                }""".formatted(resource.getResourceType(), resource.getResourceId(), model.getModelInstanceName(),
                model.getModelCustomizationUuid(), model.getModelInvariantUuid(), model.getModelName(),
                model.getModelVersion(), model.getModelUuid(), model.getModelType(), details);
    }

    /**
     * This method validates the async callback response from Sniro. If the response contains an exception the method
     * will build and throw a workflow exception.
     *
     * @param execution
     * @param response - sniro async response
     *
     * @author cb645j
     */
    // TODO needs updating per sniro changes
    public void validateCallbackResponse(DelegateExecution execution, String response) {
        try {
            String placements = "";
            String licenses = "";
            if (isBlank(response)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 5000, "Sniro Async Callback Response is Empty");
            } else {
                if (JsonUtils.jsonElementExist(response, "solutionInfo")) {
                    if (JsonUtils.jsonElementExist(response, "solutionInfo.placementInfo")) {
                        placements = JsonUtils.getJsonValue(response, "solutionInfo.placementInfo");
                    }
                    if (JsonUtils.jsonElementExist(response, "solutionInfo.licenseInfo")) {
                        licenses = JsonUtils.getJsonValue(response, "solutionInfo.licenseInfo");
                    }
                    if ((isBlank(placements) || placements.equalsIgnoreCase("[]"))
                            && (isBlank(licenses) || licenses.equalsIgnoreCase("[]"))) {
                        logger.debug("Sniro Async Response does not contain: licenses or placements");
                    } else {
                        return;
                    }
                } else if (JsonUtils.jsonElementExist(response, "requestError")) {
                    String errorMessage = "";
                    if (response.contains("policyException")) {
                        String text = JsonUtils.getJsonValue(response, "requestError.policyException.text");
                        errorMessage = "Sniro Async Response contains a policy error: " + text;
                    } else if (response.contains("serviceException")) {
                        String text = JsonUtils.getJsonValue(response, "requestError.serviceException.text");
                        errorMessage = "Sniro Async Response contains a service error: " + text;
                    } else {
                        errorMessage = "Sniro Async Response contains an error: not provided";
                    }
                    logger.debug("Sniro Async Response contains an error: " + errorMessage);
                    exceptionUtil.buildAndThrowWorkflowException(execution, 400, errorMessage);

                } else {
                    logger.debug("Sniro Async Response contains an error: not provided");
                    exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                            "Sniro Async Response contains an error: not provided");
                }
            }
        } catch (BpmnError b) {
            throw b;
        } catch (Exception e) {
            logger.debug("Error encountered within Homing validateCallbackResponse method: " + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in Sniro Homing Validate Async Response");
        }
    }

}
