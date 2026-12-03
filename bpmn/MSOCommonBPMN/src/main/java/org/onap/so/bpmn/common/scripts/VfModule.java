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

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.io.StringWriter;
import java.util.Objects;
import javax.xml.XMLConstants;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Element;

public class VfModule implements Serializable {
    // The XML-fragment representation is incompatible with the earlier Groovy Node object graph.
    private static final long serialVersionUID = 1L;

    private transient Element node;
    private final boolean onlyVfModule;
    private final boolean baseVfModule;

    public VfModule(Element node, boolean onlyVfModule) {
        this.node = Objects.requireNonNull(node, "node");
        this.onlyVfModule = onlyVfModule;
        this.baseVfModule = "true".equals(getElementText("is-base-vf-module"));
    }

    public Element getNode() {
        return node;
    }

    public String getElementText(String childNodeName) {
        Element child = new MsoUtils().getChildNode(node, childNodeName);
        return child == null ? "" : MsoUtils.text(child);
    }

    public boolean isOnlyVfModule() {
        return onlyVfModule;
    }

    public boolean isBaseVfModule() {
        return baseVfModule;
    }

    private void writeObject(ObjectOutputStream stream) throws IOException {
        stream.defaultWriteObject();
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            Transformer transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            StringWriter xml = new StringWriter();
            transformer.transform(new DOMSource(node), new StreamResult(xml));
            stream.writeObject(xml.toString());
        } catch (TransformerException e) {
            throw new IOException("Unable to serialize VF module metadata", e);
        }
    }

    private void readObject(ObjectInputStream stream) throws IOException, ClassNotFoundException {
        stream.defaultReadObject();
        try {
            node = MsoUtils.parse(stream.readObject());
        } catch (IllegalArgumentException e) {
            throw new IOException("Unable to deserialize VF module metadata", e);
        }
    }
}
