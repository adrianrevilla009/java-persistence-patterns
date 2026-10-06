package lab;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.persistence.*;
import org.hibernate.SessionFactory;
import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class SecondLevelCacheTest {
    @Entity(name = "Product")
    @Cacheable
    @Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
    static class Product {
        @Id Long id;
        String name;
        protected Product() {}
        Product(Long id, String name) { this.id = id; this.name = name; }
    }

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:16.6-alpine");
    static SessionFactory sf;

    @BeforeAll
    static void boot() {
        sf = new Configuration().addAnnotatedClass(Product.class)
                .setProperty("hibernate.connection.url", pg.getJdbcUrl())
                .setProperty("hibernate.connection.username", pg.getUsername())
                .setProperty("hibernate.connection.password", pg.getPassword())
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.generate_statistics", "true")
                .setProperty("hibernate.cache.use_second_level_cache", "true")
                .setProperty("hibernate.cache.region.factory_class", "jcache")
                .setProperty("hibernate.javax.cache.provider", "org.ehcache.jsr107.EhcacheCachingProvider")
                .setProperty("hibernate.javax.cache.missing_cache_strategy", "create")
                .buildSessionFactory();
        try (EntityManager em = sf.createEntityManager()) {
            em.getTransaction().begin();
            em.persist(new Product(1L, "pen"));
            em.getTransaction().commit();
        }
    }

    @AfterAll
    static void close() { sf.close(); }

    /** Loads the product in a brand-new session (so the first-level cache is empty). */
    void load() {
        try (EntityManager em = sf.createEntityManager()) {
            assertEquals("pen", em.find(Product.class, 1L).name);
        }
    }

    @Test
    void missThenHitThenMissAfterEvict() {
        sf.getCache().evictAllRegions();
        sf.getStatistics().clear();

        load(); // cold: miss, SQL, then put
        assertEquals(1, sf.getStatistics().getSecondLevelCacheMissCount());
        assertEquals(1, sf.getStatistics().getPrepareStatementCount());

        load(); // warm: served from L2, no SQL
        assertEquals(1, sf.getStatistics().getSecondLevelCacheHitCount());
        assertEquals(1, sf.getStatistics().getPrepareStatementCount());

        sf.getCache().evict(Product.class, 1L);
        load(); // evicted: miss and SQL again
        assertEquals(2, sf.getStatistics().getSecondLevelCacheMissCount());
        assertEquals(2, sf.getStatistics().getPrepareStatementCount());
    }
}
