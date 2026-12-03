/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.bpmn.infrastructure.scripts;

import static org.mockito.ArgumentMatchers.nullable;
import java.util.Optional;
import java.io.IOException;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.aai.domain.yang.VolumeGroup;
import org.onap.so.bpmn.common.scripts.DeleteAAIVfModule;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.aaiclient.client.aai.AAIObjectType;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.graphinventory.exceptions.GraphInventoryUriComputationException;
import jakarta.ws.rs.NotFoundException;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class DeleteVfModuleVolumeInfraV1Test extends MsoGroovyTest {

    @Spy
    DeleteVfModuleVolumeInfraV1 deleteVfModuleVolumeInfraV1;

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

    @Before
    public void init() throws IOException {
        super.init("DeleteVfModuleVolumeInfraV1");
        MockitoAnnotations.openMocks(this);
        when(deleteVfModuleVolumeInfraV1.getAAIClient()).thenReturn(client);
        when(mockExecution.getVariable("testProcessKey")).thenReturn("DeleteVfModuleVolumeInfraV1");
    }

    String deleteVnfAdapterRequestXml = "<deleteVolumeGroupRequest>\n" + "   <cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n"
            + "   <cloudOwner>CloudOwner</cloudOwner>\n" + "   <tenantId>fba1bd1e195a404cacb9ce17a9b2b421</tenantId>\n"
            + "   <volumeGroupId>78987</volumeGroupId>\n" + "   <volumeGroupStackId/>\n"
            + "   <skipAAI>true</skipAAI>\n" + "   <msoRequest>\n"
            + "      <requestId>TEST-REQUEST-ID-0123</requestId>\n"
            + "      <serviceInstanceId>1234</serviceInstanceId>\n" + "   </msoRequest>\n"
            + "   <messageId>ebb9ef7b-a6a5-40e6-953e-f868f1767677</messageId>\n"
            + "   <notificationUrl>http://localhost:28080/mso/WorkflowMessage/VNFAResponse/ebb9ef7b-a6a5-40e6-953e-f868f1767677</notificationUrl>\n"
            + "</deleteVolumeGroupRequest>";

    String dbRequestXml = "<soapenv:Envelope xmlns:req=\"http://org.onap.so/requestsdb\"\n"
            + "                  xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
            + "   <soapenv:Header/>\n" + "   <soapenv:Body>\n" + "      <req:updateInfraRequest>\n"
            + "         <requestId>TEST-REQUEST-ID-0123</requestId>\n"
            + "         <lastModifiedBy>BPMN</lastModifiedBy>\n"
            + "         <statusMessage>VolumeGroup successfully deleted</statusMessage>\n"
            + "         <requestStatus>COMPLETE</requestStatus>\n" + "         <progress>100</progress>\n"
            + "         <vnfOutputs/>\n" + "      </req:updateInfraRequest>\n" + "   </soapenv:Body>\n"
            + "</soapenv:Envelope>";

    String completionRequestXml = "<aetgt:MsoCompletionRequest xmlns=\"http://org.onap/so/infra/vnf-request/v1\"\n"
            + "                            xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
            + "                            xmlns:ns=\"http://org.onap/so/request/types/v1\">\n" + "   <request-info>\n"
            + "      <request-id>TEST-REQUEST-ID-0123</request-id>\n" + "      <action>DELETE</action>\n"
            + "      <source>VID</source>\n" + "   </request-info>\n"
            + "   <aetgt:status-message>Volume Group has been deleted successfully.</aetgt:status-message>\n"
            + "   <aetgt:mso-bpel-name>BPMN VF Module Volume action: DELETE</aetgt:mso-bpel-name>\n"
            + "</aetgt:MsoCompletionRequest>";

    String falloutHandlerRequestXml = "<aetgt:FalloutHandlerRequest xmlns=\"http://org.onap/so/infra/vnf-request/v1\"\n"
            + "                             xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
            + "                             xmlns:ns=\"http://org.onap/so/request/types/v1\">\n" + "   <request-info>\n"
            + "      <request-id>TEST-REQUEST-ID-0123</request-id>\n" + "      <action>DELETE</action>\n"
            + "      <source>VID</source>\n" + "   </request-info>\n" + "   <aetgt:WorkflowException>\n"
            + "      <aetgt:ErrorMessage>Unexpected Error</aetgt:ErrorMessage>\n"
            + "      <aetgt:ErrorCode>5000</aetgt:ErrorCode>\n" + "   </aetgt:WorkflowException>\n"
            + "</aetgt:FalloutHandlerRequest>";


    @Test
    public void testPrepareVnfAdapterDeleteRequest() {

        ExecutionEntity mockExecution = setupMock("DeleteVfModuleVolumeInfraV1");
        when(mockExecution.getVariable("DELVfModVol_cloudRegion")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable("DELVfModVol_cloudOwner")).thenReturn("CloudOwner");
        when(mockExecution.getVariable("DELVfModVol_tenantId")).thenReturn("fba1bd1e195a404cacb9ce17a9b2b421");
        when(mockExecution.getVariable("DELVfModVol_volumeGroupId")).thenReturn("78987");
        when(mockExecution.getVariable("DELVfModVol_volumeGroupHeatStackId")).thenReturn("");
        when(mockExecution.getVariable("DELVfModVol_requestId")).thenReturn("TEST-REQUEST-ID-0123");
        when(mockExecution.getVariable("DELVfModVol_serviceId")).thenReturn("1234");
        when(mockExecution.getVariable("DELVfModVol_messageId")).thenReturn("ebb9ef7b-a6a5-40e6-953e-f868f1767677");
        when(mockExecution.getVariable("mso.workflow.message.endpoint"))
                .thenReturn("http://localhost:28080/mso/WorkflowMessage");
        when(mockExecution.getVariable("mso.use.qualified.host")).thenReturn("");

        DeleteVfModuleVolumeInfraV1 myproc = new DeleteVfModuleVolumeInfraV1();
        myproc.prepareVnfAdapterDeleteRequest(mockExecution, "true");

        verify(mockExecution).setVariable("DELVfModVol_deleteVnfARequest", deleteVnfAdapterRequestXml);

    }

    @Test
    // @Ignore
    public void testPrepareDbRequest() {

        ExecutionEntity mockExecution = setupMock("DeleteVfModuleVolumeInfraV1");
        when(mockExecution.getVariable("DELVfModVol_requestId")).thenReturn("TEST-REQUEST-ID-0123");
        when(mockExecution.getVariable("DELVfModVol_volumeOutputs")).thenReturn("");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        DeleteVfModuleVolumeInfraV1 myproc = new DeleteVfModuleVolumeInfraV1();
        myproc.prepareDBRequest(mockExecution, "true");

        verify(mockExecution).setVariable("DELVfModVol_updateInfraRequest", dbRequestXml);
    }

    @Test
    public void testPrepareCompletionHandlerRequest() {

        ExecutionEntity mockExecution = setupMock("DeleteVfModuleVolumeInfraV1");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("TEST-REQUEST-ID-0123");
        when(mockExecution.getVariable("DELVfModVol_source")).thenReturn("VID");

        DeleteVfModuleVolumeInfraV1 myproc = new DeleteVfModuleVolumeInfraV1();
        myproc.prepareCompletionHandlerRequest(mockExecution, "true");

        verify(mockExecution).setVariable("DELVfModVol_CompleteMsoProcessRequest", completionRequestXml);
    }

    @Test
    public void testPrepareFalloutHandler() {

        WorkflowException workflowException =
                new WorkflowException("DeleteVfModuleVolumeInfraV1", 5000, "Unexpected Error");

        ExecutionEntity mockExecution = setupMock("DeleteVfModuleVolumeInfraV1");

        when(mockExecution.getVariable("DELVfModVol_requestId")).thenReturn("TEST-REQUEST-ID-0123");
        when(mockExecution.getVariable("WorkflowException")).thenReturn(workflowException);
        when(mockExecution.getVariable("DELVfModVol_source")).thenReturn("VID");

        DeleteVfModuleVolumeInfraV1 myproc = new DeleteVfModuleVolumeInfraV1();
        myproc.prepareFalloutHandler(mockExecution);

        verify(mockExecution).setVariable("DELVfModVol_Success", false);
        verify(mockExecution).setVariable("DELVfModVol_FalloutHandlerRequest", falloutHandlerRequestXml);
    }

    @Test
    public void testQueryAAIForVolumeGroup() {
        when(mockExecution.getVariable("DELVfModVol_volumeGroupId")).thenReturn("volumeGroupId1");
        when(mockExecution.getVariable("DELVfModVol_aicCloudRegion")).thenReturn("region1");
        AAIResultWrapper wrapper =
                mockVolumeGroupWrapper("region1", "volumeGroupId1", "__files/AAI/VolumeGroupWithTenant.json");
        Optional<VolumeGroup> volumeGroupOp = wrapper.asBean(VolumeGroup.class);
        deleteVfModuleVolumeInfraV1.queryAAIForVolumeGroup(mockExecution, true);
        verify(mockExecution).setVariable("DELVfModVol_volumeGroupTenantId", "Tenant123");
    }

    @Test
    public void testQueryAAIForVolumeGroupWithVfModule() {
        when(mockExecution.getVariable("DELVfModVol_volumeGroupId")).thenReturn("volumeGroupId1");
        when(mockExecution.getVariable("DELVfModVol_aicCloudRegion")).thenReturn("region1");
        AAIResultWrapper wrapper =
                mockVolumeGroupWrapper("region1", "volumeGroupId1", "__files/AAI/VolumeGroupWithVfModule.json");
        try {
            deleteVfModuleVolumeInfraV1.queryAAIForVolumeGroup(mockExecution, true);
        } catch (Exception ex) {
            System.out.println(" Test End - Handle catch-throw BpmnError()! ");
        }
        Mockito.verify(mockExecution, times(3)).setVariable(nullable(String.class), captor.capture());
        WorkflowException workflowException = (WorkflowException) captor.getValue();
        Assert.assertEquals(2500, workflowException.getErrorCode());
        Assert.assertEquals("Volume Group volumeGroupId1 currently in use - found vf-module relationship.",
                workflowException.getErrorMessage());
    }

    @Test
    public void testQueryAAIForVolumeGroupNoTenant() {
        when(mockExecution.getVariable("DELVfModVol_volumeGroupId")).thenReturn("volumeGroupId1");
        when(mockExecution.getVariable("DELVfModVol_aicCloudRegion")).thenReturn("region1");
        AAIResultWrapper wrapper = mockVolumeGroupWrapper("region1", "volumeGroupId1", "__files/AAI/VolumeGroup.json");
        try {
            deleteVfModuleVolumeInfraV1.queryAAIForVolumeGroup(mockExecution, true);
        } catch (Exception ex) {
            System.out.println(" Test End - Handle catch-throw BpmnError()! ");
        }
        Mockito.verify(mockExecution, times(3)).setVariable(nullable(String.class), captor.capture());
        WorkflowException workflowException = (WorkflowException) captor.getValue();
        Assert.assertEquals(2500, workflowException.getErrorCode());
        Assert.assertEquals("Could not find Tenant Id element in Volume Group with Volume Group Id volumeGroupId1",
                workflowException.getErrorMessage());
    }

    @Test
    public void testQueryAAIForVolumeGroupNoId() {
        when(mockExecution.getVariable("DELVfModVol_aicCloudRegion")).thenReturn("region1");
        try {
            deleteVfModuleVolumeInfraV1.queryAAIForVolumeGroup(mockExecution, true);
        } catch (Exception ex) {
            System.out.println(" Test End - Handle catch-throw BpmnError()! ");
        }
        Mockito.verify(mockExecution, times(1)).setVariable(nullable(String.class), captor.capture());
        WorkflowException workflowException = (WorkflowException) captor.getValue();
        Assert.assertEquals(2500, workflowException.getErrorCode());
        Assert.assertEquals("volume-group-id is not provided in the request", workflowException.getErrorMessage());
    }

    @Test
    public void testDeleteVolGrpId() {
        VolumeGroup volumeGroup = new VolumeGroup();
        volumeGroup.setVolumeGroupId("volumeGroupId1");
        when(mockExecution.getVariable("DELVfModVol_queryAAIVolGrpResponse")).thenReturn(volumeGroup);
        when(mockExecution.getVariable("DELVfModVol_aicCloudRegion")).thenReturn("region1");
        AAIResourceUri resourceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                .cloudRegion(CLOUD_OWNER, "region1").volumeGroup("volumeGroupId1"));
        doNothing().when(client).delete(resourceUri);
        deleteVfModuleVolumeInfraV1.deleteVolGrpId(mockExecution, true);
        verify(client).delete(resourceUri);
    }

    @Test
    public void testDeleteVolGrpIdNotFound() {
        VolumeGroup volumeGroup = new VolumeGroup();
        volumeGroup.setVolumeGroupId("volumeGroupId1");
        when(mockExecution.getVariable("DELVfModVol_queryAAIVolGrpResponse")).thenReturn(volumeGroup);
        when(mockExecution.getVariable("DELVfModVol_aicCloudRegion")).thenReturn("region1");
        AAIResourceUri resourceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                .cloudRegion(CLOUD_OWNER, "region1").volumeGroup("volumeGroupId1"));
        doThrow(new NotFoundException("Not Found")).when(client).delete(resourceUri);
        try {
            deleteVfModuleVolumeInfraV1.deleteVolGrpId(mockExecution, true);
        } catch (Exception ex) {
            System.out.println(" Test End - Handle catch-throw BpmnError()! ");
        }
        Mockito.verify(mockExecution, times(1)).setVariable(nullable(String.class), captor.capture());
        WorkflowException workflowException = (WorkflowException) captor.getValue();
        Assert.assertEquals(2500, workflowException.getErrorCode());
        Assert.assertEquals("Volume group volumeGroupId1 not found for delete in AAI Response code: 404",
                workflowException.getErrorMessage());
    }

    @Test
    public void testDeleteVolGrpIdError() {
        VolumeGroup volumeGroup = new VolumeGroup();
        volumeGroup.setVolumeGroupId("volumeGroupId1");
        when(mockExecution.getVariable("DELVfModVol_queryAAIVolGrpResponse")).thenReturn(volumeGroup);
        when(mockExecution.getVariable("DELVfModVol_aicCloudRegion")).thenReturn("region1");
        AAIResourceUri resourceUri = AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.cloudInfrastructure()
                .cloudRegion(CLOUD_OWNER, "region1").volumeGroup("volumeGroupId1"));
        doThrow(new GraphInventoryUriComputationException("Error")).when(client).delete(resourceUri);
        try {
            deleteVfModuleVolumeInfraV1.deleteVolGrpId(mockExecution, true);
        } catch (Exception ex) {
            System.out.println(" Test End - Handle catch-throw BpmnError()! ");
        }
        Mockito.verify(mockExecution, times(1)).setVariable(nullable(String.class), captor.capture());
        WorkflowException workflowException = (WorkflowException) captor.getValue();
        Assert.assertEquals(5000, workflowException.getErrorCode());
        Assert.assertEquals("Received error from A&AI ()", workflowException.getErrorMessage());
    }
}
