package org.yearup.config;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.mysql.MySQLContainer;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Uses the shipped JDBC and pool settings against a disposable MySQL
 * container. Pausing the container keeps its connections open but silent,
 * which is the case that hangs without timeouts.
 */
@DirtiesContext
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "spring.config.location=file:src/main/resources/application.properties",
        "spring.jpa.hibernate.ddl-auto=create",
        "spring.jpa.show-sql=false",
        "management.endpoint.health.cache.time-to-live=0ms",
        "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=="
})
class MySqlOutageHealthTest
{
    // The Docker health check gives up after 10 seconds.
    private static final Duration PROMPT = Duration.ofSeconds(8);

    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry)
    {
        MYSQL.start();
        registry.add("DB_HOST", MYSQL::getHost);
        registry.add("DB_PORT", () -> MYSQL.getMappedPort(3306));
        registry.add("DB_NAME", MYSQL::getDatabaseName);
        registry.add("DB_USERNAME", MYSQL::getUsername);
        registry.add("DB_PASSWORD", MYSQL::getPassword);
    }

    @AfterAll
    static void stopDatabase()
    {
        MYSQL.stop();
    }

    @Test
    void health_shouldFailPromptlyAndRecover() throws Exception
    {
        assertEquals(200, health().getStatus());

        var docker = MYSQL.getDockerClient();
        docker.pauseContainerCmd(MYSQL.getContainerId()).exec();

        try
        {
            for (int check = 0; check < 3; check++)
            {
                // HikariCP trusts connections used in the last 500 ms, so
                // the first check tests the query limit and the later ones
                // test the pool limits.
                Thread.sleep(check == 0 ? 0 : 1000);

                long start = System.nanoTime();
                MockHttpServletResponse response = health();
                Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

                System.out.println("Outage check took " + elapsed);
                assertEquals(503, response.getStatus());
                assertEquals("{\"status\":\"DOWN\"}",
                        response.getContentAsString());
                assertTrue(elapsed.compareTo(PROMPT) < 0,
                        "Took " + elapsed);
            }
        }
        finally
        {
            docker.unpauseContainerCmd(MYSQL.getContainerId()).exec();
        }

        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();

        while (health().getStatus() != 200)
        {
            assertTrue(System.nanoTime() < deadline, "Did not recover");
            Thread.sleep(500);
        }

        assertEquals(200, mockMvc.perform(get("/products"))
                .andReturn().getResponse().getStatus());
    }

    private MockHttpServletResponse health() throws Exception
    {
        return mockMvc.perform(get("/actuator/health"))
                .andReturn().getResponse();
    }
}
