/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2020  Tech Mahindra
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

import java.io.IOException;
import static org.junit.Assert.*;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mockito;
import org.onap.so.bpmn.common.scripts.MsoGroovyTest;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.ArgumentMatchers.eq;

public class DoAllocateCoreNSSITest extends MsoGroovyTest {

    @Before
    public void init() throws IOException {
        super.init("DoAllocateCoreNSSI");
    }

    @Captor
    static ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

    @Test
    public void testPreProcessRequest() throws Exception {

        String sliceParams = ("{\n" + "    \"sliceProfile\": {\n" + "        \"snssaiList\": [\n"
                + "            \"001-100001\"\n" + "        ],\n"
                + "        \"sliceProfileId\": \"ab9af40f13f721b5f13539d87484098\",\n" + "        \"plmnIdList\": [\n"
                + "            \"460-00\",\n" + "            \"460-01\"\n" + "        ],\n" + "        \"perfReq\": {\n"
                + "            \"perfReqEmbbList \": [{\n" + "                \"activityFactor\": 50\n"
                + "            }]\n" + "        },\n" + "        \"maxNumberofUEs\": 200,\n"
                + "        \"coverageAreaTAList\": [\n" + "            \"1\",\n" + "            \"2\",\n"
                + "            \"3\",\n" + "            \"4\"\n" + "        ],\n" + "        \"latency\": 2,\n"
                + "        \"resourceSharingLevel\": \"non-shared\"\n" + "    },\n" + "    \"endPoints\": [{\n"
                + "            \"nodeId\": \"\",\n" + "            \"additionalInfo\": {\n"
                + "                \"xxx\": \"xxx\"\n" + "            }\n" + "        },\n" + "        {\n"
                + "            \"nodeId\": \"\",\n" + "            \"additionalInfo\": {\n"
                + "                \"xxx\": \"xxx\"\n" + "            }\n" + "        }\n" + "    ],\n"
                + "    \"nsiInfo\": {\n" + "        \"nsiId\": \"NSI-M-001-HDBNJ-NSMF-01-A-ZX\",\n"
                + "        \"nsiName\": \"eMBB-001\"\n" + "    },\n" + "    \"scriptName\": \"AN1\"\n" + "}");
        String expected =
                "{\"plmnIdList\":[\"460-00\",\"460-01\"],\"sliceProfileId\":\"ab9af40f13f721b5f13539d87484098\",\"maxNumberofUEs\":200,\"latency\":2,\"snssaiList\":[\"001-100001\"],\"perfReq\":{\"perfReqEmbbList \":[{\"activityFactor\":50}]},\"coverageAreaTAList\":[\"1\",\"2\",\"3\",\"4\"],\"resourceSharingLevel\":\"non-shared\"}";
        when(mockExecution.getVariable("sliceParams")).thenReturn(sliceParams);
        DoAllocateCoreNSSI allocateNssi = new DoAllocateCoreNSSI();
        allocateNssi.preProcessRequest(mockExecution);
        Mockito.verify(mockExecution, times(1)).setVariable(eq("sliceProfile"), captor.capture());
        var sliceProfile = captor.getValue();
        assertEquals(expected, sliceProfile);
        Mockito.verify(mockExecution, times(3)).setVariable((String) captor.capture(), captor.capture());
    }
}
