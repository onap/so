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

import org.onap.so.logger.LoggingAnchor;
import org.onap.so.client.HttpClientFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import java.net.URL;
import java.util.Objects;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.client.HttpClient;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.logging.filter.base.ONAPComponents;
import jakarta.ws.rs.core.Response;

/**
 * This processor supports the <code>DoCreateVFCNetworkServiceInstance.bpmn</code> process. flow for VFC Network Service
 * Create
 */
public class DoCreateVFCNetworkServiceInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCreateVFCNetworkServiceInstance.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    /**
     * Pre Process the BPMN Flow Request Includes: generate the nsOperationKey generate the nsParameters
     */
    public void preProcessRequest(DelegateExecution execution) {
        String msg = "";
        logger.trace("preProcessRequest()");
        try {
            // deal with nsName and Description
            String nsServiceName = stringVariable(execution, "nsServiceName");
            String nsServiceDescription = stringVariable(execution, "nsServiceDescription");
            logger.debug("nsServiceName:" + nsServiceName + " nsServiceDescription:" + nsServiceDescription);
            // deal with operation key
            String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
            logger.debug("globalSubscriberId:" + globalSubscriberId);
            String serviceType = stringVariable(execution, "serviceType");
            logger.debug("serviceType:" + serviceType);
            String serviceId = stringVariable(execution, "serviceId");
            logger.debug("serviceId:" + serviceId);
            String operationId = stringVariable(execution, "operationId");
            logger.debug("serviceType:" + serviceType);
            String nodeTemplateUUID = stringVariable(execution, "resourceUUID");
            logger.debug("nodeTemplateUUID:" + nodeTemplateUUID);
            /*
             * segmentInformation needed as a object of segment { "domain":"", "nodeTemplateName":"", "nodeType":"",
             * "nsParameters":{ //this is the nsParameters sent to VF-C } }
             */
            String nsParameters = stringVariable(execution, "resourceParameters");
            logger.debug("nsParameters:" + nsParameters);
            String nsOperationKey = ("{\n" + "                   \"globalSubscriberId\":\"%s\",\n"
                    + "                   \"serviceType\":\"%s\",\n" + "                   \"serviceId\":\"%s\",\n"
                    + "                   \"operationId\":\"%s\",\n"
                    + "                   \"nodeTemplateUUID\":\"%s\"\n" + "                    }")
                            .formatted(globalSubscriberId, serviceType, serviceId, operationId, nodeTemplateUUID);
            execution.setVariable("nsOperationKey", nsOperationKey);
            execution.setVariable("nsParameters", nsParameters);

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
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.trace("Exit preProcessRequest");
    }

    /**
     * create NS task
     */
    public void createNetworkService(DelegateExecution execution) {
        logger.trace("createNetworkService");
        String vfcAdapterUrl = stringVariable(execution, "vfcAdapterUrl");
        String nsOperationKey = stringVariable(execution, "nsOperationKey");
        String nsParameters = stringVariable(execution, "nsParameters");
        String nsServiceName = stringVariable(execution, "nsServiceName");
        String nsServiceDescription = stringVariable(execution, "nsServiceDescription");
        String reqBody = ("{\n" + "                \"nsServiceName\":\"%s\",\n"
                + "                \"nsServiceDescription\":\"%s\",\n" + "                \"nsOperationKey\":%s,\n"
                + "                \"nsParameters\":%s\n" + "               }").formatted(nsServiceName,
                        nsServiceDescription, nsOperationKey, nsParameters);
        Response apiResponse = postRequest(execution, vfcAdapterUrl + "/ns", reqBody);
        int returnCode = apiResponse.getStatus();
        String aaiResponseAsString = apiResponse.readEntity(String.class);
        String nsInstanceId = "";
        if (returnCode == 200 || returnCode == 201) {
            nsInstanceId = JsonUtils.getJsonValue(aaiResponseAsString, "nsInstanceId");
        }
        execution.setVariable("nsInstanceId", nsInstanceId);
        logger.trace("Exit  createNetworkService");
    }

    /**
     * instantiate NS task
     */
    public void instantiateNetworkService(DelegateExecution execution) {
        logger.trace("instantiateNetworkService");
        String vfcAdapterUrl = stringVariable(execution, "vfcAdapterUrl");
        String nsOperationKey = stringVariable(execution, "nsOperationKey");
        String nsParameters = stringVariable(execution, "nsParameters");
        String nsServiceName = stringVariable(execution, "nsServiceName");
        String nsServiceDescription = stringVariable(execution, "nsServiceDescription");
        String reqBody = ("{\n" + "        \"nsServiceName\":\"%s\",\n" + "        \"nsServiceDescription\":\"%s\",\n"
                + "        \"nsOperationKey\":%s,\n" + "        \"nsParameters\":%s\n" + "       }")
                        .formatted(nsServiceName, nsServiceDescription, nsOperationKey, nsParameters);
        String nsInstanceId = stringVariable(execution, "nsInstanceId");
        String url = vfcAdapterUrl + "/ns/" + nsInstanceId + "/instantiate";
        Response apiResponse = postRequest(execution, url, reqBody);
        int returnCode = apiResponse.getStatus();
        String aaiResponseAsString = apiResponse.readEntity(String.class);
        String jobId = "";
        if (returnCode == 200 || returnCode == 201) {
            jobId = JsonUtils.getJsonValue(aaiResponseAsString, "jobId");
        }
        execution.setVariable("jobId", jobId);
        logger.trace("Exit  instantiateNetworkService");
    }

    /**
     * query NS task
     */
    public void queryNSProgress(DelegateExecution execution) {
        logger.trace("queryNSProgress");
        String vfcAdapterUrl = stringVariable(execution, "vfcAdapterUrl");
        String jobId = stringVariable(execution, "jobId");
        String nsOperationKey = stringVariable(execution, "nsOperationKey");
        String url = vfcAdapterUrl + "/jobs/" + jobId;
        Response apiResponse = postRequest(execution, url, nsOperationKey);
        int returnCode = apiResponse.getStatus();
        String aaiResponseAsString = apiResponse.readEntity(String.class);
        String operationStatus = "error";
        if (returnCode == 200 || returnCode == 201) {
            operationStatus = JsonUtils.getJsonValue(aaiResponseAsString, "responseDescriptor.status");
        }
        execution.setVariable("operationStatus", operationStatus);
        logger.trace("Exit  queryNSProgress");
    }

    /**
     * delay 5 sec
     */
    public void timeDelay(DelegateExecution execution) {
        try {
            Thread.sleep(5000);
        } catch (InterruptedException e) {
            logger.debug("Time Delay exception" + e);
        }
    }

    /**
     * finish NS task
     */
    public void addNSRelationship(DelegateExecution execution) {
        logger.trace("addNSRelationship");
        String nsInstanceId = stringVariable(execution, "nsInstanceId");
        if (nsInstanceId == null || nsInstanceId.isEmpty()) {
            logger.debug(" create NS failed, so do not need to add relationship");
            return;
        }
        String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
        String serviceType = stringVariable(execution, "serviceType");
        String serviceId = stringVariable(execution, "serviceId");

        AAIResourceUri nsUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(nsInstanceId));
        AAIResourceUri relatedServiceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(serviceId));

        try {
            getAAIClient().connect(nsUri, relatedServiceUri);
            logger.info("NS relationship to Service added successfully");
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Exception occured while executing AAI Put Call", "BPMN", ErrorCode.UnknownError.getValue(),
                    "Exception is:\n" + e);
            throw new BpmnError("MSOWorkflowException");
        }
    }

    /**
     * post request url: the url of the request requestBody: the body of the request
     */
    private Response postRequest(DelegateExecution execution, String urlString, String requestBody) {
        logger.trace("Started Execute VFC adapter Post Process");
        logger.debug("url:" + urlString + "\nrequestBody:" + requestBody);
        Response apiResponse = null;
        try {

            URL url = new URL(urlString);

            String basicAuthValuedb = UrnPropertiesReader.getSoBasicAuthHeader(execution);
            HttpClient httpClient = new HttpClientFactory().newJsonClient(url, ONAPComponents.VNF_ADAPTER);
            httpClient.addAdditionalHeader("Accept", "application/json");
            httpClient.addAdditionalHeader("Authorization", basicAuthValuedb);

            apiResponse = httpClient.post(requestBody);

            if (logger.isDebugEnabled() && apiResponse.hasEntity()) {
                apiResponse.bufferEntity();
                logger.debug("response code: {}\nresponse body: {}", apiResponse.getStatus(),
                        apiResponse.readEntity(String.class));
            }
            logger.trace("Completed Execute VF-C adapter Post Process");
        } catch (Exception e) {
            logger.error("Exception occured while executing VFC Adapter Post Call" + e.getMessage());
            throw new BpmnError("MSOWorkflowException");
        }
        return apiResponse;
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

    public static final class CreateNetworkService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVFCNetworkServiceInstance().createNetworkService(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVFCNetworkServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class InstantiateNetworkService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVFCNetworkServiceInstance().instantiateNetworkService(execution);
        }
    }

    public static final class QueryNSProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVFCNetworkServiceInstance().queryNSProgress(execution);
        }
    }

    public static final class TimeDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCreateVFCNetworkServiceInstance().timeDelay(execution);
        }
    }
}
