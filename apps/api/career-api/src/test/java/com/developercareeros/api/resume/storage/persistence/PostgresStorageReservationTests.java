package com.developercareeros.api.resume.storage.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_RESERVATION_IT", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresStorageReservationTests {
    private static final String HASH = "a".repeat(64);
    private final UUID owner = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private final UUID resume = UUID.randomUUID();
    private final UUID anotherResume = UUID.randomUUID();
    private final UUID foreignResume = UUID.randomUUID();
    private final String password = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
    private boolean loginCreated;

    @BeforeAll
    void provision() throws Exception {
        String url = env("PG_RESERVATION_IT_URL");
        if (!url.matches("^jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/career_reservation_it_[0-9a-f]{8}$")) {
            throw new IllegalStateException("A separately provisioned disposable loopback database is required");
        }
        try (Connection c = admin()) {
            assertThat(scalar(c, "select cluster_id from reservation_test_control.marker"))
                    .isEqualTo(env("PG_RESERVATION_IT_CLUSTER_ID"));
            assertThat(scalar(c, "select count(*)::text from pg_tables where schemaname='public'")).isEqualTo("0");
            assertThat(scalar(c, "select count(*)::text from pg_roles where rolname like 'nextrole_%'")).isEqualTo("0");
        }
        Flyway.configure().dataSource(url, env("PG_IT_DB_USERNAME"), env("PG_IT_DB_PASSWORD")).target("9").load().migrate();
        try (Connection c = admin()) {
            execute(c, Files.readString(Path.of("ops", "postgresql", "storage-role-foundation.sql")));
            execute(c, Files.readString(Path.of("ops", "postgresql", "reservation-migration-bootstrap.sql")));
            execute(c, "create role reservation_test_login login password '" + password + "'");
            loginCreated = true;
            execute(c, "grant nextrole_runtime to reservation_test_login with inherit true, set false, admin false");
            execute(c, "create role reservation_test_flyway login password '" + password + "'");
            execute(c, "grant nextrole_flyway to reservation_test_flyway with inherit false, set true, admin false");
            for (UUID id : new UUID[]{owner, other}) {
                execute(c, "insert into identity_users(id,email,normalized_email,status) values ('" + id + "','"
                        + id + "@example.test','" + id + "@example.test','PENDING_VERIFICATION')");
            }
            execute(c, "insert into resumes(id,user_id,title) values ('" + resume + "','" + owner + "','test'),('"
                    + anotherResume + "','" + owner + "','another'),('" + foreignResume + "','" + other + "','foreign')");
            execute(c, "insert into storage_private.storage_retry_config values (true,3600000000,1)");
            execute(c, "insert into storage_private.storage_retry_digest_versions values (1,'ACTIVE'),(2,'ACTIVE')");
        }
        String location = "filesystem:" + Path.of("ops", "postgresql", "migrations").toAbsolutePath();
        Flyway.configure().dataSource(url, "reservation_test_flyway", password)
                .locations("classpath:db/migration", location)
                .initSql("SET ROLE nextrole_storage_schema_owner").load().migrate();
    }

    @AfterAll
    void disableLogin() throws SQLException {
        if (loginCreated) {
            try (Connection c = admin()) {
                execute(c, "alter role reservation_test_login nologin password null");
                execute(c, "alter role reservation_test_flyway nologin password null");
            }
        }
    }

    @Test
    void reservesAndRecoversCommittedOperationWithoutRecreation() throws Exception {
        UUID operation = UUID.randomUUID();
        byte[] key = digest();
        UUID rejected = UUID.randomUUID();
        try (Connection c = runtime()) {
            c.setAutoCommit(false);
            assertThat(reserve(c, owner, resume, operation, 1, new int[]{1, 2}, key)).isEqualTo(operation);
            c.commit();
        }
        try (Connection c = runtime()) {
            assertThat(recover(c, owner, resume, 1, new int[]{1, 2}, key)).isEqualTo(operation);
            assertThatThrownBy(() -> reserve(c, owner, resume, rejected, 1, new int[]{1, 2}, key))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("23505"));
        }
        try (Connection c = admin()) {
            assertThat(scalar(c, "select count(*)::text from storage_private.storage_retry_mappings where operation_id='" + operation + "'"))
                    .isEqualTo("1");
            for (String table : new String[]{"storage_private.storage_operation_ids", "public.storage_operations",
                    "storage_private.operation_resume_bindings", "storage_private.storage_retry_mappings"}) {
                assertThat(scalar(c, "select count(*)::text from " + table + " where operation_id='" + rejected + "'"))
                        .as(table).isEqualTo("0");
            }
        }
    }

    @Test
    void rejectsForeignOwnersStaleEpochIncompleteSetsAndDuplicateOperation() throws Exception {
        UUID operation = UUID.randomUUID();
        byte[] key = digest();
        try (Connection c = runtime()) {
            assertThatThrownBy(() -> reserve(c, other, resume, UUID.randomUUID(), 1, new int[]{1, 2}, digest()))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("P0002"));
            assertThatThrownBy(() -> reserve(c, owner, resume, UUID.randomUUID(), 0, new int[]{1, 2}, digest()))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("22023"));
            assertThatThrownBy(() -> reserve(c, owner, resume, UUID.randomUUID(), 1, new int[]{1}, digest()))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("22023"));
            assertThat(reserve(c, owner, resume, operation, 1, new int[]{1, 2}, key)).isEqualTo(operation);
            assertThatThrownBy(() -> reserve(c, owner, resume, operation, 1, new int[]{1, 2}, digest()))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("23505"));
            assertThat(recover(c, other, resume, 1, new int[]{1, 2}, key)).isNull();
            assertThat(recover(c, owner, foreignResume, 1, new int[]{1, 2}, key)).isNull();
            assertThatThrownBy(() -> recover(c, owner, anotherResume, 1, new int[]{1, 2}, key))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("22023"));
        }
    }

    @Test
    void promotionReservationRequiresExactSourceIdentity() throws Exception {
        UUID operation = UUID.randomUUID();
        byte[] key = digest();
        try (Connection c = runtime()) {
            assertThatThrownBy(() -> reservePromotion(c, UUID.randomUUID(), key, null))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("23514"));
            assertThat(reservePromotion(c, operation, key, "version-1")).isEqualTo(operation);
            try (var s = c.prepareStatement("select storage_private.recover_storage_operation(?,?,?,?,?,?,?,?,?,?,?,?)")) {
                s.setObject(1, owner); s.setObject(2, resume); s.setString(3, "PROMOTION");
                s.setString(4, HASH); s.setString(5, "PDF"); s.setString(6, null);
                s.setString(7, "source-bucket"); s.setString(8, "source-key"); s.setString(9, "other-version");
                s.setLong(10, 1); setAliases(c, s, 11, new int[]{1, 2}, key);
                assertThatThrownBy(s::executeQuery)
                        .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("22023"));
            }
        }
    }

    @Test
    void rollbackDoesNotLeavePartialIdentity() throws Exception {
        UUID operation = UUID.randomUUID();
        byte[] key = digest();
        try (Connection c = runtime()) {
            c.setAutoCommit(false);
            reserve(c, owner, resume, operation, 1, new int[]{1, 2}, key);
            c.rollback();
        }
        try (Connection c = admin()) {
            for (String table : new String[]{"storage_private.storage_operation_ids", "public.storage_operations",
                    "storage_private.operation_resume_bindings", "storage_private.storage_retry_mappings"}) {
                assertThat(scalar(c, "select count(*)::text from " + table + " where operation_id='" + operation + "'")).isEqualTo("0");
            }
            assertThat(scalar(c, "select count(*)::text from storage_private.storage_retry_digest_aliases where digest=decode('"
                    + java.util.HexFormat.of().formatHex(key) + "','hex')")).isEqualTo("0");
        }
    }

    @Test
    void missingRetryConfigurationFailsClosed() throws Exception {
        UUID operation = UUID.randomUUID();
        try {
            try (Connection c = admin()) {
                execute(c, "delete from storage_private.storage_retry_config where singleton");
            }
            try (Connection c = runtime()) {
                assertThatThrownBy(() -> reserve(c, owner, resume, operation, 1, new int[]{1, 2}, digest()))
                        .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("22023"));
            }
            try (Connection c = admin()) {
                assertThat(scalar(c, "select count(*)::text from storage_private.storage_operation_ids where operation_id='"
                        + operation + "'")).isEqualTo("0");
            }
        } finally {
            try (Connection c = admin()) {
                execute(c, "insert into storage_private.storage_retry_config values (true,3600000000,1)");
            }
        }
    }

    @Test
    void concurrentSameKeyHasOnlyOneWinner() throws Exception {
        byte[] key = digest();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        CountDownLatch started = new CountDownLatch(1);
        var pid = new java.util.concurrent.atomic.AtomicInteger();
        try (Connection firstConnection = runtime(); var pool = Executors.newSingleThreadExecutor()) {
            firstConnection.setAutoCommit(false);
            reserve(firstConnection, owner, resume, first, 1, new int[]{1, 2}, key);
            var contender = pool.submit(() -> {
                try (Connection c = runtime()) {
                    execute(c, "set lock_timeout='10s'");
                    pid.set(Integer.parseInt(scalar(c, "select pg_backend_pid()::text")));
                    started.countDown();
                    reserve(c, owner, resume, second, 1, new int[]{1, 2}, key);
                    return "ok";
                } catch (SQLException e) {
                    return e.getSQLState();
                }
            });
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            boolean blocked = false;
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime() < deadline) {
                if ("1".equals(scalar(firstConnection, "select cardinality(pg_blocking_pids(" + pid.get() + "))::text"))) {
                    blocked = true;
                    break;
                }
                Thread.sleep(25);
            }
            assertThat(blocked).isTrue();
            firstConnection.commit();
            assertThat(contender.get(15, TimeUnit.SECONDS)).isEqualTo("23505");
        }
        try (Connection c = admin()) {
            assertThat(scalar(c, "select count(*)::text from storage_private.storage_operation_ids where operation_id in ('"
                    + first + "','" + second + "')")).isEqualTo("1");
        }
    }

    @Test
    void rejectsUnsupportedTransactionIsolation() throws Exception {
        try (Connection c = runtime()) {
            c.setAutoCommit(false);
            c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            assertThatThrownBy(() -> reserve(c, owner, resume, UUID.randomUUID(), 1, new int[]{1, 2}, digest()))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("25001"));
            c.rollback();
        }
    }

    @Test
    void configurationChangesSerializeWithReservationAndRejectStaleEpoch() throws Exception {
        UUID operation = UUID.randomUUID();
        CountDownLatch started = new CountDownLatch(1);
        var pid = new java.util.concurrent.atomic.AtomicInteger();
        try {
            try (Connection config = admin(); var pool = Executors.newSingleThreadExecutor()) {
                config.setAutoCommit(false);
                execute(config, "update storage_private.storage_retry_config set digest_epoch=2 where singleton");
                var contender = pool.submit(() -> {
                    try (Connection c = runtime()) {
                        execute(c, "set lock_timeout='10s'");
                        pid.set(Integer.parseInt(scalar(c, "select pg_backend_pid()::text")));
                        started.countDown();
                        reserve(c, owner, resume, operation, 1, new int[]{1, 2}, digest());
                        return "ok";
                    } catch (SQLException e) {
                        return e.getSQLState();
                    }
                });
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                boolean blocked = false;
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (System.nanoTime() < deadline) {
                    if ("1".equals(scalar(config, "select cardinality(pg_blocking_pids(" + pid.get() + "))::text"))) {
                        blocked = true;
                        break;
                    }
                    Thread.sleep(25);
                }
                assertThat(blocked).isTrue();
                config.commit();
                assertThat(contender.get(15, TimeUnit.SECONDS)).isEqualTo("22023");
            }
            try (Connection c = admin()) {
                assertThat(scalar(c, "select count(*)::text from storage_private.storage_operation_ids where operation_id='"
                        + operation + "'")).isEqualTo("0");
            }
        } finally {
            try (Connection c = admin()) {
                execute(c, "update storage_private.storage_retry_config set digest_epoch=1 where singleton");
            }
        }
    }

    @Test
    void concurrentDistinctKeysBothSucceed() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> compete(UUID.randomUUID(), digest(), start));
            var b = pool.submit(() -> compete(UUID.randomUUID(), digest(), start));
            start.countDown();
            assertThat(java.util.List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS)))
                    .containsExactly("ok", "ok");
        }
    }

    @Test
    void recoveryBackfillsAliasesWithoutExtendingExpiryEvenUnderConcurrency() throws Exception {
        UUID operation = UUID.randomUUID();
        byte[] key = digest();
        try {
            try (Connection c = admin()) {
                execute(c, "update storage_private.storage_retry_digest_versions set state='RETIRED' where key_version=2");
            }
            try (Connection c = runtime()) {
                reserve(c, owner, resume, operation, 1, new int[]{1}, key);
            }
            String expiry;
            try (Connection c = admin()) {
                expiry = scalar(c, "select expires_at::text from storage_private.storage_retry_mappings where operation_id='" + operation + "'");
                execute(c, "begin");
                execute(c, "select singleton from storage_private.storage_retry_config where singleton for update");
                execute(c, "update storage_private.storage_retry_digest_versions set state='ACTIVE' where key_version=2");
                execute(c, "update storage_private.storage_retry_config set digest_epoch=2");
                execute(c, "commit");
            }
            CountDownLatch start = new CountDownLatch(1);
            try (var pool = Executors.newFixedThreadPool(2)) {
                var a = pool.submit(() -> recoverConcurrent(key, start));
                var b = pool.submit(() -> recoverConcurrent(key, start));
                start.countDown();
                assertThat(a.get(20, TimeUnit.SECONDS)).isEqualTo(operation);
                assertThat(b.get(20, TimeUnit.SECONDS)).isEqualTo(operation);
            }
            try (Connection c = admin()) {
                assertThat(scalar(c, "select count(*)::text from storage_private.storage_retry_digest_aliases a "
                        + "join storage_private.storage_retry_mappings m using(mapping_id) where m.operation_id='" + operation + "'"))
                        .isEqualTo("2");
                assertThat(scalar(c, "select expires_at::text from storage_private.storage_retry_mappings where operation_id='" + operation + "'"))
                        .isEqualTo(expiry);
                execute(c, "update storage_private.storage_retry_mappings set expires_at=created_at+interval '1 microsecond' where operation_id='"
                        + operation + "'");
            }
            try (Connection c = runtime()) {
                assertThat(recover(c, owner, resume, 2, new int[]{1, 2}, key)).isNull();
                assertThat(recover(c, owner, resume, 2, new int[]{1, 2}, digest())).isNull();
            }
        } finally {
            try (Connection c = admin()) {
                execute(c, "update storage_private.storage_retry_digest_versions set state='ACTIVE' where key_version=2");
                execute(c, "update storage_private.storage_retry_config set digest_epoch=1");
            }
        }
    }

    @Test
    void conflictingAliasesFailClosedWithoutChanges() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        byte[] firstKey = digest();
        byte[] secondKey = digest();
        try (Connection c = runtime()) {
            reserve(c, owner, resume, first, 1, new int[]{1, 2}, firstKey);
            reserve(c, owner, resume, second, 1, new int[]{1, 2}, secondKey);
            assertThatThrownBy(() -> recover(c, owner, resume, 1, new int[]{1, 2}, new byte[][]{firstKey, secondKey}))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("23505"));
        }
        try (Connection c = admin()) {
            assertThat(scalar(c, "select count(*)::text from storage_private.storage_retry_digest_aliases a "
                    + "join storage_private.storage_retry_mappings m using(mapping_id) where m.operation_id in ('"
                    + first + "','" + second + "')")).isEqualTo("4");
        }
    }

    private UUID recoverConcurrent(byte[] key, CountDownLatch start) throws Exception {
        try (Connection c = runtime()) {
            start.await(10, TimeUnit.SECONDS);
            return recover(c, owner, resume, 2, new int[]{1, 2}, key);
        }
    }

    @Test
    void runtimeCannotWriteTablesAndPublicCannotExecute() throws Exception {
        try (Connection c = runtime()) {
            assertThatThrownBy(() -> execute(c, "delete from storage_private.storage_operation_ids"))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("42501"));
            assertThatThrownBy(() -> execute(c, "insert into storage_private.operation_resume_bindings values ('"
                    + UUID.randomUUID() + "','" + owner + "','" + resume + "')"))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("42501"));
        }
        try (Connection c = admin()) {
            assertThat(scalar(c, "select count(*)::text from pg_proc p join pg_namespace n on n.oid=p.pronamespace "
                    + "cross join lateral aclexplode(p.proacl) a where n.nspname='storage_private' "
                    + "and p.proname in ('reserve_storage_operation','recover_storage_operation') "
                    + "and a.grantee=0 and a.privilege_type='EXECUTE'")).isEqualTo("0");
            assertThat(scalar(c, "select count(*)::text from pg_proc p join pg_namespace n on n.oid=p.pronamespace "
                    + "join pg_roles r on r.oid=p.proowner where n.nspname='storage_private' "
                    + "and p.proname in ('reserve_storage_operation','recover_storage_operation') "
                    + "and p.prosecdef and r.rolname='nextrole_storage_routine_owner' "
                    + "and not r.rolcanlogin and not r.rolsuper")).isEqualTo("2");
            assertThat(scalar(c, "select count(*)::text from pg_roles where rolname='nextrole_runtime' "
                    + "and pg_has_role(oid,'nextrole_storage_routine_owner','MEMBER')")).isEqualTo("0");
            for (String table : new String[]{"public.storage_operations", "public.storage_operation_attempts",
                    "storage_private.storage_operation_ids", "storage_private.storage_destination_keys",
                    "storage_private.operation_resume_bindings", "storage_private.storage_retry_config",
                    "storage_private.storage_retry_digest_versions", "storage_private.storage_retry_mappings",
                    "storage_private.storage_retry_digest_aliases"}) {
                for (String privilege : new String[]{"INSERT", "UPDATE", "DELETE", "TRUNCATE"}) {
                    assertThat(scalar(c, "select has_table_privilege('nextrole_runtime','" + table + "','" + privilege + "')::text"))
                            .as(table + " " + privilege).isEqualTo("false");
                }
            }
            execute(c, "create role reservation_test_public nologin");
            execute(c, "grant usage on schema storage_private to reservation_test_public");
            execute(c, "set role reservation_test_public");
            assertThatThrownBy(() -> reserve(c, owner, resume, UUID.randomUUID(), 1, new int[]{1, 2}, digest()))
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("42501"));
            execute(c, "reset role");
        }
    }

    private String compete(UUID operation, byte[] key, CountDownLatch start) throws Exception {
        try (Connection c = runtime()) {
            start.await(10, TimeUnit.SECONDS);
            reserve(c, owner, resume, operation, 1, new int[]{1, 2}, key);
            return "ok";
        } catch (SQLException e) {
            return e.getSQLState();
        }
    }

    private UUID reserve(Connection c, UUID user, UUID resumeId, UUID operation, long epoch, int[] versions, byte[] key) throws SQLException {
        try (var s = c.prepareStatement("select storage_private.reserve_storage_operation(?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            s.setObject(1, operation); s.setObject(2, user); s.setObject(3, resumeId);
            s.setString(4, "UPLOAD"); s.setString(5, HASH); s.setString(6, "PDF");
            for (int i = 7; i <= 10; i++) s.setString(i, null);
            s.setTimestamp(11, Timestamp.from(Instant.now().plusSeconds(3600)));
            s.setLong(12, epoch); setAliases(c, s, 13, versions, key);
            try (var r = s.executeQuery()) { r.next(); return r.getObject(1, UUID.class); }
        }
    }

    private UUID reservePromotion(Connection c, UUID operation, byte[] key, String sourceVersion) throws SQLException {
        try (var s = c.prepareStatement("select storage_private.reserve_storage_operation(?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
            s.setObject(1, operation); s.setObject(2, owner); s.setObject(3, resume);
            s.setString(4, "PROMOTION"); s.setString(5, HASH); s.setString(6, "PDF"); s.setString(7, null);
            s.setString(8, "source-bucket"); s.setString(9, "source-key"); s.setString(10, sourceVersion);
            s.setTimestamp(11, Timestamp.from(Instant.now().plusSeconds(3600)));
            s.setLong(12, 1); setAliases(c, s, 13, new int[]{1, 2}, key);
            try (var r = s.executeQuery()) { r.next(); return r.getObject(1, UUID.class); }
        }
    }

    private UUID recover(Connection c, UUID user, UUID resumeId, long epoch, int[] versions, byte[] key) throws SQLException {
        byte[][] keys = new byte[versions.length][];
        java.util.Arrays.fill(keys, key);
        return recover(c, user, resumeId, epoch, versions, keys);
    }

    private UUID recover(Connection c, UUID user, UUID resumeId, long epoch, int[] versions, byte[][] keys) throws SQLException {
        try (var s = c.prepareStatement("select storage_private.recover_storage_operation(?,?,?,?,?,?,?,?,?,?,?,?)")) {
            s.setObject(1, user); s.setObject(2, resumeId); s.setString(3, "UPLOAD");
            s.setString(4, HASH); s.setString(5, "PDF");
            for (int i = 6; i <= 9; i++) s.setString(i, null);
            s.setLong(10, epoch); setAliases(c, s, 11, versions, keys);
            try (var r = s.executeQuery()) { r.next(); return r.getObject(1, UUID.class); }
        }
    }

    private void setAliases(Connection c, java.sql.PreparedStatement s, int index, int[] versions, byte[] key) throws SQLException {
        byte[][] keys = new byte[versions.length][];
        for (int i = 0; i < versions.length; i++) keys[i] = key;
        setAliases(c, s, index, versions, keys);
    }

    private void setAliases(Connection c, java.sql.PreparedStatement s, int index, int[] versions, byte[][] keys) throws SQLException {
        Integer[] numbers = java.util.Arrays.stream(versions).boxed().toArray(Integer[]::new);
        s.setArray(index, c.createArrayOf("int4", numbers));
        s.setArray(index + 1, c.createArrayOf("bytea", keys));
    }

    private byte[] digest() {
        byte[] value = new byte[32];
        var id = UUID.randomUUID();
        java.nio.ByteBuffer.wrap(value).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits());
        return value;
    }

    private Connection admin() throws SQLException {
        return DriverManager.getConnection(env("PG_RESERVATION_IT_URL"), env("PG_IT_DB_USERNAME"), env("PG_IT_DB_PASSWORD"));
    }
    private Connection runtime() throws SQLException {
        return DriverManager.getConnection(env("PG_RESERVATION_IT_URL"), "reservation_test_login", password);
    }
    private static void execute(Connection c, String sql) throws SQLException {
        try (var s = c.createStatement()) { s.execute(sql); }
    }
    private static String scalar(Connection c, String sql) throws SQLException {
        try (var s = c.createStatement(); var r = s.executeQuery(sql)) { r.next(); return r.getString(1); }
    }
    private static String env(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException(name + " is required");
        return value;
    }
}
