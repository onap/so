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

package org.onap.so.db.catalog.data.repository;

import org.onap.so.db.catalog.beans.Service;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import java.util.List;

@RepositoryRestResource(collectionResourceRel = "service", path = "service")
public interface ServiceRepository extends JpaRepository<Service, String> {
    List<Service> findByModelName(String modelName);

    List<Service> findByModelNameAndDistrobutionStatus(String modelName, String distrobutionStatus);

    Service findOneByModelName(String modelName);

    @Query("from Service e where e.modelName = ?1 order by catalog_version_key(e.modelVersion) desc nulls last, e.modelUUID limit 1")
    Service findFirstByModelNameOrderByModelVersionDesc(String modelName);

    @Query("from Service e where e.modelName = ?1 order by catalog_version_key(e.modelVersion) desc nulls last, e.modelUUID limit 1")
    Service findByModelNameOrderByModelVersionDesc(String modelName);

    Service findOneByModelNameAndModelVersion(String modelName, String modelVersion);

    Service findByModelNameAndModelVersion(String modelName, String modelVersion);

    Service findByServiceType(String serviceType);

    @Query("from Service e where e.modelUUID = ?1")
    Service findFirstOneByModelUUIDOrderByModelVersionDesc(String modelUUID);

    @Query("from Service e where e.modelUUID = ?1")
    Service findOneByModelUUIDOrderByModelVersionDesc(String modelUUID);

    Service findFirstByModelVersionAndModelInvariantUUID(String modelVersion, String modelInvariantUUID);

    @Query("from Service e where e.modelInvariantUUID = ?1 order by catalog_version_key(e.modelVersion) desc nulls last, e.modelUUID limit 1")
    Service findFirstByModelInvariantUUIDOrderByModelVersionDesc(String modelInvariantUUID);

    List<Service> findByModelUUID(String modelUUID);

    Service findOneByModelUUID(String modelUUID);

    @Query("from Service e where e.modelInvariantUUID = ?1 order by catalog_version_key(e.modelVersion) desc nulls last, e.modelUUID")
    List<Service> findByModelInvariantUUIDOrderByModelVersionDesc(String modelInvariantUUID);
}
