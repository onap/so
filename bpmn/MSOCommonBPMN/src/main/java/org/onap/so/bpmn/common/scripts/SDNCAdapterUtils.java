/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.bpmn.common.scripts;

import java.util.Objects;
import java.util.UUID;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.aai.domain.yang.L3Network;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

/**
 * @version 1.0
 *
 */
public class SDNCAdapterUtils {
    private static final Logger logger = LoggerFactory.getLogger(SDNCAdapterUtils.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();
    private MsoUtils msoUtils = new MsoUtils();

    public String SDNCAdapterFeatureRequest(DelegateExecution execution, String requestName, String action,
            String callbackURL, String serviceOperation, String timeoutValueInMinutes) {

        var request = AbstractServiceTaskProcessor.getVariable(execution, requestName);
        var requestInformation = (String) msoUtils.getNodeXml(request, "request-information", false);
        var serviceInformation = (String) msoUtils.getNodeXml(request, "service-information", false);
        var featureInformation = (String) msoUtils.getNodeXml(request, "feature-information", false);
        var featureParameters = (String) msoUtils.getNodeXml(request, "feature-parameters", false);

        Object requestId = execution.getVariable("testReqId"); // for junits
        if (requestId == null) {
            requestId = stringVariable(execution, "mso-request-id") + "-" + System.currentTimeMillis();
        }

        var svcInstanceId = execution.getVariable("mso-service-instance-id");

        var nnsRequestInformation = msoUtils.removeXmlNamespaces(requestInformation);
        var nnsServiceInformation = msoUtils.removeXmlNamespaces(serviceInformation);
        var nnsFeatureInformation = msoUtils.removeXmlNamespaces(featureInformation);
        var nnsFeatureParameters = msoUtils.removeXmlNamespaces(featureParameters);

        String sdncAdapterFeatureRequest = ("\n"
                + "\t\t\t\t<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:sdncadapterworkflow=\"http://openecomp.com/mso/workflow/schema/v1\"\n"
                + "\t\t\t\t\t\txmlns:sdncadapter=\"http://domain2.openecomp.com/workflow/sdnc/adapter/schema/v1\">\n"
                + "\t\t\t\t\t<sdncadapter:RequestHeader>\n"
                + "\t\t\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                + "\t\t\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                + "\t\t\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                + "\t\t\t\t\t\t<sdncadapter:SvcOperation>%s</sdncadapter:SvcOperation>\n"
                + "\t\t\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                + "\t\t\t\t\t</sdncadapter:RequestHeader>\n" + "\t\t\t\t\t<sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n"
                + "\t\t\t\t\t</sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t\t\t\t<sdncadapterworkflow:SDNCTimeOutValueInMinutes>%s</sdncadapterworkflow:SDNCTimeOutValueInMinutes>\n"
                + "\t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>\n" + "\t\t\t").formatted(
                        MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(svcInstanceId), MsoUtils.xmlEscape(action),
                        MsoUtils.xmlEscape(serviceOperation), MsoUtils.xmlEscape(callbackURL), nnsRequestInformation,
                        nnsServiceInformation, nnsFeatureInformation, nnsFeatureParameters,
                        MsoUtils.xmlEscape(timeoutValueInMinutes));
        sdncAdapterFeatureRequest = msoUtils.removeXmlPreamble(msoUtils.formatXml(sdncAdapterFeatureRequest));
        return sdncAdapterFeatureRequest;
    }

    public String SDNCAdapterActivateVnfRequest(DelegateExecution execution, String action, String callbackURL,
            String serviceOperation, String msoAction, String timeoutValueInMinutes) {

        String prefix = stringVariable(execution, "prefix");
        var request = AbstractServiceTaskProcessor.getVariable(execution, prefix + "Request");
        var requestInformation = (String) msoUtils.getNodeXml(request, "request-information", false);
        var serviceInformation = (String) msoUtils.getNodeXml(request, "service-information", false);
        var vnfInformationList = (String) msoUtils.getNodeXml(request, "vnf-information-list", false);

        Object requestId = execution.getVariable("testReqId"); // for junits
        if (requestId == null) {
            requestId = stringVariable(execution, "mso-request-id") + "-" + System.currentTimeMillis();
        }

        var svcInstanceId = execution.getVariable("mso-service-instance-id");

        var nnsRequestInformation = msoUtils.removeXmlNamespaces(requestInformation);
        var nnsServiceInformation = msoUtils.removeXmlNamespaces(serviceInformation);
        var nnsVnfInformationList = msoUtils.removeXmlNamespaces(vnfInformationList);

        String sdncAdapterActivateVnfRequest = ("\n"
                + "\t\t\t\t<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:sdncadapterworkflow=\"http://openecomp.com/mso/workflow/schema/v1\"\n"
                + "\t\t\t\t\t\txmlns:sdncadapter=\"http://domain2.openecomp.com/workflow/sdnc/adapter/schema/v1\">\n"
                + "\t\t\t\t\t<sdncadapter:RequestHeader>\n"
                + "\t\t\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                + "\t\t\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                + "\t\t\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                + "\t\t\t\t\t\t<sdncadapter:SvcOperation>%s</sdncadapter:SvcOperation>\n"
                + "\t\t\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                + "\t\t\t\t\t\t<sdncadapter:MsoAction>%s</sdncadapter:MsoAction>\n"
                + "\t\t\t\t\t</sdncadapter:RequestHeader>\n" + "\t\t\t\t\t<sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n"
                + "\t\t\t\t\t</sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t\t\t\t<sdncadapterworkflow:SDNCTimeOutValueInMinutes>%s</sdncadapterworkflow:SDNCTimeOutValueInMinutes>\n"
                + "\t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>\n" + "\t\t\t").formatted(
                        MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(svcInstanceId), MsoUtils.xmlEscape(action),
                        MsoUtils.xmlEscape(serviceOperation), MsoUtils.xmlEscape(callbackURL),
                        MsoUtils.xmlEscape(msoAction), nnsRequestInformation, nnsServiceInformation,
                        nnsVnfInformationList, MsoUtils.xmlEscape(timeoutValueInMinutes));
        sdncAdapterActivateVnfRequest = msoUtils.removeXmlPreamble(msoUtils.formatXml(sdncAdapterActivateVnfRequest));
        return sdncAdapterActivateVnfRequest;
    }

    public String SDNCAdapterL3ToHigherLayerRequest(DelegateExecution execution, String action, String callbackURL,
            String serviceOperation, String timeoutValueInMinutes) {

        String prefix = stringVariable(execution, "prefix");

        String requestAction = "torepl";
        if ("assign".equalsIgnoreCase(action)) {
            requestAction = "createTrinityBonding";
        } else if ("activate".equalsIgnoreCase(action)) {
            requestAction = "activateTrinityBonding";
        } else if ("delete".equalsIgnoreCase(action)) {
            requestAction = "deleteTrinityBonding";
        }

        String requestInformation = ("<request-information>\n" + "\t\t\t\t\t\t\t\t\t\t<request-id>%s</request-id>\n"
                + "\t\t\t\t\t\t\t\t\t\t<request-action>%s</request-action>\n"
                + "\t\t\t\t\t\t\t\t\t\t<source>%s</source>\n"
                + "\t\t\t\t\t\t\t\t\t\t<notification-url>%s</notification-url>\n"
                + "\t\t\t\t\t\t\t\t\t</request-information>").formatted(
                        MsoUtils.xmlEscape(execution.getVariable("mso-request-id")), requestAction,
                        MsoUtils.xmlEscape(execution.getVariable(prefix + "source")),
                        MsoUtils.xmlEscape(execution.getVariable(prefix + "notificationUrl")));

        var nnsRequestInformation = msoUtils.removeXmlNamespaces(requestInformation);

        Object requestId = execution.getVariable("testReqId"); // for junits
        if (requestId == null) {
            requestId = stringVariable(execution, "mso-request-id") + "-" + System.currentTimeMillis();
        }

        var svcInstanceId = execution.getVariable("mso-service-instance-id");

        // Build Service Information
        // Send serviceName from CANOPI to sdnc for service-type
        String serviceInformation =
                ("<service-information>\n" + "\t\t\t\t\t\t\t\t\t      <service-type>%s</service-type>\n"
                        + "\t\t\t\t\t\t\t\t\t      <service-instance-id>%s</service-instance-id>\n"
                        + "\t\t\t\t\t\t\t\t\t      <subscriber-name>%s</subscriber-name>\n"
                        + "\t\t\t\t\t\t\t\t\t      <subscriber-global-id>%s</subscriber-global-id>\n"
                        + "\t\t\t\t\t\t\t\t\t</service-information>").formatted(
                                MsoUtils.xmlEscape(execution.getVariable(prefix + "serviceName")),
                                MsoUtils.xmlEscape(svcInstanceId),
                                MsoUtils.xmlEscape(execution.getVariable(prefix + "subscriberName")),
                                MsoUtils.xmlEscape(execution.getVariable(prefix + "subscriberGlobalId")));

        // Build Additional Information - vpn or vni
        // Send serviceType from CANOPI to SDNC for nbnc-request-information service-type
        var service = execution.getVariable(prefix + "serviceType");
        var customerId = execution.getVariable(prefix + "customerId");
        var vpnId = execution.getVariable(prefix + "vpnId");
        var vpnRt = execution.getVariable(prefix + "vpnRt");
        var vpnService = execution.getVariable(prefix + "vpnService");
        var vpnRegion = execution.getVariable(prefix + "vpnRegion");
        String additionalInfo = "";
        if ("assign".equalsIgnoreCase(action)) {
            additionalInfo = ("<vpn-data-list>\n" + "\t\t\t\t\t\t\t\t\t<vpn-id>%s</vpn-id>\n"
                    + "\t\t\t\t\t\t\t\t\t<vpn-rt>%s</vpn-rt>\n" + "\t\t\t\t\t\t\t\t\t<vpn-service>%s</vpn-service>\n"
                    + "\t\t\t\t\t\t\t\t\t<vpn-region>%s</vpn-region>\n" + "\t\t\t\t\t\t\t \t</vpn-data-list>")
                            .formatted(MsoUtils.xmlEscape(vpnId), MsoUtils.xmlEscape(vpnRt),
                                    MsoUtils.xmlEscape(vpnService), MsoUtils.xmlEscape(vpnRegion));
        } else if ("activate".equalsIgnoreCase(action) || "delete".equalsIgnoreCase(action)) {
            var vniId = execution.getVariable(prefix + "vniId");
            additionalInfo = ("<vni-id>%s</vni-id>").formatted(MsoUtils.xmlEscape(vniId));
        }

        // Set Interface Status
        String interfaceStatus = "DISABLE";
        if ("activate".equalsIgnoreCase(action)) {
            interfaceStatus = "ENABLE";
        }

        // Build SDNC Adapter Request
        String sdncAdapterL3ToHLRequest = ("\n"
                + "\t\t\t\t<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:sdncadapterworkflow=\"http://openecomp.com/mso/workflow/schema/v1\"\n"
                + "\t\t\t\t\t\txmlns:sdncadapter=\"http://domain2.openecomp.com/workflow/sdnc/adapter/schema/v1\">\n"
                + "\t\t\t\t\t<sdncadapter:RequestHeader>\n"
                + "\t\t\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                + "\t\t\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                + "\t\t\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                + "\t\t\t\t\t\t<sdncadapter:SvcOperation>%s</sdncadapter:SvcOperation>\n"
                + "\t\t\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                + "\t\t\t\t\t</sdncadapter:RequestHeader>\n" + "\t\t\t\t\t<sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n" + "\t\t                <nbnc-request-information>\n"
                + "\t\t\t\t\t\t\t<service-type>%s</service-type>\n" + "\t\t\t\t\t\t\t<customer-id>%s</customer-id>\n"
                + "\t\t\t\t\t\t\t<interface-status>%s</interface-status>\n" + "\t\t\t\t\t\t\t%s\n"
                + "\t\t\t\t\t\t</nbnc-request-information>\n" + "\t\t\t\t\t</sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t\t\t\t<sdncadapterworkflow:SDNCTimeOutValueInMinutes>%s</sdncadapterworkflow:SDNCTimeOutValueInMinutes>\n"
                + "\t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>\n" + "\t\t\t").formatted(
                        MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(svcInstanceId), MsoUtils.xmlEscape(action),
                        MsoUtils.xmlEscape(serviceOperation), MsoUtils.xmlEscape(callbackURL), nnsRequestInformation,
                        serviceInformation, MsoUtils.xmlEscape(service), MsoUtils.xmlEscape(customerId),
                        MsoUtils.xmlEscape(interfaceStatus), additionalInfo, MsoUtils.xmlEscape(timeoutValueInMinutes));
        sdncAdapterL3ToHLRequest = msoUtils.removeXmlPreamble(msoUtils.formatXml(sdncAdapterL3ToHLRequest));

        return sdncAdapterL3ToHLRequest;
    }

    /**
     * Builds an SDNC "reserve" request and stores it in the specified execution variable.
     *
     * @param execution the execution
     * @param action the type of action: reserve, turnup, etc
     * @param resultVar the execution variable in which the result will be stored
     */
    public void sdncReservePrep(DelegateExecution execution, String action, String resultVar) {
        sdncReservePrep(execution, action, resultVar, false);
    }

    /**
     * Builds an SDNC "reserve" request and stores it in the specified execution variable.
     *
     * @param execution the execution
     * @param action the type of action: reserve, turnup, etc
     * @param resultVar the execution variable in which the result will be stored
     * @param isAic3 boolean to indicate whether request is for AIC3.0
     */
    public void sdncReservePrep(DelegateExecution execution, String action, String resultVar, boolean isAic3) {
        sdncPrep(execution, resultVar, action, "service-configuration-operation", null, isAic3);
    }

    /**
     * Builds a basic SDNC request and stores it in the specified execution variable.
     *
     * @param execution the execution
     * @param resultVar the execution variable in which the result will be stored
     * @param svcAction the svcAction element value
     * @param svcOperation the svcOperation element value
     * @param additionalData additional XML content to be inserted into the RequestData element (may be null)
     */
    public void sdncPrep(DelegateExecution execution, String resultVar, String svcAction, String svcOperation,
            String additionalData) {
        sdncPrep(execution, resultVar, svcAction, svcOperation, additionalData, false);
    }

    /**
     * Builds a basic SDNC request and stores it in the specified execution variable.
     *
     * @param execution the execution
     * @param resultVar the execution variable in which the result will be stored
     * @param svcAction the svcAction element value
     * @param svcOperation the svcOperation element value
     * @param additionalData additional XML content to be inserted into the RequestData element (may be null)
     * @param isAic3 boolean to indicate whether request is for AIC3.0
     */
    public void sdncPrep(DelegateExecution execution, String resultVar, String svcAction, String svcOperation,
            String additionalData, boolean isAic3) {
        var method = getClass().getSimpleName() + ".sdncPrep(" + "execution=" + execution.getId() + ", resultVar="
                + resultVar + ", svcAction=" + svcAction + ", svcOperation=" + svcOperation + ", additionalData="
                + (additionalData == null ? "no" : "yes") + ")";

        logger.trace("Entered " + method);

        try {
            String prefix = stringVariable(execution, "prefix");
            var request = AbstractServiceTaskProcessor.getVariable(execution, prefix + "Request");
            var requestInformation = (String) msoUtils.getNodeXml(request, "request-information", false);
            var serviceInformation = (String) msoUtils.getNodeXml(request, "service-information", false);
            var serviceParameters = msoUtils.getChildNodes(request, "service-parameters");
            Object requestAction = (String) msoUtils.getNodeText(request, "request-action");

            Object requestId = execution.getVariable("testReqId"); // for junits
            if (requestId == null) {
                requestId = stringVariable(execution, "mso-request-id") + "-" + System.currentTimeMillis();
            }

            var svcInstanceId = execution.getVariable("mso-service-instance-id");
            var msoAction = "gammainternet";

            var callbackUrl = (String) UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (callbackUrl == null || callbackUrl.trim().isEmpty()) {
                logger.error(LoggingAnchor.FOUR, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                        "mso:workflow:sdncadapter:callback URN is not set", "BPMN", ErrorCode.UnknownError.getValue());
                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                        "Internal Error - During PreProcess Request");
            }

            var l2HomingInformation = (String) msoUtils.getNodeXml(request, "l2-homing-information", false);
            var internetEvcAccessInformation =
                    (String) msoUtils.getNodeXml(request, "internet-evc-access-information", false);
            var vrLan = (String) msoUtils.getNodeXml(request, "vr-lan", false);
            var upceVmsServiceInfo = (String) msoUtils.getNodeXml(request, "ucpe-vms-service-information", false);

            var nnsRequestInformation = msoUtils.removeXmlNamespaces(requestInformation);
            var nnsServiceInformation = msoUtils.removeXmlNamespaces(serviceInformation);
            String nnsl2HomingInformation = msoUtils.removeXmlNamespaces(l2HomingInformation);
            var nnsInternetEvcAccessInformation = msoUtils.removeXmlNamespaces(internetEvcAccessInformation);
            var nnsVrLan = msoUtils.removeXmlNamespaces(vrLan);
            var nnsUpceVmsServiceInfo = msoUtils.removeXmlNamespaces(upceVmsServiceInfo);
            var nnsVnfInformationList = msoUtils.removeXmlNamespaces(vrLan);
            String nnsInternetSvcChangeDetails = "";

            if (requestAction != null && requestAction.equals("ChangeLayer3ServiceProvRequest")) {
                var internetSvcChangeDetails = msoUtils.removeXmlNamespaces(serviceParameters);
                nnsInternetSvcChangeDetails = ("<internet-service-change-details>\n" + "\t\t\t\t\t\t\t%s\n"
                        + "\t\t\t\t\t\t</internet-service-change-details>").formatted(internetSvcChangeDetails);
            }

            if (additionalData == null) {
                additionalData = "";
            }

            if (isAic3) {
                nnsl2HomingInformation = updateHomingInfo(nnsl2HomingInformation, "AIC3.0");
            } else {
                nnsl2HomingInformation = updateHomingInfo(nnsl2HomingInformation, "AIC2.X");
            }

            String content = ("\n"
                    + "\t\t\t\t<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:sdncadapterworkflow=\"http://openecomp.com/mso/workflow/schema/v1\"\n"
                    + "\t\t\t\t\t\txmlns:sdncadapter=\"http://domain2.openecomp.com/workflow/sdnc/adapter/schema/v1\">\n"
                    + "\t\t\t\t\t<sdncadapter:RequestHeader>\n"
                    + "\t\t\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                    + "\t\t\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                    + "\t\t\t\t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                    + "\t\t\t\t\t\t<sdncadapter:SvcOperation>%s</sdncadapter:SvcOperation>\n"
                    + "\t\t\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                    + "\t\t\t\t\t\t<sdncadapter:MsoAction>%s</sdncadapter:MsoAction>\n"
                    + "\t\t\t\t\t</sdncadapter:RequestHeader>\n" + "\t\t\t\t\t<sdncadapterworkflow:SDNCRequestData>\n"
                    + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n"
                    + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t\t%s\n"
                    + "\t\t\t\t\t\t%s\n" + "\t\t\t\t\t</sdncadapterworkflow:SDNCRequestData>\n"
                    + "\t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>\n" + "\t\t\t").formatted(
                            MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(svcInstanceId),
                            MsoUtils.xmlEscape(svcAction), MsoUtils.xmlEscape(svcOperation),
                            MsoUtils.xmlEscape(callbackUrl), MsoUtils.xmlEscape(msoAction), additionalData,
                            nnsRequestInformation, nnsServiceInformation, nnsl2HomingInformation,
                            nnsInternetEvcAccessInformation, nnsVrLan, nnsUpceVmsServiceInfo, nnsVnfInformationList,
                            nnsInternetSvcChangeDetails);

            content = msoUtils.removeXmlPreamble(msoUtils.formatXml(content));
            execution.setVariable(resultVar, content);
            logger.debug(resultVar + " = " + System.lineSeparator() + content);

            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(), "Exception is:\n" + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 5000, "Internal Error");
        }
    }

    public String updateHomingInfo(String homingInfo, String aicVersion) {
        String newHomingInfo;
        if (homingInfo == null || homingInfo.trim().length() == 0) {
            newHomingInfo =
                    "<l2-homing-information><aic-version>" + aicVersion + "</aic-version></l2-homing-information>";
        } else {
            newHomingInfo = homingInfo.substring(0, homingInfo.indexOf("</l2-homing-information>")) + "<aic-version>"
                    + aicVersion + "</aic-version></l2-homing-information>";
        }
        return newHomingInfo;
    }

    /**
     * Builds a topology SDNC request and return String request. As V2 will use 1607-style request, region instead of
     * aic clli code
     *
     * @param execution, the execution
     * @param requestXML, the incoming request for the flow
     * @param serviceInstanceId, the serviceIntance (if available)
     * @param callbackUrl, the call back url
     * @param action, the action element value
     * @param requestAction the svcOperation element value
     * @param cloudRegionId the aai"s cloud-region-id
     * @param networkId the aai"s network-id
     * @param additionalData additional XML content to be inserted into the RequestData element (may be null)
     */
    public String sdncTopologyRequestV2(DelegateExecution execution, String requestXML, String serviceInstanceId,
            String callbackUrl, String action, String requestAction, String cloudRegionId, Object networkId,
            L3Network queryAAIResponse, String additionalData) {

        // SNDC is expecting request Id for header as unique each call.
        String hdrRequestId = "";
        String testHdrRequestId = stringVariable(execution, "testMessageId"); // for test purposes.
        if (testHdrRequestId == null) {
            hdrRequestId = UUID.randomUUID().toString(); // generate unique
        } else {
            hdrRequestId = testHdrRequestId;
        }

        String requestId = "";
        try {
            requestId = stringVariable(execution, "mso-request-id");
        } catch (Exception ex) {
            requestId = (String) msoUtils.getNodeText(requestXML, "request-id");
        }

        String aicCloudRegion = cloudRegionId;
        String tenantId = "";
        if (Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "tenant-id"))) {
            tenantId = (String) msoUtils.getNodeText(requestXML, "tenant-id");
        }
        String networkType = "";
        if (Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "network-type"))) {
            networkType = (String) msoUtils.getNodeText(requestXML, "network-type");
        }

        // Replace/Use the value of network-type from aai query (vs input) during Delete Network flows.
        if (queryAAIResponse != null) {
            networkType = queryAAIResponse.getNetworkType();
        }

        String serviceId = "";
        if (Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "service-id"))) {
            serviceId = (String) msoUtils.getNodeText(requestXML, "service-id");
        }
        String networkName = "";
        // Replace/Use the value of network-name from aai query (vs input) if it was already set in AAI
        if (queryAAIResponse != null) {
            networkName = queryAAIResponse.getNetworkName();
        }
        if (networkName.isEmpty() && Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "network-name"))) {
            networkName = (String) msoUtils.getNodeText(requestXML, "network-name");
        }
        String source = "";
        if (Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "source"))) {
            source = (String) msoUtils.getNodeText(requestXML, "source");
        }

        // get resourceLink from subflow execution variable
        String serviceType = "";
        String subscriberName = "";
        String siRelatedLink = stringVariable(execution, "GENGSI_siResourceLink");
        if (siRelatedLink != null) {
            // get service type
            int serviceStart = siRelatedLink.indexOf("service-subscription/");
            int serviceEnd = siRelatedLink.indexOf("/service-instances/");
            serviceType = siRelatedLink.substring(serviceStart + 21, serviceEnd);
            serviceType = UriUtils.decode(serviceType, "UTF-8");
            // get subscriber name
            int subscriberNameStart = siRelatedLink.indexOf("customers/customer/");
            int subscriberNameEnd = siRelatedLink.indexOf("/service-subscriptions/");
            subscriberName = siRelatedLink.substring(subscriberNameStart + 19, subscriberNameEnd);
            subscriberName = UriUtils.decode(subscriberName, "UTF-8");
        } else {
            serviceType = stringVariable(execution, "serviceType");
            subscriberName = stringVariable(execution, "subscriberName");
        }

        String content = ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                + "\t\t                                  xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                + "\t\t                                  xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\"\n"
                + "\t\t                                  xmlns:ns5=\"http://org.onap/so/request/types/v1\">\n"
                + "\t\t\t\t\t   <sdncadapter:RequestHeader>\n"
                + "\t\t\t\t\t\t  <sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                + "\t\t\t\t\t\t  <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                + "\t\t\t\t\t\t  <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                + "\t\t\t\t\t\t  <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>\n"
                + "\t\t\t\t\t\t  <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                + "\t\t\t\t\t   </sdncadapter:RequestHeader>\n" + "\t\t\t\t\t   <sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t\t\t\t      <request-information>\n" + "\t\t\t\t\t            <request-id>%s</request-id>\n"
                + "\t\t\t\t\t            <request-action>%s</request-action>\n"
                + "\t\t\t\t\t            <source>%s</source>\n"
                + "\t\t\t\t\t            <notification-url></notification-url>\n"
                + "\t\t\t\t\t            <order-number></order-number>\n"
                + "\t\t\t\t\t            <order-version></order-version>\n"
                + "\t\t\t\t\t         </request-information>\n" + "\t\t\t\t\t         <service-information>\n"
                + "\t\t\t\t\t            <service-id>%s</service-id>\n"
                + "\t\t\t\t\t\t\t\t<service-type>%s</service-type>\n"
                + "\t\t\t\t\t            <service-instance-id>%s</service-instance-id>\n"
                + "\t\t\t\t\t            <subscriber-name>%s</subscriber-name>\n"
                + "\t\t\t\t\t         </service-information>\n" + "\t\t\t\t\t         <network-request-information>\n"
                + "\t\t\t\t\t            <network-id>%s</network-id>\n"
                + "\t\t\t\t\t            <network-type>%s</network-type>\n"
                + "\t\t\t\t\t            <network-name>%s</network-name>\n"
                + "\t\t\t\t\t            <tenant>%s</tenant>\n"
                + "\t\t\t\t\t            <aic-cloud-region>%s</aic-cloud-region>\n"
                + "\t\t\t\t\t         </network-request-information>\n"
                + "\t\t\t\t\t   </sdncadapterworkflow:SDNCRequestData>\n"
                + "\t\t\t\t   </aetgt:SDNCAdapterWorkflowRequest>").formatted(MsoUtils.xmlEscape(hdrRequestId),
                        MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(action),
                        MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(requestAction), MsoUtils.xmlEscape(source),
                        MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(serviceType),
                        MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(subscriberName),
                        MsoUtils.xmlEscape(networkId), MsoUtils.xmlEscape(networkType), MsoUtils.xmlEscape(networkName),
                        MsoUtils.xmlEscape(tenantId), MsoUtils.xmlEscape(aicCloudRegion)).trim();

        return content;
    }

    /**
     * Builds a topology SDNC request and return String request. As V2 will use 1607-style request, region instead of
     * aic clli code
     *
     * @param execution, the execution
     * @param requestXML, the incoming request for the flow
     * @param serviceInstanceId, the serviceIntance (if available)
     * @param callbackUrl, the call back url
     * @param action, the action element value
     * @param requestAction the svcOperation element value
     * @param cloudRegionId the aai"s cloud-region-id
     * @param networkId the aai"s network-id
     * @param additionalData additional XML content to be inserted into the RequestData element (may be null)
     */
    public String sdncTopologyRequestRsrc(DelegateExecution execution, String requestXML, String serviceInstanceId,
            String callbackUrl, String action, String requestAction, String cloudRegionId, Object networkId,
            String additionalData) {

        // SNDC is expecting request Id for header as unique each call.
        String hdrRequestId = "";
        String testHdrRequestId = stringVariable(execution, "testMessageId"); // for test purposes.
        if (testHdrRequestId == null) {
            hdrRequestId = UUID.randomUUID().toString(); // generate unique
        } else {
            hdrRequestId = testHdrRequestId;
        }

        String requestId = "";
        String testRequestId = stringVariable(execution, "testMessageId"); // for test purposes.
        if (testRequestId == null) {
            requestId = stringVariable(execution, "mso-request-id");
            if (requestId == null) {
                requestId = stringVariable(execution, "msoRequestId");
            }
        } else {
            requestId = testRequestId;
        }

        String aicCloudRegion = cloudRegionId;
        String tenantId = "";
        if (Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "tenant-id"))) {
            tenantId = (String) msoUtils.getNodeText(requestXML, "tenant-id");
        }
        String networkType = "";
        if (Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "network-type"))) {
            networkType = (String) msoUtils.getNodeText(requestXML, "network-type");
        }

        String subscriptionServiceType = "";
        if (Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "subscription-service-type"))) {
            subscriptionServiceType = (String) msoUtils.getNodeText(requestXML, "subscription-service-type");
        }

        String globalCustomerId = "";
        if (Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "global-customer-id"))) {
            globalCustomerId = (String) msoUtils.getNodeText(requestXML, "global-customer-id");
        }

        String serviceId = "";
        if (Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "service-id"))) {
            serviceId = (String) msoUtils.getNodeText(requestXML, "service-id");
        }
        String networkName = "";
        if (Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "network-name"))) {
            networkName = (String) msoUtils.getNodeText(requestXML, "network-name");
        }
        String source = "";
        if (Boolean.TRUE.equals(msoUtils.nodeExists(requestXML, "source"))) {
            source = (String) msoUtils.getNodeText(requestXML, "source");
        }

        // get resourceLink from subflow execution variable
        String serviceType = "";
        String subscriberName = "";
        String siRelatedLink = stringVariable(execution, "GENGSI_siResourceLink");
        if (siRelatedLink != null) {
            // get service type
            int serviceStart = siRelatedLink.indexOf("service-subscription/");
            int serviceEnd = siRelatedLink.indexOf("/service-instances/");
            serviceType = siRelatedLink.substring(serviceStart + 21, serviceEnd);
            serviceType = UriUtils.decode(serviceType, "UTF-8");
            // get subscriber name
            int subscriberNameStart = siRelatedLink.indexOf("customers/customer/");
            int subscriberNameEnd = siRelatedLink.indexOf("/service-subscriptions/");
            subscriberName = siRelatedLink.substring(subscriberNameStart + 19, subscriberNameEnd);
            subscriberName = UriUtils.decode(subscriberName, "UTF-8");
        }

        // network-information from "networkModelInfo" // verify the DB Catalog response
        String networkModelInfo = ((String) msoUtils.getNodeXml(requestXML, "networkModelInfo", false))
                .replace("tag0:", "").replace(":tag0", "");
        String modelInvariantUuid = (String) msoUtils.getNodeText(networkModelInfo, "modelInvariantUuid") != null
                ? (String) msoUtils.getNodeText(networkModelInfo, "modelInvariantUuid")
                : "";
        String modelCustomizationUuid =
                (String) msoUtils.getNodeText(networkModelInfo, "modelCustomizationUuid") != null
                        ? (String) msoUtils.getNodeText(networkModelInfo, "modelCustomizationUuid")
                        : "";
        String modelUuid = (String) msoUtils.getNodeText(networkModelInfo, "modelUuid") != null
                ? (String) msoUtils.getNodeText(networkModelInfo, "modelUuid")
                : "";
        String modelVersion = (String) msoUtils.getNodeText(networkModelInfo, "modelVersion") != null
                ? (String) msoUtils.getNodeText(networkModelInfo, "modelVersion")
                : "";
        String modelName = (String) msoUtils.getNodeText(networkModelInfo, "modelName") != null
                ? (String) msoUtils.getNodeText(networkModelInfo, "modelName")
                : "";

        // service-information from "networkModelInfo" // verify the DB Catalog response
        String serviceModelInfo = ((String) msoUtils.getNodeXml(requestXML, "serviceModelInfo", false))
                .replace("tag0:", "").replace(":tag0", "");
        String serviceModelInvariantUuid = (String) msoUtils.getNodeText(serviceModelInfo, "modelInvariantUuid") != null
                ? (String) msoUtils.getNodeText(serviceModelInfo, "modelInvariantUuid")
                : "";
        String serviceModelUuid = (String) msoUtils.getNodeText(serviceModelInfo, "modelUuid") != null
                ? (String) msoUtils.getNodeText(serviceModelInfo, "modelUuid")
                : "";
        String serviceModelVersion = (String) msoUtils.getNodeText(serviceModelInfo, "modelVersion") != null
                ? (String) msoUtils.getNodeText(serviceModelInfo, "modelVersion")
                : "";
        String serviceModelName = (String) msoUtils.getNodeText(serviceModelInfo, "modelName") != null
                ? (String) msoUtils.getNodeText(serviceModelInfo, "modelName")
                : "";

        String content = ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                + "   \t\t\t\t                                    xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\"\n"
                + "                                                    xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                + "\t\t\t\t\t   <sdncadapter:RequestHeader>\n"
                + "\t\t\t\t\t\t  <sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                + "\t\t\t\t\t\t  <sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                + "\t\t\t\t\t\t  <sdncadapter:SvcAction>%s</sdncadapter:SvcAction>\n"
                + "\t\t\t\t\t\t  <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>\n"
                + "\t\t\t\t\t\t  <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                + "                          <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                + "\t\t\t\t\t   </sdncadapter:RequestHeader>\n"
                + "   \t\t\t\t\t   <sdncadapterworkflow:SDNCRequestData>\n" + "\t\t\t\t\t\t   <request-information>\n"
                + "\t\t\t\t\t\t      <request-id>%s</request-id>\n"
                + "\t\t\t\t\t\t      <request-action>%s</request-action>\n" + "\t\t\t\t\t\t      <source>%s</source>\n"
                + "\t\t\t\t\t\t      <notification-url></notification-url>\n"
                + "\t\t\t\t\t\t      <order-number></order-number>\n"
                + "\t\t\t\t\t\t      <order-version></order-version>\n" + "\t\t\t\t\t\t   </request-information>\n"
                + "\t\t\t\t\t\t   <service-information>\n" + "\t\t\t\t\t\t      <service-id>%s</service-id>\n"
                + "\t\t\t\t\t\t      <subscription-service-type>%s</subscription-service-type>\n"
                + "\t\t\t\t\t\t\t  <onap-model-information>\n"
                + "\t\t\t\t\t\t\t\t   <model-invariant-uuid>%s</model-invariant-uuid>\n"
                + "\t\t\t\t\t\t\t\t   <model-uuid>%s</model-uuid>\n"
                + "\t\t\t\t\t\t\t\t   <model-version>%s</model-version>\n"
                + "\t\t\t\t\t\t\t\t   <model-name>%s</model-name>\n"
                + "                              </onap-model-information>\n"
                + "\t\t\t\t\t\t      <service-instance-id>%s</service-instance-id>\n"
                + "\t\t\t\t\t\t      <global-customer-id>%s</global-customer-id>\n"
                + "\t\t\t\t\t\t      <subscriber-name>%s</subscriber-name>\n"
                + "\t\t\t\t\t\t   </service-information>\n" + "\t\t\t\t\t\t   <network-information>\n"
                + "\t\t\t\t\t\t      <network-id>%s</network-id>\n"
                + "\t\t\t\t\t\t      <network-type>%s</network-type>\n" + "\t\t\t\t\t\t\t  <onap-model-information>\n"
                + "\t\t\t\t\t\t\t\t   <model-invariant-uuid>%s</model-invariant-uuid>\n"
                + "\t\t\t\t\t\t\t\t   <model-customization-uuid>%s</model-customization-uuid>\n"
                + "\t\t\t\t\t\t\t\t   <model-uuid>%s</model-uuid>\n"
                + "\t\t\t\t\t\t\t\t   <model-version>%s</model-version>\n"
                + "\t\t\t\t\t\t\t\t   <model-name>%s</model-name>\n" + "\t\t\t\t\t\t\t  </onap-model-information>\n"
                + "\t\t\t\t\t\t   </network-information>\n" + "\t\t\t\t\t\t   <network-request-input>\n"
                + "\t\t\t\t\t\t     <network-name>%s</network-name>\n" + "\t\t\t\t\t         <tenant>%s</tenant>\n"
                + "\t\t\t\t\t\t     <aic-cloud-region>%s</aic-cloud-region>\n"
                + "\t\t\t\t\t\t     <aic-clli></aic-clli>\n" + "\t\t\t\t\t\t     <network-input-parameters/>\n"
                + "\t\t\t\t\t\t   </network-request-input>\n" + "\t\t\t\t      </sdncadapterworkflow:SDNCRequestData>\n"
                + "                   </aetgt:SDNCAdapterWorkflowRequest>")
                        .formatted(MsoUtils.xmlEscape(hdrRequestId), MsoUtils.xmlEscape(serviceInstanceId),
                                MsoUtils.xmlEscape(action), MsoUtils.xmlEscape(requestId),
                                MsoUtils.xmlEscape(requestAction), MsoUtils.xmlEscape(source),
                                MsoUtils.xmlEscape(serviceId), MsoUtils.xmlEscape(subscriptionServiceType),
                                MsoUtils.xmlEscape(serviceModelInvariantUuid), MsoUtils.xmlEscape(serviceModelUuid),
                                MsoUtils.xmlEscape(serviceModelVersion), MsoUtils.xmlEscape(serviceModelName),
                                MsoUtils.xmlEscape(serviceInstanceId), MsoUtils.xmlEscape(globalCustomerId),
                                MsoUtils.xmlEscape(subscriberName), MsoUtils.xmlEscape(networkId),
                                MsoUtils.xmlEscape(networkType), MsoUtils.xmlEscape(modelInvariantUuid),
                                MsoUtils.xmlEscape(modelCustomizationUuid), MsoUtils.xmlEscape(modelUuid),
                                MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName),
                                MsoUtils.xmlEscape(networkName), MsoUtils.xmlEscape(tenantId),
                                MsoUtils.xmlEscape(aicCloudRegion))
                        .trim();

        return content;
    }

    /**
     * Validates a workflow response.
     *
     * @param execution the execution
     * @param response the SDNC adapter response XML
     * @param workflowException the WorkflowException Object returned from sdnc call
     */
    public void validateSDNCResponse(DelegateExecution execution, String response, WorkflowException workflowException,
            boolean successIndicator) {
        logger.debug("SDNC Response is: " + response);
        logger.debug("SuccessIndicator is: " + successIndicator);

        try {
            String prefix = stringVariable(execution, "prefix");
            execution.setVariable(prefix + "sdncResponseSuccess", false);
            logger.debug("Response" + " = " + (response == null ? "" : System.lineSeparator()) + response);

            if (successIndicator) {
                if (response == null || response.trim().equals("")) {
                    logger.debug(response + " is empty");
                    exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                            "SDNCAdapter Workflow Response is Empty");
                } else {

                    // we need to peer into the request data for error
                    String sdncAdapterWorkflowResponse = (String) msoUtils.getNodeXml(response, "response-data", false);
                    String decodedXml = (String) msoUtils.getNodeXml(response, "RequestData");
                    logger.debug("decodedXml:\n" + decodedXml);

                    int requestDataResponseCode = 200;
                    String requestDataResponseMessage = "";

                    try {
                        if (Boolean.TRUE.equals(msoUtils.nodeExists(decodedXml, "response-message"))) {
                            requestDataResponseMessage = (String) msoUtils.getNodeText(decodedXml, "response-message");
                        } else if (Boolean.TRUE
                                .equals(msoUtils.nodeExists(sdncAdapterWorkflowResponse, "ResponseMessage"))) {
                            requestDataResponseMessage =
                                    (String) msoUtils.getNodeText(sdncAdapterWorkflowResponse, "ResponseMessage");
                        }
                    } catch (Exception e) {
                        logger.debug("Error caught while decoding resposne " + e.getMessage());
                    }

                    if (Boolean.TRUE.equals(msoUtils.nodeExists(decodedXml, "response-code"))) {
                        logger.debug("response-code node Exist ");
                        String code = (String) msoUtils.getNodeText(decodedXml, "response-code");
                        if (code.isEmpty() || code.equals("")) {
                            // if response-code is blank then Success
                            logger.debug("response-code node is empty");
                            requestDataResponseCode = 0;
                        } else {
                            requestDataResponseCode = Integer.parseInt(code.trim());
                            logger.debug("response-code is: " + requestDataResponseCode);
                        }
                    } else if (Boolean.TRUE.equals(msoUtils.nodeExists(sdncAdapterWorkflowResponse, "ResponseCode"))) {
                        logger.debug("ResponseCode node Exist ");
                        String code = (String) msoUtils.getNodeText(sdncAdapterWorkflowResponse, "ResponseCode");
                        if (code.isEmpty() || code.equals("")) {
                            // if ResponseCode blank then Success
                            logger.debug("ResponseCode node is empty");
                            requestDataResponseCode = 0;
                        } else {
                            requestDataResponseCode = Integer.parseInt(code.trim());
                            logger.debug("ResponseCode is: " + requestDataResponseCode);
                        }
                    } else {
                        logger.debug("A Response Code DOES NOT Exist.");
                        // if a response code does not exist then Success
                        requestDataResponseCode = 0;
                    }
                    try {

                        execution.setVariable(prefix + "sdncRequestDataResponseCode",
                                Integer.toString(requestDataResponseCode));
                        // if a response code is 0 or 2XX then Success
                        if ((requestDataResponseCode >= 200 && requestDataResponseCode <= 299)
                                || requestDataResponseCode == 0) {
                            execution.setVariable(prefix + "sdncResponseSuccess", true);
                            logger.debug("Setting sdncResponseSuccess to True ");
                            logger.debug("Exited ValidateSDNCResponse Method");
                        } else {
                            ExceptionUtil exceptionUtil = new ExceptionUtil();
                            String convertedCode = exceptionUtil
                                    .MapSDNCResponseCodeToErrorCode(Integer.toString(requestDataResponseCode));
                            int convertedCodeInt = Integer.parseInt(convertedCode);
                            exceptionUtil.buildAndThrowWorkflowException(execution, convertedCodeInt,
                                    "Received error from SDN-C: " + requestDataResponseMessage);
                        }

                    } catch (Exception e) {
                        // TODO proper handling of new, non numerical response codes in 1607 and new error handling for
                        // common API
                        requestDataResponseCode = 500;
                    }

                    logger.debug("SDNC callback response-code: " + requestDataResponseCode);
                    logger.debug("SDNC callback response-message: " + requestDataResponseMessage);
                }

            } else {
                logger.debug("SDNCAdapter Subflow did NOT complete Successfully.  SuccessIndicator is False. ");
                if (workflowException != null) {
                    exceptionUtil.buildAndThrowWorkflowException(execution, workflowException.getErrorCode(),
                            workflowException.getErrorMessage());
                } else {
                    // TODO : what error code and error message use here
                    exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                            "Internal Error - SDNCAdapter Subflow did NOT complete successfully.");
                }
            }

        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.debug("END of Validate SDNC Response");
            exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                    "Internal Error- Unable to validate SDNC Response ");
        }
    }

    /**
     * Validates a workflow response.
     *
     * @param execution the execution
     * @param response the SDNC adapter response XML
     * @param workflowException the error supplied by the adapter
     * @param success the adapter success indicator
     */
    public void validateL3BondingSDNCResp(DelegateExecution execution, String response,
            WorkflowException workflowException, boolean success) {
        var method = getClass().getSimpleName() + ".validateL3BondingSDNCResp(" + "execution=" + execution.getId()
                + ", response=" + response + ")";
        logger.trace("Entered " + method);
        String prefix = stringVariable(execution, "prefix");
        TrinityExceptionUtil trinityExceptionUtil = new TrinityExceptionUtil();

        try {
            execution.setVariable(prefix + "sdncResponseSuccess", false);

            logger.debug("sdncAdapter Success Indicator is: " + success);
            if (success) {

                // we need to look inside the request data for error
                String decodedXml = (String) msoUtils.getNodeXml(response, "RequestData", false);
                logger.debug("decodedXml:\n" + decodedXml);

                Object requestDataResponseCode = "200";
                String requestDataResponseMessage = "";
                int intDataResponseCode = 200;

                if (Boolean.TRUE.equals(msoUtils.nodeExists(decodedXml, "response-code"))) {

                    requestDataResponseCode = ((String) msoUtils.getNodeText(decodedXml, "response-code"));
                    if (Boolean.TRUE.equals(msoUtils.nodeExists(decodedXml, "response-message"))) {
                        requestDataResponseMessage = (String) msoUtils.getNodeText(decodedXml, "response-message");
                    }
                } else if (Boolean.TRUE.equals(msoUtils.nodeExists(decodedXml, "ResponseCode"))) {
                    requestDataResponseCode =
                            Integer.parseInt(((String) msoUtils.getNodeText(decodedXml, "ResponseCode")).trim());
                } else if (Boolean.TRUE.equals(msoUtils.nodeExists(response, "ResponseCode"))) {
                    requestDataResponseCode =
                            Integer.parseInt(((String) msoUtils.getNodeText(response, "ResponseCode")).trim());
                    requestDataResponseMessage = (String) msoUtils.getNodeText(response, "ResponseMessage");
                }

                logger.debug("SDNC callback response-code: " + requestDataResponseCode);
                logger.debug("SDNC callback response-message: " + requestDataResponseMessage);

                // Get the AAI Status to determine if rollback is needed on ASSIGN
                String aaiStatus = "";
                if (Boolean.TRUE.equals(msoUtils.nodeExists(decodedXml, "aai-status"))) {
                    aaiStatus = ((String) msoUtils.getNodeText(decodedXml, "aai-status"));
                    logger.debug("SDNC sent AAI STATUS code: " + aaiStatus);
                }
                if (aaiStatus != null && !aaiStatus.equals("")) {
                    execution.setVariable(prefix + "AaiStatus", aaiStatus);
                    logger.debug(
                            "Set variable " + prefix + "AaiStatus: " + execution.getVariable(prefix + "AaiStatus"));
                }

                // Get the result string to determine if rollback is needed on ASSIGN in Add Bonding flow only
                String sdncResult = "";
                if (Boolean.TRUE.equals(msoUtils.nodeExists(decodedXml, "result"))) {
                    sdncResult = ((String) msoUtils.getNodeText(decodedXml, "result"));
                    logger.debug("SDNC sent result: " + sdncResult);
                }
                if (sdncResult != null && !sdncResult.equals("")) {
                    execution.setVariable(prefix + "SdncResult", sdncResult);
                    logger.debug(
                            "Set variable " + prefix + "SdncResult: " + execution.getVariable(prefix + "SdncResult"));
                }

                try {
                    intDataResponseCode = Integer.parseInt(String.valueOf(requestDataResponseCode));
                } catch (Exception e) {
                    intDataResponseCode = 400;
                }

                logger.debug("intDataResponseCode " + intDataResponseCode);

                // if response-code is not Success (200, 201, etc) we need to throw an exception
                if ((intDataResponseCode < 200 || intDataResponseCode > 299) && intDataResponseCode != 0) {
                    execution.setVariable(prefix + "ResponseCode", intDataResponseCode);
                    execution.setVariable("L3HLAB_rollback", true);
                    var msg = trinityExceptionUtil.mapSDNCAdapterExceptionToErrorResponse(response, execution);
                    exceptionUtil.buildAndThrowWorkflowException(execution, intDataResponseCode,
                            "Received error from SDN-C: " + msg);

                }
            } else {
                logger.warn(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_WARNING,
                        "sdncAdapter did not complete successfully, sdncAdapter Success Indicator was false ", "BPMN",
                        ErrorCode.UnknownError,
                        "sdncAdapter did not complete successfully, sdncAdapter Success Indicator was false ");
                failL3BondingValidation(execution, prefix, trinityExceptionUtil,
                        "sdncAdapter did not complete successfully");
                return;
            }

            if (response == null || response.trim().equals("")) {
                logger.warn(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_WARNING,
                        "sdncAdapter workflow response is empty", "BPMN", ErrorCode.UnknownError,
                        "sdncAdapter workflow response is empty");
                execution.setVariable("L3HLAB_rollback", true);
                // The first mapping consults the current response code and may initialize the Trinity details.
                trinityExceptionUtil.buildException("Exception occurred while validating SDNC response ", execution);
                failL3BondingValidation(execution, prefix, trinityExceptionUtil,
                        "sdncAdapter workflow response is empty");
                return;
            }

            execution.setVariable(prefix + "sdncResponseSuccess", true);
            logger.trace("Exited " + method);
        } catch (BpmnError e) {
            throw e;
        } catch (Exception e) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught " + "exception in " + method, "BPMN", ErrorCode.UnknownError.getValue(),
                    "Exception is:\n" + e);
            failL3BondingValidation(execution, prefix, trinityExceptionUtil, e.getMessage());
        }
    }

    public String modelInfoToEcompModelInformation(String jsonModelInfo) {
        String modelInvariantUuid = JsonUtils.getJsonValue(jsonModelInfo, "modelInvariantUuid");
        String modelUuid = JsonUtils.getJsonValue(jsonModelInfo, "modelUuid");
        if (modelUuid == null) {
            modelUuid = "";
        }
        String modelCustomizationUuid = JsonUtils.getJsonValue(jsonModelInfo, "modelCustomizationUuid");
        String modelCustomizationString = "";
        if (modelCustomizationUuid != null) {
            modelCustomizationString = ("<model-customization-uuid>%s</model-customization-uuid>")
                    .formatted(MsoUtils.xmlEscape(modelCustomizationUuid));
        }
        String modelVersion = JsonUtils.getJsonValue(jsonModelInfo, "modelVersion");
        if (modelVersion == null) {
            modelVersion = "";
        }
        String modelName = JsonUtils.getJsonValue(jsonModelInfo, "modelName");
        String ecompModelInformation =
                ("<onap-model-information>\n" + "\t\t\t\t\t\t<model-invariant-uuid>%s</model-invariant-uuid>\n"
                        + "\t\t\t\t\t\t<model-uuid>%s</model-uuid>\n" + "\t\t\t\t\t\t%s\n"
                        + "\t\t\t\t\t\t<model-version>%s</model-version>\n"
                        + "\t\t\t\t\t\t<model-name>%s</model-name>\n" + "\t\t\t\t</onap-model-information>").formatted(
                                MsoUtils.xmlEscape(modelInvariantUuid), MsoUtils.xmlEscape(modelUuid),
                                modelCustomizationString, MsoUtils.xmlEscape(modelVersion),
                                MsoUtils.xmlEscape(modelName));

        return ecompModelInformation;
    }

    private void failL3BondingValidation(DelegateExecution execution, String prefix,
            TrinityExceptionUtil trinityExceptionUtil, String reason) {
        execution.setVariable(prefix + "ResponseCode", 400);
        execution.setVariable("L3HLAB_rollback", true);
        String message = trinityExceptionUtil
                .buildException("Exception occurred while validating SDNC response: " + reason, execution);
        exceptionUtil.buildAndThrowWorkflowException(execution, 400, message);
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

    public MsoUtils getMsoUtils() {
        return msoUtils;
    }

    public void setMsoUtils(MsoUtils msoUtils) {
        this.msoUtils = msoUtils;
    }
}
