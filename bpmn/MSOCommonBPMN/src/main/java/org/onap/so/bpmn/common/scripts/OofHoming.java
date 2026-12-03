/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ Copyright (C) 2018 Intel Corp. All
 * rights reserved. ================================================================================ Modifications
 * Copyright (c) 2019 Samsung ================================================================================ Licensed
 * under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with the
 * License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 * ============LICENSE_END=========================================================
 */
package org.onap.so.bpmn.common.scripts;

import static org.onap.so.bpmn.common.scripts.GenericUtils.isBlank;
import jakarta.ws.rs.core.Response;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.domain.InventoryType;
import org.onap.so.bpmn.core.domain.Resource;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.domain.Subscriber;
import org.onap.so.bpmn.core.domain.VnfResource;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.onap.so.db.catalog.beans.AuthenticationType;
import org.onap.so.db.catalog.beans.CloudIdentity;
import org.onap.so.db.catalog.beans.CloudSite;
import org.onap.so.db.catalog.beans.HomingInstance;
import org.onap.so.db.catalog.beans.ServerType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

/**
 * This class contains the scripts used by the OOF Homing Subflow building block. The subflow attempts to home the
 * provided resources by calling OOF.
 */
public class OofHoming extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(OofHoming.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private OofUtils oofUtils = new OofUtils(this);

    /**
     * This method validates the incoming variables. The method then prepares the OOF request and posts it to OOF's rest
     * api.
     *
     * @param execution
     */
    public void callOof(DelegateExecution execution) {
        execution.setVariable("prefix", "HOME_");
        logger.debug("*** Started Homing Call OOF ***");
        try {
            execution.setVariable("rollbackData", null);
            execution.setVariable("rolledBack", false);

            String requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
            logger.debug("Incoming Request Id is: " + requestId);
            String serviceInstanceId = Objects.toString(execution.getVariable("serviceInstanceId"), null);
            logger.debug("Incoming Service Instance Id is: " + serviceInstanceId);
            String serviceInstanceName = Objects.toString(execution.getVariable("serviceInstanceName"), null);
            logger.debug("Incoming Service Instance Name is: " + serviceInstanceName);
            ServiceDecomposition serviceDecomposition =
                    (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            logger.debug("Incoming Service Decomposition is: " + serviceDecomposition);
            String subscriberInfo = Objects.toString(execution.getVariable("subscriberInfo"), null);
            logger.debug("Incoming Subscriber Information is: " + subscriberInfo);
            Map<?, ?> customerLocation = (Map<?, ?>) execution.getVariable("customerLocation");
            logger.debug("Incoming Customer Location is: " + Objects.toString(customerLocation));
            String cloudOwner = Objects.toString(execution.getVariable("cloudOwner"), null);
            logger.debug("Incoming cloudOwner is: " + cloudOwner);
            String cloudRegionId = Objects.toString(execution.getVariable("cloudRegionId"), null);
            logger.debug("Incoming cloudRegionId is: " + cloudRegionId);

            if (isBlank(requestId) || isBlank(serviceInstanceId) || isBlank(serviceInstanceName)
                    || isBlank(Objects.toString(serviceDecomposition)) || isBlank(Objects.toString(customerLocation))) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 4000,
                        "A required input variable is missing or null");
            } else {
                Subscriber subscriber;
                if (isBlank(subscriberInfo)) {
                    subscriber = new Subscriber("", "", "");
                } else {
                    String subId = JsonUtils.getJsonValue(subscriberInfo, "globalSubscriberId");
                    String subName = JsonUtils.getJsonValue(subscriberInfo, "subscriberName");
                    String subCommonSiteId = "";
                    if (JsonUtils.jsonElementExist(subscriberInfo, "subscriberCommonSiteId")) {
                        subCommonSiteId = JsonUtils.getJsonValue(subscriberInfo, "subscriberCommonSiteId");
                    }
                    subscriber = new Subscriber(subId, subName, subCommonSiteId);
                }

                // Authentication.
                String authHeader = "";
                String basicAuth = UrnPropertiesReader.getVariable("mso.oof.auth", execution);
                String msokey = UrnPropertiesReader.getVariable("mso.msoKey", execution);

                String basicAuthValue = (String) utils.encrypt(basicAuth, msokey);
                if (basicAuthValue != null) {
                    try {
                        authHeader = (String) utils.getBasicAuth(basicAuthValue, msokey);
                        execution.setVariable("BasicAuthHeaderValue", authHeader);
                    } catch (Exception ex) {
                        logger.debug("Unable to encode username and password string: " + ex);
                        exceptionUtil.buildAndThrowWorkflowException(execution, 401,
                                "Internal Error - Unable to " + "encode username and password string");
                    }
                } else {
                    logger.debug("Unable to obtain BasicAuth - BasicAuth value null");
                    exceptionUtil.buildAndThrowWorkflowException(execution, 401,
                            "Internal Error - BasicAuth " + "value null");
                }

                // Prepare the callback.
                String timeout = Objects.toString(execution.getVariable("timeout"), null);
                if (isBlank(timeout)) {
                    timeout = UrnPropertiesReader.getVariable("mso.oof.timeout", execution);
                    if (isBlank(timeout)) {
                        timeout = "PT30M";
                    }
                }
                logger.debug("Async Callback Timeout will be: " + timeout);

                execution.setVariable("timeout", timeout);
                execution.setVariable("correlator", requestId);
                execution.setVariable("messageType", "oofResponse");

                // Build the request and call OOF.
                String oofRequest =
                        oofUtils.buildRequest(execution, requestId, serviceDecomposition, subscriber, customerLocation);
                execution.setVariable("oofRequest", oofRequest);
                logger.debug("OOF Request is: " + oofRequest);

                String urlString = UrnPropertiesReader.getVariable("mso.oof.endpoint", execution);
                logger.debug("Posting to OOF Url: " + urlString);

                URL url = new URL(urlString);
                HttpClient httpClient = new HttpClientFactory().newJsonClient(url, ONAPComponents.OOF);
                httpClient.addAdditionalHeader("Authorization", authHeader);
                Response httpResponse = httpClient.post(oofRequest);

                int responseCode = httpResponse.getStatus();
                logger.debug("OOF sync response code is: " + responseCode);

                if (responseCode != 202) {
                    exceptionUtil.buildAndThrowWorkflowException(execution, responseCode,
                            "Received a Bad Sync Response from OOF.");
                }

                logger.debug("*** Completed Homing Call OOF ***");
            }
        } catch (BpmnError b) {
            throw b;
        } catch (Exception e) {
            logger.error("Homing workflow failed", e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in Homing callOof: " + e.getMessage());
        }
    }

    /**
     * This method processes the callback response and the contained homing solution. It sets homing solution assignment
     * and license information to the corresponding resources
     *
     * @param execution
     */
    public void processHomingSolution(DelegateExecution execution) {

        logger.debug("*** Started Homing Process Homing Solution ***");
        try {
            String response = Objects.toString(execution.getVariable("asyncCallbackResponse"), null);
            logger.debug("OOF Async Callback Response is: " + response);

            oofUtils.validateCallbackResponse(execution, response);
            String placements = JsonUtils.getJsonValue(response, "solutions.placementSolutions");
            logger.debug("****** Solution Placements: " + placements + " *****");

            ServiceDecomposition decomposition = (ServiceDecomposition) execution.getVariable("serviceDecomposition");
            logger.debug("Service Decomposition: " + decomposition);

            List<Resource> resourceList = decomposition.getServiceResources();
            JSONArray arr = new JSONArray(placements);
            for (int i = 0; i < arr.length(); i++) {
                JSONArray arrSol = arr.getJSONArray(i);
                for (int j = 0; j < arrSol.length(); j++) {
                    JSONObject placement = arrSol.getJSONObject(j);
                    logger.debug("****** Placement Solution is: " + placement + " *****");
                    String jsonServiceResourceId = JsonUtils.getJsonValue(placement.toString(), "serviceResourceId");
                    logger.debug("****** homing serviceResourceId is: " + jsonServiceResourceId + " *****");
                    for (Resource resource : resourceList) {
                        String serviceResourceId = resource.getResourceId();
                        logger.debug("****** decomp serviceResourceId is: " + serviceResourceId + " *****");
                        if (serviceResourceId.equalsIgnoreCase(jsonServiceResourceId)) {
                            JSONObject solution = placement.getJSONObject("solution");
                            String solutionType = solution.getString("identifierType");
                            InventoryType inventoryType =
                                    solutionType.equalsIgnoreCase("serviceInstanceId") ? InventoryType.service
                                            : InventoryType.cloud;
                            logger.debug("****** homing inventoryType is: " + inventoryType + " *****");
                            resource.getHomingSolution().setInventoryType(inventoryType);

                            JSONArray assignmentArr = placement.getJSONArray("assignmentInfo");
                            logger.debug("****** assignmentInfo is: " + assignmentArr.toString() + " *****");

                            Map<String, String> assignmentMap =
                                    jsonUtil.entryArrayToMap(execution, assignmentArr.toString(), "key", "value");
                            String oofDirectives = assignmentMap.get("oof_directives");
                            logger.debug("Homing OOF directives: {}", oofDirectives);
                            String cloudOwner = assignmentMap.get("cloudOwner");
                            logger.debug("****** homing cloudOwner: " + cloudOwner + " *****");
                            String cloudRegionId = assignmentMap.get("locationId");
                            logger.debug("****** homing cloudRegionId: " + cloudRegionId + " *****");
                            resource.getHomingSolution().setCloudOwner(cloudOwner);
                            resource.getHomingSolution().setCloudRegionId(cloudRegionId);

                            CloudSite cloudSite = new CloudSite();
                            cloudSite.setId(cloudRegionId);
                            cloudSite.setRegionId(cloudRegionId);
                            String orchestrator = Objects.toString(execution.getVariable("orchestrator"), null);
                            if ((orchestrator != null) && !orchestrator.isEmpty()) {
                                cloudSite.setOrchestrator(orchestrator);
                                logger.debug("****** orchestrator: " + orchestrator + " *****");
                            } else {
                                cloudSite.setOrchestrator("multicloud");
                            }

                            CloudIdentity cloudIdentity = new CloudIdentity();
                            cloudIdentity.setId(cloudRegionId);
                            cloudIdentity.setIdentityServerType(ServerType.KEYSTONE);
                            cloudIdentity.setAdminTenant("service");
                            cloudIdentity.setIdentityAuthenticationType(AuthenticationType.USERNAME_PASSWORD);
                            String msoMulticloudUserName =
                                    UrnPropertiesReader.getVariable("mso.multicloud.api.username", execution, "apih");
                            String msoMulticloudPassword =
                                    UrnPropertiesReader.getVariable("mso.multicloud.api.password", execution, "abc123");
                            cloudIdentity.setMsoId(msoMulticloudUserName);
                            cloudIdentity.setMsoPass(msoMulticloudPassword);
                            // Get MSB Url
                            String msbHost = oofUtils.getMsbHost(execution);
                            String multicloudApiEndpoint = UrnPropertiesReader.getVariable(
                                    "mso.multicloud.api.endpoint", execution, "/api/multicloud-titaniumcloud/v1");
                            cloudIdentity.setIdentityUrl(msbHost + multicloudApiEndpoint + "/" + cloudOwner + "/"
                                    + cloudRegionId + "/infra_workload");
                            logger.debug("****** Cloud IdentityUrl: {} *****", cloudIdentity.getIdentityUrl());
                            cloudSite.setIdentityService(cloudIdentity);

                            // Set cloudsite in catalog DB here
                            oofUtils.createCloudSite(cloudSite, execution);

                            if (oofDirectives != null && !oofDirectives.isEmpty()) {
                                resource.getHomingSolution().setOofDirectives(oofDirectives);
                                execution.setVariable("oofDirectives", oofDirectives);
                                logger.debug("***** OofDirectives set to: {} *****", oofDirectives);
                            }

                            // Set Homing Instance
                            String serviceInstanceId = decomposition.getServiceInstance().getInstanceId();
                            HomingInstance homingInstance = new HomingInstance();
                            homingInstance.setServiceInstanceId(serviceInstanceId);
                            homingInstance.setCloudOwner(cloudOwner);
                            homingInstance.setCloudRegionId(cloudRegionId);
                            if (oofDirectives != null && !oofDirectives.isEmpty()) {
                                homingInstance.setOofDirectives(oofDirectives);
                            } else {
                                homingInstance.setOofDirectives("{}");
                            }
                            oofUtils.createHomingInstance(homingInstance, execution);

                            if (inventoryType == InventoryType.service) {
                                resource.getHomingSolution().setRehome(toRehomeFlag(assignmentMap.get("isRehome")));
                                VnfResource vnf = new VnfResource();
                                vnf.setVnfHostname(assignmentMap.get("vnfHostName"));
                                resource.getHomingSolution().setVnf(vnf);
                                resource.getHomingSolution()
                                        .setServiceInstanceId(solution.getJSONArray("identifiers").get(0).toString());
                            }
                        } else {
                            logger.debug("ProcessHomingSolution Exception: no matching serviceResourceIds returned in "
                                    + "homing solution");
                            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Internal Error - "
                                    + "Occurred in Homing ProcessHomingSolution: no matching serviceResourceIds returned");

                        }
                    }
                }
                if (JsonUtils.jsonElementExist(response, "solutions.licenseSolutions")) {
                    String licenseSolutions = JsonUtils.getJsonValue(response, "solutions.licenseSolutions");
                    JSONArray licenseArr = new JSONArray(licenseSolutions);
                    for (int l = 0; l < licenseArr.length(); l++) {
                        JSONObject license = licenseArr.getJSONObject(l);
                        String jsonServiceResourceId = license.getString("serviceResourceId");
                        for (Resource resource : resourceList) {
                            String serviceResourceId = resource.getResourceId();
                            if (serviceResourceId.equalsIgnoreCase(jsonServiceResourceId)) {
                                String jsonEntitlementPoolList =
                                        JsonUtils.getJsonValue(license.toString(), "entitlementPoolUUID");
                                List<String> entitlementPoolList = jsonUtil.StringArrayToList(jsonEntitlementPoolList);
                                resource.getHomingSolution().getLicense().setEntitlementPoolList(entitlementPoolList);

                                String jsonLicenseKeyGroupList =
                                        JsonUtils.getJsonValue(license.toString(), "licenseKeyGroupUUID");
                                List<String> licenseKeyGroupList = jsonUtil.StringArrayToList(jsonLicenseKeyGroupList);
                                resource.getHomingSolution().getLicense().setLicenseKeyGroupList(licenseKeyGroupList);
                            }
                        }
                    }
                }
            }
            execution.setVariable("serviceDecomposition", decomposition);
            execution.setVariable("homingSolution", placements);

            logger.debug("*** Completed Homing Process Homing Solution ***");
        } catch (BpmnError b) {
            logger.debug("ProcessHomingSolution Error: " + b);
            throw b;
        } catch (Exception e) {
            logger.debug("ProcessHomingSolution Exception: " + e);
            logger.error("Homing workflow failed", e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occurred in Homing ProcessHomingSolution");
        }
    }

    /**
     * Logs the start of the Homing subflow and records its request ID.
     */
    public String logStart(DelegateExecution execution) {

        String requestId = Objects.toString(execution.getVariable("testReqId"), null);
        if (isBlank(requestId)) {
            requestId = Objects.toString(execution.getVariable("msoRequestId"), null);
        }
        execution.setVariable("DHVCS_requestId", requestId);
        logger.debug("***** STARTED Homing Subflow for request: " + requestId + " *****");
        return null;
    }

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        // Homing reads its inputs from the execution when the request is sent.
    }

    /**
     * Constructs the callback URL for the given workflow message and correlator.
     */
    public String createHomingCallbackURL(String endpoint, String messageType, String correlator) {
        if (endpoint == null || endpoint.isEmpty()) {
            logger.debug("mso:workflow:message:endpoint was not passed in");
            return null;
        }
        try {
            logger.debug("Passed in callback endpoint: {}", endpoint);
            while (endpoint.endsWith("/")) {
                endpoint = endpoint.substring(0, endpoint.length() - 1);
            }
            logger.debug("Processed callback endpoint: {}", endpoint);
            return endpoint + "/" + UriUtils.encodePathSegment(messageType, StandardCharsets.UTF_8) + "/"
                    + UriUtils.encodePathSegment(correlator, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            logger.debug("Could not create homing callback URL", ex);
            return null;
        }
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

    public OofUtils getOofUtils() {
        return oofUtils;
    }

    public void setOofUtils(OofUtils oofUtils) {
        this.oofUtils = oofUtils;
    }

    private static boolean toRehomeFlag(String value) {
        String flag = value.trim();
        return "true".equalsIgnoreCase(flag) || "y".equalsIgnoreCase(flag) || "1".equals(flag);
    }
}
