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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import org.w3c.dom.Element;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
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

    @Test
    public void testConstructor_baseModule() {
        Element node = MsoUtils.parse(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertNotNull(vfModule);
        assertTrue(vfModule.isBaseVfModule());
        assertTrue(vfModule.isOnlyVfModule());
    }

    @Test
    public void testConstructor_nonBaseModule() {
        Element node = MsoUtils.parse(VF_MODULE_NOT_BASE_XML);
        VfModule vfModule = new VfModule(node, false);
        assertNotNull(vfModule);
        assertFalse(vfModule.isBaseVfModule());
        assertFalse(vfModule.isOnlyVfModule());
    }

    @Test
    public void testGetNode() {
        Element node = MsoUtils.parse(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertSame(node, vfModule.getNode());
    }

    @Test
    public void testGetElementText_existingChild() {
        Element node = MsoUtils.parse(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertEquals("abc123", vfModule.getElementText("vf-module-id"));
    }

    @Test
    public void testGetElementText_existingChildName() {
        Element node = MsoUtils.parse(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertEquals("testModule", vfModule.getElementText("vf-module-name"));
    }

    @Test
    public void testGetElementText_nonExistingChild() {
        Element node = MsoUtils.parse(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertEquals("", vfModule.getElementText("non-existing-element"));
    }

    @Test
    public void javaSerializationPreservesCurrentModuleXmlAndClassification() throws Exception {
        Element node = MsoUtils.parse(VF_MODULE_XML.replace("<vf-module>", "<vf-module xmlns:p='urn:aai'>"));
        VfModule vfModule = new VfModule(node, true);
        node.setAttribute("instance", "updated");
        Element metadata = node.getOwnerDocument().createElementNS("urn:aai", "p:metadata");
        metadata.setTextContent("a & b");
        node.appendChild(metadata);

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream stream = new ObjectOutputStream(bytes)) {
            stream.writeObject(vfModule);
        }

        try (ObjectInputStream stream = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            VfModule restored = (VfModule) stream.readObject();
            assertEquals("abc123", restored.getElementText("vf-module-id"));
            assertEquals("updated", restored.getNode().getAttribute("instance"));
            assertEquals("a & b", restored.getElementText("p:metadata"));
            assertEquals("", restored.getElementText("metadata"));
            assertTrue(restored.isBaseVfModule());
            assertTrue(restored.isOnlyVfModule());
        }
    }

    @Test
    public void testIsOnlyVfModule_true() {
        Element node = MsoUtils.parse(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, true);
        assertTrue(vfModule.isOnlyVfModule());
    }

    @Test
    public void testIsOnlyVfModule_false() {
        Element node = MsoUtils.parse(VF_MODULE_XML);
        VfModule vfModule = new VfModule(node, false);
        assertFalse(vfModule.isOnlyVfModule());
    }
}
