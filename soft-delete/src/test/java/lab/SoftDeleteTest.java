package lab;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.persistence.*;
import java.util.function.Consumer;
import org.hibernate.SessionFactory;
import org.hibernate.annotations.SoftDelete;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class SoftDeleteTest {
    @Entity(name = "Customer")
    @SoftDelete(columnName = "deleted") // DELETE becomes UPDATE ... SET deleted = true; reads add WHERE deleted = false
    static class Customer {
        @Id Long id;
        String name;
        protected Customer() {}
        Customer(Long id, String name) { this.id = id; this.name = name; }
    }

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:16.6-alpine");
    static SessionFactory sf;

    @BeforeAll
    static void boot() {
        sf = new Configuration().addAnnotatedClass(Customer.class)
                .setProperty("hibernate.connection.url", pg.getJdbcUrl())
                .setProperty("hibernate.connection.username", pg.getUsername())
                .setProperty("hibernate.connection.password", pg.getPassword())
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .buildSessionFactory();
    }

    @AfterAll
    static void close() { sf.close(); }

    static void tx(Consumer<EntityManager> work) {
        try (EntityManager em = sf.createEntityManager()) {
            em.getTransaction().begin();
            work.accept(em);
            em.getTransaction().commit();
        }
    }

    @Test
    void removeHidesTheRowButKeepsIt() {
        tx(em -> { em.persist(new Customer(1L, "ada")); em.persist(new Customer(2L, "bob")); });
        tx(em -> em.remove(em.find(Customer.class, 1L)));

        tx(em -> {
            assertNull(em.find(Customer.class, 1L)); // invisible to find
            assertEquals(1, em.createQuery("select c from Customer c", Customer.class).getResultList().size()); // and to queries
            // ...but the row is still in the table, flagged
            Object flagged = em.createNativeQuery("select count(*) from Customer where deleted = true").getSingleResult();
            assertEquals(1L, ((Number) flagged).longValue());
        });
    }

    @Test
    void uniqueConstraintsStillSeeDeletedRows() {
        // classic gotcha: a unique column keeps blocking re-use of a soft-deleted value
        tx(em -> em.createNativeQuery("create table if not exists email(addr text unique, deleted boolean default false)").executeUpdate());
        tx(em -> em.createNativeQuery("insert into email(addr, deleted) values ('a@x', true)").executeUpdate());
        assertThrows(PersistenceException.class,
                () -> tx(em -> em.createNativeQuery("insert into email(addr) values ('a@x')").executeUpdate()));
    }
}
