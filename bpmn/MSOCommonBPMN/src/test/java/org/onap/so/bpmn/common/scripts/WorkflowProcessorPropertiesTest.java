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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.junit.Test;

public class WorkflowProcessorPropertiesTest {

    @Test
    public void manualHandlingSupportsACustomPrefix() {
        ManualHandling processor = new ManualHandling();
        assertPrefixProperty(processor::getPrefix, processor::setPrefix, "MH_");
    }

    @Test
    public void rainyDayHandlerSupportsACustomPrefix() {
        RainyDayHandler processor = new RainyDayHandler();
        assertPrefixProperty(processor::getPrefix, processor::setPrefix, "RDH_");
    }

    @Test
    public void completeMsoProcessSupportsACustomPrefix() {
        CompleteMsoProcess processor = new CompleteMsoProcess();
        assertPrefixProperty(processor::getPrefix, processor::setPrefix, "CMSO_");
    }

    @Test
    public void falloutHandlerSupportsAReplaceableExceptionUtility() {
        FalloutHandler handler = new FalloutHandler();
        assertNotNull(handler.getExceptionUtil());

        ExceptionUtil replacement = new ExceptionUtil();
        handler.setExceptionUtil(replacement);

        assertSame(replacement, handler.getExceptionUtil());
    }

    private static void assertPrefixProperty(Supplier<String> getter, Consumer<String> setter, String defaultPrefix) {
        assertEquals(defaultPrefix, getter.get());

        setter.accept("CUSTOM_");

        assertEquals("CUSTOM_", getter.get());
    }
}
