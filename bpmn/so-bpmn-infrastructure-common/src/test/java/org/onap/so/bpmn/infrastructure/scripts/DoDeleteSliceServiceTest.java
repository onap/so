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

import java.io.IOException;
import java.util.stream.Collectors;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import jakarta.ws.rs.NotFoundException;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.RelationshipList;
import org.onap.aai.domain.yang.ServiceInstance;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIPluralResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;

public class DoDeleteSliceServiceTest extends MsoGroovyTest {
    @Before
    public void init() throws IOException {
        super.init("DoDeleteSliceServiceTest");
    }

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

    @Test
    public void testPreProcessRequest() throws Exception {
        when(mockExecution.getVariable("serviceType")).thenReturn("5G");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("e2a747a0-2ca6-476d-ac28-de999cf3fbfe");

        DoDeleteSliceService doDeleteSliceService = new DoDeleteSliceService();
        doDeleteSliceService.preProcessRequest(mockExecution);

        Mockito.verify(mockExecution, times(1)).setVariable((String) captor.capture(), captor.capture());
        List<Object> values = captor.getAllValues();
        assertNotNull(values);
    }

    @Test
    public void testQueryE2ESliceSeriveFromAAI() throws Exception {
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("5ad89cf9-0569-4a93-9306-d8324321e2be");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("serviceType")).thenReturn("5G");

        AAIResourceUri resourceUri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer("5GCustomer")
                        .serviceSubscription("5G").serviceInstance("5ad89cf9-0569-4a93-9306-d8324321e2be"));
        DoDeleteSliceService obj = spy(DoDeleteSliceService.class);

        AAIResultWrapper wrapper = new AAIResultWrapper(mockQuerySliceServiceReturn());
        when(obj.getAAIClient()).thenReturn(client);
        when(client.exists(resourceUri)).thenReturn(true);
        when(client.get(resourceUri, NotFoundException.class)).thenReturn(wrapper);
        AAIResourceUri sliceProfileUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer("5GCustomer").serviceSubscription("5G").serviceInstance("5G-666"));
        when(client.exists(sliceProfileUri)).thenReturn(true);
        when(client.get(sliceProfileUri, NotFoundException.class))
                .thenReturn(new AAIResultWrapper(mockSliceProfileInstance()));
        obj.queryServiceProfileFromAAI(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("snssai"), captor.capture());
        String snssai = (String) captor.getValue();
        assertEquals("01-010101", snssai);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sliceProfileList"), captor.capture());
        List<ServiceInstance> sliceProfileList = (List<ServiceInstance>) captor.getValue();
        assertEquals(List.of("5G-666"),
                sliceProfileList.stream().map(item -> item.getServiceInstanceId()).collect(Collectors.toList()));
    }

    @Test
    public void testGetAllottedResFromAAI() throws Exception {
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("5ad89cf9-0569-4a93-9306-d8324321e2be");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("serviceType")).thenReturn("5G");

        AAIPluralResourceUri resourceUri = AAIUriFactory
                .createResourceUri(AAIFluentTypeBuilder.business().customer("5GCustomer").serviceSubscription("5G")
                        .serviceInstance("5ad89cf9-0569-4a93-9306-d8324321e2be").allottedResources());
        DoDeleteSliceService obj = spy(DoDeleteSliceService.class);

        AAIResultWrapper wrapper = new AAIResultWrapper(mockQueryAllottedResource());
        when(obj.getAAIClient()).thenReturn(client);
        when(client.exists(resourceUri)).thenReturn(true);
        when(client.get(resourceUri, NotFoundException.class)).thenReturn(wrapper);
        obj.getAllottedResFromAAI(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("nsiId"), captor.capture());
        String nsiId = (String) captor.getValue();
        assertEquals("5G-888", nsiId);
    }

    @Test
    public void testGetNSIFromAAI() throws Exception {
        when(mockExecution.getVariable("nsiId")).thenReturn("5G-888");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("serviceType")).thenReturn("5G");

        AAIResourceUri resourceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer("5GCustomer").serviceSubscription("5G").serviceInstance("5G-888"));
        DoDeleteSliceService obj = spy(DoDeleteSliceService.class);

        AAIResultWrapper wrapper = new AAIResultWrapper(mockNSIReturn());
        when(obj.getAAIClient()).thenReturn(client);
        when(client.exists(resourceUri)).thenReturn(true);
        when(client.get(resourceUri, NotFoundException.class)).thenReturn(wrapper);
        AAIResourceUri nssiUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business().customer("5GCustomer")
                .serviceSubscription("5G").serviceInstance("5G-999"));
        when(client.exists(nssiUri)).thenReturn(true);
        when(client.get(nssiUri, NotFoundException.class)).thenReturn(new AAIResultWrapper(mockNSSIReturn()));
        obj.getNSIFromAAI(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("nssiIdList"), captor.capture());
        List<String> nssiIdList = (List<String>) captor.getValue();
        assertEquals(List.of("5G-999"), nssiIdList);
    }

    @Test
    public void testGetNSSIListFromAAI() throws Exception {
        List<String> nssiIdList = new ArrayList<>();
        nssiIdList.add("5G-999");

        when(mockExecution.getVariable("nssiIdList")).thenReturn(nssiIdList);
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("serviceType")).thenReturn("5G");

        AAIResourceUri resourceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.business()
                .customer("5GCustomer").serviceSubscription("5G").serviceInstance("5G-999"));
        DoDeleteSliceService obj = spy(DoDeleteSliceService.class);

        AAIResultWrapper wrapper = new AAIResultWrapper(mockNSSIReturn());
        when(obj.getAAIClient()).thenReturn(client);
        when(client.exists(resourceUri)).thenReturn(true);
        when(client.get(resourceUri, NotFoundException.class)).thenReturn(wrapper);
        obj.getNSSIListFromAAI(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("nssiInstanceList"), captor.capture());
        List<ServiceInstance> nssiInstanceList = (List<ServiceInstance>) captor.getValue();
        assertNotNull(nssiInstanceList);
    }

    @Test
    public void testGetCurrentNSSI() throws Exception {
        ServiceInstance nssi = new ServiceInstance();
        nssi.setServiceInstanceId("5G-999");
        nssi.setModelInvariantId("21d57d4b-52ad-4d3c-a798-248b5bb9124a");
        nssi.setModelVersionId("bfba363e-e39c-4bd9-a9d5-1371c28f4d22");
        List<ServiceInstance> nssiInstanceList = new ArrayList<>();
        nssiInstanceList.add(nssi);
        when(mockExecution.getVariable("currentNSSIIndex")).thenReturn(0);
        when(mockExecution.getVariable("nssiInstanceList")).thenReturn(nssiInstanceList);
        when(mockExecution.getVariable("snssai")).thenReturn("01-010101");
        when(mockExecution.getVariable("nsiId")).thenReturn("5G-888");
        when(mockExecution.getVariable("operationId")).thenReturn("998c2081-5a71-4a39-9ae6-d6b7c5bb50c0");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("5G-777");
        when(mockExecution.getVariable("msoRequestId")).thenReturn("4c614769-f58a-4556-8ad9-dcd903077c82");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("5GCustomer");
        when(mockExecution.getVariable("serviceType")).thenReturn("5G");
        when(mockExecution.getVariable("proportion")).thenReturn("90");

        DoDeleteSliceService ddss = new DoDeleteSliceService();
        ddss.getCurrentNSSI(mockExecution);
        verify(mockExecution, times(1)).setVariable(eq("currentNSSI"), captor.capture());
        Map currentNSSI = (Map) captor.getValue();
        assertTrue(currentNSSI.size() > 0);
    }

    @Test
    public void testQuerySliceProfileFromAAI() throws Exception {
        Relationship relationship = new Relationship();
        relationship.setRelatedTo("service-instance");
        relationship.setRelatedLink(
                "/aai/v16/business/customers/customer/5GCustomer/service-subscriptions/service-subscription/5G/service-instances/service-instance/5G-666");
        RelationshipList relationshipList = new RelationshipList();
        relationshipList.getRelationship().add(relationship);
        ServiceInstance nssi = new ServiceInstance();
        nssi.setServiceInstanceId("5G-999");
        nssi.setRelationshipList(relationshipList);
        ServiceInstance sliceProfileInstance = new ServiceInstance();
        sliceProfileInstance.setServiceInstanceId("5G-666");
        sliceProfileInstance.setServiceRole("slice-profile");

        when(mockExecution.getVariable("currentNSSIIndex")).thenReturn(0);
        when(mockExecution.getVariable("nssiInstanceList")).thenReturn(List.of(nssi));
        when(mockExecution.getVariable("sliceProfileList")).thenReturn(List.of(sliceProfileInstance));
        when(mockExecution.getVariable("proportion")).thenReturn("90");

        DoDeleteSliceService ddss = new DoDeleteSliceService();
        ddss.getCurrentNSSI(mockExecution);
        verify(mockExecution, times(1)).setVariable(eq("currentNSSI"), captor.capture());
        Map currentNSSI = (Map) captor.getValue();
        assertEquals("5G-999", currentNSSI.get("nssiServiceInstanceId"));
        assertEquals("5G-666", currentNSSI.get("profileId"));
    }

    @Test
    public void parseNextNSSI() throws Exception {
        ServiceInstance nssi = new ServiceInstance();
        nssi.setServiceInstanceId("5G-999");
        nssi.setModelInvariantId("21d57d4b-52ad-4d3c-a798-248b5bb9124b");
        nssi.setModelVersionId("bfba363e-e39c-4bd9-a9d5-1371c28f4d22");
        List<ServiceInstance> nssiInstanceList = new ArrayList<>();
        nssiInstanceList.add(nssi);
        when(mockExecution.getVariable("currentNSSIIndex")).thenReturn(0);
        when(mockExecution.getVariable("nssiInstanceList")).thenReturn(nssiInstanceList);

        DoDeleteSliceService ddss = new DoDeleteSliceService();
        ddss.parseNextNSSI(mockExecution);
        verify(mockExecution, times(1)).setVariable(eq("isAllNSSIFinished"), captor.capture());
        assertEquals("true", captor.getValue());
    }

    private String mockSliceProfile() {
        String expect = ("{\n" + "                        \"slice-profile\": [\n" + "                            {\n"
                + "                                \"profile-id\": \"ddf57704-fe8d-417b-882d-2f2a12ddb225\",\n"
                + "                                \"latency\": 20,\n"
                + "                                \"max-number-of-UEs\": 0,\n"
                + "                                \"coverage-area-TA-list\": \"[{\\\"province\\\":\\\"??\\\",\\\"city\\\":\\\"???\\\",\\\"county\\\":\\\"???\\\",\\\"street\\\":\\\"?????\\\"}]\",\n"
                + "                                \"ue-mobility-level\": \"stationary\",\n"
                + "                                \"resource-sharing-level\": \"0\",\n"
                + "                                \"exp-data-rate-UL\": 100,\n"
                + "                                \"exp-data-rate-DL\": 100,\n"
                + "                                \"activity-factor\": 0,\n"
                + "                                \"e2e-latency\": 0,\n"
                + "                                \"jitter\": 0,\n"
                + "                                \"survival-time\": 0,\n"
                + "                                \"exp-data-rate\": 0,\n"
                + "                                \"payload-size\": 0,\n"
                + "                                \"traffic-density\": 0,\n"
                + "                                \"conn-density\": 0,\n"
                + "                                \"s-nssai\": \"01003\",\n"
                + "                                \"resource-version\": \"1580800791373\"\n"
                + "                            }\n" + "                        ]\n" + "                    }\n"
                + "                ");
        return expect;
    }

    private String mockSliceProfileInstance() {
        return ("\n" + "                    {\n" + "                        \"service-instance-id\": \"5G-666\",\n"
                + "                        \"service-instance-name\": \"eMBB_Slice_Profile_5GCustomer\",\n"
                + "                        \"service-role\": \"slice-profile\",\n"
                + "                        \"environment-context\": \"01-010101\"\n" + "                    }\n"
                + "                ");
    }

    private String mockNSSIReturn() {
        String expect = ("\n" + "                    {\n"
                + "                        \"service-instance-id\": \"5G-999\",\n"
                + "                        \"service-instance-name\": \"eMBB_Slice_NSSI_5GCustomer\",\n"
                + "                        \"service-type\": \"eMBB\",\n"
                + "                        \"service-role\": \"nssi\",\n"
                + "                        \"environment-context\": \"cn\",\n"
                + "                        \"model-invariant-id\": \"21d57d4b-52ad-4d3c-a798-248b5bb9124a\",\n"
                + "                        \"model-version-id\": \"bfba363e-e39c-4bd9-a9d5-1371c28f4d22\",\n"
                + "                        \"service-instance-location-id\": \"300-01|300-02\",\n"
                + "                        \"resource-version\": \"1578449638032\",\n"
                + "                        \"orchestration-status\": \"activated\",\n"
                + "                        \"relationship-list\": {\n"
                + "                            \"relationship\": [\n" + "                                {\n"
                + "                                    \"related-to\": \"service-instance\",\n"
                + "                                    \"relationship-label\": \"org.onap.relationships.inventory.ComposedOf\",\n"
                + "                                    \"related-link\": \"/aai/v16/business/customers/customer/5GCustomer/service-subscriptions/service-subscription/5G/service-instances/service-instance/5G-888\",\n"
                + "                                    \"relationship-data\": [\n"
                + "                                        {\n"
                + "                                            \"relationship-key\": \"customer.global-customer-id\",\n"
                + "                                            \"relationship-value\": \"5GCustomer\"\n"
                + "                                        },\n" + "                                        {\n"
                + "                                            \"relationship-key\": \"service-subscription.service-type\",\n"
                + "                                            \"relationship-value\": \"5G\"\n"
                + "                                        },\n" + "                                        {\n"
                + "                                            \"relationship-key\": \"service-instance.service-instance-id\",\n"
                + "                                            \"relationship-value\": \"5G-888\"\n"
                + "                                        }\n" + "                                    ],\n"
                + "                                    \"related-to-property\": [\n"
                + "                                        {\n"
                + "                                            \"property-key\": \"service-instance.service-instance-name\",\n"
                + "                                            \"property-value\": \"eMBB_e2e_Slice_Service_5GCustomer\"\n"
                + "                                        }\n" + "                                    ]\n"
                + "                                }\n" + "                            ]\n"
                + "                        }\n" + "                    }\n" + "                ");
        return expect;
    }

    private String mockNSIReturn() {
        String expect = ("\n" + "                    {\n"
                + "                        \"service-instance-id\": \"5G-888\",\n"
                + "                        \"service-instance-name\": \"eMBB_e2e_Slice_Service_5GCustomer\",\n"
                + "                        \"service-type\": \"embb\",\n"
                + "                        \"service-role\": \"nsi\",\n"
                + "                        \"model-invariant-id\": \"0e9bcb9a-c832-433b-a0c1-74866768f608\",\n"
                + "                        \"model-version-id\": \"2c5fd79d-0f84-4057-9222-952cb6f27036\",\n"
                + "                        \"service-instance-location-id\": \"300-01|300-02\",\n"
                + "                        \"resource-version\": \"1579691104911\",\n"
                + "                        \"orchestration-status\": \"activated\",\n"
                + "                        \"relationship-list\": {\n"
                + "                            \"relationship\": [\n" + "                                {\n"
                + "                                    \"related-to\": \"service-instance\",\n"
                + "                                    \"relationship-label\": \"org.onap.relationships.inventory.ComposedOf\",\n"
                + "                                    \"related-link\": \"/aai/v16/business/customers/customer/5GCustomer/service-subscriptions/service-subscription/5G/service-instances/service-instance/5G-999\",\n"
                + "                                    \"relationship-data\": [\n"
                + "                                        {\n"
                + "                                            \"relationship-key\": \"customer.global-customer-id\",\n"
                + "                                            \"relationship-value\": \"5GCustomer\"\n"
                + "                                        },\n" + "                                        {\n"
                + "                                            \"relationship-key\": \"service-subscription.service-type\",\n"
                + "                                            \"relationship-value\": \"5G\"\n"
                + "                                        },\n" + "                                        {\n"
                + "                                            \"relationship-key\": \"service-instance.service-instance-id\",\n"
                + "                                            \"relationship-value\": \"5G-999\"\n"
                + "                                        }\n" + "                                    ],\n"
                + "                                    \"related-to-property\": [\n"
                + "                                        {\n"
                + "                                            \"property-key\": \"service-instance.service-instance-name\",\n"
                + "                                            \"property-value\": \"eMBB_Slice_NSSI_5GCustomer\"\n"
                + "                                        }\n" + "                                    ]\n"
                + "                                },\n" + "                                {\n"
                + "                                    \"related-to\": \"allotted-resource\",\n"
                + "                                    \"relationship-label\": \"org.onap.relationships.inventory.Uses\",\n"
                + "                                    \"related-link\": \"/aai/v16/business/customers/customer/5GCustomer/service-subscriptions/service-subscription/5G/service-instances/service-instance/5G-777/allotted-resources/allotted-resource/5G-1234\",\n"
                + "                                    \"relationship-data\": [\n"
                + "                                        {\n"
                + "                                            \"relationship-key\": \"customer.global-customer-id\",\n"
                + "                                            \"relationship-value\": \"5GCustomer\"\n"
                + "                                        },\n" + "                                        {\n"
                + "                                            \"relationship-key\": \"service-subscription.service-type\",\n"
                + "                                            \"relationship-value\": \"5G\"\n"
                + "                                        },\n" + "                                        {\n"
                + "                                            \"relationship-key\": \"service-instance.service-instance-id\",\n"
                + "                                            \"relationship-value\": \"5G-777\"\n"
                + "                                        },\n" + "                                        {\n"
                + "                                            \"relationship-key\": \"allotted-resource.id\",\n"
                + "                                            \"relationship-value\": \"5G-1234\"\n"
                + "                                        }\n" + "                                    ],\n"
                + "                                    \"related-to-property\": [\n"
                + "                                        {\n"
                + "                                            \"property-key\": \"allotted-resource.description\"\n"
                + "                                        },\n" + "                                        {\n"
                + "                                            \"property-key\": \"allotted-resource.allotted-resource-name\"\n"
                + "                                        }\n" + "                                    ]\n"
                + "                                }\n" + "                            ]\n"
                + "                        }\n" + "                    }\n" + "                ");
        return expect;
    }

    private String mockQueryAllottedResource() {
        String expect = ("{\n" + "                        \"allotted-resource\": [\n"
                + "                            {\n" + "                                \"id\": \"5G-1234\",\n"
                + "                                \"resource-version\": \"1577454983471\",\n"
                + "                                \"relationship-list\": {\n"
                + "                                    \"relationship\": [\n"
                + "                                        {\n"
                + "                                            \"related-to\": \"service-instance\",\n"
                + "                                            \"relationship-label\": \"org.onap.relationships.inventory.Uses\",\n"
                + "                                            \"related-link\": \"/aai/v16/business/customers/customer/5GCustomer/service-subscriptions/service-subscription/5G/service-instances/service-instance/5G-888\",\n"
                + "                                            \"relationship-data\": [\n"
                + "                                                {\n"
                + "                                                    \"relationship-key\": \"customer.global-customer-id\",\n"
                + "                                                    \"relationship-value\": \"5GCustomer\"\n"
                + "                                                },\n"
                + "                                                {\n"
                + "                                                    \"relationship-key\": \"service-subscription.service-type\",\n"
                + "                                                    \"relationship-value\": \"5G\"\n"
                + "                                                },\n"
                + "                                                {\n"
                + "                                                    \"relationship-key\": \"service-instance.service-instance-id\",\n"
                + "                                                    \"relationship-value\": \"5G-888\"\n"
                + "                                                }\n"
                + "                                            ],\n"
                + "                                            \"related-to-property\": [\n"
                + "                                                {\n"
                + "                                                    \"property-key\": \"service-instance.service-instance-name\",\n"
                + "                                                    \"property-value\": \"eMBB_e2e_Slice_Service_5GCustomer\"\n"
                + "                                                }\n"
                + "                                            ]\n" + "                                        }\n"
                + "                                    ]\n" + "                                }\n"
                + "                            }\n" + "                        ]\n" + "                    }\n"
                + "                ");
        return expect;
    }

    public String mockQuerySliceServiceReturn() {
        String expect = ("{\n" + "                        \"service-instance-id\": \"5G-777\",\n"
                + "                        \"service-instance-name\": \"eMBB_e2e_Slice_Service_5GCustomer\",\n"
                + "                        \"service-type\": \"embb\",\n"
                + "                        \"service-role\": \"e2eslice-service\",\n"
                + "                        \"environment-context\": \"01-010101\",\n"
                + "                        \"model-invariant-id\": \"e65d737a-41e0-4ad1-958f-56defdf2e907\",\n"
                + "                        \"model-version-id\": \"f2f5967e-72d3-4c5c-b880-e214e71dba4e\",\n"
                + "                        \"service-instance-location-id\": \"300-01|300-02\",\n"
                + "                        \"resource-version\": \"1578449638436\",\n"
                + "                        \"orchestration-status\": \"activated\",\n"
                + "                        \"relationship-list\": {\n"
                + "                            \"relationship\": [\n" + "                                {\n"
                + "                                    \"related-to\": \"service-instance\",\n"
                + "                                    \"relationship-label\": \"org.onap.relationships.inventory.ComposedOf\",\n"
                + "                                    \"related-link\": \"/aai/v16/business/customers/customer/5GCustomer/service-subscriptions/service-subscription/5G/service-instances/service-instance/5G-666\",\n"
                + "                                    \"relationship-data\": [\n"
                + "                                        {\n"
                + "                                            \"relationship-key\": \"customer.global-customer-id\",\n"
                + "                                            \"relationship-value\": \"5GCustomer\"\n"
                + "                                        },\n" + "                                        {\n"
                + "                                            \"relationship-key\": \"service-subscription.service-type\",\n"
                + "                                            \"relationship-value\": \"5G\"\n"
                + "                                        },\n" + "                                        {\n"
                + "                                            \"relationship-key\": \"service-instance.service-instance-id\",\n"
                + "                                            \"relationship-value\": \"5G-666\"\n"
                + "                                        }\n" + "                                    ],\n"
                + "                                    \"related-to-property\": [\n"
                + "                                        {\n"
                + "                                            \"property-key\": \"service-instance.service-instance-name\",\n"
                + "                                            \"property-value\": \"eMBB_Slice_Communication_Service_5GCustomer\"\n"
                + "                                        }\n" + "                                    ]\n"
                + "                                }\n" + "                            ]\n"
                + "                        }\n" + "                    }\n" + "                ");
        return expect;
    }

}
