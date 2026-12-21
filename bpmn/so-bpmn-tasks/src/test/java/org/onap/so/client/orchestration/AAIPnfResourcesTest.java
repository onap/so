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

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.util.List;
import java.util.Optional;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.so.bpmn.common.InjectionHelper;
import org.onap.so.bpmn.common.data.TestDataSetup;
import org.onap.so.bpmn.servicedecomposition.bbobjects.Pnf;
import org.onap.so.bpmn.servicedecomposition.bbobjects.ServiceInstance;
import org.onap.so.bpmn.servicedecomposition.modelinfo.ModelInfoPnf;
import org.onap.so.client.PreconditionFailedException;
import org.onap.so.client.aai.mapper.AAIObjectMapper;
import org.onap.so.db.catalog.beans.OrchestrationStatus;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

@RunWith(MockitoJUnitRunner.Silent.class)
public class AAIPnfResourcesTest extends TestDataSetup {

    public static final String TEST_VERSION = "testVersion";
    private static final String PNF_NAME = "pnfTest";
    private static final String SERVICE_ID = "service-id";
    private static final AAIResourceUri PNF_URI =
            AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().pnf(PNF_NAME));
    private static final AAIResourceUri PNF_READ_URI = PNF_URI.clone().depth(Depth.ZERO);
    public static final String TEST_CUSTOMIZATION_UUID = "testCustomizationUuid";
    public static final String TEST_INVARIANT_UUID = "testInvariantUuid";
    public static final String TEST_ROLE = "testRole";

    private Pnf pnf;
    private ServiceInstance serviceInstance;

    @Mock
    protected AAIObjectMapper aaiObjectMapperMock;

    @Mock
    protected InjectionHelper injectionHelperMock;

    @Mock
    protected AAIResourcesClient aaiResourcesClientMock;

    @InjectMocks
    AAIPnfResources testedObject = new AAIPnfResources();

    @Before
    public void setUp() {
        pnf = buildPnf();
        pnf.setPnfName(PNF_NAME);
        pnf.setOrchestrationStatus(OrchestrationStatus.PRECREATED);
        serviceInstance = buildServiceInstance();
        serviceInstance.setServiceInstanceId(SERVICE_ID);

        doReturn(aaiResourcesClientMock).when(injectionHelperMock).getAaiClient();
    }

    @Test
    public void createsPnfBeforeConnectingService() {
        org.onap.aai.domain.yang.Pnf pnfYang = new org.onap.aai.domain.yang.Pnf();
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.empty());
        when(aaiObjectMapperMock.mapPnf(pnf)).thenReturn(pnfYang);

        testedObject.createPnfAndConnectServiceInstance(pnf, serviceInstance);

        assertEquals(OrchestrationStatus.INVENTORIED, pnf.getOrchestrationStatus());
        InOrder order = inOrder(aaiResourcesClientMock);
        order.verify(aaiResourcesClientMock).create(PNF_URI, pnfYang);
        order.verify(aaiResourcesClientMock).connect(eq(PNF_URI), any(AAIResourceUri.class));
    }

    @Test
    public void updateOrchestrationStatusPnfShouldSetStatusAndUpdatePnfInAAI() {
        org.onap.aai.domain.yang.Pnf pnfYang = new org.onap.aai.domain.yang.Pnf();
        doReturn(pnfYang).when(aaiObjectMapperMock).mapPnf(pnf);

        testedObject.updateOrchestrationStatusPnf(pnf, OrchestrationStatus.ACTIVE);

        assertEquals(OrchestrationStatus.ACTIVE, pnf.getOrchestrationStatus());
        verify(aaiObjectMapperMock, times(1))
                .mapPnf(argThat(arg -> OrchestrationStatus.ACTIVE.equals(arg.getOrchestrationStatus())));
        verify(aaiResourcesClientMock, times(1)).update(any(AAIResourceUri.class), eq(pnfYang));
    }

    @Test
    public void connectsUnboundInventoriedOrPrediscoveredPnfWithoutRecreatingIt() {
        for (String status : new String[] {"Inventoried", "", null}) {
            ObjectNode inventory = inventory(status);
            addRelationship(inventory, "software-version");
            when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(inventory));

            testedObject.createPnfAndConnectServiceInstance(pnf, serviceInstance);
        }

        verify(aaiResourcesClientMock, times(3)).connect(eq(PNF_URI), any(AAIResourceUri.class));
        verify(aaiResourcesClientMock, never()).create(any(), any());
    }

    @Test
    public void finishesLinkedInventoriedPnfUsingItsCurrentResourceVersion() {
        ObjectNode inventory = inventory("Inventoried");
        inventory.put("in-maint", true);
        inventory.put("serial-number", "registered-serial");
        inventory.put("registration-data", "opaque-inventory-field");
        ObjectNode relationship = addRelationship(inventory, "service-instance");
        addServiceId(relationship, SERVICE_ID);
        ModelInfoPnf model = new ModelInfoPnf();
        model.setModelCustomizationUuid(TEST_CUSTOMIZATION_UUID);
        model.setModelInvariantUuid(TEST_INVARIANT_UUID);
        model.setModelUuid(TEST_VERSION);
        pnf.setModelInfoPnf(model);
        pnf.setRole(TEST_ROLE);
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(inventory));

        testedObject.createPnfAndConnectServiceInstance(pnf, serviceInstance);
        testedObject.assignPnf(pnf, serviceInstance);

        ArgumentCaptor<ObjectNode> update = ArgumentCaptor.forClass(ObjectNode.class);
        verify(aaiResourcesClientMock).create(eq(PNF_URI), update.capture());
        verify(aaiResourcesClientMock, never()).connect(any(), any());
        assertEquals(OrchestrationStatus.ASSIGNED, pnf.getOrchestrationStatus());
        assertTrue(pnf.isInMaint());
        assertEquals("Assigned", update.getValue().path("orchestration-status").asText());
        assertEquals("v1", update.getValue().path("resource-version").asText());
        assertEquals("registered-serial", update.getValue().path("serial-number").asText());
        assertEquals("opaque-inventory-field", update.getValue().path("registration-data").asText());
        assertEquals("inventory-id", update.getValue().path("pnf-id").asText());
        assertEquals(TEST_CUSTOMIZATION_UUID, update.getValue().path("model-customization-id").asText());
        assertEquals(TEST_INVARIANT_UUID, update.getValue().path("model-invariant-id").asText());
        assertEquals(TEST_VERSION, update.getValue().path("model-version-id").asText());
        assertEquals(TEST_ROLE, update.getValue().path("nf-role").asText());
        assertFalse(update.getValue().has("relationship-list"));
    }

    @Test
    public void preservesCompletedAssignmentOrLaterLifecycleWithoutWrites() {
        for (OrchestrationStatus status : List.of(OrchestrationStatus.ASSIGNED, OrchestrationStatus.REGISTER,
                OrchestrationStatus.REGISTERED, OrchestrationStatus.ACTIVE)) {
            ObjectNode inventory = inventory(status.toString());
            inventory.put("in-maint", true);
            addServiceId(addRelationship(inventory, "service-instance"), SERVICE_ID);
            when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(inventory));

            testedObject.createPnfAndConnectServiceInstance(pnf, serviceInstance);
            testedObject.assignPnf(pnf, serviceInstance);

            assertEquals(status, pnf.getOrchestrationStatus());
            assertTrue(pnf.isInMaint());
        }
        verifyNoWrites();
    }

    @Test
    public void rejectsPnfBelongingToAnotherService() {
        ObjectNode inventory = inventory("Assigned");
        addServiceId(addRelationship(inventory, "service-instance"), "another-service");
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(inventory));

        assertThatThrownBy(() -> testedObject.createPnfAndConnectServiceInstance(pnf, serviceInstance))
                .hasMessageContaining("belongs to a different service").hasMessageContaining("another-service");
        assertThatThrownBy(() -> testedObject.assignPnf(pnf, serviceInstance))
                .hasMessageContaining("belongs to a different service");
        verifyNoWrites();
    }

    @Test
    public void rejectsMultipleServiceRelationshipsEvenWhenOneMatches() {
        ObjectNode inventory = inventory("Inventoried");
        addServiceId(addRelationship(inventory, "service-instance"), SERVICE_ID);
        addServiceId(addRelationship(inventory, "service-instance"), "another-service");
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(inventory));

        assertThatThrownBy(() -> testedObject.createPnfAndConnectServiceInstance(pnf, serviceInstance))
                .hasMessageContaining("ambiguous service relationship");
        verifyNoWrites();
    }

    @Test
    public void rejectsServiceRelationshipWithoutAnId() {
        ObjectNode inventory = inventory("Inventoried");
        addRelationship(inventory, "service-instance");
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(inventory));

        assertThatThrownBy(() -> testedObject.createPnfAndConnectServiceInstance(pnf, serviceInstance))
                .hasMessageContaining("ambiguous service relationship");
        verifyNoWrites();
    }

    @Test
    public void rejectsUnboundPnfInLaterStatus() {
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI))
                .thenReturn(Optional.of(inventory("Active")));

        assertThatThrownBy(() -> testedObject.createPnfAndConnectServiceInstance(pnf, serviceInstance))
                .hasMessageContaining("orchestration status Active");
        verifyNoWrites();
    }

    @Test
    public void doesNotOverwriteInventoryWhenResourceVersionIsMissing() {
        ObjectNode inventory = inventory("Inventoried");
        inventory.remove("resource-version");
        addServiceId(addRelationship(inventory, "service-instance"), SERVICE_ID);
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(inventory));

        assertThatThrownBy(() -> testedObject.assignPnf(pnf, serviceInstance))
                .hasMessageContaining("no A&AI resource version");
        verifyNoWrites();
    }

    @Test
    public void rejectsMalformedRelationshipList() {
        ObjectNode inventory = inventory("Inventoried");
        inventory.putArray("relationship-list");
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(inventory));

        assertThatThrownBy(() -> testedObject.createPnfAndConnectServiceInstance(pnf, serviceInstance))
                .hasMessageContaining("invalid A&AI relationship list");
        verifyNoWrites();
    }

    @Test
    public void rejectsInventoryWithADifferentPnfName() {
        ObjectNode inventory = inventory("Inventoried").put("pnf-name", "unexpected-pnf");
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(inventory));

        assertThatThrownBy(() -> testedObject.createPnfAndConnectServiceInstance(pnf, serviceInstance))
                .hasMessageContaining("different PNF");
        verifyNoWrites();
    }

    @Test
    public void reconcilesVersionConflictWhenAnotherWriterCompletedAssignment() {
        ObjectNode linked = ownedInventory("Inventoried", "v1");
        ObjectNode registered = ownedInventory("Registered", "v2").put("in-maint", true);
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(linked),
                Optional.of(registered));
        doThrow(new PreconditionFailedException("resource version changed")).when(aaiResourcesClientMock)
                .create(eq(PNF_URI), any());

        testedObject.assignPnf(pnf, serviceInstance);

        assertEquals(OrchestrationStatus.REGISTERED, pnf.getOrchestrationStatus());
        assertTrue(pnf.isInMaint());
        verify(aaiResourcesClientMock, times(2)).getUncached(ObjectNode.class, PNF_READ_URI);
        verify(aaiResourcesClientMock).create(eq(PNF_URI), any());
        verify(aaiResourcesClientMock, never()).update(any(), any());
    }

    @Test
    public void retriesEligibleAssignmentUsingFreshInventoryAndVersion() {
        ObjectNode linked = ownedInventory("Inventoried", "v1");
        ObjectNode updated = ownedInventory("Inventoried", "v2").put("serial-number", "new-serial");
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(linked),
                Optional.of(updated));
        doThrow(new PreconditionFailedException("resource version changed")).doNothing().when(aaiResourcesClientMock)
                .create(eq(PNF_URI), any());

        testedObject.assignPnf(pnf, serviceInstance);

        ArgumentCaptor<ObjectNode> update = ArgumentCaptor.forClass(ObjectNode.class);
        verify(aaiResourcesClientMock, times(2)).create(eq(PNF_URI), update.capture());
        assertEquals("v1", update.getAllValues().get(0).path("resource-version").asText());
        assertEquals("v2", update.getValue().path("resource-version").asText());
        assertEquals("new-serial", update.getValue().path("serial-number").asText());
        assertFalse(update.getValue().has("relationship-list"));
        assertEquals(OrchestrationStatus.ASSIGNED, pnf.getOrchestrationStatus());
        verify(aaiResourcesClientMock, never()).update(any(), any());
    }

    @Test
    public void rejectsChangedOwnershipDuringConflictReconciliation() {
        ObjectNode linked = ownedInventory("Inventoried", "v1");
        ObjectNode reassigned = inventory("Active").put("resource-version", "v2");
        addServiceId(addRelationship(reassigned, "service-instance"), "another-service");
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI)).thenReturn(Optional.of(linked),
                Optional.of(reassigned));
        doThrow(new PreconditionFailedException("resource version changed")).when(aaiResourcesClientMock)
                .create(eq(PNF_URI), any());

        assertThatThrownBy(() -> testedObject.assignPnf(pnf, serviceInstance))
                .hasMessageContaining("belongs to a different service");
        assertEquals(OrchestrationStatus.PRECREATED, pnf.getOrchestrationStatus());
        verify(aaiResourcesClientMock).create(eq(PNF_URI), any());
        verify(aaiResourcesClientMock, never()).update(any(), any());
    }

    @Test
    public void stopsAfterOneRetryWhenAssignmentIsStillIncomplete() {
        when(aaiResourcesClientMock.getUncached(ObjectNode.class, PNF_READ_URI))
                .thenReturn(Optional.of(ownedInventory("Inventoried", "v1")))
                .thenReturn(Optional.of(ownedInventory("Inventoried", "v2")))
                .thenReturn(Optional.of(ownedInventory("Inventoried", "v3")));
        doThrow(new PreconditionFailedException("resource version changed")).when(aaiResourcesClientMock)
                .create(eq(PNF_URI), any());

        assertThatThrownBy(() -> testedObject.assignPnf(pnf, serviceInstance))
                .isInstanceOf(PreconditionFailedException.class);
        assertEquals(OrchestrationStatus.PRECREATED, pnf.getOrchestrationStatus());
        verify(aaiResourcesClientMock, times(3)).getUncached(ObjectNode.class, PNF_READ_URI);
        verify(aaiResourcesClientMock, times(2)).create(eq(PNF_URI), any());
        verify(aaiResourcesClientMock, never()).update(any(), any());
    }

    private ObjectNode ownedInventory(String status, String version) {
        ObjectNode inventory = inventory(status).put("resource-version", version);
        addServiceId(addRelationship(inventory, "service-instance"), SERVICE_ID);
        return inventory;
    }

    private ObjectNode inventory(String status) {
        return JsonNodeFactory.instance.objectNode().put("pnf-name", PNF_NAME).put("pnf-id", "inventory-id")
                .put("orchestration-status", status).put("resource-version", "v1");
    }

    private ObjectNode addRelationship(ObjectNode inventory, String relatedTo) {
        return inventory.withObjectProperty("relationship-list").withArray("relationship").addObject().put("related-to",
                relatedTo);
    }

    private void addServiceId(ObjectNode relationship, String id) {
        relationship.withArray("relationship-data").addObject()
                .put("relationship-key", "service-instance.service-instance-id").put("relationship-value", id);
    }

    private void verifyNoWrites() {
        verify(aaiResourcesClientMock, never()).create(any(), any());
        verify(aaiResourcesClientMock, never()).connect(any(), any());
        verify(aaiResourcesClientMock, never()).update(any(), any());
    }
}
