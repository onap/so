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

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonStreamContext;
import com.fasterxml.jackson.core.io.JsonEOFException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.StringReader;
import java.io.StringWriter;
import java.text.Normalizer;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.json.JSONObject;
import org.json.XML;

public class VidUtils {
    private static final ObjectMapper MAPPER =
            new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private static final Pattern CAMEL_CASE_BOUNDARY = Pattern.compile("\\B[A-Z]");
    private static final Pattern PREAMBLE = Pattern.compile("^<\\?[^<]*\\?>\\s*[\\r\\n]*");

    public MsoUtils utils = new MsoUtils();

    private static final String VOLUME = """
            <volume-request xmlns="http://www.w3.org/2001/XMLSchema">
            <request-info>
            <action>%s</action>
            <source>%s</source>
            <service-instance-id>%s</service-instance-id>
            </request-info>
            <volume-inputs>
            <volume-group-id>%s</volume-group-id>
            <volume-group-name>%s</volume-group-name>
            <vnf-type>%s</vnf-type>
            <vf-module-model-name>%s</vf-module-model-name>
            <asdc-service-model-version>%s</asdc-service-model-version>
            <aic-cloud-region>%s</aic-cloud-region>
            <tenant-id>%s</tenant-id>
            <service-id>%s</service-id>
            <backout-on-failure>%s</backout-on-failure>
            <model-customization-id>%s</model-customization-id>
            </volume-inputs>
            <volume-params>
            %s
            </volume-params>
            </volume-request>
            """;

    private static final String INFRA_NETWORK = """
            <network-request xmlns="http://www.w3.org/2001/XMLSchema">
             <request-info>
                        <request-id>%s</request-id>
             <action>%s</action>
             <source>VID</source>
             <service-instance-id>%s</service-instance-id>
             </request-info>
             <network-inputs>
             <network-id>%s</network-id>
             <network-name>%s</network-name>
             <network-type>%s</network-type>
            <modelCustomizationId>%s</modelCustomizationId>
             <aic-cloud-region>%s</aic-cloud-region>
             <tenant-id>%s</tenant-id>
             <service-id>%s</service-id>
             <backout-on-failure>%s</backout-on-failure>
                            <sdncVersion>%s</sdncVersion>
             </network-inputs>
             <network-params>
            %s
             </network-params>
            </network-request>
            """;

    private static final String INSTANCE_NETWORK = """
            <network-request xmlns="http://www.w3.org/2001/XMLSchema">
             <request-info>
                        <request-id>%s</request-id>
             <action>%s</action>
             <source>%s</source>
             <service-instance-id>%s</service-instance-id>
             </request-info>
             <network-inputs>
             <network-id>%s</network-id>
             <network-name>%s</network-name>
             <network-type>%s</network-type>
             <subscription-service-type>%s</subscription-service-type>
                        <global-customer-id>%s</global-customer-id>
             <aic-cloud-region>%s</aic-cloud-region>
             <tenant-id>%s</tenant-id>
             <service-id>%s</service-id>
             <backout-on-failure>%s</backout-on-failure>
            <failIfExist>%s</failIfExist>
                        <networkModelInfo>
                          <modelName>%s</modelName>
                          <modelUuid>%s</modelUuid>
                          <modelInvariantUuid>%s</modelInvariantUuid>
                          <modelVersion>%s</modelVersion>
                          <modelCustomizationUuid>%s</modelCustomizationUuid>
                </networkModelInfo>
                        <serviceModelInfo>
                          <modelName>%s</modelName>
                          <modelUuid>%s</modelUuid>
                          <modelInvariantUuid>%s</modelInvariantUuid>
                          <modelVersion>%s</modelVersion>
                          <modelCustomizationUuid>%s</modelCustomizationUuid>

                </serviceModelInfo>
                        <sdncVersion>%s</sdncVersion>
             </network-inputs>
             <network-params>
            %s
             </network-params>
            </network-request>
            """;

    private static final String VF_MODULE = """
            <vnf-request>
            <request-info>
            <request-id>%s</request-id>
            <action>%s</action>
            <source>VID</source>
            <service-instance-id>%s</service-instance-id>
            </request-info>
            <vnf-inputs>
            <!-- not in use in 1610 -->
            <vnf-name>%s</vnf-name>
            <vnf-type>%s</vnf-type>
            <vnf-id>%s</vnf-id>
            <volume-group-id>%s</volume-group-id>
            <vf-module-id>%s</vf-module-id>
            <vf-module-name>%s</vf-module-name>
            <vf-module-model-name>%s</vf-module-model-name>
            <model-customization-id>%s</model-customization-id>
            <is-base-vf-module>%s</is-base-vf-module>
            <asdc-service-model-version>%s</asdc-service-model-version>
            <aic-cloud-region>%s</aic-cloud-region>
            <tenant-id>%s</tenant-id>
            <service-id>%s</service-id>
            <backout-on-failure>%s</backout-on-failure>
            <persona-model-id>%s</persona-model-id>
            <persona-model-version>%s</persona-model-version>
            </vnf-inputs>
            <vnf-params>
            %s
            </vnf-params>
            </vnf-request>
            """;

    public VidUtils() {
        this(null);
    }

    public VidUtils(AbstractServiceTaskProcessor taskProcessor) {}

    public String createXmlVolumeRequest(String json, String action, String serviceInstanceId) {
        return createXmlVolumeRequest(asMap(readJson(json)), action, serviceInstanceId);
    }

    public String createXmlVolumeRequest(Map<?, ?> request, String action, String serviceInstanceId) {
        return createXmlVolumeRequest(request, action, serviceInstanceId, "");
    }

    public String createXmlVolumeRequest(Map<?, ?> request, String action, String serviceInstanceId,
            String volumeGroupId) {
        Map<?, ?> details = asMap(request.get("requestDetails"));
        Map<?, ?> info = asMap(details.get("requestInfo"));
        Map<?, ?> parameters = optionalMap(details.get("requestParameters"));
        Map<?, ?> model = asMap(details.get("modelInfo"));
        Map<?, ?> cloud = asMap(details.get("cloudConfiguration"));

        Object serviceName = "";
        Object serviceVersion = "";
        Object vnfModel = "";
        for (Object value : items(details.get("relatedInstanceList"))) {
            Map<?, ?> related = asMap(asMap(value).get("relatedInstance"));
            Map<?, ?> relatedModel = optionalMap(related.get("modelInfo"));
            if ("service".equals(relatedModel.get("modelType"))) {
                serviceName = relatedModel.get("modelName");
                serviceVersion = relatedModel.get("modelVersion");
            }
            if ("vnf".equals(relatedModel.get("modelType"))) {
                vnfModel = relatedModel.get("modelInstanceName");
            }
        }

        return format(VOLUME.formatted(xml(action), xml(info.get("source")), xml(serviceInstanceId), xml(volumeGroupId),
                xml(defaultIfFalsy(info.get("instanceName"))), xml(serviceName + "/" + vnfModel),
                xml(model.get("modelName")), xml(serviceVersion), xml(cloud.get("lcpCloudRegionId")),
                xml(cloud.get("tenantId")), xml(defaultIfFalsy(parameters.get("serviceId"))),
                xml(backout(info.get("suppressRollback"), "", false)),
                xml(defaultIfFalsy(model.get("modelCustomizationUuid"))), buildUserParams(parameters.get("userParams"))));
    }

    public String buildUserParams(Object parameters) {
        StringBuilder xml = new StringBuilder();
        for (Object item : items(parameters)) {
            Map<?, ?> param = asMap(item);
            String name = ((CharSequence) param.get("name")).toString();
            String key = CAMEL_CASE_BOUNDARY.matcher(name).replaceAll(match -> Matcher.quoteReplacement("_" + match.group()))
                    .toLowerCase(Locale.getDefault());
            xml.append("<param name=\"").append(key).append("\">").append(xml(param.get("value"))).append("</param>");
        }
        return xml.toString();
    }

    @Deprecated
    public String getJsonRequestDetails(String input) {
        if (input.isEmpty()) {
            return "";
        }
        Object body = readJson(input);
        if (!(body instanceof Map)) {
            return "";
        }
        try {
            return "{requestDetails:" + MAPPER.writeValueAsString(asMap(body).get("requestDetails")) + "}";
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Unable to serialize VID request details", e);
        }
    }

    @Deprecated
    public String getJsonRequestDetailstoXml(String input) {
        return utils.formatXml(XML.toString(new JSONObject(getJsonRequestDetails(input))));
    }

    public String createXmlNetworkRequestInfra(Object context, Object input) {
        DelegateExecution execution = (DelegateExecution) context;
        Map<?, ?> details = asMap(asMap(readJson(((CharSequence) input).toString())).get("requestDetails"));
        Map<?, ?> info = asMap(details.get("requestInfo"));
        Map<?, ?> model = asMap(details.get("modelInfo"));
        Map<?, ?> cloud = asMap(details.get("cloudConfiguration"));
        Map<?, ?> parameters = optionalMap(details.get("requestParameters"));
        Object customization = model.get("modelCustomizationId");
        if (customization == null) {
            customization = model.get("modelCustomizationUuid");
        }

        return format(INFRA_NETWORK.formatted(variable(execution, "requestId"), variable(execution, "requestAction"),
                variable(execution, "serviceInstanceId"), optionalXml(execution.getVariable("networkId")),
                xml(info.get("instanceName")), xml(model.get("modelName")), optionalXml(customization),
                xml(cloud.get("lcpCloudRegionId")), xml(cloud.get("tenantId")), xml(info.get("productFamilyId")),
                xml(backout(info.get("suppressRollback"), "true", true)), variable(execution, "sdncVersion"),
                buildUserParams(parameters.get("userParams"))));
    }

    public String createXmlNetworkRequestInstance(Object context) {
        DelegateExecution execution = (DelegateExecution) context;
        Map<?, ?> network = modelVariables(execution.getVariable("networkModelInfo"));
        Map<?, ?> service = modelVariables(execution.getVariable("serviceModelInfo"));

        return format(INSTANCE_NETWORK.formatted(variable(execution, "msoRequestId"), variable(execution, "action"),
                "VID", optionalXml(execution.getVariable("serviceInstanceId")), optionalXml(execution.getVariable("networkId")),
                optionalXml(execution.getVariable("networkName")), optionalXml(network.get("modelName")),
                optionalXml(execution.getVariable("subscriptionServiceType")), optionalXml(execution.getVariable("globalSubscriberId")),
                optionalXml(execution.getVariable("lcpCloudRegionId")), optionalXml(execution.getVariable("tenantId")),
                optionalXml(execution.getVariable("productFamilyId")), xml(backout(execution.getVariable("disableRollback"), "true", true)),
                optionalXml(execution.getVariable("failIfExists")), optionalXml(network.get("modelName")), optionalXml(network.get("modelUuid")),
                optionalXml(network.get("modelInvariantUuid")), optionalXml(network.get("modelVersion")),
                optionalXml(network.get("modelCustomizationUuid")), optionalXml(service.get("modelName")), optionalXml(service.get("modelUuid")),
                optionalXml(service.get("modelInvariantUuid")), optionalXml(service.get("modelVersion")),
                optionalXml(service.get("modelCustomizationUuid")), variable(execution, "sdncVersion"),
                buildUserParams(execution.getVariable("networkInputParams"))));
    }

    public String createXmlVfModuleRequest(Object context, Map<?, ?> request, String action, String serviceInstanceId) {
        DelegateExecution execution = (DelegateExecution) context;
        Map<?, ?> details = optionalMap(request.get("requestDetails"));
        Map<?, ?> info = optionalMap(details.get("requestInfo"));
        Map<?, ?> model = optionalMap(details.get("modelInfo"));
        Map<?, ?> cloud = optionalMap(details.get("cloudConfiguration"));
        Map<?, ?> parameters = optionalMap(details.get("requestParameters"));
        Object vnfName = "";
        Object serviceVersion = "";
        for (Object value : items(details.get("relatedInstanceList"))) {
            Map<?, ?> related = asMap(asMap(value).get("relatedInstance"));
            Map<?, ?> relatedModel = asMap(related.get("modelInfo"));
            if ("service".equals(relatedModel.get("modelType"))) {
                serviceVersion = relatedModel.get("modelVersion");
            }
            if ("vnf".equals(relatedModel.get("modelType"))) {
                vnfName = defaultIfFalsy(related.get("instanceName"));
            }
        }

        return format(VF_MODULE.formatted(variable(execution, "mso-request-id"), xml(action), xml(serviceInstanceId),
                xml(vnfName), variable(execution, "vnfType"), variable(execution, "vnfId"),
                variable(execution, "volumeGroupId"), variable(execution, "vfModuleId"),
                xml(defaultIfFalsy(info.get("instanceName"))), xml(defaultIfFalsy(model.get("modelName"))),
                xml(defaultIfFalsy(model.get("modelCustomizationUuid"))),
                Boolean.toString(Boolean.TRUE.equals(execution.getVariable("isBaseVfModule"))), xml(serviceVersion),
                xml(defaultIfFalsy(cloud.get("lcpCloudRegionId"))), xml(defaultIfFalsy(cloud.get("tenantId"))),
                xml(defaultIfFalsy(parameters.get("serviceId"))), xml(backout(info.get("suppressRollback"), "", false)),
                xml(defaultIfFalsy(model.get("modelInvariantUuid"))), xml(defaultIfFalsy(model.get("modelUuid"))),
                buildUserParams(parameters.get("userParams"))));
    }

    private static String optionalXml(Object value) {
        return value == null ? "" : xml(value);
    }

    private static String variable(DelegateExecution execution, String name) {
        return xml(execution.getVariable(name));
    }

    private static String xml(Object value) {
        return MsoUtils.xmlEscape(value);
    }

    private static String backout(Object suppressed, String defaultValue, boolean acceptText) {
        if (Boolean.TRUE.equals(suppressed) || (acceptText && "true".equals(suppressed))) {
            return "false";
        }
        if (Boolean.FALSE.equals(suppressed) || (acceptText && "false".equals(suppressed))) {
            return "true";
        }
        return defaultValue;
    }

    private static Object defaultIfFalsy(Object value) {
        if (value == null || Boolean.FALSE.equals(value) || "".equals(value)
                || (value instanceof Number && ((Number) value).doubleValue() == 0)) {
            return "";
        }
        return value;
    }

    private static Map<?, ?> modelVariables(Object value) {
        return value == null ? Collections.emptyMap() : asMap(readJson(((CharSequence) value).toString()));
    }

    private static Object readJson(String value) {
        try {
            return MAPPER.readValue(value, Object.class);
        } catch (JsonEOFException e) {
            JsonParser parser = e.getProcessor();
            JsonStreamContext context = parser.getParsingContext();
            // The previous request parser accepted a missing final brace on otherwise complete root objects.
            if (e.getTokenBeingDecoded() == null && context.inObject() && context.getParent().inRoot()) {
                try {
                    return MAPPER.readValue(value + "}", Object.class);
                } catch (JsonProcessingException retryFailure) {
                    e.addSuppressed(retryFailure);
                }
            }
            throw new IllegalArgumentException("Unable to parse VID request", e);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Unable to parse VID request", e);
        }
    }

    private static Map<?, ?> optionalMap(Object value) {
        return value == null ? Collections.emptyMap() : asMap(value);
    }

    private static Map<?, ?> asMap(Object value) {
        return (Map<?, ?>) value;
    }

    private static Collection<?> items(Object value) {
        return value == null || (value instanceof Map && ((Map<?, ?>) value).isEmpty())
                ? List.of() : (Collection<?>) value;
    }

    private static String format(String input) {
        String compact = Normalizer.normalize(input, Normalizer.Form.NFC).replace("\t", "").replace("\n", "");
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            Transformer transform = factory.newTransformer();
            transform.setOutputProperty(OutputKeys.INDENT, "yes");
            transform.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            StringWriter output = new StringWriter();
            transform.transform(new StreamSource(new StringReader(compact)), new StreamResult(output));
            return PREAMBLE.matcher(output.toString()).replaceFirst("");
        } catch (TransformerException e) {
            throw new IllegalArgumentException("Unable to format VID XML request", e);
        }
    }
}
