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

import jakarta.ws.rs.core.Response;
import java.io.StringReader;
import java.io.StringWriter;
import java.net.URL;
import java.util.UUID;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.logging.filter.base.ErrorCode;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.client.HttpClient;
import org.onap.so.logger.LoggingAnchor;
import org.onap.so.logger.MessageEnum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

public class GenerateVfModuleName extends AbstractServiceTaskProcessor {
    private static final Logger logger = LoggerFactory.getLogger(GenerateVfModuleName.class);
    private Object prefix = "GVFMN_";
    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public void preProcessRequest(DelegateExecution execution) {
        try {
            logger.debug("VNF {} name {}, VF module label {}, model {}", execution.getVariable("vnfId"),
                    execution.getVariable("vnfName"), execution.getVariable("vfModuleLabel"),
                    execution.getVariable("personaModelId"));
            execution.setVariable("GVFMN_vfModuleXml", "");
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2000,
                    "Internal Error encountered in initVariables method!");
        }
    }

    public void queryAAI(DelegateExecution execution) {
        try {
            String vnfId = (String) execution.getVariable("vnfId");
            Object modelId = execution.getVariable("personaModelId");
            AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().genericVnf(vnfId));
            uri.depth(Depth.ONE);
            String endpoint = new AaiUtil(this).createAaiUri(uri);
            try {
                HttpClient client = getHttpClientFactory().newXmlClient(new URL(endpoint), ONAPComponents.AAI);
                client.addAdditionalHeader("X-TransactionId", UUID.randomUUID().toString());
                client.addAdditionalHeader("X-FromAppId", "MSO");
                client.addAdditionalHeader("Content-Type", "application/xml");
                client.addAdditionalHeader("Accept", "application/xml");

                try (Response response = client.get()) {
                    String body = response.readEntity(String.class);
                    execution.setVariable("GVFMN_queryAAIVfModuleResponseCode", response.getStatus());
                    execution.setVariable("GVFMN_queryAAIVfModuleResponse", body);
                    if (response.getStatus() == 200 && body != null) {
                        execution.setVariable("GVFMN_vfModuleXml", matchingModules(body, modelId));
                    }
                }
            } catch (Exception error) {
                logger.debug("Exception occurred while executing AAI GET", error);
                exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "AAI GET Failed:" + error.getMessage());
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception error) {
            logger.error(LoggingAnchor.FIVE, MessageEnum.BPMN_GENERAL_EXCEPTION_ARG.toString(),
                    "Caught exception in queryAAI", "BPMN", ErrorCode.UnknownError.getValue(),
                    "Exception is:\n" + error);
            exceptionUtil.buildAndThrowWorkflowException(execution, 1002, "Error in queryAAI(): " + error.getMessage());
        }
    }

    private String matchingModules(String response, Object modelId) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        NodeList collections = factory.newDocumentBuilder().parse(new InputSource(new StringReader(response)))
                .getElementsByTagNameNS("*", "vf-modules");
        if (collections.getLength() == 0) {
            return null;
        }
        NodeList modules = ((Element) collections.item(0)).getElementsByTagNameNS("*", "vf-module");
        if (modules.getLength() == 0) {
            throw new IllegalStateException("AAI returned an empty vf-modules collection");
        }

        TransformerFactory transformers = TransformerFactory.newInstance();
        transformers.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        transformers.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        Transformer serializer = transformers.newTransformer();
        serializer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        serializer.setOutputProperty(OutputKeys.INDENT, "yes");
        serializer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
        StringBuilder matches = new StringBuilder("<vfModules>");
        for (int index = 0; index < modules.getLength(); index++) {
            Element module = (Element) modules.item(index);
            String invariant = utils.getElementText(module, "model-invariant-id");
            if (invariant.isEmpty()) {
                invariant = utils.getElementText(module, "persona-model-id");
            }
            if (!invariant.isEmpty() && invariant.equals(modelId)) {
                StringWriter output = new StringWriter();
                serializer.transform(new DOMSource(module), new StreamResult(output));
                matches.append(output.toString().trim());
            }
        }
        return matches.append("</vfModules>").toString();
    }

    public void generateName(DelegateExecution execution) {
        String moduleXml = (String) execution.getVariable("GVFMN_vfModuleXml");
        String index = utils.getLowestUnusedIndex(moduleXml);
        Object vnfName = execution.getVariable("vnfName");
        Object moduleLabel = execution.getVariable("vfModuleLabel");
        execution.setVariable("vfModuleName", vnfName + "_" + moduleLabel + "_" + index);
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

    public static final class PreProcess implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new GenerateVfModuleName().preProcessRequest(execution);
        }
    }

    public static final class QueryInventory implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new GenerateVfModuleName().queryAAI(execution);
        }
    }

    public static final class GenerateName implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new GenerateVfModuleName().generateName(execution);
        }
    }
}
