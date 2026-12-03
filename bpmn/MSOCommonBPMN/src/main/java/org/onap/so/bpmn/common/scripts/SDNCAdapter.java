/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

package org.onap.so.bpmn.common.scripts;

import static org.apache.commons.lang3.StringUtils.isBlank;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.TimeZone;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// SDNC Adapter Request/Response processing
public class SDNCAdapter extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(SDNCAdapter.class);


    private Object prefix = "SDNCA_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    // Script Task: Process SDNC Workflow Request
    // Params: Workflow DelegateExecution
    // Assume: Received SDNCAdapterWorkflowRequest is in variable "sdncAdapterWorkflowRequest"
    // Put created SDNCAdapterRequest in variable "sdncAdapterRequest"
    public void preProcessRequest(DelegateExecution execution) {
        try {

            logger.trace("Begin PreProcess SDNCAdapterRequestScript  ");
            logger.debug("Incoming sdncAdapterWorkflowRequest:\n" + execution.getVariable("sdncAdapterWorkflowRequest"));

            // Initialize some variables used throughout the flow
            execution.setVariable("prefix", prefix);
            execution.setVariable("sdncAdapterResponse", "");
            execution.setVariable("asynchronousResponseTimeout", false);
            execution.setVariable("continueListening", false);
            execution.setVariable("SDNCA_SuccessIndicator", false);
            execution.setVariable("SDNCA_InterimNotify", false);

            String requestId = Objects.toString(execution.getVariable("mso-request-id"), null);
            if (isBlank(requestId)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 400, "mso-request-id not provided by calling flow");
            }

            // Authorization Info
            execution.setVariable("BasicAuthHeaderValue", UrnPropertiesReader.getSoBasicAuthHeader(execution));

            // TODO Use variables instead of passing xml request - Huh?

            // Get original RequestHeader
            String workflowRequest = Objects.toString(execution.getVariable("sdncAdapterWorkflowRequest"), null);
            String requestHeader = (String) utils.getNodeXml(workflowRequest, "RequestHeader");
            requestHeader = requestHeader.replace("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n", "");

            // Set Callback URL to use from URN Mapping or jBoss Property
            String origCallbackUrl = (String) utils.getNodeText(requestHeader, "CallbackUrl");
            String callbackUrlToUse = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            MsoUtils msoUtils = new MsoUtils();
            String useQualifiedHostName = UrnPropertiesReader.getVariable("mso.use.qualified.host", execution);
            if ("true".equals(useQualifiedHostName)) {
                callbackUrlToUse = msoUtils.getQualifiedHostNameForCallback(callbackUrlToUse);
            }
            logger.debug("Callback URL to use:\n" + callbackUrlToUse);
            requestHeader = requestHeader.replace(origCallbackUrl, callbackUrlToUse);

            // Get parameters from request header
            String serviceInstanceId = (String) utils.getNodeText(requestHeader, "SvcInstanceId"); // optional
            logger.debug("SvcInstanceId: " + serviceInstanceId);
            String msoAction = (String) utils.getNodeText(requestHeader, "MsoAction"); // optional
            logger.debug("MsoAction: " + msoAction);
            String serviceAction = (String) utils.getNodeText(requestHeader, "SvcAction");
            logger.debug("SvcAction: " + serviceAction);
            String serviceOperation = (String) utils.getNodeText(requestHeader, "SvcOperation");
            logger.debug("SvcOperation: " + serviceOperation);
            String sdncRequestData = utils.getChildNodes(workflowRequest, "SDNCRequestData");
            sdncRequestData = sdncRequestData.replace("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n", "");
            sdncRequestData = sdncRequestData.replaceAll("tag0:", "").replaceAll(":tag0", "");
            logger.debug("SDNCRequestData:\n" + sdncRequestData);
            String serviceType = "";
            if (Boolean.TRUE.equals(utils.nodeExists(workflowRequest, "service-type"))) {
                serviceType = (String) utils.getNodeText(workflowRequest, "service-type");
            }
            logger.debug("service-type: " + serviceType);
            boolean serviceConfigActivate = false;
            String source = "";
            if ("activate".equals(serviceAction) && "service-configuration-operation".equals(serviceOperation) && "uCPE-VMS".equals(serviceType)) {
                serviceConfigActivate = true;
                if (Boolean.TRUE.equals(utils.nodeExists(workflowRequest, "source"))) {
                    source = (String) utils.getNodeText(workflowRequest, "source");
                }
            }
            execution.setVariable("serviceConfigActivate", serviceConfigActivate);
            logger.debug("serviceConfigActivate: " + serviceConfigActivate);
            execution.setVariable("source", source);
            logger.debug("source: " + source);

            //calling process should pass a generated uuid if sending multiple sdnc requests
            String sdncRequestId = (String) utils.getNodeText(requestHeader, "RequestId");
            execution.setVariable(prefix + "requestId", sdncRequestId);

            // Prepare SDNC Request to the SDNC Adapter
            String sdncAdapterRequest = """

                \t\t\t<SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
                \t\t\t<SOAP-ENV:Body>
                \t\t\t<aetgt:SDNCAdapterRequest xmlns:aetgt="http://org.onap/workflow/sdnc/adapter/schema/v1" xmlns:sdncadaptersc="http://org.onap/workflow/sdnc/adapter/schema/v1">
                \t\t\t<sdncadapter:RequestHeader xmlns:sdncadapter="http://org.onap/workflow/sdnc/adapter/schema/v1">
                \t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>
                """.formatted(MsoUtils.xmlEscape(sdncRequestId)).stripTrailing();

            if (serviceInstanceId != null) {
                sdncAdapterRequest += """

                \t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>
                """.formatted(MsoUtils.xmlEscape(serviceInstanceId)).stripTrailing();
                execution.setVariable("serviceInstanceId", serviceInstanceId);
            }

            sdncAdapterRequest += """

                \t\t\t<sdncadapter:SvcAction>%s</sdncadapter:SvcAction>
                \t\t\t<sdncadapter:SvcOperation>%s</sdncadapter:SvcOperation>
                \t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>
                """.formatted(MsoUtils.xmlEscape(serviceAction), MsoUtils.xmlEscape(serviceOperation), MsoUtils.xmlEscape(callbackUrlToUse)).stripTrailing();

            if (msoAction != null) {
                sdncAdapterRequest += """

                \t\t\t<sdncadapter:MsoAction>%s</sdncadapter:MsoAction>
                """.formatted(MsoUtils.xmlEscape(msoAction)).stripTrailing();
            }

            sdncAdapterRequest += """

                \t\t\t</sdncadapter:RequestHeader>
                \t\t\t<sdncadaptersc:RequestData>
                \t\t\t\t%s
                \t\t\t</sdncadaptersc:RequestData></aetgt:SDNCAdapterRequest></SOAP-ENV:Body></SOAP-ENV:Envelope>
                """.formatted(sdncRequestData).stripTrailing();

            logger.debug("Outgoing SDNCAdapterRequest:\n" + sdncAdapterRequest);
            execution.setVariable("sdncAdapterRequest", sdncAdapterRequest);

            logger.debug(UrnPropertiesReader.getVariable("mso.adapters.sdnc.endpoint", execution));
        } catch (Exception e) {
            logger.debug("Internal Error occured during PreProcess Method: {}", e.getMessage(), e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 9999, "Internal Error occured during PreProcess Method");
        }
        logger.trace("End pre Process SDNCRequestScript ");
    }

    public void postProcessResponse(DelegateExecution execution) {

        try {
            logger.trace("Begin POSTProcess SDNCAdapter ");
            logger.trace("Incoming sdncAdapterCallbackRequest:\n" + execution.getVariable("sdncAdapterCallbackRequest"));

            // Check the sdnccallback request and get the responsecode
            String callbackRequest = Objects.toString(execution.getVariable("sdncAdapterCallbackRequest"), null);

            if (callbackRequest != null) {
                String callbackHeader = (String) utils.getNodeXml(callbackRequest, "CallbackHeader");
                String callbackRequestData = (String) utils.getNodeXml(callbackRequest, "RequestData");

                callbackHeader = callbackHeader.replace("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n", "");

                callbackRequestData = callbackRequestData.replace("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n", "");

                logger.trace("EnhancedCallbackRequestData:\n" + callbackRequestData);
                execution.setVariable("enhancedCallbackRequestData", callbackRequestData);

                String sdncAdapterWorkflowResponse = """

                \t\t\t\t\t\t<sdncadapterworkflow:SDNCAdapterWorkflowResponse xmlns:sdncadapterworkflow="http://org.onap/so/workflow/schema/v1">
                \t\t\t\t\t\t<sdncadapterworkflow:response-data>
                \t\t\t\t\t\t%s
                \t\t\t\t\t\t%s
                \t\t\t\t\t\t</sdncadapterworkflow:response-data>
                \t\t\t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowResponse>
                """.formatted(callbackHeader, callbackRequestData).stripTrailing();


                sdncAdapterWorkflowResponse = utils.formatXml(sdncAdapterWorkflowResponse);
                execution.setVariable("sdncAdapterResponse", sdncAdapterWorkflowResponse);
                // TODO: Should deprecate use of processKey+Response variable for the response. Will use "WorkflowResponse" instead
                execution.setVariable("WorkflowResponse", sdncAdapterWorkflowResponse);

                // Check final indicator to determine if we are to continue listening or not
                boolean continueListening = false;
                if (Boolean.TRUE.equals(utils.nodeExists(callbackRequestData, "ack-final-indicator"))) {
                    if ("N".equals(utils.getNodeText(callbackRequestData, "ack-final-indicator"))) {
                        continueListening = true;
                    }
                }
                execution.setVariable("continueListening", continueListening);
                logger.debug("Continue Listening: " + continueListening);
                execution.setVariable("asynchronousResponseTimeout", false);
            } else {
                // Timed out waiting for asynchronous message, build error response
                exceptionUtil.buildWorkflowException(execution, 500, "SDNC Callback Timeout Error");
                execution.setVariable("asynchronousResponseTimeout", true);
                logger.debug("Timed out waiting for asynchronous message");
            }
        } catch (Exception e) {
            logger.debug("Internal Error occured during PostProcess Method: " + e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 9999, "Internal Error occured during PostProcess Method");
        }
        logger.trace("End POSTProcess SDNCAdapter ");
    }

    public void callbackResponsecheck(DelegateExecution execution) {

        Object callbackRequest = execution.getVariable("sdncAdapterCallbackRequest");
        logger.debug("sdncAdapterCallbackRequest :" + callbackRequest);
        execution.setVariable("callbackResponseReceived", callbackRequest != null);
    }

    public void resetCallbackRequest(DelegateExecution execution) {

        logger.trace("Begin Reset Callback Info SDNCAdapter ");

        // Clear sdncAdapterCallbackRequest variable
        execution.removeVariable("sdncAdapterCallbackRequest");

        // Determine and set SDNC Timeout Value
        String enhancedCallbackRequestData =
                Objects.toString(execution.getVariable("enhancedCallbackRequestData"), null);
        logger.debug("sdncAdapter - enhancedCallbackRequestData :" + enhancedCallbackRequestData);
        boolean interim = false;
        if (enhancedCallbackRequestData != null) {
            if (Boolean.TRUE.equals(utils.nodeExists(enhancedCallbackRequestData, "ack-final-indicator"))) {
                if ("N".equals(utils.getNodeText(enhancedCallbackRequestData, "ack-final-indicator"))) {
                    interim = true;
                }
            }
        }
        String timeoutValue = UrnPropertiesReader.getVariable("mso.adapters.sdnc.timeout", execution);

        if (timeoutValue == null) {
            timeoutValue = "PT5M";
        }
        String sdncAdapterWorkflowRequest = Objects.toString(execution.getVariable("sdncAdapterWorkflowRequest"), null);
        if (interim && Boolean.TRUE
                .equals(utils.nodeExists(sdncAdapterWorkflowRequest, "InterimSDNCTimeOutValueInHours"))) {
            timeoutValue = "PT" + utils.getNodeText(sdncAdapterWorkflowRequest, "InterimSDNCTimeOutValueInHours") + "H";
        } else if (Boolean.TRUE.equals(utils.nodeExists(sdncAdapterWorkflowRequest, "SDNCTimeOutValueInMinutes"))) {
            timeoutValue = "PT" + utils.getNodeText(sdncAdapterWorkflowRequest, "SDNCTimeOutValueInMinutes") + "M";
        }
        execution.setVariable("sdncTimeoutValue", timeoutValue);
        logger.debug("Setting SDNC Timeout Value to " + timeoutValue);

        logger.trace("End Reset Callback Info SDNCAdapter ");
    }


    public void prepareDBMessage(DelegateExecution execution) {

        logger.trace("Begin Prepare DB Message SDNCAdapter ");

        // Create DB Message
        String dbRequestId = Objects.toString(execution.getVariable("mso-request-id"), null);
        String dbUpdateInterimStageCompletion = """

                \t\t\t<SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
                \t\t\t\t<SOAP-ENV:Body>
                \t\t\t\t\t<DBAdapter:updateInterimStageCompletion xmlns:DBAdapter="http://org.onap.so/requestsdb">
                   \t\t\t\t\t\t<requestId>%s</requestId>
                   \t\t\t\t\t\t<interimStageCompletion>1</interimStageCompletion>
                   \t\t\t\t\t\t<lastModifiedBy>BPEL</lastModifiedBy>
                \t\t\t\t</DBAdapter:updateInterimStageCompletion>
                \t\t\t\t</SOAP-ENV:Body>
                \t\t\t</SOAP-ENV:Envelope>
                \t\t\t""".formatted(MsoUtils.xmlEscape(dbRequestId));

        execution.setVariable("dbUpdateInterimStageCompletion", dbUpdateInterimStageCompletion);
        logger.debug("sdncAdapter - dbUpdateInterimStageCompletion :" + dbUpdateInterimStageCompletion);
        logger.debug("DB UpdateInterimStageCompletion:\n" + dbUpdateInterimStageCompletion);
        logger.trace("End Prepare DB Message SDNCAdapter ");
    }

    public String generateCurrentTimeInUtc() {
        final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'");
        sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
        final String utcTime = sdf.format(new Date());
        return utcTime;
    }

    public void toggleSuccessIndicator(DelegateExecution execution) {
        execution.setVariable("SDNCA_SuccessIndicator", true);
        logger.debug("Setting SDNCA Success Indicator to True");
    }

    public void assignError(DelegateExecution execution) {
        logger.trace("Started Assign Error ");
        WorkflowException wf = (WorkflowException) execution.getVariable("WorkflowException");
        if (wf == null) {
            exceptionUtil.buildWorkflowException(execution, 5000, "SDNCAdapter Encountered an Internal Error");
        } else {
            execution.setVariable("WorkflowException", wf);
        }

        logger.debug("Outgoing WorkflowException is: " + execution.getVariable("WorkflowException"));
        logger.trace("End Assign Error ");
    }

    public void setTimeout(DelegateExecution execution) throws InterruptedException {
        logger.trace("Started SetTimeout ");
        logger.debug("Timer expired, telling correlation service to stop listening");
        execution.setVariable("asynchronousResponseTimeout", true);

        logger.debug("Timed out branch sleeping for one second to give success branch a chance to complete if running");
        Thread.sleep(1000);
        logger.trace("End SetTimeout ");
    }

    public Object getPrefix() {
        return prefix;
    }

    public void setPrefix(Object prefix) {
        this.prefix = prefix;
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }
}
