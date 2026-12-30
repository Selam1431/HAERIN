package org.yearup.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Loads the application.properties that ships with the application. Other
 * tests see src/test/resources/application.properties, which replaces it.
 * Only the database and the JWT secret are swapped for test values.
 */
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "spring.config.location=file:src/main/resources/application.properties",
        "spring.datasource.url=jdbc:h2:mem:real_config;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=="
})
abstract class RealConfigurationTestBase
{
    static final String[] API_DOCS_URLS = {
            "/openapi.yaml",
            "/swagger-ui.html",
            "/swagger-ui/index.html",
            "/webjars/swagger-ui/index.html",
            "/v3/api-docs",
            "/v3/api-docs.yaml",
            "/v3/api-docs/swagger-config"
    };

    @Autowired
    MockMvc mockMvc;

    int statusOf(String url) throws Exception
    {
        return mockMvc.perform(get(url)).andReturn().getResponse().getStatus();
    }
}
