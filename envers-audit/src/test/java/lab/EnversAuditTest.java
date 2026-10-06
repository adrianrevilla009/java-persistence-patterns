package lab;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.persistence.*;
import java.util.List;
import java.util.function.Consumer;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.envers.Audited;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.RevisionType;
import org.hibernate.envers.query.AuditEntity;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class EnversAuditTest {
    @Entity(name = "Order")
    @Table(name = "orders")
    @Audited
    static class Order {
        @Id Long id;
        String status;
        protected Order() {}
        Order(Long id, String status) { this.id = id; this.status = status; }
    }

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:16.6-alpine");
    static SessionFactory sf;

    @BeforeAll
    static void boot() {
        sf = new Configuration().addAnnotatedClass(Order.class)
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
    void everyChangeIsAVersionedRow() {
        tx(em -> em.persist(new Order(1L, "NEW")));
        tx(em -> em.find(Order.class, 1L).status = "PAID");
        tx(em -> em.remove(em.find(Order.class, 1L)));

        try (EntityManager em = sf.createEntityManager()) {
            var reader = AuditReaderFactory.get(em);
            List<Number> revs = reader.getRevisions(Order.class, 1L);
            assertEquals(3, revs.size()); // ADD, MOD, DEL

            assertEquals("NEW", reader.find(Order.class, 1L, revs.get(0)).status); // time travel
            assertEquals("PAID", reader.find(Order.class, 1L, revs.get(1)).status);
            assertNull(reader.find(Order.class, 1L, revs.get(2))); // deleted at that revision

            List<Object[]> rows = reader.createQuery().forRevisionsOfEntity(Order.class, false, true)
                    .add(AuditEntity.id().eq(1L)).getResultList();
            assertEquals(List.of(RevisionType.ADD, RevisionType.MOD, RevisionType.DEL),
                    rows.stream().map(r -> (RevisionType) r[2]).toList());
        }
    }
}
