package org.yearup.service;

import org.springframework.stereotype.Service;
import org.yearup.models.ShoppingCart;
import org.yearup.repository.ShoppingCartRepository;
import org.yearup.models.CartItem;
import org.yearup.models.Product;
import org.yearup.models.ShoppingCartItem;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ShoppingCartService
{
    // a shopping cart is built from cart rows plus a product lookup for each row
    private final ShoppingCartRepository shoppingCartRepository;
    private final ProductService productService;
    private final UserService userService;

    public ShoppingCartService(
            ShoppingCartRepository shoppingCartRepository,
            ProductService productService,
            UserService userService)
    {
        this.shoppingCartRepository = shoppingCartRepository;
        this.productService = productService;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public ShoppingCart getByUserId(int userId)
    {
        ShoppingCart cart = new ShoppingCart();

        // Query 1: Retrieve all cart items for this user
        List<CartItem> cartItems =
                shoppingCartRepository.findByUserId(userId);

        // Avoid an unnecessary query for an empty cart
        if (cartItems.isEmpty())
        {
            return cart;
        }

        // Extract all unique product IDs
        List<Integer> productIds = cartItems.stream()
                .map(CartItem::getProductId)
                .distinct()
                .toList();

        // Query 2: Retrieve all products in one batch
        Map<Integer, Product> products = productService
                .getByIds(productIds)
                .stream()
                .collect(Collectors.toMap(
                        Product::getProductId,
                        Function.identity()
                ));

        // Build the shopping cart using fast map lookups
        for (CartItem cartItem : cartItems)
        {
            Product product = products.get(cartItem.getProductId());

            // Detect inconsistent database records
            if (product == null)
            {
                throw new IllegalStateException(
                        "Missing product: " + cartItem.getProductId()
                );
            }

            ShoppingCartItem item = new ShoppingCartItem();

            item.setProduct(product);
            item.setQuantity(cartItem.getQuantity());

            cart.add(item);
        }

        return cart;
    }
    @Transactional
    public ShoppingCart addProduct(int userId, int productId)
    {
        // Prevent concurrent modifications to the same user's cart
        userService.lockUserForCartUpdate(userId);

        // Verify that the product exists
        Product product = productService.getById(productId);

        if (product == null)
        {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Product not found"
            );
        }

        // Check whether the product is already in the user's cart
        CartItem cartItem = shoppingCartRepository
                .findByUserIdAndProductId(userId, productId);

        int currentQuantity =
                cartItem == null ? 0 : cartItem.getQuantity();

        // Prevent adding more than the available stock
        if (currentQuantity >= product.getStock())
        {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Insufficient product stock"
            );
        }

        // Create a new cart item if necessary
        if (cartItem == null)
        {
            cartItem = new CartItem();
            cartItem.setUserId(userId);
            cartItem.setProductId(productId);
        }

        // Increment the quantity
        cartItem.setQuantity(currentQuantity + 1);

        // Persist the cart item
        shoppingCartRepository.save(cartItem);

        // Return the updated cart using our optimized batch lookup
        return getByUserId(userId);
    }
    @Transactional
    public ShoppingCart updateProduct(
            int userId, int productId, int quantity)
    {
        // Reject invalid quantities
        if (quantity <= 0)
        {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Quantity must be greater than zero"
            );
        }

        // Prevent concurrent cart modifications
        userService.lockUserForCartUpdate(userId);

        // Find the existing cart item
        CartItem cartItem = shoppingCartRepository
                .findByUserIdAndProductId(userId, productId);

        if (cartItem == null)
        {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Product not found in cart"
            );
        }

        // Retrieve product information
        Product product = productService.getById(productId);

        if (product == null)
        {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Product not found"
            );
        }

        // Validate available inventory
        if (quantity > product.getStock())
        {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Insufficient product stock"
            );
        }

        // Replace the existing quantity
        cartItem.setQuantity(quantity);

        shoppingCartRepository.save(cartItem);

        return getByUserId(userId);
    }
    @Transactional
    public ShoppingCart clearCart(int userId)
    {
        // Prevent concurrent cart modifications
        userService.lockUserForCartUpdate(userId);

        // Delete only the authenticated user's cart items
        shoppingCartRepository.deleteByUserId(userId);

        // Return an empty shopping cart
        return new ShoppingCart();
    }

    // add additional methods here
}
