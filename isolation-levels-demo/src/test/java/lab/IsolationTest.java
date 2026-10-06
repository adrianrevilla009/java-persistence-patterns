package lab;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.*;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Two concurrent transactions (two connections) per anomaly, on real Postgres. */
@Testcontainers
class IsolationTest {
    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:16.6-alpine");

    Connection a, b;

    @BeforeEach
    void setUp() throws SQLException {
        try (Connection c = open(Connection.TRANSACTION_READ_COMMITTED); Statement s = c.createStatement()) {
            s.execute("drop table if exists orders; drop table if exists doctors");
            s.execute("create table orders(id int primary key, status text not null)");
            s.execute("insert into orders values (1,'NEW')");
            s.execute("create table doctors(name text primary key, on_call boolean not null)");
            s.execute("insert into doctors values ('alice', true), ('bob', true)");
            c.commit();
        }
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (a != null) a.close();
        if (b != null) b.close();
    }

    Connection open(int level) throws SQLException {
        Connection c = DriverManager.getConnection(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
        c.setAutoCommit(false);
        c.setTransactionIsolation(level);
        return c;
    }

    String status(Connection c) throws SQLException {
        try (ResultSet rs = c.createStatement().executeQuery("select status from orders where id=1")) {
            rs.next();
            return rs.getString(1);
        }
    }

    long count(Connection c) throws SQLException {
        try (ResultSet rs = c.createStatement().executeQuery("select count(*) from orders")) {
            rs.next();
            return rs.getLong(1);
        }
    }

    // Postgres treats READ UNCOMMITTED as READ COMMITTED: a dirty read is impossible.
    @Test
    void dirtyReadNeverHappensInPostgres() throws SQLException {
        a = open(Connection.TRANSACTION_READ_UNCOMMITTED);
        b = open(Connection.TRANSACTION_READ_UNCOMMITTED);
        b.createStatement().execute("update orders set status='PAID' where id=1");
        assertEquals("NEW", status(a));
    }

    @Test
    void nonRepeatableReadAtReadCommitted() throws SQLException {
        a = open(Connection.TRANSACTION_READ_COMMITTED);
        b = open(Connection.TRANSACTION_READ_COMMITTED);
        assertEquals("NEW", status(a));
        b.createStatement().execute("update orders set status='PAID' where id=1");
        b.commit();
        assertEquals("PAID", status(a)); // anomaly: same query, different answer
    }

    @Test
    void repeatableReadPreventsNonRepeatableAndPhantom() throws SQLException {
        a = open(Connection.TRANSACTION_REPEATABLE_READ);
        b = open(Connection.TRANSACTION_READ_COMMITTED);
        assertEquals("NEW", status(a));
        assertEquals(1, count(a));
        b.createStatement().execute("update orders set status='PAID' where id=1");
        b.createStatement().execute("insert into orders values (2,'NEW')");
        b.commit();
        assertEquals("NEW", status(a)); // snapshot holds
        assertEquals(1, count(a)); // no phantom (stronger than the SQL standard requires)
    }

    @Test
    void phantomAtReadCommitted() throws SQLException {
        a = open(Connection.TRANSACTION_READ_COMMITTED);
        b = open(Connection.TRANSACTION_READ_COMMITTED);
        assertEquals(1, count(a));
        b.createStatement().execute("insert into orders values (2,'NEW')");
        b.commit();
        assertEquals(2, count(a)); // anomaly: a new row appears
    }

    /** Each tx checks "someone else is on call" then takes itself off call. */
    void goOffCall(Connection c, String me, String other) throws SQLException {
        try (ResultSet rs = c.createStatement().executeQuery("select count(*) from doctors where on_call and name='" + other + "'")) {
            rs.next();
            assertEquals(1, rs.getInt(1));
        }
        c.createStatement().execute("update doctors set on_call=false where name='" + me + "'");
    }

    long onCall() throws SQLException {
        try (Connection c = open(Connection.TRANSACTION_READ_COMMITTED);
             ResultSet rs = c.createStatement().executeQuery("select count(*) from doctors where on_call")) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Test
    void writeSkewAtRepeatableRead() throws SQLException {
        a = open(Connection.TRANSACTION_REPEATABLE_READ);
        b = open(Connection.TRANSACTION_REPEATABLE_READ);
        goOffCall(a, "alice", "bob");
        goOffCall(b, "bob", "alice");
        a.commit();
        b.commit(); // both succeed
        assertEquals(0, onCall()); // anomaly: nobody on call
    }

    @Test
    void serializablePreventsWriteSkew() throws SQLException {
        a = open(Connection.TRANSACTION_SERIALIZABLE);
        b = open(Connection.TRANSACTION_SERIALIZABLE);
        goOffCall(a, "alice", "bob");
        goOffCall(b, "bob", "alice");
        a.commit();
        SQLException e = assertThrows(SQLException.class, b::commit);
        assertEquals("40001", e.getSQLState()); // serialization_failure: caller must retry
        assertEquals(1, onCall());
    }
}
