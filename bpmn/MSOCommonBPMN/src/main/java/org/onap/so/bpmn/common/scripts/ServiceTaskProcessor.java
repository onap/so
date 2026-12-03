package org.onap.so.bpmn.common.scripts;

import org.camunda.bpm.engine.delegate.DelegateExecution;

public interface ServiceTaskProcessor {
    void preProcessRequest(DelegateExecution execution);
}
