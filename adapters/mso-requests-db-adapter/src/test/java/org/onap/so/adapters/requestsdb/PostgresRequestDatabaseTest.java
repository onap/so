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
package org.onap.so.adapters.requestsdb;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import java.sql.Connection;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import liquibase.integration.spring.SpringLiquibase;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.onap.so.adapters.requestsdb.application.RequestDBConfig;
import org.onap.so.db.request.beans.InfraActiveRequests;
import org.onap.so.db.request.beans.RequestProcessingData;
import org.onap.so.db.request.data.repository.ArchivedInfraRequestsRepository;
import org.onap.so.db.request.data.repository.InfraActiveRequestsRepository;
import org.onap.so.db.request.data.repository.RequestProcessingDataRepository;
import org.onap.so.db.request.data.repository.WatchdogDistributionStatusRepository;
import org.onap.so.test.PostgresDatabase;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

public class PostgresRequestDatabaseTest {
    private static PostgresDatabase database;
    private static ConfigurableApplicationContext context;
    private static JdbcTemplate sql;
    private static TransactionTemplate transaction;

    @TestConfiguration
    @EnableAutoConfiguration
    @Import({RequestDBConfig.class, ArchiveInfraRequestsScheduler.class})
    static class Configuration {
    }

    @BeforeClass
    public static void boot() throws Exception {
        database = PostgresDatabase.start();
        String url;
        try (Connection c = database.getDataSource().getConnection()) {
            url = c.getMetaData().getURL();
        }
        context = new SpringApplicationBuilder(Configuration.class).web(WebApplicationType.NONE).run(
                "--spring.datasource.hikari.jdbc-url=" + url, "--spring.datasource.hikari.username=postgres",
                "--spring.datasource.hikari.password=",
                "--spring.datasource.hikari.driver-class-name=org.postgresql.Driver", "--spring.liquibase.url=" + url,
                "--spring.liquibase.user=postgres", "--spring.liquibase.password=",
                "--spring.liquibase.change-log=classpath:db/changelog/db.changelog-postgresql.xml");
        sql = new JdbcTemplate(context.getBean(DataSource.class));
        assertEquals(16, sql.queryForObject("SHOW server_version_num", Integer.class) / 10000);
        transaction = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
    }

    @AfterClass
    public static void stop() throws Exception {
        if (context != null) {
            context.close();
        }
        if (database != null) {
            database.close();
        }
    }

    @Test
    public void secondMigrationPreservesDataAndJdbcUpdateTime() throws Exception {
        sql.update("INSERT INTO watchdog_distributionid_status(distribution_id, lock_version) VALUES ('jdbc-time', 0)");
        context.getBean(SpringLiquibase.class).afterPropertiesSet();
        sql.update("UPDATE watchdog_distributionid_status SET lock_version=1 WHERE distribution_id='jdbc-time'");
        assertEquals(1, sql.queryForObject("SELECT count(*) FROM watchdog_distributionid_status"
                + " WHERE distribution_id='jdbc-time' AND modify_time IS NOT NULL", Integer.class).intValue());
    }

    @Test
    public void selectsEligibleRequestsUsingTheDatabaseClock() {
        InfraActiveRequestsRepository repo = context.getBean(InfraActiveRequestsRepository.class);
        transaction.executeWithoutResult(status -> {
            String insert = "INSERT INTO infra_active_requests(request_id,request_status,request_scope,start_time)"
                    + " VALUES (?, ?, ?, date_trunc('second',localtimestamp) - ? * interval '1 second')";
            sql.update(insert, "old", "IN_PROGRESS", "vfModule", 130);
            sql.update(insert, "recent", "IN_PROGRESS", "volumeGroup", 121);
            sql.update(insert, "boundary", "IN_PROGRESS", "vfModule", 120);
            sql.update(insert, "new", "IN_PROGRESS", "vfModule", 119);
            sql.update(insert, "complete", "COMPLETE", "vfModule", 130);
            sql.update(insert, "service", "IN_PROGRESS", "service", 130);
            assertTrue(repo.healthCheck());
            assertEquals(List.of("recent", "old"), repo.getInProgressVolumeGroupsAndVfModules().stream()
                    .map(InfraActiveRequests::getRequestId).collect(java.util.stream.Collectors.toList()));
            status.setRollbackOnly();
        });
    }

    @Test
    public void requestDataRetainsGeneratedIdLargeTextAndInternalFlag() {
        RequestProcessingData data = new RequestProcessingData();
        data.setSoRequestId("processing");
        data.setGroupingId("group");
        data.setName("data");
        data.setTag("internal");
        data.setValue("Δ文".repeat(65000));
        data.setIsDataInternal(true);
        var repo = context.getBean(RequestProcessingDataRepository.class);
        Integer id = repo.saveAndFlush(data).getId();
        var matching = repo.findBySoRequestIdAndIsDataInternalOrderByGroupingIdDesc("PROCESSING", true);
        assertEquals(1, matching.length);
        assertEquals(id, matching[0].getId());
        assertEquals(data.getValue(), matching[0].getValue());
    }

    @Test
    public void rejectedDeleteRollsBackArchiveBeforeRetry() throws Exception {
        var scheduler = context.getBean(ArchiveInfraRequestsScheduler.class);
        var active = context.getBean(InfraActiveRequestsRepository.class);
        var archived = context.getBean(ArchivedInfraRequestsRepository.class);
        String id = "blocked-delete";
        sql.update("INSERT INTO infra_active_requests(request_id,request_scope) VALUES (?, 'service')", id);
        // Simulate a writer that still references the active row at the end of the archive operation.
        sql.execute("CREATE TABLE pending_request(id varchar(45) COLLATE request_ci REFERENCES infra_active_requests)");
        sql.update("INSERT INTO pending_request VALUES (?)", id);
        var requests = List.of(active.findById(id).orElseThrow());
        assertThrows(DataIntegrityViolationException.class, () -> scheduler.archiveInfraRequests(requests));
        assertTrue(active.existsById(id));
        assertFalse(archived.existsById(id));
        sql.execute("DROP TABLE pending_request");
        scheduler.archiveInfraRequests(requests);
        assertFalse(active.existsById(id));
        assertTrue(archived.existsById(id));
    }

    @Test
    public void archiveRetainsLargeRequestAndHonorsSchedulerLock() throws Exception {
        String body = "申請".repeat(70000);
        sql.update("INSERT INTO infra_active_requests(request_id,request_body,request_scope,end_time)"
                + " VALUES ('to-archive', ?, 'service', date '2000-01-01')", body);
        var scheduler = context.getBean(ArchiveInfraRequestsScheduler.class);
        var lock = new LockConfiguration("archiveInfraRequestsScheduler", Instant.now().plusSeconds(120));
        var first = new JdbcTemplateLockProvider(database.getDataSource());
        var second = new JdbcTemplateLockProvider(database.getDataSource());
        var held = first.lock(lock).orElseThrow();
        try {
            assertFalse(second.lock(lock).isPresent());
            scheduler.infraRequestsScheduledTask();
        } finally {
            held.unlock();
        }
        var next = second.lock(lock).orElseThrow();
        try {
            scheduler.infraRequestsScheduledTask();
        } finally {
            next.unlock();
        }
        assertFalse(context.getBean(InfraActiveRequestsRepository.class).existsById("to-archive"));
        assertEquals(body, context.getBean(ArchivedInfraRequestsRepository.class).findById("to-archive").orElseThrow()
                .getRequestBody());
    }

    @Test
    public void competingDistributionNotificationsKeepCommittedStatus() throws Exception {
        var repo = context.getBean(WatchdogDistributionStatusRepository.class);
        var pool = Executors.newSingleThreadExecutor();
        try {
            var loser = transaction.execute(status -> {
                sql.update(
                        "INSERT INTO watchdog_distributionid_status(distribution_id,distribution_id_status,lock_version)"
                                + " VALUES ('race', 'COMPLETE', 1)");
                var waiter = pool.submit(() -> transaction.execute(tx -> repo.findOrCreate("race")));
                // The winner must still be uncommitted when the losing insert runs.
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                while (!Boolean.TRUE.equals(sql.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM pg_stat_activity"
                                + " WHERE wait_event_type='Lock' AND query ILIKE '%watchdog_distributionid_status%')",
                        Boolean.class))) {
                    if (System.nanoTime() >= deadline || waiter.isDone()) {
                        throw new AssertionError("The competing distribution insert did not wait for the transaction");
                    }
                    // Both the activity snapshot and transaction timestamp are stable within a transaction.
                    sql.execute("SELECT pg_stat_clear_snapshot()");
                }
                return waiter;
            });
            assertEquals("COMPLETE", loser.get(15, TimeUnit.SECONDS).getDistributionIdStatus());
            assertEquals("COMPLETE", repo.findOrCreate("race").getDistributionIdStatus());
        } finally {
            pool.shutdownNow();
        }
    }
}
