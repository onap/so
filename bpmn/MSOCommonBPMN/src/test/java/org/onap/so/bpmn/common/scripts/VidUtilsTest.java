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

package org.onap.so.bpmn.common.scripts;

import static org.mockito.Mockito.*;
import org.onap.so.bpmn.common.scripts.VidUtils;
import org.onap.so.bpmn.core.WorkflowException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.ProcessEngineServices;
import org.camunda.bpm.engine.RepositoryService;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.camunda.bpm.engine.impl.pvm.process.ProcessDefinitionImpl;
import org.camunda.bpm.engine.repository.ProcessDefinition;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import static org.junit.Assert.*;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnitRunner;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.Ignore;
import org.junit.runner.RunWith;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.junit.Before;
import org.junit.Test;

@RunWith(MockitoJUnitRunner.class)

public class VidUtilsTest {
    private final ObjectMapper objectMapper = new ObjectMapper();


    String vfModuleReqJson = ("\n" + "{\n" + "  \"requestDetails\": {\n" + "    \"modelInfo\": {\n"
            + "      \"modelType\": \"vfModule\",\n"
            + "      \"modelInvariantUuid\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "      \"modelNameVersionId\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "      \"modelName\": \"STMTN5MMSC21-MMSC::model-1-0\",\n" + "      \"modelVersion\": \"1\",\n"
            + "      \"modelCustomizationUuid\": \"ee6478e5-ea33-3346-ac12-ab121484a3fe\"\n" + "    },\n"
            + "    \"cloudConfiguration\": {\n" + "      \"lcpCloudRegionId\": \"MDTWNJ21\",\n"
            + "      \"tenantId\": \"fba1bd1e195a404cacb9ce17a9b2b421\"\n" + "    },\n" + "    \"requestInfo\": {\n"
            + "      \"instanceName\": \"PCRF::module-0-2\",\n" + "      \"source\": \"VID\",\n"
            + "      \"suppressRollback\": true\n" + "    },\n" + "    \"relatedInstanceList\": [\n" + "      {\n"
            + "        \"relatedInstance\": {\n"
            + "          \"instanceId\": \"17ef4658-bd1f-4ef0-9ca0-ea76e2bf122c\",\n"
            + "          \"instanceName\": \"MSOTESTVOL103a-vSAMP12_base_module-0_vol\",\n"
            + "          \"modelInfo\": {\n" + "            \"modelType\": \"volumeGroup\",\n"
            + "            \"modelInvariantUuid\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "            \"modelNameVersionId\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "            \"modelName\": \"vSAMP12..base..module-0\",\n" + "            \"modelVersion\": \"1\"\n"
            + "          }\n" + "        }\n" + "      },\n" + "      {\n" + "        \"relatedInstance\": {\n"
            + "          \"instanceId\": \"123456\",\n" + "          \"modelInfo\": {\n"
            + "            \"modelType\": \"service\",\n"
            + "            \"modelInvariantUuid\": \"ff3514e3-5a33-55df-13ab-12abad84e7ff\",\n"
            + "            \"modelNameVersionId\": \"fe6985cd-ea33-3346-ac12-ab121484a3fe\",\n"
            + "            \"modelName\": \"SERVICE_MODEL_NAME\",\n" + "            \"modelVersion\": \"1.0\"\n"
            + "          }\n" + "        }\n" + "      },\n" + "      {\n" + "        \"relatedInstance\": {\n"
            + "          \"instanceId\": \"skask\",\n" + "          \"instanceName\": \"skask-test\",\n"
            + "          \"modelInfo\": {\n" + "            \"modelType\": \"vnf\",\n"
            + "            \"modelInvariantUuid\": \"skask\",\n"
            + "            \"modelNameVersionId\": \"fe6478e4-ea33-3346-ac12-ab121484a3fe\",\n"
            + "            \"modelName\": \"vSAMP12\",\n" + "            \"modelVersion\": \"1.0\",\n"
            + "            \"modelInstanceName\": \"vSAMP12 1\"\n" + "          }\n" + "        }\n" + "      }\n"
            + "    ],\n" + "    \"requestParameters\": {\n" + "      \"userParams\": [\n" + "        {\n"
            + "          \"name\": \"vnfName\",\n" + "          \"value\": \"STMTN5MMSC20\"\n" + "        },\n"
            + "        {\n" + "          \"name\": \"tenantId\",\n" + "          \"value\": \"vpe-tenant-123\"\n"
            + "        },\n" + "        {\n" + "          \"name\": \"aicCloudRegion\",\n"
            + "          \"value\": \"MDTWNJ21\"\n" + "        },\n" + "        {\n"
            + "          \"name\": \"isAvpnService\",\n" + "          \"value\": \"true\"\n" + "        },\n"
            + "        {\n" + "          \"name\": \"asn\",\n" + "          \"value\": \"asn-1234\"\n" + "        },\n"
            + "        {\n" + "          \"name\": \"releaseForAero\",\n"
            + "          \"value\": \"release-for-aero-something\"\n" + "        },\n" + "        {\n"
            + "          \"name\": \"aicClli\",\n" + "          \"value\": \"MTJWNJA4LCP\"\n" + "        },\n"
            + "        {\n" + "          \"name\": \"svcProviderPartNumber\",\n"
            + "          \"value\": \"svc-provide-number-1234\"\n" + "        }\n" + "      ]\n" + "    }\n" + "  }\n"
            + "}\n");
    String bpmnReq1 = ("\n" + "{\n" + "\t\"requestDetails\": {\n" + "\t\t\"modelInfo\": {\n"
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
            + "\t\t\t\t\t\t\"modelId\": \"ff3514e3-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\t\t\t\"modelNameVersionId\": \"fe6985cd-ea33-3346-ac12-ab121484a3fe\",\n"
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
            + "\t\t\t]\n" + "\t\t}\n" + "\t}\n" + "}\n");

    String vidUtilResp1 = ("<volume-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n" + "   <request-info>\n"
            + "      <action>CREATE_VF_MODULE_VOL</action>\n" + "      <source>VID</source>\n"
            + "      <service-instance-id>test-service-instance-id-123</service-instance-id>\n" + "   </request-info>\n"
            + "   <volume-inputs>\n" + "      <volume-group-id/>\n"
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
            + "   </volume-params>\n" + "</volume-request>\n");

    String bpmnReq2 = ("\n" + "{\n" + "\t\"requestDetails\": {\n" + "\t\t\"modelInfo\": {\n"
            + "\t\t\t\"modelType\": \"volumeGroup\",\n"
            + "\t\t\t\"modelId\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\"modelUuid\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\"modelName\": \"vSAMP12::base::module-0\",\n" + "\t\t\t\"modelVersion\": \"1\"\n" + "\t\t},\n"
            + "\t\t\"cloudConfiguration\": {\n" + "\t\t\t\"lcpCloudRegionId\": \"mdt1\",\n"
            + "\t\t\t\"tenantId\": \"88a6ca3ee0394ade9403f075db23167e\"\n" + "\t\t},\n" + "\t\t\"requestInfo\": {\n"
            + "\t\t\t\"instanceName\": \"MSOTESTVOL101a-vSAMP12_base_vol_module-0\",\n" + "\t\t\t\"source\": \"VID\",\n"
            + "\t\t\t\"suppressRollback\": false\n" + "\t\t},\n" + "\t\t\"relatedInstanceList\": [\n" + "\t\t\t{\n"
            + "\t\t\t\t\"relatedInstance\": {\n" + "\t\t\t\t\t\"instanceId\": \"{service-instance-id}\",\n"
            + "\t\t\t\t\t\"modelInfo\": {\n" + "\t\t\t\t\t\t\"modelType\": \"service\",\n"
            + "\t\t\t\t\t\t\"modelId\": \"ff3514e3-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\t\t\t\"modelUuid\": \"fe6985cd-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\t\t\t\"modelName\": \"Test\",\n" + "\t\t\t\t\t\t\"modelVersion\": \"2.0\"\n" + "\t\t\t\t\t}\n"
            + "\t\t\t\t}\n" + "\t\t\t}, {\n" + "\t\t\t\t\"relatedInstance\": {\n"
            + "\t\t\t\t\t\"instanceId\": \"{vnf-instance-id}\",\n" + "\t\t\t\t\t\"modelInfo\": {\n"
            + "\t\t\t\t\t\t\"modelType\": \"vnf\",\n"
            + "\t\t\t\t\t\t\"modelId\": \"ff5256d1-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\t\t\t\"modelUuid\": \"fe6478e4-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\t\t\t\"modelName\": \"vSAMP12\",\n" + "\t\t\t\t\t\t\"modelVersion\": \"1\",\n"
            + "\t\t\t\t\t\t\"modelInstanceName\": \"vSAMP12\"\n" + "\t\t\t\t\t}\n" + "\t\t\t\t}\n" + "\t\t\t}\n"
            + "\t\t]\n" + "\t}\n" + "}\n");

    String bpmnReqJsonVolumeSuppressRollbackTrue = ("\n" + "{\n" + "\t\"requestDetails\": {\n"
            + "\t\t\"modelInfo\": {\n" + "\t\t\t\"modelType\": \"volumeGroup\",\n"
            + "\t\t\t\"modelId\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\"modelUuid\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\"modelName\": \"vSAMP12::base::module-0\",\n" + "\t\t\t\"modelVersion\": \"1\"\n" + "\t\t},\n"
            + "\t\t\"cloudConfiguration\": {\n" + "\t\t\t\"lcpCloudRegionId\": \"mdt1\",\n"
            + "\t\t\t\"tenantId\": \"88a6ca3ee0394ade9403f075db23167e\"\n" + "\t\t},\n" + "\t\t\"requestInfo\": {\n"
            + "\t\t\t\"instanceName\": \"MSOTESTVOL101a-vSAMP12_base_vol_module-0\",\n" + "\t\t\t\"source\": \"VID\",\n"
            + "\t\t\t\"suppressRollback\": true\n" + "\t\t},\n" + "\t\t\"relatedInstanceList\": [\n" + "\t\t\t{\n"
            + "\t\t\t\t\"relatedInstance\": {\n" + "\t\t\t\t\t\"instanceId\": \"{service-instance-id}\",\n"
            + "\t\t\t\t\t\"modelInfo\": {\n" + "\t\t\t\t\t\t\"modelType\": \"service\",\n"
            + "\t\t\t\t\t\t\"modelId\": \"ff3514e3-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\t\t\t\"modelUuid\": \"fe6985cd-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\t\t\t\"modelName\": \"Test\",\n" + "\t\t\t\t\t\t\"modelVersion\": \"2.0\"\n" + "\t\t\t\t\t}\n"
            + "\t\t\t\t}\n" + "\t\t\t}, {\n" + "\t\t\t\t\"relatedInstance\": {\n"
            + "\t\t\t\t\t\"instanceId\": \"{vnf-instance-id}\",\n" + "\t\t\t\t\t\"modelInfo\": {\n"
            + "\t\t\t\t\t\t\"modelType\": \"vnf\",\n"
            + "\t\t\t\t\t\t\"modelId\": \"ff5256d1-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\t\t\t\"modelUuid\": \"fe6478e4-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\t\t\t\"modelName\": \"vSAMP12\",\n" + "\t\t\t\t\t\t\"modelVersion\": \"1\",\n"
            + "\t\t\t\t\t\t\"modelInstanceName\": \"vSAMP12\"\n" + "\t\t\t\t\t}\n" + "\t\t\t\t}\n" + "\t\t\t}\n"
            + "\t\t]\n" + "\t}\n" + "}\n");

    String bpmnReqJsonVolumeSuppressRollbackFalse = ("\n" + "{\n" + "\t\"requestDetails\": {\n"
            + "\t\t\"modelInfo\": {\n" + "\t\t\t\"modelType\": \"volumeGroup\",\n"
            + "\t\t\t\"modelId\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\"modelUuid\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\"modelName\": \"vSAMP12::base::module-0\",\n" + "\t\t\t\"modelVersion\": \"1\"\n" + "\t\t},\n"
            + "\t\t\"cloudConfiguration\": {\n" + "\t\t\t\"lcpCloudRegionId\": \"mdt1\",\n"
            + "\t\t\t\"tenantId\": \"88a6ca3ee0394ade9403f075db23167e\"\n" + "\t\t},\n" + "\t\t\"requestInfo\": {\n"
            + "\t\t\t\"instanceName\": \"MSOTESTVOL101a-vSAMP12_base_vol_module-0\",\n" + "\t\t\t\"source\": \"VID\",\n"
            + "\t\t\t\"suppressRollback\": false\n" + "\t\t},\n" + "\t\t\"relatedInstanceList\": [\n" + "\t\t\t{\n"
            + "\t\t\t\t\"relatedInstance\": {\n" + "\t\t\t\t\t\"instanceId\": \"{service-instance-id}\",\n"
            + "\t\t\t\t\t\"modelInfo\": {\n" + "\t\t\t\t\t\t\"modelType\": \"service\",\n"
            + "\t\t\t\t\t\t\"modelId\": \"ff3514e3-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\t\t\t\"modelUuid\": \"fe6985cd-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\t\t\t\"modelName\": \"Test\",\n" + "\t\t\t\t\t\t\"modelVersion\": \"2.0\"\n" + "\t\t\t\t\t}\n"
            + "\t\t\t\t}\n" + "\t\t\t}, {\n" + "\t\t\t\t\"relatedInstance\": {\n"
            + "\t\t\t\t\t\"instanceId\": \"{vnf-instance-id}\",\n" + "\t\t\t\t\t\"modelInfo\": {\n"
            + "\t\t\t\t\t\t\"modelType\": \"vnf\",\n"
            + "\t\t\t\t\t\t\"modelId\": \"ff5256d1-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\t\t\t\"modelUuid\": \"fe6478e4-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\t\t\t\"modelName\": \"vSAMP12\",\n" + "\t\t\t\t\t\t\"modelVersion\": \"1\",\n"
            + "\t\t\t\t\t\t\"modelInstanceName\": \"vSAMP12\"\n" + "\t\t\t\t\t}\n" + "\t\t\t\t}\n" + "\t\t\t}\n"
            + "\t\t]\n" + "\t}\n" + "}\n");

    String bpmnReqJsonVolumeSuppressRollbackNone = ("\n" + "{\n" + "\t\"requestDetails\": {\n"
            + "\t\t\"modelInfo\": {\n" + "\t\t\t\"modelType\": \"volumeGroup\",\n"
            + "\t\t\t\"modelId\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\"modelUuid\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\"modelName\": \"vSAMP12::base::module-0\",\n" + "\t\t\t\"modelVersion\": \"1\"\n" + "\t\t},\n"
            + "\t\t\"cloudConfiguration\": {\n" + "\t\t\t\"lcpCloudRegionId\": \"mdt1\",\n"
            + "\t\t\t\"tenantId\": \"88a6ca3ee0394ade9403f075db23167e\"\n" + "\t\t},\n" + "\t\t\"requestInfo\": {\n"
            + "\t\t\t\"instanceName\": \"MSOTESTVOL101a-vSAMP12_base_vol_module-0\",\n" + "\t\t\t\"source\": \"VID\"\n"
            + "\t\t},\n" + "\t\t\"relatedInstanceList\": [\n" + "\t\t\t{\n" + "\t\t\t\t\"relatedInstance\": {\n"
            + "\t\t\t\t\t\"instanceId\": \"{service-instance-id}\",\n" + "\t\t\t\t\t\"modelInfo\": {\n"
            + "\t\t\t\t\t\t\"modelType\": \"service\",\n"
            + "\t\t\t\t\t\t\"modelId\": \"ff3514e3-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\t\t\t\"modelUuid\": \"fe6985cd-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\t\t\t\"modelName\": \"Test\",\n" + "\t\t\t\t\t\t\"modelVersion\": \"2.0\"\n" + "\t\t\t\t\t}\n"
            + "\t\t\t\t}\n" + "\t\t\t}, {\n" + "\t\t\t\t\"relatedInstance\": {\n"
            + "\t\t\t\t\t\"instanceId\": \"{vnf-instance-id}\",\n" + "\t\t\t\t\t\"modelInfo\": {\n"
            + "\t\t\t\t\t\t\"modelType\": \"vnf\",\n"
            + "\t\t\t\t\t\t\"modelId\": \"ff5256d1-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\t\t\t\t\t\t\"modelUuid\": \"fe6478e4-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\t\t\t\t\t\t\"modelName\": \"vSAMP12\",\n" + "\t\t\t\t\t\t\"modelVersion\": \"1\",\n"
            + "\t\t\t\t\t\t\"modelInstanceName\": \"vSAMP12\"\n" + "\t\t\t\t\t}\n" + "\t\t\t\t}\n" + "\t\t\t}\n"
            + "\t\t]\n" + "\t}\n" + "}\n");

    String bpmnReqJsonVfModuleSuppressRollbackTrue = ("\n" + "{\n" + "\"requestDetails\": {\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"vfModule\",\n" + "\"modelInvariantUuid\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\"modelUuid\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\"modelName\": \"STMTN5MMSC21-MMSC::model-1-0\",\n" + "\"modelVersion\": \"1\"\n" + "},\n"
            + "\"cloudConfiguration\": {\n" + "\"lcpCloudRegionId\": \"MDTWNJ21\",\n"
            + "\"tenantId\": \"fba1bd1e195a404cacb9ce17a9b2b421\"\n" + "},\n" + "\"requestInfo\": {\n"
            + "\"instanceName\": \"PCRF::module-0-2\",\n" + "\"source\": \"VID\",\n" + "\"suppressRollback\": true\n"
            + "},\n" + "\"relatedInstanceList\": [\n" + "{\n" + "\"relatedInstance\": {\n"
            + "\"instanceId\": \"17ef4658-bd1f-4ef0-9ca0-ea76e2bf122c\",\n"
            + "\"instanceName\": \"MSOTESTVOL103a-vSAMP12_base_module-0_vol\",\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"volumeGroup\",\n"
            + "\"modelInvariantUuid\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\"modelUuid\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\"modelName\": \"vSAMP12..base..module-0\",\n" + "\"modelVersion\": \"1\"\n" + "}\n" + "}\n" + "},\n"
            + "{\n" + "\"relatedInstance\": {\n" + "\"instanceId\": \"123456\",\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"service\",\n" + "\"modelInvariantUuid\": \"ff3514e3-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\"modelUuid\": \"fe6985cd-ea33-3346-ac12-ab121484a3fe\",\n" + "\"modelName\": \"SERVICE_MODEL_NAME\",\n"
            + "\"modelVersion\": \"1.0\"\n" + "}\n" + "}\n" + "},\n" + "{\n" + "\"relatedInstance\": {\n"
            + "\"instanceId\": \"skask\",\n" + "\"instanceName\": \"skask-test\",\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"vnf\",\n" + "\"modelInvariantUuid\": \"skask\",\n"
            + "\"modelUuid\": \"fe6478e4-ea33-3346-ac12-ab121484a3fe\",\n" + "\"modelName\": \"vSAMP12\",\n"
            + "\"modelVersion\": \"1.0\",\n" + "\"modelInstanceName\": \"vSAMP12 1\"\n" + "}\n" + "}\n" + "}\n" + "],\n"
            + "\"requestParameters\": {\n" + "\"userParams\": {}\n" + "}\n" + "}\n" + "}\n");

    String bpmnReqJsonVfModuleSuppressRollbackFalse = ("\n" + "{\n" + "\"requestDetails\": {\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"vfModule\",\n" + "\"modelInvariantUuid\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\"modelUuid\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\"modelName\": \"STMTN5MMSC21-MMSC::model-1-0\",\n" + "\"modelVersion\": \"1\"\n" + "},\n"
            + "\"cloudConfiguration\": {\n" + "\"lcpCloudRegionId\": \"MDTWNJ21\",\n"
            + "\"tenantId\": \"fba1bd1e195a404cacb9ce17a9b2b421\"\n" + "},\n" + "\"requestInfo\": {\n"
            + "\"instanceName\": \"PCRF::module-0-2\",\n" + "\"source\": \"VID\",\n" + "\"suppressRollback\": false\n"
            + "},\n" + "\"relatedInstanceList\": [\n" + "{\n" + "\"relatedInstance\": {\n"
            + "\"instanceId\": \"17ef4658-bd1f-4ef0-9ca0-ea76e2bf122c\",\n"
            + "\"instanceName\": \"MSOTESTVOL103a-vSAMP12_base_module-0_vol\",\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"volumeGroup\",\n"
            + "\"modelInvariantUuid\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\"modelUuid\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\"modelName\": \"vSAMP12..base..module-0\",\n" + "\"modelVersion\": \"1\"\n" + "}\n" + "}\n" + "},\n"
            + "{\n" + "\"relatedInstance\": {\n" + "\"instanceId\": \"123456\",\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"service\",\n" + "\"modelInvariantUuid\": \"ff3514e3-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\"modelUuid\": \"fe6985cd-ea33-3346-ac12-ab121484a3fe\",\n" + "\"modelName\": \"SERVICE_MODEL_NAME\",\n"
            + "\"modelVersion\": \"1.0\"\n" + "}\n" + "}\n" + "},\n" + "{\n" + "\"relatedInstance\": {\n"
            + "\"instanceId\": \"skask\",\n" + "\"instanceName\": \"skask-test\",\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"vnf\",\n" + "\"modelInvariantUuid\": \"skask\",\n"
            + "\"modelUuid\": \"fe6478e4-ea33-3346-ac12-ab121484a3fe\",\n" + "\"modelName\": \"vSAMP12\",\n"
            + "\"modelVersion\": \"1.0\",\n" + "\"modelInstanceName\": \"vSAMP12 1\"\n" + "}\n" + "}\n" + "}\n" + "],\n"
            + "\"requestParameters\": {\n" + "\"userParams\": {}\n" + "}\n" + "}\n" + "}\n");

    String bpmnReqJsonVfModuleSuppressRollbackNone = ("\n" + "{\n" + "\"requestDetails\": {\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"vfModule\",\n" + "\"modelInvariantUuid\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\"modelUuid\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\"modelName\": \"STMTN5MMSC21-MMSC::model-1-0\",\n" + "\"modelVersion\": \"1\"\n" + "},\n"
            + "\"cloudConfiguration\": {\n" + "\"lcpCloudRegionId\": \"MDTWNJ21\",\n"
            + "\"tenantId\": \"fba1bd1e195a404cacb9ce17a9b2b421\"\n" + "},\n" + "\"requestInfo\": {\n"
            + "\"instanceName\": \"PCRF::module-0-2\",\n" + "\"source\": \"VID\"\n" + "},\n"
            + "\"relatedInstanceList\": [\n" + "{\n" + "\"relatedInstance\": {\n"
            + "\"instanceId\": \"17ef4658-bd1f-4ef0-9ca0-ea76e2bf122c\",\n"
            + "\"instanceName\": \"MSOTESTVOL103a-vSAMP12_base_module-0_vol\",\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"volumeGroup\",\n"
            + "\"modelInvariantUuid\": \"ff5256d2-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\"modelUuid\": \"fe6478e5-ea33-3346-ac12-ab121484a3fe\",\n"
            + "\"modelName\": \"vSAMP12..base..module-0\",\n" + "\"modelVersion\": \"1\"\n" + "}\n" + "}\n" + "},\n"
            + "{\n" + "\"relatedInstance\": {\n" + "\"instanceId\": \"123456\",\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"service\",\n" + "\"modelInvariantUuid\": \"ff3514e3-5a33-55df-13ab-12abad84e7ff\",\n"
            + "\"modelUuid\": \"fe6985cd-ea33-3346-ac12-ab121484a3fe\",\n" + "\"modelName\": \"SERVICE_MODEL_NAME\",\n"
            + "\"modelVersion\": \"1.0\"\n" + "}\n" + "}\n" + "},\n" + "{\n" + "\"relatedInstance\": {\n"
            + "\"instanceId\": \"skask\",\n" + "\"instanceName\": \"skask-test\",\n" + "\"modelInfo\": {\n"
            + "\"modelType\": \"vnf\",\n" + "\"modelInvariantUuid\": \"skask\",\n"
            + "\"modelUuid\": \"fe6478e4-ea33-3346-ac12-ab121484a3fe\",\n" + "\"modelName\": \"vSAMP12\",\n"
            + "\"modelVersion\": \"1.0\",\n" + "\"modelInstanceName\": \"vSAMP12 1\"\n" + "}\n" + "}\n" + "}\n" + "],\n"
            + "\"requestParameters\": {\n" + "\"userParams\": {}\n" + "}\n" + "}\n" + "}\n");
    String vidUtilResp2 = ("<volume-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n" + "   <request-info>\n"
            + "      <action>CREATE_VF_MODULE_VOL</action>\n" + "      <source>VID</source>\n"
            + "      <service-instance-id>test-service-instance-id-123</service-instance-id>\n" + "   </request-info>\n"
            + "   <volume-inputs>\n" + "      <volume-group-id/>\n"
            + "      <volume-group-name>MSOTESTVOL101a-vSAMP12_base_vol_module-0</volume-group-name>\n"
            + "      <vnf-type>Test/vSAMP12</vnf-type>\n"
            + "      <vf-module-model-name>vSAMP12::base::module-0</vf-module-model-name>\n"
            + "      <asdc-service-model-version>2.0</asdc-service-model-version>\n"
            + "      <aic-cloud-region>mdt1</aic-cloud-region>\n"
            + "      <tenant-id>88a6ca3ee0394ade9403f075db23167e</tenant-id>\n" + "      <service-id/>\n"
            + "      <backout-on-failure>true</backout-on-failure>\n" + "      <model-customization-id/>\n"
            + "   </volume-inputs>\n" + "   <volume-params/>\n" + "</volume-request>\n");

    String vidUtilVolumeRespBackoutOnFailureFalse = ("<volume-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <request-info>\n" + "      <action>CREATE_VF_MODULE_VOL</action>\n" + "      <source>VID</source>\n"
            + "      <service-instance-id>test-service-instance-id-123</service-instance-id>\n" + "   </request-info>\n"
            + "   <volume-inputs>\n" + "      <volume-group-id/>\n"
            + "      <volume-group-name>MSOTESTVOL101a-vSAMP12_base_vol_module-0</volume-group-name>\n"
            + "      <vnf-type>Test/vSAMP12</vnf-type>\n"
            + "      <vf-module-model-name>vSAMP12::base::module-0</vf-module-model-name>\n"
            + "      <asdc-service-model-version>2.0</asdc-service-model-version>\n"
            + "      <aic-cloud-region>mdt1</aic-cloud-region>\n"
            + "      <tenant-id>88a6ca3ee0394ade9403f075db23167e</tenant-id>\n" + "      <service-id/>\n"
            + "      <backout-on-failure>false</backout-on-failure>\n" + "      <model-customization-id/>\n"
            + "   </volume-inputs>\n" + "   <volume-params/>\n" + "</volume-request>\n");

    String vidUtilVolumeRespBackoutOnFailureTrue = ("<volume-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <request-info>\n" + "      <action>CREATE_VF_MODULE_VOL</action>\n" + "      <source>VID</source>\n"
            + "      <service-instance-id>test-service-instance-id-123</service-instance-id>\n" + "   </request-info>\n"
            + "   <volume-inputs>\n" + "      <volume-group-id/>\n"
            + "      <volume-group-name>MSOTESTVOL101a-vSAMP12_base_vol_module-0</volume-group-name>\n"
            + "      <vnf-type>Test/vSAMP12</vnf-type>\n"
            + "      <vf-module-model-name>vSAMP12::base::module-0</vf-module-model-name>\n"
            + "      <asdc-service-model-version>2.0</asdc-service-model-version>\n"
            + "      <aic-cloud-region>mdt1</aic-cloud-region>\n"
            + "      <tenant-id>88a6ca3ee0394ade9403f075db23167e</tenant-id>\n" + "      <service-id/>\n"
            + "      <backout-on-failure>true</backout-on-failure>\n" + "      <model-customization-id/>\n"
            + "   </volume-inputs>\n" + "   <volume-params/>\n" + "</volume-request>\n");

    String vidUtilVolumeRespBackoutOnFailureEmpty = ("<volume-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <request-info>\n" + "      <action>CREATE_VF_MODULE_VOL</action>\n" + "      <source>VID</source>\n"
            + "      <service-instance-id>test-service-instance-id-123</service-instance-id>\n" + "   </request-info>\n"
            + "   <volume-inputs>\n" + "      <volume-group-id/>\n"
            + "      <volume-group-name>MSOTESTVOL101a-vSAMP12_base_vol_module-0</volume-group-name>\n"
            + "      <vnf-type>Test/vSAMP12</vnf-type>\n"
            + "      <vf-module-model-name>vSAMP12::base::module-0</vf-module-model-name>\n"
            + "      <asdc-service-model-version>2.0</asdc-service-model-version>\n"
            + "      <aic-cloud-region>mdt1</aic-cloud-region>\n"
            + "      <tenant-id>88a6ca3ee0394ade9403f075db23167e</tenant-id>\n" + "      <service-id/>\n"
            + "      <backout-on-failure/>\n" + "      <model-customization-id/>\n" + "   </volume-inputs>\n"
            + "   <volume-params/>\n" + "</volume-request>\n");

    String vidUtilVfModuleRespBackoutOnFailureFalse = ("<vnf-request>\n" + "   <request-info>\n"
            + "      <request-id>test-request-id-123</request-id>\n" + "      <action>CREATE_VF_MODULE</action>\n"
            + "      <source>VID</source>\n"
            + "      <service-instance-id>test-service-instance-id-123</service-instance-id>\n" + "   </request-info>\n"
            + "   <vnf-inputs><!-- not in use in 1610 -->\n" + "      <vnf-name>skask-test</vnf-name>\n"
            + "      <vnf-type>test-vnf-type-123</vnf-type>\n" + "      <vnf-id>test-vnf-id-123</vnf-id>\n"
            + "      <volume-group-id>test-volume-group-id-123</volume-group-id>\n"
            + "      <vf-module-id>test-vf-module-id-123</vf-module-id>\n"
            + "      <vf-module-name>PCRF::module-0-2</vf-module-name>\n"
            + "      <vf-module-model-name>STMTN5MMSC21-MMSC::model-1-0</vf-module-model-name>\n"
            + "      <model-customization-id/>\n" + "      <is-base-vf-module>false</is-base-vf-module>\n"
            + "      <asdc-service-model-version>1.0</asdc-service-model-version>\n"
            + "      <aic-cloud-region>MDTWNJ21</aic-cloud-region>\n"
            + "      <tenant-id>fba1bd1e195a404cacb9ce17a9b2b421</tenant-id>\n" + "      <service-id/>\n"
            + "      <backout-on-failure>false</backout-on-failure>\n"
            + "      <persona-model-id>ff5256d2-5a33-55df-13ab-12abad84e7ff</persona-model-id>\n"
            + "      <persona-model-version>fe6478e5-ea33-3346-ac12-ab121484a3fe</persona-model-version>\n"
            + "   </vnf-inputs>\n" + "   <vnf-params/>\n" + "</vnf-request>\n");

    String vidUtilVfModuleRespBackoutOnFailureTrue = ("<vnf-request>\n" + "   <request-info>\n"
            + "      <request-id>test-request-id-123</request-id>\n" + "      <action>CREATE_VF_MODULE</action>\n"
            + "      <source>VID</source>\n"
            + "      <service-instance-id>test-service-instance-id-123</service-instance-id>\n" + "   </request-info>\n"
            + "   <vnf-inputs><!-- not in use in 1610 -->\n" + "      <vnf-name>skask-test</vnf-name>\n"
            + "      <vnf-type>test-vnf-type-123</vnf-type>\n" + "      <vnf-id>test-vnf-id-123</vnf-id>\n"
            + "      <volume-group-id>test-volume-group-id-123</volume-group-id>\n"
            + "      <vf-module-id>test-vf-module-id-123</vf-module-id>\n"
            + "      <vf-module-name>PCRF::module-0-2</vf-module-name>\n"
            + "      <vf-module-model-name>STMTN5MMSC21-MMSC::model-1-0</vf-module-model-name>\n"
            + "      <model-customization-id/>\n" + "      <is-base-vf-module>false</is-base-vf-module>\n"
            + "      <asdc-service-model-version>1.0</asdc-service-model-version>\n"
            + "      <aic-cloud-region>MDTWNJ21</aic-cloud-region>\n"
            + "      <tenant-id>fba1bd1e195a404cacb9ce17a9b2b421</tenant-id>\n" + "      <service-id/>\n"
            + "      <backout-on-failure>true</backout-on-failure>\n"
            + "      <persona-model-id>ff5256d2-5a33-55df-13ab-12abad84e7ff</persona-model-id>\n"
            + "      <persona-model-version>fe6478e5-ea33-3346-ac12-ab121484a3fe</persona-model-version>\n"
            + "   </vnf-inputs>\n" + "   <vnf-params/>\n" + "</vnf-request>\n");

    String vidUtilVfModuleRespBackoutOnFailureEmpty = ("<vnf-request>\n" + "   <request-info>\n"
            + "      <request-id>test-request-id-123</request-id>\n" + "      <action>CREATE_VF_MODULE</action>\n"
            + "      <source>VID</source>\n"
            + "      <service-instance-id>test-service-instance-id-123</service-instance-id>\n" + "   </request-info>\n"
            + "   <vnf-inputs><!-- not in use in 1610 -->\n" + "      <vnf-name>skask-test</vnf-name>\n"
            + "      <vnf-type>test-vnf-type-123</vnf-type>\n" + "      <vnf-id>test-vnf-id-123</vnf-id>\n"
            + "      <volume-group-id>test-volume-group-id-123</volume-group-id>\n"
            + "      <vf-module-id>test-vf-module-id-123</vf-module-id>\n"
            + "      <vf-module-name>PCRF::module-0-2</vf-module-name>\n"
            + "      <vf-module-model-name>STMTN5MMSC21-MMSC::model-1-0</vf-module-model-name>\n"
            + "      <model-customization-id/>\n" + "      <is-base-vf-module>false</is-base-vf-module>\n"
            + "      <asdc-service-model-version>1.0</asdc-service-model-version>\n"
            + "      <aic-cloud-region>MDTWNJ21</aic-cloud-region>\n"
            + "      <tenant-id>fba1bd1e195a404cacb9ce17a9b2b421</tenant-id>\n" + "      <service-id/>\n"
            + "      <backout-on-failure/>\n"
            + "      <persona-model-id>ff5256d2-5a33-55df-13ab-12abad84e7ff</persona-model-id>\n"
            + "      <persona-model-version>fe6478e5-ea33-3346-ac12-ab121484a3fe</persona-model-version>\n"
            + "   </vnf-inputs>\n" + "   <vnf-params/>\n" + "</vnf-request>\n");

    @Before
    public void init() {
        MockitoAnnotations.initMocks(this);

    }

    @Test
    public void test() throws Exception {

        Map<?, ?> reqMap = objectMapper.readValue(bpmnReq1, Map.class);

        VidUtils vidUtils = new VidUtils(null);
        var xmlReq = vidUtils.createXmlVolumeRequest(reqMap, "CREATE_VF_MODULE_VOL", "test-service-instance-id-123");
        assertEquals(vidUtilResp1, xmlReq);
    }

    // @Test
    public void testVfModule() throws Exception {

        Map<?, ?> reqMap = objectMapper.readValue(vfModuleReqJson, Map.class);

        VidUtils vidUtils = new VidUtils(null);
        var xmlReq =
                vidUtils.createXmlVfModuleRequest(null, reqMap, "CREATE_VF_MODULE", "test-service-instance-id-123");
        assertTrue(true);
    }

    @Test
    public void testNoRequestParams() throws Exception {

        Map<?, ?> reqMap = objectMapper.readValue(bpmnReq2, Map.class);

        VidUtils vidUtils = new VidUtils(null);
        var xmlReq = vidUtils.createXmlVolumeRequest(reqMap, "CREATE_VF_MODULE_VOL", "test-service-instance-id-123");

        assertEquals(vidUtilResp2, xmlReq);
    }

    @Test
    public void testVfModuleVolumeRollbackTrue() throws Exception {

        Map<?, ?> reqMap = objectMapper.readValue(bpmnReqJsonVolumeSuppressRollbackTrue, Map.class);

        VidUtils vidUtils = new VidUtils(null);
        var xmlReq = vidUtils.createXmlVolumeRequest(reqMap, "CREATE_VF_MODULE_VOL", "test-service-instance-id-123");

        assertEquals(vidUtilVolumeRespBackoutOnFailureFalse, xmlReq);
    }

    @Test
    public void testVfModuleVolumeRollbackFalse() throws Exception {

        Map<?, ?> reqMap = objectMapper.readValue(bpmnReqJsonVolumeSuppressRollbackFalse, Map.class);

        VidUtils vidUtils = new VidUtils(null);
        var xmlReq = vidUtils.createXmlVolumeRequest(reqMap, "CREATE_VF_MODULE_VOL", "test-service-instance-id-123");

        assertEquals(vidUtilVolumeRespBackoutOnFailureTrue, xmlReq);
    }

    @Test
    public void testVfModuleVolumeRollbackNone() throws Exception {

        Map<?, ?> reqMap = objectMapper.readValue(bpmnReqJsonVolumeSuppressRollbackNone, Map.class);

        VidUtils vidUtils = new VidUtils(null);
        var xmlReq = vidUtils.createXmlVolumeRequest(reqMap, "CREATE_VF_MODULE_VOL", "test-service-instance-id-123");

        assertEquals(vidUtilVolumeRespBackoutOnFailureEmpty, xmlReq);
    }

    @Test
    public void testVfModuleRollbackTrue() throws Exception {

        Map<?, ?> reqMap = objectMapper.readValue(bpmnReqJsonVfModuleSuppressRollbackTrue, Map.class);

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        when(mockExecution.getVariable("vnfType")).thenReturn("test-vnf-type-123");
        when(mockExecution.getVariable("vnfId")).thenReturn("test-vnf-id-123");
        when(mockExecution.getVariable("vfModuleId")).thenReturn("test-vf-module-id-123");
        when(mockExecution.getVariable("volumeGroupId")).thenReturn("test-volume-group-id-123");
        when(mockExecution.getVariable("isBaseVfModule")).thenReturn("false");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("test-request-id-123");

        VidUtils vidUtils = new VidUtils(null);
        var xmlReq = vidUtils.createXmlVfModuleRequest(mockExecution, reqMap, "CREATE_VF_MODULE",
                "test-service-instance-id-123");

        assertEquals(vidUtilVfModuleRespBackoutOnFailureFalse, xmlReq);
    }

    @Test
    public void testVfModuleRollbackFalse() throws Exception {

        Map<?, ?> reqMap = objectMapper.readValue(bpmnReqJsonVfModuleSuppressRollbackFalse, Map.class);

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        when(mockExecution.getVariable("vnfType")).thenReturn("test-vnf-type-123");
        when(mockExecution.getVariable("vnfId")).thenReturn("test-vnf-id-123");
        when(mockExecution.getVariable("vfModuleId")).thenReturn("test-vf-module-id-123");
        when(mockExecution.getVariable("volumeGroupId")).thenReturn("test-volume-group-id-123");
        when(mockExecution.getVariable("isBaseVfModule")).thenReturn("false");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("test-request-id-123");

        VidUtils vidUtils = new VidUtils(null);
        var xmlReq = vidUtils.createXmlVfModuleRequest(mockExecution, reqMap, "CREATE_VF_MODULE",
                "test-service-instance-id-123");

        assertEquals(vidUtilVfModuleRespBackoutOnFailureTrue, xmlReq);
    }

    @Test
    public void testVfModuleRollbackNone() throws Exception {

        Map<?, ?> reqMap = objectMapper.readValue(bpmnReqJsonVfModuleSuppressRollbackNone, Map.class);

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        when(mockExecution.getVariable("vnfType")).thenReturn("test-vnf-type-123");
        when(mockExecution.getVariable("vnfId")).thenReturn("test-vnf-id-123");
        when(mockExecution.getVariable("vfModuleId")).thenReturn("test-vf-module-id-123");
        when(mockExecution.getVariable("volumeGroupId")).thenReturn("test-volume-group-id-123");
        when(mockExecution.getVariable("isBaseVfModule")).thenReturn("false");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("test-request-id-123");

        VidUtils vidUtils = new VidUtils(null);
        var xmlReq = vidUtils.createXmlVfModuleRequest(mockExecution, reqMap, "CREATE_VF_MODULE",
                "test-service-instance-id-123");

        assertEquals(vidUtilVfModuleRespBackoutOnFailureEmpty, xmlReq);
    }
}
