/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 - 2018 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.util.regex.Pattern;
import org.junit.After;
import org.junit.runner.RunWith;
import org.onap.so.bpmn.common.BPMNUtil;
import org.onap.so.bpmn.common.WorkflowTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.wiremock.AutoConfigureWireMock;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit4.SpringRunner;
import com.github.tomakehurst.wiremock.WireMockServer;

@RunWith(SpringRunner.class)
@SpringBootTest(classes = TestApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@ContextConfiguration
@AutoConfigureWireMock(port = 0, files = "file:target/test-classes")
public abstract class BaseIntegrationTest extends WorkflowTest {
    @Autowired
    BPMNUtil bpmnUtil;

    @Value("${wiremock.server.port}")
    protected String wiremockPort;

    @Autowired
    protected WireMockServer wireMockServer;

    // application.yaml gives Liquibase its own URL, so the database port must be known before the context starts.
    @DynamicPropertySource
    static void configureDatabasePort(DynamicPropertyRegistry registry) {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        registry.add("mariaDB4j.port", () -> port);
        registry.add("spring.liquibase.url", () -> "jdbc:mariadb://localhost:" + port + "/camundabpmn");
    }

    protected void stubAaiVolumeGroup(String region, String volumeGroupId, String responseFile, int status) {
        wireMockServer.stubFor(
                get(urlPathMatching("/aai/v[0-9]+/cloud-infrastructure/cloud-regions/cloud-region/" + "CloudOwner/"
                        + Pattern.quote(region) + "/volume-groups/volume-group/" + Pattern.quote(volumeGroupId)))
                                .willReturn(aResponse().withStatus(status)
                                        .withHeader("Content-Type", "application/json").withBodyFile(responseFile)));
    }

    @After
    public void baseAfterTest() {
        wireMockServer.resetAll();
    }
}

