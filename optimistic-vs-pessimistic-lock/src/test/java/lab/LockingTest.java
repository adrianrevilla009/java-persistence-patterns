package lab;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.persistence.*;
import java.util.Map;
import java.util.function.Consumer;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class LockingTest {
    @Entity(name = "Account")
    static class Account {
        @Id Long id;
        long balance;
        @Version long version; // optimistic lock column
        protected Account() {}
        Account(Long id, long balance) { this.id = id; this.balance = balance; }
    }

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:16.6-alpine");
    static SessionFactory sf;

    @BeforeAll
    static void boot() {
        sf = new Configuration().addAnnotatedClass(Account.class)
                .setProperty("hibernate.connection.url", pg.getJdbcUrl())
                .setProperty("hibernate.connection.username", pg.getUsername())
                .setProperty("hibernate.connection.password", pg.getPassword())
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .buildSessionFactory();
    }

    @AfterAll
    static void close() { sf.close(); }

    @BeforeEach
    void seed() {
        tx(em -> { em.createQuery("delete from Account").executeUpdate(); em.persist(new Account(1L, 100)); });
    }

    static void tx(Consumer<EntityManager> work) {
        try (EntityManager em = sf.createEntityManager()) {
            em.getTransaction().begin();
            try { work.accept(em); em.getTransaction().commit(); }
            catch (RuntimeException e) { if (em.getTransaction().isActive()) em.getTransaction().rollback(); throw e; }
        }
    }

    @Test
    void optimisticConflictThenRetry() {
        try (EntityManager a = sf.createEntityManager(); EntityManager b = sf.createEntityManager()) {
            a.getTransaction().begin(); b.getTransaction().begin();
            a.find(Account.class, 1L).balance += 10;
            b.find(Account.class, 1L).balance += 20; // both read version 0
            a.getTransaction().commit();
            // stale version => UPDATE ... WHERE version=0 touches 0 rows: lost update prevented
            assertThrows(OptimisticLockException.class, () -> b.getTransaction().commit());
        }
        // the standard answer: reload and retry the whole unit of work
        for (int attempt = 1; attempt <= 3; attempt++) {
            try { tx(em -> em.find(Account.class, 1L).balance += 20); break; }
            catch (RuntimeException e) { if (attempt == 3) throw e; }
        }
        tx(em -> assertEquals(130, em.find(Account.class, 1L).balance));
    }

    @Test
    void pessimisticWriteBlocksSecondWriter() {
        try (EntityManager a = sf.createEntityManager(); EntityManager b = sf.createEntityManager()) {
            a.getTransaction().begin();
            a.find(Account.class, 1L, LockModeType.PESSIMISTIC_WRITE); // SELECT ... FOR UPDATE
            b.getTransaction().begin();
            // timeout 0 => NOWAIT: fail fast instead of waiting
            assertThrows(PersistenceException.class,
                    () -> b.find(Account.class, 1L, LockModeType.PESSIMISTIC_WRITE, Map.of("jakarta.persistence.lock.timeout", 0)));
            b.getTransaction().rollback();
            a.getTransaction().commit(); // lock released
        }
        tx(em -> em.find(Account.class, 1L, LockModeType.PESSIMISTIC_WRITE).balance += 5); // retry succeeds
        tx(em -> assertEquals(105, em.find(Account.class, 1L).balance));
    }
}
