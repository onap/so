/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (c) 2020, CMCC Technologies Co., Ltd.
 * Modifications Copyright (C) 2026 Deutsche Telekom AG.
 *
 * Licensed under the Apache License, Version 2.0 (the "License")
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.infrastructure.scripts;

import static org.apache.commons.lang3.StringUtils.isBlank;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Arrays;
import java.util.Queue;
import org.onap.so.bpmn.core.xml.XmlTool;
import jakarta.ws.rs.NotFoundException;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.beans.nsmf.ActDeActNssi;
import org.onap.so.beans.nsmf.CustomerInfo;
import org.onap.so.beans.nsmf.EsrInfo;
import org.onap.so.beans.nsmf.JobStatusResponse;
import org.onap.so.beans.nsmf.NssInstance;
import org.onap.so.beans.nsmf.NssiResponse;
import org.onap.so.beans.nsmf.NssmfAdapterNBIRequest;
import org.onap.so.beans.nsmf.OperationType;
import org.onap.so.beans.nsmf.ServiceInfo;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.NssmfAdapterUtils;
import org.onap.so.bpmn.common.scripts.SDNCAdapterUtils;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.domain.ServiceDecomposition;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * This class supports the DoCreateVnf building block subflow with the creation of a generic vnf for infrastructure.
 *
 */
public class DoActivateSliceService extends AbstractServiceTaskProcessor {

    private static final Logger logger = LoggerFactory.getLogger(DoActivateSliceService.class);

    private static final String NSSMF_ACTIVATION_URL = "/api/rest/provMns/v1/NSS/%s/activation";

    private static final String NSSMF_DEACTIVATION_URL = "/api/rest/provMns/v1/NSS/%s/deactivation";

    private static final String NSSMF_QUERY_JOB_STATUS_URL = "/api/rest/provMns/v1/NSS/jobs/%s";
    private static final ObjectMapper objectMapper = new ObjectMapper();

    private String prefix = "DoCNSSMF_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private SDNCAdapterUtils sdncAdapterUtils = new SDNCAdapterUtils();

    private NssmfAdapterUtils nssmfAdapterUtils = new NssmfAdapterUtils(getHttpClientFactory(), jsonUtil);

    /**
     * This method gets and validates the incoming request.
     *
     * @param - execution
     *
     */
    public void preProcessRequest(DelegateExecution execution) {

        execution.setVariable("prefix", prefix);
        logger.debug("STARTED Do sendcommandtoNssmf PreProcessRequest Process");

        /*******************/
        try {
            Queue<NssInstance> nssInstances = nssiQueue(execution);
            NssInstance nssInstance = nssInstances.poll();
            execution.setVariable("nssInstances", nssInstances);
            execution.setVariable("nssInstance", nssInstance);

            logger.info("the end !!");
        } catch (BpmnError b) {
            logger.debug("Rethrowing MSOWorkflowException");
            throw b;
        } catch (Exception e) {
            logger.info("the end of catch !!");
            logger.debug(" Error Occured in DoSendCommandToNSSMF PreProcessRequest method!" + e.getMessage());
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error - Occured in DoSendCommandToNSSMF PreProcessRequest");

        }
        logger.trace("COMPLETED DoSendCommandToNSSMF PreProcessRequest Process");
    }

    public void prepareCompose(DelegateExecution execution) {
        NssInstance nssInstance = (NssInstance) execution.getVariable("nssInstance");
        execution.setVariable("nssInstanceId", nssInstance.getNssiId());
        String serviceModelInfo = ("{\n" + "                        \"modelInvariantUuid\":\"%s\",\n"
                + "                        \"modelUuid\":\"%s\",\n" + "                        \"modelVersion\":\"\"\n"
                + "                    }").formatted(nssInstance.getModelInvariantId(),
                        nssInstance.getModelVersionId());
        execution.setVariable("serviceModelInfo", serviceModelInfo);
    }

    /**
     * get vendor Info
     *
     * @param execution
     */
    public void processDecomposition(DelegateExecution execution) {
        logger.debug("***** processDecomposition *****");

        try {
            ServiceDecomposition serviceDecomposition =
                    (ServiceDecomposition) execution.getVariable("serviceDecomposition");

            String vendor = serviceDecomposition.getServiceRole();
            CustomerInfo customerInfo = (CustomerInfo) execution.getVariable("customerInfo");
            NssInstance nssInstance = (NssInstance) execution.getVariable("nssInstance");
            String reqUrl;
            String actionType;
            if (OperationType.ACTIVATE == nssInstance.getOperationType()) {
                reqUrl = String.format(NSSMF_ACTIVATION_URL, nssInstance.getSnssai());
                actionType = "activate";
            } else {
                reqUrl = String.format(NSSMF_DEACTIVATION_URL, nssInstance.getSnssai());
                actionType = "deactivate";
            }
            execution.setVariable("reqUrl", reqUrl);

            NssmfAdapterNBIRequest nbiRequest = new NssmfAdapterNBIRequest();

            EsrInfo esrInfo = new EsrInfo();
            esrInfo.setVendor(vendor);
            esrInfo.setNetworkType(nssInstance.getNetworkType());

            ServiceInfo serviceInfo = ServiceInfo.builder().nssiId(nssInstance.getNssiId())
                    .subscriptionServiceType(customerInfo.getSubscriptionServiceType())
                    .globalSubscriberId(customerInfo.getGlobalSubscriberId()).nsiId(customerInfo.getNsiId())
                    .serviceInvariantUuid(nssInstance.getModelInvariantId())
                    .serviceUuid(nssInstance.getModelVersionId()).serviceType(nssInstance.getServiceType())
                    .actionType(actionType).build();

            ActDeActNssi actDeActNssi = new ActDeActNssi();
            actDeActNssi.setNsiId(customerInfo.getNsiId());
            actDeActNssi.setNssiId(nssInstance.getNssiId());
            actDeActNssi.setSnssaiList(Arrays.asList(customerInfo.getSnssai()));

            String sliceProfileId = getRelatedSliceProfileId(execution, customerInfo.getGlobalSubscriberId(),
                    customerInfo.getSubscriptionServiceType(), nssInstance.getNssiId(), customerInfo.getSnssai(),
                    "slice-profile");
            actDeActNssi.setSliceProfileId(sliceProfileId);

            nbiRequest.setEsrInfo(esrInfo);
            nbiRequest.setServiceInfo(serviceInfo);
            nbiRequest.setActDeActNssi(actDeActNssi);
            execution.setVariable("nbiRequest", nbiRequest);
            execution.setVariable("esrInfo", esrInfo);
            execution.setVariable("serviceInfo", serviceInfo);

        } catch (Exception any) {
            String exceptionMessage =
                    "Bpmn error encountered in deallocate nssi. processDecomposition() - " + any.getMessage();
            logger.debug(exceptionMessage);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, exceptionMessage);
        }
        logger.debug("***** Exit processDecomposition *****");
    }

    private String getRelatedSliceProfileId(DelegateExecution execution, String globalSubscriberId,
            String subscriptionServiceType, String instanceId, String snssai, String role) {
        logger.debug("%s - Get Related Slice Profile".formatted(prefix));
        if (isBlank(role) || isBlank(instanceId)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Role and instanceId are mandatory");
        }

        String nssiId = null;
        AAIResourcesClient client = getAAIClient();
        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType).serviceInstance(instanceId));
        if (!client.exists(uri)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Service Instance was not found in aai : %s".formatted(instanceId));
        }
        AAIResultWrapper wrapper = client.get(uri, NotFoundException.class);
        Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
        if (si.isPresent()) {
            List<Relationship> relationshipList = si.get().getRelationshipList().getRelationship();
            for (Relationship relationship : relationshipList) {
                String relatedTo = relationship.getRelatedTo();
                if (relatedTo.toLowerCase().equals("service-instance")) {
                    String relatioshipurl = relationship.getRelatedLink();
                    String serviceInstanceId =
                            relatioshipurl.substring(relatioshipurl.lastIndexOf("/") + 1, relatioshipurl.length());
                    uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                            .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));
                    if (!client.exists(uri)) {
                        exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                                "Service Instance was not found in aai: %s related to %s".formatted(serviceInstanceId,
                                        instanceId));
                    }
                    AAIResultWrapper wrapper01 = client.get(uri, NotFoundException.class);
                    Optional<ServiceInstance> serviceInstance = wrapper01.asBean(ServiceInstance.class);
                    if (serviceInstance.isPresent()) {
                        ServiceInstance instance = serviceInstance.get();
                        if (role.equalsIgnoreCase(instance.getServiceRole())
                                && snssai.equalsIgnoreCase(instance.getEnvironmentContext())) {
                            nssiId = instance.getServiceInstanceId();
                        }
                    }
                }
            }
        }
        return nssiId;
    }

    /**
     * send Create Request NSSMF
     *
     * @param execution
     */
    public void sendCreateRequestNSSMF(DelegateExecution execution) throws IOException {
        NssmfAdapterNBIRequest nbiRequest = (NssmfAdapterNBIRequest) execution.getVariable("nbiRequest");
        String nssmfRequest = objectMapper.writeValueAsString(nbiRequest);
        logger.debug("sendCreateRequestNSSMF: " + nssmfRequest);

        String reqUrl = stringVariable(execution, "reqUrl");
        String response = nssmfAdapterUtils.sendPostRequestNSSMF(execution, reqUrl, nssmfRequest);

        if (response != null) {
            NssiResponse nssiResponse = objectMapper.readValue(response, NssiResponse.class);
            execution.setVariable("nssiAllocateResult", nssiResponse);
        }
        // todo: error
    }

    /**
     * query nssi allocate status
     *
     * @param execution
     */
    public void queryNSSIStatus(DelegateExecution execution) throws IOException {
        NssmfAdapterNBIRequest nbiRequest = new NssmfAdapterNBIRequest();
        EsrInfo esrInfo = (EsrInfo) execution.getVariable("esrInfo");
        ServiceInfo serviceInfo = (ServiceInfo) execution.getVariable("serviceInfo");
        nbiRequest.setEsrInfo(esrInfo);
        nbiRequest.setServiceInfo(serviceInfo);

        NssiResponse nssiAllocateResult = (NssiResponse) execution.getVariable("nssiAllocateResult");
        String jobId = nssiAllocateResult.getJobId();

        String endpoint = String.format(NSSMF_QUERY_JOB_STATUS_URL, jobId);

        String response = nssmfAdapterUtils.sendPostRequestNSSMF(execution, endpoint,
                objectMapper.writeValueAsString(nbiRequest));

        logger.debug("nssmf response nssiAllocateStatus:" + response);

        if (response != null) {
            JobStatusResponse jobStatusResponse = objectMapper.readValue(response, JobStatusResponse.class);

            execution.setVariable("nssiAllocateStatus", jobStatusResponse);
            if (Integer.valueOf(100).equals(jobStatusResponse.getResponseDescriptor().getProgress())) {
                execution.setVariable("jobFinished", true);
            }
        }
    }

    public void timeDelay(DelegateExecution execution) {
        logger.trace("Enter timeDelay in DoAllocateNSSI()");
        try {
            Thread.sleep(60000);

            int currentCycle = execution.hasVariable("currentCycle") ? intVariable(execution, "currentCycle") : 1;

            currentCycle = currentCycle + 1;
            if (currentCycle > 60) {
                logger.trace(
                        "Completed all the retry times... but still nssmf havent completed the creation process...");
                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                        "NSSMF creation didnt complete by time...");
            }
            execution.setVariable("currentCycle", currentCycle);
        } catch (InterruptedException e) {
            logger.info("Time Delay exception" + e);
        }
        logger.trace("Exit timeDelay in DoAllocateNSSI()");
    }

    public void sendSyncError(DelegateExecution execution) {
        logger.trace("start sendSyncError");
        try {
            String errorMessage = "";
            if (execution.getVariable("WorkflowException") instanceof WorkflowException) {
                WorkflowException wfe = (WorkflowException) execution.getVariable("WorkflowException");
                errorMessage = wfe.getErrorMessage();
            } else {
                errorMessage = "Sending Sync Error.";
            }

            String buildworkflowException =
                    ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                            + "                    <aetgt:ErrorMessage>%s</aetgt:ErrorMessage>\n"
                            + "                    <aetgt:ErrorCode>7000</aetgt:ErrorCode>\n"
                            + "                   </aetgt:WorkflowException>").formatted(XmlTool.encode(errorMessage));

            logger.debug(buildworkflowException);
            sendWorkflowResponse(execution, 500, buildworkflowException);

        } catch (Exception ex) {
            logger.debug("Sending Sync Error Activity Failed. " + "\n" + ex.getMessage());
        }
        logger.trace("finished sendSyncError");
    }

    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static int intVariable(DelegateExecution execution, String name) {
        Object value = execution.getVariable(name);
        return value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(value.toString().trim());
    }

    @SuppressWarnings("unchecked")
    private static Queue<NssInstance> nssiQueue(DelegateExecution execution) {
        return (Queue<NssInstance>) execution.getVariable("nssInstances");
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public JsonUtils getJsonUtil() {
        return jsonUtil;
    }

    public void setJsonUtil(JsonUtils jsonUtil) {
        this.jsonUtil = jsonUtil;
    }

    public SDNCAdapterUtils getSdncAdapterUtils() {
        return sdncAdapterUtils;
    }

    public void setSdncAdapterUtils(SDNCAdapterUtils sdncAdapterUtils) {
        this.sdncAdapterUtils = sdncAdapterUtils;
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoActivateSliceService().preProcessRequest(execution);
        }
    }

    public static final class ProcessDecomposition implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoActivateSliceService().processDecomposition(execution);
        }
    }

    public static final class SendCreateRequestNSSMF implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoActivateSliceService().sendCreateRequestNSSMF(execution);
        }
    }

    public static final class PrepareCompose implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoActivateSliceService().prepareCompose(execution);
        }
    }

    public static final class QueryNSSIStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoActivateSliceService().queryNSSIStatus(execution);
        }
    }

    public static final class TimeDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoActivateSliceService().timeDelay(execution);
        }
    }

    public static final class SendSyncError implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoActivateSliceService().sendSyncError(execution);
        }
    }
}
