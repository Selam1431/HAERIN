package org.yearup.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.Profile;
import org.yearup.models.User;

import java.nio.charset.StandardCharsets;

/**
 * Creates customer accounts. Every new account gets the role
 * {@code ROLE_USER}, whatever the client asked for.
 */
@Service
public class RegistrationService
{
    // BCrypt cannot hash more than this.
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserService userService;
    private final ProfileService profileService;

    public RegistrationService(
            UserService userService,
            ProfileService profileService)
    {
        this.userService = userService;
        this.profileService = profileService;
    }

    /**
     * Creates the user and an empty profile together, or neither. The password is
     * stored as a BCrypt hash.
     *
     * @param username the username, which must not be taken
     * @param password the plain password, at most 72 bytes in UTF-8 because BCrypt
     *                 cannot hash more
     * @return the new user
     * @throws ResponseStatusException 400 if the password is too long or the
     *         username is taken, also when another request takes it at the same
     *         moment
     */
    @Transactional
    public User register(String username, String password)
    {
        if (password.getBytes(StandardCharsets.UTF_8).length
                > MAX_PASSWORD_BYTES)
        {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password is too long"
            );
        }

        if (userService.exists(username))
        {
            throw usernameTaken(null);
        }

        User user = createUser(username, password);

        Profile profile = new Profile();
        profile.setUserId(user.getId());
        profileService.create(profile);

        return user;
    }

    private User createUser(String username, String password)
    {
        try
        {
            return userService.create(
                    new User(0, username, password, "ROLE_USER"));
        }
        catch (DataIntegrityViolationException e)
        {
            // Another request took the username after the check above
            throw usernameTaken(e);
        }
    }

    private ResponseStatusException usernameTaken(Throwable cause)
    {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "User Already Exists.",
                cause
        );
    }
}
