package org.yearup.service;

import org.springframework.stereotype.Service;
import org.yearup.models.ShoppingCart;
import org.yearup.repository.ShoppingCartRepository;
import org.yearup.models.CartItem;
import org.yearup.models.Product;
import org.yearup.models.ShoppingCartItem;
import org.springframework.transaction.annotation.Transactional;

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

    public ShoppingCartService(ShoppingCartRepository shoppingCartRepository, ProductService productService)
    {
        this.shoppingCartRepository = shoppingCartRepository;
        this.productService = productService;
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

    // add additional methods here
}
