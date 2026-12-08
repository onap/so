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

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.MDC;

/**
 * Stands in for {@link CallbackHandlerService} in the /mso contract tests. It records each call by its correlation
 * value instead of correlating a message, so concurrently running test classes can share it, and it reports a
 * {@link CallbackError} for correlation values containing {@value #CALLBACK_ERROR}.
 */
class RecordingCallbackHandlerService extends CallbackHandlerService {

    static final String CALLBACK_ERROR = "callbackError";

    private static final Map<String, Call> CALLS = new ConcurrentHashMap<>();

    static final class Call {
        final String method;
        final Object message;
        final String messageEventName;
        final String messageVariable;
        final String correlationVariable;
        final String correlationValue;
        final String logMarker;
        final Map<String, Object> injectedVariables;
        final Map<String, String> mdc;

        Call(String method, Object message, String messageEventName, String messageVariable, String correlationVariable,
                String correlationValue, String logMarker, Map<String, Object> injectedVariables) {
            this.method = method;
            this.message = message;
            this.messageEventName = messageEventName;
            this.messageVariable = messageVariable;
            this.correlationVariable = correlationVariable;
            this.correlationValue = correlationValue;
            this.logMarker = logMarker;
            this.injectedVariables = injectedVariables == null ? null : new HashMap<>(injectedVariables);
            Map<String, String> context = MDC.getCopyOfContextMap();
            this.mdc = context == null ? Collections.emptyMap() : context;
        }
    }

    RecordingCallbackHandlerService() {
        super(null);
    }

    static Call take(String correlationValue) {
        return CALLS.remove(correlationValue);
    }

    @Override
    protected CallbackResult handleCallback(String method, Object message, String messageEventName,
            String messageVariable, String correlationVariable, String correlationValue, String logMarker) {
        return record(new Call(method, message, messageEventName, messageVariable, correlationVariable,
                correlationValue, logMarker, null));
    }

    @Override
    protected CallbackResult handleCallback(String method, Object message, String messageEventName,
            String messageVariable, String correlationVariable, String correlationValue, String logMarker,
            Map<String, Object> injectedVariables) {
        return record(new Call(method, message, messageEventName, messageVariable, correlationVariable,
                correlationValue, logMarker, injectedVariables));
    }

    private CallbackResult record(Call call) {
        CALLS.put(String.valueOf(call.correlationValue), call);
        if (call.correlationValue != null && call.correlationValue.contains(CALLBACK_ERROR)) {
            return new CallbackError("No process is waiting for " + call.messageEventName + " with "
                    + call.correlationVariable + " = '" + call.correlationValue + "'");
        }
        return new CallbackSuccess();
    }
}
