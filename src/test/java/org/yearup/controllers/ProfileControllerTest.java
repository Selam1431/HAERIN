package org.yearup.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.Profile;
import org.yearup.models.User;
import org.yearup.models.dto.UpdateProfileDto;
import org.yearup.service.ProfileService;
import org.yearup.service.UserService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ProfileController.class)
@Import(ProfileControllerTest.TestSecurityConfig.class)
class ProfileControllerTest
{
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProfileService profileService;

    @MockitoBean
    private UserService userService;

    private User customer;
    private Profile profile;
    private Profile updatedProfile;

    // Security configuration for isolated controller tests
    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig
    {
        @Bean
        SecurityFilterChain securityFilterChain(
                HttpSecurity http) throws Exception
        {
            return http
                    .csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth ->
                            auth.anyRequest().permitAll())
                    .exceptionHandling(exceptions -> exceptions
                            .authenticationEntryPoint(
                                    (request, response, exception) ->
                                            response.setStatus(401))
                            .accessDeniedHandler(
                                    (request, response, exception) ->
                                            response.setStatus(403)))
                    .build();
        }
    }

    @BeforeEach
    void setUp()
    {
        customer = mock(User.class);

        profile = new Profile(
                1,
                "Alex",
                "Morgan",
                "2061234567",
                "alex@example.com",
                "123 Main Street",
                "Seattle",
                "WA",
                "98101"
        );

        updatedProfile = new Profile(
                1,
                "Alexander",
                "Johnson",
                "4251234567",
                "alexander@example.com",
                "456 Main Street",
                "Bellevue",
                "WA",
                "98004"
        );
    }

    // Reusable valid request body
    private String validProfileJson()
    {
        return """
                {
                    "firstName": "Alexander",
                    "lastName": "Johnson",
                    "phone": "4251234567",
                    "email": "alexander@example.com",
                    "address": "456 Main Street",
                    "city": "Bellevue",
                    "state": "WA",
                    "zip": "98004"
                }
                """;
    }

    // Reusable authenticated customer setup
    private void mockAuthenticatedCustomer()
    {
        when(customer.getId()).thenReturn(1);

        when(userService.getByUserName("customer1"))
                .thenReturn(customer);
    }

    // =====================================
    // GET /profile TESTS
    // =====================================

    // Test 1: Retrieve authenticated customer's profile
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldReturnAuthenticatedCustomersProfile()
            throws Exception
    {
        mockAuthenticatedCustomer();

        when(profileService.getByUserId(1))
                .thenReturn(profile);

        mockMvc.perform(get("/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.firstName").value("Alex"))
                .andExpect(jsonPath("$.lastName").value("Morgan"))
                .andExpect(jsonPath("$.phone").value("2061234567"))
                .andExpect(jsonPath("$.email")
                        .value("alex@example.com"))
                .andExpect(jsonPath("$.address")
                        .value("123 Main Street"))
                .andExpect(jsonPath("$.city").value("Seattle"))
                .andExpect(jsonPath("$.state").value("WA"))
                .andExpect(jsonPath("$.zip").value("98101"));

        verify(profileService).getByUserId(1);
    }

    // Test 2: Reject unauthenticated retrieval
    @Test
    void shouldRejectUnauthenticatedProfileRetrieval()
            throws Exception
    {
        mockMvc.perform(get("/profile"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(profileService);
        verifyNoInteractions(userService);
    }

    // Test 3: Return 404 when profile is missing
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldReturnNotFoundWhenProfileDoesNotExist()
            throws Exception
    {
        mockAuthenticatedCustomer();

        when(profileService.getByUserId(1))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Profile not found"
                ));

        mockMvc.perform(get("/profile"))
                .andExpect(status().isNotFound());
    }

    // Test 4: Authenticated identity no longer exists
    @Test
    @WithMockUser(username = "deletedcustomer", roles = "USER")
    void shouldRejectMissingAuthenticatedUser()
            throws Exception
    {
        when(userService.getByUserName("deletedcustomer"))
                .thenReturn(null);

        mockMvc.perform(get("/profile"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(profileService);
    }

    // Test 5: Prevent another customer's profile retrieval
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldIgnoreUserIdQueryParameter()
            throws Exception
    {
        mockAuthenticatedCustomer();

        when(profileService.getByUserId(1))
                .thenReturn(profile);

        mockMvc.perform(get("/profile")
                        .param("userId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1));

        verify(profileService).getByUserId(1);
        verify(profileService, never()).getByUserId(2);
    }

    // Test 6: Retrieve an empty profile
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldReturnEmptyProfile()
            throws Exception
    {
        mockAuthenticatedCustomer();

        Profile emptyProfile = new Profile();
        emptyProfile.setUserId(1);

        when(profileService.getByUserId(1))
                .thenReturn(emptyProfile);

        mockMvc.perform(get("/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.firstName").value(""))
                .andExpect(jsonPath("$.lastName").value(""))
                .andExpect(jsonPath("$.email").value(""))
                .andExpect(jsonPath("$.address").value(""));
    }

    // Test 7: Do not expose authentication information
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldNotExposeAuthenticationInformation()
            throws Exception
    {
        mockAuthenticatedCustomer();

        when(profileService.getByUserId(1))
                .thenReturn(profile);

        mockMvc.perform(get("/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.hashedPassword").doesNotExist())
                .andExpect(jsonPath("$.role").doesNotExist())
                .andExpect(jsonPath("$.authorities").doesNotExist());
    }

    // =====================================
    // PUT /profile TESTS
    // =====================================

    // Test 8: Successfully update a profile
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldUpdateAuthenticatedCustomersProfile()
            throws Exception
    {
        mockAuthenticatedCustomer();

        when(profileService.updateProfile(
                eq(1), any(UpdateProfileDto.class)))
                .thenReturn(updatedProfile);

        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validProfileJson()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.firstName")
                        .value("Alexander"))
                .andExpect(jsonPath("$.lastName")
                        .value("Johnson"))
                .andExpect(jsonPath("$.email")
                        .value("alexander@example.com"))
                .andExpect(jsonPath("$.city").value("Bellevue"));

        verify(profileService).updateProfile(
                eq(1),
                argThat(dto ->
                        "Alexander".equals(dto.getFirstName())
                                && "Johnson".equals(dto.getLastName())
                                && "4251234567".equals(dto.getPhone())
                                && "alexander@example.com".equals(dto.getEmail())
                                && "456 Main Street".equals(dto.getAddress())
                                && "Bellevue".equals(dto.getCity())
                                && "WA".equals(dto.getState())
                                && "98004".equals(dto.getZip())
                ));
    }

    // Test 9: Reject unauthenticated updates
    @Test
    void shouldRejectUnauthenticatedProfileUpdate()
            throws Exception
    {
        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validProfileJson()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(profileService);
        verifyNoInteractions(userService);
    }

    // Test 10: Reject invalid email format
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldRejectInvalidEmail()
            throws Exception
    {
        String body = validProfileJson()
                .replace("alexander@example.com", "invalid-email");

        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(profileService);
    }

    // Test 11: Reject a missing field
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldRejectMissingFirstName()
            throws Exception
    {
        String body = validProfileJson()
                .replace("\"firstName\": \"Alexander\",", "");

        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(profileService);
    }

    // Test 12: Reject an explicitly null field
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldRejectNullEmail()
            throws Exception
    {
        String body = validProfileJson()
                .replace("\"alexander@example.com\"", "null");

        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(profileService);
    }

    // Test 13: Reject first name exceeding 50 characters
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldRejectFirstNameExceedingMaximumLength()
            throws Exception
    {
        String body = validProfileJson()
                .replace("Alexander", "A".repeat(51));

        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(profileService);
    }

    // Test 14: Reject phone exceeding 20 characters
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldRejectPhoneExceedingMaximumLength()
            throws Exception
    {
        String body = validProfileJson()
                .replace("4251234567", "1".repeat(21));

        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(profileService);
    }

    // Test 15: Reject address exceeding 200 characters
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldRejectAddressExceedingMaximumLength()
            throws Exception
    {
        String body = validProfileJson()
                .replace("456 Main Street", "A".repeat(201));

        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(profileService);
    }

    // Test 16: Reject a missing request body
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldRejectMissingRequestBody()
            throws Exception
    {
        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(profileService);
    }

    // Test 17: Reject malformed JSON
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldRejectMalformedJson()
            throws Exception
    {
        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ invalid json }"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(profileService);
    }

    // Test 18: Return 404 when updating a missing profile
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldReturnNotFoundWhenUpdatingMissingProfile()
            throws Exception
    {
        mockAuthenticatedCustomer();

        when(profileService.updateProfile(
                eq(1), any(UpdateProfileDto.class)))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Profile not found"
                ));

        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validProfileJson()))
                .andExpect(status().isNotFound());
    }

    // Test 19: Allow customers to clear profile information
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldAllowEmptyProfileFields()
            throws Exception
    {
        mockAuthenticatedCustomer();

        Profile emptyProfile = new Profile();
        emptyProfile.setUserId(1);

        when(profileService.updateProfile(
                eq(1), any(UpdateProfileDto.class)))
                .thenReturn(emptyProfile);

        String body = """
                {
                    "firstName": "",
                    "lastName": "",
                    "phone": "",
                    "email": "",
                    "address": "",
                    "city": "",
                    "state": "",
                    "zip": ""
                }
                """;

        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value(""))
                .andExpect(jsonPath("$.email").value(""));

        verify(profileService).updateProfile(
                eq(1), any(UpdateProfileDto.class));
    }

    // Test 20: Ignore another customer's ID in query parameters
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldPreventUpdatingAnotherUserThroughQueryParameter()
            throws Exception
    {
        mockAuthenticatedCustomer();

        when(profileService.updateProfile(
                eq(1), any(UpdateProfileDto.class)))
                .thenReturn(updatedProfile);

        mockMvc.perform(put("/profile")
                        .param("userId", "2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validProfileJson()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1));

        verify(profileService).updateProfile(
                eq(1), any(UpdateProfileDto.class));

        verify(profileService, never()).updateProfile(
                eq(2), any(UpdateProfileDto.class));
    }

    // Test 21: Prevent mass assignment through request body
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void shouldPreventUserIdMassAssignment()
            throws Exception
    {
        mockAuthenticatedCustomer();

        when(profileService.updateProfile(
                eq(1), any(UpdateProfileDto.class)))
                .thenReturn(updatedProfile);

        String body = validProfileJson()
                .replace("\"firstName\":",
                        "\"userId\": 2, \"firstName\":");

        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1));

        verify(profileService).updateProfile(
                eq(1), any(UpdateProfileDto.class));

        verify(profileService, never()).updateProfile(
                eq(2), any(UpdateProfileDto.class));
    }

    // Test 22: Reject updates from a deleted user
    @Test
    @WithMockUser(username = "deletedcustomer", roles = "USER")
    void shouldRejectUpdateFromMissingAuthenticatedUser()
            throws Exception
    {
        when(userService.getByUserName("deletedcustomer"))
                .thenReturn(null);

        mockMvc.perform(put("/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validProfileJson()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(profileService);
    }

    // Test 23: Allow administrator to retrieve their own profile
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void shouldAllowAdminToRetrieveOwnProfile()
            throws Exception
    {
        User admin = mock(User.class);

        when(admin.getId()).thenReturn(3);

        when(userService.getByUserName("admin"))
                .thenReturn(admin);

        Profile adminProfile = new Profile();
        adminProfile.setUserId(3);
        adminProfile.setFirstName("Admin");

        when(profileService.getByUserId(3))
                .thenReturn(adminProfile);

        mockMvc.perform(get("/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(3))
                .andExpect(jsonPath("$.firstName").value("Admin"));

        verify(profileService).getByUserId(3);
    }
}