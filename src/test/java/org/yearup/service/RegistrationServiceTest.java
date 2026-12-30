package org.yearup.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.User;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest
{
    @Mock
    private UserService userService;
    @Mock
    private ProfileService profileService;

    @InjectMocks
    private RegistrationService registrationService;

    private void assertRejected(String password)
    {
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(
                ResponseStatusException.class,
                () -> registrationService.register("name", password))
                .getStatusCode());
        verifyNoInteractions(profileService);
    }

    @Test
    void register_shouldCreateAProfileForTheNewUser()
    {
        User saved = new User(7, "name", "hash", "ROLE_USER");
        when(userService.create(any())).thenReturn(saved);

        assertSame(saved, registrationService.register("name", "secret"));
        verify(profileService).create(argThat(p -> p.getUserId() == 7));
    }

    @Test
    void register_shouldRejectATakenUsername()
    {
        when(userService.exists("name")).thenReturn(true);

        assertRejected("secret");
        verify(userService, never()).create(any());
    }

    @Test
    void register_shouldRejectAUsernameTakenAtTheSameMoment()
    {
        when(userService.create(any()))
                .thenThrow(new DataIntegrityViolationException("duplicate"));

        assertRejected("secret");
    }

    @Test
    void register_shouldRejectAPasswordBCryptCannotHash()
    {
        assertRejected("p".repeat(73));
        verifyNoInteractions(userService);
    }
}
