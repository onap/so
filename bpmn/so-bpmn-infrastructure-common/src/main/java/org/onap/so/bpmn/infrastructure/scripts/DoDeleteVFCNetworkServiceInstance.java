/*-
 * ============LICENSE_START=======================================================
 * OPENECOMP - SO
 * ================================================================================
 * Copyright (C) 2017 Huawei Technologies Co., Ltd. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import java.net.URL;
import java.util.Objects;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import jakarta.ws.rs.core.Response;

/**
 * This processor supports the <code>DoDeleteVFCNetworkServiceInstance.bpmn</code> process. flow for E2E ServiceInstance
 * Delete
 */
public class DoDeleteVFCNetworkServiceInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoDeleteVFCNetworkServiceInstance.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();
    private final HttpClientFactory httpClientFactory = new HttpClientFactory();

    /**
     * Pre Process the BPMN Flow Request Includes: generate the nsOperationKey
     */
    public void preProcessRequest(DelegateExecution execution) {

        String msg = "";
        logger.trace("preProcessRequest() ");
        try {
            // deal with operation key
            String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
            logger.info("globalSubscriberId:" + globalSubscriberId);
            String serviceType = stringVariable(execution, "serviceType");
            logger.info("serviceType:" + serviceType);
            String serviceId = stringVariable(execution, "serviceId");
            logger.info("serviceId:" + serviceId);
            String operationId = stringVariable(execution, "operationId");
            logger.info("serviceType:" + serviceType);
            String nodeTemplateUUID = stringVariable(execution, "resourceTemplateId");
            logger.info("nodeTemplateUUID:" + nodeTemplateUUID);
            String nsInstanceId = stringVariable(execution, "resourceInstanceId");
            logger.info("nsInstanceId:" + nsInstanceId);
            execution.setVariable("nsInstanceId", nsInstanceId);
            String nsOperationKey =
                    ("{\n" + "            \"globalSubscriberId\":\"%s\",\n" + "            \"serviceType\":\"%s\",\n"
                            + "            \"serviceId\":\"%s\",\n" + "            \"operationId\":\"%s\",\n"
                            + "            \"nodeTemplateUUID\":\"%s\"\n" + "             }").formatted(
                                    globalSubscriberId, serviceType, serviceId, operationId, nodeTemplateUUID);
            execution.setVariable("nsOperationKey", nsOperationKey);
            logger.info("nsOperationKey:" + nsOperationKey);

            String vfcAdapterUrl = UrnPropertiesReader.getVariable("mso.adapters.vfc.rest.endpoint", execution);

            if (vfcAdapterUrl == null || vfcAdapterUrl.isEmpty()) {
                msg = getProcessKey(execution) + ": mso:adapters:vfcc:rest:endpoint URN mapping is not defined";
                logger.debug(msg);
            }

            while (vfcAdapterUrl.endsWith("/")) {
                vfcAdapterUrl = vfcAdapterUrl.substring(0, vfcAdapterUrl.length() - 1);
            }

            execution.setVariable("vfcAdapterUrl", vfcAdapterUrl);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit preProcessRequest ");
    }

    /**
     * unwind NS from AAI relationship
     */
    public void deleteNSRelationship(DelegateExecution execution) {
        execution.getVariable("isDebugLogEnabled");
        logger.info(" ***** deleteNSRelationship *****");
        String nsInstanceId = stringVariable(execution, "resourceInstanceId");
        if (nsInstanceId == null || nsInstanceId.isEmpty()) {
            logger.info(" Delete NS failed");
            return;
        }
        String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
        String serviceType = stringVariable(execution, "serviceType");
        String serviceId = stringVariable(execution, "serviceId");
        AAIResourceUri serviceInstanceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(serviceId));
        AAIResourceUri nsServiceInstanceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(nsInstanceId));
        try {
            getAAIClient().disconnect(serviceInstanceUri, nsServiceInstanceUri);
        } catch (Exception e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 25000,
                    "Exception occured while NS disconnect call: " + e.getMessage());
        }
        logger.info(" *****Exit deleteNSRelationship *****");
    }

    /**
     * delete NS task
     */
    public void deleteNetworkService(DelegateExecution execution) {

        logger.trace("deleteNetworkService  start ");
        String vfcAdapterUrl = stringVariable(execution, "vfcAdapterUrl");
        String nsOperationKey = stringVariable(execution, "nsOperationKey");
        String url = vfcAdapterUrl + "/ns/" + execution.getVariable("nsInstanceId");
        Response apiResponse = deleteRequest(execution, url, nsOperationKey);
        int returnCode = apiResponse.getStatus();
        String operationStatus = "error";
        if (returnCode == 200 || returnCode == 202) {
            operationStatus = "finished";
        }
        execution.setVariable("operationStatus", operationStatus);

        logger.trace("deleteNetworkService  end ");
    }

    /**
     * terminate NS task
     */
    public void terminateNetworkService(DelegateExecution execution) {

        logger.trace("terminateNetworkService  start ");
        String vfcAdapterUrl = stringVariable(execution, "vfcAdapterUrl");
        String nsOperationKey = stringVariable(execution, "nsOperationKey");
        String url = vfcAdapterUrl + "/ns/" + execution.getVariable("nsInstanceId") + "/terminate";
        Response apiResponse = postRequest(execution, url, nsOperationKey);
        int returnCode = apiResponse.getStatus();
        String aaiResponseAsString = apiResponse.readEntity(String.class);
        String jobId = "";
        if (returnCode == 200 || returnCode == 202) {
            jobId = JsonUtils.getJsonValue(aaiResponseAsString, "jobId");
        }
        execution.setVariable("jobId", jobId);
        logger.trace("terminateNetworkService  end ");
    }

    /**
     * query NS task
     */
    public void queryNSProgress(DelegateExecution execution) {

        logger.trace("queryNSProgress  start ");
        String vfcAdapterUrl = stringVariable(execution, "vfcAdapterUrl");
        String jobId = stringVariable(execution, "jobId");
        String nsOperationKey = stringVariable(execution, "nsOperationKey");
        String url = vfcAdapterUrl + "/jobs/" + execution.getVariable("jobId");
        Response apiResponse = postRequest(execution, url, nsOperationKey);
        int returnCode = apiResponse.getStatus();
        if (returnCode != 200) {
            throw new BpmnError("MSOWorkflowException");
        }
        String apiResponseAsString = apiResponse.readEntity(String.class);
        String operationProgress = JsonUtils.getJsonValue(apiResponseAsString, "responseDescriptor.progress");
        execution.setVariable("operationProgress", operationProgress);
        logger.trace("queryNSProgress  end ");
    }

    /**
     * delay 5 sec
     */
    public void timeDelay(DelegateExecution execution) {
        try {
            Thread.sleep(5000);
        } catch (InterruptedException e) {
            logger.info("Time Delay exception" + e);
        }
    }

    /**
     * finish NS task
     */
    public void finishNSDelete(DelegateExecution execution) {
        // no need to do anything util now
    }

    /**
     * post request url: the url of the request requestBody: the body of the request
     */
    private Response postRequest(DelegateExecution execution, String urlString, String requestBody) {

        logger.trace("Started Execute VFC adapter Post Process ");
        logger.info("url:" + urlString + "\nrequestBody:" + requestBody);
        Response apiResponse = null;
        try {
            URL url = new URL(urlString);

            String basicAuthValuedb = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            HttpClient httpClient = httpClientFactory.newJsonClient(url, ONAPComponents.VNF_ADAPTER);
            httpClient.addAdditionalHeader("Accept", "application/json");
            httpClient.addAdditionalHeader("Authorization", basicAuthValuedb);

            apiResponse = httpClient.post(requestBody);

            if (logger.isDebugEnabled() && apiResponse.hasEntity()) {
                apiResponse.bufferEntity();
                logger.debug("response code: {}\nresponse body: {}", apiResponse.getStatus(),
                        apiResponse.readEntity(String.class));
            }

            logger.trace("Completed Execute VF-C adapter Post Process ");
        } catch (Exception e) {
            logger.error("Exception occured while executing VF-C Post Call. Exception is: \n" + e.getMessage());
            throw new BpmnError("MSOWorkflowException");
        }
        return apiResponse;
    }

    /**
     * delete request url: the url of the request requestBody: the body of the request
     */
    private Response deleteRequest(DelegateExecution execution, String url, String requestBody) {

        logger.trace("Started Execute VFC adapter Delete Process ");
        logger.info("url:" + url + "\nrequestBody:" + requestBody);
        Response response;
        try {

            URL endpoint = new URL(url);
            String basicAuthValuedb = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            HttpClient httpClient = httpClientFactory.newJsonClient(endpoint, ONAPComponents.VNF_ADAPTER);
            httpClient.addAdditionalHeader("Accept", "application/json");
            httpClient.addAdditionalHeader("Authorization", basicAuthValuedb);
            httpClient.addAdditionalHeader("Content-Type", "application/json");
            response = httpClient.delete(requestBody);

            logger.trace("Completed Execute VF-C adapter Delete Process ");
        } catch (Exception e) {
            logger.error("Exception occured while executing VF-C Post Call. Exception is: \n" + e.getMessage());
            throw new BpmnError("MSOWorkflowException");
        }
        return response;
    }

    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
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

    public static final class DeleteNetworkService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVFCNetworkServiceInstance().deleteNetworkService(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVFCNetworkServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class TerminateNetworkService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVFCNetworkServiceInstance().terminateNetworkService(execution);
        }
    }

    public static final class QueryNSProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVFCNetworkServiceInstance().queryNSProgress(execution);
        }
    }

    public static final class TimeDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVFCNetworkServiceInstance().timeDelay(execution);
        }
    }

    public static final class DeleteNSRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoDeleteVFCNetworkServiceInstance().deleteNSRelationship(execution);
        }
    }
}
