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

import static org.apache.commons.lang3.StringUtils.isBlank;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.UriBuilder;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.aai.domain.yang.AllottedResource;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.so.client.PreconditionFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;

public class AllottedResourceUtils {
    private static final Logger logger = LoggerFactory.getLogger(AllottedResourceUtils.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();
    private MsoUtils utils;

    public AllottedResourceUtils(AbstractServiceTaskProcessor taskProcessor) {
        this.utils = taskProcessor.utils;
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }

    public MsoUtils getUtils() {
        return utils;
    }

    public void setUtils(MsoUtils utils) {
        this.utils = utils;
    }

    public String getAROrchStatus(DelegateExecution execution) {
        String role = (String) execution.getVariable("allottedResourceRole");
        String xml = (String) execution.getVariable("CSI_service");
        if (isBlank(xml)) {
            return null;
        }
        try {
            Element relationshipList = MsoUtils.children(MsoUtils.parse(xml)).stream()
                    .filter(child -> "relationship-list".equals(child.getLocalName())).findFirst().orElse(null);
            if (relationshipList == null) {
                return null;
            }
            for (Element relationship : MsoUtils.children(relationshipList)) {
                if (!"relationship".equals(relationship.getLocalName())
                        || !"allotted-resource".equals(utils.getChildNodeText(relationship, "related-to"))) {
                    continue;
                }
                String link = utils.getChildNodeText(relationship, "related-link");
                if (link != null && getARbyLink(execution, link, role).isPresent()) {
                    return (String) execution.getVariable("aaiAROrchStatus");
                }
            }
        } catch (Exception e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error in getAROrchStatus" + e.getMessage());
        }
        return null;
    }

    public boolean ifExistsAR(DelegateExecution execution, String allottedResourceId) {
        try {
            AAIResourceUri uri =
                    AAIClientUriFactory.createResourceUri(Types.ALLOTTED_RESOURCE.getFragment(allottedResourceId));
            Optional<AllottedResource> resource = getAAIClient().get(uri).asBean(AllottedResource.class);
            if (resource.isPresent()) {
                setExecutionVariables(execution, resource.get(), uri);
                return true;
            }
        } catch (Exception e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error in ifExistsAR" + e.getMessage());
        }
        return false;
    }

    public String getPSIFmARLink(DelegateExecution execution, String arLink) {
        return arLink.split("/service-instance/")[1].split("/allotted-resources/")[0];
    }

    public Optional<AllottedResource> getARbyLink(DelegateExecution execution, String link, String role) {
        Optional<AllottedResource> resource = Optional.empty();
        try {
            AAIResourceUri uri = allottedResourceUri(link);
            resource = getAAIClient().get(AllottedResource.class, uri);
            if (resource.isPresent() && (isBlank(role) || role.equals(resource.get().getRole()))) {
                setExecutionVariables(execution, resource.get(), uri);
            }
        } catch (Exception e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500,
                    "Internal Error in GetAaiAR" + e.getMessage());
        }
        return resource;
    }

    public void setExecutionVariables(DelegateExecution execution, AllottedResource resource, AAIResourceUri uri) {
        execution.setVariable("aaiARGetResponse", resource);
        execution.setVariable("aaiARPath", uri.build().toString());
        execution.setVariable("aaiARResourceVersion", resource.getResourceVersion());
        execution.setVariable("aaiAROrchStatus", StringUtils.defaultIfEmpty(resource.getOrchestrationStatus(), " "));
    }

    public void updateAROrchStatus(DelegateExecution execution, String status, String aaiARPath) {
        try {
            AllottedResource resource = new AllottedResource();
            resource.setOrchestrationStatus(status);
            getAAIClient().update(allottedResourceUri(aaiARPath), resource);
        } catch (Exception e) {
            logger.error("Exception while updating the A&AI allotted resource", e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 500,
                    "Internal Error in updateAROrchStatus." + e.getMessage());
        }
    }

    public void deleteAR(DelegateExecution execution, String aaiARPath) {
        try {
            getAAIClient().delete(allottedResourceUri(aaiARPath));
        } catch (NotFoundException e) {
            logger.debug("The A&AI allotted resource was already deleted");
        } catch (PreconditionFailedException e) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 412,
                    "DeleteAR Received a resource-version Mismatch Error Response from AAI");
        } catch (Exception e) {
            logger.debug("Unable to delete the A&AI allotted resource", e);
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, "Internal Error - Occured During Delete AR");
        }
        execution.setVariable("wasDeleted", "true");
    }

    public void buildAAIErrorResponse(DelegateExecution execution, String response, String errorMessage) {
        if (response != null && (response.contains("Fault") || response.contains("RESTFault"))) {
            WorkflowException workflowException = exceptionUtil.MapAAIExceptionToWorkflowException(response, execution);
            execution.setVariable("WorkflowException", workflowException);
        } else {
            exceptionUtil.buildWorkflowException(execution, 500, errorMessage);
        }
        throw new BpmnError("MSOWorkflowException");
    }

    public AAIResourcesClient getAAIClient() {
        return new AAIResourcesClient();
    }

    private static AAIResourceUri allottedResourceUri(String path) {
        return AAIUriFactory.createResourceFromExistingURI(Types.ALLOTTED_RESOURCE, UriBuilder.fromPath(path).build());
    }
}
