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

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriBuilder;
import java.net.URL;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.aai.domain.yang.GenericVnf;
import org.onap.aaiclient.client.aai.AAIVersion;
import org.onap.aaiclient.client.aai.entities.uri.AAIUri;
import org.onap.logging.filter.base.ONAPComponents;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.client.HttpClient;
import org.onap.so.client.HttpClientFactory;
import org.onap.so.client.restproperties.AAIPropertiesImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;

@Deprecated
public class AaiUtil {
    private static final Logger logger = LoggerFactory.getLogger(AaiUtil.class);
    public static final String AAI_NAMESPACE_STRING_KEY = "mso.workflow.global.default.aai.namespace";
    public static final String DEFAULT_VERSION_KEY = "mso.workflow.global.default.aai.version";

    public MsoUtils utils = new MsoUtils();
    private final AbstractServiceTaskProcessor taskProcessor;

    public AaiUtil(AbstractServiceTaskProcessor taskProcessor) {
        this.taskProcessor = taskProcessor;
    }

    private static AAIVersion defaultVersion() {
        return AAIVersion.valueOf("V" + UrnPropertiesReader.getVariable(DEFAULT_VERSION_KEY));
    }

    public String createAaiUri(AAIUri uri) {
        return createAaiUri(defaultVersion(), uri);
    }

    public String createAaiUri(AAIVersion version, AAIUri uri) {
        String endpoint = UrnPropertiesReader.getVariable("aai.endpoint");
        String base = UriBuilder.fromUri(endpoint).path("aai").path(version.toString()).build().toString();
        return UriBuilder.fromUri(base + uri.build()).build().toString();
    }

    public String getNamespace() {
        return getNamespace(defaultVersion());
    }

    public String getNamespace(AAIVersion version) {
        String namespace = UrnPropertiesReader.getVariable(AAI_NAMESPACE_STRING_KEY);
        if (namespace == null) {
            throw new IllegalStateException(
                    "Internal Error: AAI Namespace has not been set yet. A getUri() method needs to be invoked first.");
        }
        return namespace + version;
    }

    public String getAAICloudReqion(DelegateExecution execution, String url, String backend, Object requestedRegion) {
        try {
            HttpClient client = new HttpClientFactory().newXmlClient(new URL(url), ONAPComponents.AAI);
            client.addBasicAuthHeader(new AAIPropertiesImpl().getAuth(), null);
            client.addAdditionalHeader("X-FromAppId", "MSO");
            client.addAdditionalHeader("X-TransactionId", utils.getRequestID());
            client.addAdditionalHeader("Accept", MediaType.APPLICATION_XML);

            Response response = client.get();
            int status = response.getStatus();
            String body = response.readEntity(String.class);
            execution.setVariable(execution.getVariable("prefix") + "queryCloudRegionReturnCode",
                    Integer.toString(status));

            boolean physical = "PO".equals(backend);
            if (status == 404) {
                return physical ? requestedRegion == null ? null : requestedRegion.toString() : "AAIAIC25";
            }
            if (status != 200) {
                throw new BpmnError("MSOWorkflowException");
            }

            String version = taskProcessor.utils.getNodeText(body, "cloud-region-version");
            String region = !physical && "2.5".equals(version) ? "AAIAIC25"
                    : taskProcessor.utils.getNodeText(body, "cloud-region-id");
            if (region == null) {
                throw new BpmnError("MSOWorkflowException");
            }
            return region;
        } catch (Exception e) {
            logger.error("Exception while getting the A&AI cloud region", e);
            new ExceptionUtil().buildAndThrowWorkflowException(execution, 9999, e.getMessage());
            return "";
        }
    }

    public int getLowestUnusedVfModuleIndexFromAAIVnfResponse(DelegateExecution execution, GenericVnf response,
            String key, String value) {
        if (response == null) {
            return 0;
        }
        String moduleXml = taskProcessor.utils.getNodeXml(response, "vf-modules");
        if (response.getVfModules() == null || response.getVfModules().getVfModule().isEmpty()) {
            return 0;
        }

        StringBuilder selected = new StringBuilder("<vfModules>");
        for (Element module : taskProcessor.utils.getElements(moduleXml, "vf-module")) {
            String actual = taskProcessor.utils.getChildNodeText(module, key);
            if (actual != null && actual.equals(value)) {
                String index = taskProcessor.utils.getChildNodeText(module, "module-index");
                if (index != null) {
                    selected.append("<module-index>").append(MsoUtils.xmlEscape(index)).append("</module-index>");
                }
            }
        }
        selected.append("</vfModules>");
        return Integer.parseInt(taskProcessor.utils.getLowestUnusedIndex(selected.toString()));
    }
}
