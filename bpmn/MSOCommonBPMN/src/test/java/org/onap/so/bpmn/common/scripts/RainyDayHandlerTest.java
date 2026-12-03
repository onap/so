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

import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.junit.MockitoJUnitRunner;
import org.onap.so.client.policy.PolicyClientImpl;
import org.onap.so.client.policy.entities.DictionaryData;
import org.onap.so.client.policy.entities.PolicyDecision;
import org.onap.so.client.policy.entities.Treatments;

@RunWith(MockitoJUnitRunner.class)
public class RainyDayHandlerTest {
    @Mock
    private DelegateExecution execution;

    private final RainyDayHandler handler = new RainyDayHandler();

    @Test
    public void preprocessStoresThePrefixAndConfiguredDefault() {
        when(execution.getVariable("policy.default.disposition")).thenReturn("Rollback");

        handler.preProcessRequest(execution);

        verify(execution).setVariable("prefix", "RDH_");
        verify(execution).setVariable("defaultPolicyDisposition", "Rollback");
    }

    @Test
    public void configuredDispositionBypassesPolicyAndProvidesDefaultTreatments() {
        when(execution.getVariable("defaultPolicyDisposition")).thenReturn("Skip");

        try (MockedConstruction<PolicyClientImpl> policy = mockConstruction(PolicyClientImpl.class)) {
            handler.queryPolicy(execution);
            assertTrue(policy.constructed().isEmpty());
        }

        verify(execution).setVariable("handlingCode", "Skip");
        verify(execution).setVariable("validResponses", "rollback, skip, manual, abort");
    }

    @Test
    public void nullDefaultAbortsWhenPolicyIsUnavailable() {
        assertPolicyFailure();
    }

    @Test
    public void emptyDefaultAbortsWhenPolicyIsUnavailable() {
        when(execution.getVariable("defaultPolicyDisposition")).thenReturn("");
        assertPolicyFailure();
    }

    @Test
    public void policyDecisionProvidesDispositionAndLowercaseTreatments() {
        setPolicyInputs();
        PolicyDecision decision = new PolicyDecision();
        decision.setDetails("Manual");
        DictionaryData dictionary = new DictionaryData().withTreatments(new Treatments().withString("Retry, Abort"));

        try (MockedConstruction<PolicyClientImpl> policy =
                mockConstruction(PolicyClientImpl.class, (client, context) -> {
                    when(client.getDecision("vFW", "vFW-type", "CreateVfModule", "buildObject", "7000"))
                            .thenReturn(decision);
                    when(client.getAllowedTreatments("CreateVfModule", "buildObject")).thenReturn(dictionary);
                })) {
            handler.queryPolicy(execution);
        }

        verify(execution).setVariable("handlingCode", "Manual");
        verify(execution).setVariable("validResponses", "retry, abort");
    }

    @Test
    public void decisionStillAppliesWhenDictionaryLookupFails() {
        setPolicyInputs();
        PolicyDecision decision = new PolicyDecision();
        decision.setDetails("Rollback");

        try (MockedConstruction<PolicyClientImpl> policy =
                mockConstruction(PolicyClientImpl.class, (client, context) -> {
                    when(client.getDecision("vFW", "vFW-type", "CreateVfModule", "buildObject", "7000"))
                            .thenReturn(decision);
                    when(client.getAllowedTreatments("CreateVfModule", "buildObject"))
                            .thenThrow(new IllegalStateException("Policy dictionary unavailable"));
                })) {
            handler.queryPolicy(execution);
        }

        verify(execution).setVariable("handlingCode", "Rollback");
        verify(execution, never()).setVariable(eq("validResponses"), any());
    }

    private void assertPolicyFailure() {
        setPolicyInputs();

        try (MockedConstruction<PolicyClientImpl> policy = mockConstruction(PolicyClientImpl.class,
                (client, context) -> when(
                        client.getDecision("vFW", "vFW-type", "CreateVfModule", "buildObject", "7000"))
                                .thenThrow(new IllegalStateException("Policy unavailable")))) {
            handler.queryPolicy(execution);
        }

        verify(execution).setVariable("handlingCode", "Abort");
    }

    private void setPolicyInputs() {
        when(execution.getVariable("serviceType")).thenReturn("vFW");
        when(execution.getVariable("vnfType")).thenReturn("vFW-type");
        when(execution.getVariable("currentActivity")).thenReturn("CreateVfModule");
        when(execution.getVariable("workStep")).thenReturn("buildObject");
        when(execution.getVariable("errorCode")).thenReturn("7000");
    }
}
