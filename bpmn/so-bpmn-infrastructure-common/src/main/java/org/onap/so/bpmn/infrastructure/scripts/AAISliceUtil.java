/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 # Copyright (c) 2019, CMCC Technologies Co., Ltd.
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

import jakarta.ws.rs.NotFoundException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.ExceptionUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AAISliceUtil {

    private static final Logger LOGGER = LoggerFactory.getLogger(AAISliceUtil.class);

    private ExceptionUtil exceptionUtil = new ExceptionUtil();

    public List<String> getNSSIIdList(DelegateExecution execution, String nsiId) {
        List<String> nssiIds = new ArrayList<>();
        try {
            String errorMessage = "query nssi from aai failed.";
            Optional<ServiceInstance> nsi = queryServiceInstance(execution, nsiId, errorMessage);
            if (nsi.isEmpty() || nsi.get().getRelationshipList() == null) {
                return nssiIds;
            }

            List<Relationship> relationships = nsi.get().getRelationshipList().getRelationship();
            if (relationships != null) {
                for (Relationship relationship : relationships) {
                    if ("service-instance".equals(relationship.getRelatedTo())) {
                        String relatedLink = Objects.toString(relationship.getRelatedLink(), "");
                        String relatedId = relatedLink.substring(relatedLink.lastIndexOf('/') + 1);
                        queryServiceInstance(execution, relatedId, errorMessage)
                                .filter(instance -> "nssi".equalsIgnoreCase(instance.getServiceRole()))
                                .ifPresent(instance -> nssiIds.add(instance.getServiceInstanceId()));
                    }
                }
            }
        } catch (BpmnError error) {
            throw error;
        } catch (Exception ex) {
            String message = "Exception in getNSIFromAAI " + ex.getMessage();
            LOGGER.error(message);
            exceptionUtil.buildAndThrowWorkflowException(execution, 7000, message);
        }
        return nssiIds;
    }

    public List<ServiceInstance> getNSSIListFromAAI(DelegateExecution execution, List<String> nssiIds) {
        LOGGER.trace("***** Start getNSSIListFromAAI *****");
        List<ServiceInstance> nssiInstances = new ArrayList<>();
        if (nssiIds != null) {
            String errorMessage = "query nssi list from aai failed";
            for (String nssiId : nssiIds) {
                queryServiceInstance(execution, nssiId, errorMessage).ifPresent(nssiInstances::add);
            }
        }
        LOGGER.trace(" ***** Exit getNSSIListFromAAI *****");
        return nssiInstances;
    }

    private Optional<ServiceInstance> queryServiceInstance(DelegateExecution execution, String instanceId,
            String errorMessage) {
        LOGGER.trace(" ***** Start queryAAI *****");
        String globalSubscriberId = Objects.toString(execution.getVariable("globalSubscriberId"), null);
        String serviceType = Objects.toString(execution.getVariable("serviceType"), null);
        AAIResourceUri uri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer(globalSubscriberId).serviceSubscription(serviceType).serviceInstance(instanceId));
        if (!getAAIClient().exists(uri)) {
            exceptionUtil.buildAndThrowWorkflowException(execution, 2500, errorMessage);
        }
        AAIResultWrapper response = getAAIClient().get(uri, NotFoundException.class);
        LOGGER.trace(" ***** Exit queryAAI *****");
        return response.asBean(ServiceInstance.class);
    }

    public AAIResourcesClient getAAIClient() {
        return new AAIResourcesClient();
    }

    public ExceptionUtil getExceptionUtil() {
        return exceptionUtil;
    }

    public void setExceptionUtil(ExceptionUtil exceptionUtil) {
        this.exceptionUtil = exceptionUtil;
    }
}
