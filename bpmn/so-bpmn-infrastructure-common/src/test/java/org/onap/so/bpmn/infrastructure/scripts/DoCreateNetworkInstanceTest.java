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
import java.util.Map;
import static org.mockito.Mockito.*;
import static org.onap.so.bpmn.mock.StubResponseAAI.MockGetNetworkCloudRegion;
import static org.onap.so.bpmn.mock.StubResponseAAI.MockGetNetworkCloudRegion_404;
import org.camunda.bpm.engine.ProcessEngineServices;
import org.camunda.bpm.engine.RepositoryService;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.camunda.bpm.engine.repository.ProcessDefinition;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.aai.domain.yang.L3Network;
import org.onap.aai.domain.yang.L3Networks;
import org.onap.aai.domain.yang.NetworkPolicy;
import org.onap.aai.domain.yang.RouteTableReference;
import org.onap.aai.domain.yang.Subnet;
import org.onap.aai.domain.yang.VpnBinding;
import org.onap.aaiclient.client.aai.entities.AAIResultWrapper;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatcher;
import org.mockito.MockedConstruction;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.onap.so.bpmn.mock.FileUtil;
import org.onap.so.bpmn.common.scripts.MsoUtils;
import org.onap.so.bpmn.core.UrnPropertiesReader;
import org.onap.so.bpmn.core.WorkflowException;
import org.springframework.mock.env.MockEnvironment;
import org.onap.aaiclient.client.aai.AAIResourcesClient;
import org.onap.aaiclient.client.aai.entities.uri.AAIResourceUri;
import org.onap.aaiclient.client.aai.entities.uri.AAIBaseResourceUri;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.junit.WireMockRule;
import org.apache.commons.lang3.*;
import jakarta.ws.rs.NotFoundException;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.annotation.XmlSchema;
import javax.xml.transform.stream.StreamSource;

@RunWith(MockitoJUnitRunner.Silent.class)
public class DoCreateNetworkInstanceTest {

    @Rule
    public WireMockRule wireMockRule = new WireMockRule(8090);

    MsoUtils utils = new MsoUtils();
    String Prefix = "CRENWKI_";

    // ---- Start XML Zone ----
    String xmlIncomingRequest =
            ("<rest:payload contentType=\"text/xml\" xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\">\n"
                    + "      <network-request xmlns:vnfreq=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "         <request-info>\n"
                    + "            <request-id>1ef47428-cade-45bd-a103-0751e8b2deb0</request-id>\n"
                    + "            <action>CREATE</action>\n" + "            <source>PORTAL</source>\n"
                    + "         </request-info>\n" + "         <network-inputs>\n"
                    + "            <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
                    + "            <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "            <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "            <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "            <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "            <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
                    + "\t\t\t<physicalNetworkName>dvs-slcp3-01</physicalNetworkName>\n" + "\t\t\t<vlans>3008</vlans>\n"
                    + "            <service-instance-id>MNS-25180-L-01-dmz_direct_net_1</service-instance-id>\n"
                    + "\t        <backout-on-failure>true</backout-on-failure>\n" + "         </network-inputs>\n"
                    + "         <network-params>\n" + "            <param xmlns=\"\" name=\"shared\">1</param>\n"
                    + "            <param xmlns=\"\" name=\"external\">0</param>\n" + "         </network-params>\n"
                    + "      </network-request>\n" + "   </rest:payload>");

    String expectedXMLNetworkRequest =
            ("<rest:payload xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "              xmlns:vnfreq=\"http://org.onap/so/infra/vnf-request/v1\"\n"
                    + "              contentType=\"text/xml\">\n" + "   <network-request>\n" + "      <request-info>\n"
                    + "         <request-id>1ef47428-cade-45bd-a103-0751e8b2deb0</request-id>\n"
                    + "         <action>CREATE</action>\n" + "         <source>PORTAL</source>\n"
                    + "      </request-info>\n" + "      <network-inputs>\n"
                    + "         <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "         <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
                    + "         <physicalNetworkName>dvs-slcp3-01</physicalNetworkName>\n"
                    + "         <vlans>3008</vlans>\n"
                    + "         <service-instance-id>MNS-25180-L-01-dmz_direct_net_1</service-instance-id>\n"
                    + "         <backout-on-failure>true</backout-on-failure>\n" + "      </network-inputs>\n"
                    + "      <network-params>\n" + "         <param name=\"shared\">1</param>\n"
                    + "         <param name=\"external\">0</param>\n" + "      </network-params>\n"
                    + "   </network-request>\n" + "</rest:payload>");

    String expectedXMLNetworkInputs =
            ("<network-inputs>\n" + "   <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
                    + "   <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "   <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "   <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "   <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
                    + "   <physicalNetworkName>dvs-slcp3-01</physicalNetworkName>\n" + "   <vlans>3008</vlans>\n"
                    + "   <service-instance-id>MNS-25180-L-01-dmz_direct_net_1</service-instance-id>\n"
                    + "   <backout-on-failure>true</backout-on-failure>\n" + "</network-inputs>");

    String networkXMLOutputs = "";

    // ---- End XML Zone ----

    // ---- Start JSON Zone ----
    // JSON format Input
    String jsonIncomingRequest = ("{ \"requestDetails\": {\n" + "\t      \"modelInfo\": {\n"
            + "\t\t\t\"modelType\": \"network\",\n"
            + "  \t\t\t\"modelCustomizationId\": \"f21df226-8093-48c3-be7e-0408fcda0422\",\n"
            + "  \t\t\t\"modelName\": \"CONTRAIL_EXTERNAL\",\n" + "  \t\t\t\"modelVersion\": \"1.0\"\n" + "\t\t  },\n"
            + "\t\t  \"cloudConfiguration\": {\n" + "  \t\t\t\"lcpCloudRegionId\": \"RDM2WAGPLCP\",\n"
            + "  \t\t\t\"tenantId\": \"7dd5365547234ee8937416c65507d266\"\n" + "\t\t  },\n"
            + "\t\t  \"requestInfo\": {\n" + "  \t\t\t\"instanceName\": \"MNS-25180-L-01-dmz_direct_net_1\",\n"
            + "  \t\t\t\"source\": \"VID\",\n" + "  \t\t\t\"callbackUrl\": \"\",\n"
            + "            \"suppressRollback\": true,\n"
            + "\t        \"productFamilyId\": \"a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb\"\n" + "\t\t  },\n"
            + "\t\t  \"relatedInstanceList\": [\n" + "\t\t  \t{\n" + "    \t  \t\t\"relatedInstance\": {\n"
            + "       \t\t\t\t\"instanceId\": \"f70e927b-6087-4974-9ef8-c5e4d5847ca4\",\n"
            + "       \t\t\t\t\"modelInfo\": {\n" + "          \t\t\t\t\"modelType\": \"serviceT\",\n"
            + "          \t\t\t\t\"modelId\": \"modelI\",\n"
            + "          \t\t\t\t\"modelNameVersionId\": \"modelNameVersionI\",\n"
            + "          \t\t\t\t\"modelName\": \"modleNam\",\n" + "          \t\t\t\t\"modelVersion\": \"1\"\n"
            + "       \t  \t\t\t}\n" + "        \t\t}\n" + "     \t\t}\n" + "\t\t  ],\n"
            + "\t\t  \"requestParameters\": {\n" + "  \t\t\t\"userParams\": [\n" + "               {\n"
            + "\t\t\t\t \"name\": \"someUserParam1\",\n" + "\t\t\t\t \"value\": \"someValue1\"\n" + "\t\t\t   }\n"
            + "            ]\n" + "\t\t  }\n" + "  }}");

    String expectedJSONNetworkRequest = ("<network-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <request-info>\n" + "      <request-id>null</request-id>\n" + "      <action>CREATE</action>\n"
            + "      <source>VID</source>\n"
            + "      <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
            + "   </request-info>\n" + "   <network-inputs>\n" + "      <network-id>networkId</network-id>\n"
            + "      <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
            + "      <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "      <modelCustomizationId>f21df226-8093-48c3-be7e-0408fcda0422</modelCustomizationId>\n"
            + "      <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "      <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
            + "      <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "      <backout-on-failure>false</backout-on-failure>\n" + "      <sdncVersion>1610</sdncVersion>\n"
            + "   </network-inputs>\n" + "   <network-params>\n"
            + "      <param name=\"some_user_param1\">someValue1</param>\n" + "   </network-params>\n"
            + "</network-request>");

    String expectedJSONNetworkInputs =
            ("<network-inputs xmlns=\"http://www.w3.org/2001/XMLSchema\">\n" + "   <network-id>networkId</network-id>\n"
                    + "   <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "   <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "   <modelCustomizationId>f21df226-8093-48c3-be7e-0408fcda0422</modelCustomizationId>\n"
                    + "   <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "   <tenant-id>7dd5365547234ee8937416c65507d266</tenant-id>\n"
                    + "   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "   <backout-on-failure>false</backout-on-failure>\n" + "   <sdncVersion>1610</sdncVersion>\n"
                    + "</network-inputs>");

    String networkJSONOutputs = ("<network-outputs>\n" + "\t                   <network-id>networkId</network-id>\n"
            + "\t                   <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
            + "\t                 </network-outputs>");

    // ---- End JSON Zone ----

    // ---- Start vPIR Zone ----
    // expectedNetworkRequest
    String expectedvIPRNetworkRequest = ("<network-request xmlns=\"http://www.w3.org/2001/XMLSchema\">\n"
            + "   <request-info>\n" + "      <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
            + "      <action>CREATE</action>\n" + "      <source>VID</source>\n"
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
            + "      </networkModelInfo>\n" + "      <serviceModelInfo>\n"
            + "         <modelName>HNGW Protected OAM</modelName>\n"
            + "         <modelUuid>36a3a8ea-49a6-4ac8-b06c-89a54544b9b6</modelUuid>\n"
            + "         <modelInvariantUuid>fcc85cb0-ad74-45d7-a5a1-17c8744fdb71</modelInvariantUuid>\n"
            + "         <modelVersion>1.0</modelVersion>\n" + "         <modelCustomizationUuid/>\n"
            + "      </serviceModelInfo>\n" + "      <sdncVersion>1702</sdncVersion>\n" + "   </network-inputs>\n"
            + "   <network-params/>\n" + "</network-request>");

    String expectedvIPRNetworkInputs =
            ("<network-inputs xmlns=\"http://www.w3.org/2001/XMLSchema\">\n" + "   <network-id>networkId</network-id>\n"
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
                    + "   </networkModelInfo>\n" + "   <serviceModelInfo>\n"
                    + "      <modelName>HNGW Protected OAM</modelName>\n"
                    + "      <modelUuid>36a3a8ea-49a6-4ac8-b06c-89a54544b9b6</modelUuid>\n"
                    + "      <modelInvariantUuid>fcc85cb0-ad74-45d7-a5a1-17c8744fdb71</modelInvariantUuid>\n"
                    + "      <modelVersion>1.0</modelVersion>\n" + "      <modelCustomizationUuid/>\n"
                    + "   </serviceModelInfo>\n" + "   <sdncVersion>1702</sdncVersion>\n" + "</network-inputs>");

    String networkvIPROutputs = ("<network-outputs>\n" + "\t                   <network-id>networkId</network-id>\n"
            + "\t                   <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
            + "\t                 </network-outputs>");

    // ---- End vPIR Zone ----

    String vnfRequestFakeRegion = ("<vnfreq:network-request xmlns:vnfreq=\"http://org.onap/so/infra/vnf-request/v1\">\n"
            + "   <vnfreq:request-info>\n"
            + "      <vnfreq:request-id>1ef47428-cade-45bd-a103-0751e8b2deb0</vnfreq:request-id>\n"
            + "      <vnfreq:action>CREATE</vnfreq:action>\n" + "      <vnfreq:source>PORTAL</vnfreq:source>\n"
            + "   </vnfreq:request-info>\n" + "   <vnfreq:network-inputs>\n"
            + "      <vnfreq:network-name>MNS-25180-L-01-dmz_direct_net_1</vnfreq:network-name>\n"
            + "      <vnfreq:network-type>CONTRAIL_EXTERNAL</vnfreq:network-type>\n"
            + "      <subscriptionServiceType>MSO-dev-service-type</subscriptionServiceType>\n"
            + "      <vnfreq:service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</vnfreq:service-id>\n"
            + "      <vnfreq:aic-cloud-region>MDTWNJ21</vnfreq:aic-cloud-region>\n"
            + "      <vnfreq:tenant-id>7dd5365547234ee8937416c65507d266</vnfreq:tenant-id>\n"
            + "   </vnfreq:network-inputs>\n" + "   <vnfreq:network-params>\n"
            + "      <param name=\"shared\">1</param>\n" + "      <param name=\"external\">0</param>\n"
            + "   </vnfreq:network-params>\n" + "</vnfreq:network-request>");

    // expectedNetworkRequest
    String expectedNetworkRequest_Outputs =
            ("<vnfreq:network-request xmlns:vnfreq=\"http://org.onap/so/infra/vnf-request/v1\">\n"
                    + "   <vnfreq:request-info>\n"
                    + "      <vnfreq:request-id>1ef47428-cade-45bd-a103-0751e8b2deb0</vnfreq:request-id>\n"
                    + "      <vnfreq:action>CREATE</vnfreq:action>\n" + "      <vnfreq:source>PORTAL</vnfreq:source>\n"
                    + "   </vnfreq:request-info>\n" + "   <vnfreq:network-inputs>\n"
                    + "      <vnfreq:network-name>MNS-25180-L-01-dmz_direct_net_1</vnfreq:network-name>\n"
                    + "      <vnfreq:network-type>CONTRAIL_EXTERNAL</vnfreq:network-type>\n"
                    + "      <subscriptionServiceType>MSO-dev-service-type</subscriptionServiceType>\n"
                    + "      <vnfreq:service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</vnfreq:service-id>\n"
                    + "      <vnfreq:aic-cloud-region>RDM2WAGPLCP</vnfreq:aic-cloud-region>\n"
                    + "      <vnfreq:tenant-id>7dd5365547234ee8937416c65507d266</vnfreq:tenant-id>\n"
                    + "   </vnfreq:network-inputs>\n" + "   <vnfreq:network-outputs>\n"
                    + "      <vnfreq:network-name>MNS-25180-L-01-dmz_direct_net_1</vnfreq:network-name>\n"
                    + "      <vnfreq:network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</vnfreq:network-id>\n"
                    + "   </vnfreq:network-outputs>\n" + "   <vnfreq:network-params>\n"
                    + "      <param name=\"shared\">1</param>\n" + "      <param name=\"external\">0</param>\n"
                    + "   </vnfreq:network-params>\n" + "</vnfreq:network-request>");

    // expectedNetworkRequest
    String networkInputs_404 = ("<network-inputs  xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
            + "\t\t      <network-name>myOwn_Network</network-name>\n"
            + "\t\t      <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "\t\t      <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "\t\t      <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "\t\t      <tenant-id>e81d842d3e8b45c5a59f57cd76af3aaf</tenant-id>\n" + "\t\t   </network-inputs>");

    String networkInputs = ("<network-inputs xmlns=\"http://org.onap/so/infra/vnf-request/v1\">\n"
            + "   <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "   <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
            + "   <network-type>CONTRAIL_EXTERNAL</network-type>\n"
            + "   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "   <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
            + "   <tenant-id>e81d842d3e8b45c5a59f57cd76af3aaf</tenant-id>\n" + "</network-inputs>");

    String queryAAIResponse =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "                   statusCode=\"200\">\n" + "   <rest:headers>\n"
                    + "      <rest:header name=\"Transfer-Encoding\" value=\"chunked\"/>\n"
                    + "      <rest:header name=\"Date\" value=\"Thu,10 Mar 2016 00:01:18 GMT\"/>\n"
                    + "      <rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
                    + "      <rest:header name=\"X-AAI-TXID\" value=\"mtcnjv9aaas03-20160310-00:01:18:502-132671\"/>\n"
                    + "      <rest:header name=\"Content-Type\" value=\"application/xml\"/>\n"
                    + "      <rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
                    + "      <rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "   </rest:headers>\n"
                    + "   <rest:payload contentType=\"text/xml\">\n"
                    + "      <l3-network xmlns=\"http://org.openecomp.aai.inventory/v3\">\n"
                    + "         <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
                    + "         <network-name>HSL_direct_net_2</network-name>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <network-role>dmz_direct</network-role>\n"
                    + "         <network-technology>contrail</network-technology>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <network-role-instance>0</network-role-instance>\n"
                    + "         <orchestration-status>pending-create</orchestration-status>\n" + "         <subnets>\n"
                    + "            <subnet>\n"
                    + "               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "               <cidr-mask>24</cidr-mask>\n" + "               <ip-version>4</ip-version>\n"
                    + "               <orchestration-status>pending-create</orchestration-status>\n"
                    + "               <dhcp-enabled>true</dhcp-enabled>\n" + "               <relationship-list/>\n"
                    + "            </subnet>\n" + "         </subnets>\n" + "         <relationship-list>\n"
                    + "            <relationship>\n" + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>85f015d0-2e32-4c30-96d2-87a1a27f8017</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>c980a6ef-3b88-49f0-9751-dbad8608d0a6</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>tenant</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/7dd5365547234ee8937416c65507d266/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "                  <relationship-value>7dd5365547234ee8937416c65507d266</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "         </relationship-list>\n" + "      </l3-network>\n" + "   </rest:payload>\n"
                    + "</rest:RESTResponse>");

    String queryIdAIIResponse =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "                   statusCode=\"200\">\n" + "   <rest:headers>\n"
                    + "      <rest:header name=\"Transfer-Encoding\" value=\"chunked\"/>\n"
                    + "      <rest:header name=\"Date\" value=\"Thu,10 Mar 2016 00:01:18 GMT\"/>\n"
                    + "      <rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
                    + "      <rest:header name=\"X-AAI-TXID\" value=\"mtcnjv9aaas03-20160310-00:01:18:502-132671\"/>\n"
                    + "      <rest:header name=\"Content-Type\" value=\"application/xml\"/>\n"
                    + "      <rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
                    + "      <rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "   </rest:headers>\n"
                    + "   <rest:payload contentType=\"text/xml\">\n"
                    + "      <l3-network xmlns=\"http://org.openecomp.aai.inventory/v6\">\n"
                    + "         <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <network-role>dmz_direct</network-role>\n"
                    + "         <network-technology>Contrail</network-technology>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <network-role-instance>0</network-role-instance>\n"
                    + "\t\t <resource-version>l3-version</resource-version>\n"
                    + "         <orchestration-status>pending-create</orchestration-status>\n"
                    + "\t  \t <physical-network-name>networkName</physical-network-name>\n"
                    + "\t     <is-provider-network>false</is-provider-network>\n"
                    + "\t  \t <is-shared-network>true</is-shared-network>\n"
                    + "\t  \t <is-external-network>false</is-external-network>\n" + "         <subnets>\n"
                    + "            <subnet>\n"
                    + "               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "               <cidr-mask>24</cidr-mask>\n" + "               <ip-version>4</ip-version>\n"
                    + "               <orchestration-status>pending-create</orchestration-status>\n"
                    + "               <dhcp-enabled>true</dhcp-enabled>\n"
                    + "\t  \t\t   <subnet-name>subnetName</subnet-name>\n"
                    + "\t  \t\t   <subnet-role>ECOMP</subnet-role>\n"
                    + "\t  \t\t   <ip-assignment-direction>true</ip-assignment-direction>\n"
                    + "\t  \t\t   <host-routes>\n" + "                 <host-route>\n"
                    + "                   <host-route-id>string</host-route-id>\n"
                    + "                   <route-prefix>192.10.16.0/24</route-prefix>\n"
                    + "                   <next-hop>192.10.16.100/24</next-hop>\n"
                    + "                   <next-hop-type>ip-address</next-hop-type>\n"
                    + "\t  \t\t\t   <resource-version>1505857301954</resource-version>\n"
                    + "                 </host-route>\n" + "                 <host-route>\n"
                    + "                  <host-route-id>string</host-route-id>\n"
                    + "                  <route-prefix>192.110.17.0/24</route-prefix>\n"
                    + "                  <next-hop>192.110.17.110/24</next-hop>\n"
                    + "                  <next-hop-type>ip-address</next-hop-type>\n"
                    + "\t  \t\t\t  <resource-version>1505857301954</resource-version>\n"
                    + "                 </host-route>\n" + "               </host-routes>\n"
                    + "               <relationship-list/>\n" + "            </subnet>\n" + "            <subnet>\n"
                    + "               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "               <cidr-mask>24</cidr-mask>\n" + "               <ip-version>4</ip-version>\n"
                    + "               <orchestration-status>pending-create</orchestration-status>\n"
                    + "               <dhcp-enabled>true</dhcp-enabled>\n"
                    + "\t  \t\t   <subnet-name>subnetName</subnet-name>\n"
                    + "\t  \t\t   <ip-assignment-direction>true</ip-assignment-direction>\n"
                    + "\t  \t\t   <host-routes>\n" + "                 <host-route>\n"
                    + "                   <host-route-id>string</host-route-id>\n"
                    + "                   <route-prefix>192.10.16.0/24</route-prefix>\n"
                    + "                   <next-hop>192.10.16.100/24</next-hop>\n"
                    + "                   <next-hop-type>ip-address</next-hop-type>\n"
                    + "\t  \t\t\t  <resource-version>1505857301954</resource-version>\n"
                    + "                 </host-route>\n" + "               </host-routes>\n"
                    + "               <relationship-list/>\n" + "            </subnet>\n" + "         </subnets>\n"
                    + "\t  \t <segmentation-assignments>\n" + "\t  \t \t<segmentation-assignment>\n"
                    + "\t  \t\t<segmentation-id>414</segmentation-id>\n"
                    + "\t  \t\t<resource-version>4132176</resource-version>\n" + "\t  \t \t</segmentation-assignment>\n"
                    + "\t  \t \t<segmentation-assignment>\n" + "\t  \t\t<segmentation-id>415</segmentation-id>\n"
                    + "\t  \t\t<resource-version>4132176</resource-version>\n" + "\t  \t \t</segmentation-assignment>\n"
                    + "\t  \t </segmentation-assignments>\n" + "\t\t <ctag-assignments>\n"
                    + "\t\t\t <ctag-assignment>\n" + "\t\t\t\t <vlan-id-inner>inner</vlan-id-inner>\n"
                    + "\t\t\t\t <resource-version>ctag-version</resource-version>\n"
                    + "\t             <relationship-list>\n" + "\t\t\t\t\t<relationship>\n"
                    + "\t\t\t\t\t   <related-to>tenant</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/897deadc2b954a6bac6d3c197fb3525e/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>897deadc2b954a6bac6d3c197fb3525e</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>tenant.tenant-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>MSOTest1</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t\t<relationship>\n" + "\t\t\t\t\t   <related-to>vpn-binding</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/a290b841-f672-44dd-b9cd-6f8c20d7d8c8/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>a290b841-f672-44dd-b9cd-6f8c20d7d8c8</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>vpn-binding.vpn-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>oam_protected_net_6_MTN5_msotest2</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t\t<relationship>\n" + "\t\t\t\t\t   <related-to>vpn-binding</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/24a4b507-853a-4a38-99aa-05fcc54be24d/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>24a4b507-853a-4a38-99aa-05fcc54be24d</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>vpn-binding.vpn-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>oam_protected_net_6_MTN5_msotest1</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t </relationship-list>\n" + "\t\t\t\t</ctag-assignment>\n" + "\t\t </ctag-assignments>\n"
                    + "         <relationship-list>\n" + "            <relationship>\n"
                    + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>85f015d0-2e32-4c30-96d2-87a1a27f8017</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>c980a6ef-3b88-49f0-9751-dbad8608d0a6</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>tenant</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/7dd5365547234ee8937416c65507d266/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "                  <relationship-value>7dd5365547234ee8937416c65507d266</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "\t\t\t<relationship>\n" + "\t\t\t  <related-to>network-policy</related-to>\n"
                    + "\t\t\t  <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/network-policies/network-policy/cee6d136-e378-4678-a024-2cd15f0ee0cg</related-link>\n"
                    + "\t\t\t  <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>network-policy.network-policy-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0cg</relationship-value>\n"
                    + "\t\t\t  </relationship-data>\n" + "\t\t\t</relationship>\n" + "\t\t\t<relationship>\n"
                    + "\t\t\t   <related-to>route-table-reference</related-to>\n"
                    + "\t  \t       <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN1</related-link>\n"
                    + "\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
                    + "\t\t\t   </relationship-data>\n" + "\t\t\t</relationship>\n" + "\t\t\t<relationship>\n"
                    + "\t\t\t   <related-to>route-table-reference</related-to>\n"
                    + "\t  \t       <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN2</related-link>\n"
                    + "\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
                    + "\t\t\t   </relationship-data>\n" + "\t\t\t</relationship>\n" + "         </relationship-list>\n"
                    + "      </l3-network>\n" + "   </rest:payload>\n" + "</rest:RESTResponse>");

    String queryIdAIIResponse_AlaCarte =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "                   statusCode=\"200\">\n" + "   <rest:headers>\n"
                    + "      <rest:header name=\"Transfer-Encoding\" value=\"chunked\"/>\n"
                    + "      <rest:header name=\"Date\" value=\"Thu,10 Mar 2016 00:01:18 GMT\"/>\n"
                    + "      <rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
                    + "      <rest:header name=\"X-AAI-TXID\" value=\"mtcnjv9aaas03-20160310-00:01:18:502-132671\"/>\n"
                    + "      <rest:header name=\"Content-Type\" value=\"application/xml\"/>\n"
                    + "      <rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
                    + "      <rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "   </rest:headers>\n"
                    + "   <rest:payload contentType=\"text/xml\">\n"
                    + "      <l3-network xmlns=\"http://org.openecomp.aai.inventory/v6\">\n"
                    + "         <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <network-role>dmz_direct</network-role>\n"
                    + "         <network-technology>Contrail</network-technology>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <network-role-instance>0</network-role-instance>\n"
                    + "\t\t <resource-version>l3-version</resource-version>\n"
                    + "         <orchestration-status>pending-create</orchestration-status>\n"
                    + "\t  \t <physical-network-name>networkName</physical-network-name>\n"
                    + "\t     <is-provider-network>false</is-provider-network>\n"
                    + "\t  \t <is-shared-network>true</is-shared-network>\n"
                    + "\t  \t <is-external-network>false</is-external-network>\n" + "         <subnets>\n"
                    + "            <subnet>\n"
                    + "               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "               <cidr-mask>24</cidr-mask>\n" + "               <ip-version>4</ip-version>\n"
                    + "               <orchestration-status>pending-create</orchestration-status>\n"
                    + "               <dhcp-enabled>true</dhcp-enabled>\n"
                    + "\t  \t\t   <subnet-name>subnetName</subnet-name>\n" + "               <relationship-list/>\n"
                    + "            </subnet>\n" + "            <subnet>\n"
                    + "               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "               <cidr-mask>24</cidr-mask>\n" + "               <ip-version>4</ip-version>\n"
                    + "               <orchestration-status>pending-create</orchestration-status>\n"
                    + "               <dhcp-enabled>true</dhcp-enabled>\n"
                    + "\t  \t\t   <subnet-name>subnetName</subnet-name>\n" + "               <relationship-list/>\n"
                    + "            </subnet>\n" + "         </subnets>\n" + "\t  \t <segmentation-assignments>\n"
                    + "\t  \t \t<segmentation-assignment>\n" + "\t  \t\t<segmentation-id>414</segmentation-id>\n"
                    + "\t  \t\t<resource-version>4132176</resource-version>\n" + "\t  \t \t</segmentation-assignment>\n"
                    + "\t  \t \t<segmentation-assignment>\n" + "\t  \t\t<segmentation-id>415</segmentation-id>\n"
                    + "\t  \t\t<resource-version>4132176</resource-version>\n" + "\t  \t \t</segmentation-assignment>\n"
                    + "\t  \t </segmentation-assignments>\n" + "\t\t <ctag-assignments>\n"
                    + "\t\t\t <ctag-assignment>\n" + "\t\t\t\t <vlan-id-inner>inner</vlan-id-inner>\n"
                    + "\t\t\t\t <resource-version>ctag-version</resource-version>\n"
                    + "\t             <relationship-list>\n" + "\t\t\t\t\t<relationship>\n"
                    + "\t\t\t\t\t   <related-to>tenant</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/897deadc2b954a6bac6d3c197fb3525e/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>897deadc2b954a6bac6d3c197fb3525e</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>tenant.tenant-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>MSOTest1</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t\t<relationship>\n" + "\t\t\t\t\t   <related-to>vpn-binding</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/a290b841-f672-44dd-b9cd-6f8c20d7d8c8/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>a290b841-f672-44dd-b9cd-6f8c20d7d8c8</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>vpn-binding.vpn-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>oam_protected_net_6_MTN5_msotest2</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t\t<relationship>\n" + "\t\t\t\t\t   <related-to>vpn-binding</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/24a4b507-853a-4a38-99aa-05fcc54be24d/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>24a4b507-853a-4a38-99aa-05fcc54be24d</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>vpn-binding.vpn-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>oam_protected_net_6_MTN5_msotest1</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t </relationship-list>\n" + "\t\t\t\t</ctag-assignment>\n" + "\t\t </ctag-assignments>\n"
                    + "         <relationship-list>\n" + "            <relationship>\n"
                    + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>85f015d0-2e32-4c30-96d2-87a1a27f8017</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>c980a6ef-3b88-49f0-9751-dbad8608d0a6</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>tenant</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/7dd5365547234ee8937416c65507d266/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "                  <relationship-value>7dd5365547234ee8937416c65507d266</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "\t\t\t<relationship>\n" + "\t\t\t  <related-to>network-policy</related-to>\n"
                    + "\t\t\t  <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/network-policies/network-policy/cee6d136-e378-4678-a024-2cd15f0ee0cg</related-link>\n"
                    + "\t\t\t  <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>network-policy.network-policy-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0cg</relationship-value>\n"
                    + "\t\t\t  </relationship-data>\n" + "\t\t\t</relationship>\n" + "\t\t\t<relationship>\n"
                    + "\t\t\t   <related-to>route-table-reference</related-to>\n"
                    + "\t  \t       <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN1</related-link>\n"
                    + "\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
                    + "\t\t\t   </relationship-data>\n" + "\t\t\t</relationship>\n" + "\t\t\t<relationship>\n"
                    + "\t\t\t   <related-to>route-table-reference</related-to>\n"
                    + "\t  \t       <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN2</related-link>\n"
                    + "\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
                    + "\t\t\t   </relationship-data>\n" + "\t\t\t</relationship>\n" + "         </relationship-list>\n"
                    + "      </l3-network>\n" + "   </rest:payload>\n" + "</rest:RESTResponse>");

    String queryIdAIIResponse_segmentation =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "                   statusCode=\"200\">\n" + "   <rest:headers>\n"
                    + "      <rest:header name=\"Transfer-Encoding\" value=\"chunked\"/>\n"
                    + "      <rest:header name=\"Date\" value=\"Thu,10 Mar 2016 00:01:18 GMT\"/>\n"
                    + "      <rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
                    + "      <rest:header name=\"X-AAI-TXID\" value=\"mtcnjv9aaas03-20160310-00:01:18:502-132671\"/>\n"
                    + "      <rest:header name=\"Content-Type\" value=\"application/xml\"/>\n"
                    + "      <rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
                    + "      <rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "   </rest:headers>\n"
                    + "   <rest:payload contentType=\"text/xml\">\n"
                    + "      <l3-network xmlns=\"http://org.openecomp.aai.inventory/v6\">\n"
                    + "         <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <network-role>dmz_direct</network-role>\n"
                    + "         <network-technology>Contrail</network-technology>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <network-role-instance>0</network-role-instance>\n"
                    + "\t\t <resource-version>l3-version</resource-version>\n"
                    + "         <orchestration-status>pending-create</orchestration-status>\n"
                    + "\t  \t <physical-network-name>networkName</physical-network-name>\n"
                    + "\t     <is-provider-network>false</is-provider-network>\n"
                    + "\t  \t <is-shared-network>true</is-shared-network>\n"
                    + "\t  \t <is-external-network>false</is-external-network>\n" + "         <subnets>\n"
                    + "            <subnet>\n"
                    + "               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "               <cidr-mask>24</cidr-mask>\n" + "               <ip-version>4</ip-version>\n"
                    + "               <orchestration-status>pending-create</orchestration-status>\n"
                    + "               <dhcp-enabled>true</dhcp-enabled>\n"
                    + "\t  \t\t   <subnet-name>subnetName</subnet-name>\n" + "               <relationship-list/>\n"
                    + "            </subnet>\n" + "            <subnet>\n"
                    + "               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "               <cidr-mask>24</cidr-mask>\n" + "               <ip-version>4</ip-version>\n"
                    + "               <orchestration-status>pending-create</orchestration-status>\n"
                    + "               <dhcp-enabled>true</dhcp-enabled>\n"
                    + "\t  \t\t   <subnet-name>subnetName</subnet-name>\n" + "               <relationship-list/>\n"
                    + "            </subnet>\n" + "         </subnets>\n" + "\t\t <segmentation-assignments>\n"
                    + "\t\t\t<segmentation-assignment>\n" + "\t\t\t\t<segmentation-id>1</segmentation-id>\n"
                    + "\t\t\t\t<resource-version>1498507569188</resource-version>\n"
                    + "\t\t\t</segmentation-assignment>\n" + "\t\t </segmentation-assignments>\n"
                    + "\t\t <ctag-assignments>\n" + "\t\t\t <ctag-assignment>\n"
                    + "\t\t\t\t <vlan-id-inner>inner</vlan-id-inner>\n"
                    + "\t\t\t\t <resource-version>ctag-version</resource-version>\n"
                    + "\t             <relationship-list>\n" + "\t\t\t\t\t<relationship>\n"
                    + "\t\t\t\t\t   <related-to>tenant</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/897deadc2b954a6bac6d3c197fb3525e/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>897deadc2b954a6bac6d3c197fb3525e</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>tenant.tenant-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>MSOTest1</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t\t<relationship>\n" + "\t\t\t\t\t   <related-to>vpn-binding</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/a290b841-f672-44dd-b9cd-6f8c20d7d8c8/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>a290b841-f672-44dd-b9cd-6f8c20d7d8c8</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>vpn-binding.vpn-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>oam_protected_net_6_MTN5_msotest2</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t\t<relationship>\n" + "\t\t\t\t\t   <related-to>vpn-binding</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/24a4b507-853a-4a38-99aa-05fcc54be24d/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>24a4b507-853a-4a38-99aa-05fcc54be24d</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>vpn-binding.vpn-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>oam_protected_net_6_MTN5_msotest1</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t </relationship-list>\n" + "\t\t\t\t</ctag-assignment>\n" + "\t\t </ctag-assignments>\n"
                    + "         <relationship-list>\n" + "            <relationship>\n"
                    + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>85f015d0-2e32-4c30-96d2-87a1a27f8017</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>c980a6ef-3b88-49f0-9751-dbad8608d0a6</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>tenant</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/7dd5365547234ee8937416c65507d266/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "                  <relationship-value>7dd5365547234ee8937416c65507d266</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "\t\t\t<relationship>\n" + "\t\t\t  <related-to>network-policy</related-to>\n"
                    + "\t\t\t  <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/network-policies/network-policy/cee6d136-e378-4678-a024-2cd15f0ee0cg</related-link>\n"
                    + "\t\t\t  <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>network-policy.network-policy-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0cg</relationship-value>\n"
                    + "\t\t\t  </relationship-data>\n" + "\t\t\t</relationship>\n" + "\t\t\t<relationship>\n"
                    + "\t\t\t   <related-to>route-table-reference</related-to>\n"
                    + "\t  \t       <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN1</related-link>\n"
                    + "\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
                    + "\t\t\t   </relationship-data>\n" + "\t\t\t</relationship>\n" + "\t\t\t<relationship>\n"
                    + "\t\t\t   <related-to>route-table-reference</related-to>\n"
                    + "\t  \t       <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN2</related-link>\n"
                    + "\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
                    + "\t\t\t   </relationship-data>\n" + "\t\t\t</relationship>\n" + "         </relationship-list>\n"
                    + "      </l3-network>\n" + "   </rest:payload>\n" + "</rest:RESTResponse>");

    String queryIdAIIResponse_Ipv4 =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "                   statusCode=\"200\">\n" + "   <rest:headers>\n"
                    + "      <rest:header name=\"Transfer-Encoding\" value=\"chunked\"/>\n"
                    + "      <rest:header name=\"Date\" value=\"Thu,10 Mar 2016 00:01:18 GMT\"/>\n"
                    + "      <rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
                    + "      <rest:header name=\"X-AAI-TXID\" value=\"mtcnjv9aaas03-20160310-00:01:18:502-132671\"/>\n"
                    + "      <rest:header name=\"Content-Type\" value=\"application/xml\"/>\n"
                    + "      <rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
                    + "      <rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "   </rest:headers>\n"
                    + "   <rest:payload contentType=\"text/xml\">\n"
                    + "      <l3-network xmlns=\"http://org.openecomp.aai.inventory/v6\">\n"
                    + "         <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <network-role>dmz_direct</network-role>\n"
                    + "         <network-technology>Contrail</network-technology>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <network-role-instance>0</network-role-instance>\n"
                    + "\t\t <resource-version>l3-version</resource-version>\n"
                    + "         <orchestration-status>pending-create</orchestration-status>\n"
                    + "\t  \t <physical-network-name>networkName</physical-network-name>\n"
                    + "\t     <is-provider-network>false</is-provider-network>\n"
                    + "\t  \t <is-shared-network>true</is-shared-network>\n"
                    + "\t  \t <is-external-network>false</is-external-network>\n" + "         <subnets>\n"
                    + "            <subnet>\n"
                    + "               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "               <cidr-mask>24</cidr-mask>\n" + "               <ip-version>ipv4</ip-version>\n"
                    + "               <orchestration-status>pending-create</orchestration-status>\n"
                    + "               <dhcp-enabled>true</dhcp-enabled>\n"
                    + "\t  \t\t   <subnet-name>subnetName</subnet-name>\n" + "               <relationship-list/>\n"
                    + "            </subnet>\n" + "            <subnet>\n"
                    + "               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "               <cidr-mask>24</cidr-mask>\n" + "               <ip-version>ipv4</ip-version>\n"
                    + "               <orchestration-status>pending-create</orchestration-status>\n"
                    + "               <dhcp-enabled>true</dhcp-enabled>\n"
                    + "\t  \t\t   <subnet-name>subnetName</subnet-name>\n" + "               <relationship-list/>\n"
                    + "            </subnet>\n" + "         </subnets>\n" + "\t  \t <segmentation-assignments>\n"
                    + "\t  \t \t<segmentation-assignment>\n" + "\t  \t\t<segmentation-id>414</segmentation-id>\n"
                    + "\t  \t\t<resource-version>4132176</resource-version>\n" + "\t  \t \t</segmentation-assignment>\n"
                    + "\t  \t \t<segmentation-assignment>\n" + "\t  \t\t<segmentation-id>415</segmentation-id>\n"
                    + "\t  \t\t<resource-version>4132176</resource-version>\n" + "\t  \t \t</segmentation-assignment>\n"
                    + "\t  \t </segmentation-assignments>\n" + "\t\t <ctag-assignments>\n"
                    + "\t\t\t <ctag-assignment>\n" + "\t\t\t\t <vlan-id-inner>inner</vlan-id-inner>\n"
                    + "\t\t\t\t <resource-version>ctag-version</resource-version>\n"
                    + "\t             <relationship-list>\n" + "\t\t\t\t\t<relationship>\n"
                    + "\t\t\t\t\t   <related-to>tenant</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/897deadc2b954a6bac6d3c197fb3525e/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>897deadc2b954a6bac6d3c197fb3525e</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>tenant.tenant-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>MSOTest1</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t\t<relationship>\n" + "\t\t\t\t\t   <related-to>vpn-binding</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/a290b841-f672-44dd-b9cd-6f8c20d7d8c8/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>a290b841-f672-44dd-b9cd-6f8c20d7d8c8</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>vpn-binding.vpn-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>oam_protected_net_6_MTN5_msotest2</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t\t<relationship>\n" + "\t\t\t\t\t   <related-to>vpn-binding</related-to>\n"
                    + "\t\t\t\t\t   <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/24a4b507-853a-4a38-99aa-05fcc54be24d/</related-link>\n"
                    + "\t\t\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t\t\t  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "\t\t\t\t\t\t  <relationship-value>24a4b507-853a-4a38-99aa-05fcc54be24d</relationship-value>\n"
                    + "\t\t\t\t\t   </relationship-data>\n" + "\t\t\t\t\t   <related-to-property>\n"
                    + "\t\t\t\t\t\t  <property-key>vpn-binding.vpn-name</property-key>\n"
                    + "\t\t\t\t\t\t  <property-value>oam_protected_net_6_MTN5_msotest1</property-value>\n"
                    + "\t\t\t\t\t   </related-to-property>\n" + "\t\t\t\t\t</relationship>\n"
                    + "\t\t\t\t </relationship-list>\n" + "\t\t\t\t</ctag-assignment>\n" + "\t\t </ctag-assignments>\n"
                    + "         <relationship-list>\n" + "            <relationship>\n"
                    + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>85f015d0-2e32-4c30-96d2-87a1a27f8017</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>c980a6ef-3b88-49f0-9751-dbad8608d0a6</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>tenant</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/7dd5365547234ee8937416c65507d266/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "                  <relationship-value>7dd5365547234ee8937416c65507d266</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "\t\t\t<relationship>\n" + "\t\t\t  <related-to>network-policy</related-to>\n"
                    + "\t\t\t  <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/network-policies/network-policy/cee6d136-e378-4678-a024-2cd15f0ee0cg</related-link>\n"
                    + "\t\t\t  <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>network-policy.network-policy-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0cg</relationship-value>\n"
                    + "\t\t\t  </relationship-data>\n" + "\t\t\t</relationship>\n" + "\t\t\t<relationship>\n"
                    + "\t\t\t   <related-to>route-table-reference</related-to>\n"
                    + "\t  \t       <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN1</related-link>\n"
                    + "\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
                    + "\t\t\t   </relationship-data>\n" + "\t\t\t</relationship>\n" + "\t\t\t<relationship>\n"
                    + "\t\t\t   <related-to>route-table-reference</related-to>\n"
                    + "\t  \t       <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN2</related-link>\n"
                    + "\t\t\t   <relationship-data>\n"
                    + "\t\t\t\t  <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
                    + "\t\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
                    + "\t\t\t   </relationship-data>\n" + "\t\t\t</relationship>\n" + "         </relationship-list>\n"
                    + "      </l3-network>\n" + "   </rest:payload>\n" + "</rest:RESTResponse>");

    String queryIdAIIResponse_SRIOV = ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<l3-network xmlns=\"http://org.openecomp.aai.inventory/v8\">\n"
            + "\t<network-id>6cb1ae5a-d2db-4eb6-97bf-d52a506a53d8</network-id>\n"
            + "\t<network-name>MSO_TEST_1702_A_HnportalProviderNetwork.HNPortalPROVIDERNETWORK.SR_IOV_Provider2_1_net_17</network-name>\n"
            + "\t<network-type>SR_IOV_Provider2_1</network-type>\n"
            + "\t<network-role>HnportalProviderNetwork.HNPortalPROVIDERNETWORK.SR_IOV_Provider2_1</network-role>\n"
            + "\t<network-technology>AIC_SR_IOV</network-technology>\n" + "\t<is-bound-to-vpn>false</is-bound-to-vpn>\n"
            + "\t<service-id/>\n" + "\t<resource-version>1487336177672</resource-version>\n"
            + "\t<orchestration-status>PendingCreate</orchestration-status>\n"
            + "\t<persona-model-id>f70d7a32-0ac8-4bd5-a0fb-3c9336540d78</persona-model-id>\n"
            + "\t<persona-model-version>1.0</persona-model-version>\n"
            + "\t<physical-network-name>Physnet21</physical-network-name>\n"
            + "\t<is-provider-network>true</is-provider-network>\n" + "\t<is-shared-network>false</is-shared-network>\n"
            + "\t<is-external-network>false</is-external-network>\n" + "\t<subnets>\n" + "\t\t<subnet>\n"
            + "\t\t\t<subnet-id>10437</subnet-id>\n"
            + "\t\t\t<subnet-name>MSO_TEST_1702_A_HnportalProviderNetwork.HNPortalPROVIDERNETWORK.SR_IOV_Provider2_1_net_17_S0</subnet-name>\n"
            + "\t\t\t<gateway-address>192.168.6.1</gateway-address>\n"
            + "\t\t\t<network-start-address>192.168.6.0</network-start-address>\n" + "\t\t\t<cidr-mask>26</cidr-mask>\n"
            + "\t\t\t<ip-version>4</ip-version>\n"
            + "\t\t\t<orchestration-status>PendingCreate</orchestration-status>\n"
            + "\t\t\t<dhcp-enabled>true</dhcp-enabled>\n" + "\t\t\t<dhcp-start>192.168.6.3</dhcp-start>\n"
            + "\t\t\t<dhcp-end>192.168.6.62</dhcp-end>\n" + "\t\t\t<resource-version>1487336177359</resource-version>\n"
            + "\t\t</subnet>\n" + "\t</subnets>\n" + "\t<relationship-list>\n" + "\t\t<relationship>\n"
            + "\t\t\t<related-to>tenant</related-to>\n"
            + "\t\t\t<related-link>https://aai-ext1.test.com:8443/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner/mtn16/tenants/tenant/6accefef3cb442ff9e644d589fb04107</related-link>\n"
            + "\t\t\t<relationship-data>\n" + "\t\t\t\t<relationship-key>cloud-region.cloud-owner</relationship-key>\n"
            + "\t\t\t\t<relationship-value>CloudOwner</relationship-value>\n" + "\t\t\t</relationship-data>\n"
            + "\t\t\t<relationship-data>\n"
            + "\t\t\t\t<relationship-key>cloud-region.cloud-region-id</relationship-key>\n"
            + "\t\t\t\t<relationship-value>mtn16</relationship-value>\n" + "\t\t\t</relationship-data>\n"
            + "\t\t\t<relationship-data>\n" + "\t\t\t\t<relationship-key>tenant.tenant-id</relationship-key>\n"
            + "\t\t\t\t<relationship-value>6accefef3cb442ff9e644d589fb04107</relationship-value>\n"
            + "\t\t\t</relationship-data>\n" + "\t\t\t<related-to-property>\n"
            + "\t\t\t\t<property-key>tenant.tenant-name</property-key>\n"
            + "\t\t\t\t<property-value>MSO_TEST_1702_A</property-value>\n" + "\t\t\t</related-to-property>\n"
            + "\t\t</relationship>\n" + "\t\t<relationship>\n" + "\t\t\t<related-to>cloud-region</related-to>\n"
            + "\t\t\t<related-link>https://aai-ext1.test.com:8443/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner/mtn16</related-link>\n"
            + "\t\t\t<relationship-data>\n" + "\t\t\t\t<relationship-key>cloud-region.cloud-owner</relationship-key>\n"
            + "\t\t\t\t<relationship-value>CloudOwner</relationship-value>\n" + "\t\t\t</relationship-data>\n"
            + "\t\t\t<relationship-data>\n"
            + "\t\t\t\t<relationship-key>cloud-region.cloud-region-id</relationship-key>\n"
            + "\t\t\t\t<relationship-value>mtn16</relationship-value>\n" + "\t\t\t</relationship-data>\n"
            + "\t\t\t<related-to-property>\n" + "\t\t\t\t<property-key>cloud-region.owner-defined-type</property-key>\n"
            + "\t\t\t\t<property-value>lcp</property-value>\n" + "\t\t\t</related-to-property>\n"
            + "\t\t</relationship>\n" + "\t\t<relationship>\n" + "\t\t\t<related-to>service-instance</related-to>\n"
            + "\t\t\t<related-link>https://aai-ext1.test.com:8443/aai/v8/business/customers/customer/MSO_1610_ST/service-subscriptions/service-subscription/MSO-dev-service-type/service-instances/service-instance/51d8336b-a993-4afe-a5fc-10b3afbd6560</related-link>\n"
            + "\t\t\t<relationship-data>\n"
            + "\t\t\t\t<relationship-key>customer.global-customer-id</relationship-key>\n"
            + "\t\t\t\t<relationship-value>MSO_1610_ST</relationship-value>\n" + "\t\t\t</relationship-data>\n"
            + "\t\t\t<relationship-data>\n"
            + "\t\t\t\t<relationship-key>service-subscription.service-type</relationship-key>\n"
            + "\t\t\t\t<relationship-value>MSO-dev-service-type</relationship-value>\n" + "\t\t\t</relationship-data>\n"
            + "\t\t\t<relationship-data>\n"
            + "\t\t\t\t<relationship-key>service-instance.service-instance-id</relationship-key>\n"
            + "\t\t\t\t<relationship-value>51d8336b-a993-4afe-a5fc-10b3afbd6560</relationship-value>\n"
            + "\t\t\t</relationship-data>\n" + "\t\t\t<related-to-property>\n"
            + "\t\t\t\t<property-key>service-instance.service-instance-name</property-key>\n"
            + "\t\t\t\t<property-value>HnportalProviderNetwork_17</property-value>\n" + "\t\t\t</related-to-property>\n"
            + "\t\t</relationship>\n" + "\t</relationship-list>\n" + "</l3-network>");

    String queryIdAIIResponseTestScenario01 = ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<l3-network xmlns=\"http://org.openecomp.aai.inventory/v7\">\n"
            + "\t<network-id>4da55fe4-7a9e-478c-a434-8a98d62265ab</network-id>\n"
            + "\t<network-name>GN_EVPN_direct_net_0_ST1</network-name>\n"
            + "\t<network-type>CONTRAIL30_BASIC</network-type>\n" + "\t<network-role>GN_EVPN_direct</network-role>\n"
            + "\t<network-technology>contrail</network-technology>\n" + "\t<is-bound-to-vpn>false</is-bound-to-vpn>\n"
            + "\t<service-id>9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "\t<network-role-instance>0</network-role-instance>\n"
            + "\t<resource-version>1465398611</resource-version>\n"
            + "\t<orchestration-status>pending-create</orchestration-status>\n"
            + "  \t<physical-network-name>networkName</physical-network-name>\n"
            + "\t<is-provider-network>false</is-provider-network>\n" + "\t<is-shared-network>true</is-shared-network>\n"
            + "\t<is-external-network>false</is-external-network>\n" + "\t<subnets>\n" + "\t\t<subnet>\n"
            + "\t\t\t<subnet-id>cb1a7b47-5428-44c9-89c2-8b17541c3228</subnet-id>\n"
            + "\t\t\t<gateway-address>108.239.40.1</gateway-address>\n"
            + "\t\t\t<network-start-address>108.239.40.0</network-start-address>\n"
            + "\t\t\t<cidr-mask>28</cidr-mask>\n" + "\t\t\t<ip-version>4</ip-version>\n"
            + "\t\t\t<orchestration-status>pending-create</orchestration-status>\n"
            + "\t\t\t<dhcp-enabled>true</dhcp-enabled>\n" + "\t\t\t<dhcp-start>108.239.40.0</dhcp-start>\n"
            + "\t\t\t<dhcp-end>108.239.40.0</dhcp-end>\n" + "\t\t\t<resource-version>1465398611</resource-version>\n"
            + "  \t\t    <subnet-name>subnetName</subnet-name>\n" + "\t\t\t<relationship-list />\n" + "\t\t</subnet>\n"
            + "\t\t<subnet>\n" + "\t\t\t<subnet-id>e2cc7c14-90f0-4205-840d-b4e07f04e621</subnet-id>\n"
            + "\t\t\t<gateway-address>2606:ae00:2e01:604::1</gateway-address>\n"
            + "\t\t\t<network-start-address>2606:ae00:2e01:604::</network-start-address>\n"
            + "\t\t\t<cidr-mask>64</cidr-mask>\n" + "\t\t\t<ip-version>6</ip-version>\n"
            + "\t\t\t<orchestration-status>pending-create</orchestration-status>\n"
            + "\t\t\t<dhcp-enabled>true</dhcp-enabled>\n" + "\t\t\t<dhcp-start>2606:ae00:2e01:604::</dhcp-start>\n"
            + "\t\t\t<dhcp-end>2606:ae00:2e01:604::</dhcp-end>\n"
            + "\t\t\t<resource-version>1465398611</resource-version>\n"
            + "  \t\t\t<subnet-name>subnetName</subnet-name>\n" + "\t\t\t<relationship-list />\n" + "\t\t</subnet>\n"
            + "\t</subnets>\n" + "\t<ctag-assignments />\n" + "\t<segmentation-assignments>\n"
            + "\t\t<segmentation-assignment>\n" + "\t   \t<segmentation-id>416</segmentation-id>\n"
            + "\t  \t<resource-version>4132176</resource-version>\n" + "\t\t</segmentation-assignment>\n"
            + "\t</segmentation-assignments>\n" + "\t<relationship-list>\n" + "\t\t<relationship>\n"
            + "\t\t\t<related-to>cloud-region</related-to>\n"
            + "\t\t\t<related-link>https://localhost:8443/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner/AAIAIC25/\n"
            + "\t\t\t</related-link>\n" + "\t\t\t<relationship-data>\n"
            + "\t\t\t\t<relationship-key>cloud-region.cloud-region-id</relationship-key>\n"
            + "\t\t\t\t<relationship-value>AAIAIC25</relationship-value>\n" + "\t\t\t</relationship-data>\n"
            + "\t\t\t<relationship-data>\n" + "\t\t\t\t<relationship-key>cloud-region.cloud-owner</relationship-key>\n"
            + "\t\t\t\t<relationship-value>CloudOwner</relationship-value>\n" + "\t\t\t</relationship-data>\n"
            + "\t\t\t<related-to-property>\n" + "\t\t\t\t<property-key>cloud-region.owner-defined-type</property-key>\n"
            + "\t\t\t\t<property-value></property-value>\n" + "\t\t\t</related-to-property>\n" + "\t\t</relationship>\n"
            + "\t\t<relationship>\n" + "\t\t\t<related-to>tenant</related-to>\n"
            + "\t\t\t<related-link>https://localhost:8443/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner/AAIAIC25/tenants/tenant/4ae1d3446a4c48b2bec44b6cfba06d68/</related-link>\n"
            + "\t\t\t<relationship-data>\n" + "\t\t\t\t<relationship-key>tenant.tenant-id</relationship-key>\n"
            + "\t\t\t\t<relationship-value>4ae1d3446a4c48b2bec44b6cfba06d68\n" + "\t\t\t\t</relationship-value>\n"
            + "\t\t\t</relationship-data>\n" + "\t\t\t<relationship-data>\n"
            + "\t\t\t\t<relationship-key>cloud-region.cloud-owner</relationship-key>\n"
            + "\t\t\t\t<relationship-value>CloudOwner</relationship-value>\n" + "\t\t\t</relationship-data>\n"
            + "\t\t\t<relationship-data>\n"
            + "\t\t\t\t<relationship-key>cloud-region.cloud-region-id</relationship-key>\n"
            + "\t\t\t\t<relationship-value>AAIAIC25</relationship-value>\n" + "\t\t\t</relationship-data>\n"
            + "\t\t\t<related-to-property>\n" + "\t\t\t\t<property-key>tenant.tenant-name</property-key>\n"
            + "\t\t\t\t<property-value>Ruchira Contrail 3.0 test</property-value>\n" + "\t\t\t</related-to-property>\n"
            + "\t\t</relationship>\n" + "\t\t<relationship>\n" + "\t\t\t<related-to>vpn-binding</related-to>\n"
            + "\t\t\t<related-link>https://localhost:8443/aai/v8/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/</related-link>\n"
            + "\t\t\t<relationship-data>\n" + "\t\t\t\t<relationship-key>vpn-binding.vpn-id</relationship-key>\n"
            + "\t\t\t\t<relationship-value>9a7b327d9-287aa00-82c4b0-100001</relationship-value>\n"
            + "\t\t\t</relationship-data>\n" + "\t\t\t<related-to-property>\n"
            + "\t\t\t\t<property-key>vpn-binding.vpn-name</property-key>\n"
            + "\t\t\t\t<property-value>GN_EVPN_direct_net_0_ST1</property-value>\n" + "\t\t\t</related-to-property>\n"
            + "\t\t</relationship>\n" + "\t\t<relationship>\n"
            + "\t\t   <related-to>route-table-reference</related-to>\n"
            + "  \t       <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN1</related-link>\n"
            + "\t\t   <relationship-data>\n"
            + "\t\t\t  <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
            + "\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
            + "\t\t   </relationship-data>\n" + "\t\t</relationship>\n" + "\t\t<relationship>\n"
            + "\t\t   <related-to>route-table-reference</related-to>\n"
            + "  \t       <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN2</related-link>\n"
            + "\t\t   <relationship-data>\n"
            + "\t\t\t  <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
            + "\t\t\t  <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
            + "\t\t   </relationship-data>\n" + "\t\t</relationship>\n" + "\t</relationship-list>\n" + "</l3-network>");

    String queryIdAIIResponseVpnNotPresent =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "                   statusCode=\"200\">\n" + "   <rest:headers>\n"
                    + "      <rest:header name=\"Transfer-Encoding\" value=\"chunked\"/>\n"
                    + "      <rest:header name=\"Date\" value=\"Thu,10 Mar 2016 00:01:18 GMT\"/>\n"
                    + "      <rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
                    + "      <rest:header name=\"X-AAI-TXID\" value=\"mtcnjv9aaas03-20160310-00:01:18:502-132671\"/>\n"
                    + "      <rest:header name=\"Content-Type\" value=\"application/xml\"/>\n"
                    + "      <rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
                    + "      <rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "   </rest:headers>\n"
                    + "   <rest:payload contentType=\"text/xml\">\n"
                    + "      <l3-network xmlns=\"http://org.openecomp.aai.inventory/v8\">\n"
                    + "         <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <network-role>dmz_direct</network-role>\n"
                    + "         <network-technology>contrail</network-technology>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <network-role-instance>0</network-role-instance>\n"
                    + "         <orchestration-status>pending-create</orchestration-status>\n"
                    + "\t  \t <physical-network-name>networkName</physical-network-name>\n"
                    + "\t     <is-provider-network>false</is-provider-network>\n"
                    + "\t  \t <is-shared-network>true</is-shared-network>\n"
                    + "\t  \t <is-external-network>false</is-external-network>\n" + "         <subnets>\n"
                    + "            <subnet>\n"
                    + "               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "               <cidr-mask>24</cidr-mask>\n" + "               <ip-version>4</ip-version>\n"
                    + "               <orchestration-status>pending-create</orchestration-status>\n"
                    + "               <dhcp-enabled>true</dhcp-enabled>\n"
                    + "  \t\t\t   <subnet-name>subnetName</subnet-name>\n" + "               <relationship-list/>\n"
                    + "            </subnet>\n" + "         </subnets>\n" + "         <relationship-list/>\n"
                    + "      </l3-network>\n" + "   </rest:payload>\n" + "</rest:RESTResponse>");

    String queryNameAIIResponse =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "\t\t                   statusCode=\"200\">\n" + "\t\t   <rest:headers>\n"
                    + "\t\t      <rest:header name=\"Transfer-Encoding\" value=\"chunked\"/>\n"
                    + "\t\t      <rest:header name=\"Date\" value=\"Thu,10 Mar 2016 00:01:18 GMT\"/>\n"
                    + "\t\t      <rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
                    + "\t\t      <rest:header name=\"X-AAI-TXID\" value=\"mtcnjv9aaas03-20160310-00:01:18:502-132671\"/>\n"
                    + "\t\t      <rest:header name=\"Content-Type\" value=\"application/xml\"/>\n"
                    + "\t\t      <rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
                    + "\t\t      <rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "\t\t   </rest:headers>\n"
                    + "\t\t   <rest:payload contentType=\"text/xml\">\n"
                    + "\t\t      <l3-network xmlns=\"http://org.openecomp.aai.inventory/v6\">\n"
                    + "\t\t         <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                    + "\t\t         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "\t\t         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "\t\t         <network-role>dmz_direct</network-role>\n"
                    + "\t\t         <network-technology>contrail</network-technology>\n"
                    + "\t\t         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "\t\t         <network-role-instance>0</network-role-instance>\n"
                    + "\t\t         <orchestration-status>pending-create</orchestration-status>\n"
                    + "\t\t         <subnets>\n" + "\t\t            <subnet>\n"
                    + "\t\t               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "\t\t               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "\t\t               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "\t\t               <cidr-mask>24</cidr-mask>\n"
                    + "\t\t               <ip-version>4</ip-version>\n"
                    + "\t\t               <orchestration-status>pending-create</orchestration-status>\n"
                    + "\t\t               <dhcp-enabled>true</dhcp-enabled>\n"
                    + "\t\t               <relationship-list/>\n" + "\t\t            </subnet>\n"
                    + "\t\t         </subnets>\n" + "\t\t         <relationship-list>\n"
                    + "\t\t            <relationship>\n" + "\t\t               <related-to>vpn-binding</related-to>\n"
                    + "\t\t               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/</related-link>\n"
                    + "\t\t               <relationship-data>\n"
                    + "\t\t                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "\t\t                  <relationship-value>85f015d0-2e32-4c30-96d2-87a1a27f8017</relationship-value>\n"
                    + "\t\t               </relationship-data>\n" + "\t\t            </relationship>\n"
                    + "\t\t            <relationship>\n" + "\t\t               <related-to>vpn-binding</related-to>\n"
                    + "\t\t               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6/</related-link>\n"
                    + "\t\t               <relationship-data>\n"
                    + "\t\t                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "\t\t                  <relationship-value>c980a6ef-3b88-49f0-9751-dbad8608d0a6</relationship-value>\n"
                    + "\t\t               </relationship-data>\n" + "\t\t            </relationship>\n"
                    + "\t\t            <relationship>\n" + "\t\t               <related-to>tenant</related-to>\n"
                    + "\t\t               <related-link>https://aai-app-e2e.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/7dd5365547234ee8937416c65507d266/</related-link>\n"
                    + "\t\t               <relationship-data>\n"
                    + "\t\t                  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "\t\t                  <relationship-value>7dd5365547234ee8937416c65507d266</relationship-value>\n"
                    + "\t\t               </relationship-data>\n" + "\t\t            </relationship>\n"
                    + "\t\t         </relationship-list>\n" + "\t\t      </l3-network>\n" + "\t\t   </rest:payload>\n"
                    + "\t\t</rest:RESTResponse>");

    String queryNameAIIResponseVpnNotPresent =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "\t\t                   statusCode=\"200\">\n" + "\t\t   <rest:headers>\n"
                    + "\t\t      <rest:header name=\"Transfer-Encoding\" value=\"chunked\"/>\n"
                    + "\t\t      <rest:header name=\"Date\" value=\"Thu,10 Mar 2016 00:01:18 GMT\"/>\n"
                    + "\t\t      <rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
                    + "\t\t      <rest:header name=\"X-AAI-TXID\" value=\"mtcnjv9aaas03-20160310-00:01:18:502-132671\"/>\n"
                    + "\t\t      <rest:header name=\"Content-Type\" value=\"application/xml\"/>\n"
                    + "\t\t      <rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
                    + "\t\t      <rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "\t\t   </rest:headers>\n"
                    + "\t\t   <rest:payload contentType=\"text/xml\">\n"
                    + "\t\t      <l3-network xmlns=\"http://org.openecomp.aai.inventory/v6>\n"
                    + "\t\t         <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                    + "\t\t         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "\t\t         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "\t\t         <network-role>dmz_direct</network-role>\n"
                    + "\t\t         <network-technology>contrail</network-technology>\n"
                    + "\t\t         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "\t\t         <network-role-instance>0</network-role-instance>\n"
                    + "\t\t         <orchestration-status>pending-create</orchestration-status>\n"
                    + "\t\t         <subnets>\n" + "\t\t            <subnet>\n"
                    + "\t\t               <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "\t\t               <gateway-address>107.239.52.1</gateway-address>\n"
                    + "\t\t               <network-start-address>107.239.52.0</network-start-address>\n"
                    + "\t\t               <cidr-mask>24</cidr-mask>\n"
                    + "\t\t               <ip-version>4</ip-version>\n"
                    + "\t\t               <orchestration-status>pending-create</orchestration-status>\n"
                    + "\t\t               <dhcp-enabled>true</dhcp-enabled>\n"
                    + "\t\t               <relationship-list/>\n" + "\t\t            </subnet>\n"
                    + "\t\t         </subnets>\n" + "\t\t      </l3-network>\n" + "\t\t   </rest:payload>\n"
                    + "\t\t</rest:RESTResponse>");

    String aaiVpnResponseStub = ("<rest:payload xmlns=\"http://org.openecomp.aai.inventory/v14\"\n"
            + "              xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
            + "              contentType=\"text/xml\">\n" + "   <vpn-binding>\n" + "      <global-route-target/>\n"
            + "   </vpn-binding>\n" + "</rest:payload>");

    String queryVpnBindingAAIResponse =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "                   statusCode=\"200\">\n" + "   <rest:headers>\n"
                    + "      <rest:header name=\"Transfer-Encoding\" value=\"chunked\"/>\n"
                    + "      <rest:header name=\"Date\" value=\"Mon,14 Mar 2016 20:53:33 GMT\"/>\n"
                    + "      <rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
                    + "      <rest:header name=\"X-AAI-TXID\"\n"
                    + "                   value=\"localhost-20160314-20:53:33:487-134392\"/>\n"
                    + "      <rest:header name=\"Content-Type\" value=\"application/xml\"/>\n"
                    + "      <rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
                    + "      <rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "   </rest:headers>\n"
                    + "   <rest:payload contentType=\"text/xml\">\n"
                    + "      <vpn-binding xmlns=\"http://org.openecomp.aai.inventory/v6\">\n"
                    + "         <vpn-id>9a7b327d9-287aa00-82c4b0-105757</vpn-id>\n"
                    + "         <vpn-name>GN_EVPN_Test</vpn-name>\n"
                    + "         <global-route-target>13979:105757</global-route-target>\n"
                    + "         <relationship-list>\n" + "            <relationship>\n"
                    + "               <related-to>l3-network</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v3/network/l3-networks/l3-network/689ec39e-c5fc-4462-8db2-4f760763ad28/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>l3-network.network-id</relationship-key>\n"
                    + "                  <relationship-value>689ec39e-c5fc-4462-8db2-4f760763ad28</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>l3-network</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v3/network/l3-networks/l3-network/1a49396b-19b3-40a4-8792-aa2fbd0f0704/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>l3-network.network-id</relationship-key>\n"
                    + "                  <relationship-value>1a49396b-19b3-40a4-8792-aa2fbd0f0704</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>l3-network</related-to>\n"
                    + "               <related-link>https://aai-app-e2e.test.com:8443/aai/v3/network/l3-networks/l3-network/774f3329-3c83-4771-86c7-9e6207cd50fd/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>l3-network.network-id</relationship-key>\n"
                    + "                  <relationship-value>774f3329-3c83-4771-86c7-9e6207cd50fd</relationship-value>\n"
                    + "               </relationship-data>\n" + "            </relationship>\n"
                    + "         </relationship-list>\n" + "      </vpn-binding>\n" + "   </rest:payload>\n"
                    + "</rest:RESTResponse>");

    String createDBRequestError01 = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
            + "\t\t\t\t\t\t<soapenv:Header/>\n" + "\t\t\t\t\t\t<soapenv:Body>\n"
            + "\t\t\t\t\t\t\t<ns:updateInfraRequest xmlns:ns=\"http://org.onap.so/requestsdb\">\n"
            + "\t\t\t\t\t\t\t\t<requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "\t\t\t\t\t\t\t\t<lastModifiedBy>BPMN</lastModifiedBy>\n"
            + "\t\t\t\t\t\t\t\t<statusMessage>Received error unexpectedly from SDN-C.</statusMessage>\n"
            + "\t\t\t\t\t\t\t\t<responseBody></responseBody>\n"
            + "\t\t\t\t\t\t\t\t<requestStatus>FAILED</requestStatus>\n"
            + "\t\t\t\t\t\t\t\t<vnfOutputs>&lt;network-id&gt;&lt;/network-id&gt;&lt;network-name&gt;&lt;/network-names&gt;</vnfOutputs>\n"
            + "\t\t\t\t\t\t\t</ns:updateInfraRequest>\n" + "\t\t\t\t\t   \t</soapenv:Body>\n"
            + "\t\t\t\t\t   </soapenv:Envelope>");

    String createDBRequest_Outputs = ("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"\n"
            + "                  xmlns:ns=\"http://org.onap.so/requestsdb\">\n" + "   <soapenv:Header/>\n"
            + "   <soapenv:Body>\n" + "      <ns:updateInfraRequest>\n"
            + "         <requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "         <lastModifiedBy>BPMN</lastModifiedBy>\n"
            + "         <statusMessage>Network successfully created.</statusMessage>\n" + "         <responseBody/>\n"
            + "         <requestStatus>COMPLETED</requestStatus>\n" + "         <progress>100</progress>\n"
            + "         <vnfOutputs>&lt;network-id&gt;networkId&lt;/network-id&gt;&lt;network-name&gt;MNS-25180-L-01-dmz_direct_net_1&lt;/network-names&gt;</vnfOutputs>\n"
            + "         <networkId>networkId</networkId>\n" + "      </ns:updateInfraRequest>\n"
            + "   </soapenv:Body>\n" + "</soapenv:Envelope>");

    String createNetworkRequest = ("<createNetworkRequest>\n" + "   <cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n"
            + "   <tenantId>7dd5365547234ee8937416c65507d266</tenantId>\n"
            + "   <networkId>49c86598-f766-46f8-84f8-8d1c1b10f9b4</networkId>\n"
            + "   <networkName>MNS-25180-L-01-dmz_direct_net_1</networkName>\n"
            + "   <networkType>CONTRAIL_EXTERNAL</networkType>\n"
            + "   <modelCustomizationUuid>sn5256d1-5a33-55df-13ab-12abad84e222</modelCustomizationUuid>\n"
            + "   <networkTechnology>CONTRAIL</networkTechnology>\n" + "   <providerVlanNetwork>\n"
            + "      <physicalNetworkName>networkName</physicalNetworkName>\n" + "      <vlans>414,415</vlans>\n"
            + "   </providerVlanNetwork>\n" + "   <contrailNetwork>\n" + "      <shared>true</shared>\n"
            + "      <external>false</external>\n" + "      <routeTargets>13979:105757</routeTargets>\n"
            + "      <routeTargets>13979:105757</routeTargets>\n" + "      <policyFqdns>GN_EVPN_Test</policyFqdns>\n"
            + "      <routeTableFqdns>refFQDN1</routeTableFqdns>\n"
            + "      <routeTableFqdns>refFQDN2</routeTableFqdns>\n" + "   </contrailNetwork>\n" + "   <subnets>\n"
            + "      <allocationPools>\n" + "         <start/>\n" + "         <end/>\n" + "      </allocationPools>\n"
            + "      <cidr>107.239.52.0/24</cidr>\n" + "      <enableDHCP>true</enableDHCP>\n"
            + "      <gatewayIp>107.239.52.1</gatewayIp>\n" + "      <ipVersion>4</ipVersion>\n"
            + "      <subnetId>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnetId>\n"
            + "      <subnetName>subnetName</subnetName>\n" + "      <addrFromStart>true</addrFromStart>\n"
            + "      <hostRoutes>\n" + "         <prefix>192.10.16.0/24</prefix>\n"
            + "         <nextHop>192.10.16.100/24</nextHop>\n" + "      </hostRoutes>\n" + "      <hostRoutes>\n"
            + "         <prefix>192.110.17.0/24</prefix>\n" + "         <nextHop>192.110.17.110/24</nextHop>\n"
            + "      </hostRoutes>\n" + "   </subnets>\n" + "   <subnets>\n" + "      <allocationPools>\n"
            + "         <start/>\n" + "         <end/>\n" + "      </allocationPools>\n"
            + "      <cidr>107.239.52.0/24</cidr>\n" + "      <enableDHCP>true</enableDHCP>\n"
            + "      <gatewayIp>107.239.52.1</gatewayIp>\n" + "      <ipVersion>4</ipVersion>\n"
            + "      <subnetId>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnetId>\n"
            + "      <subnetName>subnetName</subnetName>\n" + "      <addrFromStart>true</addrFromStart>\n"
            + "      <hostRoutes>\n" + "         <prefix>192.10.16.0/24</prefix>\n"
            + "         <nextHop>192.10.16.100/24</nextHop>\n" + "      </hostRoutes>\n" + "   </subnets>\n"
            + "   <skipAAI>true</skipAAI>\n" + "   <backout>true</backout>\n"
            + "   <failIfExists>false</failIfExists>\n" + "   <msoRequest>\n"
            + "      <requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "      <serviceInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</serviceInstanceId>\n"
            + "   </msoRequest>\n" + "   <messageId>messageId_generated</messageId>\n" + "   <notificationUrl/>\n"
            + "</createNetworkRequest>");

    String createNetworkRequest_Ipv4 = ("<createNetworkRequest>\n" + "   <cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n"
            + "   <tenantId>7dd5365547234ee8937416c65507d266</tenantId>\n"
            + "   <networkId>49c86598-f766-46f8-84f8-8d1c1b10f9b4</networkId>\n"
            + "   <networkName>MNS-25180-L-01-dmz_direct_net_1</networkName>\n"
            + "   <networkType>CONTRAIL_EXTERNAL</networkType>\n"
            + "   <modelCustomizationUuid>sn5256d1-5a33-55df-13ab-12abad84e222</modelCustomizationUuid>\n"
            + "   <networkTechnology>CONTRAIL</networkTechnology>\n" + "   <providerVlanNetwork>\n"
            + "      <physicalNetworkName>networkName</physicalNetworkName>\n" + "      <vlans>414,415</vlans>\n"
            + "   </providerVlanNetwork>\n" + "   <contrailNetwork>\n" + "      <shared>true</shared>\n"
            + "      <external>false</external>\n" + "      <routeTargets>13979:105757</routeTargets>\n"
            + "      <routeTargets>13979:105757</routeTargets>\n" + "      <policyFqdns>GN_EVPN_Test</policyFqdns>\n"
            + "      <routeTableFqdns>refFQDN1</routeTableFqdns>\n"
            + "      <routeTableFqdns>refFQDN2</routeTableFqdns>\n" + "   </contrailNetwork>\n" + "   <subnets>\n"
            + "      <allocationPools>\n" + "         <start/>\n" + "         <end/>\n" + "      </allocationPools>\n"
            + "      <cidr>107.239.52.0/24</cidr>\n" + "      <enableDHCP>true</enableDHCP>\n"
            + "      <gatewayIp>107.239.52.1</gatewayIp>\n" + "      <ipVersion>4</ipVersion>\n"
            + "      <subnetId>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnetId>\n"
            + "      <subnetName>subnetName</subnetName>\n" + "   </subnets>\n" + "   <subnets>\n"
            + "      <allocationPools>\n" + "         <start/>\n" + "         <end/>\n" + "      </allocationPools>\n"
            + "      <cidr>107.239.52.0/24</cidr>\n" + "      <enableDHCP>true</enableDHCP>\n"
            + "      <gatewayIp>107.239.52.1</gatewayIp>\n" + "      <ipVersion>4</ipVersion>\n"
            + "      <subnetId>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnetId>\n"
            + "      <subnetName>subnetName</subnetName>\n" + "   </subnets>\n" + "   <skipAAI>true</skipAAI>\n"
            + "   <backout>true</backout>\n" + "   <failIfExists>false</failIfExists>\n" + "   <msoRequest>\n"
            + "      <requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "      <serviceInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</serviceInstanceId>\n"
            + "   </msoRequest>\n" + "   <messageId>messageId_generated</messageId>\n" + "   <notificationUrl/>\n"
            + "</createNetworkRequest>");

    String createNetworkRequestAlaCarte = ("<createNetworkRequest>\n" + "   <cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n"
            + "   <tenantId>7dd5365547234ee8937416c65507d266</tenantId>\n"
            + "   <networkId>49c86598-f766-46f8-84f8-8d1c1b10f9b4</networkId>\n"
            + "   <networkName>MNS-25180-L-01-dmz_direct_net_1</networkName>\n"
            + "   <networkType>CONTRAIL_EXTERNAL</networkType>\n"
            + "   <modelCustomizationUuid>f21df226-8093-48c3-be7e-0408fcda0422</modelCustomizationUuid>\n"
            + "   <networkTechnology>CONTRAIL</networkTechnology>\n" + "   <providerVlanNetwork>\n"
            + "      <physicalNetworkName>networkName</physicalNetworkName>\n" + "      <vlans>414,415</vlans>\n"
            + "   </providerVlanNetwork>\n" + "   <contrailNetwork>\n" + "      <shared>true</shared>\n"
            + "      <external>false</external>\n" + "      <routeTargets>13979:105757</routeTargets>\n"
            + "      <routeTargets>13979:105757</routeTargets>\n" + "      <policyFqdns>GN_EVPN_Test</policyFqdns>\n"
            + "      <routeTableFqdns>refFQDN1</routeTableFqdns>\n"
            + "      <routeTableFqdns>refFQDN2</routeTableFqdns>\n" + "   </contrailNetwork>\n" + "   <subnets>\n"
            + "      <allocationPools>\n" + "         <start/>\n" + "         <end/>\n" + "      </allocationPools>\n"
            + "      <cidr>107.239.52.0/24</cidr>\n" + "      <enableDHCP>true</enableDHCP>\n"
            + "      <gatewayIp>107.239.52.1</gatewayIp>\n" + "      <ipVersion>4</ipVersion>\n"
            + "      <subnetId>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnetId>\n"
            + "      <subnetName>subnetName</subnetName>\n" + "   </subnets>\n" + "   <subnets>\n"
            + "      <allocationPools>\n" + "         <start/>\n" + "         <end/>\n" + "      </allocationPools>\n"
            + "      <cidr>107.239.52.0/24</cidr>\n" + "      <enableDHCP>true</enableDHCP>\n"
            + "      <gatewayIp>107.239.52.1</gatewayIp>\n" + "      <ipVersion>4</ipVersion>\n"
            + "      <subnetId>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnetId>\n"
            + "      <subnetName>subnetName</subnetName>\n" + "   </subnets>\n" + "   <skipAAI>true</skipAAI>\n"
            + "   <backout>true</backout>\n" + "   <failIfExists>false</failIfExists>\n" + "   <networkParams>\n"
            + "      <some_user_param1>someValue1</some_user_param1>\n" + "   </networkParams>\n" + "   <msoRequest>\n"
            + "      <requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "      <serviceInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</serviceInstanceId>\n"
            + "   </msoRequest>\n" + "   <messageId>messageId_generated</messageId>\n" + "   <notificationUrl/>\n"
            + "</createNetworkRequest>");

    String createNetworkRequest_SRIOV = ("<createNetworkRequest>\n" + "   <cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n"
            + "   <tenantId>7dd5365547234ee8937416c65507d266</tenantId>\n"
            + "   <networkId>6cb1ae5a-d2db-4eb6-97bf-d52a506a53d8</networkId>\n"
            + "   <networkName>MSO_TEST_1702_A_HnportalProviderNetwork.HNPortalPROVIDERNETWORK.SR_IOV_Provider2_1_net_17</networkName>\n"
            + "   <networkType>CONTRAIL_EXTERNAL</networkType>\n"
            + "   <modelCustomizationUuid>sn5256d1-5a33-55df-13ab-12abad84e222</modelCustomizationUuid>\n"
            + "   <networkTechnology>AIC_SR_IOV</networkTechnology>\n" + "   <providerVlanNetwork>\n"
            + "      <physicalNetworkName>Physnet21</physicalNetworkName>\n" + "      <vlans/>\n"
            + "   </providerVlanNetwork>\n" + "   <subnets>\n" + "      <allocationPools>\n"
            + "         <start>192.168.6.3</start>\n" + "         <end>192.168.6.62</end>\n"
            + "      </allocationPools>\n" + "      <cidr>192.168.6.0/26</cidr>\n"
            + "      <enableDHCP>true</enableDHCP>\n" + "      <gatewayIp>192.168.6.1</gatewayIp>\n"
            + "      <ipVersion>4</ipVersion>\n" + "      <subnetId>10437</subnetId>\n"
            + "      <subnetName>MSO_TEST_1702_A_HnportalProviderNetwork.HNPortalPROVIDERNETWORK.SR_IOV_Provider2_1_net_17_S0</subnetName>\n"
            + "   </subnets>\n" + "   <skipAAI>true</skipAAI>\n" + "   <backout>true</backout>\n"
            + "   <failIfExists>false</failIfExists>\n" + "   <msoRequest>\n"
            + "      <requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "      <serviceInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</serviceInstanceId>\n"
            + "   </msoRequest>\n" + "   <messageId>messageId_generated</messageId>\n" + "   <notificationUrl/>\n"
            + "</createNetworkRequest>");

    String createNetworkRequest_noPhysicalName = ("<createNetworkRequest>\n"
            + "   <cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n"
            + "   <tenantId>7dd5365547234ee8937416c65507d266</tenantId>\n"
            + "   <networkId>49c86598-f766-46f8-84f8-8d1c1b10f9b4</networkId>\n"
            + "   <networkName>MNS-25180-L-01-dmz_direct_net_1</networkName>\n"
            + "   <networkType>CONTRAIL_EXTERNAL</networkType>\n"
            + "   <networkTechnology>CONTRAIL</networkTechnology>\n" + "   <providerVlanNetwork>\n"
            + "      <physicalNetworkName>networkName</physicalNetworkName>\n" + "      <vlans>414,415</vlans>\n"
            + "   </providerVlanNetwork>\n" + "   <contrailNetwork>\n" + "      <shared>true</shared>\n"
            + "      <external>false</external>\n" + "      <routeTargets>13979:105757</routeTargets>\n"
            + "      <routeTargets>13979:105757</routeTargets>\n" + "      <policyFqdns>GN_EVPN_Test</policyFqdns>\n"
            + "   </contrailNetwork>\n" + "   <subnets>\n" + "      <allocationPools>\n" + "         <start/>\n"
            + "         <end/>\n" + "      </allocationPools>\n" + "      <cidr>107.239.52.0/24</cidr>\n"
            + "      <enableDHCP>true</enableDHCP>\n" + "      <gatewayIp>107.239.52.1</gatewayIp>\n"
            + "      <ipVersion>4</ipVersion>\n" + "      <subnetId>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnetId>\n"
            + "      <subnetName>subnetName</subnetName>\n" + "   </subnets>\n" + "   <subnets>\n"
            + "      <allocationPools>\n" + "         <start/>\n" + "         <end/>\n" + "      </allocationPools>\n"
            + "      <cidr>107.239.52.0/24</cidr>\n" + "      <enableDHCP>true</enableDHCP>\n"
            + "      <gatewayIp>107.239.52.1</gatewayIp>\n" + "      <ipVersion>4</ipVersion>\n"
            + "      <subnetId>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnetId>\n"
            + "      <subnetName>subnetName</subnetName>\n" + "   </subnets>\n" + "   <skipAAI>true</skipAAI>\n"
            + "   <backout>true</backout>\n" + "   <failIfExists>false</failIfExists>\n" + "   <networkParams>\n"
            + "      <dhcp-enabled>true</dhcp-enabled>\n"
            + "      <serviceId>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</serviceId>\n"
            + "      <cidr-mask>true</cidr-mask>\n" + "      <backoutOnFailure>true</backoutOnFailure>\n"
            + "      <gateway-address>10.10.125.1</gateway-address>\n" + "   </networkParams>\n" + "   <msoRequest>\n"
            + "      <requestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</requestId>\n"
            + "      <serviceInstanceId>null</serviceInstanceId>\n" + "   </msoRequest>\n"
            + "   <messageId>messageId_generated</messageId>\n" + "   <notificationUrl/>\n"
            + "</createNetworkRequest>");

    String createNetworkResponseREST = ("<ns2:createNetworkResponse xmlns:ns2=\"http://org.onap.so/network\">\n"
            + "\t<networkId>MNS-25180-L-01-dmz_direct_net_1/2c88a3a9-69b9-43a7-ada6-1aca577c3641</networkId>\n"
            + "\t<neutronNetworkId>c4f4e878-cde0-4b15-ae9a-bda857759cea</neutronNetworkId>\n"
            + "    <networkFqdn>default-domain:MSOTest:GN_EVPN_direct_net_0_ST1</networkFqdn>\n"
            + "\t<networkStackId></networkStackId>\n" + "\t<networkCreated>true</networkCreated>\n" + "\t<subnetMap>\n"
            + "\t\t<entry>\n" + "\t\t\t<key>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</key>\n"
            + "\t\t\t<value>bd8e87c6-f4e2-41b8-b0bc-9596aa00cd73</value>\n" + "\t\t</entry>\n" + "\t\t<entry>\n"
            + "\t\t\t<key>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</key>\n"
            + "\t\t\t<value>bd8e87c6-f4e2-41b8-b0bc-9596aa00cd73</value>\n" + "\t\t</entry>\n" + "\t</subnetMap>\n"
            + "\t<rollback>\n"
            + "\t\t<networkId>MNS-25180-L-01-dmz_direct_net_1/2c88a3a9-69b9-43a7-ada6-1aca577c3641</networkId>\n"
            + "\t\t<neutronNetworkId>c4f4e878-cde0-4b15-ae9a-bda857759cea</neutronNetworkId>\n"
            + "\t\t<networkStackId></networkStackId>\n" + "\t\t<networkType>CONTRAIL_EXTERNAL</networkType>\n"
            + "\t\t<networkCreated>true</networkCreated>\n"
            + "\t\t<tenantId>7dd5365547234ee8937416c65507d266</tenantId>\n"
            + "\t\t<cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n" + "\t\t<msoRequest>\n"
            + "\t\t\t<requestId>1ef47428-cade-45bd-a103-0751e8b2deb0</requestId>\n"
            + "\t\t\t<serviceInstanceId></serviceInstanceId>\n" + "\t\t</msoRequest>\n" + "\t</rollback>\n"
            + "\t<messageId>messageId_generated</messageId>\n" + "</ns2:createNetworkResponse>");

    String createRollbackNetworkRequest = ("<rollbackNetworkRequest>\n" + "   <networkRollback>\n"
            + "      <networkId>MNS-25180-L-01-dmz_direct_net_1/2c88a3a9-69b9-43a7-ada6-1aca577c3641</networkId>\n"
            + "      <neutronNetworkId>c4f4e878-cde0-4b15-ae9a-bda857759cea</neutronNetworkId>\n"
            + "      <networkStackId/>\n" + "      <networkType>CONTRAIL_EXTERNAL</networkType>\n"
            + "      <networkCreated>true</networkCreated>\n"
            + "      <tenantId>7dd5365547234ee8937416c65507d266</tenantId>\n"
            + "      <cloudSiteId>RDM2WAGPLCP</cloudSiteId>\n" + "      <msoRequest>\n"
            + "         <requestId>1ef47428-cade-45bd-a103-0751e8b2deb0</requestId>\n"
            + "         <serviceInstanceId/>\n" + "      </msoRequest>\n" + "   </networkRollback>\n"
            + "</rollbackNetworkRequest>");

    String createNetworkResponse = ("<ns2:createNetworkResponse xmlns:ns2=\"http://org.onap.so/network\"\n"
            + "                                    xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
            + "   <networkId>MNS-25180-L-01-dmz_direct_net_1/2c88a3a9-69b9-43a7-ada6-1aca577c3641</networkId>\n"
            + "   <neutronNetworkId>c4f4e878-cde0-4b15-ae9a-bda857759cea</neutronNetworkId>\n"
            + "   <networkStackId>MNS-25180-L-01-dmz_direct_net_1/2c88a3a9-69b9-43a7-ada6-1aca577c3641</networkStackId>\n"
            + "\t<networkFqdn>default-domain:MSOTest:GN_EVPN_direct_net_0_ST1</networkFqdn>\n" + "   <subnetIdMap>\n"
            + "      <entry>\n" + "         <key>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</key>\n"
            + "         <value>bd8e87c6-f4e2-41b8-b0bc-9596aa00cd73</value>\n" + "      </entry>\n"
            + "   </subnetIdMap>\n" + "   <rollback>\n" + "      <cloudId>RDM2WAGPLCP</cloudId>\n"
            + "      <msoRequest>\n" + "         <requestId>1ef47428-cade-45bd-a103-0751e8b2deb0</requestId>\n"
            + "         <serviceInstanceId/>\n" + "      </msoRequest>\n"
            + "      <networkCreated>true</networkCreated>\n"
            + "      <networkId>MNS-25180-L-01-dmz_direct_net_1/2c88a3a9-69b9-43a7-ada6-1aca577c3641</networkId>\n"
            + "      <networkType>CONTRAIL_EXTERNAL</networkType>\n" + "      <networkUpdated>false</networkUpdated>\n"
            + "      <neutronNetworkId>c4f4e878-cde0-4b15-ae9a-bda857759cea</neutronNetworkId>\n"
            + "      <tenantId>7dd5365547234ee8937416c65507d266</tenantId>\n" + "   </rollback>\n"
            + "</ns2:createNetworkResponse>");

    String updateContrailAAIPayloadRequest = ("<l3-network xmlns=\"http://org.openecomp.aai.inventory/v9\">\n"
            + "   <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
            + "   <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
            + "   <network-type>CONTRAIL_EXTERNAL</network-type>\n" + "   <network-role>dmz_direct</network-role>\n"
            + "   <network-technology>Contrail</network-technology>\n"
            + "   <neutron-network-id>c4f4e878-cde0-4b15-ae9a-bda857759cea</neutron-network-id>\n"
            + "   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "   <network-role-instance>0</network-role-instance>\n"
            + "   <resource-version>l3-version</resource-version>\n"
            + "   <orchestration-status>Created</orchestration-status>\n"
            + "   <contrail-network-fqdn>default-domain:MSOTest:GN_EVPN_direct_net_0_ST1</contrail-network-fqdn>\n"
            + "   <physical-network-name>networkName</physical-network-name>\n"
            + "   <is-provider-network>false</is-provider-network>\n"
            + "   <is-shared-network>true</is-shared-network>\n"
            + "   <is-external-network>false</is-external-network>\n" + "   <subnets>\n" + "      <subnet>\n"
            + "         <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
            + "         <neutron-subnet-id>bd8e87c6-f4e2-41b8-b0bc-9596aa00cd73</neutron-subnet-id>\n"
            + "         <gateway-address>107.239.52.1</gateway-address>\n"
            + "         <network-start-address>107.239.52.0</network-start-address>\n"
            + "         <cidr-mask>24</cidr-mask>\n" + "         <ip-version>4</ip-version>\n"
            + "         <orchestration-status>Created</orchestration-status>\n"
            + "         <dhcp-enabled>true</dhcp-enabled>\n" + "         <subnet-role>ECOMP</subnet-role>\n"
            + "         <resource-version>1505857301954</resource-version>\n"
            + "         <subnet-name>subnetName</subnet-name>\n"
            + "         <ip-assignment-direction>true</ip-assignment-direction>\n" + "         <host-routes>\n"
            + "            <host-route>\n" + "               <host-route-id>string</host-route-id>\n"
            + "               <route-prefix>192.10.16.0/24</route-prefix>\n"
            + "               <next-hop>192.10.16.100/24</next-hop>\n"
            + "               <next-hop-type>ip-address</next-hop-type>\n"
            + "               <resource-version>1505857301954</resource-version>\n" + "            </host-route>\n"
            + "            <host-route>\n" + "               <host-route-id>string</host-route-id>\n"
            + "               <route-prefix>192.110.17.0/24</route-prefix>\n"
            + "               <next-hop>192.110.17.110/24</next-hop>\n"
            + "               <next-hop-type>ip-address</next-hop-type>\n"
            + "               <resource-version>1505857301954</resource-version>\n" + "            </host-route>\n"
            + "         </host-routes>\n" + "      </subnet>\n" + "      <subnet>\n"
            + "         <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
            + "         <neutron-subnet-id>bd8e87c6-f4e2-41b8-b0bc-9596aa00cd73</neutron-subnet-id>\n"
            + "         <gateway-address>107.239.52.1</gateway-address>\n"
            + "         <network-start-address>107.239.52.0</network-start-address>\n"
            + "         <cidr-mask>24</cidr-mask>\n" + "         <ip-version>4</ip-version>\n"
            + "         <orchestration-status>Created</orchestration-status>\n"
            + "         <dhcp-enabled>true</dhcp-enabled>\n"
            + "         <resource-version>1505857301954</resource-version>\n"
            + "         <subnet-name>subnetName</subnet-name>\n"
            + "         <ip-assignment-direction>true</ip-assignment-direction>\n" + "         <host-routes>\n"
            + "            <host-route>\n" + "               <host-route-id>string</host-route-id>\n"
            + "               <route-prefix>192.10.16.0/24</route-prefix>\n"
            + "               <next-hop>192.10.16.100/24</next-hop>\n"
            + "               <next-hop-type>ip-address</next-hop-type>\n"
            + "               <resource-version>1505857301954</resource-version>\n" + "            </host-route>\n"
            + "         </host-routes>\n" + "      </subnet>\n" + "   </subnets>\n" + "   <segmentation-assignments>\n"
            + "   \t<segmentation-assignment>\n" + "      <segmentation-id>414</segmentation-id>\n"
            + "      <resource-version>4132176</resource-version>\n" + "   \t</segmentation-assignment>\n"
            + "   \t<segmentation-assignment>\n" + "      <segmentation-id>415</segmentation-id>\n"
            + "      <resource-version>4132176</resource-version>\n" + "   \t</segmentation-assignment>\n"
            + "   </segmentation-assignments>\n" + "   <ctag-assignments>\n" + "      <ctag-assignment>\n"
            + "         <vlan-id-inner>inner</vlan-id-inner>\n"
            + "         <resource-version>ctag-version</resource-version>\n" + "         <relationship-list>\n"
            + "            <relationship>\n" + "               <related-to>tenant</related-to>\n"
            + "               <related-link>https://aai-ext1.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/897deadc2b954a6bac6d3c197fb3525e/</related-link>\n"
            + "               <relationship-data>\n"
            + "                  <relationship-key>tenant.tenant-id</relationship-key>\n"
            + "                  <relationship-value>897deadc2b954a6bac6d3c197fb3525e</relationship-value>\n"
            + "               </relationship-data>\n" + "               <related-to-property>\n"
            + "                  <property-key>tenant.tenant-name</property-key>\n"
            + "                  <property-value>MSOTest1</property-value>\n"
            + "               </related-to-property>\n" + "            </relationship>\n"
            + "            <relationship>\n" + "               <related-to>vpn-binding</related-to>\n"
            + "               <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/a290b841-f672-44dd-b9cd-6f8c20d7d8c8/</related-link>\n"
            + "               <relationship-data>\n"
            + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
            + "                  <relationship-value>a290b841-f672-44dd-b9cd-6f8c20d7d8c8</relationship-value>\n"
            + "               </relationship-data>\n" + "               <related-to-property>\n"
            + "                  <property-key>vpn-binding.vpn-name</property-key>\n"
            + "                  <property-value>oam_protected_net_6_MTN5_msotest2</property-value>\n"
            + "               </related-to-property>\n" + "            </relationship>\n"
            + "            <relationship>\n" + "               <related-to>vpn-binding</related-to>\n"
            + "               <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/24a4b507-853a-4a38-99aa-05fcc54be24d/</related-link>\n"
            + "               <relationship-data>\n"
            + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
            + "                  <relationship-value>24a4b507-853a-4a38-99aa-05fcc54be24d</relationship-value>\n"
            + "               </relationship-data>\n" + "               <related-to-property>\n"
            + "                  <property-key>vpn-binding.vpn-name</property-key>\n"
            + "                  <property-value>oam_protected_net_6_MTN5_msotest1</property-value>\n"
            + "               </related-to-property>\n" + "            </relationship>\n"
            + "         </relationship-list>\n" + "      </ctag-assignment>\n" + "   </ctag-assignments>\n"
            + "   <relationship-list>\n" + "      <relationship>\n" + "         <related-to>vpn-binding</related-to>\n"
            + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/</related-link>\n"
            + "         <relationship-data>\n" + "            <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
            + "            <relationship-value>85f015d0-2e32-4c30-96d2-87a1a27f8017</relationship-value>\n"
            + "         </relationship-data>\n" + "      </relationship>\n" + "      <relationship>\n"
            + "         <related-to>vpn-binding</related-to>\n"
            + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6/</related-link>\n"
            + "         <relationship-data>\n" + "            <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
            + "            <relationship-value>c980a6ef-3b88-49f0-9751-dbad8608d0a6</relationship-value>\n"
            + "         </relationship-data>\n" + "      </relationship>\n" + "      <relationship>\n"
            + "         <related-to>tenant</related-to>\n"
            + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/7dd5365547234ee8937416c65507d266/</related-link>\n"
            + "         <relationship-data>\n" + "            <relationship-key>tenant.tenant-id</relationship-key>\n"
            + "            <relationship-value>7dd5365547234ee8937416c65507d266</relationship-value>\n"
            + "         </relationship-data>\n" + "      </relationship>\n" + "      <relationship>\n"
            + "         <related-to>network-policy</related-to>\n"
            + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/network-policies/network-policy/cee6d136-e378-4678-a024-2cd15f0ee0cg</related-link>\n"
            + "         <relationship-data>\n"
            + "            <relationship-key>network-policy.network-policy-id</relationship-key>\n"
            + "            <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0cg</relationship-value>\n"
            + "         </relationship-data>\n" + "      </relationship>\n" + "      <relationship>\n"
            + "         <related-to>route-table-reference</related-to>\n"
            + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN1</related-link>\n"
            + "         <relationship-data>\n"
            + "            <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
            + "            <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
            + "         </relationship-data>\n" + "      </relationship>\n" + "      <relationship>\n"
            + "         <related-to>route-table-reference</related-to>\n"
            + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN2</related-link>\n"
            + "         <relationship-data>\n"
            + "            <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
            + "            <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
            + "         </relationship-data>\n" + "      </relationship>\n" + "   </relationship-list>\n"
            + "</l3-network>");

    String updateContrailAAIPayloadRequest_segmentation =
            ("<l3-network xmlns=\"http://org.openecomp.aai.inventory/v9\">\n"
                    + "   <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                    + "   <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "   <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "   <network-role>dmz_direct</network-role>\n"
                    + "   <network-technology>Contrail</network-technology>\n"
                    + "   <neutron-network-id>c4f4e878-cde0-4b15-ae9a-bda857759cea</neutron-network-id>\n"
                    + "   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "   <network-role-instance>0</network-role-instance>\n"
                    + "   <resource-version>l3-version</resource-version>\n"
                    + "   <orchestration-status>Created</orchestration-status>\n"
                    + "   <contrail-network-fqdn>default-domain:MSOTest:GN_EVPN_direct_net_0_ST1</contrail-network-fqdn>\n"
                    + "   <physical-network-name>networkName</physical-network-name>\n"
                    + "   <is-provider-network>false</is-provider-network>\n"
                    + "   <is-shared-network>true</is-shared-network>\n"
                    + "   <is-external-network>false</is-external-network>\n" + "   <subnets>\n" + "      <subnet>\n"
                    + "         <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "         <neutron-subnet-id>bd8e87c6-f4e2-41b8-b0bc-9596aa00cd73</neutron-subnet-id>\n"
                    + "         <gateway-address>107.239.52.1</gateway-address>\n"
                    + "         <network-start-address>107.239.52.0</network-start-address>\n"
                    + "         <cidr-mask>24</cidr-mask>\n" + "         <ip-version>4</ip-version>\n"
                    + "         <orchestration-status>Created</orchestration-status>\n"
                    + "         <dhcp-enabled>true</dhcp-enabled>\n"
                    + "         <subnet-name>subnetName</subnet-name>\n" + "      </subnet>\n" + "      <subnet>\n"
                    + "         <subnet-id>57e9a1ff-d14f-4071-a828-b19ae98eb2fc</subnet-id>\n"
                    + "         <neutron-subnet-id>bd8e87c6-f4e2-41b8-b0bc-9596aa00cd73</neutron-subnet-id>\n"
                    + "         <gateway-address>107.239.52.1</gateway-address>\n"
                    + "         <network-start-address>107.239.52.0</network-start-address>\n"
                    + "         <cidr-mask>24</cidr-mask>\n" + "         <ip-version>4</ip-version>\n"
                    + "         <orchestration-status>Created</orchestration-status>\n"
                    + "         <dhcp-enabled>true</dhcp-enabled>\n"
                    + "         <subnet-name>subnetName</subnet-name>\n" + "      </subnet>\n" + "   </subnets>\n"
                    + "   <segmentation-assignments>\n" + "      <segmentation-assignment>\n"
                    + "         <segmentation-id>1</segmentation-id>\n"
                    + "         <resource-version>1498507569188</resource-version>\n"
                    + "      </segmentation-assignment>\n" + "   </segmentation-assignments>\n"
                    + "   <ctag-assignments>\n" + "      <ctag-assignment>\n"
                    + "         <vlan-id-inner>inner</vlan-id-inner>\n"
                    + "         <resource-version>ctag-version</resource-version>\n" + "         <relationship-list>\n"
                    + "            <relationship>\n" + "               <related-to>tenant</related-to>\n"
                    + "               <related-link>https://aai-ext1.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/897deadc2b954a6bac6d3c197fb3525e/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "                  <relationship-value>897deadc2b954a6bac6d3c197fb3525e</relationship-value>\n"
                    + "               </relationship-data>\n" + "               <related-to-property>\n"
                    + "                  <property-key>tenant.tenant-name</property-key>\n"
                    + "                  <property-value>MSOTest1</property-value>\n"
                    + "               </related-to-property>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/a290b841-f672-44dd-b9cd-6f8c20d7d8c8/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>a290b841-f672-44dd-b9cd-6f8c20d7d8c8</relationship-value>\n"
                    + "               </relationship-data>\n" + "               <related-to-property>\n"
                    + "                  <property-key>vpn-binding.vpn-name</property-key>\n"
                    + "                  <property-value>oam_protected_net_6_MTN5_msotest2</property-value>\n"
                    + "               </related-to-property>\n" + "            </relationship>\n"
                    + "            <relationship>\n" + "               <related-to>vpn-binding</related-to>\n"
                    + "               <related-link>https://aai-ext1.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/24a4b507-853a-4a38-99aa-05fcc54be24d/</related-link>\n"
                    + "               <relationship-data>\n"
                    + "                  <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "                  <relationship-value>24a4b507-853a-4a38-99aa-05fcc54be24d</relationship-value>\n"
                    + "               </relationship-data>\n" + "               <related-to-property>\n"
                    + "                  <property-key>vpn-binding.vpn-name</property-key>\n"
                    + "                  <property-value>oam_protected_net_6_MTN5_msotest1</property-value>\n"
                    + "               </related-to-property>\n" + "            </relationship>\n"
                    + "         </relationship-list>\n" + "      </ctag-assignment>\n" + "   </ctag-assignments>\n"
                    + "   <relationship-list>\n" + "      <relationship>\n"
                    + "         <related-to>vpn-binding</related-to>\n"
                    + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/</related-link>\n"
                    + "         <relationship-data>\n"
                    + "            <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "            <relationship-value>85f015d0-2e32-4c30-96d2-87a1a27f8017</relationship-value>\n"
                    + "         </relationship-data>\n" + "      </relationship>\n" + "      <relationship>\n"
                    + "         <related-to>vpn-binding</related-to>\n"
                    + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6/</related-link>\n"
                    + "         <relationship-data>\n"
                    + "            <relationship-key>vpn-binding.vpn-id</relationship-key>\n"
                    + "            <relationship-value>c980a6ef-3b88-49f0-9751-dbad8608d0a6</relationship-value>\n"
                    + "         </relationship-data>\n" + "      </relationship>\n" + "      <relationship>\n"
                    + "         <related-to>tenant</related-to>\n"
                    + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/cloud-infrastructure/tenants/tenant/7dd5365547234ee8937416c65507d266/</related-link>\n"
                    + "         <relationship-data>\n"
                    + "            <relationship-key>tenant.tenant-id</relationship-key>\n"
                    + "            <relationship-value>7dd5365547234ee8937416c65507d266</relationship-value>\n"
                    + "         </relationship-data>\n" + "      </relationship>\n" + "      <relationship>\n"
                    + "         <related-to>network-policy</related-to>\n"
                    + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/network-policies/network-policy/cee6d136-e378-4678-a024-2cd15f0ee0cg</related-link>\n"
                    + "         <relationship-data>\n"
                    + "            <relationship-key>network-policy.network-policy-id</relationship-key>\n"
                    + "            <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0cg</relationship-value>\n"
                    + "         </relationship-data>\n" + "      </relationship>\n" + "      <relationship>\n"
                    + "         <related-to>route-table-reference</related-to>\n"
                    + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN1</related-link>\n"
                    + "         <relationship-data>\n"
                    + "            <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
                    + "            <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
                    + "         </relationship-data>\n" + "      </relationship>\n" + "      <relationship>\n"
                    + "         <related-to>route-table-reference</related-to>\n"
                    + "         <related-link>https://aai-app-e2e.test.com:8443/aai/v8/network/route-table-references/route-table-reference/refFQDN2</related-link>\n"
                    + "         <relationship-data>\n"
                    + "            <relationship-key>route-table-reference.route-table-reference-id</relationship-key>\n"
                    + "            <relationship-value>cee6d136-e378-4678-a024-2cd15f0ee0hi</relationship-value>\n"
                    + "         </relationship-data>\n" + "      </relationship>\n" + "   </relationship-list>\n"
                    + "</l3-network>");

    String updateContrailAAIResponse =
            ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
                    + "                   statusCode=\"200\">\n" + "   <rest:headers>\n"
                    + "      <rest:header name=\"Date\" value=\"Thu,10 Mar 2016 00:01:18 GMT\"/>\n"
                    + "      <rest:header name=\"Content-Length\" value=\"0\"/>\n"
                    + "      <rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
                    + "      <rest:header name=\"X-AAI-TXID\" value=\"mtcnjv9aaas03-20160310-00:01:18:551-132672\"/>\n"
                    + "      <rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
                    + "      <rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "   </rest:headers>\n"
                    + "</rest:RESTResponse>");

    String createNetworkErrorResponse = ("<createNetworkError>\n"
            + "\t\t <messageId>680bd458-5ec1-4a16-b77c-509022e53450</messageId><category>INTERNAL</category>\n"
            + "\t\t <message>400 Bad Request: The server could not comply with the request since it is either malformed or otherwise incorrect., error.type=StackValidationFailed, error.message=Property error: : resources.network.properties: : Unknown Property network_ipam_refs_data</message>\n"
            + "\t\t <rolledBack>true</rolledBack>\n" + "\t   </createNetworkError>");

    String networkException500 =
            ("<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body><soap:Fault><faultcode>soap:VersionMismatch</faultcode><faultstring>\"http://org.onap.so/network\", the namespace on the \"createNetworkContrail\" element, is not a valid SOAP version.</faultstring></soap:Fault></soap:Body></soap:Envelope>");

    String aaiResponse = ("<rest:RESTResponse xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
            + "\t\t\t\t\t statusCode=\"200\">\n" + "\t <rest:headers>\n"
            + "\t\t<rest:header name=\"Transfer-Encoding\" value=\"chunked\"/>\n"
            + "\t\t<rest:header name=\"Date\" value=\"Sat,30 Jan 2016 20:09:24 GMT\"/>\n"
            + "\t\t<rest:header name=\"Expires\" value=\"Thu,01 Jan 1970 00:00:00 UTC\"/>\n"
            + "\t\t<rest:header name=\"X-AAI-TXID\"\n"
            + "\t\t\t\t\t value=\"localhost-20160130-20:09:24:814-165843\"/>\n"
            + "\t\t<rest:header name=\"Content-Type\" value=\"application/xml\"/>\n"
            + "\t\t<rest:header name=\"Server\" value=\"Apache-Coyote/1.1\"/>\n"
            + "\t\t<rest:header name=\"Cache-Control\" value=\"private\"/>\n" + "\t </rest:headers>\n"
            + "\t <rest:payload contentType=\"text/xml\">\n"
            + "\t\t<l3-network xmlns=\"http://org.openecomp.aai.inventory/v3\">\n"
            + "\t\t   <network-id>bdc5efe8-404a-409b-85f6-0dcc9eebae30</network-id>\n"
            + "\t\t   <network-name>HSL_direct_net_2</network-name>\n"
            + "\t\t   <network-type>CONTRAIL_BASIC</network-type>\n"
            + "\t\t   <network-role>HSL_direct</network-role>\n"
            + "\t\t   <network-technology>contrail</network-technology>\n"
            + "\t\t   <neutron-network-id>8bbd3edf-b835-4610-96a2-a5cafa029042</neutron-network-id>\n"
            + "\t\t   <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
            + "\t\t   <orchestration-status>active</orchestration-status>\n"
            + "\t\t   <heat-stack-id>HSL_direct_net_2/57594a56-1c92-4a38-9caa-641c1fa3d4b6</heat-stack-id>\n"
            + "\t\t   <subnets>\n" + "\t\t\t  <subnet>\n"
            + "\t\t\t\t <subnet-id>ea5f2a2c-604f-47ff-a9c5-253ee4f0ef0a</subnet-id>\n"
            + "\t\t\t\t <neutron-subnet-id>5a77fdc2-7789-4649-a1b9-6eaf1db1813a</neutron-subnet-id>\n"
            + "\t\t\t\t <gateway-address>172.16.34.1</gateway-address>\n"
            + "\t\t\t\t <network-start-address>172.16.34.0</network-start-address>\n"
            + "\t\t\t\t <cidr-mask>28</cidr-mask>\n" + "\t\t\t\t <ip-version>4</ip-version>\n"
            + "\t\t\t\t <orchestration-status>active</orchestration-status>\n"
            + "\t\t\t\t <dhcp-enabled>true</dhcp-enabled>\n" + "\t\t\t\t <relationship-list/>\n" + "\t\t\t  </subnet>\n"
            + "\t\t   </subnets>\n" + "\t\t   <relationship-list>\n" + "\t\t\t  <relationship>\n"
            + "\t\t\t\t <related-to>tenant</related-to>\n"
            + "\t\t\t\t <related-link>https://aai-app-e2e.test.com:8443/aai/v3/cloud-infrastructure/tenants/tenant/e81d842d3e8b45c5a59f57cd76af3aaf/</related-link>\n"
            + "\t\t\t\t <relationship-data>\n" + "\t\t\t\t\t<relationship-key>tenant.tenant-id</relationship-key>\n"
            + "\t\t\t\t\t<relationship-value>e81d842d3e8b45c5a59f57cd76af3aaf</relationship-value>\n"
            + "\t\t\t\t </relationship-data>\n" + "\t\t\t  </relationship>\n" + "\t\t   </relationship-list>\n"
            + "\t\t</l3-network>\n" + "\t </rest:payload>\n" + "  </rest:RESTResponse>");

    String assignSDNCRequest =
            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                  xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                    + "                                  xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <sdncadapter:RequestHeader>\n"
                    + "      <sdncadapter:RequestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</sdncadapter:RequestId>\n"
                    + "      <sdncadapter:SvcInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</sdncadapter:SvcInstanceId>\n"
                    + "      <sdncadapter:SvcAction>assign</sdncadapter:SvcAction>\n"
                    + "      <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>\n"
                    + "      <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                    + "   </sdncadapter:RequestHeader>\n" + "   <aetgt:SDNCRequestData>\n"
                    + "      <request-information>\n"
                    + "         <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "         <request-action>NetworkActivateRequest</request-action>\n"
                    + "         <source>VID</source>\n" + "         <notification-url/>\n"
                    + "         <order-number/>\n" + "         <order-version/>\n" + "      </request-information>\n"
                    + "      <service-information>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <service-type>MSO-dev-service-type</service-type>\n"
                    + "         <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
                    + "         <subscriber-name>MSO_1610_dev</subscriber-name>\n" + "      </service-information>\n"
                    + "      <network-request-information>\n" + "         <network-id>networkId</network-id>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <tenant>7dd5365547234ee8937416c65507d266</tenant>\n"
                    + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "      </network-request-information>\n" + "   </aetgt:SDNCRequestData>\n"
                    + "</aetgt:SDNCAdapterWorkflowRequest>");

    String assignSDNCRequest_decodeUrlLink =
            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                  xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                    + "                                  xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <sdncadapter:RequestHeader>\n"
                    + "      <sdncadapter:RequestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</sdncadapter:RequestId>\n"
                    + "      <sdncadapter:SvcInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</sdncadapter:SvcInstanceId>\n"
                    + "      <sdncadapter:SvcAction>assign</sdncadapter:SvcAction>\n"
                    + "      <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>\n"
                    + "      <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                    + "   </sdncadapter:RequestHeader>\n" + "   <aetgt:SDNCRequestData>\n"
                    + "      <request-information>\n"
                    + "         <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "         <request-action>NetworkActivateRequest</request-action>\n"
                    + "         <source>VID</source>\n" + "         <notification-url/>\n"
                    + "         <order-number/>\n" + "         <order-version/>\n" + "      </request-information>\n"
                    + "      <service-information>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <service-type>VIRTUAL USP</service-type>\n"
                    + "         <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
                    + "         <subscriber-name>MSO_1610_dev</subscriber-name>\n" + "      </service-information>\n"
                    + "      <network-request-information>\n" + "         <network-id>networkId</network-id>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <tenant>7dd5365547234ee8937416c65507d266</tenant>\n"
                    + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "      </network-request-information>\n" + "   </aetgt:SDNCRequestData>\n"
                    + "</aetgt:SDNCAdapterWorkflowRequest>");

    String assignRpcSDNCRequest =
            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                  xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <sdncadapter:RequestHeader>\n"
                    + "      <sdncadapter:RequestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</sdncadapter:RequestId>\n"
                    + "      <sdncadapter:SvcInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</sdncadapter:SvcInstanceId>\n"
                    + "      <sdncadapter:SvcAction>assign</sdncadapter:SvcAction>\n"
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
                    + "         <subscriber-name>MSO_1610_dev</subscriber-name>\n" + "      </service-information>\n"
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

    String activateSDNCRequest =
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
                    + "         <subscriber-name>MSO_1610_dev</subscriber-name>\n" + "      </service-information>\n"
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

    String assignResponse =
            ("<sdncadapterworkflow:SDNCAdapterWorkflowResponse xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\" xmlns:tag0=\"http://org.onap/workflow/sdnc/adapter/schema/v1\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"> <sdncadapterworkflow:response-data> <tag0:CallbackHeader> <tag0:RequestId>006927ca-f5a3-47fd-880c-dfcbcd81a093</tag0:RequestId> <tag0:ResponseCode>200</tag0:ResponseCode> <tag0:ResponseMessage>OK</tag0:ResponseMessage> </tag0:CallbackHeader> <tag0:RequestData xsi:type=\"xs:string\"><output xmlns=\"com:att:sdnctl:vnf\"><response-code>200</response-code><svc-request-id>006927ca-f5a3-47fd-880c-dfcbcd81a093</svc-request-id><ack-final-indicator>Y</ack-final-indicator><service-information><subscriber-name>notsurewecare</subscriber-name><service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id><service-instance-id>GN_EVPN_direct_net_0_ST_noGW</service-instance-id></service-information><network-information><network-id>8abc633a-810b-4ca5-8b3a-09511d13a2ce</network-id></network-information></output></tag0:RequestData> </sdncadapterworkflow:response-data> </sdncadapterworkflow:SDNCAdapterWorkflowResponse>");

    String sdncRollbackRequest =
            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                  xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                    + "                                  xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <sdncadapter:RequestHeader>\n"
                    + "      <sdncadapter:RequestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</sdncadapter:RequestId>\n"
                    + "      <sdncadapter:SvcInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</sdncadapter:SvcInstanceId>\n"
                    + "      <sdncadapter:SvcAction>rollback</sdncadapter:SvcAction>\n"
                    + "      <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>\n"
                    + "      <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                    + "   </sdncadapter:RequestHeader>\n" + "   <aetgt:SDNCRequestData>\n"
                    + "      <request-information>\n"
                    + "         <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "         <request-action>NetworkActivateRequest</request-action>\n"
                    + "         <source>VID</source>\n" + "         <notification-url/>\n"
                    + "         <order-number/>\n" + "         <order-version/>\n" + "      </request-information>\n"
                    + "      <service-information>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <service-type>MSO-dev-service-type</service-type>\n"
                    + "         <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
                    + "         <subscriber-name>MSO_1610_dev</subscriber-name>\n" + "      </service-information>\n"
                    + "      <network-request-information>\n"
                    + "         <network-id>8abc633a-810b-4ca5-8b3a-09511d13a2ce</network-id>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <tenant>7dd5365547234ee8937416c65507d266</tenant>\n"
                    + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "      </network-request-information>\n" + "   </aetgt:SDNCRequestData>\n"
                    + "</aetgt:SDNCAdapterWorkflowRequest>");

    String sdncRpcRollbackRequest =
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
                    + "         <subscriber-name>MSO_1610_dev</subscriber-name>\n" + "      </service-information>\n"
                    + "      <network-information>\n"
                    + "         <network-id>8abc633a-810b-4ca5-8b3a-09511d13a2ce</network-id>\n"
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

    String sdncActivateRollbackRequest =
            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                  xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <sdncadapter:RequestHeader>\n"
                    + "      <sdncadapter:RequestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</sdncadapter:RequestId>\n"
                    + "      <sdncadapter:SvcInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</sdncadapter:SvcInstanceId>\n"
                    + "      <sdncadapter:SvcAction>deactivate</sdncadapter:SvcAction>\n"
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
                    + "         <subscriber-name>MSO_1610_dev</subscriber-name>\n" + "      </service-information>\n"
                    + "      <network-information>\n"
                    + "         <network-id>8abc633a-810b-4ca5-8b3a-09511d13a2ce</network-id>\n"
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
                    + "                                   xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "   <sdncadapterworkflow:response-data>\n"
                    + "<tag0:CallbackHeader xmlns:tag0=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <tag0:RequestId>745b1b50-e39e-4685-9cc8-c71f0bde8bf0</tag0:RequestId>\n"
                    + "   <tag0:ResponseCode>200</tag0:ResponseCode>\n"
                    + "   <tag0:ResponseMessage>OK</tag0:ResponseMessage>\n" + "</tag0:CallbackHeader>\n"
                    + "   <tag0:RequestData xmlns:tag0=\"http://org.onap/workflow/sdnc/adapter/schema/v1\"\n"
                    + "                  xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"\n"
                    + "                  xsi:type=\"xs:string\">&lt;output xmlns=\"com:att:sdnctl:vnf\"&gt;&lt;svc-request-id&gt;00703dc8-71ff-442d-a4a8-3adc5beef6a9&lt;/svc-request-id&gt;&lt;response-code&gt;200&lt;/response-code&gt;&lt;ack-final-indicator&gt;Y&lt;/ack-final-indicator&gt;&lt;network-information&gt;&lt;network-id&gt;49c86598-f766-46f8-84f8-8d1c1b10f9b4&lt;/network-id&gt;&lt;/network-information&gt;&lt;service-information&gt;&lt;service-type&gt;a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb&lt;/service-type&gt;&lt;service-instance-id&gt;MNS-25180-L-01-dmz_direct_net_1&lt;/service-instance-id&gt;&lt;subscriber-name&gt;notsurewecare&lt;/subscriber-name&gt;&lt;/service-information&gt;&lt;/output&gt;</tag0:RequestData>\n"
                    + "   </sdncadapterworkflow:response-data>\n" + "</aetgt:SDNCAdapterWorkflowResponse>");

    String sdncAdapterWorkflowResponse_Error =
            ("<sdncadapterworkflow:SDNCAdapterWorkflowResponse xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                                 xmlns:tag0=\"http://org.onap/workflow/sdnc/adapter/schema/v1\"\n"
                    + "                                                 xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"\n"
                    + "                                                 xmlns=\"com:att:sdnctl:vnf\">\n"
                    + "   <sdncadapterworkflow:response-data>\n" + "      <tag0:RequestData xsi:type=\"xs:string\">\n"
                    + "         <output>\n" + "            <response-code>400</response-code>\n"
                    + "            <response-message>Error writing to l3-netework</response-message>\n"
                    + "            <ack-final-indicator>Y</ack-final-indicator>\n"
                    + "            <svc-request-id>c79240d8-34b5-4853-af69-2021928dba00</svc-request-id>\n"
                    + "         </output>\n" + "      </tag0:RequestData>\n"
                    + "   </sdncadapterworkflow:response-data>\n"
                    + "</sdncadapterworkflow:SDNCAdapterWorkflowResponse>");

    String expected_sdncAdapterWorkflowResponse_Error =
            ("<sdncadapterworkflow:SDNCAdapterWorkflowResponse xmlns=\"com:att:sdnctl:vnf\"\n"
                    + "                                                 xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                                 xmlns:tag0=\"http://org.onap/workflow/sdnc/adapter/schema/v1\"\n"
                    + "                                                 xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">\n"
                    + "   <sdncadapterworkflow:response-data>\n" + "      <tag0:RequestData xsi:type=\"xs:string\">\n"
                    + "         <output>\n" + "            <response-code>400</response-code>\n"
                    + "            <response-message>Error writing to l3-netework</response-message>\n"
                    + "            <ack-final-indicator>Y</ack-final-indicator>\n"
                    + "            <svc-request-id>c79240d8-34b5-4853-af69-2021928dba00</svc-request-id>\n"
                    + "         </output>\n" + "      </tag0:RequestData>\n"
                    + "   </sdncadapterworkflow:response-data>\n"
                    + "</sdncadapterworkflow:SDNCAdapterWorkflowResponse>");

    String sdncAdapterWorkflowFormattedResponse =
            ("<aetgt:SDNCAdapterWorkflowResponse xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                   xmlns=\"com:att:sdnctl:vnf\">\n"
                    + "   <aetgt:response-data>\n" + "      <output>\n"
                    + "         <svc-request-id>00703dc8-71ff-442d-a4a8-3adc5beef6a9</svc-request-id>\n"
                    + "         <response-code>200</response-code>\n"
                    + "         <ack-final-indicator>Y</ack-final-indicator>\n" + "         <network-information>\n"
                    + "            <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                    + "         </network-information>\n" + "         <service-information>\n"
                    + "            <service-type>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-type>\n"
                    + "            <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
                    + "            <subscriber-name>notsurewecare</subscriber-name>\n"
                    + "         </service-information>\n" + "      </output>\n" + "   </aetgt:response-data>\n"
                    + "</aetgt:SDNCAdapterWorkflowResponse>");

    String sdncAdapterWorkflowAssignResponse =
            ("<sdncadapterworkflow:SDNCAdapterWorkflowResponse xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                                 xmlns:tag0=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\"\n"
                    + "                                                 xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">\n"
                    + "\t<sdncadapterworkflow:response-data>\n" + "\t\t<tag0:CallbackHeader>\n"
                    + "\t\t\t<tag0:RequestId>79ec9006-3695-4fcc-93a8-be6f9e248beb</tag0:RequestId>\n"
                    + "\t\t\t<tag0:ResponseCode>200</tag0:ResponseCode>\n"
                    + "\t\t\t<tag0:ResponseMessage>OK</tag0:ResponseMessage>\n" + "\t\t</tag0:CallbackHeader>\n"
                    + "\t\t<tag0:RequestData xsi:type=\"xs:string\">\n"
                    + "\t\t\t<output xmlns=\"org:onap:sdnc:northbound:generic-resource\">\n"
                    + "\t\t\t\t<response-message/>\n"
                    + "\t\t\t\t<svc-request-id>79ec9006-3695-4fcc-93a8-be6f9e248beb</svc-request-id>\n"
                    + "\t\t\t\t<service-response-information>\n"
                    + "\t\t\t\t\t<instance-id>f805ec2b-b4d8-473e-8325-67f110139e5d</instance-id>\n"
                    + "\t\t\t\t</service-response-information>\n" + "\t\t\t\t<response-code>200</response-code>\n"
                    + "\t\t\t\t<network-response-information>\n"
                    + "\t\t\t\t\t<instance-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</instance-id>\n"
                    + "\t\t\t\t\t<object-path>restconf/config/GENERIC-RESOURCE-API:services/service/f805ec2b-b4d8-473e-8325-67f110139e5d/service-data/networks/network/f7e4db56-aab5-4065-8e65-cec1cd1de24f</object-path>\n"
                    + "\t\t\t\t</network-response-information>\n"
                    + "\t\t\t\t<ack-final-indicator>Y</ack-final-indicator>\n" + "\t\t\t</output>\n"
                    + "\t\t</tag0:RequestData>\n" + "\t</sdncadapterworkflow:response-data>\n"
                    + "</sdncadapterworkflow:SDNCAdapterWorkflowResponse>");

    String rollbackNetworkRequest =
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

    String rollbackActivateSDNCRequest =
            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                  xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                    + "                                  xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <sdncadapter:RequestHeader>\n"
                    + "      <sdncadapter:RequestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</sdncadapter:RequestId>\n"
                    + "      <sdncadapter:SvcInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</sdncadapter:SvcInstanceId>\n"
                    + "      <sdncadapter:SvcAction>rollback</sdncadapter:SvcAction>\n"
                    + "      <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>\n"
                    + "      <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                    + "   </sdncadapter:RequestHeader>\n" + "   <aetgt:SDNCRequestData>\n"
                    + "      <request-information>\n"
                    + "         <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "         <request-action>CreateNetworkInstance</request-action>\n"
                    + "         <source>VID</source>\n" + "         <notification-url/>\n"
                    + "         <order-number/>\n" + "         <order-version/>\n" + "      </request-information>\n"
                    + "      <service-information>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <service-type>MSO-dev-service-type</service-type>\n"
                    + "         <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
                    + "         <subscriber-name>MSO_1610_dev</subscriber-name>\n" + "      </service-information>\n"
                    + "      <network-information>\n"
                    + "         <network-id>8abc633a-810b-4ca5-8b3a-09511d13a2ce</network-id>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <onap-model-information>\n"
                    + "            <model-invariant-uuid>invariant-uuid</model-invariant-uuid>\n"
                    + "            <model-customization-uuid>customization-uuid</model-customization-uuid>\n"
                    + "            <model-uuid>uuid</model-uuid>\n"
                    + "            <model-version>version</model-version>\n"
                    + "            <model-name>CONTRAIL_EXTERNAL</model-name>\n"
                    + "         </onap-model-information>\n" + "      </network-information>\n"
                    + "      <network-request-information>\n"
                    + "         <network-id>8abc633a-810b-4ca5-8b3a-09511d13a2ce</network-id>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <tenant>7dd5365547234ee8937416c65507d266</tenant>\n"
                    + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "      </network-request-information>\n" + "   </aetgt:SDNCRequestData>\n"
                    + "</aetgt:SDNCAdapterWorkflowRequest>");

    String rollbackSDNCRequest =
            ("<aetgt:SDNCAdapterWorkflowRequest xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                  xmlns:ns5=\"http://org.onap/so/request/types/v1\"\n"
                    + "                                  xmlns:sdncadapter=\"http://org.onap.so/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <sdncadapter:RequestHeader>\n"
                    + "      <sdncadapter:RequestId>88f65519-9a38-4c4b-8445-9eb4a5a5af56</sdncadapter:RequestId>\n"
                    + "      <sdncadapter:SvcInstanceId>f70e927b-6087-4974-9ef8-c5e4d5847ca4</sdncadapter:SvcInstanceId>\n"
                    + "      <sdncadapter:SvcAction>rollback</sdncadapter:SvcAction>\n"
                    + "      <sdncadapter:SvcOperation>network-topology-operation</sdncadapter:SvcOperation>\n"
                    + "      <sdncadapter:CallbackUrl>sdncCallback</sdncadapter:CallbackUrl>\n"
                    + "   </sdncadapter:RequestHeader>\n" + "   <aetgt:SDNCRequestData>\n"
                    + "      <request-information>\n"
                    + "         <request-id>88f65519-9a38-4c4b-8445-9eb4a5a5af56</request-id>\n"
                    + "         <request-action>CreateNetworkInstance</request-action>\n"
                    + "         <source>VID</source>\n" + "         <notification-url/>\n"
                    + "         <order-number/>\n" + "         <order-version/>\n" + "      </request-information>\n"
                    + "      <service-information>\n"
                    + "         <service-id>a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb</service-id>\n"
                    + "         <service-type>MSO-dev-service-type</service-type>\n"
                    + "         <service-instance-id>f70e927b-6087-4974-9ef8-c5e4d5847ca4</service-instance-id>\n"
                    + "         <subscriber-name>MSO_1610_dev</subscriber-name>\n" + "      </service-information>\n"
                    + "      <network-information>\n"
                    + "         <network-id>8abc633a-810b-4ca5-8b3a-09511d13a2ce</network-id>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <onap-model-information>\n"
                    + "            <model-invariant-uuid>invariant-uuid</model-invariant-uuid>\n"
                    + "            <model-customization-uuid>customization-uuid</model-customization-uuid>\n"
                    + "            <model-uuid>uuid</model-uuid>\n"
                    + "            <model-version>version</model-version>\n"
                    + "            <model-name>CONTRAIL_EXTERNAL</model-name>\n"
                    + "         </onap-model-information>\n" + "      </network-information>\n"
                    + "      <network-request-information>\n"
                    + "         <network-id>8abc633a-810b-4ca5-8b3a-09511d13a2ce</network-id>\n"
                    + "         <network-type>CONTRAIL_EXTERNAL</network-type>\n"
                    + "         <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                    + "         <tenant>7dd5365547234ee8937416c65507d266</tenant>\n"
                    + "         <aic-cloud-region>RDM2WAGPLCP</aic-cloud-region>\n"
                    + "      </network-request-information>\n" + "   </aetgt:SDNCRequestData>\n"
                    + "</aetgt:SDNCAdapterWorkflowRequest>");

    // - - - - - - - -

    @BeforeClass
    public static void initEnv() {
        MockEnvironment environment = new MockEnvironment().withProperty("aai.endpoint", "http://localhost:8090")
                .withProperty("mso.workflow.global.default.aai.version", "14")
                .withProperty("mso.workflow.global.default.aai.namespace", "http://org.openecomp.aai.inventory/");
        new UrnPropertiesReader().setEnvironment(environment);
    }

    @AfterClass
    public static void cleanupEnv() {
        new UrnPropertiesReader().setEnvironment(null);
    }

    @Before
    public void init() {
        MockitoAnnotations.initMocks(this);
    }

    public void initializeVariables(DelegateExecution mockExecution) {

        verify(mockExecution).setVariable(Prefix + "networkRequest", "");
        verify(mockExecution).setVariable(Prefix + "rollbackEnabled", null);
        verify(mockExecution).setVariable(Prefix + "networkInputs", "");
        // verify(mockExecution).setVariable(Prefix + "requestId", "")
        verify(mockExecution).setVariable(Prefix + "messageId", "");
        verify(mockExecution).setVariable(Prefix + "source", "");
        verify(mockExecution).setVariable("BasicAuthHeaderValuePO", "");
        verify(mockExecution).setVariable("BasicAuthHeaderValueSDNC", "");
        verify(mockExecution).setVariable(Prefix + "serviceInstanceId", "");
        verify(mockExecution).setVariable("GENGS_type", "");
        verify(mockExecution).setVariable(Prefix + "rsrc_endpoint", null);
        verify(mockExecution).setVariable(Prefix + "networkOutputs", "");
        verify(mockExecution).setVariable(Prefix + "networkId", "");
        verify(mockExecution).setVariable(Prefix + "networkName", "");

        // AAI query Name
        verify(mockExecution).setVariable(Prefix + "queryNameAAIRequest", "");
        verify(mockExecution).setVariable(Prefix + "queryNameAAIResponse", "");
        verify(mockExecution).setVariable(Prefix + "aaiNameReturnCode", "");
        verify(mockExecution).setVariable(Prefix + "isAAIqueryNameGood", false);

        // AAI query Cloud Region
        verify(mockExecution).setVariable(Prefix + "queryCloudRegionRequest", "");
        verify(mockExecution).setVariable(Prefix + "queryCloudRegionReturnCode", "");
        verify(mockExecution).setVariable(Prefix + "queryCloudRegionResponse", "");
        verify(mockExecution).setVariable(Prefix + "cloudRegionPo", "");
        verify(mockExecution).setVariable(Prefix + "cloudRegionSdnc", "");
        verify(mockExecution).setVariable(Prefix + "isCloudRegionGood", false);

        // AAI query Id
        verify(mockExecution).setVariable(Prefix + "queryIdAAIRequest", "");
        verify(mockExecution).setVariable(Prefix + "queryIdAAIResponse", "");
        verify(mockExecution).setVariable(Prefix + "aaiIdReturnCode", "");

        // AAI query vpn binding
        verify(mockExecution).setVariable(Prefix + "queryVpnBindingAAIRequest", "");
        verify(mockExecution).setVariable(Prefix + "queryVpnBindingAAIResponse", "");
        verify(mockExecution).setVariable(Prefix + "aaiQqueryVpnBindingReturnCode", "");
        verify(mockExecution).setVariable(Prefix + "vpnBindings", null);
        verify(mockExecution).setVariable(Prefix + "vpnCount", 0);
        verify(mockExecution).setVariable(Prefix + "routeCollection", "");

        // AAI query network policy
        verify(mockExecution).setVariable(Prefix + "queryNetworkPolicyAAIRequest", "");
        verify(mockExecution).setVariable(Prefix + "queryNetworkPolicyAAIResponse", "");
        verify(mockExecution).setVariable(Prefix + "aaiQqueryNetworkPolicyReturnCode", "");
        verify(mockExecution).setVariable(Prefix + "networkPolicyUriList", null);
        verify(mockExecution).setVariable(Prefix + "networkPolicyCount", 0);
        verify(mockExecution).setVariable(Prefix + "networkCollection", "");

        // AAI query route table reference
        verify(mockExecution).setVariable(Prefix + "queryNetworkTableRefAAIRequest", "");
        verify(mockExecution).setVariable(Prefix + "queryNetworkTableRefAAIResponse", "");
        verify(mockExecution).setVariable(Prefix + "aaiQqueryNetworkTableRefReturnCode", "");
        verify(mockExecution).setVariable(Prefix + "networkTableRefUriList", null);
        verify(mockExecution).setVariable(Prefix + "networkTableRefCount", 0);
        verify(mockExecution).setVariable(Prefix + "tableRefCollection", "");

        // AAI requery Id
        verify(mockExecution).setVariable(Prefix + "requeryIdAAIRequest", "");
        verify(mockExecution).setVariable(Prefix + "requeryIdAAIResponse", "");
        verify(mockExecution).setVariable(Prefix + "aaiRequeryIdReturnCode", "");

        // AAI update contrail
        verify(mockExecution).setVariable(Prefix + "updateContrailAAIUrlRequest", "");
        verify(mockExecution).setVariable(Prefix + "updateContrailAAIPayloadRequest", "");
        verify(mockExecution).setVariable(Prefix + "updateContrailAAIResponse", "");
        verify(mockExecution).setVariable(Prefix + "aaiUpdateContrailReturnCode", "");

        verify(mockExecution).setVariable(Prefix + "createNetworkRequest", "");
        verify(mockExecution).setVariable(Prefix + "createNetworkResponse", "");
        verify(mockExecution).setVariable(Prefix + "rollbackNetworkRequest", "");
        // verify(mockExecution).setVariable(Prefix + "rollbackNetworkResponse", "")
        verify(mockExecution).setVariable(Prefix + "networkReturnCode", "");
        // verify(mockExecution).setVariable(Prefix + "rollbackNetworkReturnCode", "")
        verify(mockExecution).setVariable(Prefix + "isNetworkRollbackNeeded", false);

        verify(mockExecution).setVariable(Prefix + "assignSDNCRequest", "");
        verify(mockExecution).setVariable(Prefix + "assignSDNCResponse", "");
        verify(mockExecution).setVariable(Prefix + "rollbackSDNCRequest", "");
        // verify(mockExecution).setVariable(Prefix + "rollbackSDNCResponse", "")
        verify(mockExecution).setVariable(Prefix + "sdncReturnCode", "");
        // verify(mockExecution).setVariable(Prefix + "rollbackSDNCReturnCode", "")
        verify(mockExecution).setVariable(Prefix + "isSdncRollbackNeeded", false);
        verify(mockExecution).setVariable(Prefix + "sdncResponseSuccess", false);

        verify(mockExecution).setVariable(Prefix + "activateSDNCRequest", "");
        verify(mockExecution).setVariable(Prefix + "activateSDNCResponse", "");
        verify(mockExecution).setVariable(Prefix + "rollbackActivateSDNCRequest", "");
        // verify(mockExecution).setVariable(Prefix + "rollbackActivateSDNCResponse", "")
        verify(mockExecution).setVariable(Prefix + "sdncActivateReturnCode", "");
        // verify(mockExecution).setVariable(Prefix + "rollbackActivateSDNCReturnCode", "")
        verify(mockExecution).setVariable(Prefix + "isSdncActivateRollbackNeeded", false);
        verify(mockExecution).setVariable(Prefix + "sdncActivateResponseSuccess", false);

        verify(mockExecution).setVariable(Prefix + "orchestrationStatus", "");
        verify(mockExecution).setVariable(Prefix + "isVnfBindingPresent", false);
        verify(mockExecution).setVariable(Prefix + "Success", false);

        verify(mockExecution).setVariable(Prefix + "isException", false);

    }

    @Test
    // @Ignore
    public void preProcessRequest_vIPR_NetworkRequest() {

        String networkModelInfo = ("{\"modelUuid\": \"sn5256d1-5a33-55df-13ab-12abad84e111\",\n"
                + "                                     \"modelName\": \"CONTRAIL_EXTERNAL\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelType\": \"CONTRAIL_EXTERNAL\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelVersion\": \"1\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelCustomizationUuid\": \"sn5256d1-5a33-55df-13ab-12abad84e222\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelInvariantUuid\": \"sn5256d1-5a33-55df-13ab-12abad84e764\"\n"
                + "\t\t\t\t\t\t\t\t\t}").trim();

        String serviceModelInfo = ("{\"modelUuid\": \"36a3a8ea-49a6-4ac8-b06c-89a54544b9b6\",\n"
                + "                                     \"modelName\": \"HNGW Protected OAM\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelType\": \"service\",\n" + "\t\t\t\t\t\t\t\t\t \"modelVersion\": \"1.0\",\n"
                + "\t\t\t\t\t\t\t\t\t \"modelInvariantUuid\": \"fcc85cb0-ad74-45d7-a5a1-17c8744fdb71\"\n"
                + "\t\t\t\t\t\t\t\t\t}").trim();

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables

        // Pre-defined value, testing Only
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        // Inputs:
        when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("disableRollback")).thenReturn("true");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("networkId")).thenReturn("networkId"); // optional
        when(mockExecution.getVariable("networkName")).thenReturn("MNS-25180-L-01-dmz_direct_net_1"); // optional
        when(mockExecution.getVariable("productFamilyId")).thenReturn("a9a77d5a-123e-4ca2-9eb9-0b015d2ee0fb");
        when(mockExecution.getVariable("networkModelInfo")).thenReturn("CONTRAIL_EXTERNAL");
        when(mockExecution.getVariable("lcpCloudRegionId")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable("tenantId")).thenReturn("7dd5365547234ee8937416c65507d266");
        when(mockExecution.getVariable("failIfExists")).thenReturn("false");
        when(mockExecution.getVariable("networkModelInfo")).thenReturn(networkModelInfo);
        when(mockExecution.getVariable("serviceModelInfo")).thenReturn(serviceModelInfo);
        when(mockExecution.getVariable("sdncVersion")).thenReturn("1702");
        when(mockExecution.getVariable("action")).thenReturn("CREATE");
        when(mockExecution.getVariable("subscriptionServiceType")).thenReturn("MSO-dev-service-type");
        when(mockExecution.getVariable("globalSubscriberId")).thenReturn("globalId_45678905678");

        when(mockExecution.getVariable("so.auth.username")).thenReturn("poBpmn");
        when(mockExecution.getVariable("so.auth.password")).thenReturn("password1$");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        when(mockExecution.getVariable("mso.rollback")).thenReturn("true");
        when(mockExecution.getVariable("mso.adapters.sdnc.endpoint")).thenReturn("http://localhost:8090/SDNCAdapter");
        when(mockExecution.getVariable("mso.adapters.network.rest.endpoint"))
                .thenReturn("http://localhost:8090/networks/NetworkAdapter");
        when(mockExecution.getVariable("mso.adapters.sdnc.resource.endpoint"))
                .thenReturn("http://localhost:8090/SDNCAdapterRpc");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.preProcessRequest(mockExecution);

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

        // verify variable initialization
        initializeVariables(mockExecution);

        verify(mockExecution).setVariable("action", "CREATE");
        verify(mockExecution).setVariable(Prefix + "networkId", "");
        verify(mockExecution).setVariable(Prefix + "networkRequest", expectedvIPRNetworkRequest);
        verify(mockExecution, atLeast(1)).setVariable(Prefix + "rollbackEnabled", false);
        verify(mockExecution).setVariable(Prefix + "networkInputs", expectedvIPRNetworkInputs);
        // verify(mockExecution).setVariable(Prefix + "requestId", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        // verify(mockExecution).setVariable("mso-service-instance-id", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        verify(mockExecution).setVariable(Prefix + "messageId", "88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        verify(mockExecution).setVariable(Prefix + "source", "VID");
        verify(mockExecution).setVariable("BasicAuthHeaderValuePO", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");
        verify(mockExecution).setVariable("BasicAuthHeaderValueSDNC", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");
        verify(mockExecution).setVariable(Prefix + "serviceInstanceId", "f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        verify(mockExecution, atLeast(1)).setVariable("GENGS_type", "service-instance");
        // verify(mockExecution, atLeast(1)).setVariable("mso-request-id", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        // verify(mockExecution, atLeast(1)).setVariable("msoRequestId", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        // verify(mockExecution).setVariable("mso-service-instance-id","88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        verify(mockExecution).setVariable(Prefix + "networkId", "");
        verify(mockExecution).setVariable(Prefix + "networkOutputs", networkvIPROutputs);
        verify(mockExecution).setVariable(Prefix + "networkName", "");

    }

    @Test
    // @Ignore
    public void preProcessRequest_JSON_NetworkRequest() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables

        // Pre-defined value, testing Only
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        // Inputs:
        // when(mockExecution.getVariable("requestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("serviceInstanceId")).thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("requestAction")).thenReturn("CREATE");
        when(mockExecution.getVariable("networkId")).thenReturn("networkId"); // optional
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(jsonIncomingRequest); // JSON format
        when(mockExecution.getVariable("sdncVersion")).thenReturn("1610"); // 1610 default
        when(mockExecution.getVariable("disableRollback")).thenReturn(true);

        when(mockExecution.getVariable("so.auth.username")).thenReturn("poBpmn");
        when(mockExecution.getVariable("so.auth.password")).thenReturn("password1$");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        when(mockExecution.getVariable("mso.rollback")).thenReturn("true");
        when(mockExecution.getVariable("mso.adapters.sdnc.endpoint")).thenReturn("http://localhost:8090/SDNCAdapter");
        when(mockExecution.getVariable("mso.adapters.network.rest.endpoint"))
                .thenReturn("http://localhost:8090/networks/NetworkAdapter");
        when(mockExecution.getVariable("mso.adapters.sdnc.resource.endpoint"))
                .thenReturn("http://localhost:8090/SDNCAdapterRpc");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.preProcessRequest(mockExecution);

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

        // verify variable initialization
        initializeVariables(mockExecution);

        verify(mockExecution).setVariable("action", "CREATE");
        verify(mockExecution).setVariable(Prefix + "networkRequest", expectedJSONNetworkRequest);
        verify(mockExecution).setVariable(Prefix + "rollbackEnabled", false);
        verify(mockExecution).setVariable(Prefix + "networkInputs", expectedJSONNetworkInputs);
        // verify(mockExecution).setVariable(Prefix + "requestId", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        // verify(mockExecution).setVariable(Prefix + "messageId", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        verify(mockExecution).setVariable(Prefix + "source", "VID");
        verify(mockExecution).setVariable("BasicAuthHeaderValuePO", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");
        verify(mockExecution).setVariable("BasicAuthHeaderValueSDNC", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");
        verify(mockExecution).setVariable(Prefix + "serviceInstanceId", "f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        verify(mockExecution, atLeast(1)).setVariable("GENGS_type", "service-instance");
        // verify(mockExecution, atLeast(1)).setVariable("msoRequestId", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        // verify(mockExecution).setVariable("mso-service-instance-id","88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        verify(mockExecution).setVariable(Prefix + "networkId", "");
        verify(mockExecution).setVariable(Prefix + "networkOutputs", networkJSONOutputs);
        verify(mockExecution).setVariable(Prefix + "networkName", "");

    }

    @Test
    // @Ignore
    public void preProcessRequest_XML_NetworkRequest() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables

        // Pre-defined value, testing Only
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        // Inputs:
        // when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("bpmnRequest")).thenReturn(xmlIncomingRequest); // XML format

        when(mockExecution.getVariable("so.auth.username")).thenReturn("poBpmn");
        when(mockExecution.getVariable("so.auth.password")).thenReturn("password1$");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        when(mockExecution.getVariable("mso.rollback")).thenReturn("true");
        when(mockExecution.getVariable("mso.adapters.sdnc.endpoint")).thenReturn("http://localhost:8090/SDNCAdapter");
        when(mockExecution.getVariable("mso.adapters.network.rest.endpoint"))
                .thenReturn("http://localhost:8090/networks/NetworkAdapter");
        when(mockExecution.getVariable("mso.adapters.sdnc.resource.endpoint"))
                .thenReturn("http://localhost:8090/SDNCAdapterRpc");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.preProcessRequest(mockExecution);

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

        // verify variable initialization
        initializeVariables(mockExecution);

        verify(mockExecution).setVariable("action", "CREATE");
        verify(mockExecution).setVariable(Prefix + "networkRequest", expectedXMLNetworkRequest);
        verify(mockExecution).setVariable(Prefix + "rollbackEnabled", true);
        verify(mockExecution).setVariable(Prefix + "networkInputs", expectedXMLNetworkInputs);
        // verify(mockExecution).setVariable(Prefix + "requestId", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        verify(mockExecution).setVariable(Prefix + "messageId", "88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        verify(mockExecution).setVariable(Prefix + "source", "PORTAL");
        verify(mockExecution).setVariable("BasicAuthHeaderValuePO", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");
        verify(mockExecution).setVariable("BasicAuthHeaderValueSDNC", "Basic cG9CcG1uOnBhc3N3b3JkMSQ=");
        verify(mockExecution).setVariable(Prefix + "serviceInstanceId", "MNS-25180-L-01-dmz_direct_net_1");
        verify(mockExecution, atLeast(1)).setVariable("GENGS_type", "service-instance");
        // verify(mockExecution).setVariable("mso-service-instance-id","88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        verify(mockExecution, atLeast(1)).setVariable(Prefix + "networkId", "");
        verify(mockExecution).setVariable(Prefix + "networkOutputs", networkXMLOutputs);
        verify(mockExecution).setVariable(Prefix + "networkName", "");

    }

    @Test
    // @Ignore
    public void prepareCreateNetworkRequest() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable(Prefix + "queryIdAAIResponse")).thenReturn(toL3Network(queryIdAIIResponse));
        when(mockExecution.getVariable(Prefix + "cloudRegionPo")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "messageId")).thenReturn("messageId_generated");
        when(mockExecution.getVariable(Prefix + "source")).thenReturn("VID");
        // when(mockExecution.getVariable(Prefix + "queryVpnBindingAAIResponse")).thenReturn(queryVpnBindingAAIResponse)
        when(mockExecution.getVariable(Prefix + "routeCollection"))
                .thenReturn("<routeTargets>13979:105757</routeTargets><routeTargets>13979:105757</routeTargets>");
        when(mockExecution.getVariable(Prefix + "networkCollection"))
                .thenReturn("<policyFqdns>GN_EVPN_Test</policyFqdns>");
        when(mockExecution.getVariable(Prefix + "tableRefCollection"))
                .thenReturn("<routeTableFqdns>refFQDN1</routeTableFqdns><routeTableFqdns>refFQDN2</routeTableFqdns>");
        when(mockExecution.getVariable(Prefix + "requestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        // when(mockExecution.getVariable("URN_?????")).thenReturn("") // notificationUrl, //TODO - is this coming from
        // URN? What variable/value to use?
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "rollbackEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareCreateNetworkRequest(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);

        verify(mockExecution).setVariable(Prefix + "createNetworkRequest", createNetworkRequest);

    }

    @Test
    // @Ignore
    public void prepareCreateNetworkRequest_Ipv4() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable(Prefix + "queryIdAAIResponse")).thenReturn(toL3Network(queryIdAIIResponse_Ipv4));
        when(mockExecution.getVariable(Prefix + "cloudRegionPo")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "messageId")).thenReturn("messageId_generated");
        when(mockExecution.getVariable(Prefix + "source")).thenReturn("VID");
        // when(mockExecution.getVariable(Prefix + "queryVpnBindingAAIResponse")).thenReturn(queryVpnBindingAAIResponse)
        when(mockExecution.getVariable(Prefix + "routeCollection"))
                .thenReturn("<routeTargets>13979:105757</routeTargets><routeTargets>13979:105757</routeTargets>");
        when(mockExecution.getVariable(Prefix + "networkCollection"))
                .thenReturn("<policyFqdns>GN_EVPN_Test</policyFqdns>");
        when(mockExecution.getVariable(Prefix + "tableRefCollection"))
                .thenReturn("<routeTableFqdns>refFQDN1</routeTableFqdns><routeTableFqdns>refFQDN2</routeTableFqdns>");
        when(mockExecution.getVariable(Prefix + "requestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        // when(mockExecution.getVariable("URN_?????")).thenReturn("") // notificationUrl, //TODO - is this coming from
        // URN? What variable/value to use?
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "rollbackEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareCreateNetworkRequest(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);

        verify(mockExecution).setVariable(Prefix + "createNetworkRequest", createNetworkRequest_Ipv4);

    }

    @Test
    // @Ignore
    public void prepareCreateNetworkRequest_AlaCarte() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedJSONNetworkRequest);
        when(mockExecution.getVariable(Prefix + "queryIdAAIResponse"))
                .thenReturn(toL3Network(queryIdAIIResponse_AlaCarte));
        when(mockExecution.getVariable(Prefix + "cloudRegionPo")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "messageId")).thenReturn("messageId_generated");
        when(mockExecution.getVariable(Prefix + "source")).thenReturn("VID");
        // when(mockExecution.getVariable(Prefix + "queryVpnBindingAAIResponse")).thenReturn(queryVpnBindingAAIResponse)
        when(mockExecution.getVariable(Prefix + "routeCollection"))
                .thenReturn("<routeTargets>13979:105757</routeTargets><routeTargets>13979:105757</routeTargets>");
        when(mockExecution.getVariable(Prefix + "networkCollection"))
                .thenReturn("<policyFqdns>GN_EVPN_Test</policyFqdns>");
        when(mockExecution.getVariable(Prefix + "tableRefCollection"))
                .thenReturn("<routeTableFqdns>refFQDN1</routeTableFqdns><routeTableFqdns>refFQDN2</routeTableFqdns>");
        when(mockExecution.getVariable(Prefix + "requestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        // when(mockExecution.getVariable("URN_?????")).thenReturn("") // notificationUrl, //TODO - is this coming from
        // URN? What variable/value to use?
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "rollbackEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareCreateNetworkRequest(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);

        verify(mockExecution).setVariable(Prefix + "createNetworkRequest", createNetworkRequestAlaCarte);

    }

    @Test
    // @Ignore
    public void prepareCreateNetworkRequest_SRIOV() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable(Prefix + "queryIdAAIResponse"))
                .thenReturn(toL3Network(queryIdAIIResponse_SRIOV));
        when(mockExecution.getVariable(Prefix + "cloudRegionPo")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "messageId")).thenReturn("messageId_generated");
        when(mockExecution.getVariable(Prefix + "source")).thenReturn("VID");
        // when(mockExecution.getVariable(Prefix + "queryVpnBindingAAIResponse")).thenReturn(queryVpnBindingAAIResponse)
        when(mockExecution.getVariable(Prefix + "routeCollection"))
                .thenReturn("<routeTargets>13979:105757</routeTargets><routeTargets>13979:105757</routeTargets>");
        when(mockExecution.getVariable(Prefix + "networkCollection"))
                .thenReturn("<policyFqdns>GN_EVPN_Test</policyFqdns>");
        when(mockExecution.getVariable(Prefix + "tableRefCollection"))
                .thenReturn("<routeTableFqdns>refFQDN1</routeTableFqdns><routeTableFqdns>refFQDN2</routeTableFqdns>");
        when(mockExecution.getVariable(Prefix + "requestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        // when(mockExecution.getVariable("URN_?????")).thenReturn("") // notificationUrl, //TODO - is this coming from
        // URN? What variable/value to use?
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "rollbackEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareCreateNetworkRequest(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);

        verify(mockExecution).setVariable(Prefix + "createNetworkRequest", createNetworkRequest_SRIOV);

    }

    @Test
    // @Ignore
    public void prepareSDNCRequest() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable(Prefix + "cloudRegionSdnc")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "serviceInstanceId"))
                .thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn("networkId");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("GENGSI_siResourceLink")).thenReturn(
                "https://aai-int1.test.com:8443/aai/v8/business/customers/customer/MSO_1610_dev/service-subscriptions/service-subscription/MSO-dev-service-type/service-instances/service-instance/6d4eb22a-82f1-4257-9f80-4176262cfe69/");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareSDNCRequest(mockExecution);

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "assignSDNCRequest", assignSDNCRequest);

    }

    @Test
    // @Ignore
    public void prepareSDNCRequest_decodeUrlLink() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable(Prefix + "cloudRegionSdnc")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "serviceInstanceId"))
                .thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn("networkId");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("GENGSI_siResourceLink")).thenReturn(
                "https://aai-int1.test.com:8443/aai/v8/business/customers/customer/MSO_1610_dev/service-subscriptions/service-subscription/VIRTUAL%20USP/service-instances/service-instance/6d4eb22a-82f1-4257-9f80-4176262cfe69/");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareSDNCRequest(mockExecution);

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "assignSDNCRequest", assignSDNCRequest_decodeUrlLink);

    }

    @Test
    // @Ignore
    public void prepareRpcSDNCRequest() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable(Prefix + "cloudRegionSdnc")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "serviceInstanceId"))
                .thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56"); // test
                                                                                                             // ONLY
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn("networkId");
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("GENGSI_siResourceLink")).thenReturn(
                "https://aai-int1.test.com:8443/aai/v8/business/customers/customer/MSO_1610_dev/service-subscriptions/service-subscription/MSO-dev-service-type/service-instances/service-instance/6d4eb22a-82f1-4257-9f80-4176262cfe69/");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareRpcSDNCRequest(mockExecution);

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "assignSDNCRequest", assignRpcSDNCRequest);

    }

    @Test
    // @Ignore
    public void prepareSDNCRollbackRequest() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable(Prefix + "cloudRegionSdnc")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "serviceInstanceId"))
                .thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable(Prefix + "assignSDNCResponse")).thenReturn(assignResponse);
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn("8abc633a-810b-4ca5-8b3a-09511d13a2ce");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("GENGSI_siResourceLink")).thenReturn(
                "https://aai-int1.test.com:8443/aai/v8/business/customers/customer/MSO_1610_dev/service-subscriptions/service-subscription/MSO-dev-service-type/service-instances/service-instance/6d4eb22a-82f1-4257-9f80-4176262cfe69/");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareSDNCRollbackRequest(mockExecution);

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "rollbackSDNCRequest", sdncRollbackRequest);

    }

    @Test
    // @Ignore
    public void prepareRpcSDNCActivateRequest() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable(Prefix + "cloudRegionSdnc")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "serviceInstanceId"))
                .thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn("networkId");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56"); // test
                                                                                                             // ONLY
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("GENGSI_siResourceLink")).thenReturn(
                "https://aai-int1.test.com:8443/aai/v8/business/customers/customer/MSO_1610_dev/service-subscriptions/service-subscription/MSO-dev-service-type/service-instances/service-instance/6d4eb22a-82f1-4257-9f80-4176262cfe69/");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareRpcSDNCActivateRequest(mockExecution);

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "activateSDNCRequest", activateSDNCRequest);

    }

    @Test
    // @Ignore
    public void prepareRpcSDNCRollbackRequest() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable(Prefix + "cloudRegionSdnc")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "serviceInstanceId"))
                .thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable(Prefix + "assignSDNCResponse")).thenReturn(assignResponse);
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn("8abc633a-810b-4ca5-8b3a-09511d13a2ce");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56"); // test
                                                                                                             // ONLY
        when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("GENGSI_siResourceLink")).thenReturn(
                "https://aai-int1.test.com:8443/aai/v8/business/customers/customer/MSO_1610_dev/service-subscriptions/service-subscription/MSO-dev-service-type/service-instances/service-instance/6d4eb22a-82f1-4257-9f80-4176262cfe69/");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareRpcSDNCRollbackRequest(mockExecution);

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "rollbackSDNCRequest", sdncRpcRollbackRequest);

    }

    @Test
    // @Ignore
    public void prepareRpcSDNCActivateRollback() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable(Prefix + "networkRequest")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable(Prefix + "cloudRegionSdnc")).thenReturn("RDM2WAGPLCP");
        when(mockExecution.getVariable(Prefix + "serviceInstanceId"))
                .thenReturn("f70e927b-6087-4974-9ef8-c5e4d5847ca4");
        when(mockExecution.getVariable(Prefix + "activateSDNCResponse")).thenReturn(assignResponse);
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn("8abc633a-810b-4ca5-8b3a-09511d13a2ce");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("msoRequestId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56");
        when(mockExecution.getVariable("testMessageId")).thenReturn("88f65519-9a38-4c4b-8445-9eb4a5a5af56"); // test
                                                                                                             // ONLY
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://localhost:8090/SDNCAdapterCallback");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("GENGSI_siResourceLink")).thenReturn(
                "https://aai-int1.test.com:8443/aai/v8/business/customers/customer/MSO_1610_dev/service-subscriptions/service-subscription/MSO-dev-service-type/service-instances/service-instance/6d4eb22a-82f1-4257-9f80-4176262cfe69/");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareRpcSDNCActivateRollback(mockExecution);

        // verify set prefix = Prefix + ""
        verify(mockExecution).setVariable("prefix", Prefix);
        // verify(mockExecution).setVariable("mso-request-id", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        // verify(mockExecution).setVariable(Prefix + "requestId", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        // verify(mockExecution).setVariable("mso-service-instance-id", "88f65519-9a38-4c4b-8445-9eb4a5a5af56")
        verify(mockExecution).setVariable(Prefix + "rollbackActivateSDNCRequest", sdncActivateRollbackRequest);

    }

    @Test
    // @Ignore
    public void callRESTQueryAAINetworkName_200() {

        L3Networks networks = new L3Networks();
        networks.getL3Network()
                .add(toL3Network(aaiFile("CreateNetworkV2/createNetwork_queryName_AAIResponse_Success.xml")));
        List<String> requestedUris = new java.util.ArrayList<>();

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkInputs")).thenReturn(networkInputs);

        MockedConstruction<AAIResourcesClient> aai =
                mockAaiClient(Map.of("/network/l3-networks?", networks), requestedUris);
        try {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkName(mockExecution);
        } finally {
            aai.close();
        }

        assertEquals(List.of("/network/l3-networks?network-name=MNS-25180-L-01-dmz_direct_net_1"), requestedUris);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "isAAIqueryNameGood", true);
        verify(mockExecution).setVariable(Prefix + "orchestrationStatus", "PENDING-CREATE");
        verify(mockExecution).setVariable("orchestrationStatus", "pending-create");
    }

    @Test
    // @Ignore
    public void callRESTQueryAAINetworkName_404() {

        List<String> requestedUris = new java.util.ArrayList<>();

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkInputs")).thenReturn(networkInputs_404);

        MockedConstruction<AAIResourcesClient> aai = mockAaiClient(Map.of(), requestedUris);
        try {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkName(mockExecution);
        } finally {
            aai.close();
        }

        assertEquals(List.of("/network/l3-networks?network-name=myOwn_Network"), requestedUris);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution, never()).setVariable(eq(Prefix + "isAAIqueryNameGood"), any());
        verify(mockExecution, never()).setVariable(eq(Prefix + "orchestrationStatus"), any());
    }

    @Test
    // @Ignore
    public void callRESTQueryAAINetworkId_200() {

        L3Network network =
                toL3Network(aaiFile("CreateNetworkV2/createNetwork_queryNetworkId_AAIResponse_Success.xml"));
        List<String> requestedUris = new java.util.ArrayList<>();

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "assignSDNCResponse")).thenReturn(sdncAdapterWorkflowAssignResponse);
        when(mockExecution.getVariable("sdncVersion")).thenReturn("1702");

        MockedConstruction<AAIResourcesClient> aai = mockAaiClient(
                Map.of("/network/l3-networks/l3-network/49c86598-f766-46f8-84f8-8d1c1b10f9b4", network), requestedUris);
        try {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkId(mockExecution);
        } finally {
            aai.close();
        }

        assertEquals(List.of("/network/l3-networks/l3-network/49c86598-f766-46f8-84f8-8d1c1b10f9b4?depth=1"),
                requestedUris);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(eq(Prefix + "queryIdAAIResponse"),
                argThat((L3Network n) -> "49c86598-f766-46f8-84f8-8d1c1b10f9b4".equals(n.getNetworkId())));
        verify(mockExecution, atLeast(1)).setVariable(Prefix + "networkId", "49c86598-f766-46f8-84f8-8d1c1b10f9b4");
        verify(mockExecution).setVariable(Prefix + "networkName", "MNS-25180-L-01-dmz_direct_net_1");
    }

    @Test
    // @Ignore
    public void callRESTQueryAAICloudRegion30_200() {

        WireMock.reset();
        MockGetNetworkCloudRegion(wireMockRule, "CreateNetworkV2/cloudRegion25_AAIResponse_Success.xml", "RDM2WAGPLCP");

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("prefix")).thenReturn(Prefix);
        when(mockExecution.getVariable(Prefix + "networkInputs")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable("aai.endpoint")).thenReturn("http://localhost:8090");
        // old:
        // when(mockExecution.getVariable("mso.workflow.default.aai.cloud-infrastructure.cloud-region.uri")).thenReturn("/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner")
        when(mockExecution.getVariable("mso.workflow.global.default.aai.version")).thenReturn("8");
        when(mockExecution.getVariable("mso.workflow.default.aai.v8.cloud-region.uri"))
                .thenReturn("/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner");
        //
        when(mockExecution.getVariable("mso.workflow.global.default.aai.namespace"))
                .thenReturn("http://org.openecomp.aai.inventory/");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.callRESTQueryAAICloudRegion(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        verify(mockExecution, atLeast(1)).setVariable("prefix", Prefix);
        verify(mockExecution, atLeast(2)).setVariable(Prefix + "queryCloudRegionReturnCode", "200");
        verify(mockExecution).setVariable(Prefix + "isCloudRegionGood", true);

    }

    @Test
    // @Ignore
    public void callRESTQueryAAICloudRegion25_200() {

        WireMock.reset();
        MockGetNetworkCloudRegion(wireMockRule, "CreateNetworkV2/cloudRegion25_AAIResponse_Success.xml", "RDM2WAGPLCP");

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("prefix")).thenReturn(Prefix);
        when(mockExecution.getVariable(Prefix + "networkInputs")).thenReturn(expectedvIPRNetworkRequest);
        when(mockExecution.getVariable("aai.endpoint")).thenReturn("http://localhost:8090");
        // old:
        // when(mockExecution.getVariable("mso.workflow.default.aai.cloud-infrastructure.cloud-region.uri")).thenReturn("/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner")
        when(mockExecution.getVariable("mso.workflow.global.default.aai.version")).thenReturn("8");
        when(mockExecution.getVariable("mso.workflow.default.aai.v8.cloud-region.uri"))
                .thenReturn("/aai/v8/cloud-infrastructure/cloud-regions/cloud-region/CloudOwner");
        //
        when(mockExecution.getVariable("mso.workflow.global.default.aai.namespace"))
                .thenReturn("http://org.openecomp.aai.inventory/");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.callRESTQueryAAICloudRegion(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        verify(mockExecution, atLeast(1)).setVariable("prefix", Prefix);
        verify(mockExecution, atLeast(2)).setVariable(Prefix + "queryCloudRegionReturnCode", "200");
        verify(mockExecution).setVariable(Prefix + "isCloudRegionGood", true);

    }

    @Test
    // @Ignore
    public void callRESTQueryAAICloudRegion_NotFound() {

        WireMock.reset();
        MockGetNetworkCloudRegion_404(wireMockRule, "MDTWNJ21");

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable("prefix")).thenReturn(Prefix);
        when(mockExecution.getVariable(Prefix + "networkInputs")).thenReturn(vnfRequestFakeRegion);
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
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.callRESTQueryAAICloudRegion(mockExecution);

        // check the sequence of variable invocation
        // MockitoDebuggerImpl preDebugger = new MockitoDebuggerImpl()
        // preDebugger.printInvocations(mockExecution)

        verify(mockExecution, atLeast(1)).setVariable("prefix", Prefix);
        verify(mockExecution, atLeast(1)).setVariable(Prefix + "queryCloudRegionReturnCode", "404");
        verify(mockExecution).setVariable(Prefix + "cloudRegionPo", "MDTWNJ21");
        verify(mockExecution).setVariable(Prefix + "cloudRegionSdnc", "AAIAIC25");
        verify(mockExecution).setVariable(Prefix + "isCloudRegionGood", true);

    }

    @Test
    // @Ignore
    public void callRESTQueryAAINetworkVpnBinding_200() {

        L3Network network = toL3Network(queryIdAIIResponse);
        VpnBinding binding = aaiBean(aaiFile("CreateNetworkV2/createNetwork_queryVpnBinding_AAIResponse_Success.xml"),
                "vpn-binding", VpnBinding.class);
        List<String> requestedUris = new java.util.ArrayList<>();

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn(network.getNetworkId());

        MockedConstruction<AAIResourcesClient> aai = mockAaiClient(
                Map.of(("/network/l3-networks/l3-network/" + network.getNetworkId()), network,
                        "/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017", binding,
                        "/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6", binding),
                requestedUris);
        try {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkVpnBinding(mockExecution);
        } finally {
            aai.close();
        }

        assertEquals(
                List.of("/network/l3-networks/l3-network/" + network.getNetworkId(),
                        "/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/?depth=2",
                        "/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6/?depth=2"),
                requestedUris);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "routeCollection", "");
    }

    @Test
    // @Ignore
    public void callRESTQueryAAINetworkVpnBindingList_200() {

        L3Network network = toL3Network(queryIdAIIResponse);
        VpnBinding binding =
                aaiBean(aaiFile("CreateNetworkV2/createNetwork_queryVpnBindingList_AAIResponse_Success.xml"),
                        "vpn-binding", VpnBinding.class);
        List<String> requestedUris = new java.util.ArrayList<>();

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn(network.getNetworkId());

        MockedConstruction<AAIResourcesClient> aai = mockAaiClient(
                Map.of(("/network/l3-networks/l3-network/" + network.getNetworkId()), network,
                        "/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017", binding,
                        "/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6", binding),
                requestedUris);
        try {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkVpnBinding(mockExecution);
        } finally {
            aai.close();
        }

        assertEquals(
                List.of("/network/l3-networks/l3-network/" + network.getNetworkId(),
                        "/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/?depth=2",
                        "/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6/?depth=2"),
                requestedUris);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "routeCollection",
                ("<routeTargets>\n <routeTarget>13979:105708</routeTarget>\n <routeTargetRole>EXPORT</routeTargetRole>\n</routeTargets>\n"
                        + "<routeTargets>\n <routeTarget>13979:105707</routeTarget>\n <routeTargetRole>IMPORT</routeTargetRole>\n</routeTargets>\n")
                                .repeat(2));
    }

    @Test
    // @Ignore
    public void callRESTQueryAAINetworkVpnBinding_TestScenario01_200() {

        L3Network network = toL3Network(queryIdAIIResponseTestScenario01);
        VpnBinding binding =
                aaiBean(aaiFile("CreateNetworkV2/createNetwork_queryVpnBindingList_AAIResponse_Success.xml"),
                        "vpn-binding", VpnBinding.class);
        List<String> requestedUris = new java.util.ArrayList<>();

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn(network.getNetworkId());

        MockedConstruction<AAIResourcesClient> aai = mockAaiClient(
                Map.of(("/network/l3-networks/l3-network/" + network.getNetworkId()), network,
                        "/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017", binding),
                requestedUris);
        try {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkVpnBinding(mockExecution);
        } finally {
            aai.close();
        }

        assertEquals(
                List.of("/network/l3-networks/l3-network/" + network.getNetworkId(),
                        "/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/?depth=2"),
                requestedUris);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "routeCollection",
                "<routeTargets>\n <routeTarget>13979:105708</routeTarget>\n <routeTargetRole>EXPORT</routeTargetRole>\n</routeTargets>\n"
                        + "<routeTargets>\n <routeTarget>13979:105707</routeTarget>\n <routeTargetRole>IMPORT</routeTargetRole>\n</routeTargets>\n");
    }

    @Test
    // @Ignore
    public void callRESTQueryAAINetworkVpnBinding_200_URN_Uri() {

        L3Network network = toL3Network(queryIdAIIResponse);
        VpnBinding binding = aaiBean(aaiFile("CreateNetworkV2/createNetwork_queryVpnBinding_AAIResponse_Success.xml"),
                "vpn-binding", VpnBinding.class);
        List<String> requestedUris = new java.util.ArrayList<>();

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn(network.getNetworkId());

        MockedConstruction<AAIResourcesClient> aai = mockAaiClient(
                Map.of(("/network/l3-networks/l3-network/" + network.getNetworkId()), network,
                        "/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017", binding,
                        "/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6", binding),
                requestedUris);
        try {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkVpnBinding(mockExecution);
        } finally {
            aai.close();
        }

        assertEquals(
                List.of("/network/l3-networks/l3-network/" + network.getNetworkId(),
                        "/network/vpn-bindings/vpn-binding/85f015d0-2e32-4c30-96d2-87a1a27f8017/?depth=2",
                        "/network/vpn-bindings/vpn-binding/c980a6ef-3b88-49f0-9751-dbad8608d0a6/?depth=2"),
                requestedUris);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "routeCollection", "");
    }

    @Test
    // @Ignore
    public void callRESTQueryAAINetworkVpnBinding_NotPresent() {

        L3Network network = toL3Network(queryIdAIIResponseVpnNotPresent);
        List<String> requestedUris = new java.util.ArrayList<>();

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn(network.getNetworkId());

        MockedConstruction<AAIResourcesClient> aai = mockAaiClient(
                Map.of(("/network/l3-networks/l3-network/" + network.getNetworkId()), network), requestedUris);
        try {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkVpnBinding(mockExecution);
        } finally {
            aai.close();
        }

        assertEquals(List.of("/network/l3-networks/l3-network/" + network.getNetworkId()), requestedUris);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "aaiQqueryVpnBindingReturnCode", "200");
        verify(mockExecution).setVariable(Prefix + "queryVpnBindingAAIResponse", aaiVpnResponseStub);
        verify(mockExecution).setVariable(Prefix + "routeCollection", "<routeTargets/>");
    }

    @Test
    // @Ignore
    public void callRESTQueryAAINetworkPolicy_200() {

        L3Network network = toL3Network(queryIdAIIResponse);
        NetworkPolicy policy =
                aaiBean(aaiFile("CreateNetworkV2/createNetwork_queryNetworkPolicy_AAIResponse_Success.xml"),
                        "network-policy", NetworkPolicy.class);
        List<String> requestedUris = new java.util.ArrayList<>();

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn(network.getNetworkId());

        MockedConstruction<AAIResourcesClient> aai = mockAaiClient(
                Map.of(("/network/l3-networks/l3-network/" + network.getNetworkId()), network,
                        "/network/network-policies/network-policy/cee6d136-e378-4678-a024-2cd15f0ee0cg", policy),
                requestedUris);
        try {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkPolicy(mockExecution);
        } finally {
            aai.close();
        }

        assertEquals(
                List.of("/network/l3-networks/l3-network/" + network.getNetworkId(),
                        "/network/network-policies/network-policy/cee6d136-e378-4678-a024-2cd15f0ee0cg"),
                requestedUris);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "networkPolicyCount", 1);
        verify(mockExecution).setVariable(Prefix + "aaiQqueryNetworkPolicyReturnCode", "200");
        verify(mockExecution).setVariable(Prefix + "networkCollection", "<policyFqdns>GN_EVPN_Test</policyFqdns>\n");
    }

    @Test
    // @Ignore
    public void callRESTQueryAAINetworkTableRef_200() {

        L3Network network = toL3Network(queryIdAIIResponse);
        RouteTableReference tableRef1 =
                aaiBean(aaiFile("CreateNetworkV2/createNetwork_queryNetworkTableRef1_AAIResponse_Success.xml"),
                        "route-table-references", RouteTableReference.class);
        RouteTableReference tableRef2 =
                aaiBean(aaiFile("CreateNetworkV2/createNetwork_queryNetworkTableRef2_AAIResponse_Success.xml"),
                        "route-table-references", RouteTableReference.class);
        List<String> requestedUris = new java.util.ArrayList<>();

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn(network.getNetworkId());

        MockedConstruction<AAIResourcesClient> aai =
                mockAaiClient(
                        Map.of(("/network/l3-networks/l3-network/" + network.getNetworkId()), network,
                                "/network/route-table-references/route-table-reference/refFQDN1", tableRef1,
                                "/network/route-table-references/route-table-reference/refFQDN2", tableRef2),
                        requestedUris);
        try {
            new DoCreateNetworkInstance().callRESTQueryAAINetworkTableRef(mockExecution);
        } finally {
            aai.close();
        }

        assertEquals(List.of("/network/l3-networks/l3-network/" + network.getNetworkId(),
                "/network/route-table-references/route-table-reference/refFQDN1",
                "/network/route-table-references/route-table-reference/refFQDN2"), requestedUris);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "networkTableRefCount", 2);
        verify(mockExecution).setVariable(Prefix + "tableRefCollection",
                "<routeTableFqdns>refFQDN1</routeTableFqdns>\n<routeTableFqdns>refFQDN2</routeTableFqdns>\n");
    }

    @Test
    // @Ignore
    public void callRESTReQueryAAINetworkId_200() {

        L3Network network =
                toL3Network(aaiFile("CreateNetworkV2/createNetwork_queryNetworkId_AAIResponse_Success.xml"));
        List<String> requestedUris = new java.util.ArrayList<>();

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn("49c86598-f766-46f8-84f8-8d1c1b10f9b4");

        MockedConstruction<AAIResourcesClient> aai = mockAaiClient(
                Map.of("/network/l3-networks/l3-network/49c86598-f766-46f8-84f8-8d1c1b10f9b4", network), requestedUris);
        try {
            new DoCreateNetworkInstance().callRESTReQueryAAINetworkId(mockExecution);
        } finally {
            aai.close();
        }

        assertEquals(List.of("/network/l3-networks/l3-network/49c86598-f766-46f8-84f8-8d1c1b10f9b4?depth=1"),
                requestedUris);
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "aaiRequeryIdReturnCode", "200");
        verify(mockExecution).setVariable(eq(Prefix + "requeryIdAAIResponse"),
                argThat((L3Network n) -> "49c86598-f766-46f8-84f8-8d1c1b10f9b4".equals(n.getNetworkId())));
        verify(mockExecution).setVariable(Prefix + "networkOutputs",
                ("<network-outputs>\n"
                        + "                   <network-id>49c86598-f766-46f8-84f8-8d1c1b10f9b4</network-id>\n"
                        + "                   <network-name>MNS-25180-L-01-dmz_direct_net_1</network-name>\n"
                        + "                 </network-outputs>"));
    }

    @Test
    // @Ignore
    public void callRESTUpdateContrailAAINetworkREST_200() {

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn("49c86598-f766-46f8-84f8-8d1c1b10f9b4");
        when(mockExecution.getVariable(Prefix + "requeryIdAAIResponse")).thenReturn(new L3Network());
        when(mockExecution.getVariable(Prefix + "createNetworkResponse")).thenReturn(createNetworkResponseREST);
        when(mockExecution.getVariable(Prefix + "rollbackEnabled")).thenReturn("false");

        AAIResourcesClient client;
        MockedConstruction<AAIResourcesClient> aai = mockAaiClient(Map.of(), new java.util.ArrayList<>());
        try {
            new DoCreateNetworkInstance().callRESTUpdateContrailAAINetwork(mockExecution);
            client = aai.constructed().get(0);
        } finally {
            aai.close();
        }

        ArgumentCaptor<AAIResourceUri> uri = ArgumentCaptor.forClass(AAIResourceUri.class);
        ArgumentCaptor<L3Network> update = ArgumentCaptor.forClass(L3Network.class);
        verify(client).update(uri.capture(), update.capture());
        assertEquals("/network/l3-networks/l3-network/49c86598-f766-46f8-84f8-8d1c1b10f9b4",
                uri.getValue().build().toString());
        assertEquals("", update.getValue().getHeatStackId());
        assertEquals("c4f4e878-cde0-4b15-ae9a-bda857759cea", update.getValue().getNeutronNetworkId());
        assertEquals("default-domain:MSOTest:GN_EVPN_direct_net_0_ST1", update.getValue().getContrailNetworkFqdn());
        assertEquals("Active", update.getValue().getOrchestrationStatus());
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "isPONR", true);
    }

    @Test
    // @Ignore
    public void callRESTUpdateContrailAAINetworkREST_200_segmentation() {

        ExecutionEntity mockExecution = setupMock();
        when(mockExecution.getVariable(Prefix + "networkId")).thenReturn("49c86598-f766-46f8-84f8-8d1c1b10f9b4");
        when(mockExecution.getVariable(Prefix + "requeryIdAAIResponse"))
                .thenReturn(toL3Network(queryIdAIIResponse_segmentation));
        when(mockExecution.getVariable(Prefix + "createNetworkResponse")).thenReturn(createNetworkResponseREST);
        when(mockExecution.getVariable(Prefix + "rollbackEnabled")).thenReturn("false");

        AAIResourcesClient client;
        MockedConstruction<AAIResourcesClient> aai = mockAaiClient(Map.of(), new java.util.ArrayList<>());
        try {
            new DoCreateNetworkInstance().callRESTUpdateContrailAAINetwork(mockExecution);
            client = aai.constructed().get(0);
        } finally {
            aai.close();
        }

        ArgumentCaptor<AAIResourceUri> uris = ArgumentCaptor.forClass(AAIResourceUri.class);
        ArgumentCaptor<Object> updates = ArgumentCaptor.forClass(Object.class);
        verify(client, times(3)).update(uris.capture(), updates.capture());
        assertEquals(List.of("/network/l3-networks/l3-network/49c86598-f766-46f8-84f8-8d1c1b10f9b4",
                "/network/l3-networks/l3-network/49c86598-f766-46f8-84f8-8d1c1b10f9b4/subnets/subnet/57e9a1ff-d14f-4071-a828-b19ae98eb2fc",
                "/network/l3-networks/l3-network/49c86598-f766-46f8-84f8-8d1c1b10f9b4/subnets/subnet/57e9a1ff-d14f-4071-a828-b19ae98eb2fc"),
                uris.getAllValues().stream().map(uri -> uri.build().toString())
                        .collect(java.util.stream.Collectors.toList()));
        L3Network network = (L3Network) updates.getAllValues().get(0);
        assertEquals("c4f4e878-cde0-4b15-ae9a-bda857759cea", network.getNeutronNetworkId());
        assertEquals("default-domain:MSOTest:GN_EVPN_direct_net_0_ST1", network.getContrailNetworkFqdn());
        assertEquals("Active", network.getOrchestrationStatus());
        for (Object update : updates.getAllValues().subList(1, 3)) {
            Subnet subnet = (Subnet) update;
            assertEquals("bd8e87c6-f4e2-41b8-b0bc-9596aa00cd73", subnet.getNeutronSubnetId());
            assertEquals("Created", subnet.getOrchestrationStatus());
        }
        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "isPONR", true);
    }

    @Test
    // @Ignore
    public void validateCreateNetworkResponseREST() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "createNetworkResponse")).thenReturn(createNetworkResponseREST);
        when(mockExecution.getVariable(Prefix + "networkReturnCode")).thenReturn("200");

        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.validateCreateNetworkResponse(mockExecution);

        // MockitoDebuggerImpl debugger = new MockitoDebuggerImpl()
        // debugger.printInvocations(mockExecution)

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "createNetworkResponse", createNetworkResponseREST);
        verify(mockExecution).setVariable(Prefix + "isNetworkRollbackNeeded", true);
        verify(mockExecution).setVariable(Prefix + "rollbackNetworkRequest", createRollbackNetworkRequest);

    }

    @Test
    // @Ignore
    public void validateCreateNetworkResponseREST_Error() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "createNetworkResponse")).thenReturn(networkException500);
        when(mockExecution.getVariable(Prefix + "networkReturnCode")).thenReturn("500");

        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.validateCreateNetworkResponse(mockExecution);

        verify(mockExecution).setVariable("prefix", Prefix);
        verify(mockExecution).setVariable(Prefix + "isNetworkRollbackNeeded", true);
        verify(mockExecution).setVariable(Prefix + "createNetworkResponse", networkException500);
        verify(mockExecution).setVariable(Prefix + "rollbackNetworkRequest", "<rollbackNetworkRequest/>");
        verify(mockExecution, never()).setVariable(eq("WorkflowException"), any());

    }

    @Test
    // @Ignore
    public void validateSDNCResponse() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "assignSDNCResponse")).thenReturn(sdncAdapterWorkflowResponse);
        when(mockExecution.getVariable("prefix")).thenReturn(Prefix + "");
        when(mockExecution.getVariable("SDNCA_SuccessIndicator")).thenReturn(true);
        when(mockExecution.getVariable(Prefix + "sdncReturnCode")).thenReturn("200");
        when(mockExecution.getVariable(Prefix + "isResponseGood")).thenReturn(true);

        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        try {
            DoCreateNetworkInstance.validateSDNCResponse(mockExecution);
            verify(mockExecution).setVariable(Prefix + "isSdncRollbackNeeded", true);

        } catch (Exception ex) {

        }
        // MockitoDebuggerImpl debugger = new MockitoDebuggerImpl()
        // debugger.printInvocations(mockExecution)

        // verify(mockExecution).setVariable(Prefix + "isSdncRollbackNeeded", true)

    }

    @Test
    // @Ignore
    public void validateSDNCResponse_Error() {

        WorkflowException workflowException = new WorkflowException("DoCreateNetworkInstance", 2500,
                "Received error from SNDC Adapter: HTTP Status 500.");

        // ExecutionEntity mockExecution = mock(ExecutionEntity.class)
        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "assignSDNCResponse")).thenReturn(sdncAdapterWorkflowResponse_Error);
        when(mockExecution.getVariable("prefix")).thenReturn(Prefix + "");
        when(mockExecution.getVariable("SDNCA_SuccessIndicator")).thenReturn(false);
        when(mockExecution.getVariable(Prefix + "sdncReturnCode")).thenReturn("200");
        when(mockExecution.getVariable("WorkflowException")).thenReturn(workflowException);

        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        try {
            DoCreateNetworkInstance.validateSDNCResponse(mockExecution);
        } catch (Exception ex) {

        }
        // MockitoDebuggerImpl debugger = new MockitoDebuggerImpl()
        // debugger.printInvocations(mockExecution)

        // verify set prefix = Prefix + ""
        // verify(mockExecution).setVariable(Prefix + "sdncResponseSuccess", false)

    }

    @Test
    // @Ignore
    public void validateRpcSDNCActivateResponse() {

        ExecutionEntity mockExecution = setupMock();
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "activateSDNCResponse")).thenReturn(sdncAdapterWorkflowResponse);
        when(mockExecution.getVariable("prefix")).thenReturn(Prefix + "");
        when(mockExecution.getVariable("SDNCA_SuccessIndicator")).thenReturn(true);
        when(mockExecution.getVariable(Prefix + "sdncActivateReturnCode")).thenReturn("200");

        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        try {
            DoCreateNetworkInstance.validateRpcSDNCActivateResponse(mockExecution);
            verify(mockExecution).setVariable(Prefix + "isSdncActivateRollbackNeeded", true);

        } catch (Exception ex) {

        }
        // MockitoDebuggerImpl debugger = new MockitoDebuggerImpl()
        // debugger.printInvocations(mockExecution)

        // verify(mockExecution).setVariable(Prefix + "isSdncRollbackNeeded", true)

    }

    @Test
    // @Ignore
    public void prepareRollbackData() {

        WorkflowException workflowException = new WorkflowException("DoCreateNetworkInstance", 2500,
                "Received error from Network Adapter: JBWEB000065: HTTP Status 500.");

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable(Prefix + "rollbackSDNCRequest")).thenReturn(rollbackSDNCRequest);
        when(mockExecution.getVariable(Prefix + "rollbackActivateSDNCRequest")).thenReturn(rollbackActivateSDNCRequest);
        when(mockExecution.getVariable(Prefix + "rollbackNetworkRequest")).thenReturn(rollbackNetworkRequest);
        when(mockExecution.getVariable("WorkflowException")).thenReturn(workflowException);

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.prepareRollbackData(mockExecution);

        // verify(mockExecution).getVariable("isDebugLogEnabled")
        verify(mockExecution).setVariable("prefix", Prefix);

    }

    @Test
    public void postProcessResponse() {

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");
        when(mockExecution.getVariable("testProcessKey")).thenReturn("DoCreateNetworkInstanceTest");
        when(mockExecution.getVariable(Prefix + "isException")).thenReturn(false);
        when(mockExecution.getVariable("sdncVersion")).thenReturn("1702");
        when(mockExecution.getVariable(Prefix + "rollbackSDNCRequest")).thenReturn(sdncRpcRollbackRequest);
        when(mockExecution.getVariable(Prefix + "rollbackNetworkRequest")).thenReturn(rollbackSDNCRequest);
        when(mockExecution.getVariable(Prefix + "rollbackActivateSDNCRequest")).thenReturn(sdncActivateRollbackRequest);

        // preProcessRequest(DelegateExecution execution)
        DoCreateNetworkInstance DoCreateNetworkInstance = new DoCreateNetworkInstance();
        DoCreateNetworkInstance.postProcessResponse(mockExecution);

        // verify(mockExecution,atLeastOnce()).getVariable("isDebugLogEnabled")
        verify(mockExecution, atLeastOnce()).setVariable("prefix", Prefix);
        verify(mockExecution, atLeastOnce()).setVariable(Prefix + "Success", true);

    }

    private static <T> T aaiBean(String aaiResponse, String element, Class<T> type) {
        var matcher =
                java.util.regex.Pattern.compile("(?s)<" + element + "\\b.*</" + element + ">").matcher(aaiResponse);
        assertTrue("Fixture has no " + element + " element", matcher.find());
        String namespace = type.getPackage().getAnnotation(XmlSchema.class).namespace();
        String xml = matcher.group().replaceFirst("xmlns=\"[^\"]*\"", "xmlns=\"" + namespace + "\"");
        try {
            return JAXBContext.newInstance(type).createUnmarshaller()
                    .unmarshal(new StreamSource(new java.io.StringReader(xml)), type).getValue();
        } catch (jakarta.xml.bind.JAXBException e) {
            throw new AssertionError("Invalid A&AI fixture for " + type.getSimpleName(), e);
        }
    }

    private static L3Network toL3Network(String aaiResponse) {
        return aaiBean(aaiResponse, "l3-network", L3Network.class);
    }

    private String aaiFile(String name) {
        return FileUtil.readResourceFile("__files/" + name);
    }

    private static MockedConstruction<AAIResourcesClient> mockAaiClient(Map<String, Object> responses,
            List<String> requestedUris) {
        return mockConstruction(AAIResourcesClient.class,
                (client, context) -> when(client.get(any(AAIBaseResourceUri.class), eq(NotFoundException.class)))
                        .thenAnswer(invocation -> {
                            AAIBaseResourceUri<?, ?> resource = invocation.getArgument(0);
                            String uri = resource.build().toString();
                            requestedUris.add(uri);
                            for (Map.Entry<String, Object> response : responses.entrySet()) {
                                if (uri.contains(response.getKey())) {
                                    return new AAIResultWrapper(response.getValue());
                                }
                            }
                            throw new NotFoundException(uri);
                        }));
    }

    private ExecutionEntity setupMock() {

        ProcessDefinition mockProcessDefinition = mock(ProcessDefinition.class);
        when(mockProcessDefinition.getKey()).thenReturn("DoCreateNetworkInstance");
        RepositoryService mockRepositoryService = mock(RepositoryService.class);
        when(mockRepositoryService.getProcessDefinition(null)).thenReturn(mockProcessDefinition);
        when(mockProcessDefinition.getKey()).thenReturn("DoCreateNetworkInstance");
        when(mockProcessDefinition.getId()).thenReturn("100");
        ProcessEngineServices mockProcessEngineServices = mock(ProcessEngineServices.class);
        when(mockProcessEngineServices.getRepositoryService()).thenReturn(mockRepositoryService);

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        // Initialize prerequisite variables

        when(mockExecution.getId()).thenReturn("100");
        when(mockExecution.getProcessDefinitionId()).thenReturn("DoCreateNetworkInstance");
        when(mockExecution.getProcessInstanceId()).thenReturn("DoCreateNetworkInstance");
        when(mockExecution.getProcessEngineServices()).thenReturn(mockProcessEngineServices);
        when(mockExecution.getProcessEngineServices().getRepositoryService()
                .getProcessDefinition(mockExecution.getProcessDefinitionId())).thenReturn(mockProcessDefinition);

        return mockExecution;
    }
}
