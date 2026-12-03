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

import java.util.List;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.ExpectedException;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.aai.domain.yang.ResultData;
import org.onap.aai.domain.yang.SearchResults;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.AAIObjectType;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class CreateVfModuleVolumeInfraV1Test extends MsoGroovyTest {

    @Rule
    public ExpectedException thrown = ExpectedException.none();

    String jsonRequest = "\n" + "{\n" + "\t\"requestDetails\": {\n" + "\t\t\"modelInfo\": {\n"
            + "\t\t\t\"modelType\": \"volumeGroup\",\n"
            + "\t\t\t\"modelId\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\"modelNameVersionId\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\"modelName\": \"vSAMP12::base::module-0\",\n" + "\t\t\t\"modelVersion\": \"1\"\n" + "\t\t},\n"
            + "\t\t\"cloudConfiguration\": {\n" + "\t\t\t\"lcpCloudRegionId\": \"mdt1\",\n"
            + "\t\t\t\"tenantId\": \"88a6ca3ee0394ade9403f075db23167e\"\n" + "\t\t},\n" + "\t\t\"requestInfo\": {\n"
            + "\t\t\t\"instanceName\": \"MSOTESTVOL101a-vSAMP12_base_vol_module-0\",\n" + "\t\t\t\"source\": \"VID\",\n"
            + "\t\t\t\"suppressRollback\": false\n" + "\t\t},\n" + "\t\t\"relatedInstanceList\": [\n" + "\t\t\t{\n"
            + "\t\t\t\t\"relatedInstance\": {\n" + "\t\t\t\t\t\"instanceId\": \"{service-instance-id}\",\n"
            + "\t\t\t\t\t\"modelInfo\": {\n" + "\t\t\t\t\t\t\"modelType\": \"service\",\n"
            + "\t\t\t\t\t\t\"modelInvariantUuid\": \"ff5256d1-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\t\t\t\"modelUuid\": \"fe6478e4-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\t\t\t\"modelName\": \"Test\",\n" + "\t\t\t\t\t\t\"modelVersion\": \"2.0\"\n" + "\t\t\t\t\t}\n"
            + "\t\t\t\t}\n" + "\t\t\t}, {\n" + "\t\t\t\t\"relatedInstance\": {\n"
            + "\t\t\t\t\t\"instanceId\": \"{vnf-instance-id}\",\n" + "\t\t\t\t\t\"modelInfo\": {\n"
            + "\t\t\t\t\t\t\"modelType\": \"vnf\",\n"
            + "\t\t\t\t\t\t\"modelId\": \"ff5256d1-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\t\t\t\"modelNameVersionId\": \"fe6478e4-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\t\t\t\"modelName\": \"vSAMP12\",\n" + "\t\t\t\t\t\t\"modelVersion\": \"1\",\n"
            + "\t\t\t\t\t\t\"modelInstanceName\": \"vSAMP12\"\n" + "\t\t\t\t\t}\n" + "\t\t\t\t}\n" + "\t\t\t}\n"
            + "\t\t],\n" + "\t\t\"requestParameters\": {\n"
            + "\t\t\t\"serviceId\": \"a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb\",\n" + "\t\t\t\"userParams\": [\n"
            + "\t\t\t\t{\"name\": \"vnfName\", \"value\": \"STMTN5MMSC20\" },\n"
            + "\t\t\t\t{\"name\": \"vnfName2\", \"value\": \"US1117MTSNJVBR0246\" },\n"
            + "\t\t\t\t{\"name\": \"vnfNmInformation\", \"value\": \"\" },\n"
            + "\t\t\t\t{\"name\": \"vnfType\", \"value\": \"pcrf-capacity\" },\n"
            + "\t\t\t\t{\"name\": \"vnfId\", \"value\": \"skask\" },\n"
            + "\t\t\t\t{\"name\": \"vnfStackId\", \"value\": \"slowburn\" },\n"
            + "\t\t\t\t{\"name\": \"vnfStatus\", \"value\": \"created\" },\n"
            + "\t\t\t\t{\"name\": \"aicCloudRegion\", \"value\": \"MDTWNJ21\" },\n"
            + "\t\t\t\t{\"name\": \"availabilityZone\", \"value\": \"slcp3-esx-az01\" },\n"
            + "\t\t\t\t{\"name\": \"oamNetworkName\", \"value\": \"VLAN-OAM-1323\" },\n"
            + "\t\t\t\t{\"name\": \"vmName\", \"value\": \"slcp34246vbc246ceb\" },\n"
            + "\t\t\t\t{\"name\": \"ipagNetworkId\", \"value\": \"970cd2b9-7f09-4a12-af47-182ea38ba1f0\" },\n"
            + "\t\t\t\t{\"name\": \"vpeNetworkId\", \"value\": \"545cc2c3-1930-4100-b534-5d82d0e12bb6\" }\n"
            + "\t\t\t]\n" + "\t\t}\n" + "\t}\n" + "}\n";

    String volumeRequestXml = "<volume-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n" + "   <request-info>\n"
            + "      <action>CREATE_VF_MODULE_VOL</action>\n" + "      <source>VID</source>\n"
            + "      <service-instance-id/>\n" + "   </request-info>\n" + "   <volume-inputs>\n"
            + "      <volume-group-id/>\n"
            + "      <volume-group-name>MSOTESTVOL101a-vSAMP12_base_vol_module-0</volume-group-name>\n"
            + "      <vnf-type>Test/vSAMP12</vnf-type>\n"
            + "      <vf-module-model-name>vSAMP12::base::module-0</vf-module-model-name>\n"
            + "      <asdc-service-model-version>2.0</asdc-service-model-version>\n"
            + "      <aic-cloud-region>mdt1</aic-cloud-region>\n"
            + "      <tenant-id>88a6ca3ee0394ade9403f075db23167e</tenant-id>\n"
            + "      <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "      <backout-on-failure>true</backout-on-failure>\n" + "      <model-customization-id/>\n"
            + "   </volume-inputs>\n" + "   <volume-params>\n" + "      <param name=\"vnf_name\">STMTN5MMSC20</param>\n"
            + "      <param name=\"vnf_name2\">US1117MTSNJVBR0246</param>\n"
            + "      <param name=\"vnf_nm_information\"/>\n" + "      <param name=\"vnf_type\">pcrf-capacity</param>\n"
            + "      <param name=\"vnf_id\">skask</param>\n" + "      <param name=\"vnf_stack_id\">slowburn</param>\n"
            + "      <param name=\"vnf_status\">created</param>\n"
            + "      <param name=\"aic_cloud_region\">MDTWNJ21</param>\n"
            + "      <param name=\"availability_zone\">slcp3-esx-az01</param>\n"
            + "      <param name=\"oam_network_name\">VLAN-OAM-1323</param>\n"
            + "      <param name=\"vm_name\">slcp34246vbc246ceb</param>\n"
            + "      <param name=\"ipag_network_id\">970cd2b9-7f09-4a12-af47-182ea38ba1f0</param>\n"
            + "      <param name=\"vpe_network_id\">545cc2c3-1930-4100-b534-5d82d0e12bb6</param>\n"
            + "   </volume-params>\n" + "</volume-request>";

    String completeMsoRequestXml = "<aetgt:MsoCompletionRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
            + "                            xmlns:ns=\"http://org.onap/so/request/types/v1\"\n"
            + "                            xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n" + "   <request-info>\n"
            + "      <request-id>1234</request-id>\n" + "      <action>CREATE</action>\n"
            + "      <source>VID</source>\n" + "   </request-info>\n"
            + "   <aetgt:status-message>Volume Group has been created successfully.</aetgt:status-message>\n"
            + "   <aetgt:mso-bpel-name>BPMN VF Module Volume action: CREATE</aetgt:mso-bpel-name>\n"
            + "</aetgt:MsoCompletionRequest>";


    @Before
    public void init() {
        mockExecution = setupMock("CreateVfModuleVolumeInfraV1");
        client = mock(AAIResourcesClient.class);
        MockitoAnnotations.initMocks(this);
    }


    @Test
    @Ignore
    public void testPreProcessRequest() {

        when(mockExecution.getVariable("prefix")).thenReturn("CVMVINFRAV1_");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(jsonRequest);
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("");
        when(mockExecution.getVariable("vnfId")).thenReturn("test-vnf-id");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("1234");
        when(mockExecution.getVariable("mso.rollback")).thenReturn("true");

        CreateVfModuleVolumeInfraV1 createVfModuleVolumeInfraV1 = new CreateVfModuleVolumeInfraV1();
        createVfModuleVolumeInfraV1.preProcessRequest(mockExecution, "true");

        // Capture the arguments to setVariable
        ArgumentCaptor<String> captor1 = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> captor2 = ArgumentCaptor.forClass(String.class);

        verify(mockExecution, times(15)).setVariable(captor1.capture(), captor2.capture());

        List<String> arg2List = captor2.getAllValues();
        String volumeRequestActual = arg2List.get(6);
        String isVidRequestActual = arg2List.get(8);

        assertEquals(volumeRequestXml, volumeRequestActual.trim());
        assertEquals("true", isVidRequestActual);
    }

    @Test
    public void testPostProcessResponse() {

        when(mockExecution.getVariable("dbReturnCode")).thenReturn("000");
        when(mockExecution.getVariable("CVMVINFRAV1_createDBResponse")).thenReturn("");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("1234");
        when(mockExecution.getVariable("CVMVINFRAV1_source")).thenReturn("VID");

        CreateVfModuleVolumeInfraV1 createVfModuleVolumeInfraV1 = new CreateVfModuleVolumeInfraV1();
        createVfModuleVolumeInfraV1.postProcessResponse(mockExecution, "true");

        verify(mockExecution).setVariable("CVMVINFRAV1_Success", true);
        ArgumentCaptor<String> completionCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockExecution).setVariable(eq("CVMVINFRAV1_CompleteMsoProcessRequest"), completionCaptor.capture());
        assertNotNull(completionCaptor.getValue());
    }

    @Test
    public void testcallRESTQueryAAIServiceInstance() {
        CreateVfModuleVolumeInfraV1 createVfModuleVolumeInfraV1 = spy(CreateVfModuleVolumeInfraV1.class);
        when(createVfModuleVolumeInfraV1.getAAIClient()).thenReturn(client);
        when(mockExecution.getVariable("CVMVINFRAV1_Request")).thenReturn(volumeRequestXml);
        AAIResourceUri uri = AAIUriFactory.createNodesUri(Types.SERVICE_INSTANCE.getFragment(""));
        when(client.exists(uri)).thenReturn(true);
        createVfModuleVolumeInfraV1.callRESTQueryAAIServiceInstance(mockExecution, true);
    }

    @Test
    public void testcallRESTQueryAAIServiceInstance_NoData() {
        CreateVfModuleVolumeInfraV1 createVfModuleVolumeInfraV1 = spy(CreateVfModuleVolumeInfraV1.class);
        when(createVfModuleVolumeInfraV1.getAAIClient()).thenReturn(client);
        when(mockExecution.getVariable("CVMVINFRAV1_Request")).thenReturn(volumeRequestXml);
        AAIResourceUri uri = AAIUriFactory.createNodesUri(Types.SERVICE_INSTANCE.getFragment(""));
        when(client.exists(uri)).thenReturn(false);
        thrown.expect(BpmnError.class);
        createVfModuleVolumeInfraV1.callRESTQueryAAIServiceInstance(mockExecution, true);
    }
}
