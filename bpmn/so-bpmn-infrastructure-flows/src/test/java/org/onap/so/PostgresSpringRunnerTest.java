/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom AG Intellectual Property. All rights reserved.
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
package org.onap.so;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.JUnitCore;
import org.junit.runner.Result;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestContextManager;

public class PostgresSpringRunnerTest {
    private static final AtomicInteger contextsCreated = new AtomicInteger();
    private static final AtomicInteger contextsClosed = new AtomicInteger();

    @Test
    public void sharesOneContextAcrossClassesAndEvictsItAfterTheRun() {
        int created = contextsCreated.get();
        int closed = contextsClosed.get();
        Result result = JUnitCore.runClasses(First.class, Second.class);
        assertTrue(result.getFailures().toString(), result.wasSuccessful());
        assertEquals(2, result.getRunCount());
        assertEquals(created + 1, contextsCreated.get());
        assertEquals(closed + 1, contextsClosed.get());
        assertFalse(new TestContextManager(First.class).getTestContext().hasApplicationContext());
    }

    @Configuration(proxyBeanMethods = false)
    static class Fixture implements DisposableBean {
        Fixture() {
            contextsCreated.incrementAndGet();
        }

        @Override
        public void destroy() {
            contextsClosed.incrementAndGet();
        }
    }

    @RunWith(PostgresSpringRunner.class)
    @ContextConfiguration(classes = Fixture.class)
    public static class First {
        @Autowired
        private ConfigurableApplicationContext context;

        @Test
        public void contextIsActive() {
            assertTrue(context.isActive());
        }
    }

    public static class Second extends First {
    }
}
