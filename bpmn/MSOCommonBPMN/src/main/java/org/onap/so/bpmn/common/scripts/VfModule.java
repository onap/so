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

import groovy.util.Node;
import java.io.Serializable;

public class VfModule implements Serializable {
    private static final long serialVersionUID = 889593079296007408L;

    private final Node node;
    private final Boolean onlyVfModule;
    private final Boolean baseVfModule;

    public VfModule(Node node, boolean onlyVfModule) {
        this.node = node;
        this.onlyVfModule = onlyVfModule;
        this.baseVfModule = "true".equals(getElementText("is-base-vf-module"));
    }

    public Node getNode() {
        return node;
    }

    public String getElementText(String childNodeName) {
        Node child = new MsoUtils().getChildNode(node, childNodeName);
        return child == null ? "" : child.text();
    }

    public boolean isOnlyVfModule() {
        return onlyVfModule;
    }

    public boolean isBaseVfModule() {
        return baseVfModule;
    }
}
