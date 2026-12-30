package org.yearup.config;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Uses its own database and context, because it closes the connection pool.
@DirtiesContext
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:outage;MODE=MySQL",
        "spring.jpa.hibernate.ddl-auto=create"
})
class DatabaseOutageHealthTest extends RealConfigurationTestBase
{
    @Autowired
    private HikariDataSource dataSource;

    @Test
    void health_shouldReturn503WithoutDetails_whenDatabaseIsUnavailable()
            throws Exception
    {
        dataSource.close();

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string("{\"status\":\"DOWN\"}"));
    }
}
