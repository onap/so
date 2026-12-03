/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (c) 2019, CMCC Technologies Co., Ltd.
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

import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import org.onap.aaiclient.client.aai.entities.uri.AAIBaseResourceUri;
import org.onap.aai.domain.yang.AllottedResource;
import org.onap.aai.domain.yang.AllottedResources;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIObjectName;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.client.oof.adapter.beans.payload.OofRequest;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.OofUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;
import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * This groovy class supports the <class>DoDeleteSliceService.bpmn</class> process.
 *
 * Inputs:
 *
 * @param - msoRequestId
 * @param - globalSubscriberId - O
 * @param - subscriptionServiceType - O
 * @param - serviceInstanceId
 *
 */
public class DoDeleteSliceService extends AbstractServiceTaskProcessor {
    private static final Logger LOGGER = LoggerFactory.getLogger(DoDeleteSliceService.class);
    private static final ObjectMapper mapper = new ObjectMapper();
    private final String PREFIX = "DoDeleteSliceService";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private OofUtils oofUtils = new OofUtils(this);

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        LOGGER.debug(" *****%s preProcessRequest *****".formatted(PREFIX));
        String msg = "";

        try {
            // String requestId = stringVariable(execution, "msoRequestId")
            execution.setVariable("prefix", PREFIX);

            // Inputs
            // requestDetails.subscriberInfo. for AAI GET & PUT
            if (!isTruthy(execution.getVariable("globalSubscriberId"))) {
                execution.setVariable("globalSubscriberId", "");
            }

            // requestDetails.requestParameters. for AAI PUT
            if (!isTruthy(execution.getVariable("serviceType"))) {
                execution.setVariable("serviceType", "");
            }

            // Generated in parent for AAI PUT
            String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
            if (isBlank(serviceInstanceId)) {
                msg = "Input serviceInstanceId is null";
                LOGGER.info(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, msg);
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in preProcessRequest " + ex.getMessage();
            LOGGER.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        LOGGER.debug("*****%s Exit preProcessRequest *****".formatted(PREFIX));
    }

    /**
     * query E2ESliceService from AAI save snssai
     *
     * @param execution
     */
    public void queryServiceProfileFromAAI(DelegateExecution execution) {
        LOGGER.trace(" *****%s Start queryE2ESliceSeriveFromAAI *****".formatted(PREFIX));
        String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
        try {
            String errorMsg = "query e2e slice service from aai failed";
            AAIResultWrapper wrapper = queryAAI(execution, Types.SERVICE_INSTANCE, serviceInstanceId, errorMsg);
            Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
            if (si.isPresent()) {
                String snssai = si.get().getEnvironmentContext();
                execution.setVariable("snssai", Objects.toString(snssai, ""));
                // ServiceProfiles serviceProfiles = si.get()?.getServiceProfiles()
                // ServiceProfile serviceProfile = serviceProfiles.getServiceProfile().get(0)
                // String serviceProfileId = serviceProfile ? serviceProfile.getProfileId() : ""
                // execution.setVariable("serviceProfileId", serviceProfileId)
                List<ServiceInstance> sliceProfileList = new ArrayList<>();
                List<Relationship> relationshipList = si.get().getRelationshipList().getRelationship();
                for (Relationship relationship : relationshipList) {
                    String relatedTo = relationship.getRelatedTo();
                    if (relatedTo.toLowerCase().equals("service-instance")) {
                        String relatioshipurl = relationship.getRelatedLink();
                        String instanceId =
                                relatioshipurl.substring(relatioshipurl.lastIndexOf("/") + 1, relatioshipurl.length());
                        AAIResultWrapper wrapper1 = queryAAI(execution, Types.SERVICE_INSTANCE, instanceId, errorMsg);
                        Optional<ServiceInstance> serviceInstance = wrapper1.asBean(ServiceInstance.class);
                        if (serviceInstance.isPresent()) {
                            ServiceInstance instance = serviceInstance.get();
                            if ("slice-profile".equalsIgnoreCase(instance.getServiceRole())) {
                                sliceProfileList.add(instance);
                            }
                        }
                    }
                }
                execution.setVariable("sliceProfileList", sliceProfileList);
                LOGGER.info("serviceInstanceId: %s, snssai: %s, sliceProfileList: %s".formatted(serviceInstanceId,
                        snssai, sliceProfileList));
            }
            LOGGER.trace(" *****%s Exit queryE2ESliceSeriveFromAAI *****".formatted(PREFIX));
        } catch (Exception any) {
            String msg = "query E2E slice service from aai failed! cause-" + any.getCause();
            LOGGER.error(msg, any);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
    }

    /**
     * get allotted resource from AAI save nsi id
     *
     * @param execution
     */
    public void getAllottedResFromAAI(DelegateExecution execution) {
        LOGGER.trace(" *****%s Start getAllottedResFromAAI *****".formatted(PREFIX));
        String serviceInstanceId = stringVariable(execution, "serviceInstanceId");
        try {
            String errorMsg = "query allotted resource from aai failed.";
            AAIResultWrapper wrapper = queryAAI(execution, Types.ALLOTTED_RESOURCE, serviceInstanceId, errorMsg);
            Optional<AllottedResources> ars = wrapper.asBean(AllottedResources.class);
            if (ars.isPresent() && !ars.get().getAllottedResource().isEmpty()) {
                List<AllottedResource> allottedResourceList = ars.get().getAllottedResource();
                AllottedResource ar = allottedResourceList.get(0);
                String relatedLink = ar == null || ar.getRelationshipList() == null ? null
                        : ar.getRelationshipList().getRelationship().get(0).getRelatedLink();
                String nsiId = relatedLink != null && !relatedLink.isEmpty()
                        ? relatedLink.substring(relatedLink.lastIndexOf("/") + 1, relatedLink.length())
                        : "";
                execution.setVariable("nsiId", nsiId);
                LOGGER.info("serviceInstanceId: %s, nsiId:%s".formatted(serviceInstanceId, nsiId));
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in getAllottedResFromAAI " + ex.getMessage();
            LOGGER.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        LOGGER.trace(" *****%s Exit getAllottedResFromAAI *****".formatted(PREFIX));
    }

    /**
     * get nsi service instance from aai save nssi id
     *
     * @param execution
     */
    public void getNSIFromAAI(DelegateExecution execution) {
        LOGGER.trace(" *****%s Start getNSIFromAAI *****".formatted(PREFIX));
        String nsiId = stringVariable(execution, "nsiId");
        List<String> nssiIdList = getNSSIIdList(execution, nsiId);
        String msg = "nsiId: %s, nssiIdList:".formatted(nsiId);
        msg += String.join(",", nssiIdList);
        LOGGER.info(msg);
        execution.setVariable("nssiIdList", nssiIdList);
        LOGGER.trace(" *****%s Exit getNSIFromAAI *****".formatted(PREFIX));
    }

    /**
     * Get NSSI Id from AAI
     *
     * @param execution
     * @param nsiId
     * @return
     */
    private List<String> getNSSIIdList(DelegateExecution execution, String nsiId) {
        List<String> nssiIdList = new ArrayList<>();

        try {
            String errorMsg = "query nssi from aai failed.";
            AAIResultWrapper wrapper = queryAAI(execution, Types.SERVICE_INSTANCE, nsiId, errorMsg);
            Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
            if (si.isPresent()) {
                List<Relationship> relationshipList = relationships(si.get());
                for (Relationship relationship : relationshipList) {
                    String relatedTo = relationship.getRelatedTo();
                    if ("service-instance".equals(relatedTo)) {
                        String relatedLink = Objects.toString(relationship.getRelatedLink(), "");
                        String instanceId = relatedLink != null && !relatedLink.isEmpty()
                                ? relatedLink.substring(relatedLink.lastIndexOf("/") + 1, relatedLink.length())
                                : "";
                        AAIResultWrapper wrapper1 = queryAAI(execution, Types.SERVICE_INSTANCE, instanceId, errorMsg);
                        Optional<ServiceInstance> serviceInstance = wrapper1.asBean(ServiceInstance.class);
                        String nssiId;
                        if (serviceInstance.isPresent()) {
                            ServiceInstance instance = serviceInstance.get();
                            if ("nssi".equalsIgnoreCase(instance.getServiceRole())) {
                                nssiId = instance.getServiceInstanceId();
                                nssiIdList.add(nssiId);
                            }
                        }
                    }
                }
            }
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "Exception in getNSIFromAAI " + ex.getMessage();
            LOGGER.error(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        return nssiIdList;
    }

    /**
     * get nssi service from AAI prepare list
     *
     * @param execution
     */
    public void getNSSIListFromAAI(DelegateExecution execution) {
        LOGGER.trace("*****%s Start getNSSIListFromAAI *****".formatted(PREFIX));
        List<String> nssiIdList = listVariable(execution, "nssiIdList");
        List<ServiceInstance> nssiInstanceList = new ArrayList<>();
        String errorMsg = "query nssi list from aai failed";
        for (String nssiId : nssiIdList) {
            AAIResultWrapper wrapper = queryAAI(execution, Types.SERVICE_INSTANCE, nssiId, errorMsg);
            Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
            if (si.isPresent()) {
                nssiInstanceList.add(si.get());
            }
        }
        int size = nssiInstanceList.size();
        int proportion = size > 0 ? 90 / size : 90;
        execution.setVariable("nssiInstanceList", nssiInstanceList);
        execution.setVariable("currentNSSIIndex", 0);
        execution.setVariable("proportion", proportion);
        String msg = "nssiInstanceList size: %s, proportion:%s".formatted(nssiInstanceList.size(), proportion);
        LOGGER.info(msg);
        LOGGER.trace(" *****%s Exit getNSSIListFromAAI *****".formatted(PREFIX));
    }

    /**
     * get current NSSI
     *
     * @param execution
     */
    public void getCurrentNSSI(DelegateExecution execution) {
        LOGGER.trace(" *****%s Start getCurrentNSSI *****".formatted(PREFIX));
        List<ServiceInstance> nssiInstanceList = listVariable(execution, "nssiInstanceList");
        List<ServiceInstance> sliceProfileList =
                Objects.requireNonNullElse(listVariable(execution, "sliceProfileList"), List.of());
        int currentIndex = intVariable(execution, "currentNSSIIndex");
        String profileInstId = "";
        ServiceInstance nssi = nssiInstanceList.get(currentIndex);
        List<Relationship> relationshipList = relationships(nssi);
        for (ServiceInstance sliceProfileInstance : sliceProfileList) {
            for (Relationship relationship : relationshipList) {
                String relatedTo = relationship.getRelatedTo();
                if ("service-instance".equals(relatedTo)) {
                    String relatedLink = Objects.toString(relationship.getRelatedLink(), "");
                    String instanceId = relatedLink != null && !relatedLink.isEmpty()
                            ? relatedLink.substring(relatedLink.lastIndexOf("/") + 1, relatedLink.length())
                            : "";
                    if (instanceId.equals(sliceProfileInstance.getServiceInstanceId())) {
                        profileInstId = sliceProfileInstance.getServiceInstanceId();
                        break;
                    }
                }
            }
            if (!profileInstId.isEmpty()) {
                break;
            }
        }

        // @TODO Temp begin*******************
        // AAIPluralResourceUri resourceUri =
        // AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(stringVariable(execution,
        // "globalSubscriberId")).serviceSubscription(stringVariable(execution,
        // "serviceType")).serviceInstance(profileInstId).sliceProfiles())
        // AAIResultWrapper wrapper = getAAIClient().get(resourceUri, NotFoundException.class)
        // Optional<SliceProfiles> sliceProfilesOpt =wrapper.asBean(SliceProfiles.class)
        // SliceProfiles sliceProfiles
        // String sliceProfileId
        // if(sliceProfilesOpt.isPresent()){
        // sliceProfiles = sliceProfilesOpt.get()
        // org.onap.aai.domain.yang.SliceProfile sliceProfile = sliceProfiles.getSliceProfile().get(0)
        // sliceProfileId = sliceProfile ? sliceProfile.getProfileId() : ""
        // }
        // @TODO Temp end*******************

        Map<String, Object> currentNSSI = new LinkedHashMap<>();
        currentNSSI.put("nssiServiceInstanceId", nssi.getServiceInstanceId());
        currentNSSI.put("modelInvariantId", nssi.getModelInvariantId());
        currentNSSI.put("modelVersionId", nssi.getModelVersionId());
        currentNSSI.put("nssiName", nssi.getServiceInstanceName());
        currentNSSI.put("sST", nssi.getServiceType());
        currentNSSI.put("PLMNIdList", nssi.getServiceInstanceLocationId());
        // @TODO Temp

        currentNSSI.put("profileId", profileInstId);
        // currentNSSI.get("profileId") = sliceProfileId
        currentNSSI.put("snssai", variableOrEmpty(execution, "snssai"));
        currentNSSI.put("nsiServiceInstanceId", variableOrEmpty(execution, "nsiId"));
        currentNSSI.put("operationId", variableOrEmpty(execution, "operationId"));
        currentNSSI.put("e2eServiceInstanceId", variableOrEmpty(execution, "serviceInstanceId"));
        currentNSSI.put("msoRequestId", variableOrEmpty(execution, "msoRequestId"));
        currentNSSI.put("globalSubscriberId", variableOrEmpty(execution, "globalSubscriberId"));
        currentNSSI.put("serviceType", variableOrEmpty(execution, "serviceType"));
        currentNSSI.put("serviceModelInfo", variableOrEmpty(execution, "serviceModelInfo"));
        currentNSSI.put("proportion", intVariable(execution, "proportion") * (currentIndex + 1));
        execution.setVariable("currentNSSI", currentNSSI);
        String msg = "Now we deal with nssiServiceInstanceId: %s, current Index: %s, current proportion:%s"
                .formatted(currentNSSI.get("nssiServiceInstanceId"), currentIndex, currentNSSI.get("proportion"));
        LOGGER.info(msg);
        LOGGER.trace(" *****%s Exit getCurrentNSSI *****".formatted(PREFIX));
    }

    /**
     * parse next nssi
     *
     * @param execution
     */
    public void parseNextNSSI(DelegateExecution execution) {
        LOGGER.trace(" *****%s Start parseNextNSSI *****".formatted(PREFIX));
        if (execution.getVariable("WorkflowException") != null) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, "current job failure!");
        }
        int currentIndex = intVariable(execution, "currentNSSIIndex");
        List<ServiceInstance> nssiInstanceList = listVariable(execution, "nssiInstanceList");
        int nextIndex = ++currentIndex;
        LOGGER.info("nextIndex: %s".formatted(nextIndex));
        if (nextIndex >= nssiInstanceList.size()) {
            execution.setVariable("isAllNSSIFinished", "true");
        } else {
            execution.setVariable("isAllNSSIFinished", "false");
            execution.setVariable("currentNSSIIndex", nextIndex);
        }
        LOGGER.trace(" *****%s Exit parseNextNSSI *****".formatted(PREFIX));
    }

    /**
     * query AAI
     *
     * @param execution
     * @param aaiObjectName
     * @param instanceId
     * @return AAIResultWrapper
     */
    private AAIResultWrapper queryAAI(DelegateExecution execution, AAIObjectName aaiObjectName, String instanceId,
            String errorMsg) {
        LOGGER.trace(" *****%s Start queryAAI *****".formatted(PREFIX));
        String globalSubscriberId = stringVariable(execution, "globalSubscriberId");
        String serviceType = stringVariable(execution, "serviceType");

        org.onap.aaiclient.client.generated.fluentbuilders.ServiceInstance serviceInstanceType = AAIFluentTypeBuilder
                .business().customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(instanceId);
        AAIBaseResourceUri<?, ?> uri;
        if (aaiObjectName == Types.ALLOTTED_RESOURCE) {
            uri = AAIUriFactory.createResourceUri(serviceInstanceType.allottedResources());
        } else if (aaiObjectName == Types.SLICE_PROFILES) {
            uri = AAIUriFactory.createResourceUri(serviceInstanceType.sliceProfiles());
        } else {
            uri = AAIUriFactory.createResourceUri(serviceInstanceType);
        }
        if (!getAAIClient().exists(uri)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, errorMsg);
        }
        AAIResultWrapper wrapper = getAAIClient().get(uri, NotFoundException.class);
        LOGGER.trace(" *****%s Exit queryAAI *****".formatted(PREFIX));
        return wrapper;
    }

    public void terminateNSIQuery(DelegateExecution execution) throws IOException {
        LOGGER.debug("Start terminateNSIQuery");

        // return

        // To test
        String requestId = stringVariable(execution, "msoRequestId");
        String nxlId = stringVariable(execution, "nsiId");
        // String nxlId = currentNSSI.get("nsiServiceInstanceId")
        String nxlType = "NSI";
        String messageType = "nsiTerminationResponse";
        String serviceInstanceId = stringVariable(execution, "serviceInstanceId");

        String authHeader = "";
        String basicAuth = UrnPropertiesReader.getVariable("mso.oof.auth", execution);
        String msokey = UrnPropertiesReader.getVariable("mso.msoKey", execution);

        String basicAuthValue = (String) utils.encrypt(basicAuth, msokey);
        if (basicAuthValue != null) {
            LOGGER.debug("Obtained BasicAuth username and password for OOF: " + basicAuthValue);
            try {
                authHeader = (String) utils.getBasicAuth(basicAuthValue, msokey);
                execution.setVariable("BasicAuthHeaderValue", authHeader);
            } catch (Exception ex) {
                LOGGER.debug("Unable to encode username and password string: " + ex);
                exceptionUtil.buildAndThrowWorkflowException(execution, 401,
                        "Internal Error - Unable to " + "encode username and password string");
            }
        } else {
            LOGGER.debug("Unable to obtain BasicAuth - BasicAuth value null");
            exceptionUtil.buildAndThrowWorkflowException(execution, 401, "Internal Error - BasicAuth " + "value null");
        }
        String oofUrl = UrnPropertiesReader.getVariable("mso.adapters.oof.endpoint", execution);
        URL requestUrl = new URL(oofUrl);
        String oofRequest =
                oofUtils.buildTerminateNxiRequest(requestId, nxlId, nxlType, messageType, serviceInstanceId);
        OofRequest oofPayload = new OofRequest();
        oofPayload.setApiPath("/api/oof/terminate/nxi/v1");
        oofPayload.setRequestDetails(oofRequest);
        String requestJson = mapper.writeValueAsString(oofPayload);
        HttpClient httpClient = new HttpClientFactory().newJsonClient(requestUrl, ONAPComponents.OOF);
        httpClient.addAdditionalHeader("Authorization", authHeader);
        Response httpResponse = httpClient.post(requestJson);

        int responseCode = httpResponse.getStatus();
        LOGGER.debug("OOF sync response code is: " + responseCode);

        if (responseCode != 200) {
            exceptionUtil.buildAndThrowWorkflowException(execution, responseCode,
                    "Received a Bad Sync Response from OOF.");
        }
        try {
            Map<?, ?> resMap = httpResponse.readEntity(Map.class);
            boolean terminateResponse = isTruthy(resMap.get("terminateResponse"));
            execution.setVariable("terminateNSI", terminateResponse);
        } catch (Exception ex) {
            LOGGER.debug("Failed to get terminate Response suggested by OOF.");
            exceptionUtil.buildAndThrowWorkflowException(execution, 401,
                    "Failed to get terminate Response suggested by OOF.");
        }
        LOGGER.debug("Finish terminateNSIQuery");
    }

    /**
     * If no nssi,delete NSI from AAI
     *
     * @param execution
     */
    public void deleteNSIInstance(DelegateExecution execution) {
        Map<?, ?> currentNSSI = (Map<?, ?>) execution.getVariable("currentNSSI");
        String nsiId = Objects.toString(currentNSSI.get("nsiServiceInstanceId"), null);
        List<String> nssiIdList = getNSSIIdList(execution, nsiId);
        try {
            if (0 == nssiIdList.size()) {
                AAIResourceUri serviceInstanceUri = AAIUriFactory.createResourceUri(
                        AAIFluentTypeBuilder.business().customer(stringVariable(execution, "globalSubscriberId"))
                                .serviceSubscription(stringVariable(execution, "serviceType")).serviceInstance(nsiId));
                getAAIClient().delete(serviceInstanceUri);
            }
        } catch (Exception ex) {
            LOGGER.debug("Failed to delete NSI instance.");
            exceptionUtil.buildAndThrowWorkflowException(execution, 401, "Failed to delete NSI instance.");
        }

    }

    private static String stringVariable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static int intVariable(DelegateExecution execution, String name) {
        Object value = execution.getVariable(name);
        return value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(value.toString().trim());
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> listVariable(DelegateExecution execution, String name) {
        return (List<T>) execution.getVariable(name);
    }

    private static List<Relationship> relationships(ServiceInstance service) {
        return service.getRelationshipList() == null ? List.of() : service.getRelationshipList().getRelationship();
    }

    private static Object variableOrEmpty(DelegateExecution execution, String name) {
        Object value = execution.getVariable(name);
        return isTruthy(value) ? value : "";
    }

    // Preserve Groovy truth for the JSON values exchanged with OOF and stored in process variables.
    private static boolean isTruthy(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof CharSequence) {
            return ((CharSequence) value).length() != 0;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0;
        }
        if (value instanceof Collection<?>) {
            return !((Collection<?>) value).isEmpty();
        }
        if (value instanceof Map<?, ?>) {
            return !((Map<?, ?>) value).isEmpty();
        }
        return value != null;
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public OofUtils getOofUtils() {
        return oofUtils;
    }

    public void setOofUtils(OofUtils oofUtils) {
        this.oofUtils = oofUtils;
    }

    public static final class GetAllottedResFromAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoDeleteSliceService().getAllottedResFromAAI(execution);
        }
    }

    public static final class GetNSIFromAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoDeleteSliceService().getNSIFromAAI(execution);
        }
    }

    public static final class GetNSSIListFromAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoDeleteSliceService().getNSSIListFromAAI(execution);
        }
    }

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoDeleteSliceService().preProcessRequest(execution);
        }
    }

    public static final class GetCurrentNSSI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoDeleteSliceService().getCurrentNSSI(execution);
        }
    }

    public static final class ParseNextNSSI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoDeleteSliceService().parseNextNSSI(execution);
        }
    }

    public static final class QueryServiceProfileFromAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoDeleteSliceService().queryServiceProfileFromAAI(execution);
        }
    }

    public static final class TerminateNSIQuery implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoDeleteSliceService().terminateNSIQuery(execution);
        }
    }

    public static final class DeleteNSIInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) throws Exception {
            new DoDeleteSliceService().deleteNSIInstance(execution);
        }
    }
}
