package org.yearup.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("haerin.ai")
public record AiProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("http://localhost:8000") String baseUrl,
        @DefaultValue("1s") Duration connectTimeout,
        @DefaultValue("30s") Duration readTimeout,
        // Recipe search uses a small, fast model, so it has its own switch.
        @DefaultValue("false") boolean searchEnabled,
        @DefaultValue("5s") Duration searchTimeout,
        // Runs in the background. Nobody waits for it.
        @DefaultValue("5m") Duration indexTimeout
)
{
}
