/*-
 * ============LICENSE_START=======================================================
 * ONAP - SO
 * ================================================================================
 * Copyright (C) 2017 - 2018 AT&T Intellectual Property. All rights reserved.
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

package org.onap.so.db.catalog.data.repository;

import org.onap.so.db.catalog.beans.macro.RainyDayHandlerStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

@RepositoryRestResource(collectionResourceRel = "rainy_day_handler_macro", path = "rainy_day_handler_macro")
public interface RainyDayHandlerStatusRepository extends JpaRepository<RainyDayHandlerStatus, Integer> {

    @Query("from RainyDayHandlerStatus r where r.flowName = :flowName and r.serviceType in (:serviceType, '*') "
            + "and r.vnfType in (:vnfType, '*') and r.errorCode in (:errorCode, '*') and r.workStep in (:workStep, '*') "
            + "and (r.errorMessage = '*' or catalog_error_matches(:errorMessage, r.errorMessage)) "
            + "and r.serviceRole in (:serviceRole, '*') order by case "
            + "when catalog_error_matches(:errorMessage, r.errorMessage) then 0 when r.errorCode <> '*' then 1 "
            + "when r.vnfType <> '*' then 2 when r.serviceType <> '*' then 3 when r.serviceRole <> '*' then 4 "
            + "else 5 end, r.id limit 1")
    RainyDayHandlerStatus findRainyDayHandler(@Param("flowName") String flowName,
            @Param("serviceType") String serviceType, @Param("vnfType") String vnfType,
            @Param("errorCode") String errorCode, @Param("workStep") String workStep,
            @Param("errorMessage") String errorMessage, @Param("serviceRole") String serviceRole);
}
