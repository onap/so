/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
 * ================================================================================
 * Modifications Copyright (c) 2019 Samsung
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

import java.lang.reflect.Array;
import java.util.Collection;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.stream.Collectors;

/** Converts process data read from definitions that predate the Java workflow handlers. */
public final class WorkflowVariables {
    private WorkflowVariables() {}

    public static boolean isTruthy(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0;
        }
        if (value instanceof Character) {
            return ((Character) value).charValue() != 0;
        }
        if (value instanceof CharSequence) {
            return ((CharSequence) value).length() != 0;
        }
        if (value instanceof Collection<?>) {
            return !((Collection<?>) value).isEmpty();
        }
        if (value instanceof Map<?, ?>) {
            return !((Map<?, ?>) value).isEmpty();
        }
        if (value.getClass().isArray()) {
            return Array.getLength(value) != 0;
        }
        if (value instanceof Iterator<?>) {
            return ((Iterator<?>) value).hasNext();
        }
        if (value instanceof Enumeration<?>) {
            return ((Enumeration<?>) value).hasMoreElements();
        }
        if (value instanceof Matcher) {
            return ((Matcher) value).find();
        }
        return true;
    }

    public static Number asNumber(Object value) {
        if (value instanceof Number) {
            return (Number) value;
        }
        if (value instanceof Character) {
            return (int) (Character) value;
        }
        if (value instanceof CharSequence && ((CharSequence) value).length() == 1) {
            return (int) ((CharSequence) value).charAt(0);
        }
        throw new IllegalArgumentException("Expected numeric workflow value, found " + value);
    }

    /** Retains the collection text already used in legacy request fields. */
    public static String formatValue(Object value) {
        if (value instanceof Collection<?>) {
            return ((Collection<?>) value).stream().map(WorkflowVariables::formatValue)
                    .collect(Collectors.joining(", ", "[", "]"));
        }
        if (value instanceof Map<?, ?>) {
            Map<?, ?> entries = (Map<?, ?>) value;
            if (entries.isEmpty()) {
                return "[:]";
            }
            return entries.entrySet().stream()
                    .map(entry -> formatValue(entry.getKey()) + ":" + formatValue(entry.getValue()))
                    .collect(Collectors.joining(", ", "[", "]"));
        }
        return String.valueOf(value);
    }
}
