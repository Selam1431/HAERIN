package org.yearup.controllers;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.Profile;
import org.yearup.models.User;
import org.yearup.models.dto.UpdateProfileDto;
import org.yearup.service.ProfileService;
import org.yearup.service.UserService;

import java.security.Principal;

@RestController
@RequestMapping("/profile")
@CrossOrigin
@PreAuthorize("isAuthenticated()")
public class ProfileController
{
    private final ProfileService profileService;
    private final UserService userService;

    public ProfileController(
            ProfileService profileService,
            UserService userService)
    {
        this.profileService = profileService;
        this.userService = userService;
    }

    // Retrieve the authenticated customer's profile
    @GetMapping
    public Profile getProfile(Principal principal)
    {
        int userId = getCurrentUserId(principal);

        return profileService.getByUserId(userId);
    }

    // Update the authenticated customer's profile
    @PutMapping
    public Profile updateProfile(
            @Valid @RequestBody UpdateProfileDto dto,
            Principal principal)
    {
        int userId = getCurrentUserId(principal);

        return profileService.updateProfile(userId, dto);
    }

    // Resolve the authenticated user's database ID
    private int getCurrentUserId(Principal principal)
    {
        User user = userService.getByUserName(
                principal.getName());

        if (user == null)
        {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authenticated user not found"
            );
        }

        return user.getId();
    }
}