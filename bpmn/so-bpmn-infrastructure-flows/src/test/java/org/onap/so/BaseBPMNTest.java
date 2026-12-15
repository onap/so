/*
 * ============LICENSE_START======================================================= Copyright (C) 2019 Nordix
 * Foundation. ================================================================================ Licensed under the
 * Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with the License. You may
 * obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0 Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language governing permissions and limitations under the
 * License.
 *
 * SPDX-License-Identifier: Apache-2.0 ============LICENSE_END=========================================================
 */
package org.onap.so;

import com.github.tomakehurst.wiremock.WireMockServer;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.camunda.bpm.engine.HistoryService;
import org.camunda.bpm.engine.ProcessEngine;
import org.camunda.bpm.engine.RepositoryService;
import org.camunda.bpm.engine.RuntimeService;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.impl.jobexecutor.JobExecutor;
import org.junit.After;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.contract.wiremock.AutoConfigureWireMock;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit4.SpringRunner;

@RunWith(SpringRunner.class)
@SpringBootTest(classes = TestApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@ContextConfiguration
@AutoConfigureWireMock(port = 0)
public abstract class BaseBPMNTest {
    private final String workflowPropertySource = getClass().getName() + "-" + UUID.randomUUID();

    @Autowired
    private ConfigurableEnvironment environment;

    @Autowired
    protected RuntimeService runtimeService;

    @Autowired
    protected RepositoryService repositoryService;

    @Autowired
    protected HistoryService historyService;

    protected Map<String, Object> variables = new HashMap<>();

    @Autowired
    private ProcessEngine processEngine;

    private JobExecutor pausedJobExecutor;

    @LocalServerPort
    protected int port;

    @Autowired
    protected WireMockServer wireMockServer;

    @Value("${wiremock.server.port}")
    protected int wireMockPort;

    protected void setWorkflowProperties(Map<String, Object> properties) {
        // A second Spring context would bind another MariaDB to the suite's configured port.
        environment.getPropertySources()
                .addFirst(new MapPropertySource(workflowPropertySource, new HashMap<>(properties)));
    }

    protected void pauseJobExecutor() {
        JobExecutor executor =
                ((ProcessEngineConfigurationImpl) processEngine.getProcessEngineConfiguration()).getJobExecutor();
        if (executor.isActive()) {
            executor.shutdown();
            pausedJobExecutor = executor;
        }
    }

    @After
    public void shutDown() {
        if (environment != null) {
            environment.getPropertySources().remove(workflowPropertySource);
        }
        wireMockServer.resetAll();
        if (pausedJobExecutor != null) {
            pausedJobExecutor.start();
        }
    }
}
