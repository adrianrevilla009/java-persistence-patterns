package lab;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.persistence.*;
import java.util.*;
import org.hibernate.SessionFactory;
import org.hibernate.annotations.BatchSize;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class NPlusOneTest {
    @Entity(name = "Customer")
    static class Customer {
        @Id @GeneratedValue Long id;
        String name;
        @OneToMany(mappedBy = "customer", cascade = CascadeType.ALL)
        List<Order> orders = new ArrayList<>();
        protected Customer() {}
        Customer(String name) { this.name = name; }
    }

    @Entity(name = "Order")
    @Table(name = "orders")
    static class Order {
        @Id @GeneratedValue Long id;
        @ManyToOne(fetch = FetchType.LAZY) Customer customer;
        protected Order() {}
        Order(Customer c) { this.customer = c; }
    }

    /** Same shape as Customer, but lazy collections load in batches of 10 parents. */
    @Entity(name = "BatchedCustomer")
    static class BatchedCustomer {
        @Id @GeneratedValue Long id;
        @OneToMany(mappedBy = "customer", cascade = CascadeType.ALL)
        @BatchSize(size = 10)
        List<BatchedOrder> orders = new ArrayList<>();
    }

    @Entity(name = "BatchedOrder")
    static class BatchedOrder {
        @Id @GeneratedValue Long id;
        @ManyToOne(fetch = FetchType.LAZY) BatchedCustomer customer;
    }

    static final int CUSTOMERS = 5;

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:16.6-alpine");
    static SessionFactory sf;

    @BeforeAll
    static void boot() {
        sf = new Configuration().addAnnotatedClass(Customer.class).addAnnotatedClass(Order.class)
                .addAnnotatedClass(BatchedCustomer.class).addAnnotatedClass(BatchedOrder.class)
                .setProperty("hibernate.connection.url", pg.getJdbcUrl())
                .setProperty("hibernate.connection.username", pg.getUsername())
                .setProperty("hibernate.connection.password", pg.getPassword())
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.generate_statistics", "true")
                .buildSessionFactory();
        try (EntityManager em = sf.createEntityManager()) {
            em.getTransaction().begin();
            for (int i = 0; i < CUSTOMERS; i++) {
                Customer c = new Customer("c" + i);
                BatchedCustomer b = new BatchedCustomer();
                for (int j = 0; j < 3; j++) {
                    c.orders.add(new Order(c));
                    BatchedOrder bo = new BatchedOrder();
                    bo.customer = b;
                    b.orders.add(bo);
                }
                em.persist(c);
                em.persist(b);
            }
            em.getTransaction().commit();
        }
    }

    @AfterAll
    static void close() { sf.close(); }

    /** Runs the query, touches every collection, returns the number of SQL statements prepared. */
    long statements(String jpql, Class<?> type) {
        try (EntityManager em = sf.createEntityManager()) {
            sf.getStatistics().clear();
            List<?> rows = em.createQuery(jpql, type).getResultList();
            int orders = 0;
            for (Object o : rows) {
                orders += o instanceof Customer c ? c.orders.size() : ((BatchedCustomer) o).orders.size();
            }
            assertEquals(CUSTOMERS * 3, orders);
            return sf.getStatistics().getPrepareStatementCount();
        }
    }

    @Test
    void naiveLoopIsNPlusOne() {
        assertEquals(1 + CUSTOMERS, statements("select c from Customer c", Customer.class));
    }

    @Test
    void joinFetchIsOneStatement() {
        assertEquals(1, statements("select distinct c from Customer c join fetch c.orders", Customer.class));
    }

    @Test
    void batchSizeIsOnePlusCeilNOverBatch() {
        assertEquals(2, statements("select c from BatchedCustomer c", BatchedCustomer.class));
    }
}
