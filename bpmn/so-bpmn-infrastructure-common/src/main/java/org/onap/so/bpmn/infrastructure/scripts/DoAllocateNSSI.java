/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020 Wipro Limited.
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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.ProcessEngineException;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.so.beans.nsmf.EsrInfo;
import org.onap.so.beans.nsmf.JobStatusResponse;
import org.onap.so.beans.nsmf.NssiResponse;
import org.onap.so.beans.nsmf.NssmfAdapterNBIRequest;
import org.onap.so.beans.nsmf.ResponseDescriptor;
import org.onap.so.beans.nsmf.ServiceInfo;
import org.onap.so.beans.nsmf.SliceProfileAdapter;
import org.onap.so.beans.nsmf.SliceTaskInfo;
import org.onap.so.beans.nsmf.SliceTaskParamsAdapter;
import org.onap.so.beans.nsmf.oof.SubnetType;
import org.onap.so.bpmn.common.scripts.WorkflowVariables;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.NssmfAdapterUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DoAllocateNSSI extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoAllocateNSSI.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String NSSMF_ALLOCATE_URL = "/api/rest/provMns/v1/NSS/SliceProfiles";
    private static final String NSSMF_QUERY_JOB_STATUS_URL = "/api/rest/provMns/v1/NSS/jobs/%s";
    static final String POLL_DELAY_PROPERTY = "mso.workflow.nssi.allocation.poll.delay.ms";
    private static final long DEFAULT_POLL_DELAY_MS = 60_000;

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private final NssmfAdapterUtils nssmfAdapterUtils = new NssmfAdapterUtils(getHttpClientFactory(), jsonUtil);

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

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        NssmfAdapterNBIRequest request = (NssmfAdapterNBIRequest) execution.getVariable("nbiRequest");
        execution.setVariable("currentCycle", 0);
        // Older Groovy definitions may supply truthy values as text.
        boolean hasNsi = WorkflowVariables.isTruthy(execution.getVariable("isNSIOptionAvailable"));
        ServiceInfo service = request.getServiceInfo();
        service.setActionType(hasNsi && StringUtils.isNotBlank(service.getNssiId()) ? "modify" : "allocate");
        execution.setVariable("nbiRequest", request);
    }

    public void sendCreateRequestNSSMF(DelegateExecution execution) throws IOException {
        NssmfAdapterNBIRequest request = (NssmfAdapterNBIRequest) execution.getVariable("nbiRequest");
        String response = nssmfAdapterUtils.sendPostRequestNSSMF(execution, NSSMF_ALLOCATE_URL,
                MAPPER.writeValueAsString(request));
        if (response != null) {
            execution.setVariable("nssiAllocateResult", MAPPER.readValue(response, NssiResponse.class));
        }
        execution.setVariable("serviceInfo", request.getServiceInfo());
        execution.setVariable("esrInfo", request.getEsrInfo());
    }

    public void queryNSSIStatus(DelegateExecution execution) throws IOException {
        NssiResponse allocation = (NssiResponse) execution.getVariable("nssiAllocateResult");
        if (allocation == null) {
            throw new ProcessEngineException("NSSMF allocation returned no usable job result");
        }
        String nssiId = allocation.getNssiId();
        ServiceInfo service = (ServiceInfo) execution.getVariable("serviceInfo");
        service.setNssiId(nssiId);
        NssmfAdapterNBIRequest request = new NssmfAdapterNBIRequest();
        request.setServiceInfo(service);
        request.setEsrInfo((EsrInfo) execution.getVariable("esrInfo"));

        String endpoint = String.format(NSSMF_QUERY_JOB_STATUS_URL, allocation.getJobId());
        String response =
                nssmfAdapterUtils.sendPostRequestNSSMF(execution, endpoint, MAPPER.writeValueAsString(request));
        if (response == null) {
            return;
        }

        JobStatusResponse status = MAPPER.readValue(response, JobStatusResponse.class);
        ResponseDescriptor descriptor = status.getResponseDescriptor();
        if (StringUtils.isBlank(nssiId)) {
            allocation.setNssiId(descriptor.getNssiId());
            execution.setVariable("nssiAllocateResult", allocation);
        }
        execution.setVariable("nssiAllocateStatus", status);
        if (descriptor.getProgress() == 100) {
            execution.setVariable("jobFinished", true);
        }
    }

    public void prepareUpdateOrchestrationTask(DelegateExecution execution) throws JsonProcessingException {
        SliceTaskParamsAdapter params = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        JobStatusResponse status = (JobStatusResponse) execution.getVariable("nssiAllocateStatus");
        ResponseDescriptor descriptor = status.getResponseDescriptor();
        Object storedSubnetType = execution.getVariable("subnetType");
        SubnetType subnetType =
                storedSubnetType instanceof CharSequence ? SubnetType.valueOf(storedSubnetType.toString())
                        : (SubnetType) storedSubnetType;
        @SuppressWarnings("unchecked")
        SliceTaskInfo<SliceProfileAdapter> info =
                (SliceTaskInfo<SliceProfileAdapter>) execution.getVariable("sliceTaskInfo");
        info.setProgress(String.valueOf(descriptor.getProgress()));
        info.setStatus(descriptor.getStatus().toLowerCase());
        info.setStatusDescription(descriptor.getStatusDescription());
        updateNssiResult(params, subnetType, info);

        execution.setVariable("CSSOT_paramJson", MAPPER.writeValueAsString(params));
        execution.setVariable("CSSOT_requestMethod", "PUT");
        execution.setVariable("sliceTaskParams", params);
        execution.setVariable("sliceTaskInfo", info);
    }

    private void updateNssiResult(SliceTaskParamsAdapter params, SubnetType subnet,
            SliceTaskInfo<SliceProfileAdapter> info) {
        if (subnet == null) {
            return;
        }

        switch (subnet) {
            case CN:
                params.setCnSliceTaskInfo(info);
                break;
            case AN:
                params.setAnSliceTaskInfo(info);
                break;
            case TN_BH:
                params.setTnBHSliceTaskInfo(info);
                break;
            case TN_FH:
                params.setTnFHSliceTaskInfo(info);
                break;
            case TN_MH:
                params.setTnMHSliceTaskInfo(info);
                break;
            default:
                break;
        }
    }

    public void timeDelay(DelegateExecution execution) {
        try {
            Thread.sleep(pollDelayMillis());
            Object storedCycle = execution.getVariable("currentCycle");
            int previousCycle = storedCycle instanceof CharSequence ? Integer.parseInt(storedCycle.toString().trim())
                    : ((Number) storedCycle).intValue();
            int cycle = previousCycle + 1;
            if (cycle > 60) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                        "NSSMF creation didnt complete by time...");
            }
            execution.setVariable("currentCycle", cycle);
        } catch (InterruptedException ex) {
            logger.info("Time Delay exception", ex);
        }
    }

    public static class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSSI().preProcessRequest(execution);
        }
    }

    public static class SendCreateRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoAllocateNSSI().sendCreateRequestNSSMF(execution);
        }
    }

    public static class QueryStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws IOException {
            new DoAllocateNSSI().queryNSSIStatus(execution);
        }
    }

    public static class PrepareOrchestrationTask implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws JsonProcessingException {
            new DoAllocateNSSI().prepareUpdateOrchestrationTask(execution);
        }
    }

    static long pollDelayMillis() {
        String configured = UrnPropertiesReader.getVariable(POLL_DELAY_PROPERTY);
        return StringUtils.isBlank(configured) ? DEFAULT_POLL_DELAY_MS : Long.parseLong(configured.trim());
    }

    public static class TimeDelay implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSSI().timeDelay(execution);
        }
    }
}
