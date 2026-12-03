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

package org.onap.so.bpmn.common.scripts;

import java.io.IOException;
import org.camunda.bpm.engine.delegate.BpmnError;
import org.camunda.bpm.engine.impl.persistence.entity.ExecutionEntity;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.*;

@RunWith(MockitoJUnitRunner.Silent.class)
public class OofUtilsTest extends MsoGroovyTest {

    OofUtils oofUtils;

    @Before
    public void init() throws IOException {
        super.init("OofUtils");
        MockitoAnnotations.initMocks(this);
        oofUtils = new OofUtils(new OofHoming());
    }

    @Test
    public void testCreateCandidateJson_nullInputs() throws Exception {
        String result = oofUtils.createCandidateJson(null, null, null);
        assertEquals("", result);
    }

    @Test
    public void testValidateCallbackResponse_validSolution() throws Exception {
        ExecutionEntity mockExecution = setupMock("OofUtils");
        String response = ("{\n" + "            \"solutions\": {\n"
                + "                \"placementSolutions\": [[{\"resourceModuleName\":\"vGMuxInfra\"}]],\n"
                + "                \"licenseSolutions\": []\n" + "            }\n" + "        }");

        oofUtils.validateCallbackResponse(mockExecution, response);
        // Should return without exception
    }

    @Test(expected = BpmnError.class)
    public void testValidateCallbackResponse_emptyResponse() throws Exception {
        ExecutionEntity mockExecution = setupMock("OofUtils");

        oofUtils.validateCallbackResponse(mockExecution, "");
    }

    @Test(expected = BpmnError.class)
    public void testValidateCallbackResponse_nullResponse() throws Exception {
        ExecutionEntity mockExecution = setupMock("OofUtils");

        oofUtils.validateCallbackResponse(mockExecution, null);
    }

    @Test(expected = BpmnError.class)
    public void testValidateCallbackResponse_policyException() throws Exception {
        ExecutionEntity mockExecution = setupMock("OofUtils");
        String response = ("{\n" + "            \"requestError\": {\n" + "                \"policyException\": {\n"
                + "                    \"text\": \"Placement not feasible\"\n" + "                }\n"
                + "            }\n" + "        }");

        oofUtils.validateCallbackResponse(mockExecution, response);
    }

    @Test(expected = BpmnError.class)
    public void testValidateCallbackResponse_serviceException() throws Exception {
        ExecutionEntity mockExecution = setupMock("OofUtils");
        String response = ("{\n" + "            \"requestError\": {\n" + "                \"serviceException\": {\n"
                + "                    \"text\": \"Internal OOF error\"\n" + "                }\n" + "            }\n"
                + "        }");

        oofUtils.validateCallbackResponse(mockExecution, response);
    }

    @Test(expected = BpmnError.class)
    public void testValidateCallbackResponse_unknownAsyncResponse() throws Exception {
        ExecutionEntity mockExecution = setupMock("OofUtils");
        String response = "{\"unexpectedField\": \"value\"}";

        oofUtils.validateCallbackResponse(mockExecution, response);
    }
}
