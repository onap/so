/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 # Copyright (c) 2020, CMCC Technologies Co., Ltd.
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

import org.onap.aai.domain.yang.NetworkRoute;
import org.onap.so.beans.nsmf.ConnectionLink;
import org.onap.so.beans.nsmf.EndPoint;
import org.onap.so.beans.nsmf.NsiInfo;
import org.onap.so.beans.nsmf.SliceProfileAdapter;
import org.onap.so.beans.nsmf.TransportSliceNetwork;
import org.onap.so.beans.nsmf.oof.SubnetType;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import jakarta.ws.rs.NotFoundException;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aai.domain.yang.SliceProfile;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.beans.nsmf.AllocateAnNssi;
import org.onap.so.beans.nsmf.AllocateCnNssi;
import org.onap.so.beans.nsmf.AllocateTnNssi;
import org.onap.so.beans.nsmf.EsrInfo;
import org.onap.so.beans.nsmf.NssiResponse;
import org.onap.so.beans.nsmf.NssmfAdapterNBIRequest;
import org.onap.so.beans.nsmf.ServiceInfo;
import org.onap.so.beans.nsmf.SliceTaskInfo;
import org.onap.so.beans.nsmf.SliceTaskParamsAdapter;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isEmpty;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public class DoAllocateNSIandNSSI extends AbstractServiceTaskProcessor {

    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Logger logger = LoggerFactory.getLogger(DoAllocateNSIandNSSI.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    private JsonUtils jsonUtil = new JsonUtils();

    private AnNssmfUtils anNssmfUtils = new AnNssmfUtils();

    private AAIResourcesClient client = getAAIClient();

    /**
     * Pre Process the BPMN Flow Request Inclouds: generate the nsOperationKey generate the nsParameters
     */

    public void preProcessRequest(DelegateExecution execution) {
        String msg = "";
        logger.trace("Enter preProcessRequest()");
        Map<String, Object> nssiMap = new HashMap<>();
        Object count = execution.getVariable("nsstCount");
        int nsstCount = count instanceof Number ? ((Number) count).intValue() : Integer.parseInt((String) count);
        if (nsstCount == 6) {
            execution.setVariable("processFHandMH", true);
        } else {
            execution.setVariable("processFHandMH", false);
        }
        execution.setVariable("nssiMap", nssiMap);
        boolean isMoreNSSTtoProcess = true;
        execution.setVariable("isMoreNSSTtoProcess", isMoreNSSTtoProcess);
        List<String> nsstSequence = new ArrayList<>(Arrays.asList("cn"));
        execution.setVariable("nsstSequence", nsstSequence);
        logger.trace("Exit preProcessRequest");
    }

    /**
     * Process NSI options
     *
     * @param execution
     */
    public void retriveSliceOption(DelegateExecution execution) {
        logger.trace("Enter retriveSliceOption() of DoAllocateNSIandNSSI");

        boolean isNSIOptionAvailable;

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        if (isBlank(sliceParams.getSuggestNsiId())) {
            isNSIOptionAvailable = false;
        } else {
            isNSIOptionAvailable = true;
            execution.setVariable("nsiServiceInstanceId", sliceParams.getSuggestNsiId());
            execution.setVariable("nsiServiceInstanceName", sliceParams.getSuggestNsiName());
        }
        execution.setVariable("isNSIOptionAvailable", isNSIOptionAvailable);
        logger.trace("Exit retriveSliceOption() of DoAllocateNSIandNSSI");
    }

    /**
     * create nsi instance in aai
     *
     * @param execution
     */
    public void createNSIinAAI(DelegateExecution execution) {
        logger.debug("Enter CreateNSIinAAI in DoAllocateNSIandNSSI()");

        String sliceInstanceId = UUID.randomUUID().toString();
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        // set new nsiId to sliceParams suggestNsiId
        ServiceInstance nsi = new ServiceInstance();

        String sliceInstanceName = "nsi_" + execution.getVariable("sliceServiceInstanceName");
        String serviceType = profileProperty(sliceParams, "sST");
        String serviceStatus = "deactivated";
        String modelInvariantUuid = sliceParams.getNSTInfo().getInvariantUUID();
        String modelUuid = sliceParams.getNSTInfo().getUUID();
        String serviceFunction = profileProperty(sliceParams, "resourceSharingLevel");

        sliceParams.setSuggestNsiId(sliceInstanceId);
        sliceParams.setSuggestNsiName(sliceInstanceName);

        String uuiRequest = Objects.toString(execution.getVariable("uuiRequest"), null);
        String serviceInstanceLocationid =
                jsonUtil.getJsonValue(uuiRequest, "service.parameters.requestInputs.plmnIdList");
        String serviceRole = "nsi";

        execution.setVariable("sliceInstanceId", sliceInstanceId);
        nsi.setServiceInstanceId(sliceInstanceId);
        nsi.setServiceInstanceName(sliceInstanceName);
        nsi.setServiceType(serviceType);
        nsi.setOrchestrationStatus(serviceStatus);
        nsi.setModelInvariantId(modelInvariantUuid);
        nsi.setModelVersionId(modelUuid);
        nsi.setServiceInstanceLocationId(serviceInstanceLocationid);
        nsi.setServiceRole(serviceRole);
        nsi.setServiceFunction(serviceFunction);
        String msg;
        try {

            AAIResourceUri nsiServiceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                    .customer(Objects.toString(execution.getVariable("globalSubscriberId"), null))
                    .serviceSubscription(Objects.toString(execution.getVariable("subscriptionServiceType"), null))
                    .serviceInstance(sliceInstanceId));
            client.create(nsiServiceUri, nsi);

            execution.setVariable("nsiServiceUri", nsiServiceUri);

        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in DoAllocateNSIandNSSI.createNSIinAAI: " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        execution.setVariable("sliceTaskParams", sliceParams);

        logger.debug("Exit CreateNSIinAAI in DoAllocateNSIandNSSI()");
    }

    /**
     * create relationship between nsi and service profile instance
     *
     * @param execution
     */
    public void createRelationship(DelegateExecution execution) {
        // relation ship
        logger.debug("Enter createRelationship in DoAllocateNSIandNSSI");
        // String allottedResourceId = execution.getVariable("allottedResourceId")
        // SliceTaskParamsAdapter sliceParams =
        // (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams")
        String msg;
        try {

            AAIResourceUri nsiServiceUri = (AAIResourceUri) execution.getVariable("nsiServiceUri");
            logger.debug("Creating Allotted resource relationship, nsiServiceUri: " + nsiServiceUri.toString());

            // AAIResourceUri allottedResourceUri =
            // AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(Objects.toString(execution.getVariable("globalSubscriberId"),
            // null)).serviceSubscription(Objects.toString(execution.getVariable("subscriptionServiceType"),
            // null)).serviceInstance(sliceParams.getSuggestNsiId()).allottedResource(allottedResourceId))

            AAIResourceUri allottedResourceUri = (AAIResourceUri) execution.getVariable("allottedResourceUri");
            logger.debug(
                    "Creating Allotted resource relationship, allottedResourceUri: " + allottedResourceUri.toString());

            client.connect(allottedResourceUri, nsiServiceUri);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            msg = "Exception in DoAllocateNSIandNSSI.createRelationship. " + ex.getMessage();
            logger.info(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug("Exit createRelationship in DoAllocateNSIandNSSI");
    }

    /**
     *
     * @param execution
     */
    public void updateRelationship(DelegateExecution execution) {
        logger.debug("Enter update relationship in DoAllocateNSIandNSSI()");
        // todo: allottedResourceId
        String allottedResourceId = Objects.toString(execution.getVariable("allottedResourceId"), null);
        // Need to check whether nsi exist : Begin

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        String nsiServiceInstanceID = sliceParams.getSuggestNsiId();
        // sliceParams.setServiceId(nsiServiceInstanceID)

        AAIResourceUri nsiServiceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(Objects.toString(execution.getVariable("globalSubscriberId"), null))
                .serviceSubscription(Objects.toString(execution.getVariable("subscriptionServiceType"), null))
                .serviceInstance(nsiServiceInstanceID));

        try {
            AAIResultWrapper wrapper = client.get(nsiServiceUri, NotFoundException.class);
            Optional<ServiceInstance> si = wrapper.asBean(ServiceInstance.class);
            if (!si.isPresent()) {
                String msg = "NSI suggested in the option doesn't exist. " + nsiServiceInstanceID;
                logger.debug(msg);
                exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
            }

            // AAIResourceUri allottedResourceUri =
            // AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(Objects.toString(execution.getVariable("globalSubscriberId"),
            // null)).serviceSubscription(Objects.toString(execution.getVariable("subscriptionServiceType"),
            // null)).serviceInstance(sliceParams.getSuggestNsiId()).allottedResource(allottedResourceId))
            AAIResourceUri allottedResourceUri = (AAIResourceUri) execution.getVariable("allottedResourceUri");
            logger.debug("updateRelationship Allotted resource relationship, allottedResourceUri: "
                    + allottedResourceUri.toString());
            client.connect(allottedResourceUri, nsiServiceUri);

            execution.setVariable("sliceTaskParams", sliceParams);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception ex) {
            String msg = "NSI suggested in the option doesn't exist. " + nsiServiceInstanceID;
            logger.debug(msg);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, msg);
        }
        logger.debug("Exit update relationship in DoAllocateNSIandNSSI()");
    }

    /**
     * create RAN Slice Profile Instance
     *
     * @param execution
     */
    public void createAnSliceProfileInstance(DelegateExecution execution) {

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
        String serviceInstanceId = UUID.randomUUID().toString();
        execution.setVariable("ranSliceProfileInstanceId", serviceInstanceId); // todo:

        String oStatus = "deactivated";

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getAnSliceTaskInfo();
        sliceTaskInfo.setSliceInstanceId(serviceInstanceId);
        String sliceProfileName = "sliceprofile_an_" + sliceParams.getServiceName();

        // create slice profile
        ServiceInstance rspi = (ServiceInstance) createSliceProfileInstance(sliceTaskInfo, sliceProfileName, oStatus);

        // timestamp format YYYY-MM-DD hh:mm:ss
        rspi.setCreatedAt(LocalDateTime.now().format(TIMESTAMP_FORMAT));

        AAIResourceUri uri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                        .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));
        client.create(uri, rspi);

        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * create An Slice Profile
     *
     * @param execution
     */
    public void createAnSliceProfile(DelegateExecution execution) {

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
        // String serviceInstanceId = execution.getVariable("ranSliceProfileInstanceId")

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getAnSliceTaskInfo();
        SliceProfileAdapter anSliceProfile = sliceTaskInfo.getSliceProfile();

        String profileId = UUID.randomUUID().toString();
        anSliceProfile.setSliceProfileId(profileId);

        SliceProfile sliceProfile = new SliceProfile();
        sliceProfile.setProfileId(profileId);
        sliceProfile.setCoverageAreaTAList(anSliceProfile.getCoverageAreaTAList());
        setLegacyProfileField(sliceProfile, "setMaxNumberOfUEs", Integer.class, anSliceProfile.getMaxNumberOfUEs());
        sliceProfile.setLatency(anSliceProfile.getLatency());
        sliceProfile.setMaxNumberOfPDUSession(anSliceProfile.getMaxNumberOfPDUSession());
        sliceProfile.setExpDataRateDL(anSliceProfile.getExpDataRateDL());
        sliceProfile.setExpDataRateUL(anSliceProfile.getExpDataRateUL());
        sliceProfile.setAreaTrafficCapDL(anSliceProfile.getAreaTrafficCapDL());
        sliceProfile.setAreaTrafficCapUL(anSliceProfile.getAreaTrafficCapUL());
        sliceProfile.setOverallUserDensity(anSliceProfile.getOverallUserDensity());
        sliceProfile.setActivityFactor(anSliceProfile.getActivityFactor());
        sliceProfile.setUeMobilityLevel(anSliceProfile.getUeMobilityLevel());
        sliceProfile.setResourceSharingLevel(anSliceProfile.getResourceSharingLevel());
        sliceProfile.setCsAvailabilityTarget(anSliceProfile.getCsAvailabilityTarget());
        sliceProfile.setCsReliabilityMeanTime(anSliceProfile.getCsReliabilityMeanTime());
        sliceProfile.setExpDataRate(anSliceProfile.getExpDataRate());
        sliceProfile.setMsgSizeByte(anSliceProfile.getMsgSizeByte());
        sliceProfile.setTransferIntervalTarget(anSliceProfile.getTransferIntervalTarget());
        setLegacySurvivalTime(sliceProfile, anSliceProfile.getSurvivalTime());

        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType)
                .serviceInstance(sliceTaskInfo.getSliceInstanceId()).sliceProfile(profileId));
        client.create(uri, sliceProfile);
        execution.setVariable("sliceTaskParams", sliceParams);
    }

    public void createANEndpoint(DelegateExecution execution) {
        logger.debug("Enter createANEndpoint in DoAllocateNSIandNSSI()");
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getAnSliceTaskInfo();

        NetworkRoute route = new NetworkRoute();
        String routeId = UUID.randomUUID().toString();
        route.setRouteId(routeId);
        route.setType("endpoint");
        route.setRole("AN");
        route.setFunction("3gppTransportEP");
        route.setIpAddress(sliceTaskInfo.getSliceProfile().getIpAddress());
        route.setNextHop(sliceTaskInfo.getSliceProfile().getNextHopInfo());
        route.setLogicalInterfaceId(sliceTaskInfo.getSliceProfile().getLogicInterfaceId());
        route.setAddressFamily("ipv4");
        route.setPrefixLength(24);
        sliceTaskInfo.setEndPointId(routeId);

        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkRoute(routeId));
        client.create(uri, route);
        execution.setVariable("sliceTaskParams", sliceParams);
        logger.info("an endpointId:" + sliceParams.getAnSliceTaskInfo().getEndPointId());
    }

    public void createCNEndpoint(DelegateExecution execution) {
        logger.debug("Enter createCNNetworkRoute in DoAllocateNSIandNSSI()");
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getCnSliceTaskInfo();

        NetworkRoute route = new NetworkRoute();
        String routeId = UUID.randomUUID().toString();
        route.setRouteId(routeId);
        route.setType("endpoint");
        route.setRole("CN");
        route.setFunction("3gppTransportEP");
        route.setIpAddress(sliceTaskInfo.getSliceProfile().getIpAddress());
        route.setNextHop(sliceTaskInfo.getSliceProfile().getNextHopInfo());
        route.setLogicalInterfaceId(sliceTaskInfo.getSliceProfile().getLogicInterfaceId());
        route.setAddressFamily("ipv4");
        route.setPrefixLength(24);

        sliceTaskInfo.setEndPointId(routeId);
        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkRoute(routeId));
        client.create(uri, route);

        execution.setVariable("cnEndpointId", routeId);
        execution.setVariable("sliceTaskParams", sliceParams);
        logger.info("cn endpointId:" + sliceParams.getCnSliceTaskInfo().getEndPointId());
    }

    /**
     * prepare AllocateAnNssi
     *
     * @param execution
     */
    public void prepareAllocateAnNssi(DelegateExecution execution) {

        // todo:
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getAnSliceTaskInfo();

        NssmfAdapterNBIRequest nbiRequest = new NssmfAdapterNBIRequest();

        AllocateAnNssi allocateAnNssi = new AllocateAnNssi();
        allocateAnNssi.setSliceProfile(sliceTaskInfo.getSliceProfile().trans2AnProfile());
        allocateAnNssi.getSliceProfile().setSliceProfileId(sliceTaskInfo.getSliceInstanceId());
        allocateAnNssi.setNsstId(sliceTaskInfo.getNSSTInfo().getUUID());
        allocateAnNssi.setNssiId(sliceTaskInfo.getSuggestNssiId());
        allocateAnNssi.setNssiName("nssi_an" + execution.getVariable("sliceServiceInstanceName"));
        allocateAnNssi.setScriptName(sliceTaskInfo.getScriptName());
        NsiInfo nsiInfo = new NsiInfo();
        nsiInfo.setNsiId(sliceParams.getSuggestNsiId());
        nsiInfo.setNsiName(sliceParams.getSuggestNsiName());
        allocateAnNssi.setNsiInfo(nsiInfo);
        // endPoint
        EndPoint endPoint = new EndPoint();
        endPoint.setIpAddress(sliceTaskInfo.getSliceProfile().getIpAddress());
        endPoint.setLogicInterfaceId(sliceTaskInfo.getSliceProfile().getLogicInterfaceId());
        endPoint.setNextHopInfo(sliceTaskInfo.getSliceProfile().getNextHopInfo());
        allocateAnNssi.setEndPoint(endPoint);

        EsrInfo esrInfo = new EsrInfo();
        // todo: vendor and network
        esrInfo.setVendor(sliceTaskInfo.getVendor());
        esrInfo.setNetworkType(sliceTaskInfo.getNetworkType());

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        // todo: service info
        ServiceInfo serviceInfo = ServiceInfo.builder().globalSubscriberId(globalSubscriberId)
                .subscriptionServiceType(subscriptionServiceType).nsiId(sliceParams.getSuggestNsiId())
                .serviceInvariantUuid(sliceTaskInfo.getNSSTInfo().getInvariantUUID())
                .serviceUuid(sliceTaskInfo.getNSSTInfo().getUUID()).sST(sliceServiceType(sliceTaskInfo, sliceParams))
                .nssiName(!isEmpty(sliceTaskInfo.getSuggestNssiId()) ? sliceTaskInfo.getNSSTInfo().getName()
                        : allocateAnNssi.getNssiName())
                .nssiId(sliceTaskInfo.getSuggestNssiId())
                .resourceSharingLevel(profileProperty(sliceParams, "resourceSharingLevel")).build();

        nbiRequest.setServiceInfo(serviceInfo);
        nbiRequest.setEsrInfo(esrInfo);
        nbiRequest.setAllocateAnNssi(allocateAnNssi);

        execution.setVariable("AnAllocateNssiNbiRequest", nbiRequest);
        execution.setVariable("anSliceTaskInfo", sliceTaskInfo);
        execution.setVariable("anSubnetType", SubnetType.AN);
    }

    /**
     * create RAN Slice Profile Instance
     *
     * @param execution
     */
    public void createCnSliceProfileInstance(DelegateExecution execution) {

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
        String serviceInstanceId = UUID.randomUUID().toString();
        execution.setVariable("cnSliceProfileInstanceId", serviceInstanceId); // todo:

        String oStatus = "deactivated";

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getCnSliceTaskInfo();
        sliceTaskInfo.setSliceInstanceId(serviceInstanceId);
        String sliceProfileName = "sliceprofile_cn_" + sliceParams.getServiceName();

        // create slice profile
        ServiceInstance rspi = (ServiceInstance) createSliceProfileInstance(sliceTaskInfo, sliceProfileName, oStatus);

        // timestamp format YYYY-MM-DD hh:mm:ss
        rspi.setCreatedAt(LocalDateTime.now().format(TIMESTAMP_FORMAT));

        execution.setVariable("communicationServiceInstance", rspi);

        AAIResourceUri uri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                        .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));
        client.create(uri, rspi);
        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * create Cn Slice Profile
     *
     * @param execution
     */
    public void createCnSliceProfile(DelegateExecution execution) {

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);
        // String serviceInstanceId = execution.getVariable("ranSliceProfileInstanceId")

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getCnSliceTaskInfo();
        SliceProfileAdapter cnSliceProfile = sliceTaskInfo.getSliceProfile();

        String profileId = UUID.randomUUID().toString();
        cnSliceProfile.setSliceProfileId(profileId);

        SliceProfile sliceProfile = new SliceProfile();
        sliceProfile.setProfileId(profileId);
        sliceProfile.setCoverageAreaTAList(cnSliceProfile.getCoverageAreaTAList());
        setLegacyProfileField(sliceProfile, "setMaxNumberOfUEs", Integer.class, cnSliceProfile.getMaxNumberOfUEs());
        sliceProfile.setLatency(cnSliceProfile.getLatency());
        sliceProfile.setMaxNumberOfPDUSession(cnSliceProfile.getMaxNumberOfPDUSession());
        sliceProfile.setExpDataRateDL(cnSliceProfile.getExpDataRateDL());
        sliceProfile.setExpDataRateUL(cnSliceProfile.getExpDataRateUL());
        sliceProfile.setAreaTrafficCapDL(cnSliceProfile.getAreaTrafficCapDL());
        sliceProfile.setAreaTrafficCapUL(cnSliceProfile.getAreaTrafficCapUL());
        sliceProfile.setOverallUserDensity(cnSliceProfile.getOverallUserDensity());
        sliceProfile.setActivityFactor(cnSliceProfile.getActivityFactor());
        sliceProfile.setUeMobilityLevel(cnSliceProfile.getUeMobilityLevel());
        sliceProfile.setResourceSharingLevel(cnSliceProfile.getResourceSharingLevel());
        sliceProfile.setCsAvailabilityTarget(cnSliceProfile.getCsAvailabilityTarget());
        sliceProfile.setCsReliabilityMeanTime(cnSliceProfile.getCsReliabilityMeanTime());
        sliceProfile.setExpDataRate(cnSliceProfile.getExpDataRate());
        sliceProfile.setMsgSizeByte(cnSliceProfile.getMsgSizeByte());
        sliceProfile.setTransferIntervalTarget(cnSliceProfile.getTransferIntervalTarget());
        setLegacySurvivalTime(sliceProfile, cnSliceProfile.getSurvivalTime());

        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType)
                .serviceInstance(sliceTaskInfo.getSliceInstanceId()).sliceProfile(profileId));
        client.create(uri, sliceProfile);
        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * prepare AllocateCnNssi
     *
     * @param execution
     */
    public void prepareAllocateCnNssi(DelegateExecution execution) {

        // todo:
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getCnSliceTaskInfo();

        NssmfAdapterNBIRequest nbiRequest = new NssmfAdapterNBIRequest();

        AllocateCnNssi allocateCnNssi = new AllocateCnNssi();
        allocateCnNssi.setNsstId(sliceTaskInfo.getNSSTInfo().getUUID());
        allocateCnNssi.setNssiId(sliceTaskInfo.getSuggestNssiId());
        allocateCnNssi.setNssiName("nssi_cn" + execution.getVariable("sliceServiceInstanceName"));
        allocateCnNssi.setSliceProfile(sliceTaskInfo.getSliceProfile().trans2CnProfile());
        allocateCnNssi.getSliceProfile().setSliceProfileId(sliceTaskInfo.getSliceInstanceId());
        allocateCnNssi.setScriptName(sliceTaskInfo.getScriptName());

        NsiInfo nsiInfo = new NsiInfo();
        nsiInfo.setNsiId(sliceParams.getSuggestNsiId());
        nsiInfo.setNsiName(sliceParams.getSuggestNsiName());
        allocateCnNssi.setNsiInfo(nsiInfo);
        // endPoint
        EndPoint endPoint = new EndPoint();
        endPoint.setIpAddress(sliceTaskInfo.getSliceProfile().getIpAddress());
        endPoint.setLogicInterfaceId(sliceTaskInfo.getSliceProfile().getLogicInterfaceId());
        endPoint.setNextHopInfo(sliceTaskInfo.getSliceProfile().getNextHopInfo());
        allocateCnNssi.setEndPoint(endPoint);

        EsrInfo esrInfo = new EsrInfo();
        // todo: vendor and network
        esrInfo.setVendor(sliceTaskInfo.getVendor());
        esrInfo.setNetworkType(sliceTaskInfo.getNetworkType());

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        // todo: service info
        ServiceInfo serviceInfo = new ServiceInfo();
        serviceInfo.setGlobalSubscriberId(globalSubscriberId);
        serviceInfo.setSubscriptionServiceType(subscriptionServiceType);
        serviceInfo.setNsiId(sliceParams.getSuggestNsiId());
        serviceInfo.setServiceInvariantUuid(sliceTaskInfo.getNSSTInfo().getInvariantUUID());
        serviceInfo.setServiceUuid(sliceTaskInfo.getNSSTInfo().getUUID());
        serviceInfo.setNssiId(sliceTaskInfo.getSuggestNssiId()); // if shared
        serviceInfo.setSST(sliceServiceType(sliceTaskInfo, sliceParams));
        serviceInfo.setNssiName(allocateCnNssi.getNssiName());
        serviceInfo.setResourceSharingLevel(profileProperty(sliceParams, "resourceSharingLevel"));

        nbiRequest.setServiceInfo(serviceInfo);
        nbiRequest.setEsrInfo(esrInfo);
        nbiRequest.setAllocateCnNssi(allocateCnNssi);

        execution.setVariable("CnAllocateNssiNbiRequest", nbiRequest);
        execution.setVariable("cnSliceTaskInfo", sliceTaskInfo);
        execution.setVariable("cnSubnetType", SubnetType.CN);
    }

    /**
     * create TN Slice Profile Instance
     *
     * @param execution
     */
    public void createTnBHSliceProfileInstance(DelegateExecution execution) {
        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        String oStatus = "deactivated";

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getTnBHSliceTaskInfo();
        String serviceInstanceId = UUID.randomUUID().toString();

        sliceTaskInfo.setSliceInstanceId(serviceInstanceId);
        String sliceProfileName = "sliceprofile_tn_" + sliceParams.getServiceName();
        // execution.setVariable("cnSliceProfileInstanceId", serviceInstanceId) //todo:

        // create slice profile
        ServiceInstance rspi = (ServiceInstance) createSliceProfileInstance(sliceTaskInfo, sliceProfileName, oStatus);

        // timestamp format YYYY-MM-DD hh:mm:ss
        rspi.setCreatedAt(LocalDateTime.now().format(TIMESTAMP_FORMAT));

        execution.setVariable("communicationServiceInstance", rspi);

        AAIResourceUri uri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                        .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));
        client.create(uri, rspi);

        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * create Tn Slice Profile
     *
     * @param execution
     */
    public void createTnBHSliceProfile(DelegateExecution execution) {

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getTnBHSliceTaskInfo();

        SliceProfileAdapter tnSliceProfile = sliceTaskInfo.getSliceProfile();
        String profileId = UUID.randomUUID().toString();
        tnSliceProfile.setSliceProfileId(profileId);

        SliceProfile sliceProfile = new SliceProfile();
        sliceProfile.setProfileId(profileId);
        sliceProfile.setLatency(tnSliceProfile.getLatency());
        sliceProfile.setMaxBandwidth(tnSliceProfile.getMaxBandwidth());
        sliceProfile.setJitter(tnSliceProfile.getJitter());

        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType)
                .serviceInstance(sliceTaskInfo.getSliceInstanceId()).sliceProfile(profileId));
        client.create(uri, sliceProfile);

        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * prepare AllocateCnNssi
     *
     * @param execution
     */
    public void prepareAllocateTnBHNssi(DelegateExecution execution) {

        // todo:
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getTnBHSliceTaskInfo();

        NssmfAdapterNBIRequest nbiRequest = new NssmfAdapterNBIRequest();

        AllocateTnNssi allocateTnNssi = new AllocateTnNssi();
        allocateTnNssi.setNssiId(sliceTaskInfo.getSuggestNssiId());
        allocateTnNssi.setScriptName(sliceTaskInfo.getScriptName());
        // todo: AllocateTnNssi
        // todo: endPointId -> set into tn
        List<TransportSliceNetwork> transportSliceNetworks = new ArrayList<>();
        TransportSliceNetwork transportSliceNetwork = new TransportSliceNetwork();
        List<ConnectionLink> connectionLinks = new ArrayList<>();
        ConnectionLink connectionLink = new ConnectionLink();
        connectionLink.setTransportEndpointA(sliceParams.getAnSliceTaskInfo().getEndPointId());
        connectionLink.setTransportEndpointB(sliceParams.getCnSliceTaskInfo().getEndPointId());
        connectionLinks.add(connectionLink);
        transportSliceNetwork.setConnectionLinks(connectionLinks);
        transportSliceNetworks.add(transportSliceNetwork);
        allocateTnNssi.setTransportSliceNetworks(transportSliceNetworks);

        allocateTnNssi.setNetworkSliceInfos(null);
        allocateTnNssi.setSliceProfile(sliceTaskInfo.getSliceProfile().trans2TnProfile());
        allocateTnNssi.getSliceProfile().setDomainType(sliceTaskInfo.getSubnetType().getSubnetType());
        NsiInfo nsiInfo = new NsiInfo();
        nsiInfo.setNsiId(sliceParams.getSuggestNsiId());
        nsiInfo.setNsiName(sliceParams.getSuggestNsiName());
        allocateTnNssi.setNsiInfo(nsiInfo);

        // allocateTnNssi.networkSliceInfos

        EsrInfo esrInfo = new EsrInfo();
        esrInfo.setVendor(sliceTaskInfo.getVendor());
        esrInfo.setNetworkType(sliceTaskInfo.getNetworkType());

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        ServiceInfo serviceInfo = new ServiceInfo();
        serviceInfo.setGlobalSubscriberId(globalSubscriberId);
        serviceInfo.setSubscriptionServiceType(subscriptionServiceType);
        serviceInfo.setNsiId(sliceParams.getSuggestNsiId());
        serviceInfo.setServiceInvariantUuid(sliceTaskInfo.getNSSTInfo().getInvariantUUID());
        serviceInfo.setServiceUuid(sliceTaskInfo.getNSSTInfo().getUUID());
        serviceInfo.setNssiId(sliceTaskInfo.getSuggestNssiId());
        serviceInfo.setSST(sliceServiceType(sliceTaskInfo, sliceParams));
        serviceInfo.setNssiName("nssi_tn" + execution.getVariable("sliceServiceInstanceName"));
        serviceInfo.setResourceSharingLevel(profileProperty(sliceParams, "resourceSharingLevel"));

        nbiRequest.setServiceInfo(serviceInfo);
        nbiRequest.setEsrInfo(esrInfo);
        nbiRequest.setAllocateTnNssi(allocateTnNssi);

        execution.setVariable("TnBHAllocateNssiNbiRequest", nbiRequest);
        execution.setVariable("tnBHSliceTaskInfo", sliceTaskInfo);
        execution.setVariable("tnBHSubnetType", SubnetType.TN_BH);
    }

    /**
     * Update relationship between 1. NSI and NSSI 2. Slice Profile and Service Profile 3. SliceProfile and NSSI 4.
     * sliceProfile and endpoint
     *
     * @param execution
     */
    public void updateAnRelationship(DelegateExecution execution) {
        // todo:
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        NssiResponse result = (NssiResponse) execution.getVariable("anNssiAllocateResult");
        String nssiId = result.getNssiId();
        String nsiId = sliceParams.getSuggestNsiId();
        String sliceProfileInstanceId = sliceParams.getAnSliceTaskInfo().getSliceInstanceId();
        String serviceProfileInstanceId = sliceParams.getServiceId();
        String epId = sliceParams.getAnSliceTaskInfo().getEndPointId();
        // nsi id
        // todo: aai -> nssi -> relationship -> endPointId -> set into tn
        // String endPointId = getEndpointIdFromAAI(execution, nssiId)
        // execution.setVariable("endPointIdAn", endPointId)
        updateRelationship(execution, nsiId, nssiId);

        updateRelationship(execution, serviceProfileInstanceId, sliceProfileInstanceId);

        updateRelationship(execution, sliceProfileInstanceId, nssiId);

        updateEPRelationship(execution, nssiId, epId);

        updateEPRelationship(execution, sliceProfileInstanceId, epId);

        sliceParams.getAnSliceTaskInfo().setSuggestNssiId(nssiId);
        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * Update relationship between 1. NSI and NSSI 2. Slice Profile and Service Profile 3. SliceProfile and NSSI
     *
     * @param execution
     */
    public void updateCnRelationship(DelegateExecution execution) {
        // todo:
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        NssiResponse result = (NssiResponse) execution.getVariable("cnNssiAllocateResult");
        String nssiId = result.getNssiId();
        String nsiId = sliceParams.getSuggestNsiId();
        String sliceProfileInstanceId = sliceParams.getCnSliceTaskInfo().getSliceInstanceId();
        String serviceProfileInstanceId = sliceParams.getServiceId();
        String epId = sliceParams.getCnSliceTaskInfo().getEndPointId();
        // nsi id
        // todo: aai -> nssi -> relationship -> endPointId -> set into tn
        // String endPointId = getEndpointIdFromAAI(execution, nssiId)
        // execution.setVariable("endPointIdCn", endPointId)

        updateRelationship(execution, nsiId, nssiId);

        updateRelationship(execution, serviceProfileInstanceId, sliceProfileInstanceId);

        updateRelationship(execution, sliceProfileInstanceId, nssiId);

        updateEPRelationship(execution, nssiId, epId);

        updateEPRelationship(execution, sliceProfileInstanceId, epId);

        sliceParams.getCnSliceTaskInfo().setSuggestNssiId(nssiId);
        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * get endpoint Id from AAI by nssi id
     *
     * @param execution
     * @param nssiId
     * @return
     */

    /**
     * Update relationship between 1. NSI and NSSI 2. Slice Profile and Service Profile 3. SliceProfile and NSSI
     *
     * @param execution
     */
    public void updateTnBHRelationship(DelegateExecution execution) {
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        NssiResponse result = (NssiResponse) execution.getVariable("tnBHNssiAllocateResult");
        String nssiId = result.getNssiId();
        String nsiId = sliceParams.getSuggestNsiId();
        String sliceProfileInstanceId = sliceParams.getTnBHSliceTaskInfo().getSliceInstanceId();
        String serviceProfileInstanceId = sliceParams.getServiceId();
        // nsi id

        updateRelationship(execution, nsiId, nssiId);

        updateRelationship(execution, serviceProfileInstanceId, sliceProfileInstanceId);

        updateRelationship(execution, sliceProfileInstanceId, nssiId);

        sliceParams.getTnBHSliceTaskInfo().setSuggestNssiId(nssiId);
        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * sourceId -> targetId
     *
     * @param execution
     * @param sourceId
     * @param targetId
     */
    public void updateRelationship(DelegateExecution execution, String sourceId, String targetId) {
        // relation ship
        Relationship relationship = new Relationship();

        AAIResourceUri targetInstanceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(Objects.toString(execution.getVariable("globalSubscriberId"), null))
                .serviceSubscription(Objects.toString(execution.getVariable("subscriptionServiceType"), null))
                .serviceInstance(targetId));

        logger.debug("Creating relationship, targetInstanceUri: " + targetInstanceUri);

        relationship.setRelatedLink(targetInstanceUri.build().toString());

        AAIResourceUri sourceInstanceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(Objects.toString(execution.getVariable("globalSubscriberId"), null))
                .serviceSubscription(Objects.toString(execution.getVariable("subscriptionServiceType"), null))
                .serviceInstance(sourceId)).relationshipAPI();
        client.create(sourceInstanceUri, relationship);
    }

    /**
     * update endpoint relationship
     *
     * @param execution
     * @param sourceId
     * @param targetId
     */
    public void updateEPRelationship(DelegateExecution execution, String sourceId, String endpointId) {
        // relation ship
        Relationship relationship = new Relationship();

        AAIResourceUri endpointUri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().networkRoute(endpointId));

        logger.debug("Creating relationship, endpoint Uri: " + endpointUri + ",endpointId: " + endpointId);

        relationship.setRelatedLink(endpointUri.build().toString());

        AAIResourceUri sourceInstanceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(Objects.toString(execution.getVariable("globalSubscriberId"), null))
                .serviceSubscription(Objects.toString(execution.getVariable("subscriptionServiceType"), null))
                .serviceInstance(sourceId)).relationshipAPI();
        client.create(sourceInstanceUri, relationship);
    }

    public static Object createSliceProfileInstance(SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo,
            String sliceProfileName, String oStatus) {
        // create slice profile
        ServiceInstance rspi = new ServiceInstance();
        rspi.setServiceInstanceName(sliceProfileName);
        rspi.setServiceType(sliceTaskInfo.getSliceProfile().getSST());
        rspi.setServiceRole("slice-profile");
        rspi.setOrchestrationStatus(oStatus);
        rspi.setServiceInstanceLocationId(sliceTaskInfo.getSliceProfile().getPLMNIdList());
        rspi.setModelInvariantId(sliceTaskInfo.getNSSTInfo().getInvariantUUID());
        rspi.setModelVersionId(sliceTaskInfo.getNSSTInfo().getUUID());
        rspi.setWorkloadContext(sliceTaskInfo.getSubnetType().getSubnetType());
        rspi.setEnvironmentContext(sliceTaskInfo.getSliceProfile().getSNSSAIList());
        rspi.setServiceFunction(sliceTaskInfo.getSliceProfile().getResourceSharingLevel());

        // timestamp format YYYY-MM-DD hh:mm:ss
        rspi.setCreatedAt(LocalDateTime.now().format(TIMESTAMP_FORMAT));
        return rspi;
    }

    public void createTNEndPoints(DelegateExecution execution) {
        String sliceParams = Objects.toString(execution.getVariable("sliceParams"), null);
        List<String> endpoints = jsonUtil.StringArrayToList(jsonUtil.getJsonValue(sliceParams, "endPoints"));
        if (endpoints.isEmpty()) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 500, "End point info is empty");
        }
        execution.setVariable("tranportEp_ID_bh", UUID.randomUUID().toString());
        // The legacy helper never bound bh_endpoint and failed before writing endpoint inventory.
        throw new IllegalStateException("No such property: bh_endpoint for class: " + getClass().getName());
    }

    private static void setLegacyProfileField(SliceProfile profile, String setter, Class<?> parameter, Object value) {
        try {
            SliceProfile.class.getMethod(setter, parameter).invoke(profile, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("A&AI SliceProfile does not support " + setter, e);
        }
    }

    private static void setLegacySurvivalTime(SliceProfile profile, String survivalTime) {
        if (survivalTime == null) {
            profile.setSurvivalTime(null);
        } else {
            setLegacyProfileField(profile, "setSurvivalTime", String.class, survivalTime);
        }
    }

    /**
     * create TN Slice Profile Instance
     *
     * @param execution
     */
    public void createTnFHSliceProfileInstance(DelegateExecution execution) {
        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        String oStatus = "deactivated";

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getTnFHSliceTaskInfo();
        String serviceInstanceId = UUID.randomUUID().toString();

        sliceTaskInfo.setSliceInstanceId(serviceInstanceId);
        String sliceProfileName = "tn_fh" + sliceParams.getServiceName();
        // execution.setVariable("cnSliceProfileInstanceId", serviceInstanceId) //todo:

        // create slice profile
        ServiceInstance rspi = (ServiceInstance) createSliceProfileInstance(sliceTaskInfo, sliceProfileName, oStatus);

        // timestamp format YYYY-MM-DD hh:mm:ss
        rspi.setCreatedAt(LocalDateTime.now().format(TIMESTAMP_FORMAT));

        execution.setVariable("communicationServiceInstance", rspi);

        AAIResourceUri uri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                        .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));
        client.create(uri, rspi);

        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * create Tn Slice Profile
     *
     * @param execution
     */
    public void createTnFHSliceProfile(DelegateExecution execution) {

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getTnFHSliceTaskInfo();

        SliceProfileAdapter tnSliceProfile = sliceTaskInfo.getSliceProfile();
        String profileId = UUID.randomUUID().toString();
        tnSliceProfile.setSliceProfileId(profileId);

        SliceProfile sliceProfile = new SliceProfile();
        sliceProfile.setProfileId(profileId);
        sliceProfile.setLatency(tnSliceProfile.getLatency());
        sliceProfile.setMaxBandwidth(tnSliceProfile.getMaxBandwidth());
        sliceProfile.setJitter(tnSliceProfile.getJitter());

        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType)
                .serviceInstance(sliceTaskInfo.getSliceInstanceId()).sliceProfile(profileId));
        client.create(uri, sliceProfile);

        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * prepare AllocateCnNssi
     *
     * @param execution
     */
    public void prepareAllocateTnFHNssi(DelegateExecution execution) {

        // todo:
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getTnFHSliceTaskInfo();

        NssmfAdapterNBIRequest nbiRequest = new NssmfAdapterNBIRequest();

        AllocateTnNssi allocateTnNssi = new AllocateTnNssi();
        allocateTnNssi.setNssiId(sliceTaskInfo.getSuggestNssiId());
        // todo: AllocateTnNssi
        // todo: endPointId -> set into tn
        List<TransportSliceNetwork> transportSliceNetworks = new ArrayList<>();
        TransportSliceNetwork transportSliceNetwork = new TransportSliceNetwork();
        List<ConnectionLink> connectionLinks = new ArrayList<>();
        ConnectionLink connectionLink = new ConnectionLink();
        connectionLink.setTransportEndpointA(UUID.randomUUID().toString());
        connectionLink.setTransportEndpointB(UUID.randomUUID().toString());
        connectionLinks.add(connectionLink);
        transportSliceNetwork.setConnectionLinks(connectionLinks);
        transportSliceNetworks.add(transportSliceNetwork);
        allocateTnNssi.setTransportSliceNetworks(transportSliceNetworks);

        allocateTnNssi.setSliceProfile(sliceTaskInfo.getSliceProfile().trans2TnProfile());
        NsiInfo nsiInfo = new NsiInfo();
        nsiInfo.setNsiId(sliceParams.getSuggestNsiId());
        nsiInfo.setNsiName(sliceParams.getSuggestNsiName());
        allocateTnNssi.setNsiInfo(nsiInfo);

        EsrInfo esrInfo = new EsrInfo();
        esrInfo.setVendor(sliceTaskInfo.getVendor());
        esrInfo.setNetworkType(sliceTaskInfo.getNetworkType());

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        ServiceInfo serviceInfo = ServiceInfo.builder().globalSubscriberId(globalSubscriberId)
                .subscriptionServiceType(subscriptionServiceType).nsiId(sliceParams.getSuggestNsiId())
                .serviceInvariantUuid(sliceTaskInfo.getNSSTInfo().getInvariantUUID())
                .serviceUuid(sliceTaskInfo.getNSSTInfo().getUUID()).nssiId(sliceTaskInfo.getSuggestNssiId())
                .sST(sliceServiceType(sliceTaskInfo, sliceParams))
                .nssiName("nssi_tn_fh_" + execution.getVariable("sliceServiceInstanceName")).build();

        nbiRequest.setServiceInfo(serviceInfo);
        nbiRequest.setEsrInfo(esrInfo);
        nbiRequest.setAllocateTnNssi(allocateTnNssi);

        execution.setVariable("TnFHAllocateNssiNbiRequest", nbiRequest);
        execution.setVariable("tnFHSliceTaskInfo", sliceTaskInfo);
        execution.setVariable("tnFHSubnetType", SubnetType.TN_FH);
    }

    /**
     * Update relationship between 1. NSI and NSSI 2. Slice Profile and Service Profile 3. SliceProfile and NSSI
     *
     * @param execution
     */
    public void updateTnFHRelationship(DelegateExecution execution) {
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        NssiResponse result = (NssiResponse) execution.getVariable("tnFHNssiAllocateResult");
        String nssiId = result.getNssiId();
        String nsiId = sliceParams.getSuggestNsiId();
        String sliceProfileInstanceId = sliceParams.getTnFHSliceTaskInfo().getSliceInstanceId();
        String serviceProfileInstanceId = sliceParams.getServiceId();

        updateRelationship(execution, nsiId, nssiId);

        updateRelationship(execution, serviceProfileInstanceId, sliceProfileInstanceId);

        updateRelationship(execution, sliceProfileInstanceId, nssiId);

        sliceParams.getTnFHSliceTaskInfo().setSuggestNssiId(nssiId);
        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * create TN Slice Profile Instance
     *
     * @param execution
     */
    public void createTnMHSliceProfileInstance(DelegateExecution execution) {
        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        String oStatus = "deactivated";

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getTnMHSliceTaskInfo();
        String serviceInstanceId = UUID.randomUUID().toString();

        sliceTaskInfo.setSliceInstanceId(serviceInstanceId);
        String sliceProfileName = "tn_mh_" + sliceParams.getServiceName();
        ServiceInstance rspi = (ServiceInstance) createSliceProfileInstance(sliceTaskInfo, sliceProfileName, oStatus);

        rspi.setCreatedAt(LocalDateTime.now().format(TIMESTAMP_FORMAT));

        execution.setVariable("communicationServiceInstance", rspi);

        AAIResourceUri uri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(globalSubscriberId)
                        .serviceSubscription(subscriptionServiceType).serviceInstance(serviceInstanceId));
        client.create(uri, rspi);

        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * create Tn Slice Profile
     *
     * @param execution
     */
    public void createTnMHSliceProfile(DelegateExecution execution) {

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getTnMHSliceTaskInfo();

        SliceProfileAdapter tnSliceProfile = sliceTaskInfo.getSliceProfile();
        String profileId = UUID.randomUUID().toString();
        tnSliceProfile.setSliceProfileId(profileId);

        SliceProfile sliceProfile = new SliceProfile();
        sliceProfile.setProfileId(profileId);
        sliceProfile.setLatency(tnSliceProfile.getLatency());
        sliceProfile.setMaxBandwidth(tnSliceProfile.getMaxBandwidth());
        sliceProfile.setJitter(tnSliceProfile.getJitter());

        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(subscriptionServiceType)
                .serviceInstance(sliceTaskInfo.getSliceInstanceId()).sliceProfile(profileId));
        client.create(uri, sliceProfile);

        execution.setVariable("sliceTaskParams", sliceParams);
    }

    /**
     * prepare AllocateCnNssi
     *
     * @param execution
     */
    public void prepareAllocateTnMHNssi(DelegateExecution execution) {

        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");
        SliceTaskInfo<SliceProfileAdapter> sliceTaskInfo = sliceParams.getTnMHSliceTaskInfo();

        NssmfAdapterNBIRequest nbiRequest = new NssmfAdapterNBIRequest();

        AllocateTnNssi allocateTnNssi = new AllocateTnNssi();
        allocateTnNssi.setNssiId(sliceTaskInfo.getSuggestNssiId());
        List<TransportSliceNetwork> transportSliceNetworks = new ArrayList<>();
        TransportSliceNetwork transportSliceNetwork = new TransportSliceNetwork();
        List<ConnectionLink> connectionLinks = new ArrayList<>();
        ConnectionLink connectionLink = new ConnectionLink();
        connectionLink.setTransportEndpointA(UUID.randomUUID().toString());
        connectionLink.setTransportEndpointB(UUID.randomUUID().toString());
        connectionLinks.add(connectionLink);
        transportSliceNetwork.setConnectionLinks(connectionLinks);
        transportSliceNetworks.add(transportSliceNetwork);
        allocateTnNssi.setTransportSliceNetworks(transportSliceNetworks);

        allocateTnNssi.setSliceProfile(sliceTaskInfo.getSliceProfile().trans2TnProfile());
        NsiInfo nsiInfo = new NsiInfo();
        nsiInfo.setNsiId(sliceParams.getSuggestNsiId());
        nsiInfo.setNsiName(sliceParams.getSuggestNsiName());
        allocateTnNssi.setNsiInfo(nsiInfo);

        EsrInfo esrInfo = new EsrInfo();
        esrInfo.setVendor(sliceTaskInfo.getVendor());
        esrInfo.setNetworkType(sliceTaskInfo.getNetworkType());

        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String subscriptionServiceType = Objects.toString(execution.getVariable("subscriptionServiceType"), null);

        ServiceInfo serviceInfo = ServiceInfo.builder().globalSubscriberId(globalSubscriberId)
                .subscriptionServiceType(subscriptionServiceType).nsiId(sliceParams.getSuggestNsiId())
                .serviceInvariantUuid(sliceTaskInfo.getNSSTInfo().getInvariantUUID())
                .serviceUuid(sliceTaskInfo.getNSSTInfo().getUUID()).nssiId(sliceTaskInfo.getSuggestNssiId())
                .sST(sliceServiceType(sliceTaskInfo, sliceParams))
                .nssiName("nssi_tn_mh_" + execution.getVariable("sliceServiceInstanceName")).build();

        nbiRequest.setServiceInfo(serviceInfo);
        nbiRequest.setEsrInfo(esrInfo);
        nbiRequest.setAllocateTnNssi(allocateTnNssi);

        execution.setVariable("TnMHAllocateNssiNbiRequest", nbiRequest);
        execution.setVariable("tnMHSliceTaskInfo", sliceTaskInfo);
        execution.setVariable("tnMHSubnetType", SubnetType.TN_MH);
    }

    /**
     * Update relationship between 1. NSI and NSSI 2. Slice Profile and Service Profile 3. SliceProfile and NSSI
     *
     * @param execution
     */
    public void updateTnMHRelationship(DelegateExecution execution) {
        SliceTaskParamsAdapter sliceParams = (SliceTaskParamsAdapter) execution.getVariable("sliceTaskParams");

        NssiResponse result = (NssiResponse) execution.getVariable("tnMHNssiAllocateResult");
        String nssiId = result.getNssiId();
        String nsiId = sliceParams.getSuggestNsiId();
        String sliceProfileInstanceId = sliceParams.getTnMHSliceTaskInfo().getSliceInstanceId();
        String serviceProfileInstanceId = sliceParams.getServiceId();

        updateRelationship(execution, nsiId, nssiId);

        updateRelationship(execution, serviceProfileInstanceId, sliceProfileInstanceId);

        updateRelationship(execution, sliceProfileInstanceId, nssiId);

        sliceParams.getTnMHSliceTaskInfo().setSuggestNssiId(nssiId);
        execution.setVariable("sliceTaskParams", sliceParams);
    }

    private static String profileProperty(SliceTaskParamsAdapter params, String key) {
        return Objects.toString(params.getServiceProfile().get(key), null);
    }

    private static String sliceServiceType(SliceTaskInfo<SliceProfileAdapter> info, SliceTaskParamsAdapter params) {
        String type = info.getSliceProfile().getSST();
        return isEmpty(type) ? profileProperty(params, "sST") : type;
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

    public AnNssmfUtils getAnNssmfUtils() {
        return anNssmfUtils;
    }

    public void setAnNssmfUtils(AnNssmfUtils anNssmfUtils) {
        this.anNssmfUtils = anNssmfUtils;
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
            new DoAllocateNSIandNSSI().preProcessRequest(execution);
        }
    }

    public static final class RetriveSliceOption implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().retriveSliceOption(execution);
        }
    }

    public static final class CreateNSIinAAI implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createNSIinAAI(execution);
        }
    }

    public static final class UpdateRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().updateRelationship(execution);
        }
    }

    public static final class CreateRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createRelationship(execution);
        }
    }

    public static final class CreateAnSliceProfileInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createAnSliceProfileInstance(execution);
        }
    }

    public static final class CreateAnSliceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createAnSliceProfile(execution);
        }
    }

    public static final class CreateCnSliceProfileInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createCnSliceProfileInstance(execution);
        }
    }

    public static final class CreateCnSliceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createCnSliceProfile(execution);
        }
    }

    public static final class CreateTnBHSliceProfileInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createTnBHSliceProfileInstance(execution);
        }
    }

    public static final class CreateTnBHSliceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createTnBHSliceProfile(execution);
        }
    }

    public static final class UpdateTnBHRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().updateTnBHRelationship(execution);
        }
    }

    public static final class UpdateAnRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().updateAnRelationship(execution);
        }
    }

    public static final class UpdateCnRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().updateCnRelationship(execution);
        }
    }

    public static final class PrepareAllocateAnNssi implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().prepareAllocateAnNssi(execution);
        }
    }

    public static final class PrepareAllocateCnNssi implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().prepareAllocateCnNssi(execution);
        }
    }

    public static final class PrepareAllocateTnBHNssi implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().prepareAllocateTnBHNssi(execution);
        }
    }

    public static final class CreateANEndpoint implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createANEndpoint(execution);
        }
    }

    public static final class CreateCNEndpoint implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createCNEndpoint(execution);
        }
    }

    public static final class CreateTnFHSliceProfileInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createTnFHSliceProfileInstance(execution);
        }
    }

    public static final class CreateTnFHSliceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createTnFHSliceProfile(execution);
        }
    }

    public static final class PrepareAllocateTnFHNssi implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().prepareAllocateTnFHNssi(execution);
        }
    }

    public static final class UpdateTnFHRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().updateTnFHRelationship(execution);
        }
    }

    public static final class CreateTnMHSliceProfileInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createTnMHSliceProfileInstance(execution);
        }
    }

    public static final class CreateTnMHSliceProfile implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().createTnMHSliceProfile(execution);
        }
    }

    public static final class PrepareAllocateTnMHNssi implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().prepareAllocateTnMHNssi(execution);
        }
    }

    public static final class UpdateTnMHRelationship implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoAllocateNSIandNSSI().updateTnMHRelationship(execution);
        }
    }
}
