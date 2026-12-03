/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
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

import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;

/**
 * Camunda tasks for the shared exception handling used by the bundled workflows.
 */
public final class WorkflowExceptionDelegates {
    private WorkflowExceptionDelegates() {}

    public static final class ProcessJavaException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().processJavaException(execution);
        }
    }

    public static final class ProcessSubflowsBpmnException implements JavaDelegate {
        @Override
        public void execute(DelegateExecution execution) {
            new ExceptionUtil().processSubflowsBPMNException(execution);
        }
    }
}
