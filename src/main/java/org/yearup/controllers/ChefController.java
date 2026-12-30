package org.yearup.controllers;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.User;
import org.yearup.models.dto.ChefRequestDto;
import org.yearup.models.dto.ChefResponseDto;
import org.yearup.service.ChefService;
import org.yearup.service.UserService;

import java.security.Principal;

// AI Personal Chef. POST because the message does not belong in a URL or in
// access logs. Nothing is changed or stored.
@RestController
@RequestMapping("/chef")
@CrossOrigin
@PreAuthorize("isAuthenticated()")
public class ChefController
{
    private final ChefService chefService;
    private final UserService userService;

    public ChefController(ChefService chefService, UserService userService)
    {
        this.chefService = chefService;
        this.userService = userService;
    }

    @PostMapping("/discover")
    public ChefResponseDto discover(
            @Valid @RequestBody ChefRequestDto request, Principal principal)
    {
        User user = userService.getByUserName(principal.getName());

        if (user == null)
        {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Authenticated user not found");
        }

        return chefService.discover(user.getId(), request);
    }
}
