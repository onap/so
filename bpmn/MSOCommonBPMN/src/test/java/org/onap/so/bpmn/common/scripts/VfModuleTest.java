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

import groovy.util.Node;
import groovy.util.XmlParser;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(MockitoJUnitRunner.class)
public class VfModuleTest {

    private static final String VF_MODULE_XML =
            "\n" + "        <vf-module>\n" + "            <vf-module-id>abc123</vf-module-id>\n"
                    + "            <vf-module-name>testModule</vf-module-name>\n"
                    + "            <is-base-vf-module>true</is-base-vf-module>\n" + "        </vf-module>\n" + "    ";

    private static final String VF_MODULE_NOT_BASE_XML =
            "\n" + "        <vf-module>\n" + "            <vf-module-id>def456</vf-module-id>\n"
                    + "            <vf-module-name>nonBaseModule</vf-module-name>\n"
                    + "            <is-base-vf-module>false</is-base-vf-module>\n" + "        </vf-module>\n" + "    ";

    private Node parseXml(String xml) throws Exception {
        return new XmlParser().parseText(xml);
    }

    @Test
    public void testConstructor_baseModule() throws Exception {
        Node node = parseXml(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertNotNull(vfModule);
        assertTrue(vfModule.isBaseVfModule());
        assertTrue(vfModule.isOnlyVfModule());
    }

    @Test
    public void testConstructor_nonBaseModule() throws Exception {
        Node node = parseXml(VF_MODULE_NOT_BASE_XML);
        VfModule vfModule = new VfModule(node, false);
        assertNotNull(vfModule);
        assertFalse(vfModule.isBaseVfModule());
        assertFalse(vfModule.isOnlyVfModule());
    }

    @Test
    public void testGetNode() throws Exception {
        Node node = parseXml(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertEquals(node, vfModule.getNode());
    }

    @Test
    public void testGetElementText_existingChild() throws Exception {
        Node node = parseXml(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertEquals("abc123", vfModule.getElementText("vf-module-id"));
    }

    @Test
    public void testGetElementText_existingChildName() throws Exception {
        Node node = parseXml(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertEquals("testModule", vfModule.getElementText("vf-module-name"));
    }

    @Test
    public void testGetElementText_nonExistingChild() throws Exception {
        Node node = parseXml(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertEquals("", vfModule.getElementText("non-existing-element"));
    }

    @Test
    public void testIsOnlyVfModule_true() throws Exception {
        Node node = parseXml(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertTrue(vfModule.isOnlyVfModule());
    }

    @Test
    public void testIsOnlyVfModule_false() throws Exception {
        Node node = parseXml(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, false);
        assertFalse(vfModule.isOnlyVfModule());
    }
}
