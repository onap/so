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
 * Licensed under the Apache License, Version 2.0 (the "License")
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import jakarta.ws.rs.core.Response;
import org.onap.logging.filter.base.ONAPComponents;

/**
 * This processor supports the <code>DoCreateVFCNetworkServiceInstance.bpmn</code> process. flow for VFC Network Service
 * Create
 */
public class CreateVFCNSResource extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(CreateVFCNSResource.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    /**
     * CreateVFCNSResource Pre Process the BPMN Flow Request Includes: generate the nsOperationKey generate the
     * nsParameters
     */
    public void preProcessRequest(DelegateExecution execution) {

        String msg = "";
        logger.trace("preProcessRequest() ");
        try {
            // deal with nsName and Description
            String resourceInput = stringVariable(execution, "resourceInput");

            String resourceParameters = JsonUtils.getJsonValue(resourceInput, "resourceParameters");
            // get service name
            String resourceName = JsonUtils.getJsonValue(resourceInput, "resourceInstanceName");
            execution.setVariable("nsServiceName", resourceName);

            String nsServiceDescription = stringVariable(execution, "nsServiceDescription");
            logger.info("nsServiceName:" + resourceName + " nsServiceDescription:" + nsServiceDescription);
            // deal with operation key
            String globalSubscriberId = JsonUtils.getJsonValue(resourceInput, "globalSubscriberId");
            logger.info("globalSubscriberId:" + globalSubscriberId);
            // set local globalSubscriberId variable
            execution.setVariable("globalSubscriberId", globalSubscriberId);
            String serviceType = stringVariable(execution, "serviceType");
            logger.info("serviceType:" + serviceType);

            String serviceId = stringVariable(execution, "serviceInstanceId");
            logger.info("serviceId:" + serviceId);

            String operationId = JsonUtils.getJsonValue(resourceInput, "operationId");
            logger.info("serviceType:" + serviceType);

            String nodeTemplateUUID = JsonUtils.getJsonValue(resourceInput, "resourceModelInfo.modelCustomizationUuid");
            String nsServiceModelUUID =
                    JsonUtils.getJsonValue(resourceParameters, "requestInputs.nsd0_providing_service_uuid");
            logger.info("nodeTemplateUUID:" + nodeTemplateUUID);
            /*
             * segmentInformation needed as a object of segment { "domain":"", "nodeTemplateName":"", "nodeType":"",
             * "nsParameters":{ //this is the nsParameters sent to VF-C } }
             */
            String nsParameters = JsonUtils.getJsonValue(resourceInput, "resourceParameters");
            logger.info("nsParameters:" + nsParameters);
            String nsOperationKey = ("{\n" + "                   \"globalSubscriberId\":\"%s\",\n"
                    + "                   \"serviceType\":\"%s\",\n" + "                   \"serviceId\":\"%s\",\n"
                    + "                   \"operationId\":\"%s\",\n"
                    + "                   \"nodeTemplateUUID\":\"%s\"\n" + "                    }")
                            .formatted(globalSubscriberId, serviceType, serviceId, operationId, nodeTemplateUUID);
            execution.setVariable("nsOperationKey", nsOperationKey);
            execution.setVariable("nsParameters", nsParameters);
            execution.setVariable("nsServiceModelUUID", nsServiceModelUUID);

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
     * create NS task
     */
    public void createNetworkService(DelegateExecution execution) {
        logger.trace("createNetworkService ");
        String vfcAdapterUrl = stringVariable(execution, "vfcAdapterUrl");
        String nsOperationKey = stringVariable(execution, "nsOperationKey");
        String nsServiceModelUUID = stringVariable(execution, "nsServiceModelUUID");
        String nsParameters = stringVariable(execution, "nsParameters");
        String nsServiceName = stringVariable(execution, "nsServiceName");
        String nsServiceDescription = stringVariable(execution, "nsServiceDescription");
        String locationConstraints = JsonUtils.getJsonValue(nsParameters, "locationConstraints");
        String requestInputs = JsonUtils.getJsonValue(nsParameters, "requestInputs");
        String reqBody = ("{\n" + "                \"nsServiceName\":\"%s\",\n"
                + "                \"nsServiceDescription\":\"%s\",\n"
                + "                \"nsServiceModelUUID\":\"%s\",\n" + "                \"nsOperationKey\":%s,\n"
                + "                \"nsParameters\":{\n" + "                     \"locationConstraints\":%s,\n"
                + "                     \"additionalParamForNs\":%s\n" + "                }\n" + "               }")
                        .formatted(nsServiceName, nsServiceDescription, nsServiceModelUUID, nsOperationKey,
                                locationConstraints, requestInputs);
        Response apiResponse = postRequest(execution, vfcAdapterUrl + "/ns", reqBody);
        int returnCode = apiResponse.getStatus();
        String aaiResponseAsString = apiResponse.readEntity(String.class);
        String nsInstanceId = "";
        if (returnCode == 200 || returnCode == 201) {
            nsInstanceId = JsonUtils.getJsonValue(aaiResponseAsString, "nsInstanceId");
        }
        execution.setVariable("nsInstanceId", nsInstanceId);
        logger.info(" *****Exit  createNetworkService *****");
    }

    /**
     * instantiate NS task
     */
    public void instantiateNetworkService(DelegateExecution execution) {
        logger.trace("instantiateNetworkService ");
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
        logger.info(" *****Exit  instantiateNetworkService *****");
    }

    /**
     * query NS task
     */
    public void queryNSProgress(DelegateExecution execution) {
        logger.trace("queryNSProgress ");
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
        logger.info(" *****Exit  queryNSProgress *****");
    }

    /**
     * delay 5 sec
     */
    public void timeDelay(DelegateExecution execution) {
        try {
            Thread.sleep(5000);
        } catch (InterruptedException e) {
            logger.error("Time Delay exception" + e.getMessage());
        }
    }

    /**
     * finish NS task
     */
    public void addNSRelationship(DelegateExecution execution) {
        logger.trace("addNSRelationship ");
        String nsInstanceId = stringVariable(execution, "nsInstanceId");
        if (nsInstanceId == null || nsInstanceId.isEmpty()) {
            logger.info(" create NS failed, so do not need to add relationship");
            return;
        }
        String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
        String serviceType = stringVariable(execution, "serviceType");
        String serviceId = stringVariable(execution, "serviceInstanceId");

        AAIResourceUri nsUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(nsInstanceId));
        AAIResourceUri relatedServiceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(serviceId));

        try {
            getAAIClient().connect(nsUri, relatedServiceUri);
            logger.info("NS relationship to Service added successfully");
        } catch (Exception e) {
            logger.error("Exception occured while Creating NS relationship." + e.getMessage());
            throw new BpmnError("MSOWorkflowException");
        }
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
            HttpClient httpClient = new HttpClientFactory().newJsonClient(url, ONAPComponents.VNF_ADAPTER);
            httpClient.addAdditionalHeader("Accept", "application/json");
            httpClient.addAdditionalHeader("Authorization", basicAuthValuedb);

            apiResponse = httpClient.post(requestBody);

            if (logger.isDebugEnabled() && apiResponse.hasEntity()) {
                apiResponse.bufferEntity();
                logger.debug("response code: {}\nresponse body: {}", apiResponse.getStatus(),
                        apiResponse.readEntity(String.class));
            }

        } catch (Exception e) {
            logger.error("VFC Aatpter Post Call Exception:" + e.getMessage());
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "VFC Aatpter Post Call Exception");
        }

        logger.trace("Completed Execute VF-C adapter Post Process ");

        return apiResponse;
    }

    public void sendSyncResponse(DelegateExecution execution) {
        execution.getVariable("isDebugLogEnabled");
        logger.debug(" *** sendSyncResponse *** ");

        try {
            String operationStatus = stringVariable(execution, "operationStatus");
            // RESTResponse for main flow
            String resourceOperationResp = ("{\"operationStatus\":\"%s\"}").formatted(operationStatus).trim();
            logger.debug(" sendSyncResponse to APIH:" + "\n" + resourceOperationResp);
            sendWorkflowResponse(execution, 202, resourceOperationResp);
            execution.setVariable("sentSyncResponse", true);

        } catch (Exception ex) {
            String msg = "Exceptuion in sendSyncResponse:" + ex.getMessage();
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug(" ***** Exit sendSyncResopnse *****");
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
            new CreateVFCNSResource().createNetworkService(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVFCNSResource().preProcessRequest(execution);
        }
    }

    public static final class InstantiateNetworkService implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVFCNSResource().instantiateNetworkService(execution);
        }
    }

    public static final class QueryNSProgress implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVFCNSResource().queryNSProgress(execution);
        }
    }

    public static final class AddNSRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVFCNSResource().addNSRelationship(execution);
        }
    }

    public static final class TimeDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVFCNSResource().timeDelay(execution);
        }
    }

    public static final class SendSyncResponse implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new CreateVFCNSResource().sendSyncResponse(execution);
        }
    }
}
