package org.yearup.config;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.*;

@TestPropertySource(properties = "API_DOCS_ENABLED=true")
class DevelopmentApiDocsTest extends RealConfigurationTestBase
{
    @Test
    void apiDocs_shouldBeAvailable() throws Exception
    {
        for (String url : API_DOCS_URLS)
        {
            // /swagger-ui.html redirects to the UI.
            assertEquals(url.equals("/swagger-ui.html") ? 302 : 200,
                    statusOf(url), url);
        }
    }

    @Test
    void actuator_shouldStayRestricted() throws Exception
    {
        assertEquals(200, statusOf("/actuator/health"));
        assertEquals(401, statusOf("/actuator/env"));
    }
}
