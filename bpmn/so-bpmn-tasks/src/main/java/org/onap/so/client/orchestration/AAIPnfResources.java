/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020 Nokia Intellectual Property. All rights reserved.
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

package org.onap.so.client.orchestration;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.aai.entities.uri.AAIClientUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.so.bpmn.common.InjectionHelper;
import org.onap.so.bpmn.servicedecomposition.bbobjects.Pnf;
import org.onap.so.bpmn.servicedecomposition.bbobjects.ServiceInstance;
import org.onap.so.bpmn.servicedecomposition.modelinfo.ModelInfoPnf;
import org.onap.so.client.PreconditionFailedException;
import org.onap.so.client.aai.mapper.AAIObjectMapper;
import org.onap.so.db.catalog.beans.OrchestrationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

@Component
public class AAIPnfResources {

    private static final Logger logger = LoggerFactory.getLogger(AAIPnfResources.class);
    private static final List<OrchestrationStatus> ASSIGNMENT_COMPLETE = List.of(OrchestrationStatus.ASSIGNED,
            OrchestrationStatus.REGISTER, OrchestrationStatus.REGISTERED, OrchestrationStatus.ACTIVE);

    private static final int MAX_ASSIGNMENT_ATTEMPTS = 2;

    @Autowired
    private InjectionHelper injectionHelper;

    @Autowired
    private AAIObjectMapper aaiObjectMapper;

    public void createPnfAndConnectServiceInstance(Pnf pnf, ServiceInstance serviceInstance) {
        AAIResourceUri pnfUri = pnfUriForService(pnf, serviceInstance);
        AAIResourcesClient aai = injectionHelper.getAaiClient();
        Optional<ObjectNode> existing = aai.getUncached(ObjectNode.class, pnfUri.clone().depth(Depth.ZERO));
        if (existing.isPresent()) {
            ObjectNode inventory = existing.get();
            if (hasRequestedService(inventory, pnf, serviceInstance)) {
                return;
            }
            checkInventoriedOrUnset(pnf, inventory.path("orchestration-status").textValue());
        } else {
            pnf.setOrchestrationStatus(OrchestrationStatus.INVENTORIED);
            aai.create(pnfUri, aaiObjectMapper.mapPnf(pnf));
        }

        AAIResourceUri serviceInstanceUri = AAIClientUriFactory
                .createResourceUri(Types.SERVICE_INSTANCE.getFragment(serviceInstance.getServiceInstanceId()));
        aai.connect(pnfUri, serviceInstanceUri);
    }

    public void assignPnf(Pnf pnf, ServiceInstance serviceInstance) {
        AAIResourceUri pnfUri = pnfUriForService(pnf, serviceInstance);
        AAIResourcesClient aai = injectionHelper.getAaiClient();
        ObjectNode inventory = readOwnedPnf(aai, pnfUri, pnf, serviceInstance);
        if (reconcilePnfStatus(pnf, inventory, ASSIGNMENT_COMPLETE)) {
            return;
        }
        for (int attempt = 1;; attempt++) {
            try {
                writeAssignment(aai, pnfUri, pnf, inventory);
                return;
            } catch (PreconditionFailedException conflict) {
                inventory = readOwnedPnf(aai, pnfUri, pnf, serviceInstance);
                if (reconcilePnfStatus(pnf, inventory, ASSIGNMENT_COMPLETE)) {
                    return;
                }
                if (attempt == MAX_ASSIGNMENT_ATTEMPTS) {
                    throw conflict;
                }
            }
        }
    }

    public boolean reconcilePnfStatus(Pnf pnf, ServiceInstance serviceInstance, OrchestrationStatus... statuses) {
        AAIResourceUri pnfUri = pnfUriForService(pnf, serviceInstance);
        ObjectNode inventory = readOwnedPnf(injectionHelper.getAaiClient(), pnfUri, pnf, serviceInstance);
        return reconcilePnfStatus(pnf, inventory, List.of(statuses));
    }

    private ObjectNode readOwnedPnf(AAIResourcesClient aai, AAIResourceUri pnfUri, Pnf pnf,
            ServiceInstance serviceInstance) {
        ObjectNode inventory = aai.getUncached(ObjectNode.class, pnfUri.clone().depth(Depth.ZERO))
                .orElseThrow(() -> new IllegalStateException("PNF " + pnf.getPnfName() + " is missing from A&AI"));
        if (!hasRequestedService(inventory, pnf, serviceInstance)) {
            throw new IllegalStateException("PNF " + pnf.getPnfName() + " has no service relationship in A&AI");
        }
        return inventory;
    }

    private boolean reconcilePnfStatus(Pnf pnf, ObjectNode inventory, List<OrchestrationStatus> statuses) {
        String status = inventory.path("orchestration-status").textValue();
        for (OrchestrationStatus expected : statuses) {
            if (expected.toString().equals(status)) {
                pnf.setOrchestrationStatus(expected);
                JsonNode inMaint = inventory.path("in-maint");
                pnf.setInMaint(inMaint.isBoolean() ? inMaint.booleanValue() : null);
                return true;
            }
        }
        return false;
    }

    private void writeAssignment(AAIResourcesClient aai, AAIResourceUri pnfUri, Pnf pnf, ObjectNode inventory) {
        String status = inventory.path("orchestration-status").textValue();
        // An older assignment could have linked a pre-discovered PNF after writing PreCreated.
        if (!OrchestrationStatus.PRECREATED.toString().equals(status)) {
            checkInventoriedOrUnset(pnf, status);
        }
        if (StringUtils.isBlank(inventory.path("resource-version").textValue())) {
            throw new IllegalStateException("PNF " + pnf.getPnfName() + " has no A&AI resource version");
        }

        // A&AI checks resource-version on PUT. Keep the inventory fields and omit the relationship list
        // so the update leaves the edges intact.
        ObjectNode update = inventory.deepCopy();
        update.remove("relationship-list");
        updatePnfFields(pnf, update);
        update.put("orchestration-status", OrchestrationStatus.ASSIGNED.toString());
        boolean inMaint = update.path("in-maint").asBoolean(false);
        if (!update.hasNonNull("in-maint")) {
            update.put("in-maint", false);
        }
        aai.create(pnfUri, update);
        pnf.setOrchestrationStatus(OrchestrationStatus.ASSIGNED);
        pnf.setInMaint(inMaint);
    }

    private AAIResourceUri pnfUriForService(Pnf pnf, ServiceInstance serviceInstance) {
        if (StringUtils.isAnyBlank(pnf.getPnfName(), serviceInstance.getServiceInstanceId())) {
            throw new IllegalArgumentException("PNF name and service instance ID are required for assignment");
        }
        return AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().pnf(pnf.getPnfName()));
    }

    private boolean hasRequestedService(ObjectNode inventory, Pnf pnf, ServiceInstance serviceInstance) {
        if (!pnf.getPnfName().equals(inventory.path("pnf-name").textValue())) {
            throw new IllegalStateException("A&AI returned a different PNF for " + pnf.getPnfName());
        }

        JsonNode relationshipList = inventory.get("relationship-list");
        if (relationshipList == null || relationshipList.isNull()) {
            return false;
        }
        JsonNode relationships = relationshipList.path("relationship");
        if (!relationshipList.isObject()
                || (!relationships.isMissingNode() && !relationships.isArray() && !relationships.isNull())) {
            throw new IllegalStateException("PNF " + pnf.getPnfName() + " has an invalid A&AI relationship list");
        }
        boolean found = false;
        String expectedId = serviceInstance.getServiceInstanceId();
        for (JsonNode relationship : relationships) {
            String relatedTo = relationship.path("related-to").textValue();
            if (StringUtils.isBlank(relatedTo)) {
                throw new IllegalStateException("PNF " + pnf.getPnfName() + " has an unidentified A&AI relationship");
            }
            if ("service-instance".equals(relatedTo)) {
                JsonNode relationshipData = relationship.path("relationship-data");
                List<String> serviceIds = new ArrayList<>();
                for (JsonNode data : relationshipData) {
                    if ("service-instance.service-instance-id".equals(data.path("relationship-key").textValue())) {
                        serviceIds.add(data.path("relationship-value").textValue());
                    }
                }
                if (found || !relationshipData.isArray() || !List.of(expectedId).equals(serviceIds)) {
                    throw new IllegalStateException("PNF " + pnf.getPnfName()
                            + " has an ambiguous service relationship or belongs to a different service: "
                            + serviceIds);
                }
                found = true;
            }
        }
        return found;
    }

    private void checkInventoriedOrUnset(Pnf pnf, String status) {
        if (StringUtils.isNotEmpty(status) && !OrchestrationStatus.INVENTORIED.toString().equals(status)) {
            throw new IllegalStateException(String.format("PNF %s has orchestration status %s and cannot be assigned",
                    pnf.getPnfName(), status));
        }
    }

    public void updateOrchestrationStatusPnf(Pnf pnf, OrchestrationStatus orchestrationStatus) {
        AAIResourceUri pnfURI = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().pnf(pnf.getPnfName()));
        Pnf pnfCopy = pnf.shallowCopyId();
        if (orchestrationStatus.equals(OrchestrationStatus.REGISTER)
                || orchestrationStatus.equals(OrchestrationStatus.REGISTERED)) {
            pnf.setInMaint(true);
            pnfCopy.setInMaint(true);
        } else {
            pnf.setInMaint(false);
            pnfCopy.setInMaint(false);
        }

        pnf.setOrchestrationStatus(orchestrationStatus);
        pnfCopy.setOrchestrationStatus(orchestrationStatus);
        injectionHelper.getAaiClient().update(pnfURI, aaiObjectMapper.mapPnf(pnfCopy));
    }

    public void deletePnf(Pnf pnf) {
        AAIResourceUri pnfURI = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().pnf(pnf.getPnfName()));
        injectionHelper.getAaiClient().delete(pnfURI);
    }

    public void updateObjectPnf(Pnf pnf) {
        Optional<org.onap.aai.domain.yang.Pnf> pnfFromAai =
                injectionHelper.getAaiClient().get(org.onap.aai.domain.yang.Pnf.class,
                        AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().pnf(pnf.getPnfName())));
        logger.info("***in updateObjectPnf getPnfName====> {} ", pnfFromAai.get().getPnfName());
        injectionHelper.getAaiClient().update(
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().pnf(pnf.getPnfName())),
                aaiObjectMapper.mapPnf((pnf)));
    }

    /**
     * Check inMaint flag value of PNF from AAI using pnfName
     *
     * @param pnfName - pnf-id required pnf
     * @return inMaint flag value
     */
    public boolean checkInMaintFlag(String pnfName) {
        org.onap.aai.domain.yang.Pnf pnf = injectionHelper.getAaiClient()
                .get(org.onap.aai.domain.yang.Pnf.class,
                        AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().pnf(pnfName)))
                .orElse(new org.onap.aai.domain.yang.Pnf());
        return pnf.isInMaint();
    }

    private void updatePnfFields(Pnf pnf, ObjectNode inventory) {
        ModelInfoPnf model = pnf.getModelInfoPnf();
        if (model != null) {
            setIfPresent(inventory, "model-customization-id", model.getModelCustomizationUuid());
            setIfPresent(inventory, "model-invariant-id", model.getModelInvariantUuid());
            setIfPresent(inventory, "model-version-id", model.getModelUuid());
        }
        setIfPresent(inventory, "nf-role", pnf.getRole());
    }

    private void setIfPresent(ObjectNode inventory, String field, String value) {
        if (StringUtils.isNotBlank(value)) {
            inventory.put(field, value);
        }
    }
}
