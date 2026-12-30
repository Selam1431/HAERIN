package org.yearup.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class RegistrationIntegrationTest extends RecipeMySqlTestBase
{
    @Autowired
    private MockMvc mockMvc;

    @AfterEach
    void removeCreatedAccounts()
    {
        jdbcTemplate.update("DELETE FROM profiles WHERE user_id > 2");
        jdbcTemplate.update("DELETE FROM users WHERE user_id > 2");
    }

    @Test
    void usernameOf50Characters_shouldRegisterAndLogIn() throws Exception
    {
        String username = "u".repeat(50);

        assertEquals(201, register(username, "secret"));
        assertAccounts(1);
        assertEquals(200, login(username, "secret"));
    }

    @Test
    void usernameOf51Characters_shouldBeRejected() throws Exception
    {
        assertEquals(400, register("u".repeat(51), "secret"));
        assertAccounts(0);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "   ", "\t\n"})
    void blankUsername_shouldBeRejected(String username) throws Exception
    {
        assertEquals(400, register(username, "secret"));
        assertAccounts(0);
    }

    // Usernames are stored exactly as typed, but MySQL compares them
    // without regard to case. Both behaviors must stay the same.
    @Test
    void username_shouldKeepItsExistingNormalization() throws Exception
    {
        assertEquals(201, register(" Mixed Case ", "secret"));
        assertEquals(" Mixed Case ", jdbcTemplate.queryForObject(
                "SELECT username FROM users WHERE user_id > 2", String.class));

        assertEquals(200, login(" Mixed Case ", "secret"));
        assertEquals(401, login("Mixed Case", "secret"));
        assertEquals(400, register(" mixed case ", "secret"));
        assertAccounts(1);
    }

    // BCrypt accepts at most 72 bytes.
    @Test
    void passwordLimit_shouldBe72Bytes() throws Exception
    {
        assertEquals(400, register("toolong", "p".repeat(73)));
        assertEquals(400, register("toolong", "é".repeat(37)));
        assertAccounts(0);

        assertEquals(201, register("longest", "p".repeat(72)));
        assertEquals(200, login("longest", "p".repeat(72)));
    }

    @Test
    void profileFailure_shouldNotLeaveAUserBehind() throws Exception
    {
        // New profiles start with an empty first name, so this rejects them.
        jdbcTemplate.execute("ALTER TABLE profiles ADD CONSTRAINT "
                + "ck_test_profile CHECK (first_name <> '')");

        try
        {
            assertThrows(Exception.class, () -> register("partial", "secret"));
            assertAccounts(0);
        }
        finally
        {
            jdbcTemplate.execute(
                    "ALTER TABLE profiles DROP CHECK ck_test_profile");
        }
    }

    @Test
    void simultaneousRegistrations_shouldCreateOneAccount() throws Exception
    {
        int requests = 6;
        CyclicBarrier start = new CyclicBarrier(requests);
        ExecutorService executor = Executors.newFixedThreadPool(requests);

        try
        {
            List<Future<Integer>> results = new ArrayList<>();

            for (int i = 0; i < requests; i++)
            {
                results.add(executor.submit(() ->
                {
                    start.await(10, TimeUnit.SECONDS);
                    return register("popular", "secret");
                }));
            }

            List<Integer> statuses = new ArrayList<>();

            for (Future<Integer> result : results)
            {
                statuses.add(result.get(30, TimeUnit.SECONDS));
            }

            statuses.sort(null);
            assertEquals(List.of(201, 400, 400, 400, 400, 400), statuses);
            assertAccounts(1);
        }
        finally
        {
            executor.shutdownNow();
        }
    }

    private void assertAccounts(int expected)
    {
        for (String table : List.of("users", "profiles"))
        {
            assertEquals(expected, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM " + table + " WHERE user_id > 2",
                    Integer.class), table);
        }
    }

    private int register(String username, String password) throws Exception
    {
        Map<String, String> body = new HashMap<>();
        body.put("username", username);
        body.put("password", password);
        body.put("confirmPassword", password);

        return send("/register", body);
    }

    private int login(String username, String password) throws Exception
    {
        return send("/login",
                Map.of("username", username, "password", password));
    }

    private int send(String uri, Map<String, String> body) throws Exception
    {
        return mockMvc.perform(post(uri)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JsonMapper.shared().writeValueAsString(body)))
                .andReturn().getResponse().getStatus();
    }
}
