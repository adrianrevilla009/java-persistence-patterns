package lab;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.*;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** Single-node Citus (coordinator also holds the shards): enough to show distribution and routing. */
@Testcontainers
class CitusTest {
    @Container
    static PostgreSQLContainer<?> citus = new PostgreSQLContainer<>(
            DockerImageName.parse("citusdata/citus:12.1").asCompatibleSubstituteFor("postgres"));

    static Connection c;

    @BeforeAll
    static void setUp() throws SQLException {
        c = DriverManager.getConnection(citus.getJdbcUrl(), citus.getUsername(), citus.getPassword());
        try (Statement s = c.createStatement()) {
            s.execute("create extension if not exists citus");
            s.execute("set citus.shard_count = 8");
            s.execute("create table orders(customer_id int not null, id int not null, total int, primary key (customer_id, id))");
            s.execute("select create_distributed_table('orders', 'customer_id')");
            s.execute("insert into orders select (g % 20) + 1, g, g from generate_series(1, 1000) g");
        }
    }

    @AfterAll
    static void close() throws SQLException { c.close(); }

    long scalar(String sql) throws SQLException {
        try (ResultSet rs = c.createStatement().executeQuery(sql)) { rs.next(); return rs.getLong(1); }
    }

    /** Reads "Task Count: N" from the distributed plan. */
    int tasks(String query) throws SQLException {
        try (ResultSet rs = c.createStatement().executeQuery("explain " + query)) {
            while (rs.next()) {
                String line = rs.getString(1).trim();
                if (line.startsWith("Task Count:")) return Integer.parseInt(line.substring(11).trim());
            }
        }
        return -1;
    }

    @Test
    void rowsSpreadOverShards() throws SQLException {
        assertEquals(8, scalar("select count(*) from citus_shards where table_name = 'orders'::regclass"));
        assertEquals(1000, scalar("select count(*) from orders"));
    }

    @Test
    void shardKeyFilterTouchesOneShardOthersFanOut() throws SQLException {
        assertEquals(1, tasks("select * from orders where customer_id = 7")); // router query
        assertEquals(8, tasks("select * from orders where total > 10")); // scatter-gather
    }
}
