/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom AG. All rights reserved.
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

package org.onap.so.bpmn.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.camunda.bpm.engine.HistoryService;
import org.camunda.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.camunda.bpm.engine.impl.jobexecutor.JobExecutor;
import org.junit.Test;
import org.onap.so.BaseIntegrationTest;
import org.onap.so.bpmn.common.workflow.service.WorkflowProcessor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@DirtiesContext
public class CamundaRestApiTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private WorkflowProcessor workflowProcessor;

    @Autowired
    private HistoryService historyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    public void fetchAndLockExternalTasksSucceeds() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"workerId\":\"test\",\"maxTasks\":1,"
                + "\"topics\":[{\"topicName\":\"none\",\"lockDuration\":1000}]}";

        ResponseEntity<String> response = restTemplate.withBasicAuth("test", "test").postForEntity(
                "/sobpmnengine/external-task/fetchAndLock", new HttpEntity<>(body, headers), String.class);

        assertThat(response.getStatusCode().is2xxSuccessful()).as(response.toString()).isTrue();
        assertThat(response.getBody()).isEqualTo("[]");
    }

    @Test
    public void cllDispatchCanBeReplayedAfterRollbackAndStartsOnlyOneWorkflow() throws Exception {
        String requestId = UUID.randomUUID().toString();
        JobExecutor executor =
                ((ProcessEngineConfigurationImpl) processEngine.getProcessEngineConfiguration()).getJobExecutor();
        boolean restartExecutor = executor.isActive();
        if (restartExecutor) {
            executor.shutdown();
        }
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
                workflowProcessor.startCllDeletion(cllDeletion(requestId), "cll-test");
                assertThat(workflowProcessor.startCllDeletion(cllDeletion(UUID.randomUUID().toString()), "cll-test"))
                        .isEmpty();
                transaction.setRollbackOnly();
            });
            assertThat(
                    historyService.createHistoricProcessInstanceQuery().processInstanceBusinessKey(requestId).count())
                            .isZero();
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM cll_deletion_dispatch WHERE request_id = ?",
                    Integer.class, requestId)).isZero();

            Future<ResponseEntity<JsonNode>> first = workers.submit(() -> postCllDeletion(requestId));
            Future<ResponseEntity<JsonNode>> replay = workers.submit(() -> postCllDeletion(requestId));
            ResponseEntity<JsonNode> accepted = first.get(20, TimeUnit.SECONDS);
            ResponseEntity<JsonNode> acceptedReplay = replay.get(20, TimeUnit.SECONDS);
            assertThat(accepted.getStatusCode().value()).isEqualTo(202);
            assertThat(acceptedReplay.getStatusCode().value()).isEqualTo(202);
            assertThat(accepted.getBody().path("response").asText()).contains(requestId);
            assertThat(accepted.getBody().path("processInstanceID").asText()).isNotBlank();
            assertThat(acceptedReplay.getBody().path("processInstanceID"))
                    .isEqualTo(accepted.getBody().path("processInstanceID"));
            assertThat(
                    historyService.createHistoricProcessInstanceQuery().processInstanceBusinessKey(requestId).count())
                            .isEqualTo(1);
        } finally {
            workers.shutdownNow();
            try {
                runtimeService.createProcessInstanceQuery().processInstanceBusinessKey(requestId).list()
                        .forEach(process -> runtimeService.deleteProcessInstance(process.getId(), "Test cleanup"));
            } finally {
                if (restartExecutor) {
                    executor.start();
                }
            }
        }
    }

    private ResponseEntity<JsonNode> postCllDeletion(String requestId) {
        Map<String, Object> variables = cllDeletion(requestId);
        Map<String, Object> body = Map.of("variables", Map.of("mso-request-id", Map.of("value", requestId),
                "bpmnRequest", Map.of("value", variables.get("bpmnRequest"))));
        return restTemplate.withBasicAuth("test", "test")
                .postForEntity("/mso/async/services/DeleteServiceIntentInstance", body, JsonNode.class);
    }

    private Map<String, Object> cllDeletion(String requestId) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("mso-request-id", requestId);
        variables.put("bpmnRequest",
                "{\"serviceType\":\"CLL\",\"serviceInstanceID\":\"cll-test\",\"globalSubscriberId\":\"test\","
                        + "\"subscriptionServiceType\":\"5G\",\"additionalProperties\":{\"enableSdnc\":false}}");
        return variables;
    }
}
