package lab;

import static lab.RoutingDataSource.Target.*;
import static org.junit.jupiter.api.Assertions.*;

import java.sql.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Two independent Postgres containers stand in for primary and replica. There is NO replication:
 * the replica is seeded by hand and lags forever, which makes the stale-read gotcha deterministic.
 */
@Testcontainers
class RoutingTest {
    @Container static PostgreSQLContainer<?> primary = new PostgreSQLContainer<>("postgres:16.6-alpine");
    @Container static PostgreSQLContainer<?> replica = new PostgreSQLContainer<>("postgres:16.6-alpine");

    static RoutingDataSource router;

    static DataSource ds(PostgreSQLContainer<?> c) {
        PGSimpleDataSource d = new PGSimpleDataSource();
        d.setUrl(c.getJdbcUrl());
        d.setUser(c.getUsername());
        d.setPassword(c.getPassword());
        // without this pgjdbc only enforces setReadOnly(true) inside explicit transactions
        if (c == replica) d.setReadOnlyMode("always");
        return d;
    }

    @BeforeAll
    static void setUp() throws Exception {
        for (PostgreSQLContainer<?> c : java.util.List.of(primary, replica)) {
            try (Connection k = ds(c).getConnection(); Statement s = k.createStatement()) {
                s.execute("create table orders(id int primary key, source text)");
                s.execute("insert into orders values (1, '" + (c == primary ? "primary" : "replica") + "')");
            }
        }
        router = new RoutingDataSource(ds(primary), ds(replica));
    }

    static String source(int id) throws Exception {
        try (Connection c = router.getConnection(); ResultSet rs = c.createStatement()
                .executeQuery("select source from orders where id=" + id)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    @Test
    void readsGoToReplicaWritesGoToPrimary() throws Exception {
        assertEquals("replica", RoutingDataSource.on(REPLICA, () -> source(1)));
        assertEquals("primary", RoutingDataSource.on(PRIMARY, () -> source(1)));
        assertEquals("primary", source(1)); // default is primary
    }

    @Test
    void writeOnReplicaPathFails() {
        SQLException e = assertThrows(SQLException.class, () -> RoutingDataSource.on(REPLICA, () -> {
            try (Connection c = router.getConnection()) {
                return c.createStatement().executeUpdate("insert into orders values (99, 'x')");
            }
        }));
        assertEquals("25006", e.getSQLState()); // read_only_sql_transaction
    }

    @Test
    void replicationLagGivesStaleReadUnlessPinnedToPrimary() throws Exception {
        RoutingDataSource.on(PRIMARY, () -> {
            try (Connection c = router.getConnection()) {
                return c.createStatement().executeUpdate("insert into orders values (2, 'primary')");
            }
        });
        assertNull(RoutingDataSource.on(REPLICA, () -> source(2))); // read-your-writes violated
        assertEquals("primary", RoutingDataSource.on(PRIMARY, () -> source(2))); // fix: pin to primary after a write
    }
}
