/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.db.catalog.data;

import org.hibernate.boot.model.FunctionContributions;
import org.hibernate.boot.model.FunctionContributor;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.type.StandardBasicTypes;

/** SQL expressions used by the catalog's version and error-policy lookups. */
public class CatalogQueryFunctions implements FunctionContributor {
    @Override
    public void contributeFunctions(FunctionContributions contributions) {
        var registry = contributions.getFunctionRegistry();
        var types = contributions.getTypeConfiguration().getBasicTypeRegistry();
        boolean postgres = contributions.getDialect() instanceof PostgreSQLDialect;
        registry.registerPattern("catalog_version_key",
                postgres ? "catalog_version_key(?1)" : "inet_aton(substring_index(concat(?1,'.0.0.0'),'.',4))",
                types.resolve(StandardBasicTypes.LONG));
        // A bare * is an SO wildcard and must never reach either regex engine.
        registry.registerPattern("catalog_error_matches",
                postgres ? "((?1 collate \"C\") ~* (nullif(?2,'*') collate \"C\"))" : "(?1 regexp nullif(?2,'*'))",
                types.resolve(StandardBasicTypes.BOOLEAN));
    }
}
