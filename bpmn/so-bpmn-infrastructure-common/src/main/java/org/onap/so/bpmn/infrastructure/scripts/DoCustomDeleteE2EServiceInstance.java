/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * Copyright (C) 2017 Huawei Technologies Co., Ltd. All rights reserved.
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
package org.onap.so.bpmn.infrastructure.scripts;

import static org.apache.commons.lang3.StringUtils.containsIgnoreCase;
import static org.apache.commons.lang3.StringUtils.isBlank;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import javax.xml.parsers.DocumentBuilderFactory;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.AbstractServiceTaskProcessor;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.json.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.util.UriUtils;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/** Coordinates AAI inventory and resource deletion for custom E2E service instances. */
public class DoCustomDeleteE2EServiceInstance extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DoCustomDeleteE2EServiceInstance.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final TypeReference<List<Map<String, Object>>> relationshipListType = new TypeReference<>() {};

    private String prefix = "DDELSI_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private JsonUtils jsonUtil = new JsonUtils();

    @Override
    public void preProcessRequest(DelegateExecution execution) {
        try {
            execution.setVariable("prefix", prefix);
            if (execution.getVariable("globalSubscriberId") == null) {
                execution.setVariable("globalSubscriberId", "");
            }
            if (execution.getVariable("serviceType") == null) {
                execution.setVariable("serviceType", "");
            }

            String instanceId = variable(execution, "serviceInstanceId");
            if (isBlank(instanceId)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500, "Input serviceInstanceId is null");
            }
            String callback = UrnPropertiesReader.getVariable("mso.workflow.sdncadapter.callback", execution);
            if (isBlank(callback)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                        "URN_mso_workflow_sdncadapter_callback is null");
            }
            execution.setVariable("sdncCallbackUrl", callback);
            execution.setVariable("siParamsXml", serviceInputParameters(execution));
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in preProcessRequest " + ex.getMessage());
        }
    }

    private String serviceInputParameters(DelegateExecution execution) {
        Map<?, ?> parameters = (Map<?, ?>) execution.getVariable("serviceInputParams");
        if (parameters == null) {
            return "";
        }

        StringBuilder xml = new StringBuilder("<service-input-parameters>");
        for (Map.Entry<?, ?> entry : parameters.entrySet()) {
            String name = Objects.toString(entry.getKey(), null);
            String value = Objects.toString(entry.getValue(), null);
            xml.append(("\t<param>\n" + "\t\t\t\t\t\t\t<name>%s</name>\n" + "\t\t\t\t\t\t\t<value>%s</value>\n"
                    + "\t\t\t\t\t\t\t</param>\n" + "\t\t\t\t\t\t\t").formatted(MsoUtils.xmlEscape(name),
                            MsoUtils.xmlEscape(value)));
        }
        return xml.append("</service-input-parameters>").toString();
    }

    public void preProcessVFCDelete(DelegateExecution execution) {}

    public void postProcessVFCDelete(DelegateExecution execution, String response, String method) {}

    public void preProcessSDNCDelete(DelegateExecution execution) {
        try {
            Object instanceId = execution.getVariable("serviceInstanceId");
            String requestId = UUID.randomUUID().toString();
            String model = variable(execution, "serviceModelInfo");
            String modelInvariant = modelValue(model, "modelInvariantUuid");
            String modelVersion = modelValue(model, "modelVersion");
            String modelUuid = modelValue(model, "modelUuid");
            String modelName = modelValue(model, "modelName");

            String request =
                    ("<sdncadapterworkflow:SDNCAdapterWorkflowRequest xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                            + "\t\t\t\t\t\t\t\t\t\t\t\t\txmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                            + "\t\t\t\t   <sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:RequestId>%s</sdncadapter:RequestId>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:SvcInstanceId>%s</sdncadapter:SvcInstanceId>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:SvcAction>delete</sdncadapter:SvcAction>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:SvcOperation>service-topology-operation</sdncadapter:SvcOperation>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:CallbackUrl>%s</sdncadapter:CallbackUrl>\n"
                            + "\t\t\t\t\t\t\t<sdncadapter:MsoAction>%s</sdncadapter:MsoAction>\n"
                            + "\t\t\t\t\t</sdncadapter:RequestHeader>\n"
                            + "\t\t\t\t<sdncadapterworkflow:SDNCRequestData>\n" + "\t\t\t\t\t<request-information>\n"
                            + "\t\t\t\t\t\t<request-id>%s</request-id>\n" + "\t\t\t\t\t\t<source>MSO</source>\n"
                            + "\t\t\t\t\t\t<notification-url/>\n" + "\t\t\t\t\t\t<order-number/>\n"
                            + "\t\t\t\t\t\t<order-version/>\n"
                            + "\t\t\t\t\t\t<request-action>DeleteServiceInstance</request-action>\n"
                            + "\t\t\t\t\t</request-information>\n" + "\t\t\t\t\t<service-information>\n"
                            + "\t\t\t\t\t\t<service-id>%s</service-id>\n"
                            + "\t\t\t\t\t\t<subscription-service-type>%s</subscription-service-type>\n"
                            + "\t\t\t\t\t\t<onap-model-information>\n"
                            + "\t\t\t\t\t         <model-invariant-uuid>%s</model-invariant-uuid>\n"
                            + "\t\t\t\t\t         <model-uuid>%s</model-uuid>\n"
                            + "\t\t\t\t\t         <model-version>%s</model-version>\n"
                            + "\t\t\t\t\t         <model-name>%s</model-name>\n"
                            + "\t\t\t\t\t    </onap-model-information>\n"
                            + "\t\t\t\t\t\t<service-instance-id>%s</service-instance-id>\n"
                            + "\t\t\t\t\t\t<subscriber-name/>\n"
                            + "\t\t\t\t\t\t<global-customer-id>%s</global-customer-id>\n"
                            + "\t\t\t\t\t</service-information>\n" + "\t\t\t\t\t<service-request-input>\n"
                            + "\t\t\t\t\t\t<service-instance-name>%s</service-instance-name>\n" + "\t\t\t\t\t\t%s\n"
                            + "\t\t\t\t\t</service-request-input>\n"
                            + "\t\t\t\t</sdncadapterworkflow:SDNCRequestData>\n"
                            + "\t\t\t\t</sdncadapterworkflow:SDNCAdapterWorkflowRequest>").formatted(
                                    MsoUtils.xmlEscape(requestId), MsoUtils.xmlEscape(instanceId),
                                    MsoUtils.xmlEscape(execution.getVariable("sdncCallbackUrl")),
                                    MsoUtils.xmlEscape(Objects.toString(execution.getVariable("serviceType"), "")),
                                    MsoUtils.xmlEscape(execution.getVariable("msoRequestId")),
                                    MsoUtils.xmlEscape(Objects.toString(execution.getVariable("productFamilyId"), "")),
                                    MsoUtils.xmlEscape(execution.getVariable("subscriptionServiceType")),
                                    MsoUtils.xmlEscape(modelInvariant), MsoUtils.xmlEscape(modelUuid),
                                    MsoUtils.xmlEscape(modelVersion), MsoUtils.xmlEscape(modelName),
                                    MsoUtils.xmlEscape(instanceId),
                                    MsoUtils.xmlEscape(execution.getVariable("globalSubscriberId")),
                                    MsoUtils.xmlEscape(
                                            Objects.toString(execution.getVariable("serviceInstanceName"), "")),
                                    execution.getVariable("siParamsXml"));
            String delete = utils.formatXml(request);
            String deactivateId = UUID.randomUUID().toString();
            String deactivate =
                    delete.replace(">delete<", ">deactivate<").replace(">" + requestId + "<", ">" + deactivateId + "<");
            execution.setVariable("sdncDelete", delete);
            execution.setVariable("sdncDeactivate", deactivate);
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception Occured in preProcessSDNCDelete.\n" + ex.getMessage());
        }
    }

    private String modelValue(String model, String key) {
        return isBlank(model) ? "" : Objects.toString(JsonUtils.getJsonValue(model, key), "");
    }

    public void postProcessSDNCDelete(DelegateExecution execution, String response, String method) {
        logger.trace("postProcessSDNC {}", method);
    }

    public void postProcessAAIGET(DelegateExecution execution) {
        try {
            String instanceId = variable(execution, "serviceInstanceId");
            if (!indicator(execution.getVariable("GENGS_FoundIndicator"))) {
                if (!indicator(execution.getVariable("GENGS_SuccessIndicator"))) {
                    // The previous lookup failure branch raised 7000 while logging the instance ID.
                    String detail = instanceId == null ? "Cannot invoke method positive() on null object"
                            : "No signature of method: java.lang.String.positive() is applicable for argument types: () values: []";
                    exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                            "Exception in DoDeleteE2EServiceInstance.postProcessAAIGET. " + detail);
                }
                return;
            }

            String service = variable(execution, "GENGS_service");
            if (isBlank(service)) {
                exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                        "Could not retrive ServiceInstance data from AAI to delete id:" + instanceId);
            } else if (Boolean.TRUE.equals(utils.nodeExists(service, "relationship-list"))) {
                execution.setVariable("serviceRelationShip", relationshipsFromXml(service).toString());
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000,
                    "Exception in DoDeleteE2EServiceInstance.postProcessAAIGET. " + ex.getMessage());
        }
    }

    private JSONArray relationshipsFromXml(String service) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Element root =
                factory.newDocumentBuilder().parse(new InputSource(new StringReader(service))).getDocumentElement();
        root.normalize();
        NodeList relationships = root.getElementsByTagName("relationship");
        JSONArray resources = new JSONArray();
        for (int i = 0; i < relationships.getLength(); i++) {
            Element relationship = (Element) relationships.item(i);
            String type = text(relationship, "related-to");
            if ("service-instance".equals(type)) {
                resources.put(readRelationship(relationship, "service-instance.service-instance-id",
                        "service-instance.service-instance-name"));
            } else if ("configuration".equals(type)) {
                resources.put(readRelationship(relationship, "configuration.configuration-id",
                        "configuration.configuration-type"));
            }
        }
        return resources;
    }

    private JSONObject readRelationship(Element relationship, String idProperty, String typeProperty) {
        logger.info("Service instance relationship: {}", text(relationship, "related-link"));
        JSONObject result = new JSONObject();
        NodeList data = relationship.getChildNodes();
        for (int i = 0; i < data.getLength(); i++) {
            Node entry = data.item(i);
            if ("relationship-data".equals(entry.getNodeName())) {
                Element element = (Element) entry;
                String key = text(element, "relationship-key");
                String value = text(element, "relationship-value");
                if (idProperty.equals(key)) {
                    result.put("resourceInstanceId", value);
                }
            } else if ("related-to-property".equals(entry.getNodeName())) {
                Element element = (Element) entry;
                String key = text(element, "property-key");
                String value = text(element, "property-value");
                if (typeProperty.equals(key)) {
                    result.put("resourceType", value);
                }
            }
        }
        return result;
    }

    private String text(Element element, String name) {
        return element.getElementsByTagName(name).item(0).getTextContent();
    }

    public void deleteServiceInstance(DelegateExecution execution) {
        try {
            String subscriber = variable(execution, "globalSubscriberId");
            String serviceType = variable(execution, "serviceType");
            String instance = variable(execution, "serviceInstanceId");
            AAIResourcesClient client = new AAIResourcesClient();
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer(subscriber)
                    .serviceSubscription(serviceType).serviceInstance(instance));
            client.delete(uri);
        } catch (Exception ex) {
            logger.debug("Error occurred within deleteServiceInstance method", ex);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Error occured during deleteServiceInstance from aai");
        }
    }

    public void preInitResourcesOperStatus(DelegateExecution execution) {
        try {
            String instanceId = UriUtils.encode(variable(execution, "serviceInstanceId"), StandardCharsets.UTF_8);
            String operationId = variable(execution, "operationId");
            String operationType = variable(execution, "operationType");
            execution.setVariable("serviceInstanceId", instanceId);
            execution.setVariable("operationId", operationId);
            execution.setVariable("operationType", operationType);

            StringBuilder templateIds = new StringBuilder();
            for (Map<String, Object> relationship : relationships(execution)) {
                templateIds.append(relationship.get("resourceInstanceId")).append(':');
            }

            execution.setVariable("URN_mso_adapters_openecomp_db_endpoint",
                    UrnPropertiesReader.getVariable("mso.adapters.openecomp.db.endpoint", execution));
            String request = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
                    + "                        xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                    + "                        <soapenv:Header/>\n" + "                        <soapenv:Body>\n"
                    + "                            <ns:initResourceOperationStatus xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
                    + "                            <serviceId>%s</serviceId>\n"
                    + "                            <operationId>%s</operationId>\n"
                    + "                            <operationType>%s</operationType>\n"
                    + "                            <resourceTemplateUUIDs>%s</resourceTemplateUUIDs>\n"
                    + "                        </ns:initResourceOperationStatus>\n"
                    + "                    </soapenv:Body>\n" + "                </soapenv:Envelope>").formatted(
                            MsoUtils.xmlEscape(instanceId), MsoUtils.xmlEscape(operationId),
                            MsoUtils.xmlEscape(operationType), MsoUtils.xmlEscape(templateIds.toString()));
            execution.setVariable("CVFMI_initResOperStatusRequest", utils.formatXml(request));
        } catch (Exception ex) {
            logger.error("Exception occurred processing preInitResourcesOperStatus", ex);
            execution.setVariable("CVFMI_ErrorResponse",
                    "Error Occurred during preInitResourcesOperStatus Method:\n" + ex.getMessage());
        }
    }

    public void preResourceDelete(Object execution, Object requestedResource) {
        DelegateExecution delegate = (DelegateExecution) execution;
        CharSequence resourceType = (CharSequence) requestedResource;
        for (Map<String, Object> relationship : relationships(delegate)) {
            if (containsIgnoreCase((CharSequence) relationship.get("resourceType"), resourceType)) {
                String resourceInstanceId = Objects.toString(relationship.get("resourceInstanceId"), null);
                delegate.setVariable("resourceTemplateId", resourceInstanceId);
                delegate.setVariable("resourceInstanceId", resourceInstanceId);
                delegate.setVariable("resourceType", requestedResource);
            }
        }
    }

    public void sequenceResource(Object execution) {
        DelegateExecution delegate = (DelegateExecution) execution;
        List<String> wanResources = new ArrayList<>();
        List<String> nsResources = new ArrayList<>();
        for (Map<String, Object> relationship : relationships(delegate)) {
            String type = (String) relationship.get("resourceType");
            if (containsIgnoreCase(type, "overlay") || containsIgnoreCase(type, "underlay")) {
                wanResources.add(type);
            } else {
                nsResources.add(type);
            }
        }
        List<String> sequence = new ArrayList<>(wanResources);
        sequence.addAll(nsResources);
        delegate.setVariable("isContainsWanResource", Boolean.toString(!wanResources.isEmpty()));
        delegate.setVariable("currentResourceIndex", 0);
        delegate.setVariable("resourceSequence", sequence);
        delegate.setVariable("wanResources", wanResources);
    }

    public void getCurrentResource(Object execution) {
        DelegateExecution delegate = (DelegateExecution) execution;
        int index = ((Number) delegate.getVariable("currentResourceIndex")).intValue();
        List<?> resources = (List<?>) delegate.getVariable("resourceSequence");
        List<?> wanResources = (List<?>) delegate.getVariable("wanResources");
        String resourceType = Objects.toString(resources.get(index), null);
        delegate.setVariable("resourceType", resourceType);
        delegate.setVariable("controllerInfo", wanResources.contains(resourceType) ? "SDN-C" : "VF-C");
    }

    public void parseNextResource(Object execution) {
        DelegateExecution delegate = (DelegateExecution) execution;
        int nextIndex = ((Number) delegate.getVariable("currentResourceIndex")).intValue() + 1;
        delegate.setVariable("currentResourceIndex", nextIndex);
        List<?> resources = (List<?>) delegate.getVariable("resourceSequence");
        delegate.setVariable("allResourceFinished", Boolean.toString(nextIndex >= resources.size()));
    }

    private List<Map<String, Object>> relationships(DelegateExecution execution) {
        String value = variable(execution, "serviceRelationShip");
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException("Text must not be null or empty");
        }
        try {
            List<Map<String, Object>> resources = objectMapper.readValue(value, relationshipListType);
            return resources == null ? List.of() : resources;
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Could not parse service relationships", ex);
        }
    }

    private static String variable(DelegateExecution execution, String name) {
        return Objects.toString(execution.getVariable(name), null);
    }

    private static boolean indicator(Object value) {
        return Boolean.TRUE.equals(value) || (value instanceof CharSequence && ((CharSequence) value).length() > 0);
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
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

    public static final class PreProcessRequest implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstance().preProcessRequest(execution);
        }
    }

    public static final class DeleteServiceInstance implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstance().deleteServiceInstance(execution);
        }
    }

    public static final class PreResourceDelete implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstance().preResourceDelete(execution, variable(execution, "resourceType"));
        }
    }

    public static final class PreInitResourcesOperStatus implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstance().preInitResourcesOperStatus(execution);
        }
    }

    public static final class SequenceResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstance().sequenceResource(execution);
        }
    }

    public static final class GetCurrentResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstance().getCurrentResource(execution);
        }
    }

    public static final class ParseNextResource implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new DoCustomDeleteE2EServiceInstance().parseNextResource(execution);
        }
    }
}
