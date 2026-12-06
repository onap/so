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

package org.onap.so.adapters.openstack;

import static org.hamcrest.CoreMatchers.startsWith;
import static org.junit.Assert.assertThat;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.ext.RuntimeDelegate;
import org.junit.Test;

public class JaxRsImplementationTest {

    @Test
    public void jerseyIsTheJaxRsClient() {
        assertThat(ClientBuilder.newBuilder().getClass().getName(), startsWith("org.glassfish.jersey"));
    }

    @Test
    public void jerseyIsTheRuntimeDelegate() {
        assertThat(RuntimeDelegate.getInstance().getClass().getName(), startsWith("org.glassfish.jersey"));
    }
}
