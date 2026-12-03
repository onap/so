/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom AG.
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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Vector;
import java.util.regex.Pattern;
import org.junit.Test;

public class WorkflowVariablesTest {

    @Test
    public void isTruthyTreatsEmptyAndZeroValuesAsFalse() {
        assertFalse(WorkflowVariables.isTruthy(null));
        assertFalse(WorkflowVariables.isTruthy(false));
        assertFalse(WorkflowVariables.isTruthy(0));
        assertFalse(WorkflowVariables.isTruthy(0.0d));
        assertFalse(WorkflowVariables.isTruthy('\0'));
        assertFalse(WorkflowVariables.isTruthy(""));
        assertFalse(WorkflowVariables.isTruthy(List.of()));
        assertFalse(WorkflowVariables.isTruthy(Map.of()));
        assertFalse(WorkflowVariables.isTruthy(new String[0]));
        assertFalse(WorkflowVariables.isTruthy(Collections.emptyIterator()));
        assertFalse(WorkflowVariables.isTruthy(new Vector<>().elements()));
        assertFalse(WorkflowVariables.isTruthy(Pattern.compile("x").matcher("y")));
    }

    @Test
    public void isTruthyTreatsAnyNonEmptyTextAsTrue() {
        assertTrue(WorkflowVariables.isTruthy(true));
        assertTrue(WorkflowVariables.isTruthy(-1));
        assertTrue(WorkflowVariables.isTruthy("false"));
        assertTrue(WorkflowVariables.isTruthy(" "));
        assertTrue(WorkflowVariables.isTruthy(List.of(0)));
        assertTrue(WorkflowVariables.isTruthy(Map.of("k", "v")));
        assertTrue(WorkflowVariables.isTruthy(new int[] {0}));
        assertTrue(WorkflowVariables.isTruthy(List.of(1).iterator()));
        assertTrue(WorkflowVariables.isTruthy(Pattern.compile("x").matcher("axb")));
        assertTrue(WorkflowVariables.isTruthy(new Object()));
    }

    @Test
    public void asNumberReturnsNumbersUnchanged() {
        Long value = 7L;
        assertSame(value, WorkflowVariables.asNumber(value));
    }

    @Test
    public void asNumberConvertsSingleCharactersToTheirCodePoint() {
        assertEquals(53, WorkflowVariables.asNumber("5"));
        assertEquals(97, WorkflowVariables.asNumber('a'));
    }

    @Test
    public void asNumberRejectsLongerTextAndNull() {
        assertThrows(IllegalArgumentException.class, () -> WorkflowVariables.asNumber("12"));
        assertThrows(IllegalArgumentException.class, () -> WorkflowVariables.asNumber(""));
        assertThrows(IllegalArgumentException.class, () -> WorkflowVariables.asNumber(null));
    }

    @Test
    public void formatValueRendersCollectionsAndMapsInListNotation() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("a", 1);
        map.put("b", List.of("x", "y"));

        assertEquals("[1, [2, 3]]", WorkflowVariables.formatValue(List.of(1, List.of(2, 3))));
        assertEquals("[]", WorkflowVariables.formatValue(List.of()));
        assertEquals("[a:1, b:[x, y]]", WorkflowVariables.formatValue(map));
        assertEquals("[:]", WorkflowVariables.formatValue(Map.of()));
        assertEquals("null", WorkflowVariables.formatValue(null));
        assertEquals("text", WorkflowVariables.formatValue("text"));
    }
}
