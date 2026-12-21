/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2026 Deutsche Telekom AG.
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
package org.onap.so.db.request.data.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.hibernate.query.NullPrecedence;
import org.hibernate.query.criteria.JpaOrder;
import org.onap.so.db.request.beans.SiteStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.query.QueryUtils;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(transactionManager = "requestTransactionManager", readOnly = true)
class SiteStatusPagesImpl extends SimpleJpaRepository<SiteStatus, String> implements SiteStatusPages {
    SiteStatusPagesImpl(@Qualifier("requestEntityManagerFactory") EntityManager entityManager) {
        super(SiteStatus.class, entityManager);
    }

    @Override
    protected <S extends SiteStatus> TypedQuery<S> getQuery(Specification<S> spec, Class<S> type, Sort sort) {
        if (sort.getOrderFor("created") == null) {
            return super.getQuery(spec, type, sort);
        }
        // A missing creation timestamp sorts before a known time, including on PostgreSQL.
        return super.getQuery((root, query, builder) -> {
            var orders = QueryUtils.toOrders(sort, root, builder);
            int i = 0;
            for (Sort.Order order : sort) {
                if ("created".equals(order.getProperty())) {
                    ((JpaOrder) orders.get(i))
                            .nullPrecedence(order.isAscending() ? NullPrecedence.FIRST : NullPrecedence.LAST);
                }
                i++;
            }
            query.orderBy(orders);
            return spec == null ? null : spec.toPredicate(root, query, builder);
        }, type, Sort.unsorted());
    }
}
