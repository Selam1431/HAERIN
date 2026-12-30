package org.yearup.health;

import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;

/**
 * Checks the database with a time limit. Spring Boot's own check has none, so
 * it hangs when a connection is open but the database no longer answers.
 * The bean name "dbHealthIndicator" replaces that check.
 */
@Component("dbHealthIndicator")
public class DatabaseHealthIndicator extends AbstractHealthIndicator
{
    private static final int TIMEOUT_SECONDS = 2;

    private final DataSource dataSource;

    public DatabaseHealthIndicator(DataSource dataSource)
    {
        super("Database health check failed");
        this.dataSource = dataSource;
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) throws Exception
    {
        try (Connection connection = dataSource.getConnection())
        {
            builder.status(connection.isValid(TIMEOUT_SECONDS)
                    ? Status.UP
                    : Status.DOWN);
        }
    }
}
