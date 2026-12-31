package org.yearup.controllers;

import org.yearup.models.ShoppingCart;
import org.yearup.models.User;
import org.yearup.service.ShoppingCartService;
import org.yearup.service.UserService;
import org.yearup.models.dto.UpdateCartItemDto;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
// convert this class to a REST controller
// only loggedin users should have access to these actions
/**
 * Cart endpoints for signed-in customers. The URL never contains a user ID: the
 * customer comes from the token, so nobody can open another person's cart.
 */
@RestController
@RequestMapping("/cart")
@CrossOrigin
@PreAuthorize("isAuthenticated()")
public class ShoppingCartController
{
    // a shopping cart controller depends on the service layer
    private final ShoppingCartService shoppingCartService;
    private final UserService userService;



    public ShoppingCartController(
            ShoppingCartService shoppingCartService,
            UserService userService)
    {
        this.shoppingCartService = shoppingCartService;
        this.userService = userService;
    }
    // each method in this controller requires a Principal object as a parameter

    /**
     * Returns the customer's cart.
     *
     * @param principal the signed-in user
     * @return the cart with its line totals and total
     */
    @GetMapping
    public ShoppingCart getCart(Principal principal)
    {



        // use the shoppingCartService to get all items in the cart and return the cart
        return shoppingCartService.getByUserId(getCurrentUserId(principal));
    }


    // add a POST method to add a product to the cart - the url should be
    // https://localhost:8080/cart/products/15  (15 is the productId to be added)
    // return the updated cart with status 201 Created
    /**
     * Adds one unit of a product.
     *
     * @param productId the product to add
     * @param principal the signed-in user
     * @return the updated cart with status 201
     * @throws ResponseStatusException 404 for an unknown product, or 409 if there
     *         is not enough stock
     */
    @PostMapping("/products/{productId}")
    public ResponseEntity<ShoppingCart> addProduct(
            @PathVariable int productId,
            Principal principal)
    {
        int userId = getCurrentUserId(principal);

        ShoppingCart cart = shoppingCartService
                .addProduct(userId, productId);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cart);
    }


    // add a PUT method to update an existing product in the cart - the url should be
    // https://localhost:8080/cart/products/15  (15 is the productId to be updated)
    // the BODY should be a ShoppingCartItem - quantity is the only value that will be updated; return the cart (200 OK)
    /**
     * Sets the quantity of a product in the cart.
     *
     * @param productId the product in the cart
     * @param item      the new quantity
     * @param principal the signed-in user
     * @return the updated cart
     * @throws ResponseStatusException 404 if the product is not in the cart, or
     *         409 if there is not enough stock
     */
    @PutMapping("/products/{productId}")
    public ShoppingCart updateProduct(
            @PathVariable int productId,
            @Valid @RequestBody UpdateCartItemDto item,
            Principal principal)
    {
        int userId = getCurrentUserId(principal);

        return shoppingCartService.updateProduct(
                userId,
                productId,
                item.getQuantity()
        );
    }

    // DELETE http://localhost:8080/cart/products/15 removes one product, whatever
    // its quantity, and returns the updated cart
    /**
     * Removes one product from the cart.
     *
     * @param productId the product to remove
     * @param principal the signed-in user
     * @return the updated cart
     * @throws ResponseStatusException 404 if the product is not in the cart
     */
    @DeleteMapping("/products/{productId}")
    public ShoppingCart removeProduct(
            @PathVariable int productId,
            Principal principal)
    {
        int userId = getCurrentUserId(principal);

        return shoppingCartService.removeProduct(userId, productId);
    }

    // add a DELETE method to clear all products from the current users cart
    // https://localhost:8080/cart  - return the (now empty) cart so the front end can refresh it (200 OK)
    /**
     * Removes everything from the cart.
     *
     * @param principal the signed-in user
     * @return the empty cart
     */
    @DeleteMapping
    public ShoppingCart clearCart(Principal principal)
    {
        int userId = getCurrentUserId(principal);

        return shoppingCartService.clearCart(userId);
    }

    // Resolve the authenticated user without trusting client IDs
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
