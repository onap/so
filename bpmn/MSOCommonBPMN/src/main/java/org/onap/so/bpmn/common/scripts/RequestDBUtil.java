/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 # Copyright (c) 2019, CMCC Technologies Co., Ltd.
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
package org.onap.so.bpmn.common.scripts;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.xml.XmlTool;
import org.onap.so.db.request.beans.OperationStatus;
import org.onap.so.db.request.beans.ResourceOperationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;

public class RequestDBUtil {
    private static final Logger logger = LoggerFactory.getLogger(RequestDBUtil.class);
    private static final String DB_ENDPOINT_PROPERTY = "mso.adapters.openecomp.db.endpoint";
    private static final String SOAP_ENVELOPE =
            "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                    + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                    + "                            <soapenv:Header/>\n" + "                            <soapenv:Body>\n"
                    + "                                <ns:%1$s xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                    + "%2$s                                </ns:%1$s>\n"
                    + "                            </soapenv:Body>\n" + "                        </soapenv:Envelope>\n"
                    + "                    ";
    private static final String UPDATE_OPERATION_FIELDS =
            "                                    <serviceId>%s</serviceId>\n"
                    + "                                    <operationId>%s</operationId>\n"
                    + "                                    <operationType>%s</operationType>\n"
                    + "                                    <userId>%s</userId>\n"
                    + "                                    <result>%s</result>\n"
                    + "                                    <operationContent>%s</operationContent>\n"
                    + "                                    <progress>%s</progress>\n"
                    + "                                    <reason>%s</reason>\n";
    private static final String GET_OPERATION_FIELDS = "                                    <serviceId>%s</serviceId>\n"
            + "                                    <operationId>%s</operationId>                       \n";
    private static final String INIT_RESOURCE_FIELDS = "                                    <serviceId>%s</serviceId>\n"
            + "                                    <operationId>%s</operationId>\n"
            + "                                    <operationType>%s</operationType>\n"
            + "                                    <resourceTemplateUUIDs>%s</resourceTemplateUUIDs>\n";
    private static final String UPDATE_RESOURCE_FIELDS =
            "                                    <serviceId>%s</serviceId>\n"
                    + "                                    <operationId>%s</operationId>\n"
                    + "\t\t\t\t\t\t\t\t\t<resourceTemplateUUID>%s</resourceTemplateUUID>\n"
                    + "                                    <operType>%s</operType>\n"
                    + "                                    <resourceInstanceID>%s</resourceInstanceID>\n"
                    + "                                    <jobId>%s</jobId>\n"
                    + "                                    <status>%s</status>\n"
                    + "                                    <progress>%s</progress>\n"
                    + "                                    <errorCode>%s</errorCode>\n"
                    + "\t\t\t\t\t\t\t\t\t<statusDescription>%s</statusDescription>\n";

    private final ExceptionUtil exceptionUtil = new ExceptionUtil();

    public void prepareUpdateOperationStatus(DelegateExecution execution, OperationStatus operationStatus) {
        logger.debug("start prepareUpdateOperationStatus");
        try {
            logger.debug("DB Adapter Endpoint is: {}", setEndpoint(execution));
            String payload = soapPayload("updateServiceOperationStatus", UPDATE_OPERATION_FIELDS,
                    encodeIdentifier(operationStatus.getServiceId()), operationStatus.getOperationId(),
                    operationStatus.getOperation(), operationStatus.getUserId(), operationStatus.getResult(),
                    Objects.toString(operationStatus.getOperationContent(), ""), operationStatus.getProgress(),
                    Objects.toString(operationStatus.getReason(), ""));
            execution.setVariable("updateOperationStatus", payload);
        } catch (Exception ex) {
            fail(execution, "Prepare update ServiceOperationStatus failed", ex);
        }
        logger.trace("finished update OperationStatus");
    }

    public void getOperationStatus(DelegateExecution execution, String serviceId, String operationId) {
        logger.trace("start getOperationStatus");
        try {
            logger.trace("DB Adapter Endpoint is: {}", setEndpoint(execution));
            execution.setVariable("getOperationStatus", soapPayload("getServiceOperationStatus", GET_OPERATION_FIELDS,
                    encodeIdentifier(serviceId), encodeIdentifier(operationId)));
        } catch (Exception ex) {
            String explanation = "Get ServiceOperationStatus failed. cause - " + ex.getMessage();
            logger.error(explanation);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, explanation);
        }
    }

    public void prepareInitResourceOperationStatus(DelegateExecution execution,
            ResourceOperationStatus operationStatus) {
        logger.debug("start prepareinitResourceOperationStatus");
        try {
            logger.debug("DB Adapter Endpoint is: {}", setEndpoint(execution));
            String payload = soapPayload("initResourceOperationStatus", INIT_RESOURCE_FIELDS,
                    encodeIdentifier(operationStatus.getServiceId()), operationStatus.getOperationId(),
                    operationStatus.getOperType(), operationStatus.getResourceTemplateUUID());
            execution.setVariable("initResourceOperationStatus", payload);
        } catch (Exception ex) {
            fail(execution, "Prepare init ResourceOperationStatus failed", ex);
        }
        logger.trace("finished init ResourceOperationStatus");
    }

    public void prepareUpdateResourceOperationStatus(DelegateExecution execution,
            ResourceOperationStatus operationStatus) {
        logger.debug("start prepareUpdateResourceOperationStatus");
        try {
            logger.debug("DB Adapter Endpoint is: {}", setEndpoint(execution));
            String payload = soapPayload("updateResourceOperationStatus", UPDATE_RESOURCE_FIELDS,
                    encodeIdentifier(operationStatus.getServiceId()), operationStatus.getOperationId(),
                    operationStatus.getResourceTemplateUUID(), operationStatus.getOperType(),
                    operationStatus.getResourceInstanceID(), operationStatus.getJobId(), operationStatus.getStatus(),
                    operationStatus.getProgress(), Objects.toString(operationStatus.getErrorCode(), ""),
                    Objects.toString(operationStatus.getStatusDescription(), ""));
            execution.setVariable("updateResourceOperationStatus", payload);
        } catch (Exception ex) {
            fail(execution, "Prepare update ResourceOperationStatus failed", ex);
        }
        logger.trace("finished update ResourceOperationStatus");
    }

    private static String setEndpoint(DelegateExecution execution) {
        String endpoint = UrnPropertiesReader.getVariable(DB_ENDPOINT_PROPERTY, execution);
        execution.setVariable("dbAdapterEndpoint", endpoint);
        return endpoint;
    }

    private static String encodeIdentifier(String identifier) {
        return UriUtils.encode(identifier, StandardCharsets.UTF_8);
    }

    private static String soapPayload(String operation, String fields, String... values) {
        Object[] escapedValues = Arrays.stream(values).map(XmlTool::encode).toArray();
        return SOAP_ENVELOPE.formatted(operation, fields.formatted(escapedValues));
    }

    private void fail(DelegateExecution execution, String message, Exception cause) {
        String explanation = message + ". cause - " + cause.getMessage();
        logger.debug(explanation);
        exceptionUtil.buildAndThrowWorkflowException(execution, 7000, explanation);
    }
}
