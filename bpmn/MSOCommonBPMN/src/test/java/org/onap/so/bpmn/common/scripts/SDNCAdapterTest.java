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
import org.camunda.bpm.engine.ProcessEngineServices;
import org.camunda.bpm.engine.RepositoryService;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.camunda.bpm.engine.repository.ProcessDefinition;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.so.bpmn.common.scripts.SDNCAdapter;
import org.onap.so.bpmn.mock.FileUtil;

@RunWith(MockitoJUnitRunner.Silent.class)
public class SDNCAdapterTest {

    @Before
    public void init() {
        MockitoAnnotations.initMocks(this);
        System.setProperty("jboss.qualified.host.name", "myhost.com");
    }

    String workflowResponse = ("<sdncadapterworkflow:SDNCAdapterWorkflowResponse xmlns=\"com:att:sdnctl:l3api\"\n"
            + "                                                 xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
            + "                                                 xmlns:tag0=\"http://org.onap/workflow/sdnc/adapter/schema/v1\"\n"
            + "                                                 xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">\n"
            + "   <sdncadapterworkflow:response-data>\n" + "      <tag0:CallbackHeader>\n"
            + "         <tag0:RequestId>testRequestId</tag0:RequestId>\n"
            + "         <tag0:ResponseCode>200</tag0:ResponseCode>\n"
            + "         <tag0:ResponseMessage>OK</tag0:ResponseMessage>\n" + "      </tag0:CallbackHeader>\n"
            + "      <tag0:RequestData xsi:type=\"xs:string\">\n" + "         <layer3-service-list>\n"
            + "            <service-instance-id>FK/VLXM/003717//SW_INTERNET</service-instance-id>\n"
            + "            <service-status>\n" + "               <rpc-name>service-configuration-operation</rpc-name>\n"
            + "               <rpc-action>activate</rpc-action>\n"
            + "               <request-status>synccomplete</request-status>\n"
            + "               <final-indicator>N</final-indicator>\n"
            + "               <l3sdn-action>Layer3ServiceActivateRequest</l3sdn-action>\n"
            + "               <l3sdn-subaction>SUPP</l3sdn-subaction>\n"
            + "               <response-timestamp>2015-04-28T21:32:11.386Z</response-timestamp>\n"
            + "            </service-status>\n" + "            <service-data>\n"
            + "               <internet-evc-access-information>\n" + "                  <ip-version>ds</ip-version>\n"
            + "                  <internet-evc-speed-value>8</internet-evc-speed-value>\n"
            + "                  <internet-evc-speed-units>Mbps</internet-evc-speed-units>\n"
            + "               </internet-evc-access-information>\n" + "               <vr-lan>\n"
            + "                  <vr-lan-interface>\n" + "                     <static-routes>\n"
            + "                        <v6-static-routes>\n"
            + "                           <v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
            + "                           <v6-static-route-prefix>2001:1890:12e3:2da::</v6-static-route-prefix>\n"
            + "                           <v6-static-route-prefix-length>28</v6-static-route-prefix-length>\n"
            + "                        </v6-static-routes>\n" + "                        <v4-static-routes>\n"
            + "                           <v4-static-route-prefix>255.255.252.1</v4-static-route-prefix>\n"
            + "                           <v4-next-hop-address>192.168.1.15</v4-next-hop-address>\n"
            + "                           <v4-static-route-prefix-length>28</v4-static-route-prefix-length>\n"
            + "                        </v4-static-routes>\n" + "                        <v6-static-routes>\n"
            + "                           <v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
            + "                           <v6-static-route-prefix>2001:1890:12e3:2da::</v6-static-route-prefix>\n"
            + "                           <v6-static-route-prefix-length>28</v6-static-route-prefix-length>\n"
            + "                        </v6-static-routes>\n" + "                        <v4-static-routes>\n"
            + "                           <v4-static-route-prefix>255.255.252.2</v4-static-route-prefix>\n"
            + "                           <v4-next-hop-address>192.168.1.15</v4-next-hop-address>\n"
            + "                           <v4-static-route-prefix-length>28</v4-static-route-prefix-length>\n"
            + "                        </v4-static-routes>\n" + "                        <v4-static-routes>\n"
            + "                           <v4-static-route-prefix>255.255.252.3</v4-static-route-prefix>\n"
            + "                           <v4-next-hop-address>192.168.1.15</v4-next-hop-address>\n"
            + "                           <v4-static-route-prefix-length>28</v4-static-route-prefix-length>\n"
            + "                        </v4-static-routes>\n" + "                     </static-routes>\n"
            + "                     <dhcp>\n"
            + "                        <v6-dhcp-server-enabled>N</v6-dhcp-server-enabled>\n"
            + "                        <v4-dhcp-server-enabled>Y</v4-dhcp-server-enabled>\n"
            + "                        <use-v6-default-pool>N</use-v6-default-pool>\n"
            + "                        <excluded-v4-dhcp-addresses-from-default-pool>\n"
            + "                           <excluded-v4-address>192.168.1.7</excluded-v4-address>\n"
            + "                        </excluded-v4-dhcp-addresses-from-default-pool>\n"
            + "                        <excluded-v4-dhcp-addresses-from-default-pool>\n"
            + "                           <excluded-v4-address>192.168.1.8</excluded-v4-address>\n"
            + "                        </excluded-v4-dhcp-addresses-from-default-pool>\n"
            + "                        <v4-dhcp-pools>\n"
            + "                           <v4-dhcp-relay-next-hop-address>1.1.1.1</v4-dhcp-relay-next-hop-address>\n"
            + "                           <v4-dhcp-pool-prefix-length>28</v4-dhcp-pool-prefix-length>\n"
            + "                           <excluded-v4-addresses>\n"
            + "                              <excluded-v4-address>192.168.1.5</excluded-v4-address>\n"
            + "                           </excluded-v4-addresses>\n"
            + "                           <v4-dhcp-relay-gateway-address>2.2.2.1</v4-dhcp-relay-gateway-address>\n"
            + "                           <excluded-v4-addresses>\n"
            + "                              <excluded-v4-address>192.168.1.6</excluded-v4-address>\n"
            + "                           </excluded-v4-addresses>\n"
            + "                           <v4-dhcp-pool-prefix>192.155.2.3</v4-dhcp-pool-prefix>\n"
            + "                        </v4-dhcp-pools>\n" + "                        <v4-dhcp-pools>\n"
            + "                           <v4-dhcp-relay-next-hop-address>1.1.1.2</v4-dhcp-relay-next-hop-address>\n"
            + "                           <v4-dhcp-pool-prefix-length>28</v4-dhcp-pool-prefix-length>\n"
            + "                           <excluded-v4-addresses>\n"
            + "                              <excluded-v4-address>192.168.1.6</excluded-v4-address>\n"
            + "                           </excluded-v4-addresses>\n"
            + "                           <v4-dhcp-relay-gateway-address>2.2.2.2</v4-dhcp-relay-gateway-address>\n"
            + "                           <excluded-v4-addresses>\n"
            + "                              <excluded-v4-address>192.168.1.7</excluded-v4-address>\n"
            + "                           </excluded-v4-addresses>\n"
            + "                           <v4-dhcp-pool-prefix>192.155.2.4</v4-dhcp-pool-prefix>\n"
            + "                        </v4-dhcp-pools>\n"
            + "                        <use-v4-default-pool>Y</use-v4-default-pool>\n"
            + "                        <excluded-v6-dhcp-addresses-from-default-pool>\n"
            + "                           <excluded-v6-address>1:5</excluded-v6-address>\n"
            + "                        </excluded-v6-dhcp-addresses-from-default-pool>\n"
            + "                        <excluded-v6-dhcp-addresses-from-default-pool>\n"
            + "                           <excluded-v6-address>1:6</excluded-v6-address>\n"
            + "                        </excluded-v6-dhcp-addresses-from-default-pool>\n"
            + "                        <v6-dhcp-pools>\n"
            + "                           <v6-dhcp-relay-next-hop-address>4:4</v6-dhcp-relay-next-hop-address>\n"
            + "                           <v6-dhcp-pool-prefix-length>28</v6-dhcp-pool-prefix-length>\n"
            + "                           <excluded-v6-addresses>\n"
            + "                              <excluded-v6-address>1:1</excluded-v6-address>\n"
            + "                           </excluded-v6-addresses>\n"
            + "                           <v6-dhcp-relay-gateway-address>3:3</v6-dhcp-relay-gateway-address>\n"
            + "                           <excluded-v6-addresses>\n"
            + "                              <excluded-v6-address>2:2</excluded-v6-address>\n"
            + "                           </excluded-v6-addresses>\n"
            + "                           <v6-dhcp-pool-prefix>0:0</v6-dhcp-pool-prefix>\n"
            + "                        </v6-dhcp-pools>\n" + "                        <v6-dhcp-pools>\n"
            + "                           <v6-dhcp-relay-next-hop-address>4:4</v6-dhcp-relay-next-hop-address>\n"
            + "                           <v6-dhcp-pool-prefix-length>28</v6-dhcp-pool-prefix-length>\n"
            + "                           <excluded-v6-addresses>\n"
            + "                              <excluded-v6-address>1:1</excluded-v6-address>\n"
            + "                           </excluded-v6-addresses>\n"
            + "                           <v6-dhcp-relay-gateway-address>3:3</v6-dhcp-relay-gateway-address>\n"
            + "                           <excluded-v6-addresses>\n"
            + "                              <excluded-v6-address>2:2</excluded-v6-address>\n"
            + "                           </excluded-v6-addresses>\n"
            + "                           <v6-dhcp-pool-prefix>0:0</v6-dhcp-pool-prefix>\n"
            + "                        </v6-dhcp-pools>\n" + "                     </dhcp>\n"
            + "                     <firewall-lite>\n"
            + "                        <stateful-firewall-lite-v6-enabled>N</stateful-firewall-lite-v6-enabled>\n"
            + "                        <stateful-firewall-lite-v4-enabled>Y</stateful-firewall-lite-v4-enabled>\n"
            + "                        <v4-firewall-packet-filters>\n"
            + "                           <v4-firewall-prefix>0.0.0.1</v4-firewall-prefix>\n"
            + "                           <v4-firewall-prefix-length>1</v4-firewall-prefix-length>\n"
            + "                           <allow-icmp-ping>Y</allow-icmp-ping>\n"
            + "                           <udp-ports>\n"
            + "                              <port-number>1</port-number>\n"
            + "                           </udp-ports>\n" + "                           <tcp-ports>\n"
            + "                              <port-number>1</port-number>\n"
            + "                           </tcp-ports>\n" + "                        </v4-firewall-packet-filters>\n"
            + "                        <v4-firewall-packet-filters>\n"
            + "                           <v4-firewall-prefix>0.0.0.2</v4-firewall-prefix>\n"
            + "                           <v4-firewall-prefix-length>2</v4-firewall-prefix-length>\n"
            + "                           <allow-icmp-ping>Y</allow-icmp-ping>\n"
            + "                           <udp-ports>\n"
            + "                              <port-number>2</port-number>\n"
            + "                           </udp-ports>\n" + "                           <tcp-ports>\n"
            + "                              <port-number>2</port-number>\n"
            + "                           </tcp-ports>\n" + "                        </v4-firewall-packet-filters>\n"
            + "                        <v6-firewall-packet-filters>\n"
            + "                           <v6-firewall-prefix>:</v6-firewall-prefix>\n"
            + "                           <v6-firewall-prefix-length>0</v6-firewall-prefix-length>\n"
            + "                           <allow-icmp-ping>Y</allow-icmp-ping>\n"
            + "                           <udp-ports>\n"
            + "                              <port-number>3</port-number>\n"
            + "                           </udp-ports>\n" + "                           <tcp-ports>\n"
            + "                              <port-number>3</port-number>\n"
            + "                           </tcp-ports>\n" + "                        </v6-firewall-packet-filters>\n"
            + "                        <v6-firewall-packet-filters>\n"
            + "                           <v6-firewall-prefix>:</v6-firewall-prefix>\n"
            + "                           <v6-firewall-prefix-length>1</v6-firewall-prefix-length>\n"
            + "                           <allow-icmp-ping>Y</allow-icmp-ping>\n"
            + "                           <udp-ports>\n"
            + "                              <port-number>4</port-number>\n"
            + "                           </udp-ports>\n" + "                           <tcp-ports>\n"
            + "                              <port-number>4</port-number>\n"
            + "                           </tcp-ports>\n" + "                        </v6-firewall-packet-filters>\n"
            + "                     </firewall-lite>\n" + "                     <pat>\n"
            + "                        <v4-pat-pools>\n"
            + "                           <v4-pat-pool-prefix>192.168.1.44</v4-pat-pool-prefix>\n"
            + "                           <v4-pat-pool-next-hop-address>192.168.1.5</v4-pat-pool-next-hop-address>\n"
            + "                           <v4-pat-pool-prefix-length>0</v4-pat-pool-prefix-length>\n"
            + "                        </v4-pat-pools>\n"
            + "                        <use-v4-default-pool>Y</use-v4-default-pool>\n"
            + "                        <v4-pat-enabled>N</v4-pat-enabled>\n"
            + "                        <v4-pat-pools>\n"
            + "                           <v4-pat-pool-prefix>192.168.1.45</v4-pat-pool-prefix>\n"
            + "                           <v4-pat-pool-next-hop-address>192.168.1.6</v4-pat-pool-next-hop-address>\n"
            + "                           <v4-pat-pool-prefix-length>28</v4-pat-pool-prefix-length>\n"
            + "                        </v4-pat-pools>\n" + "                     </pat>\n"
            + "                     <nat>\n" + "                        <v4-nat-enabled>Y</v4-nat-enabled>\n"
            + "                        <v4-nat-mapping-entries>\n"
            + "                           <v4-nat-internal>0.0.0.0</v4-nat-internal>\n"
            + "                           <v4-nat-next-hop-address>0.0.0.0</v4-nat-next-hop-address>\n"
            + "                           <v4-nat-external>0.0.0.0</v4-nat-external>\n"
            + "                        </v4-nat-mapping-entries>\n"
            + "                        <v4-nat-mapping-entries>\n"
            + "                           <v4-nat-internal>0.0.0.1</v4-nat-internal>\n"
            + "                           <v4-nat-next-hop-address>0.0.0.1</v4-nat-next-hop-address>\n"
            + "                           <v4-nat-external>0.0.0.1</v4-nat-external>\n"
            + "                        </v4-nat-mapping-entries>\n" + "                     </nat>\n"
            + "                     <vr-designation>primary</vr-designation>\n"
            + "                     <v4-vce-loopback-address>162.200.3.144</v4-vce-loopback-address>\n"
            + "                     <v6-vr-lan-prefix-length>64</v6-vr-lan-prefix-length>\n"
            + "                     <v6-vce-wan-address>2001:1890:12e3:2da::</v6-vce-wan-address>\n"
            + "                     <v6-vr-lan-prefix>2620:0:10d0:f:ffff:ffff:ffff:fffe</v6-vr-lan-prefix>\n"
            + "                     <v4-vr-lan-prefix-length>24</v4-vr-lan-prefix-length>\n"
            + "                     <v4-vr-lan-prefix>10.192.27.254</v4-vr-lan-prefix>\n"
            + "                     <v4-public-lan-prefixes>\n"
            + "                        <t-provided-v4-lan-public-prefixes>\n"
            + "                           <request-index>1</request-index>\n"
            + "                           <v4-next-hop-address>192.168.1.2</v4-next-hop-address>\n"
            + "                           <v4-lan-public-prefix>192.168.1.1</v4-lan-public-prefix>\n"
            + "                           <v4-lan-public-prefix-length>28</v4-lan-public-prefix-length>\n"
            + "                        </t-provided-v4-lan-public-prefixes>\n"
            + "                        <t-provided-v4-lan-public-prefixes>\n"
            + "                           <request-index>1</request-index>\n"
            + "                           <v4-next-hop-address>192.168.1.72</v4-next-hop-address>\n"
            + "                           <v4-lan-public-prefix>192.168.1.71</v4-lan-public-prefix>\n"
            + "                           <v4-lan-public-prefix-length>28</v4-lan-public-prefix-length>\n"
            + "                        </t-provided-v4-lan-public-prefixes>\n"
            + "                        <t-provided-v4-lan-public-prefixes>\n"
            + "                           <request-index>1</request-index>\n"
            + "                           <v4-next-hop-address>192.168.1.68</v4-next-hop-address>\n"
            + "                           <v4-lan-public-prefix>192.168.1.67</v4-lan-public-prefix>\n"
            + "                           <v4-lan-public-prefix-length>28</v4-lan-public-prefix-length>\n"
            + "                        </t-provided-v4-lan-public-prefixes>\n"
            + "                     </v4-public-lan-prefixes>\n" + "                     <v6-public-lan-prefixes>\n"
            + "                        <t-provided-v6-lan-public-prefixes>\n"
            + "                           <request-index>1</request-index>\n"
            + "                           <v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
            + "                           <v6-lan-public-prefix>2001:1890:12e3:2da::</v6-lan-public-prefix>\n"
            + "                           <v6-lan-public-prefix-length>28</v6-lan-public-prefix-length>\n"
            + "                        </t-provided-v6-lan-public-prefixes>\n"
            + "                        <t-provided-v6-lan-public-prefixes>\n"
            + "                           <request-index>1</request-index>\n"
            + "                           <v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
            + "                           <v6-lan-public-prefix>2001:1890:12e3:3da::</v6-lan-public-prefix>\n"
            + "                           <v6-lan-public-prefix-length>28</v6-lan-public-prefix-length>\n"
            + "                        </t-provided-v6-lan-public-prefixes>\n"
            + "                        <t-provided-v6-lan-public-prefixes>\n"
            + "                           <request-index>1</request-index>\n"
            + "                           <v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
            + "                           <v6-lan-public-prefix>2001:1890:12e3:4da::</v6-lan-public-prefix>\n"
            + "                           <v6-lan-public-prefix-length>28</v6-lan-public-prefix-length>\n"
            + "                        </t-provided-v6-lan-public-prefixes>\n"
            + "                     </v6-public-lan-prefixes>\n" + "                  </vr-lan-interface>\n"
            + "                  <routing-protocol>none</routing-protocol>\n" + "               </vr-lan>\n"
            + "               <ucpe-vms-service-information>\n" + "                  <transport-service-information>\n"
            + "                     <transport-service-type>AVPN</transport-service-type>\n"
            + "                     <access-circuit-info>\n"
            + "                        <access-circuit-id>1</access-circuit-id>\n"
            + "                        <dual-mode>Active</dual-mode>\n"
            + "                     </access-circuit-info>\n" + "                     <access-circuit-info>\n"
            + "                        <access-circuit-id>2</access-circuit-id>\n"
            + "                        <dual-mode>Standby</dual-mode>\n"
            + "                     </access-circuit-info>\n" + "                  </transport-service-information>\n"
            + "                  <ucpe-information>\n"
            + "                     <ucpe-host-name>hostname</ucpe-host-name>\n"
            + "                     <ucpe-activation-code>activecode</ucpe-activation-code>\n"
            + "                     <out-of-band-management-modem>OOB</out-of-band-management-modem>\n"
            + "                  </ucpe-information>\n" + "                  <vnf-list>\n"
            + "                     <vnf-information>\n"
            + "                        <vnf-instance-id>1</vnf-instance-id>\n"
            + "                        <vnf-sequence-number>1</vnf-sequence-number>\n"
            + "                        <vnf-type>ZZ</vnf-type>\n"
            + "                        <vnf-vendor>JUNIPER</vnf-vendor>\n"
            + "                        <vnf-model>MODEL1</vnf-model>\n" + "                        <vnf-id>1</vnf-id>\n"
            + "                        <prov-status>1</prov-status>\n"
            + "                        <operational-state>1</operational-state>\n"
            + "                        <orchestration-status>1</orchestration-status>\n"
            + "                        <equipment-role>1</equipment-role>\n"
            + "                     </vnf-information>\n" + "                     <vnf-information>\n"
            + "                        <vnf-instance-id>2</vnf-instance-id>\n"
            + "                        <vnf-sequence-number>2</vnf-sequence-number>\n"
            + "                        <vnf-type>HY</vnf-type>\n"
            + "                        <vnf-vendor>JUNIPER</vnf-vendor>\n"
            + "                        <vnf-model>MODEL2</vnf-model>\n" + "                        <vnf-id>2</vnf-id>\n"
            + "                        <prov-status>2</prov-status>\n"
            + "                        <operational-state>2</operational-state>\n"
            + "                        <orchestration-status>2</orchestration-status>\n"
            + "                        <equipment-role>2</equipment-role>\n"
            + "                     </vnf-information>\n" + "                  </vnf-list>\n"
            + "               </ucpe-vms-service-information>\n" + "               <request-information>\n"
            + "                  <request-action>Layer3ServiceActivateRequest</request-action>\n"
            + "                  <order-number>4281555</order-number>\n"
            + "                  <request-id>155415ab-b4a7-4382-b4c6-d17d9sm42855</request-id>\n"
            + "                  <notification-url>https://csi-tst-q22.it.com:22443/Services/com/cingular/csi/sdn/SendManagedNetworkStatusNotification.jws</notification-url>\n"
            + "                  <source>OMX</source>\n" + "                  <order-version>1</order-version>\n"
            + "               </request-information>\n" + "               <sdnc-request-header>\n"
            + "                  <svc-action>activate</svc-action>\n"
            + "                  <svc-notification-url>https://localhost:8443/adapters/rest/SDNCNotify</svc-notification-url>\n"
            + "                  <svc-request-id>5b1f3c5d-cdf9-488d-8a4b-d3f1229d7760</svc-request-id>\n"
            + "               </sdnc-request-header>\n" + "               <l2-homing-information>\n"
            + "                  <topology>MultiPoint</topology>\n"
            + "                  <preferred-aic-clli>MTSNJA4LCP1</preferred-aic-clli>\n"
            + "                  <evc-name>AS/VLXM/003717//SW</evc-name>\n"
            + "               </l2-homing-information>\n" + "               <service-information>\n"
            + "                  <service-instance-id>FK/VLXM/003717//SW_INTERNET</service-instance-id>\n"
            + "                  <subscriber-name>ST E2E Test42855_1300004281555</subscriber-name>\n"
            + "                  <service-type>SDN-ETHERNET-INTERNET</service-type>\n"
            + "               </service-information>\n" + "               <internet-service-change-details>\n"
            + "                  <internet-evc-speed-value>10</internet-evc-speed-value>\n"
            + "                  <internet-evc-speed-units>Kbps</internet-evc-speed-units>\n"
            + "                  <t-provided-v4-lan-public-prefixes>\n"
            + "                     <request-index>1</request-index>\n"
            + "                     <v4-next-hop-address>192.168.1.15</v4-next-hop-address>\n"
            + "                     <v4-lan-public-prefix>192.168.1.15</v4-lan-public-prefix>\n"
            + "                     <v4-lan-public-prefix-length>28</v4-lan-public-prefix-length>\n"
            + "                  </t-provided-v4-lan-public-prefixes>\n"
            + "                  <t-provided-v4-lan-public-prefixes>\n"
            + "                     <request-index>2</request-index>\n"
            + "                     <v4-next-hop-address>192.168.1.16</v4-next-hop-address>\n"
            + "                     <v4-lan-public-prefix>192.168.1.16</v4-lan-public-prefix>\n"
            + "                     <v4-lan-public-prefix-length>28</v4-lan-public-prefix-length>\n"
            + "                  </t-provided-v4-lan-public-prefixes>\n"
            + "                  <t-provided-v6-lan-public-prefixes>\n"
            + "                     <request-index>1</request-index>\n"
            + "                     <v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
            + "                     <v6-lan-public-prefix>2001:1890:12e3:2da::</v6-lan-public-prefix>\n"
            + "                     <v6-lan-public-prefix-length>28</v6-lan-public-prefix-length>\n"
            + "                  </t-provided-v6-lan-public-prefixes>\n"
            + "                  <t-provided-v6-lan-public-prefixes>\n"
            + "                     <request-index>1</request-index>\n"
            + "                     <v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
            + "                     <v6-lan-public-prefix>2001:1890:12e3:2da::</v6-lan-public-prefix>\n"
            + "                     <v6-lan-public-prefix-length>28</v6-lan-public-prefix-length>\n"
            + "                  </t-provided-v6-lan-public-prefixes>\n"
            + "               </internet-service-change-details>\n" + "            </service-data>\n"
            + "         </layer3-service-list>\n" + "      </tag0:RequestData>\n"
            + "   </sdncadapterworkflow:response-data>\n" + "</sdncadapterworkflow:SDNCAdapterWorkflowResponse>");

    String sdncAdapterRequest = ("\n"
            + "\t\t\t<SOAP-ENV:Envelope xmlns:SOAP-ENV=\"http://schemas.xmlsoap.org/soap/envelope/\">\n"
            + "\t\t\t<SOAP-ENV:Body>\n"
            + "\t\t\t<aetgt:SDNCAdapterRequest xmlns:aetgt=\"http://org.onap/workflow/sdnc/adapter/schema/v1\" xmlns:sdncadaptersc=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
            + "\t\t\t<sdncadapter:RequestHeader xmlns:sdncadapter=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
            + "\t\t\t<sdncadapter:RequestId>745b1b50-e39e-4685-9cc8-c71f0bde8bf0</sdncadapter:RequestId>\n"
            + "\t\t\t<sdncadapter:SvcAction>query</sdncadapter:SvcAction>\n"
            + "\t\t\t<sdncadapter:SvcOperation>services/layer3-service-list/AS%2FVLXM%2F000199%2F%2FSB_INTERNET</sdncadapter:SvcOperation>\n"
            + "\t\t\t<sdncadapter:CallbackUrl>http://myhost.com:28080/mso/sdncAdapterCallbackServiceImpl</sdncadapter:CallbackUrl>\n"
            + "\t\t\t</sdncadapter:RequestHeader>\n" + "\t\t\t<sdncadaptersc:RequestData>\n"
            + "\t\t\t\t<rest:payload xmlns:rest=\"http://schemas.activebpel.org/REST/2007/12/01/aeREST.xsd\"\n"
            + "              contentType=\"text/xml\">\n"
            + "   <service-request xmlns=\"http://org.onap/so/request/details/schema/v1\">\n"
            + "      <request-information>\n"
            + "         <request-id>12570a36-7388-4c0a-bec4-189ce3kg9956</request-id>\n"
            + "         <request-action>GetLayer3ServiceDetailsRequest</request-action>\n"
            + "         <source>OMX</source>\n" + "      </request-information>\n" + "      <service-information>\n"
            + "         <service-type>SDN-ETHERNET-INTERNET</service-type>\n"
            + "         <service-instance-id>PD/VLXM/003717//SW_INTERNET</service-instance-id>\n"
            + "      </service-information>\n" + "   </service-request>\n" + "</rest:payload>\n"
            + "\t\t\t</sdncadaptersc:RequestData></aetgt:SDNCAdapterRequest></SOAP-ENV:Body></SOAP-ENV:Envelope>");

    String sdncAdapterResponse =
            ("<sdncadapterworkflow:SDNCAdapterWorkflowResponse xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "<sdncadapterworkflow:response-data>\n"
                    + "<tag0:CallbackHeader xmlns:tag0=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <tag0:RequestId>39542e39-ccc3-4d1a-8b79-04ce88526613</tag0:RequestId>\n"
                    + "   <tag0:ResponseCode>404</tag0:ResponseCode>\n"
                    + "   <tag0:ResponseMessage>Error processing request to SDNC. Not Found.\n"
                    + "\t\t\thttps://localhost:8443/restconf/config/L3SDN-API:services/layer3-service-list/MVM%2FVLXP%2F000855%2F%2FShakeout.\n"
                    + "\t\t\tSDNC Returned-[error-type:application, error-tag:data-missing,\n"
                    + "\t\t\terror-message:Request could not be completed because the relevant\n"
                    + "\t\t\tdata model content does not exist.]</tag0:ResponseMessage>\n" + "</tag0:CallbackHeader>\n"
                    + "</sdncadapterworkflow:response-data>\n"
                    + "</sdncadapterworkflow:SDNCAdapterWorkflowResponse>\n");

    String workflowErrorResponse = ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
            + "\t\t\t\t\t\t\t\t<aetgt:ErrorMessage>Received error from SDN-C: Error processing request to SDNC. Not Found.\n"
            + "\t\t\thttps://localhost:8443/restconf/config/L3SDN-API:services/layer3-service-list/MVM%2FVLXP%2F000855%2F%2FShakeout.\n"
            + "\t\t\tSDNC Returned-[error-type:application, error-tag:data-missing,\n"
            + "\t\t\terror-message:Request could not be completed because the relevant\n"
            + "\t\t\tdata model content does not exist.]</aetgt:ErrorMessage>\n"
            + "\t\t\t\t\t\t\t\t<aetgt:ErrorCode>5300</aetgt:ErrorCode>\n"
            + "\t\t\t\t\t\t\t\t<aetgt:SourceSystemErrorCode>404</aetgt:SourceSystemErrorCode>\n"
            + "\t\t\t\t\t\t\t\t</aetgt:WorkflowException>");

    String workflowErrorResponse1 = ("<aetgt:WorkflowException xmlns:aetgt=\"http://org.onap/so/workflow/schema/v1\">\n"
            + "\t\t\t\t\t<aetgt:ErrorMessage>Invalid Callback Response from SDNC Adapter</aetgt:ErrorMessage>\n"
            + "\t\t\t\t\t<aetgt:ErrorCode>5300</aetgt:ErrorCode>\n" + "\t\t\t\t  </aetgt:WorkflowException>");

    String enhancedCallbackRequestData =
            ("<tag0:RequestData xmlns:tag0=\"http://org.onap/workflow/sdnc/adapter/schema/v1\"\n"
                    + "                  xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"\n"
                    + "                  xsi:type=\"xs:string\">\t\t\t\t<layer3-service-list xmlns=\"com:att:sdnctl:l3api\">\n"
                    + "\t\t\t\t\t<service-instance-id>FK/VLXM/003717//SW_INTERNET</service-instance-id>\n"
                    + "\t\t\t\t\t<service-status>\n"
                    + "\t\t\t\t\t\t<rpc-name>service-configuration-operation</rpc-name>\n"
                    + "\t\t\t\t\t\t<rpc-action>activate</rpc-action>\n"
                    + "\t\t\t\t\t\t<request-status>synccomplete</request-status>\n"
                    + "\t\t\t\t\t\t<final-indicator>N</final-indicator>\n"
                    + "\t\t\t\t\t\t<l3sdn-action>Layer3ServiceActivateRequest</l3sdn-action>\n"
                    + "\t\t\t\t\t\t<l3sdn-subaction>SUPP</l3sdn-subaction>\n"
                    + "\t\t\t\t\t\t<response-timestamp>2015-04-28T21:32:11.386Z</response-timestamp>\n"
                    + "\t\t\t\t\t</service-status>\n" + "\t\t\t\t\t<service-data>\n"
                    + "\t\t\t\t\t\t<internet-evc-access-information>\n" + "\t\t\t\t\t\t\t<ip-version>ds</ip-version>\n"
                    + "\t\t\t\t\t\t\t<internet-evc-speed-value>8</internet-evc-speed-value>\n"
                    + "\t\t\t\t\t\t\t<internet-evc-speed-units>Mbps</internet-evc-speed-units>\n"
                    + "\t\t\t\t\t\t</internet-evc-access-information>\n"
                    + "\t\t\t\t\t\t<vr-lan xmlns=\"com:att:sdnctl:l3api\">\n" + "\t\t\t\t\t\t\t<vr-lan-interface>\n"
                    + "\t\t\t\t\t\t\t\t<static-routes>\n" + "\t\t\t\t\t\t\t\t\t<v6-static-routes>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-static-route-prefix>2001:1890:12e3:2da::</v6-static-route-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-static-route-prefix-length>28</v6-static-route-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</v6-static-routes>\n" + "\t\t\t\t\t\t\t\t\t<v4-static-routes>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-static-route-prefix>255.255.252.1</v4-static-route-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-next-hop-address>192.168.1.15</v4-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-static-route-prefix-length>28</v4-static-route-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</v4-static-routes>\n" + "\t\t\t\t\t\t\t\t\t<v6-static-routes>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-static-route-prefix>2001:1890:12e3:2da::</v6-static-route-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-static-route-prefix-length>28</v6-static-route-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</v6-static-routes>\n" + "\t\t\t\t\t\t\t\t\t<v4-static-routes>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-static-route-prefix>255.255.252.2</v4-static-route-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-next-hop-address>192.168.1.15</v4-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-static-route-prefix-length>28</v4-static-route-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</v4-static-routes>\n" + "\t\t\t\t\t\t\t\t\t<v4-static-routes>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-static-route-prefix>255.255.252.3</v4-static-route-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-next-hop-address>192.168.1.15</v4-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-static-route-prefix-length>28</v4-static-route-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</v4-static-routes>\n" + "\t\t\t\t\t\t\t\t</static-routes>\n"
                    + "\t\t\t\t\t\t\t\t<dhcp>\n"
                    + "\t\t\t\t\t\t\t\t\t<v6-dhcp-server-enabled>N</v6-dhcp-server-enabled>\n"
                    + "\t\t\t\t\t\t\t\t\t<v4-dhcp-server-enabled>Y</v4-dhcp-server-enabled>\n"
                    + "\t\t\t\t\t\t\t\t\t<use-v6-default-pool>N</use-v6-default-pool>\n"
                    + "\t\t\t\t\t\t\t\t\t<excluded-v4-dhcp-addresses-from-default-pool>\n"
                    + "\t\t\t\t\t\t\t\t\t  <excluded-v4-address>192.168.1.7</excluded-v4-address>\n"
                    + "\t\t\t\t\t\t\t\t\t</excluded-v4-dhcp-addresses-from-default-pool>\n"
                    + "\t\t\t\t\t\t\t\t\t<excluded-v4-dhcp-addresses-from-default-pool>\n"
                    + "\t\t\t\t\t\t\t\t\t  <excluded-v4-address>192.168.1.8</excluded-v4-address>\n"
                    + "\t\t\t\t\t\t\t\t\t</excluded-v4-dhcp-addresses-from-default-pool>\n"
                    + "\t\t\t\t\t\t\t\t\t<v4-dhcp-pools>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-dhcp-relay-next-hop-address>1.1.1.1</v4-dhcp-relay-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-dhcp-pool-prefix-length>28</v4-dhcp-pool-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<excluded-v4-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t\t<excluded-v4-address>192.168.1.5</excluded-v4-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t</excluded-v4-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-dhcp-relay-gateway-address>2.2.2.1</v4-dhcp-relay-gateway-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<excluded-v4-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t\t<excluded-v4-address>192.168.1.6</excluded-v4-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t</excluded-v4-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-dhcp-pool-prefix>192.155.2.3</v4-dhcp-pool-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t</v4-dhcp-pools>\n" + "\t\t\t\t\t\t\t\t\t<v4-dhcp-pools>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-dhcp-relay-next-hop-address>1.1.1.2</v4-dhcp-relay-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-dhcp-pool-prefix-length>28</v4-dhcp-pool-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<excluded-v4-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t\t<excluded-v4-address>192.168.1.6</excluded-v4-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t</excluded-v4-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-dhcp-relay-gateway-address>2.2.2.2</v4-dhcp-relay-gateway-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<excluded-v4-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t\t<excluded-v4-address>192.168.1.7</excluded-v4-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t</excluded-v4-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-dhcp-pool-prefix>192.155.2.4</v4-dhcp-pool-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t</v4-dhcp-pools>\n"
                    + "\t\t\t\t\t\t\t\t\t<use-v4-default-pool>Y</use-v4-default-pool>\n"
                    + "\t\t\t\t\t\t\t\t\t<excluded-v6-dhcp-addresses-from-default-pool>\n"
                    + "\t\t\t\t\t\t\t\t\t  <excluded-v6-address>1:5</excluded-v6-address>\n"
                    + "\t\t\t\t\t\t\t\t\t</excluded-v6-dhcp-addresses-from-default-pool>\n"
                    + "\t\t\t\t\t\t\t\t\t<excluded-v6-dhcp-addresses-from-default-pool>\n"
                    + "\t\t\t\t\t\t\t\t\t  <excluded-v6-address>1:6</excluded-v6-address>\n"
                    + "\t\t\t\t\t\t\t\t\t</excluded-v6-dhcp-addresses-from-default-pool>\n"
                    + "\t\t\t\t\t\t\t\t\t<v6-dhcp-pools>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-dhcp-relay-next-hop-address>4:4</v6-dhcp-relay-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-dhcp-pool-prefix-length>28</v6-dhcp-pool-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<excluded-v6-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t\t<excluded-v6-address>1:1</excluded-v6-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t</excluded-v6-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-dhcp-relay-gateway-address>3:3</v6-dhcp-relay-gateway-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<excluded-v6-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t\t<excluded-v6-address>2:2</excluded-v6-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t</excluded-v6-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-dhcp-pool-prefix>0:0</v6-dhcp-pool-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t</v6-dhcp-pools>\n" + "\t\t\t\t\t\t\t\t\t<v6-dhcp-pools>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-dhcp-relay-next-hop-address>4:4</v6-dhcp-relay-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-dhcp-pool-prefix-length>28</v6-dhcp-pool-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<excluded-v6-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t\t<excluded-v6-address>1:1</excluded-v6-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t</excluded-v6-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-dhcp-relay-gateway-address>3:3</v6-dhcp-relay-gateway-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<excluded-v6-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t\t<excluded-v6-address>2:2</excluded-v6-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t</excluded-v6-addresses>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-dhcp-pool-prefix>0:0</v6-dhcp-pool-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t</v6-dhcp-pools>\n" + "\t\t\t\t\t\t\t\t</dhcp>\n"
                    + "\t\t\t\t\t\t\t\t<firewall-lite>\n"
                    + "\t\t\t\t\t\t\t\t\t<stateful-firewall-lite-v6-enabled>N</stateful-firewall-lite-v6-enabled>\n"
                    + "\t\t\t\t\t\t\t\t\t<stateful-firewall-lite-v4-enabled>Y</stateful-firewall-lite-v4-enabled>\n"
                    + "\t\t\t\t\t\t\t\t\t<v4-firewall-packet-filters>\n"
                    + "\t\t\t\t\t\t\t\t\t  <v4-firewall-prefix>0.0.0.1</v4-firewall-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t  <v4-firewall-prefix-length>1</v4-firewall-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t  <allow-icmp-ping>Y</allow-icmp-ping>\n" + "\t\t\t\t\t\t\t\t\t  <udp-ports>\n"
                    + "\t\t\t\t\t\t\t\t\t    <port-number>1</port-number>\n" + "\t\t\t\t\t\t\t\t\t  </udp-ports>\n"
                    + "\t\t\t\t\t\t\t\t\t  <tcp-ports>\n" + "\t\t\t\t\t\t\t\t\t    <port-number>1</port-number>\n"
                    + "\t\t\t\t\t\t\t\t\t  </tcp-ports>\n" + "\t\t\t\t\t\t\t\t\t</v4-firewall-packet-filters>\n"
                    + "\t\t\t\t\t\t\t\t\t<v4-firewall-packet-filters>\n"
                    + "\t\t\t\t\t\t\t\t\t  <v4-firewall-prefix>0.0.0.2</v4-firewall-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t  <v4-firewall-prefix-length>2</v4-firewall-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t  <allow-icmp-ping>Y</allow-icmp-ping>\n" + "\t\t\t\t\t\t\t\t\t  <udp-ports>\n"
                    + "\t\t\t\t\t\t\t\t\t    <port-number>2</port-number>\n" + "\t\t\t\t\t\t\t\t\t  </udp-ports>\n"
                    + "\t\t\t\t\t\t\t\t\t  <tcp-ports>\n" + "\t\t\t\t\t\t\t\t\t    <port-number>2</port-number>\n"
                    + "\t\t\t\t\t\t\t\t\t  </tcp-ports>\n" + "\t\t\t\t\t\t\t\t\t</v4-firewall-packet-filters>\n"
                    + "\t\t\t\t\t\t\t\t\t<v6-firewall-packet-filters>\n"
                    + "\t\t\t\t\t\t\t\t\t  <v6-firewall-prefix>:</v6-firewall-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t  <v6-firewall-prefix-length>0</v6-firewall-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t  <allow-icmp-ping>Y</allow-icmp-ping>\n" + "\t\t\t\t\t\t\t\t\t  <udp-ports>\n"
                    + "\t\t\t\t\t\t\t\t\t    <port-number>3</port-number>\n" + "\t\t\t\t\t\t\t\t\t  </udp-ports>\n"
                    + "\t\t\t\t\t\t\t\t\t  <tcp-ports>\n" + "\t\t\t\t\t\t\t\t\t    <port-number>3</port-number>\n"
                    + "\t\t\t\t\t\t\t\t\t  </tcp-ports>\n" + "\t\t\t\t\t\t\t\t\t</v6-firewall-packet-filters>\n"
                    + "\t\t\t\t\t\t\t\t\t<v6-firewall-packet-filters>\n"
                    + "\t\t\t\t\t\t\t\t\t  <v6-firewall-prefix>:</v6-firewall-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t  <v6-firewall-prefix-length>1</v6-firewall-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t  <allow-icmp-ping>Y</allow-icmp-ping>\n" + "\t\t\t\t\t\t\t\t\t  <udp-ports>\n"
                    + "\t\t\t\t\t\t\t\t\t    <port-number>4</port-number>\n" + "\t\t\t\t\t\t\t\t\t  </udp-ports>\n"
                    + "\t\t\t\t\t\t\t\t\t  <tcp-ports>\n" + "\t\t\t\t\t\t\t\t\t    <port-number>4</port-number>\n"
                    + "\t\t\t\t\t\t\t\t\t  </tcp-ports>\n" + "\t\t\t\t\t\t\t\t\t</v6-firewall-packet-filters>\n"
                    + "\t\t\t\t\t\t\t\t</firewall-lite>\n" + "\t\t\t\t\t\t\t\t<pat>\n"
                    + "\t\t\t\t\t\t\t\t\t<v4-pat-pools>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-pat-pool-prefix>192.168.1.44</v4-pat-pool-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-pat-pool-next-hop-address>192.168.1.5</v4-pat-pool-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-pat-pool-prefix-length>0</v4-pat-pool-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</v4-pat-pools>\n"
                    + "\t\t\t\t\t\t\t\t\t<use-v4-default-pool>Y</use-v4-default-pool>\n"
                    + "\t\t\t\t\t\t\t\t\t<v4-pat-enabled>N</v4-pat-enabled>\n" + "\t\t\t\t\t\t\t\t\t<v4-pat-pools>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-pat-pool-prefix>192.168.1.45</v4-pat-pool-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-pat-pool-next-hop-address>192.168.1.6</v4-pat-pool-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-pat-pool-prefix-length>28</v4-pat-pool-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</v4-pat-pools>\n" + "\t\t\t\t\t\t\t\t</pat>\n" + "\t\t\t\t\t\t\t\t<nat>\n"
                    + "\t\t\t\t\t\t\t\t  <v4-nat-enabled>Y</v4-nat-enabled>\n"
                    + "\t\t\t\t\t\t\t\t  <v4-nat-mapping-entries>\n"
                    + "\t\t\t\t\t\t\t\t    <v4-nat-internal>0.0.0.0</v4-nat-internal>\n"
                    + "\t\t\t\t\t\t\t\t    <v4-nat-next-hop-address>0.0.0.0</v4-nat-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t    <v4-nat-external>0.0.0.0</v4-nat-external>\n"
                    + "\t\t\t\t\t\t\t\t  </v4-nat-mapping-entries>\n" + "\t\t\t\t\t\t\t\t  <v4-nat-mapping-entries>\n"
                    + "\t\t\t\t\t\t\t\t    <v4-nat-internal>0.0.0.1</v4-nat-internal>\n"
                    + "\t\t\t\t\t\t\t\t    <v4-nat-next-hop-address>0.0.0.1</v4-nat-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t    <v4-nat-external>0.0.0.1</v4-nat-external>\n"
                    + "\t\t\t\t\t\t\t\t  </v4-nat-mapping-entries>\n" + "\t\t\t\t\t\t\t\t</nat>\n"
                    + "\t\t\t\t\t\t\t\t<vr-designation>primary</vr-designation>\n"
                    + "\t\t\t\t\t\t\t\t<v4-vce-loopback-address>162.200.3.144</v4-vce-loopback-address>\n"
                    + "\t\t\t\t\t\t\t\t<v6-vr-lan-prefix-length>64</v6-vr-lan-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t<v6-vce-wan-address>2001:1890:12e3:2da::</v6-vce-wan-address>\n"
                    + "\t\t\t\t\t\t\t\t<v6-vr-lan-prefix>2620:0:10d0:f:ffff:ffff:ffff:fffe</v6-vr-lan-prefix>\n"
                    + "\t\t\t\t\t\t\t\t<v4-vr-lan-prefix-length>24</v4-vr-lan-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t<v4-vr-lan-prefix>10.192.27.254</v4-vr-lan-prefix>\n"
                    + "\t\t\t\t\t\t\t\t<v4-public-lan-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t<t-provided-v4-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<request-index>1</request-index>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-next-hop-address>192.168.1.2</v4-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-lan-public-prefix>192.168.1.1</v4-lan-public-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-lan-public-prefix-length>28</v4-lan-public-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</t-provided-v4-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t<t-provided-v4-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<request-index>1</request-index>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-next-hop-address>192.168.1.72</v4-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-lan-public-prefix>192.168.1.71</v4-lan-public-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-lan-public-prefix-length>28</v4-lan-public-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</t-provided-v4-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t<t-provided-v4-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<request-index>1</request-index>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-next-hop-address>192.168.1.68</v4-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-lan-public-prefix>192.168.1.67</v4-lan-public-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v4-lan-public-prefix-length>28</v4-lan-public-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</t-provided-v4-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t</v4-public-lan-prefixes>\n" + "\t\t\t\t\t\t\t\t<v6-public-lan-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t<t-provided-v6-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<request-index>1</request-index>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-lan-public-prefix>2001:1890:12e3:2da::</v6-lan-public-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-lan-public-prefix-length>28</v6-lan-public-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</t-provided-v6-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t<t-provided-v6-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<request-index>1</request-index>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-lan-public-prefix>2001:1890:12e3:3da::</v6-lan-public-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-lan-public-prefix-length>28</v6-lan-public-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</t-provided-v6-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t<t-provided-v6-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<request-index>1</request-index>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-lan-public-prefix>2001:1890:12e3:4da::</v6-lan-public-prefix>\n"
                    + "\t\t\t\t\t\t\t\t\t\t<v6-lan-public-prefix-length>28</v6-lan-public-prefix-length>\n"
                    + "\t\t\t\t\t\t\t\t\t</t-provided-v6-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t\t</v6-public-lan-prefixes>\n" + "\t\t\t\t\t\t\t</vr-lan-interface>\n"
                    + "\t\t\t\t\t\t\t<routing-protocol>none</routing-protocol>\n" + "\t\t\t\t\t\t</vr-lan>\n"
                    + "<ucpe-vms-service-information>\n" + " <transport-service-information>\n"
                    + "    <transport-service-type>AVPN</transport-service-type>\n" + "\t<access-circuit-info>\n"
                    + "\t   <access-circuit-id>1</access-circuit-id>\n" + "\t   <dual-mode>Active</dual-mode>\n"
                    + "\t</access-circuit-info>\n" + "\t<access-circuit-info>\n"
                    + "\t   <access-circuit-id>2</access-circuit-id>\n" + "\t   <dual-mode>Standby</dual-mode>\n"
                    + "\t</access-circuit-info>\n" + " </transport-service-information>\n" + " <ucpe-information>\n"
                    + "    <ucpe-host-name>hostname</ucpe-host-name>\n"
                    + "    <ucpe-activation-code>activecode</ucpe-activation-code>\n"
                    + "    <out-of-band-management-modem>OOB</out-of-band-management-modem>\n"
                    + "  </ucpe-information>\n" + "  <vnf-list>\n" + "\t<vnf-information>\n"
                    + "\t\t<vnf-instance-id>1</vnf-instance-id>\n"
                    + "\t\t<vnf-sequence-number>1</vnf-sequence-number>\n" + "\t\t<vnf-type>ZZ</vnf-type>\n"
                    + "\t\t<vnf-vendor>JUNIPER</vnf-vendor>\n" + "\t\t<vnf-model>MODEL1</vnf-model>\n"
                    + "\t\t<vnf-id>1</vnf-id>\n" + "\t\t<prov-status>1</prov-status>\n"
                    + "\t\t<operational-state>1</operational-state>\n"
                    + "\t\t<orchestration-status>1</orchestration-status>\n"
                    + "\t\t<equipment-role>1</equipment-role>\n" + "    </vnf-information>\n" + "\t<vnf-information>\n"
                    + "\t\t<vnf-instance-id>2</vnf-instance-id>\n"
                    + "\t\t<vnf-sequence-number>2</vnf-sequence-number>\n" + "\t\t<vnf-type>HY</vnf-type>\n"
                    + "\t\t<vnf-vendor>JUNIPER</vnf-vendor>\n" + "\t\t<vnf-model>MODEL2</vnf-model>\n"
                    + "\t\t<vnf-id>2</vnf-id>\n" + "\t\t<prov-status>2</prov-status>\n"
                    + "\t\t<operational-state>2</operational-state>\n"
                    + "\t\t<orchestration-status>2</orchestration-status>\n"
                    + "\t\t<equipment-role>2</equipment-role>\n" + "    </vnf-information>\n" + "  </vnf-list>\n"
                    + " </ucpe-vms-service-information>\n" + "\t\t\t\t\t\t<request-information>\n"
                    + "\t\t\t\t\t\t\t<request-action>Layer3ServiceActivateRequest</request-action>\n"
                    + "\t\t\t\t\t\t\t<order-number>4281555</order-number>\n"
                    + "\t\t\t\t\t\t\t<request-id>155415ab-b4a7-4382-b4c6-d17d9sm42855</request-id>\n"
                    + "\t\t\t\t\t\t\t<notification-url>https://csi-tst-q22.it.com:22443/Services/com/cingular/csi/sdn/SendManagedNetworkStatusNotification.jws</notification-url>\n"
                    + "\t\t\t\t\t\t\t<source>OMX</source>\n" + "\t\t\t\t\t\t\t<order-version>1</order-version>\n"
                    + "\t\t\t\t\t\t</request-information>\n" + "\t\t\t\t\t\t<sdnc-request-header>\n"
                    + "\t\t\t\t\t\t\t<svc-action>activate</svc-action>\n"
                    + "\t\t\t\t\t\t\t<svc-notification-url>https://localhost:8443/adapters/rest/SDNCNotify</svc-notification-url>\n"
                    + "\t\t\t\t\t\t\t<svc-request-id>5b1f3c5d-cdf9-488d-8a4b-d3f1229d7760</svc-request-id>\n"
                    + "\t\t\t\t\t\t</sdnc-request-header>\n" + "\t\t\t\t\t\t<l2-homing-information>\n"
                    + "\t\t\t\t\t\t\t<topology>MultiPoint</topology>\n"
                    + "\t\t\t\t\t\t\t<preferred-aic-clli>MTSNJA4LCP1</preferred-aic-clli>\n"
                    + "\t\t\t\t\t\t\t<evc-name>AS/VLXM/003717//SW</evc-name>\n"
                    + "\t\t\t\t\t\t</l2-homing-information>\n" + "\t\t\t\t\t\t<service-information>\n"
                    + "\t\t\t\t\t\t\t<service-instance-id>FK/VLXM/003717//SW_INTERNET</service-instance-id>\n"
                    + "\t\t\t\t\t\t\t<subscriber-name>ST E2E Test42855_1300004281555</subscriber-name>\n"
                    + "\t\t\t\t\t\t\t<service-type>SDN-ETHERNET-INTERNET</service-type>\n"
                    + "\t\t\t\t\t\t</service-information>\n" + "\t\t\t\t\t\t<internet-service-change-details>\n"
                    + "\t\t\t\t\t\t\t<internet-evc-speed-value>10</internet-evc-speed-value>\n"
                    + "\t\t\t\t\t\t\t<internet-evc-speed-units>Kbps</internet-evc-speed-units>\n"
                    + "\t\t\t\t\t\t\t<t-provided-v4-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t   <request-index>1</request-index>\n"
                    + "\t\t\t\t\t\t\t   <v4-next-hop-address>192.168.1.15</v4-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t   <v4-lan-public-prefix>192.168.1.15</v4-lan-public-prefix>\n"
                    + "\t\t\t\t\t\t\t   <v4-lan-public-prefix-length>28</v4-lan-public-prefix-length>\n"
                    + "\t\t\t\t\t\t\t</t-provided-v4-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t<t-provided-v4-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t   <request-index>2</request-index>\n"
                    + "\t\t\t\t\t\t\t   <v4-next-hop-address>192.168.1.16</v4-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t   <v4-lan-public-prefix>192.168.1.16</v4-lan-public-prefix>\n"
                    + "\t\t\t\t\t\t\t   <v4-lan-public-prefix-length>28</v4-lan-public-prefix-length>\n"
                    + "\t\t\t\t\t\t\t</t-provided-v4-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t<t-provided-v6-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t   <request-index>1</request-index>\n"
                    + "\t\t\t\t\t\t\t   <v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t   <v6-lan-public-prefix>2001:1890:12e3:2da::</v6-lan-public-prefix>\n"
                    + "\t\t\t\t\t\t\t   <v6-lan-public-prefix-length>28</v6-lan-public-prefix-length>\n"
                    + "\t\t\t\t\t\t\t</t-provided-v6-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t<t-provided-v6-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t\t   <request-index>1</request-index>\n"
                    + "\t\t\t\t\t\t\t   <v6-next-hop-address>2001:1890:12e3:2da::</v6-next-hop-address>\n"
                    + "\t\t\t\t\t\t\t   <v6-lan-public-prefix>2001:1890:12e3:2da::</v6-lan-public-prefix>\n"
                    + "\t\t\t\t\t\t\t   <v6-lan-public-prefix-length>28</v6-lan-public-prefix-length>\n"
                    + "\t\t\t\t\t\t\t</t-provided-v6-lan-public-prefixes>\n"
                    + "\t\t\t\t\t\t</internet-service-change-details>\n" + "\t\t\t\t\t</service-data>\n"
                    + "\t\t\t\t</layer3-service-list>\n" + "</tag0:RequestData>\n");

    String sdncAdapterResponseEmpty =
            ("<sdncadapterworkflow:SDNCAdapterWorkflowResponse xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\">\n"
                    + "   <sdncadapterworkflow:response-data/>\n"
                    + "</sdncadapterworkflow:SDNCAdapterWorkflowResponse>");

    String sdncAdapterResponseError =
            ("<sdncadapterworkflow:SDNCAdapterWorkflowResponse xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                    + "                                                 xmlns:tag0=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                    + "   <sdncadapterworkflow:response-data>\n" + "      <tag0:CallbackHeader>\n"
                    + "         <tag0:RequestId>39542e39-ccc3-4d1a-8b79-04ce88526613</tag0:RequestId>\n"
                    + "         <tag0:ResponseCode>404</tag0:ResponseCode>\n"
                    + "         <tag0:ResponseMessage>Error processing request to SDNC. Not Found.\n"
                    + "\t\t\thttps://localhost:8443/restconf/config/L3SDN-API:services/layer3-service-list/MVM%2FVLXP%2F000855%2F%2FShakeout.\n"
                    + "\t\t\tSDNC Returned-[error-type:application, error-tag:data-missing,\n"
                    + "\t\t\terror-message:Request could not be completed because the relevant\n"
                    + "\t\t\tdata model content does not exist.]</tag0:ResponseMessage>\n"
                    + "      </tag0:CallbackHeader>\n" + "   </sdncadapterworkflow:response-data>\n"
                    + "</sdncadapterworkflow:SDNCAdapterWorkflowResponse>");

    @Test
    public void testPreProcessRequest() {

        String sdncAdapterWorkflowRequest =
                FileUtil.readResourceFile("__files/SDN-ETHERNET-INTERNET/SDNCAdapterV1/sdncadapterworkflowrequest.xml");
        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        when(mockExecution.getVariable("so.auth.username")).thenReturn("test");
        when(mockExecution.getVariable("so.auth.password")).thenReturn("test");
        when(mockExecution.getVariable("mso.msoKey")).thenReturn("07a7159d3bf51a0e53be7a8f89699be7");
        when(mockExecution.getVariable("mso-request-id")).thenReturn("testReqId");
        when(mockExecution.getVariable("sdncAdapterWorkflowRequest")).thenReturn(sdncAdapterWorkflowRequest);
        when(mockExecution.getVariable("mso.workflow.sdncadapter.callback"))
                .thenReturn("http://someurl.someting.com:28080/mso/sdncAdapterCallbackServiceImpl");
        when(mockExecution.getVariable("mso.use.qualified.host")).thenReturn("true");

        when(mockExecution.getProcessInstanceId()).thenReturn("745b1b50-e39e-4685-9cc8-c71f0bde8bf0");
        when(mockExecution.getVariable("isDebugLogEnabled")).thenReturn("true");

        SDNCAdapter sdncAdapter = new SDNCAdapter();
        sdncAdapter.preProcessRequest(mockExecution);

        // MockitoDebuggerImpl debugger = new MockitoDebuggerImpl()
        // debugger.printInvocations(mockExecution)

        verify(mockExecution).setVariable("prefix", "SDNCA_");
        verify(mockExecution).setVariable("sdncAdapterResponse", "");
        verify(mockExecution).setVariable("asynchronousResponseTimeout", false);
        verify(mockExecution).setVariable("continueListening", false);
        verify(mockExecution).setVariable("serviceConfigActivate", false);
        verify(mockExecution).setVariable("SDNCA_SuccessIndicator", false);
        verify(mockExecution).setVariable("SDNCA_InterimNotify", false);
        verify(mockExecution).setVariable("BasicAuthHeaderValue", "Basic dGVzdDp0ZXN0");
        verify(mockExecution).setVariable("source", "");
        verify(mockExecution).setVariable("SDNCA_requestId", "745b1b50-e39e-4685-9cc8-c71f0bde8bf0");
        verify(mockExecution).setVariable("sdncAdapterRequest", sdncAdapterRequest);
    }

    @Test
    public void testProcessResponse() {
        String sdncAdapterCallbackResponse = FileUtil
                .readResourceFile("__files/SDN-ETHERNET-INTERNET/SDNCAdapterV1mock/sdncadaptercallbackrequest.xml");
        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        when(mockExecution.getVariable("sdncAdapterCallbackRequest")).thenReturn(sdncAdapterCallbackResponse);
        SDNCAdapter sdncAdapter = new SDNCAdapter();
        sdncAdapter.postProcessResponse(mockExecution);

        // MockitoDebuggerImpl debugger = new MockitoDebuggerImpl()
        // debugger.printInvocations(mockExecution)

        verify(mockExecution, times(2)).getVariable("sdncAdapterCallbackRequest");
        // verify(mockExecution).setVariable("enhancedCallbackRequestData",enhancedCallbackRequestData)
        verify(mockExecution).setVariable("sdncAdapterResponse", workflowResponse);
        verify(mockExecution).setVariable("continueListening", false);

    }

    @Test
    public void testProcessResponse_ErrorCase_404() {
        String sdncAdapterCallbackErrorResponse =
                FileUtil.readResourceFile("sdncadaptercallbackrequest_404CallBack.xml");
        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        when(mockExecution.getVariable("sdncAdapterCallbackRequest")).thenReturn(sdncAdapterCallbackErrorResponse);
        SDNCAdapter sdncAdapter = new SDNCAdapter();
        sdncAdapter.postProcessResponse(mockExecution);

        verify(mockExecution, times(2)).getVariable("sdncAdapterCallbackRequest");
        verify(mockExecution).setVariable("sdncAdapterResponse", sdncAdapterResponseError);
        verify(mockExecution).setVariable("enhancedCallbackRequestData", "");
        verify(mockExecution).setVariable("continueListening", false);

    }

    @Test
    public void testProcessResponse_ErrorCase_InvalidCallback() {
        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        when(mockExecution.getVariable("sdncAdapterCallbackRequest")).thenReturn("<h1>Service Unavailable</h1>");
        SDNCAdapter sdncAdapter = new SDNCAdapter();
        sdncAdapter.postProcessResponse(mockExecution);

        verify(mockExecution, times(2)).getVariable("sdncAdapterCallbackRequest");
        verify(mockExecution).setVariable("sdncAdapterResponse", sdncAdapterResponseEmpty);
        verify(mockExecution).setVariable("enhancedCallbackRequestData", "");
        verify(mockExecution).setVariable("continueListening", false);

    }

    @Test
    public void postProcessResponse() {

        String SDNCAdapterCallbackRequest = ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                + "<SDNCAdapterCallbackRequest\n" + "\txmlns=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                + "\t<CallbackHeader>\n" + "\t\t<RequestId>3bb02798-b344-4d28-9bca-1f029954d1c9</RequestId>\n"
                + "\t\t<ResponseCode>404</ResponseCode>\n"
                + "\t\t<ResponseMessage>Error processing request to SDNC. Not Found.\n"
                + "\t\t\thttps://localhost:8443/restconf/config/L3SDN-API:services/layer3-service-list/85%2FCSIP%2F141203%2FPT_CSI9999998693.\n"
                + "\t\t\tSDNC Returned-[error-type:application, error-tag:data-missing,\n"
                + "\t\t\terror-message:Request could not be completed because the relevant\n"
                + "\t\t\tdata model content does not exist ]</ResponseMessage>\n" + "\t</CallbackHeader>\n"
                + "</SDNCAdapterCallbackRequest>");

        String sdncAdapterResponse =
                ("<sdncadapterworkflow:SDNCAdapterWorkflowResponse xmlns:sdncadapterworkflow=\"http://org.onap/so/workflow/schema/v1\"\n"
                        + "                                                 xmlns:tag0=\"http://org.onap/workflow/sdnc/adapter/schema/v1\">\n"
                        + "   <sdncadapterworkflow:response-data>\n" + "      <tag0:CallbackHeader>\n"
                        + "         <tag0:RequestId>3bb02798-b344-4d28-9bca-1f029954d1c9</tag0:RequestId>\n"
                        + "         <tag0:ResponseCode>404</tag0:ResponseCode>\n"
                        + "         <tag0:ResponseMessage>Error processing request to SDNC. Not Found.\n"
                        + "\t\t\thttps://localhost:8443/restconf/config/L3SDN-API:services/layer3-service-list/85%2FCSIP%2F141203%2FPT_CSI9999998693.\n"
                        + "\t\t\tSDNC Returned-[error-type:application, error-tag:data-missing,\n"
                        + "\t\t\terror-message:Request could not be completed because the relevant\n"
                        + "\t\t\tdata model content does not exist ]</tag0:ResponseMessage>\n"
                        + "      </tag0:CallbackHeader>\n" + "   </sdncadapterworkflow:response-data>\n"
                        + "</sdncadapterworkflow:SDNCAdapterWorkflowResponse>");

        ExecutionEntity mockExecution = mock(ExecutionEntity.class);
        when(mockExecution.getVariable("sdncAdapterCallbackRequest")).thenReturn(SDNCAdapterCallbackRequest);
        SDNCAdapter sdncAdapter = new SDNCAdapter();
        sdncAdapter.postProcessResponse(mockExecution);

        verify(mockExecution, times(2)).getVariable("sdncAdapterCallbackRequest");
        verify(mockExecution).setVariable("sdncAdapterResponse", sdncAdapterResponse);
        verify(mockExecution).setVariable("enhancedCallbackRequestData", "");
        verify(mockExecution).setVariable("continueListening", false);

    }

}
