/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom AG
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

package org.onap.so.bpmn.common.workflow.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import java.util.Map;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * {@link WorkflowResource} waits 60 s instead of 5 s for a response after the process ended only when its
 * {@code UriInfo} field was injected, so a call through /mso/workflow must leave it injected.
 */
public class WorkflowResourceUriInfoTest extends MsoContractTestSupport {

    @Autowired
    private WorkflowResource workflowResource;

    @Test
    public void callThroughMsoInjectsTheUriInfo() throws Exception {
        String body = "{\"variables\":{\"mso-request-id\":{\"value\":\"contract-uri-info\",\"type\":\"String\"},"
                + "\"mso-service-request-timeout\":{\"value\":\"5\",\"type\":\"String\"}}}";

        assertEquals(500, send("POST", "/mso/workflow/services/contractNoSuchProcess",
                Map.of("Content-Type", "application/json"), body, true).statusCode());

        assertNotNull(ReflectionTestUtils.getField(workflowResource, "uriInfo"));
    }
}
