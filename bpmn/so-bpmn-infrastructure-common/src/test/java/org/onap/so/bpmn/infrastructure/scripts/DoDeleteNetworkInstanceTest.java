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

import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.onap.so.bpmn.mock.StubResponseAAI.MockGetNetworkCloudRegion;
import static org.onap.so.bpmn.mock.StubResponseAAI.MockGetNetworkCloudRegion_404;
import static org.onap.so.bpmn.mock.StubResponseNetworkAdapter.MockNetworkAdapter;
import org.apache.commons.lang3.*;
import org.camunda.bpm.engine.ProcessEngineServices;
import org.camunda.bpm.engine.RepositoryService;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.camunda.bpm.engine.repository.ProcessDefinition;
import org.junit.After;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.mockito.MockitoAnnotations;
import org.onap.aai.domain.yang.L3Network;
import org.onap.aai.domain.yang.Relationship;
import org.onap.aai.domain.yang.RelationshipList;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.onap.aaiclient.client.aai.AAIObjectType;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIUriFactory;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder;
import org.onap.aaiclient.client.generated.fluentbuilders.AAIFluentTypeBuilder.Types;
import org.onap.aaiclient.client.graphinventory.entities.uri.Depth;
import org.onap.so.constants.Defaults;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.junit.WireMockRule;
import org.springframework.mock.env.MockEnvironment;

public class DoDeleteNetworkInstanceTest extends MsoGroovyTest {

    @Rule
    public WireMockRule wireMockRule = new WireMockRule(8090);

    MsoUtils utils = new MsoUtils();
    String Prefix = "DELNWKI_";

    String incomingJsonRequest = ("{ \"requestDetails\": {\n" + "\t      \"modelInfo\": {\n"
            + "\t\t\t\"modelType\": \"network\",\n"
            + "  \t\t\t\"modelCustomizationId\": \"f21df226-8093-48c3-be7e-0408fcda0422\",\n"
            + "  \t\t\t\"modelName\": \"CONTRAIL_EXTERNAL\",\n" + "  \t\t\t\"modelVersion\": \"1.0\"\n" + "\t\t  },\n"
            + "\t\t  \"cloudConfiguration\": {\n" + "  \t\t\t\"lcpCloudRegionId\": \"RDM2WAGPLCP\",\n"
            + "  \t\t\t\"tenantId\": \"7dd5365547234ee8937416c65507d266\"\n" + "\t\t  },\n"
            + "\t\t  \"requestInfo\": {\n" + "  \t\t\t\"instanceName\": \"HSL_direct_net_2\",\n"
            + "  \t\t\t\"source\": \"VID\",\n" + "  \t\t\t\"callbackUrl\": \"\",\n"
            + "            \"suppressRollback\": true,\n"
            + "            \"productFamilyId\": \"a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb\"\n" + "\t\t  },\n"
            + "\t\t  \"relatedInstanceList\": [\n" + "\t\t  \t{\n" + "    \t  \t\t\"relatedInstance\": {\n"
            + "       \t\t\t\t\"instanceId\": \"f70e927b-6087-4974-9ef8-c5e4d5847ca4\",\n"
            + "       \t\t\t\t\"modelInfo\": {\n" + "          \t\t\t\t\"modelType\": \"serviceT\",\n"
            + "          \t\t\t\t\"modelId\": \"modelI\",\n"
            + "          \t\t\t\t\"modelNameVersionId\": \"modelNameVersionI\",\n"
            + "          \t\t\t\t\"modelName\": \"modleNam\",\n" + "          \t\t\t\t\"modelVersion\": \"1\"\n"
            + "       \t  \t\t\t}\n" + "        \t\t}\n" + "     \t\t}\n" + "\t\t  ],\n"
            + "\t\t  \"requestParameters\": {\n" + "  \t\t\t\"userParams\": []\n" + "\t\t  }\n" + "  }");

    String expectedDoDeleteNetworkInstanceRequest = ("{ \"requestDetails\": {\n" + "\t      \"modelInfo\": {\n"
            + "\t\t\t\"modelType\": \"networkTyp\",\n" + "  \t\t\t\"modelId\": \"modelId\",\n"
            + "  \t\t\t\"modelNameVersionId\": \"modelNameVersionId\",\n"
            + "  \t\t\t\"modelName\": \"CONTRAIL_EXTERNAL\",\n" + "  \t\t\t\"modelVersion\": \"1\"\n" + "\t\t  },\n"
            + "\t\t  \"cloudConfiguration\": {\n" + "  \t\t\t\"lcpCloudRegionId\": \"RDM2WAGPLCP\",\n"
            + "  \t\t\t\"tenantId\": \"7dd5365547234ee8937416c65507d266\"\n" + "\t\t  },\n"
            + "\t\t  \"requestInfo\": {\n" + "  \t\t\t\"instanceName\": \"HSL_direct_net_2\",\n"
            + "  \t\t\t\"source\": \"VID\",\n" + "  \t\t\t\"callbackUrl\": \"\",\n"
            + "            \"suppressRollback\": true,\n"
            + "            \"productFamilyId\": \"a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb\"\n" + "\t\t  },\n"
            + "\t\t  \"relatedInstanceList\": [\n" + "\t\t  \t{\n" + "    \t  \t\t\"relatedInstance\": {\n"
            + "       \t\t\t\t\"instanceId\": \"f70e927b-6087-4974-9ef8-c5e4d5847ca4\",\n"
            + "       \t\t\t\t\"modelInfo\": {\n" + "          \t\t\t\t\"modelType\": \"serviceT\",\n"
            + "          \t\t\t\t\"modelId\": \"modelI\",\n"
            + "          \t\t\t\t\"modelNameVersionId\": \"modelNameVersionI\",\n"
            + "          \t\t\t\t\"modelName\": \"modleNam\",\n" + "          \t\t\t\t\"modelVersion\": \"1\"\n"
            + "       \t  \t\t\t}\n" + "        \t\t}\n" + "     \t\t}\n" + "\t\t  ],\n"
            + "\t\t  \"requestParameters\": {\n" + "  \t\t\t\"userParams\": []\n" + "\t\t  }\n" + "  }");

    // expectedVnfRequest
    String expectedNetworkRequest = ("<network-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
            + "      <action>DELETE</action>\n" + "      <source>VID</source>\n"
            + "      <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
            + "   </request-info>\n" + "   <network-inputs>\n"
            + "      <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "      <network-name>HSL_direct_net_2</network-name>\n"
            + "      <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "      <modelCustomizationId>f21df226-8093-48c3-be7e-0408fcda0422</modelCustomizationId>\n"
            + "      <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "      <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
            + "      <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "      <backout-on-failure>false</backout-on-failure>\n" + "      <sdncVersion>1610</sdncVersion>\n"
            + "   </network-inputs>\n" + "   <network-params/>\n" + "</network-request>");

    String expectedVperNetworkRequest = ("<network-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
            + "      <action>DELETE</action>\n" + "      <source>VID</source>\n"
            + "      <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
            + "   </request-info>\n" + "   <network-inputs>\n"
            + "      <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "      <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
            + "      <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "      <subscription-service-type>MSO-dev-service-type</subscription-service-type>\n"
            + "      <global-customer-id>globalId_45678905678</global-customer-id>\n"
            + "      <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "      <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
            + "      <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "      <backout-on-failure>false</backout-on-failure>\n" + "      <failIfExist>false</failIfExist>\n"
            + "      <networkModelInfo>\n" + "         <modelName>CONTRAIL_EXTERNAL</modelName>\n"
            + "         <modelUuid>sn5256d1-5a33-55df-13ab-12abad84e111</modelUuid>\n"
            + "         <modelInvariantUuid>sn5256d1-5a33-55df-13ab-12abad84e764</modelInvariantUuid>\n"
            + "         <modelVersion>1</modelVersion>\n"
            + "         <modelCustomizationUuid>sn5256d1-5a33-55df-13ab-12abad84e222</modelCustomizationUuid>\n"
            + "      </networkModelInfo>\n" + "      <serviceModelInfo>\n" + "         <modelName/>\n"
            + "         <modelUuid/>\n" + "         <modelInvariantUuid/>\n" + "         <modelVersion/>\n"
            + "         <modelCustomizationUuid/>\n" + "      </serviceModelInfo>\n"
            + "      <sdncVersion>1702</sdncVersion>\n" + "   </network-inputs>\n" + "   <network-params/>\n"
            + "</network-request>");

    String expected_networkInput = ("<network-inputs xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "   <network-name>HSL_direct_net_2</network-name>\n"
            + "   <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "   <modelCustomizationId>f21df226-8093-48c3-be7e-0408fcda0422</modelCustomizationId>\n"
            + "   <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "   <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
            + "   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "   <backout-on-failure>false</backout-on-failure>\n" + "   <sdncVersion>1610</sdncVersion>\n"
            + "</network-inputs>");

    String expectedVper_networkInput = ("<network-inputs xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "   <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
            + "   <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "   <subscription-service-type>MSO-dev-service-type</subscription-service-type>\n"
            + "   <global-customer-id>globalId_45678905678</global-customer-id>\n"
            + "   <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "   <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
            + "   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "   <backout-on-failure>false</backout-on-failure>\n" + "   <failIfExist>false</failIfExist>\n"
            + "   <networkModelInfo>\n" + "      <modelName>CONTRAIL_EXTERNAL</modelName>\n"
            + "      <modelUuid>sn5256d1-5a33-55df-13ab-12abad84e111</modelUuid>\n"
            + "      <modelInvariantUuid>sn5256d1-5a33-55df-13ab-12abad84e764</modelInvariantUuid>\n"
            + "      <modelVersion>1</modelVersion>\n"
            + "      <modelCustomizationUuid>sn5256d1-5a33-55df-13ab-12abad84e222</modelCustomizationUuid>\n"
            + "   </networkModelInfo>\n" + "   <serviceModelInfo>\n" + "      <modelName/>\n" + "      <modelUuid/>\n"
            + "      <modelInvariantUuid/>\n" + "      <modelVersion/>\n" + "      <modelCustomizationUuid/>\n"
            + "   </serviceModelInfo>\n" + "   <sdncVersion>1702</sdncVersion>\n" + "</network-inputs>");

    // emptyRegionVnfRequest
    String emptyRegionVnfRequest = ("<network-request xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
            + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
            + "      <action>DELETE</action>\n" + "      <source>PORTAL</source>\n" + "   </request-info>\n"
            + "   <network-inputs>\n" + "      <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "      <network-name>HSL_direct_net_2</network-name>\n"
            + "      <network-type>CONTRAIL_BASIC</network-type>\n"
            + "      <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n" + "      <aic-cloud-region/>\n"
            + "      <tenant-id>e81d842d3e8b45c5a59f57cd76af3aaf</tenant-id>\n" + "   </network-inputs>\n"
            + "   <network-params>\n" + "      <param name=\"shared\">0</param>\n" + "   </network-params>\n"
            + "</network-request>");

    String vnfRequestCloudRegionNotFound = ("<network-request xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
            + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
            + "      <action>DELETE</action>\n" + "      <source>PORTAL</source>\n" + "   </request-info>\n"
            + "   <network-inputs>\n" + "      <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "      <network-name>HSL_direct_net_2</network-name>\n"
            + "      <network-type>CONTRAIL_BASIC</network-type>\n"
            + "      <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "      <aic-cloud-region>MDTWNJ21</aic-cloud-region>\n"
            + "      <tenant-id>e81d842d3e8b45c5a59f57cd76af3aaf</tenant-id>\n" + "   </network-inputs>\n"
            + "   <network-params>\n" + "      <param name=\"shared\">0</param>\n" + "   </network-params>\n"
            + "</network-request>");

    String vnfPayload = ("<rest:payload xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
            + "              contentType=\"text/xml\">\n"
            + "   <network-request xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n" + "      <request-info>\n"
            + "         <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
            + "         <action>DELETE</action>\n" + "         <source>PORTAL</source>\n" + "      </request-info>\n"
            + "      <network-inputs>\n" + "         <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "         <network-name>HSL_direct_net_2</network-name>\n"
            + "         <network-type>CONTRAIL_BASIC</network-type>\n"
            + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "         <tenant-id>e81d842d3e8b45c5a59f57cd76af3aaf</tenant-id>\n" + "      </network-inputs>\n"
            + "      <network-params>\n" + "         <param name=\"shared\">0</param>\n" + "      </network-params>\n"
            + "   </network-request>\n" + "</rest:payload>");

    String vnfPayload_MissingId =
            ("<rest:payload xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "              contentType=\"text/xml\">\n"
                    + "   <network-request xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "      <request-info>\n"
                    + "         <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "         <action>DELETE</action>\n" + "         <source>PORTAL</source>\n"
                    + "      </request-info>\n" + "      <network-inputs>\n"
                    + "         <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
                    + "         <network-name/>\n" + "         <network-type>CONTRAIL_BASIC</network-type>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "         <tenant-id>e81d842d3e8b45c5a59f57cd76af3aaf</tenant-id>\n" + "      </network-inputs>\n"
                    + "      <network-params>\n" + "         <param name=\"shared\">0</param>\n"
                    + "      </network-params>\n" + "   </network-request>\n" + "</rest:payload>");

    String vnfRequestRESTPayload = ("<network-request xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
            + "      <request-info>\n" + "         <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
            + "         <action>DELETE</action>\n" + "         <source>PORTAL</source>\n" + "      </request-info>\n"
            + "      <network-inputs>\n" + "         <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "         <network-name>HSL_direct_net_2</network-name>\n"
            + "         <network-type>CONTRAIL_BASIC</network-type>\n"
            + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "         <tenant-id>e81d842d3e8b45c5a59f57cd76af3aaf</tenant-id>\n" + "      </network-inputs>\n"
            + "      <network-outputs>\n" + "         <network-id>id</network-id>\n"
            + "         <network-name>name</network-name>\n" + "      </network-outputs>\n" + "      <network-params>\n"
            + "         <param name=\"shared\">0</param>\n" + "      </network-params>\n" + "  </network-request>");

    String incomingRequestMissingCloudRegion = ("{ \"requestDetails\": {\n" + "\t      \"modelInfo\": {\n"
            + "\t\t\t\"modelType\": \"network\",\n"
            + "  \t\t\t\"modelCustomizationId\": \"f21df226-8093-48c3-be7e-0408fcda0422\",\n"
            + "  \t\t\t\"modelName\": \"CONTRAIL_EXTERNAL\",\n" + "  \t\t\t\"modelVersion\": \"1.0\"\n" + "\t\t  },\n"
            + "\t\t  \"cloudConfiguration\": {\n" + "  \t\t\t\"tenantId\": \"7dd5365547234ee8937416c65507d266\"\n"
            + "\t\t  },\n" + "\t\t  \"requestInfo\": {\n" + "  \t\t\t\"instanceName\": \"HSL_direct_net_2\",\n"
            + "  \t\t\t\"source\": \"VID\",\n" + "  \t\t\t\"callbackUrl\": \"\",\n"
            + "            \"suppressRollback\": true,\n"
            + "            \"productFamilyId\": \"a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb\"\n" + "\t\t  },\n"
            + "\t\t  \"relatedInstanceList\": [\n" + "\t\t  \t{\n" + "    \t  \t\t\"relatedInstance\": {\n"
            + "       \t\t\t\t\"instanceId\": \"f70e927b-6087-4974-9ef8-c5e4d5847ca4\",\n"
            + "       \t\t\t\t\"modelInfo\": {\n" + "          \t\t\t\t\"modelType\": \"serviceT\",\n"
            + "          \t\t\t\t\"modelId\": \"modelI\",\n"
            + "          \t\t\t\t\"modelNameVersionId\": \"modelNameVersionI\",\n"
            + "          \t\t\t\t\"modelName\": \"modleNam\",\n" + "          \t\t\t\t\"modelVersion\": \"1\"\n"
            + "       \t  \t\t\t}\n" + "        \t\t}\n" + "     \t\t}\n" + "\t\t  ],\n"
            + "\t\t  \"requestParameters\": {\n" + "  \t\t\t\"userParams\": []\n" + "\t\t  }\n" + "  }");

    String expectedNetworkRequestMissingId = ("<network-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
            + "      <action>DELETE</action>\n" + "      <source>VID</source>\n"
            + "      <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
            + "   </request-info>\n" + "   <network-inputs>\n" + "      <network-id/>\n"
            + "      <network-name>HSL_direct_net_2</network-name>\n"
            + "      <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "      <modelCustomizationId>f21df226-8093-48c3-be7e-0408fcda0422</modelCustomizationId>\n"
            + "      <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "      <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
            + "      <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "      <backout-on-failure>false</backout-on-failure>\n" + "      <sdncVersion>1610</sdncVersion>\n"
            + "   </network-inputs>\n" + "   <network-params/>\n" + "</network-request>");

    String expectedNetworkRequestMissingCloudRegion = ("<network-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
            + "      <action>DELETE</action>\n" + "      <source>VID</source>\n"
            + "      <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
            + "   </request-info>\n" + "   <network-inputs>\n"
            + "      <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "      <network-name>HSL_direct_net_2</network-name>\n"
            + "      <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "      <modelCustomizationId>f21df226-8093-48c3-be7e-0408fcda0422</modelCustomizationId>\n"
            + "      <aic-cloud-region>null</aic-cloud-region>\n"
            + "      <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
            + "      <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "      <backout-on-failure>false</backout-on-failure>\n" + "      <sdncVersion>1610</sdncVersion>\n"
            + "   </network-inputs>\n" + "   <network-params/>\n" + "</network-request>");

    // vnfRESTRequest
    String vnfRESTRequest =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "                   xmlns=\"http://www.w3.org/2001/XMLSchema\"\n"
                    + "                   statusCode=\"200\">\n" + "   <rest:payload contentType=\"text/xml\">\n"
                    + "      <network-request>\n" + "         <request-info>\n"
                    + "            <action>DELETE</action>\n" + "            <source>VID</source>\n"
                    + "            <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
                    + "         </request-info>\n" + "         <network-inputs>\n"
                    + "            <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
                    + "            <network-name>HSL_direct_net_2</network-name>\n"
                    + "            <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "            <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "            <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
                    + "            <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "            <backout-on-failure>true</backout-on-failure>\n" + "         </network-inputs>\n"
                    + "         <network-params>\n" + "            <userParams/>\n" + "         </network-params>\n"
                    + "      </network-request>\n" + "   </rest:payload>\n" + "</rest:RESTResponse>");

    String networkInputs = ("<network-inputs xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
            + "   <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "   <network-name>HSL_direct_net_2</network-name>\n" + "   <network-type>CONTRAIL_BASIC</network-type>\n"
            + "   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "   <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "   <tenant-id>e81d842d3e8b45c5a59f57cd76af3aaf</tenant-id>\n" + "</network-inputs>");

    String networkInputsNoType =
            ("<network-inputs xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n" + "   <network-id></network-id>\n"
                    + "   <network-name></network-name>\n" + "   <network-type></network-type>\n"
                    + "   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "   <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "   <tenant-id>e81d842d3e8b45c5a59f57cd76af3aaf</tenant-id>\n" + "</network-inputs>");

    String networkInputsMissingId = ("<network-inputs xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <network-id/>\n" + "   <network-name>HSL_direct_net_2</network-name>\n"
            + "   <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "   <modelCustomizationId>f21df226-8093-48c3-be7e-0408fcda0422</modelCustomizationId>\n"
            + "   <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "   <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
            + "   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "   <backout-on-failure>false</backout-on-failure>\n" + "   <sdncVersion>1610</sdncVersion>\n"
            + "</network-inputs>");

    String networkInputsMissingCloudRegion = ("<network-inputs xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "   <network-name>HSL_direct_net_2</network-name>\n"
            + "   <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "   <modelCustomizationId>f21df226-8093-48c3-be7e-0408fcda0422</modelCustomizationId>\n"
            + "   <aic-cloud-region>null</aic-cloud-region>\n"
            + "   <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
            + "   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "   <backout-on-failure>false</backout-on-failure>\n" + "   <sdncVersion>1610</sdncVersion>\n"
            + "</network-inputs>");

    String MissingIdFault = "Invalid value or missing network-id element";
    String MissingRegionFault = "Invalid value or missing 'aic-cloud-region' element";

    String invalidWorkflowException =
            ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t<aetgt:ErrorMessage>Invalid value of network-id element</aetgt:ErrorMessage>\n"
                    + "\t\t\t\t\t<aetgt:ErrorCode>2500</aetgt:ErrorCode>\n" + "\t\t\t\t  </aetgt:WorkflowException>");

    String deleteNetworkRequest = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
            + "  <soapenv:Header/>\n" + "  <soapenv:Body>\n"
            + "      <NetworkAdapter:deleteNetwork xmlns:NetworkAdapter=\"http://org.onap.so/network\">\n"
            + "         <cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n"
            + "         <tenantId>e81d842d3e8b45c5a59f57cd76af3aaf</tenantId>\n"
            + "         <networkType>CONTRAIL_BASIC</networkType>\n"
            + "         <networkId>HSL_direct_net_2/57594a56-1c92-4a38-9caa-641c1fa3d4b6</networkId>\n"
            + "         <request>\n" + "            <requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "            <serviceInstanceId>0</serviceInstanceId>\n" + "         </request>\n"
            + "      </NetworkAdapter:deleteNetwork>\n" + "  </soapenv:Body>\n" + "</soapenv:Envelope>");

    String deleteNetworkRESTRequest = ("<deleteNetworkRequest>\n" + "   <cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n"
            + "   <tenantId>e81d842d3e8b45c5a59f57cd76af3aaf</tenantId>\n"
            + "   <networkId>bdc5efe8-404a-409b-85f6-0dcc9eebae30</networkId>\n"
            + "   <networkStackId>HSL_direct_net_2/57594a56-1c92-4a38-9caa-641c1fa3d4b6</networkStackId>\n"
            + "   <networkType>CONTRAIL_BASIC</networkType>\n"
            + "   <modelCustomizationUuid>sn5256d1-5a33-55df-13ab-12abad84e222</modelCustomizationUuid>\n"
            + "   <skipAAI>true</skipAAI>\n" + "   <msoRequest>\n"
            + "      <requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "      <serviceInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</serviceInstanceId>\n"
            + "   </msoRequest>\n" + "   <messageId>messageId_value</messageId>\n" + "   <notificationUrl/>\n"
            + "</deleteNetworkRequest>");

    String deleteNetworkRESTRequestAlaCarte =
            ("<deleteNetworkRequest>\n" + "   <cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n"
                    + "   <tenantId>e81d842d3e8b45c5a59f57cd76af3aaf</tenantId>\n"
                    + "   <networkId>bdc5efe8-404a-409b-85f6-0dcc9eebae30</networkId>\n"
                    + "   <networkStackId>HSL_direct_net_2/57594a56-1c92-4a38-9caa-641c1fa3d4b6</networkStackId>\n"
                    + "   <networkType>CONTRAIL_BASIC</networkType>\n"
                    + "   <modelCustomizationUuid>f21df226-8093-48c3-be7e-0408fcda0422</modelCustomizationUuid>\n"
                    + "   <skipAAI>true</skipAAI>\n" + "   <msoRequest>\n"
                    + "      <requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
                    + "      <serviceInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</serviceInstanceId>\n"
                    + "   </msoRequest>\n" + "   <messageId>messageId_value</messageId>\n" + "   <notificationUrl/>\n"
                    + "</deleteNetworkRequest>");

    String deleteNetworkResponse_noRollback = ("<ns2:deleteNetworkResponse xmlns:ns2=\"http://org.onap.so/network\">\n"
            + "\t<networkDeleted>true</networkDeleted>\n" + "</ns2:deleteNetworkResponse>\n");

    String deleteRollbackNetworkRequest =
            ("<NetworkAdapter:rollbackNetwork xmlns:NetworkAdapter=\"http://org.onap.so/network\">\n"
                    + "   <rollback>\n"
                    + "      <networkId>MNS-25180-L-01-dmz_direct_net_1/2c88a3a9-69b9-43a7-ada6-1aca577c3641</networkId>\n"
                    + "      <neutronNetworkId>c4f4e878-cde0-4b15-ae9a-bda857759cea</neutronNetworkId>\n"
                    + "      <networkStackId/>\n" + "      <networkType>CONTRAIL_EXTERNAL</networkType>\n"
                    + "      <networkCreated>true</networkCreated>\n"
                    + "      <tenantId>7dd5365547234ee8937416c65507d266</tenantId>\n"
                    + "      <cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n" + "      <msoRequest>\n"
                    + "         <requestId>1ef47428-cade-45bd-a103-0751e8b2deb0</requestId>\n"
                    + "         <serviceInstanceId/>\n" + "      </msoRequest>\n" + "   </rollback>\n"
                    + "</NetworkAdapter:rollbackNetwork>");

    String deleteNetworkResponseFalseCompletion =
            ("<ns2:deleteNetworkResponse xmlns:ns2=\"http://org.onap.so/network\"\n"
                    + "\t\t     xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
                    + "\t\t   <networkDeleted>false</networkDeleted>\n" + "\t\t</ns2:deleteNetworkResponse>");

    String deleteNetworkErrorResponse = ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
            + "<deleteNetworkError>\n"
            + "<messageId>680bd458-5ec1-4a16-b77c-509022e53450</messageId><category>INTERNAL</category>\n"
            + "<message>400 Bad Request: The server could not comply with the request since it is either malformed or otherwise incorrect., error.type=StackValidationFailed, error.message=Property error: : resources.network.properties: : Unknown Property network_ipam_refs_data</message>\n"
            + "<rolledBack>true</rolledBack>\n" + "</deleteNetworkError>\n");

    String deleteNetworkWorkflowException =
            ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t<aetgt:ErrorMessage>Received error from Network Adapter: 400 Bad Request: The server could not comply with the request since it is either malformed or otherwise incorrect., error.type=StackValidationFailed, error.message=Property error: : resources.network.properties: : Unknown Property network_ipam_refs_data</aetgt:ErrorMessage>\n"
                    + "\t\t\t\t\t<aetgt:ErrorCode>7020</aetgt:ErrorCode>\n" + "\t\t\t\t  </aetgt:WorkflowException>");

    String aaiWorkflowException = ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
            + "\t\t\t\t\t<aetgt:ErrorMessage>Bpmn error encountered in DoDeleteNetworkInstance flow. Unexpected Response from AAI Adapter - org.apache.http.conn.HttpHostConnectException: Connect to localhost:8090 [localhost/127.0.0.1, localhost/0:0:0:0:0:0:0:1] failed: Connection refused: connect</aetgt:ErrorMessage>\n"
            + "\t\t\t\t\t<aetgt:ErrorCode>2500</aetgt:ErrorCode>\n" + "\t\t\t\t  </aetgt:WorkflowException>");

    String aaiResponseWithRelationship =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "                   statusCode=\"200\">\n" + "   <rest:headers>\n"
                    + "      <rest:header name=\"Transfer-Encoding\" value=\"chunked\"/>\n"
                    + "      <rest:header name=\"Date\" value=\"Sat,30 Jan 2016 20:09:24 GMT\"/>\n"
                    + "      <rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
                    + "      <rest:header name=\"X-AAI-TXID\"\n"
                    + "                   value=\"localhost-20160130-20:09:24:814-165843\"/>\n"
                    + "      <rest:header name=\"Content-Type\" value=\"application/xml\"/>\n"
                    + "      <rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
                    + "      <rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "   </rest:headers>\n"
                    + "   <rest:payload contentType=\"text/xml\">\n"
                    + "      <l3-network xmlns=\"http://org.openecomp.aai.inventory/v8\">\n"
                    + "         <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
                    + "         <network-name>HSL_direct_net_2</network-name>\n"
                    + "         <network-type>CONTRAIL_BASIC</network-type>\n"
                    + "         <network-role>HSL_direct</network-role>\n"
                    + "         <network-technology>contrail</network-technology>\n"
                    + "         <neutron-network-id>8bbd3edf-b835-4610-96a2-a5cafa029042</neutron-network-id>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <orchestration-status>active</orchestration-status>\n"
                    + "         <heat-stack-id>HSL_direct_net_2/57594a56-1c92-4a38-9caa-641c1fa3d4b6</heat-stack-id>\n"
                    + "         <subnets>\n" + "            <subnet>\n"
                    + "               <subnet-id>ea5f2a2c-604f-47ff-a9c5-253ee4f0ef0a</subnet-id>\n"
                    + "               <neutron-subnet-id>5a77fdc2-7789-4649-a1b9-6eaf1db1813a</neutron-subnet-id>\n"
                    + "               <gateway-address>172.16.34.1</gateway-address>\n"
                    + "               <network-start-address>172.16.34.0</network-start-address>\n"
                    + "               <cidr-mask>28</cidr-mask>\n" + "               <ip-version>4</ip-version>\n"
                    + "               <orchestration-status>active</orchestration-status>\n"
                    + "               <dhcp-enabled>true</dhcp-enabled>\n" + "               <relationship-list/>\n"
                    + "            </subnet>\n" + "         </subnets>\n" + "         <relationship-list>\n"
                    + "            <relationship>\n" + "               <related-to>tenant</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/e81d842d3e8b45c5a59f57cd76af3aaf/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "                  <relationship-value>e81d842d3e8b45c5a59f57cd76af3aaf</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "\t\t\t<relationship>\n" + "\t\t\t\t<related-to>vf-module</related-to>\n"
                    + "\t\t\t\t<related-link>https://aai-app-e2e.ecomp.cci.com:8443/aai/v8/network/generic-vnfs/generic-vnf/105df7e5-0b3b-49f7-a837-4864b62827c4/vf-modules/vf-module/d9217058-95a0-49ee-b9a9-949259e89349/</related-link>\n"
                    + "\t\t\t\t<relationship-data>\n"
                    + "\t\t\t\t   <relationship-key>generic-vnf.vnf-id</relationship-key>\n"
                    + "\t\t\t\t   <relationship-value>105df7e5-0b3b-49f7-a837-4864b62827c4</relationship-value>\n"
                    + "\t\t\t    </relationship-data>\n" + "\t\t\t    <relationship-data>\n"
                    + "\t\t\t\t   <relationship-key>vf-module.vf-module-id</relationship-key>\n"
                    + "\t\t\t\t   <relationship-value>d9217058-95a0-49ee-b9a9-949259e89349</relationship-value>\n"
                    + "\t\t\t    </relationship-data>\n" + "\t\t    </relationship>            \n"
                    + "\t\t\t<relationship>\n" + "       \t\t   <related-to>generic-vnf</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/generic-vnfs/generic-vnf/45f822d9-73ca-4255-9844-7cef401bbf47/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                 <relationship-key>generic-vnf.vnf-id</relationship-key>\n"
                    + "                 <relationship-value>45f822d9-73ca-4255-9844-7cef401bbf47</relationship-value>\n"
                    + "               </relationship-data>\n" + "               <related-to-property>\n"
                    + "                 <property-key>generic-vnf.vnf-name</property-key>\n"
                    + "                 <property-value>zrdm1scpx05</property-value>\n"
                    + "               </related-to-property>\n" + "            </relationship>\n"
                    + "         </relationship-list>\n" + "      </l3-network>\n" + "   </rest:payload>\n"
                    + "</rest:RESTResponse>");

    String deleteSDNCRequest =
            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                  xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                    + "                                  xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <sdncadapter:RequestHeader>\n"
                    + "      <sdncadapter:RequestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</sdncadapter:RequestId>\n"
                    + "      <sdncadapter:SvcInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</sdncadapter:SvcInstanceId>\n"
                    + "      <sdncadapter:SvcAction>delete</sdncadapter:SvcAction>\n"
                    + "      <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>\n"
                    + "      <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                    + "   </sdncadapter:RequestHeader>\n" + "   <aetgt:SDNCRequestData>\n"
                    + "      <request-information>\n"
                    + "         <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "         <request-action>DisconnectNetworkRequest</request-action>\n"
                    + "         <source>VID</source>\n" + "         <notification-url/>\n"
                    + "         <order-number/>\n" + "         <order-version/>\n" + "      </request-information>\n"
                    + "      <service-information>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <service-type>null</service-type>\n"
                    + "         <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
                    + "         <subscriber-name>null</subscriber-name>\n" + "      </service-information>\n"
                    + "      <network-request-information>\n"
                    + "         <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
                    + "         <network-type>CONTRAIL_BASIC</network-type>\n"
                    + "         <network-name>HSL_direct_net_2</network-name>\n"
                    + "         <tenant>7dd5365547234ee8937416c65507d266</tenant>\n"
                    + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "      </network-request-information>\n" + "   </aetgt:SDNCRequestData>\n"
                    + "</aetgt:SDNCAdapterWorkflowRequest>");

    String deleteRpcSDNCRequest =
            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                  xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <sdncadapter:RequestHeader>\n"
                    + "      <sdncadapter:RequestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</sdncadapter:RequestId>\n"
                    + "      <sdncadapter:SvcInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</sdncadapter:SvcInstanceId>\n"
                    + "      <sdncadapter:SvcAction>unassign</sdncadapter:SvcAction>\n"
                    + "      <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>\n"
                    + "      <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                    + "      <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                    + "   </sdncadapter:RequestHeader>\n" + "   <aetgt:SDNCRequestData>\n"
                    + "      <request-information>\n"
                    + "         <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "         <request-action>DeleteNetworkInstance</request-action>\n"
                    + "         <source>VID</source>\n" + "         <notification-url/>\n"
                    + "         <order-number/>\n" + "         <order-version/>\n" + "      </request-information>\n"
                    + "      <service-information>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <subscription-service-type>MSO-dev-service-type</subscription-service-type>\n"
                    + "         <onap-model-information>\n"
                    + "            <model-invariant-uuid>fcc85cb0-ad74-45d7-a5a1-17c8744fdb71</model-invariant-uuid>\n"
                    + "            <model-uuid>36a3a8ea-49a6-4ac8-b06c-89a54544b9b6</model-uuid>\n"
                    + "            <model-version>1.0</model-version>\n"
                    + "            <model-name>HNGW Protected OAM</model-name>\n"
                    + "         </onap-model-information>\n"
                    + "         <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
                    + "         <global-customer-id>globalId_45678905678</global-customer-id>\n"
                    + "         <subscriber-name/>\n" + "      </service-information>\n"
                    + "      <network-information>\n" + "         <network-id>networkId</network-id>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <onap-model-information>\n"
                    + "            <model-invariant-uuid>sn5256d1-5a33-55df-13ab-12abad84e764</model-invariant-uuid>\n"
                    + "            <model-customization-uuid>sn5256d1-5a33-55df-13ab-12abad84e222</model-customization-uuid>\n"
                    + "            <model-uuid>sn5256d1-5a33-55df-13ab-12abad84e111</model-uuid>\n"
                    + "            <model-version>1</model-version>\n"
                    + "            <model-name>CONTRAIL_EXTERNAL</model-name>\n"
                    + "         </onap-model-information>\n" + "      </network-information>\n"
                    + "      <network-request-input>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <tenant>7dd5365547234ee8937416c65507d266</tenant>\n"
                    + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n" + "         <aic-clli/>\n"
                    + "         <network-input-parameters/>\n" + "      </network-request-input>\n"
                    + "   </aetgt:SDNCRequestData>\n" + "</aetgt:SDNCAdapterWorkflowRequest>");

    String sdncAdapaterDeactivateRollback =
            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                  xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <sdncadapter:RequestHeader>\n"
                    + "      <sdncadapter:RequestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</sdncadapter:RequestId>\n"
                    + "      <sdncadapter:SvcInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</sdncadapter:SvcInstanceId>\n"
                    + "      <sdncadapter:SvcAction>activate</sdncadapter:SvcAction>\n"
                    + "      <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>\n"
                    + "      <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                    + "      <sdncadapter:MsoAction>generic-resource</sdncadapter:MsoAction>\n"
                    + "   </sdncadapter:RequestHeader>\n" + "   <aetgt:SDNCRequestData>\n"
                    + "      <request-information>\n"
                    + "         <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "         <request-action>CreateNetworkInstance</request-action>\n"
                    + "         <source>VID</source>\n" + "         <notification-url/>\n"
                    + "         <order-number/>\n" + "         <order-version/>\n" + "      </request-information>\n"
                    + "      <service-information>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <subscription-service-type>MSO-dev-service-type</subscription-service-type>\n"
                    + "         <onap-model-information>\n"
                    + "            <model-invariant-uuid>fcc85cb0-ad74-45d7-a5a1-17c8744fdb71</model-invariant-uuid>\n"
                    + "            <model-uuid>36a3a8ea-49a6-4ac8-b06c-89a54544b9b6</model-uuid>\n"
                    + "            <model-version>1.0</model-version>\n"
                    + "            <model-name>HNGW Protected OAM</model-name>\n"
                    + "         </onap-model-information>\n"
                    + "         <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
                    + "         <global-customer-id>globalId_45678905678</global-customer-id>\n"
                    + "         <subscriber-name/>\n" + "      </service-information>\n"
                    + "      <network-information>\n"
                    + "         <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <onap-model-information>\n"
                    + "            <model-invariant-uuid>sn5256d1-5a33-55df-13ab-12abad84e764</model-invariant-uuid>\n"
                    + "            <model-customization-uuid>sn5256d1-5a33-55df-13ab-12abad84e222</model-customization-uuid>\n"
                    + "            <model-uuid>sn5256d1-5a33-55df-13ab-12abad84e111</model-uuid>\n"
                    + "            <model-version>1</model-version>\n"
                    + "            <model-name>CONTRAIL_EXTERNAL</model-name>\n"
                    + "         </onap-model-information>\n" + "      </network-information>\n"
                    + "      <network-request-input>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <tenant>7dd5365547234ee8937416c65507d266</tenant>\n"
                    + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n" + "         <aic-clli/>\n"
                    + "         <network-input-parameters/>\n" + "      </network-request-input>\n"
                    + "   </aetgt:SDNCRequestData>\n" + "</aetgt:SDNCAdapterWorkflowRequest>");
    String sdncAdapterWorkflowResponse =
            ("<aetgt:SDNCAdapterWorkflowResponse xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                      xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t <sdncadapterworkflow:response-data>\n"
                    + "<tag0:CallbackHeader xmlns:tag0=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <tag0:RequestId>745b1b50-e39e-4685-9cc8-c71f0bde8bf0</tag0:RequestId>\n"
                    + "   <tag0:ResponseCode>200</tag0:ResponseCode>\n"
                    + "   <tag0:ResponseMessage>OK</tag0:ResponseMessage>\n" + "</tag0:CallbackHeader>\n"
                    + "      <tag0:RequestData xmlns:tag0=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">&lt;?xml version=\"1.0\" encoding=\"UTF-8\"?&gt;&lt;output xmlns=\"com:att:sdnctl:vnf\"&gt;&lt;svc-request-id&gt;19174929-3809-49ca-89eb-17f84a035389&lt;/svc-request-id&gt;&lt;response-code&gt;200&lt;/response-code&gt;&lt;ack-final-indicator&gt;Y&lt;/ack-final-indicator&gt;&lt;network-information&gt;&lt;network-id&gt;bdc5efe8-404a-409b-85f6-0dcc9eebae30&lt;/network-id&gt;&lt;/network-information&gt;&lt;service-information&gt;&lt;service-type&gt;a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb&lt;/service-type&gt;&lt;service-instance-id&gt;HSL_direct_net_2&lt;/service-instance-id&gt;&lt;subscriber-name&gt;notsurewecare&lt;/subscriber-name&gt;&lt;/service-information&gt;&lt;/output&gt;</tag0:RequestData>\n"
                    + "     </sdncadapterworkflow:response-data>\n" + "   </aetgt:SDNCAdapterWorkflowResponse>");

    String sdncAdapterWorkflowResponse_404 =
            ("<aetgt:SDNCAdapterWorkflowResponse xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                   xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "   <sdncadapterworkflow:response-data>&lt;?xml version=\"1.0\" encoding=\"UTF-8\"?&gt;&lt;output xmlns=\"com:att:sdnctl:vnf\"&gt;&lt;svc-request-id&gt;00703dc8-71ff-442d-a4a8-3adc5beef6a9&lt;/svc-request-id&gt;&lt;response-code&gt;404&lt;/response-code&gt;&lt;response-message&gt;Service instance not found in config tree&lt;/response-message&gt;&lt;ack-final-indicator&gt;Y&lt;/ack-final-indicator&gt;&lt;network-information&gt;&lt;network-id&gt;49c86598-f766-46f8-84f8-8d1c1b10f9b4&lt;/network-id&gt;&lt;/network-information&gt;&lt;service-information&gt;&lt;service-type&gt;a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb&lt;/service-type&gt;&lt;service-instance-id&gt;MNS-25180-L-01-dmz_direct_net_1&lt;/service-instance-id&gt;&lt;subscriber-name&gt;notsurewecare&lt;/subscriber-name&gt;&lt;/service-information&gt;&lt;/output&gt;</sdncadapterworkflow:response-data>\n"
                    + "</aetgt:SDNCAdapterWorkflowResponse>");

    String expected_sdncAdapterWorkflowFormattedResponse_404 =
            ("<aetgt:SDNCAdapterWorkflowResponse xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                   xmlns=\"com:att:sdnctl:vnf\">\n"
                    + "   <aetgt:response-data>\n" + "      <output>\n"
                    + "         <svc-request-id>00703dc8-71ff-442d-a4a8-3adc5beef6a9</svc-request-id>\n"
                    + "         <response-code>404</response-code>\n"
                    + "         <response-message>Service instance not found in config tree</response-message>\n"
                    + "         <ack-final-indicator>Y</ack-final-indicator>\n" + "         <network-information>\n"
                    + "            <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                    + "         </network-information>\n" + "         <service-information>\n"
                    + "            <service-type>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-type>\n"
                    + "            <service-instance-id>MNS-25180-L-01-dmz_direct_net_1</service-instance-id>\n"
                    + "            <subscriber-name>notsurewecare</subscriber-name>\n"
                    + "         </service-information>\n" + "      </output>\n" + "   </aetgt:response-data>\n"
                    + "</aetgt:SDNCAdapterWorkflowResponse>");

    String sdncAdapterWorkflowFormattedResponse =
            ("<aetgt:SDNCAdapterWorkflowResponse xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                   xmlns=\"com:att:sdnctl:vnf\">\n"
                    + "   <aetgt:response-data>\n" + "      <output>\n"
                    + "         <svc-request-id>19174929-3809-49ca-89eb-17f84a035389</svc-request-id>\n"
                    + "         <response-code>200</response-code>\n"
                    + "         <ack-final-indicator>Y</ack-final-indicator>\n" + "         <network-information>\n"
                    + "            <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
                    + "         </network-information>\n" + "         <service-information>\n"
                    + "            <service-type>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-type>\n"
                    + "            <service-instance-id>HSL_direct_net_2</service-instance-id>\n"
                    + "            <subscriber-name>notsurewecare</subscriber-name>\n"
                    + "         </service-information>\n" + "      </output>\n" + "   </aetgt:response-data>\n"
                    + "</aetgt:SDNCAdapterWorkflowResponse>");

    String sdncAdapterWorkflowFormattedResponse_404 =
            ("<aetgt:SDNCAdapterWorkflowResponse xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                   xmlns=\"com:att:sdnctl:vnf\">\n"
                    + "   <aetgt:response-data>\n" + "      <output>\n"
                    + "         <svc-request-id>00703dc8-71ff-442d-a4a8-3adc5beef6a9</svc-request-id>\n"
                    + "         <response-code>404</response-code>\n"
                    + "         <response-message>Service instance not found in config tree</response-message>\n"
                    + "         <ack-final-indicator>Y</ack-final-indicator>\n" + "         <network-information>\n"
                    + "            <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                    + "         </network-information>\n" + "         <service-information>\n"
                    + "            <service-type>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-type>\n"
                    + "            <service-instance-id>MNS-25180-L-01-dmz_direct_net_1</service-instance-id>\n"
                    + "            <subscriber-name>notsurewecare</subscriber-name>\n"
                    + "         </service-information>\n" + "      </output>\n" + "   </aetgt:response-data>\n"
                    + "</aetgt:SDNCAdapterWorkflowResponse>");

    String invalidRequest = "Invalid value of network-id element";

    String sndcWorkflowException = ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
            + "   <aetgt:ErrorMessage>Received error from SDN-C: No availability zone available</aetgt:ErrorMessage>\n"
            + "   <aetgt:ErrorCode>5300</aetgt:ErrorCode>\n"
            + "   <aetgt:SourceSystemErrorCode>200</aetgt:SourceSystemErrorCode>\n" + "</aetgt:WorkflowException>");

    String sndcWorkflowErrorResponse =
            ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t<aetgt:ErrorMessage>Received error from SDN-C: <aetgt:SDNCAdapterWorkflowResponse xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                   xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "   <sdncadapterworkflow:response-data>&lt;?xml version=\"1.0\" encoding=\"UTF-8\"?&gt;&lt;output xmlns=\"com:att:sdnctl:vnf\"&gt;&lt;svc-request-id&gt;00703dc8-71ff-442d-a4a8-3adc5beef6a9&lt;/svc-request-id&gt;&lt;response-code&gt;404&lt;/response-code&gt;&lt;response-message&gt;Service instance not found in config tree&lt;/response-message&gt;&lt;ack-final-indicator&gt;Y&lt;/ack-final-indicator&gt;&lt;network-information&gt;&lt;network-id&gt;49c86598-f766-46f8-84f8-8d1c1b10f9b4&lt;/network-id&gt;&lt;/network-information&gt;&lt;service-information&gt;&lt;service-type&gt;a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb&lt;/service-type&gt;&lt;service-instance-id&gt;MNS-25180-L-01-dmz_direct_net_1&lt;/service-instance-id&gt;&lt;subscriber-name&gt;notsurewecare&lt;/subscriber-name&gt;&lt;/service-information&gt;&lt;/output&gt;</sdncadapterworkflow:response-data>\n"
                    + "</aetgt:SDNCAdapterWorkflowResponse></aetgt:ErrorMessage>\n"
                    + "\t\t\t\t\t<aetgt:ErrorCode>5300</aetgt:ErrorCode>\n" + "\t\t\t\t  </aetgt:WorkflowException>");

    String unexpectedErrorEncountered =
            ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "\t\t\t\t\t<aetgt:ErrorMessage>bpel error deleting network</aetgt:ErrorMessage>\n"
                    + "\t\t\t\t\t<aetgt:ErrorCode>5300</aetgt:ErrorCode>\n" + "\t\t\t\t  </aetgt:WorkflowException>");

    // expectedVnfRequest
    String inputViprSDC_NetworkRequest = ("<network-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
            + "      <action>DELETE</action>\n" + "      <source>VID</source>\n"
            + "      <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
            + "   </request-info>\n" + "   <network-inputs>\n" + "      <network-id>networkId</network-id>\n"
            + "      <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
            + "      <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "      <subscription-service-type>MSO-dev-service-type</subscription-service-type>\n"
            + "      <global-customer-id>globalId_45678905678</global-customer-id>\n"
            + "      <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "      <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
            + "      <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "      <backout-on-failure>false</backout-on-failure>\n" + "      <failIfExist>false</failIfExist>\n"
            + "      <networkModelInfo>\n" + "         <modelName>CONTRAIL_EXTERNAL</modelName>\n"
            + "         <modelUuid>sn5256d1-5a33-55df-13ab-12abad84e111</modelUuid>\n"
            + "         <modelInvariantUuid>sn5256d1-5a33-55df-13ab-12abad84e764</modelInvariantUuid>\n"
            + "         <modelVersion>1</modelVersion>\n"
            + "         <modelCustomizationUuid>sn5256d1-5a33-55df-13ab-12abad84e222</modelCustomizationUuid>\n"
            + "         <modelType>CONTRAIL_EXTERNAL</modelType>\n" + "      </networkModelInfo>\n"
            + "      <serviceModelInfo>\n" + "         <modelName>HNGW Protected OAM</modelName>\n"
            + "         <modelUuid>36a3a8ea-49a6-4ac8-b06c-89a54544b9b6</modelUuid>\n"
            + "         <modelInvariantUuid>fcc85cb0-ad74-45d7-a5a1-17c8744fdb71</modelInvariantUuid>\n"
            + "         <modelVersion>1.0</modelVersion>\n" + "         <modelCustomizationUuid/>\n"
            + "         <modelType>service</modelType>\n" + "      </serviceModelInfo>\n"
            + "      <sdncVersion>1702</sdncVersion>\n" + "   </network-inputs>\n" + "   <network-params/>\n"
            + "</network-request>");
    // - - - - - - - -

    @Before
    public void init() {
        super.init("DoDeleteNetworkInstance");
        MockitoAnnotations.initMocks(this);
    }

    @After
    public void resetEnvironment() {
        new UrnPropertiesReader().setEnvironment(null);
    }

    private void useAaiEnvironment() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("mso.workflow.global.default.aai.version", "14");
        environment.setProperty("aai.endpoint", "http://localhost:8090");
        new UrnPropertiesReader().setEnvironment(environment);
    }

    @Test
    public void preProcessRequest_Json() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("requestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("isBaseVfModule")).thenReturn(true);
        when(mockExecution.getVariable("recipeTimeout")).thenReturn(0);
        when(mockExecution.getVariable("requestAction")).thenReturn("DELETE");
        when(mockExecution.getVariable("networkId")).thenReturn("bdc5efe8-404a-409b-85f6-0dcc9eebae30");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("vnfId")).thenReturn("");
        when(mockExecution.getVariable("volumeGroupId")).thenReturn("");
        // when(mockExecution.getVariable("networkId")).thenReturn("")
        when(mockExecution.getVariable("serviceType")).thenReturn("MOG");
        when(mockExecution.getVariable("networkType")).thenReturn("modelName");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(incomingJsonRequest);
        when(mockExecution.getVariable("disableRollback")).thenReturn(true);
        when(mockExecution.getVariable("testMessageId")).thenReturn("7df689f9-7b93-430b-9b9e-28140d70cc7ad");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("mso-service-instance-id")).thenReturn("FH/VLXM/003717//SW_INTERNET");
        when(mockExecution.getVariable("so.auth.username")).thenReturn("poBpmn");
        when(mockExecution.getVariable("so.auth.password")).thenReturn("password1$");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.rollback")).thenReturn("true");
        when(mockExecution.getVariable("sdncVersion")).thenReturn("1610");

        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.preProcessRequest(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

        // verify variable initialization
        initializeVariables(mockExecution);

        verify(mockExecution).setVariable("action", "DELETE");
        verify(mockExecution).setVariable(Prefix + "networkRequest", expectedNetworkRequest);

        verify(mockExecution).setVariable(Prefix + "rollbackEnabled", false);

        verify(mockExecution).setVariable(Prefix + "networkInputs", expected_networkInput);
        verify(mockExecution).setVariable(Prefix + "messageId", "7df689f9-7b93-430b-9b9e-28140d70cc7ad");
        verify(mockExecution).setVariable(Prefix + "source", "VID");

        // Authentications
        verify(mockExecution).setVariable("BasicAuthHeaderValuePO", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");
        verify(mockExecution).setVariable("BasicAuthHeaderValueSDNC", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");

    }

    @Test
    // @Ignore
    public void preProcessRequest_vPER() {

        String networkModelInfo = ("{\"modelUuid\": \"sn5256d1-5a33-55df-13ab-12abad84e111\",\n"
                + "                                     \"modelName\": \"CONTRAIL_EXTERNAL\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelType\": \"CONTRAIL_EXTERNAL\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelVersion\": \"1\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelCustomizationUuid\": \"sn5256d1-5a33-55df-13ab-12abad84e222\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelInvariantUuid\": \"sn5256d1-5a33-55df-13ab-12abad84e764\"\n"
                + "\t\t\t\t\t\t\t\t\t}").trim();

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        // Inputs:
        when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("disableRollback")).thenReturn("true");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("networkId")).thenReturn("bdc5efe8-404a-409b-85f6-0dcc9eebae30"); // optional
        when(mockExecution.getVariable("networkName")).thenReturn("MNS-25180-L-01-dmz_direct_net_1"); // optional
        when(mockExecution.getVariable("productFamilyId")).thenReturn("a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb");
        when(mockExecution.getVariable("networkModelInfo")).thenReturn("CONTRAIL_EXTERNAL");
        when(mockExecution.getVariable("lcpCloudRegionId")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable("tenantId")).thenReturn("7dd5365547234ee8937416c65507d266");
        when(mockExecution.getVariable("failIfExists")).thenReturn("false");
        when(mockExecution.getVariable("networkModelInfo")).thenReturn(networkModelInfo);
        when(mockExecution.getVariable("sdncVersion")).thenReturn("1702");
        when(mockExecution.getVariable("action")).thenReturn("DELETE");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("MSO-dev-service-type");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("globalId_45678905678");
        when(mockExecution.getVariable("testMessageId")).thenReturn("7df689f9-7b93-430b-9b9e-28140d70cc7ad");

        when(mockExecution.getVariable("so.auth.username")).thenReturn("poBpmn");
        when(mockExecution.getVariable("so.auth.password")).thenReturn("password1$");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.preProcessRequest(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

        // verify variable initialization
        initializeVariables(mockExecution);

        verify(mockExecution).setVariable("action", "DELETE");
        verify(mockExecution).setVariable(Prefix + "networkRequest", expectedVperNetworkRequest);

        verify(mockExecution).setVariable(Prefix + "rollbackEnabled", false);

        verify(mockExecution).setVariable(Prefix + "networkInputs", expectedVper_networkInput);
        verify(mockExecution).setVariable(Prefix + "messageId", "7df689f9-7b93-430b-9b9e-28140d70cc7ad");
        verify(mockExecution).setVariable(Prefix + "source", "VID");

        // Authentications
        verify(mockExecution).setVariable("BasicAuthHeaderValuePO", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");
        verify(mockExecution).setVariable("BasicAuthHeaderValueSDNC", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");

    }

    public void initializeVariables(DelegateExecution mockExecution) {

        verify(mockExecution).setVariable(Prefix + "networkRequest", "");
        verify(mockExecution).setVariable(Prefix + "isSilentSuccess", false);
        verify(mockExecution).setVariable(Prefix + "Success", false);

        verify(mockExecution).setVariable(Prefix + "requestId", "");
        verify(mockExecution).setVariable(Prefix + "source", "");
        verify(mockExecution).setVariable(Prefix + "lcpCloudRegion", "");
        verify(mockExecution).setVariable(Prefix + "networkInputs", "");
        verify(mockExecution).setVariable(Prefix + "tenantId", "");

        verify(mockExecution).setVariable(Prefix + "queryAAIResponse", "");
        verify(mockExecution).setVariable(Prefix + "aaiReturnCode", "");
        verify(mockExecution).setVariable(Prefix + "isAAIGood", false);
        verify(mockExecution).setVariable(Prefix + "isVfRelationshipExist", false);

        // AAI query Cloud Region
        verify(mockExecution).setVariable(Prefix + "queryCloudRegionRequest", "");
        verify(mockExecution).setVariable(Prefix + "queryCloudRegionReturnCode", "");
        verify(mockExecution).setVariable(Prefix + "queryCloudRegionResponse", "");
        verify(mockExecution).setVariable(Prefix + "cloudRegionPo", "");
        verify(mockExecution).setVariable(Prefix + "cloudRegionSdnc", "");

        verify(mockExecution).setVariable(Prefix + "deleteNetworkRequest", "");
        verify(mockExecution).setVariable(Prefix + "deleteNetworkResponse", "");
        verify(mockExecution).setVariable(Prefix + "networkReturnCode", "");
        verify(mockExecution).setVariable(Prefix + "rollbackNetworkRequest", "");

        verify(mockExecution).setVariable(Prefix + "deleteSDNCRequest", "");
        verify(mockExecution).setVariable(Prefix + "deleteSDNCResponse", "");
        verify(mockExecution).setVariable(Prefix + "sdncReturnCode", "");
        verify(mockExecution).setVariable(Prefix + "sdncResponseSuccess", false);

        verify(mockExecution).setVariable(Prefix + "deactivateSDNCRequest", "");
        verify(mockExecution).setVariable(Prefix + "deactivateSDNCResponse", "");
        verify(mockExecution).setVariable(Prefix + "deactivateSdncReturnCode", "");
        verify(mockExecution).setVariable(Prefix + "isSdncDeactivateRollbackNeeded", "");

        verify(mockExecution).setVariable(Prefix + "rollbackDeactivateSDNCRequest", "");
        verify(mockExecution).setVariable(Prefix + "isException", false);

    }

    @Test
    // @Ignore
    public void preProcessRequest_Json_MissingId() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("requestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("isBaseVfModule")).thenReturn(true);
        when(mockExecution.getVariable("recipeTimeout")).thenReturn(0);
        when(mockExecution.getVariable("requestAction")).thenReturn("DELETE");
        // when(mockExecution.getVariable("networkId")).thenReturn("") // missing Id
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("vnfId")).thenReturn("");
        when(mockExecution.getVariable("volumeGroupId")).thenReturn("");
        // when(mockExecution.getVariable("networkId")).thenReturn("")
        when(mockExecution.getVariable("serviceType")).thenReturn("MOG");
        when(mockExecution.getVariable("networkType")).thenReturn("modelName");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(incomingJsonRequest);
        when(mockExecution.getVariable("disableRollback")).thenReturn(true);

        when(mockExecution.getVariable("testMessageId")).thenReturn("7df689f9-7b93-430b-9b9e-28140d70cc7ad");
        when(mockExecution.getVariable(Prefix + "messageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("mso-service-instance-id")).thenReturn("FH/VLXM/003717//SW_INTERNET");
        when(mockExecution.getVariable("so.auth.username")).thenReturn("poBpmn");
        when(mockExecution.getVariable("so.auth.password")).thenReturn("password1$");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.rollback")).thenReturn("true");
        when(mockExecution.getVariable("sdncVersion")).thenReturn("1610");

        // preProcessRequest(DelegateExecution execution)
        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        try {
            DoDeleteNetworkInstance.preProcessRequest(mockExecution);
        } catch (Exception ex) {

        }

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

        // verify variable initialization
        initializeVariables(mockExecution);

        verify(mockExecution).setVariable("action", "DELETE");
        verify(mockExecution).setVariable(Prefix + "networkRequest", expectedNetworkRequestMissingId);
        verify(mockExecution).setVariable(Prefix + "rollbackEnabled", false);

        verify(mockExecution).setVariable(Prefix + "networkInputs", networkInputsMissingId);
        verify(mockExecution).setVariable(Prefix + "messageId", "7df689f9-7b93-430b-9b9e-28140d70cc7ad");
        verify(mockExecution).setVariable(Prefix + "source", "VID");

    }

    @Test
    // @Ignore
    public void preProcessRequest_Json_MissingCloudRegion() {

        String networkModelInfo = ("{\"modelVersionId\": \"sn5256d1-5a33-55df-13ab-12abad84e111\",\n"
                + "                                     \"modelName\": \"CONTRAIL_EXTERNAL\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelType\": \"CONTRAIL_EXTERNAL\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelVersion\": \"1\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelCustomizationId\": \"sn5256d1-5a33-55df-13ab-12abad84e222\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelInvariantId\": \"sn5256d1-5a33-55df-13ab-12abad84e764\"\n"
                + "\t\t\t\t\t\t\t\t\t}").trim();

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("networkModelInfo")).thenReturn(networkModelInfo);
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("requestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("isBaseVfModule")).thenReturn(true);
        when(mockExecution.getVariable("recipeTimeout")).thenReturn(0);
        when(mockExecution.getVariable("requestAction")).thenReturn("DELETE");
        when(mockExecution.getVariable("networkId")).thenReturn("bdc5efe8-404a-409b-85f6-0dcc9eebae30");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("vnfId")).thenReturn("");
        when(mockExecution.getVariable("volumeGroupId")).thenReturn("");
        // when(mockExecution.getVariable("networkId")).thenReturn("")
        when(mockExecution.getVariable("serviceType")).thenReturn("MOG");
        when(mockExecution.getVariable("networkType")).thenReturn("modelName");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(incomingRequestMissingCloudRegion);
        when(mockExecution.getVariable("disableRollback")).thenReturn(true);

        when(mockExecution.getVariable("testMessageId")).thenReturn("7df689f9-7b93-430b-9b9e-28140d70cc7ad");
        when(mockExecution.getVariable(Prefix + "messageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("mso-service-instance-id")).thenReturn("FH/VLXM/003717//SW_INTERNET");
        when(mockExecution.getVariable("so.auth.username")).thenReturn("poBpmn");
        when(mockExecution.getVariable("so.auth.password")).thenReturn("password1$");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.rollback")).thenReturn("true");
        when(mockExecution.getVariable("sdncVersion")).thenReturn("1610");

        // preProcessRequest(DelegateExecution execution)
        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.preProcessRequest(mockExecution);

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

        // verify variable initialization
        initializeVariables(mockExecution);

        verify(mockExecution).setVariable("action", "DELETE");
        verify(mockExecution).setVariable(Prefix + "networkRequest", expectedNetworkRequestMissingCloudRegion);
        verify(mockExecution).setVariable(Prefix + "rollbackEnabled", false);

        verify(mockExecution).setVariable(Prefix + "networkInputs", networkInputsMissingCloudRegion);
        verify(mockExecution).setVariable(Prefix + "messageId", "7df689f9-7b93-430b-9b9e-28140d70cc7ad");
        verify(mockExecution).setVariable(Prefix + "lcpCloudRegion", null);

        verify(mockExecution).setVariable("BasicAuthHeaderValuePO", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");
        verify(mockExecution).setVariable("BasicAuthHeaderValueSDNC", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");

    }

    @Test
    // @Ignore
    public void prepareNetworkRequest() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedVperNetworkRequest);
        when(mockExecution.getVariable(Prefix + "queryAAIResponse")).thenReturn(getQueriedL3Network());
        when(mockExecution.getVariable(Prefix + "cloudRegionPo")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "tenantId")).thenReturn("e81d842d3e8b45c5a59f57cd76af3aaf");

        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("mso.adapters.network.rest.endpoint"))
                .thenReturn("http://localhost:8090/networks/NetworkAdapter");
        when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable(Prefix + "messageId")).thenReturn("messageId_value");
        // when(mockExecution.getVariable("URN_?????")).thenReturn("") // notificationUrl, //TODO - is this coming from
        // URN? What variable/value to use?
        when(mockExecution.getVariable(Prefix + "rollbackEnabled")).thenReturn("true");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");

        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.prepareNetworkRequest(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable("mso.adapters.network.rest.endpoint",
                "http://localhost:8090/networks/NetworkAdapter/bdc5efe8-404a-409b-85f6-0dcc9eebae30");
        // verify(mockExecution).setVariable(Prefix + "deleteNetworkRequest", deleteNetworkRequest)
        verify(mockExecution).setVariable(Prefix + "deleteNetworkRequest", deleteNetworkRESTRequest);

    }

    @Test
    // @Ignore
    public void prepareNetworkRequest_AlaCarte() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedNetworkRequest);
        when(mockExecution.getVariable(Prefix + "queryAAIResponse")).thenReturn(getQueriedL3Network());
        when(mockExecution.getVariable(Prefix + "cloudRegionPo")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "tenantId")).thenReturn("e81d842d3e8b45c5a59f57cd76af3aaf");

        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("mso.adapters.network.rest.endpoint"))
                .thenReturn("http://localhost:8090/networks/NetworkAdapter");
        when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable(Prefix + "messageId")).thenReturn("messageId_value");
        // when(mockExecution.getVariable("URN_?????")).thenReturn("") // notificationUrl, //TODO - is this coming from
        // URN? What variable/value to use?
        when(mockExecution.getVariable(Prefix + "rollbackEnabled")).thenReturn("true");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");

        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.prepareNetworkRequest(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable("mso.adapters.network.rest.endpoint",
                "http://localhost:8090/networks/NetworkAdapter/bdc5efe8-404a-409b-85f6-0dcc9eebae30");
        // verify(mockExecution).setVariable(Prefix + "deleteNetworkRequest", deleteNetworkRequest)
        verify(mockExecution).setVariable("mso-request-id", "88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        verify(mockExecution).setVariable(Prefix + "deleteNetworkRequest", deleteNetworkRESTRequestAlaCarte);

    }

    @Test
    // @Ignore
    public void sendRequestToVnfAdapter() {

        WireMock.reset();
        MockNetworkAdapter(wireMockRule, "bdc5efe8-404a-409b-85f6-0dcc9eebae30", 200,
                "deleteNetworkResponse_Success.xml");

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "deleteNetworkRequest")).thenReturn(deleteNetworkRESTRequest);
        when(mockExecution.getVariable("mso.adapters.network.rest.endpoint"))
                .thenReturn("http://localhost:8090/networks/NetworkAdapter/bdc5efe8-404a-409b-85f6-0dcc9eebae30");
        when(mockExecution.getVariable("BasicAuthHeaderValuePO")).thenReturn("poBpmn:password1$");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");

        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.sendRequestToVnfAdapter(mockExecution);

        verify(mockExecution).setVariable(Prefix + "networkReturnCode", 200);
        // verify(mockExecution).setVariable(Prefix + "deleteNetworkResponse", deleteNetworkResponse_noRollback)

    }

    @Test
    // @Ignore
    public void prepareSDNCRequest() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedNetworkRequest);
        when(mockExecution.getVariable(Prefix + "cloudRegionSdnc")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "queryAAIResponse")).thenReturn(getQueriedL3Network());
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");

        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.prepareSDNCRequest(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "deleteSDNCRequest", deleteSDNCRequest);

    }

    @Test
    // @Ignore
    public void prepareRpcSDNCRequest() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(inputViprSDC_NetworkRequest);
        when(mockExecution.getVariable(Prefix + "cloudRegionSdnc")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56"); // test
                                                                                                             // ONLY
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");

        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.prepareRpcSDNCRequest(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "deleteSDNCRequest", deleteRpcSDNCRequest);

    }

    @Test
    // @Ignore
    public void prepareRpcSDNCActivateRollback() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(inputViprSDC_NetworkRequest);
        when(mockExecution.getVariable(Prefix + "cloudRegionSdnc")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "serviceInstanceId"))
                .thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn("8abc633a-810b-4ca5-8b3a-09511d13a2ce");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56"); // test
                                                                                                             // ONLY
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("GENGSI_siResourceLink")).thenReturn(null);
        when(mockExecution.getVariable(Prefix + "deactivateSDNCResponse"))
                .thenReturn(sdncAdapterWorkflowFormattedResponse);

        // preProcessRequest(DelegateExecution execution)
        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.prepareRpcSDNCDeactivateRollback(mockExecution);

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);
        // verify(mockExecution).setVariable("mso-request-id", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        // verify(mockExecution).setVariable(Prefix + "requestId", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        // verify(mockExecution).setVariable("mso-service-instance-id", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        verify(mockExecution).setVariable(Prefix + "rollbackDeactivateSDNCRequest", sdncAdapaterDeactivateRollback);

    }

    @Test

    public void callRESTQueryAAI_VfRelationshipExist() {

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkInputs")).thenReturn(expectedNetworkRequest);
        when(mockExecution.getVariable(Prefix + "messageId")).thenReturn("e8ebf6a0-f8ea-4dc0-8b99-fe98a87722d6");
        when(mockExecution.getVariable("aai.endpoint")).thenReturn("http://localhost:8090");
        when(mockExecution.getVariable("mso.workflow.default.aai.network.l3-network.uri")).thenReturn("");
        // old:
        // when(mockExecution.getVariable("mso.workflow.DoDeleteNetworkInstance.aai.network.l3-network.uri")).thenReturn("/aai/v8/network/l3-networks/l3-network")
        when(mockExecution.getVariable("mso.workflow.DoDeleteNetworkInstance.aai.l3-network.uri"))
                .thenReturn("/aai/v9/network/l3-networks/l3-network");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.workflow.global.default.aai.namespace"))
                .thenReturn("http://org.openecomp.aai.inventory/");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");
        String networkId = "bdc5efe8-404a-409b-85f6-0dcc9eebae30";
        DoDeleteNetworkInstance doDeleteNetworkInstance = spy(DoDeleteNetworkInstance.class);
        when(doDeleteNetworkInstance.getAAIClient()).thenReturn(client);
        L3Network l3Network = getL3Network();
        Relationship relationship = new Relationship();
        relationship.setRelatedTo("vf-module");
        relationship.setRelatedLink(
                "/aai/v21/network/generic-vnfs/generic-vnf/105df7e5-0b3b-49f7-a837-4864b62827c4/vf-modules/vf-module/d9217058-95a0-49ee-b9a9-949259e89349");
        l3Network.getRelationshipList().getRelationship().add(relationship);
        AAIResourceUri uri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId)).depth(Depth.ALL);
        when(client.get(L3Network.class, uri)).thenReturn(Optional.of(l3Network));
        when(client.get(uri)).thenReturn(new AAIResultWrapper(l3Network));

        doDeleteNetworkInstance.callRESTQueryAAI(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);

        verify(mockExecution).setVariable(Prefix + "aaiReturnCode", 200);
        // verify(mockExecution).setVariable(Prefix + "queryAAIResponse", aaiResponse)
        verify(mockExecution).setVariable(Prefix + "isAAIGood", true);
        verify(mockExecution).setVariable(Prefix + "isVfRelationshipExist", true);

    }

    @Test
    // @Ignore
    public void callRESTQueryAAI_200() {

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkInputs")).thenReturn(expectedNetworkRequest);
        when(mockExecution.getVariable(Prefix + "messageId")).thenReturn("e8ebf6a0-f8ea-4dc0-8b99-fe98a87722d6");
        when(mockExecution.getVariable("aai.endpoint")).thenReturn("http://localhost:8090");
        when(mockExecution.getVariable("mso.workflow.default.aai.network.l3-network.uri")).thenReturn("");
        when(mockExecution.getVariable("mso.workflow.doDeleteNetworkInstance.aai.l3-network.uri"))
                .thenReturn("/aai/v9/network/l3-networks/l3-network");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.workflow.global.default.aai.namespace"))
                .thenReturn("http://org.openecomp.aai.inventory/");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");
        when(mockExecution.getVariable(Prefix + "lcpCloudRegion")).thenReturn(null);
        String networkId = "bdc5efe8-404a-409b-85f6-0dcc9eebae30";
        DoDeleteNetworkInstance doDeleteNetworkInstance = spy(DoDeleteNetworkInstance.class);
        when(doDeleteNetworkInstance.getAAIClient()).thenReturn(client);
        L3Network l3Network = getL3Network();
        AAIResourceUri uri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId)).depth(Depth.ALL);
        when(client.get(L3Network.class, uri)).thenReturn(Optional.of(l3Network));
        when(client.get(uri)).thenReturn(new AAIResultWrapper(l3Network));
        doDeleteNetworkInstance.callRESTQueryAAI(mockExecution);

        verify(mockExecution, atLeast(1)).setVariable("prefix", Prefix);

        verify(mockExecution).setVariable(Prefix + "aaiReturnCode", 200);
        verify(mockExecution).setVariable(Prefix + "isAAIGood", true);
        verify(mockExecution).setVariable(Prefix + "queryAAIResponse", l3Network);
    }

    @Test
    // @Ignore
    public void callRESTQueryAAI_CloudRegionRelation() {

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkInputs")).thenReturn(expectedNetworkRequest);
        when(mockExecution.getVariable(Prefix + "messageId")).thenReturn("e8ebf6a0-f8ea-4dc0-8b99-fe98a87722d6");
        when(mockExecution.getVariable("aai.endpoint")).thenReturn("http://localhost:8090");
        when(mockExecution.getVariable("mso.workflow.default.aai.network.l3-network.uri")).thenReturn("");
        when(mockExecution.getVariable("mso.workflow.doDeleteNetworkInstance.aai.l3-network.uri"))
                .thenReturn("/aai/v9/network/l3-networks/l3-network");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.workflow.global.default.aai.namespace"))
                .thenReturn("http://org.openecomp.aai.inventory/");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");
        when(mockExecution.getVariable(Prefix + "lcpCloudRegion")).thenReturn(null);
        String networkId = "bdc5efe8-404a-409b-85f6-0dcc9eebae30";
        DoDeleteNetworkInstance doDeleteNetworkInstance = spy(DoDeleteNetworkInstance.class);
        when(doDeleteNetworkInstance.getAAIClient()).thenReturn(client);
        L3Network l3Network = new L3Network();
        RelationshipList relationshipList = new RelationshipList();
        Relationship relationship = new Relationship();
        relationship.setRelatedTo("cloud-region");
        relationship.setRelatedLink("http://localhost:18080/cloud-regions/cloud-region/"
                + Defaults.CLOUD_OWNER.toString() + "/lcpCloudRegion/");
        relationshipList.getRelationship().add(relationship);
        l3Network.setRelationshipList(relationshipList);
        AAIResourceUri uri =
                AAIUriFactory.createResourceUri(AAIFluentTypeBuilder.network().l3Network(networkId)).depth(Depth.ALL);
        when(client.get(L3Network.class, uri)).thenReturn(Optional.of(l3Network));
        when(client.get(uri)).thenReturn(new AAIResultWrapper(l3Network));
        doDeleteNetworkInstance.callRESTQueryAAI(mockExecution);

        verify(mockExecution, atLeast(1)).setVariable("prefix", Prefix);

        verify(mockExecution).setVariable(Prefix + "aaiReturnCode", 200);
        verify(mockExecution).setVariable(Prefix + "isAAIGood", true);
        verify(mockExecution).setVariable(Prefix + "queryAAIResponse", l3Network);
    }

    private L3Network getQueriedL3Network() {
        L3Network l3Network = new L3Network();
        l3Network.setNetworkId("bdc5efe8-404a-409b-85f6-0dcc9eebae30");
        l3Network.setNetworkName("HSL_direct_net_2");
        l3Network.setNetworkType("CONTRAIL_BASIC");
        l3Network.setHeatStackId("HSL_direct_net_2/57594a56-1c92-4a38-9caa-641c1fa3d4b6");
        return l3Network;
    }

    private L3Network getL3Network() {
        L3Network l3Network = new L3Network();
        RelationshipList relationshipList = new RelationshipList();
        Relationship relationship = new Relationship();
        relationship.setRelatedTo("cloud-region");
        relationship.setRelatedLink("http://localhost:18080/cloud-regions/cloud-region/"
                + Defaults.CLOUD_OWNER.toString() + "/lcpCloudRegion/");
        relationshipList.getRelationship().add(relationship);
        relationship.setRelatedTo("tenant");
        relationship.setRelatedLink("http://localhost:18080/cloud-regions/cloud-region/"
                + Defaults.CLOUD_OWNER.toString() + "/lcpCloudRegion/tenants/tenant/tenantId/");
        relationshipList.getRelationship().add(relationship);

        l3Network.setRelationshipList(relationshipList);
        return l3Network;
    }

    @Test
    public void callRESTQueryAAICloudRegion30_200() {

        WireMock.reset();

        useAaiEnvironment();
        MockGetNetworkCloudRegion(wireMockRule, "DeleteNetworkV2/cloudRegion30_AAIResponse_Success.xml", "RDM2WAGPLCP");

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("prefix")).thenReturn(Prefix);
        when(mockExecution.getVariable(Prefix + "networkInputs")).thenReturn(expectedNetworkRequest);
        when(mockExecution.getVariable(Prefix + "lcpCloudRegion")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable("aai.endpoint")).thenReturn("http://localhost:8090");
        // old:
        // when(mockExecution.getVariable("mso.workflow.default.aai.cloud-infrastructure.cloud-region.uri")).thenReturn("/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner")
        when(mockExecution.getVariable("mso.workflow.global.default.aai.version")).thenReturn("8");
        when(mockExecution.getVariable("mso.workflow.default.aai.v8.cloud-region.uri"))
                .thenReturn("/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.workflow.global.default.aai.namespace"))
                .thenReturn("http://org.openecomp.aai.inventory/");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.callRESTQueryAAICloudRegion(mockExecution);

        verify(mockExecution, atLeast(1)).setVariable("prefix", Prefix);
        verify(mockExecution, atLeast(2)).setVariable(Prefix + "queryCloudRegionReturnCode", "200");

    }

    @Test
    // @Ignore
    public void callRESTQueryAAICloudRegion_NotFound() {

        WireMock.reset();

        useAaiEnvironment();
        MockGetNetworkCloudRegion_404(wireMockRule, "MDTWNJ21");

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("prefix")).thenReturn(Prefix);
        when(mockExecution.getVariable(Prefix + "networkInputs")).thenReturn(vnfRequestCloudRegionNotFound);
        when(mockExecution.getVariable(Prefix + "lcpCloudRegion")).thenReturn("MDTWNJ21");
        when(mockExecution.getVariable("aai.endpoint")).thenReturn("http://localhost:8090");
        // old:
        // when(mockExecution.getVariable("mso.workflow.default.aai.cloud-infrastructure.cloud-region.uri")).thenReturn("/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner")
        when(mockExecution.getVariable("mso.workflow.global.default.aai.version")).thenReturn("8");
        when(mockExecution.getVariable("mso.workflow.default.aai.v8.cloud-region.uri"))
                .thenReturn("/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.workflow.global.default.aai.namespace"))
                .thenReturn("http://org.openecomp.aai.inventory/");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        // preProcessRequest(DelegateExecution execution)
        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.callRESTQueryAAICloudRegion(mockExecution);

        verify(mockExecution, atLeast(1)).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "cloudRegionPo", "MDTWNJ21");
        verify(mockExecution).setVariable(Prefix + "cloudRegionSdnc", "AAIAIC25");

    }

    @Test
    // @Ignore
    public void callRESTQueryAAICloudRegion25_200() {

        WireMock.reset();

        useAaiEnvironment();
        MockGetNetworkCloudRegion(wireMockRule, "DeleteNetworkV2/cloudRegion25_AAIResponse_Success.xml", "RDM2WAGPLCP");

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("prefix")).thenReturn(Prefix);
        when(mockExecution.getVariable(Prefix + "networkInputs")).thenReturn(expectedNetworkRequest);
        when(mockExecution.getVariable(Prefix + "lcpCloudRegion")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable("aai.endpoint")).thenReturn("http://localhost:8090");
        // old:
        // when(mockExecution.getVariable("mso.workflow.default.aai.cloud-infrastructure.cloud-region.uri")).thenReturn("/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner")
        when(mockExecution.getVariable("mso.workflow.global.default.aai.version")).thenReturn("8");
        when(mockExecution.getVariable("mso.workflow.default.aai.v8.cloud-region.uri"))
                .thenReturn("/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner");
        //
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.workflow.global.default.aai.namespace"))
                .thenReturn("http://org.openecomp.aai.inventory/");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        // preProcessRequest(DelegateExecution execution)
        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.callRESTQueryAAICloudRegion(mockExecution);

        verify(mockExecution, atLeast(1)).setVariable("prefix", Prefix);
        verify(mockExecution, atLeast(2)).setVariable(Prefix + "queryCloudRegionReturnCode", "200");

    }

    @Test
    // @Ignore
    public void validateSDNCResponse_200() {
        ExecutionEntity execution = setupMock();
        when(execution.getVariable("prefix")).thenReturn(Prefix);
        when(execution.getVariable(Prefix + "deleteSDNCResponse")).thenReturn(sdncAdapterWorkflowResponse);
        when(execution.getVariable(Prefix + "sdncResponseSuccess")).thenReturn(true);
        when(execution.getVariable("SDNCA_SuccessIndicator")).thenReturn(true);

        new DoDeleteNetworkInstance().validateSDNCResponse(execution);

        verify(execution).setVariable(Prefix + "sdncResponseSuccess", true);
        verify(execution).setVariable(Prefix + "isSdncRollbackNeeded", true);
        verify(execution).setVariable(Prefix + "isPONR", true);
    }

    @Test
    // @Ignore
    public void validateSDNCResponse_404() {

        WorkflowException workflowException = new WorkflowException("DoCreateNetworkInstance", 2500,
                "Received error from SNDC Adapter: HTTP Status 404.");

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "sdncReturnCode")).thenReturn("404");
        when(mockExecution.getVariable("SDNCA_SuccessIndicator")).thenReturn(false);
        when(mockExecution.getVariable("WorkflowException")).thenReturn(workflowException);

        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        try {
            DoDeleteNetworkInstance.validateSDNCResponse(mockExecution);
        } catch (Exception ex) {

        }

    }

    @Test
    // @Ignore
    public void validateRpcSDNCDeactivateResponse() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "deactivateSDNCResponse")).thenReturn(sdncAdapterWorkflowResponse);
        when(mockExecution.getVariable("prefix")).thenReturn(Prefix + "");
        when(mockExecution.getVariable("SDNCA_SuccessIndicator")).thenReturn(true);
        when(mockExecution.getVariable(Prefix + "deactivateSDNCReturnCode")).thenReturn("200");

        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        try {
            DoDeleteNetworkInstance.validateRpcSDNCDeactivateResponse(mockExecution);
            verify(mockExecution).setVariable(Prefix + "isSdncDeactivateRollbackNeeded", true);

        } catch (Exception ex) {

        }
        // MockitoDebuggerImpl debugger = new MockitoDebuggerImpl()
        // debugger.printInvocations(mockExecution)

        // verify(mockExecution).setVariable(Prefix + "isSdncRollbackNeeded", true)

    }

    @Test
    @Ignore
    public void postProcessResponse() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "source")).thenReturn("PORTAL");
        when(mockExecution.getVariable(Prefix + "isException")).thenReturn(false);

        // postProcessResponse(DelegateExecution execution)
        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.postProcessResponse(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "Success", true);

    }

    @Test
    // @Ignore
    public void prepareRollbackData() {

        WorkflowException workflowException = new WorkflowException("DoCreateNetworkInstance", 2500,
                "Received error from Network Adapter: JBWEB000065: HTTP Status 500.");

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "rollbackNetworkRequest")).thenReturn(deleteRollbackNetworkRequest);
        // when(mockExecution.getVariable(Prefix + "rollbackNetworkRequest")).thenReturn(null)
        // when(mockExecution.getVariable(Prefix + "rollbackNetworkRequest")).thenReturn("")
        when(mockExecution.getVariable(Prefix + "rollbackDeactivateSDNCRequest"))
                .thenReturn(sdncAdapaterDeactivateRollback);
        when(mockExecution.getVariable("WorkflowException")).thenReturn(workflowException);

        // preProcessRequest(DelegateExecution execution)
        DoDeleteNetworkInstance DoDeleteNetworkInstance = new DoDeleteNetworkInstance();
        DoDeleteNetworkInstance.prepareRollbackData(mockExecution);

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

    }

    private ExecutionEntity setupMock() {

        ProcessDefinition mockProcessDefinition = mock(ProcessDefinition.class);
        when(mockProcessDefinition.getKey()).thenReturn("DoDeleteNetworkInstance");
        RepositoryService mockRepositoryService = mock(RepositoryService.class);
        when(mockRepositoryService.getProcessDefinition(null)).thenReturn(mockProcessDefinition);
        when(mockProcessDefinition.getKey()).thenReturn("DoDeleteNetworkInstance");
        when(mockProcessDefinition.getId()).thenReturn("100");
        ProcessEngineServices mockProcessEngineServices = mock(ProcessEngineServices.class);
        when(mockProcessEngineServices.getRepositoryService()).thenReturn(mockRepositoryService);

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables

        when(mockExecution.getId()).thenReturn("100");
        when(mockExecution.getProcessDefinitionId()).thenReturn("DoDeleteNetworkInstance");
        when(mockExecution.getProcessInstanceId()).thenReturn("DoDeleteNetworkInstance");
        when(mockExecution.getProcessEngineServices()).thenReturn(mockProcessEngineServices);
        when(mockExecution.getProcessEngineServices().getRepositoryService()
                .getProcessDefinition(mockExecution.getProcessDefinitionId())).thenReturn(mockProcessDefinition);

        return mockExecution;

    }

}
