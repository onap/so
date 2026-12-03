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
import org.codehaus.groovy.runtime.InvokerHelper;
import org.junit.Test;

public class LegacyWorkflowProcessorPropertiesTest {

    @Test
    public void manualHandlingSupportsTheOriginalGroovyPrefixProperty() {
        assertPrefixProperty(new ManualHandling(), "MH_");
    }

    @Test
    public void rainyDayHandlerSupportsTheOriginalGroovyPrefixProperty() {
        assertPrefixProperty(new RainyDayHandler(), "RDH_");
    }

    @Test
    public void completeMsoProcessSupportsTheOriginalGroovyPrefixProperty() {
        assertPrefixProperty(new CompleteMsoProcess(), "CMSO_");
    }

    @Test
    public void falloutHandlerExposesItsReplaceableExceptionUtilityToGroovy() {
        FalloutHandler handler = new FalloutHandler();
        assertNotNull(InvokerHelper.getProperty(handler, "exceptionUtil"));

        ExceptionUtil replacement = new ExceptionUtil();
        InvokerHelper.setProperty(handler, "exceptionUtil", replacement);

        assertSame(replacement, InvokerHelper.invokeMethod(handler, "getExceptionUtil", new Object[0]));

        ExceptionUtil anotherReplacement = new ExceptionUtil();
        InvokerHelper.invokeMethod(handler, "setExceptionUtil", new Object[] {anotherReplacement});

        assertSame(anotherReplacement, InvokerHelper.getProperty(handler, "exceptionUtil"));
    }

    private static void assertPrefixProperty(Object processor, String defaultPrefix) {
        assertEquals(defaultPrefix, InvokerHelper.getProperty(processor, "Prefix"));

        InvokerHelper.setProperty(processor, "Prefix", "SCRIPT_");

        assertEquals("SCRIPT_", InvokerHelper.invokeMethod(processor, "getPrefix", new Object[0]));

        InvokerHelper.invokeMethod(processor, "setPrefix", new Object[] {"BEAN_"});

        assertEquals("BEAN_", InvokerHelper.getProperty(processor, "Prefix"));
    }
}
