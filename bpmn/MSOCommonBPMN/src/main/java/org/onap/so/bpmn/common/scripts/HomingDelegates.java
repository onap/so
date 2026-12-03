/*
 * ============LICENSE_START======================================================= ONAP - SO
 * ================================================================================ Copyright (C) 2017 AT&T Intellectual
 * Property. All rights reserved. ================================================================================
 * Modifications Copyright (c) 2019 Samsung
 * ================================================================================ Licensed under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except in compliance with the License. You may obtain a copy
 * of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 * ============LICENSE_END=========================================================
 */

package org.onap.so.bpmn.common.scripts;

import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;

public final class HomingDelegates {
    private HomingDelegates() {}

    private static boolean usesOof(DelegateExecution execution) {
        Object service = execution.getVariable("homingService");
        return service instanceof CharSequence && "oof".contentEquals((CharSequence) service);
    }

    public static class CallAdapter implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            if (usesOof(execution)) {
                new OofHoming().callOof(execution);
            } else {
                new SniroHomingV1().callSniro(execution);
            }
        }
    }

    public static class ProcessSolution implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            if (usesOof(execution)) {
                new OofHoming().processHomingSolution(execution);
            } else {
                new SniroHomingV1().processHomingSolution(execution);
            }
        }
    }
}
