package org.yearup.controllers;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import org.yearup.models.User;
import org.yearup.models.dto.OrderPageRequestDto;
import org.yearup.models.dto.OrderResponseDto;
import org.yearup.service.OrderService;
import org.yearup.service.UserService;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/orders")
@CrossOrigin
@PreAuthorize("isAuthenticated()")
public class OrdersController
{
    // How many orders the customer has in all, whatever the page
    private static final String TOTAL_COUNT = "X-Total-Count";

    private final OrderService orderService;
    private final UserService userService;

    public OrdersController(
            OrderService orderService,
            UserService userService)
    {
        this.orderService = orderService;
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<OrderResponseDto> checkout(
            Principal principal)
    {
        int userId = getCurrentUserId(principal);

        OrderResponseDto order = orderService.checkout(userId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(order);
    }

    // The body stays a plain list, so the total travels in a header.
    @GetMapping
    @CrossOrigin(exposedHeaders = TOTAL_COUNT)
    public ResponseEntity<List<OrderResponseDto>> getOrders(
            @Valid @ModelAttribute OrderPageRequestDto pageRequest,
            Principal principal)
    {
        Page<OrderResponseDto> orders = orderService.getOrders(
                getCurrentUserId(principal), pageRequest);

        return ResponseEntity.ok()
                .header(TOTAL_COUNT, String.valueOf(orders.getTotalElements()))
                .body(orders.getContent());
    }

    @GetMapping("/{orderId}")
    public OrderResponseDto getOrder(
            @PathVariable int orderId,
            Principal principal)
    {
        return orderService.getOrder(getCurrentUserId(principal), orderId);
    }

    private int getCurrentUserId(Principal principal)
    {
        User user = userService.getByUserName(
                principal.getName()
        );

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