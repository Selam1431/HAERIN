package org.yearup.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.yaml.snakeyaml.Yaml;
import org.yearup.security.jwt.TokenProvider;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Compares openapi.yaml with the running application, so that the
 * documentation cannot drift from the code unnoticed.
 */
@SuppressWarnings("unchecked")
class OpenApiContractTest extends RecipeMySqlTestBase
{
    private static final Path ROOT_FILE = Path.of("openapi.yaml");
    private static final Path SERVED_FILE =
            Path.of("src/main/resources/static/openapi.yaml");

    private static final JsonMapper JSON = JsonMapper.shared();

    private static final String PRODUCT = """
            {"name": "Contract Product", "price": 1.50, "categoryId": %d}""";
    private static final String PROFILE = """
            {"firstName": "A", "lastName": "B", "phone": "", "email": "",
             "address": "1 Main St", "city": "Dallas", "state": "TX",
             "zip": "75001"}""";

    private static String text;
    private static Map<String, Map<String, Object>> paths;
    private static Map<String, Map<String, Object>> schemas;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenProvider tokenProvider;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @BeforeAll
    static void readSpecification() throws Exception
    {
        text = Files.readString(ROOT_FILE);
        Map<String, Object> document = new Yaml().load(text);
        paths = (Map<String, Map<String, Object>>) document.get("paths");
        schemas = (Map<String, Map<String, Object>>)
                ((Map<String, Object>) document.get("components"))
                        .get("schemas");
    }

    // Remove what the requests below created in the shared container.
    @AfterEach
    void deleteCreatedRows()
    {
        jdbcTemplate.update("DELETE FROM shopping_cart");
        jdbcTemplate.update("DELETE FROM profiles WHERE user_id > 2");
        jdbcTemplate.update("DELETE FROM users WHERE user_id > 2");
        jdbcTemplate.update("DELETE FROM products WHERE product_id > 103");
        jdbcTemplate.update("DELETE FROM categories WHERE category_id > 3");
    }

    // ==========================================
    // THE DOCUMENT ITSELF
    // ==========================================

    @Test
    void bothFiles_shouldBeIdentical() throws Exception
    {
        assertArrayEquals(Files.readAllBytes(ROOT_FILE),
                Files.readAllBytes(SERVED_FILE));
    }

    @Test
    void schemaReferences_shouldAllResolveAndAllBeUsed()
    {
        Set<String> references = new TreeSet<>();
        Pattern.compile("#/components/schemas/(\\w+)").matcher(text)
                .results().forEach(match -> references.add(match.group(1)));

        assertEquals(new TreeSet<>(schemas.keySet()), references);
    }

    @Test
    void operations_shouldMatchTheControllersExactly()
    {
        Set<String> implemented = new TreeSet<>();
        handlerMapping.getHandlerMethods().forEach((mapping, method) ->
        {
            if (method.getBeanType().getPackageName().startsWith("org.yearup"))
            {
                mapping.getMethodsCondition().getMethods().forEach(verb ->
                        mapping.getPatternValues().forEach(path ->
                                implemented.add(verb + " " + path)));
            }
        });

        Set<String> documented = new TreeSet<>();
        paths.forEach((path, operations) -> operations.keySet().forEach(
                verb -> documented.add(verb.toUpperCase() + " " + path)));

        // Provided by Spring Boot Actuator rather than by a controller
        assertTrue(documented.remove("GET /actuator/health"));
        assertEquals(implemented, documented);
    }

    // ==========================================
    // DOCUMENTED BEHAVIOR
    // ==========================================

    @Test
    void securedOperations_shouldBeExactlyThoseThatReject_anonymousUsers()
            throws Exception
    {
        for (var path : paths.entrySet())
        {
            for (var operation : path.getValue().entrySet())
            {
                Object security = ((Map<String, Object>) operation.getValue())
                        .get("security");
                boolean secured = security instanceof List<?> list
                        && !list.isEmpty();
                String uri = path.getKey().replaceAll("\\{\\w+}", "1");
                HttpMethod method =
                        HttpMethod.valueOf(operation.getKey().toUpperCase());

                // Valid bodies: validation runs before the role check.
                int status = send(method, uri, null, validBody(uri));

                // Login itself answers 401 for wrong credentials.
                if (!uri.equals("/login"))
                {
                    assertEquals(secured, status == 401, method + " " + uri);
                }
            }
        }
    }

    @Test
    void authentication_shouldMatchTheDocumentation() throws Exception
    {
        String account = """
                {"username": "contractuser", "password": "secret",
                 "confirmPassword": "%s", "role": "ROLE_ADMIN"}""";

        JsonNode user = check("POST", "/register", "/register", null,
                account.formatted("secret"), 201);
        // The requested administrator role is ignored.
        assertEquals("ROLE_USER",
                user.get("authorities").get(0).get("name").asString());

        check("POST", "/register", "/register", null,
                account.formatted("secret"), 400);
        check("POST", "/register", "/register", null,
                account.formatted("different"), 400);
        check("POST", "/register", "/register", null, "{}", 400);
        check("POST", "/register", "/register", null,
                account.formatted("secret").replace(
                        "contractuser", "u".repeat(51)), 400);

        check("POST", "/login", "/login", null, """
                {"username": "contractuser", "password": "secret"}""", 200);
        check("POST", "/login", "/login", null, """
                {"username": "contractuser", "password": "wrong"}""", 401);
        check("POST", "/login", "/login", null, "{}", 401);
        check("POST", "/login", "/login", null, "{", 400);
    }

    @Test
    void products_shouldMatchTheDocumentation() throws Exception
    {
        check("GET", "/products", "/products?subCategory=fruit", null, null, 200);
        check("GET", "/products", "/products?cat=abc", null, null, 400);
        check("GET", "/products/{id}", "/products/1", null, null, 200);
        check("GET", "/products/{id}", "/products/abc", null, null, 400);
        check("GET", "/products/{id}", "/products/9999", null, null, 404);

        int id = check("POST", "/products", "/products", "ADMIN",
                PRODUCT.formatted(1), 201).get("productId").asInt();
        check("POST", "/products", "/products", "ADMIN", "{}", 400);
        check("POST", "/products", "/products", "ADMIN",
                PRODUCT.formatted(9999), 400);
        check("POST", "/products", "/products", "USER",
                PRODUCT.formatted(1), 403);

        String template = "/products/{id}";
        check("PUT", template, "/products/" + id, "ADMIN",
                PRODUCT.formatted(2), 200);
        check("PUT", template, "/products/" + id, "ADMIN", "{}", 400);
        check("PUT", template, "/products/" + id, "USER",
                PRODUCT.formatted(2), 403);
        check("PUT", template, "/products/9999", "ADMIN",
                PRODUCT.formatted(2), 404);
        check("DELETE", template, "/products/" + id, "USER", null, 403);
        check("DELETE", template, "/products/" + id, "ADMIN", null, 204);
        check("DELETE", template, "/products/" + id, "ADMIN", null, 404);
        check("DELETE", template, "/products/abc", "ADMIN", null, 400);
        // Product 1 belongs to a recipe ingredient in the seed data.
        assertNotNull(check("DELETE", template, "/products/1", "ADMIN",
                null, 409));
    }

    @Test
    void categories_shouldMatchTheDocumentation() throws Exception
    {
        String category = "{\"name\": \"Contract Category\"}";
        String template = "/categories/{id}";

        check("GET", "/categories", "/categories", null, null, 200);
        check("GET", template, "/categories/1", null, null, 200);
        check("GET", template, "/categories/abc", null, null, 400);
        check("GET", template, "/categories/9999", null, null, 404);

        String products = "/categories/{categoryId}/products";
        check("GET", products, "/categories/1/products", null, null, 200);
        check("GET", products, "/categories/abc/products", null, null, 400);
        check("GET", products, "/categories/9999/products", null, null, 404);

        int id = check("POST", "/categories", "/categories", "ADMIN",
                category, 201).get("categoryId").asInt();
        check("POST", "/categories", "/categories", "ADMIN", "{}", 400);
        check("POST", "/categories", "/categories", "USER", category, 403);
        check("PUT", template, "/categories/" + id, "ADMIN", category, 200);
        check("PUT", template, "/categories/" + id, "ADMIN", "{}", 400);
        check("PUT", template, "/categories/" + id, "USER", category, 403);
        check("PUT", template, "/categories/9999", "ADMIN", category, 404);
        check("DELETE", template, "/categories/" + id, "USER", null, 403);
        check("DELETE", template, "/categories/" + id, "ADMIN", null, 204);
        check("DELETE", template, "/categories/9999", "ADMIN", null, 404);
        check("DELETE", template, "/categories/abc", "ADMIN", null, 400);
        check("DELETE", template, "/categories/1", "ADMIN", null, 409);
    }

    @Test
    void profileCartAndOrders_shouldMatchTheDocumentation() throws Exception
    {
        check("GET", "/profile", "/profile", "USER", null, 200);
        check("PUT", "/profile", "/profile", "USER", PROFILE, 200);
        check("PUT", "/profile", "/profile", "USER", "{}", 400);

        String item = "/cart/products/{productId}";
        check("POST", "/orders", "/orders", "USER", null, 400);
        check("POST", item, "/cart/products/1", "USER", null, 201);
        check("POST", item, "/cart/products/abc", "USER", null, 400);
        check("POST", item, "/cart/products/9999", "USER", null, 404);
        check("GET", "/cart", "/cart", "USER", null, 200);
        check("PUT", item, "/cart/products/1", "USER",
                "{\"quantity\": 2}", 200);
        check("PUT", item, "/cart/products/1", "USER",
                "{\"quantity\": 0}", 400);
        check("PUT", item, "/cart/products/2", "USER",
                "{\"quantity\": 1}", 404);
        check("PUT", item, "/cart/products/1", "USER",
                "{\"quantity\": 9999}", 409);
        jdbcTemplate.update("UPDATE products SET stock = 2 WHERE product_id = 1");
        check("POST", item, "/cart/products/1", "USER", null, 409);
        String order = "/orders/{orderId}";
        check("GET", "/orders", "/orders", "USER", null, 200);
        int orderId = check("POST", "/orders", "/orders", "USER", null, 201)
                .get("orderId").asInt();
        assertEquals(1, check("GET", "/orders", "/orders", "USER",
                null, 200).size());
        check("GET", "/orders", "/orders?page=0&size=50", "USER", null, 200);
        check("GET", "/orders", "/orders?size=51", "USER", null, 400);
        check("GET", order, "/orders/" + orderId, "USER", null, 200);
        check("GET", order, "/orders/abc", "USER", null, 400);
        check("GET", order, "/orders/999999", "USER", null, 404);

        check("POST", item, "/cart/products/3", "USER", null, 201);
        check("DELETE", item, "/cart/products/3", "USER", null, 200);
        check("DELETE", item, "/cart/products/3", "USER", null, 404);
        check("DELETE", item, "/cart/products/abc", "USER", null, 400);
        check("DELETE", "/cart", "/cart", "USER", null, 200);

        check("POST", item, "/cart/products/2", "USER", null, 201);
        jdbcTemplate.update("UPDATE products SET stock = 0 WHERE product_id = 2");
        check("POST", "/orders", "/orders", "USER", null, 409);
    }

    @Test
    void countriesAndRecipes_shouldMatchTheDocumentation() throws Exception
    {
        check("GET", "/countries", "/countries", null, null, 200);
        check("GET", "/countries/{id}", "/countries/1", null, null, 200);
        check("GET", "/countries/{id}", "/countries/0", null, null, 400);
        check("GET", "/countries/{id}", "/countries/9999", null, null, 404);

        String byCountry = "/countries/{id}/recipes";
        check("GET", byCountry, "/countries/1/recipes", null, null, 200);
        check("GET", byCountry, "/countries/1/recipes?size=51", null, null, 400);
        check("GET", byCountry, "/countries/9999/recipes", null, null, 404);
        check("GET", "/recipes", "/recipes", null, null, 200);
        check("GET", "/recipes", "/recipes?sort=story", null, null, 400);

        for (String suffix : List.of("", "/ingredients", "/steps",
                "/substitutions"))
        {
            String template = "/recipes/{id}" + suffix;
            check("GET", template, "/recipes/1" + suffix, null, null, 200);
            check("GET", template, "/recipes/0" + suffix, null, null, 400);
            check("GET", template, "/recipes/9999" + suffix, null, null, 404);
        }

        String shop = "/cart/recipes/{id}";
        // Six servings also fill the skipped-ingredient lists.
        check("POST", shop, "/cart/recipes/101", "USER",
                "{\"servings\": 6}", 201);
        check("POST", shop, "/cart/recipes/101", "USER",
                "{\"servings\": 0}", 400);
        check("POST", shop, "/cart/recipes/9999", "USER", null, 404);
        jdbcTemplate.update("UPDATE products SET stock = 0 WHERE product_id = 10");
        check("POST", shop, "/cart/recipes/101", "USER", null, 409);
    }

    @Test
    void smartCart_shouldMatchTheDocumentation() throws Exception
    {
        String list = "/cart/recommendations";
        String single = "/cart/recommendations/{recipeId}";
        String explain = single + "/explanation";
        String missing = "/cart/recipes/{recipeId}/missing";

        check("GET", list, list, "USER", null, 200);
        jdbcTemplate.update("INSERT INTO shopping_cart "
                + "(user_id, product_id, quantity) VALUES (1, 24, 1)");
        check("GET", list, list, "USER", null, 200);
        check("GET", list, list + "?limit=21", "USER", null, 400);

        // Bibimbap has READY media in the fixtures.
        String fingerprint = check("GET", single, list + "/1", "USER", null, 200)
                .get("recommendation").get("quoteFingerprint").asString();
        check("GET", single, list + "/0", "USER", null, 400);
        check("GET", single, list + "/9999", "USER", null, 404);
        check("POST", explain, list + "/1/explanation", "USER", null, 200);
        check("POST", explain, list + "/1/explanation", "USER",
                "{\"servings\": 0}", 400);
        check("POST", explain, list + "/9999/explanation", "USER", null, 404);

        String body = "{\"quoteFingerprint\": \"%s\"}";
        check("POST", missing, "/cart/recipes/1/missing", "USER",
                body.formatted("0".repeat(64)), 409);
        check("POST", missing, "/cart/recipes/1/missing", "USER",
                body.formatted(fingerprint), 201);
        check("POST", missing, "/cart/recipes/1/missing", "USER",
                body.formatted(fingerprint), 200);
        check("POST", missing, "/cart/recipes/1/missing", "USER", "{}", 400);
        check("POST", missing, "/cart/recipes/9999/missing", "USER",
                body.formatted(fingerprint), 404);

        // An ingredient that is not sold fills the unavailable list.
        String feast = check("GET", single, list + "/101", "USER", null, 200)
                .get("recommendation").get("quoteFingerprint").asString();
        check("POST", missing, "/cart/recipes/101/missing", "USER",
                body.formatted(feast), 201);
    }

    @Test
    void chef_shouldMatchTheDocumentation() throws Exception
    {
        String chef = "/chef/discover";
        String message = "{\"message\": \"%s\"}";

        for (String text : List.of("Korean food", "I have eggs, cozy dinner",
                "Italian under $1", "no kiwi", "use my cart", "hello"))
        {
            check("POST", chef, chef, "USER", message.formatted(text), 200);
        }

        check("POST", chef, chef, "USER", "{\"unknown\": 1}", 400);
        check("POST", chef, chef, "USER",
                message.formatted("a".repeat(301)), 400);
        check("POST", chef, chef, "USER",
                message.formatted("a".repeat(33_000)), 413);
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private String responseBody;

    // Sends the request, then checks that its status is documented and that
    // the response has exactly the documented fields.
    private JsonNode check(String method, String template, String uri,
                           String role, String body, int expected)
            throws Exception
    {
        String label = method + " " + uri;

        assertEquals(expected,
                send(HttpMethod.valueOf(method), uri, role, body), label);

        Map<String, Object> operation = (Map<String, Object>)
                paths.get(template).get(method.toLowerCase());
        Map<String, Object> response = (Map<String, Object>)
                ((Map<String, Object>) operation.get("responses"))
                        .get(String.valueOf(expected));

        assertNotNull(response, label + " does not document " + expected);

        // MockMvc does not render Spring's default error page.
        if (responseBody.isEmpty())
        {
            assertTrue(expected == 204 || expected >= 400, label);
            return null;
        }

        JsonNode json = JSON.readTree(responseBody);
        Map<String, Object> content =
                (Map<String, Object>) response.get("content");
        Map<String, Object> media =
                (Map<String, Object>) content.get("application/json");
        assertFields(json, (Map<String, Object>) media.get("schema"), label);

        return json;
    }

    private int send(HttpMethod method, String uri, String role, String body)
            throws Exception
    {
        var request = request(method, uri);

        if (role != null)
        {
            request.header("Authorization", "Bearer "
                    + tokenProvider.createToken(
                    new UsernamePasswordAuthenticationToken("customer1", null,
                            List.of(new SimpleGrantedAuthority(
                                    "ROLE_" + role))), false));
        }

        if (body != null)
        {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }

        var response = mockMvc.perform(request).andReturn().getResponse();
        responseBody = response.getContentAsString(StandardCharsets.UTF_8);

        return response.getStatus();
    }

    private String validBody(String uri)
    {
        return switch (uri)
        {
            case "/products", "/products/1" -> PRODUCT.formatted(1);
            case "/categories", "/categories/1" -> "{\"name\": \"Name\"}";
            case "/cart/products/1" -> "{\"quantity\": 1}";
            case "/profile" -> PROFILE;
            case "/register", "/login", "/chef/discover" -> "{}";
            case "/cart/recipes/1/missing" ->
                    "{\"quoteFingerprint\": \"" + "0".repeat(64) + "\"}";
            default -> null;
        };
    }

    private void assertFields(
            JsonNode json, Map<String, Object> schema, String path)
    {
        if (json.isNull())
        {
            return;
        }

        if (schema.get("$ref") instanceof String reference)
        {
            assertFields(json, schemas.get(reference.substring(
                    reference.lastIndexOf('/') + 1)), path);
        }
        else if (json.isArray())
        {
            assertEquals("array", schema.get("type"), path);
            json.forEach(item -> assertFields(item,
                    (Map<String, Object>) schema.get("items"), path + "[]"));
        }
        else if (schema.get("additionalProperties") instanceof Map<?, ?> values)
        {
            json.forEach(value -> assertFields(value,
                    (Map<String, Object>) values, path + "{}"));
        }
        else if (json.isObject())
        {
            Map<String, Object> properties = propertiesOf(schema);
            assertEquals(new TreeSet<>(properties.keySet()),
                    new TreeSet<>(json.propertyNames()), path);
            properties.forEach((name, property) -> assertFields(json.get(name),
                    (Map<String, Object>) property, path + "." + name));
        }
        else
        {
            String type = json.isString() ? "string"
                    : json.isBoolean() ? "boolean" : "number";
            Object documented = schema.get("type");
            assertEquals(type, "integer".equals(documented)
                    ? "number" : documented, path);
        }
    }

    private Map<String, Object> propertiesOf(Map<String, Object> schema)
    {
        if (schema.get("$ref") instanceof String reference)
        {
            return propertiesOf(schemas.get(reference.substring(
                    reference.lastIndexOf('/') + 1)));
        }

        Map<String, Object> properties = new HashMap<>();

        if (schema.get("allOf") instanceof List<?> parts)
        {
            parts.forEach(part -> properties.putAll(
                    propertiesOf((Map<String, Object>) part)));
        }

        if (schema.get("properties") instanceof Map<?, ?> own)
        {
            properties.putAll((Map<String, Object>) own);
        }

        return properties;
    }
}
