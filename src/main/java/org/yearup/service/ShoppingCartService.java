package org.yearup.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.yearup.models.ShoppingCart;
import org.yearup.repository.ShoppingCartRepository;
import org.yearup.models.CartItem;
import org.yearup.models.Product;
import org.yearup.models.ShoppingCartItem;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeSet;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Business rules for shopping carts. Each method works only on the cart of the
 * given user, whom the controller takes from the verified token.
 *
 * <p>Every change locks the customer first, so simultaneous requests cannot
 * lose an update. A cart does not reserve stock: checkout checks it again.
 */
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

    /**
     * Reads a cart with its products. Prices are the present ones.
     *
     * @param userId the customer
     * @return the cart; empty if there are no items
     * @throws IllegalStateException if a cart item refers to a missing product
     */
    @Transactional(readOnly = true)
    public ShoppingCart getByUserId(int userId)
    {
        // Query 1: Retrieve all cart items for this user
        List<CartItem> cartItems =
                shoppingCartRepository.findByUserId(userId);

        // Avoid an unnecessary query for an empty cart
        if (cartItems.isEmpty())
        {
            return new ShoppingCart();
        }

        // Extract all unique product IDs
        List<Integer> productIds = cartItems.stream()
                .map(CartItem::getProductId)
                .distinct()
                .toList();

        // Query 2: Retrieve all products in one batch
        return buildCart(cartItems, findProducts(productIds));
    }

    // Retrieve products in one batch, indexed by product ID
    private Map<Integer, Product> findProducts(List<Integer> productIds)
    {
        return productService
                .getByIds(productIds)
                .stream()
                .collect(Collectors.toMap(
                        Product::getProductId,
                        Function.identity()
                ));
    }

    private ShoppingCart buildCart(
            List<CartItem> cartItems, Map<Integer, Product> products)
    {
        ShoppingCart cart = new ShoppingCart();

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
    /**
     * Adds one unit of a product. If the product is already in the cart, its
     * quantity goes up by one instead of adding a second row.
     *
     * @param userId    the customer
     * @param productId the product to add
     * @return the updated cart
     * @throws ResponseStatusException 404 if the product does not exist, or 409 if
     *         the cart already holds all of the stock
     */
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
        try
        {
            shoppingCartRepository.save(cartItem);
        }
        catch (DataIntegrityViolationException e)
        {
            // The product was deleted after the check above
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Product not found",
                    e
            );
        }

        // Return the updated cart using our optimized batch lookup
        return getByUserId(userId);
    }
    /**
     * Replaces the quantity of a product that is already in the cart.
     *
     * @param userId    the customer
     * @param productId the product in the cart
     * @param quantity  the new quantity, above zero and within the stock
     * @return the updated cart
     * @throws ResponseStatusException 400 if the quantity is not above zero, 404 if
     *         the product is not in the cart, or 409 if there is not enough stock
     */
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
    /**
     * Removes one product from the cart, whatever its quantity.
     *
     * @param userId    the customer
     * @param productId the product to remove
     * @return the updated cart
     * @throws ResponseStatusException 404 if the product is not in the cart
     */
    @Transactional
    public ShoppingCart removeProduct(int userId, int productId)
    {
        // Prevent concurrent cart modifications and checkout
        userService.lockUserForCartUpdate(userId);

        // Delete only from the authenticated user's cart
        if (shoppingCartRepository
                .deleteByUserIdAndProductId(userId, productId) == 0)
        {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Product not found in cart"
            );
        }

        return getByUserId(userId);
    }
    /**
     * Removes everything from the cart. Clearing an empty cart also succeeds.
     *
     * @param userId the customer
     * @return an empty cart
     */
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

    /**
     * Locks the customer's cart, then reads it. Call this before any other read in
     * the transaction, so that the data is current once the lock is held. The
     * caller's transaction keeps the lock until it ends.
     *
     * @param userId the customer
     * @return the cart items
     * @throws ResponseStatusException 404 if the user does not exist
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<CartItem> lockAndGetItems(int userId)
    {
        userService.lockUserForCartUpdate(userId);

        return shoppingCartRepository.findByUserId(userId);
    }

    /**
     * Adds several products as one all-or-nothing operation. Everything is checked
     * before anything changes.
     *
     * @param userId       the customer
     * @param currentItems the result of {@link #lockAndGetItems} in the same
     *                     transaction
     * @param additions    product ID to number of packages to add. Sorted, because
     *                     inserting a row makes MySQL lock the referenced product:
     *                     checkout locks products in the same order, which avoids
     *                     deadlocks
     * @return the updated cart
     * @throws ResponseStatusException 400 if a quantity is not above zero, or 409
     *         if a product is no longer available or has too little stock
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public ShoppingCart addProducts(
            int userId,
            List<CartItem> currentItems,
            SortedMap<Integer, Integer> additions)
    {
        Map<Integer, CartItem> itemsByProductId = currentItems.stream()
                .collect(Collectors.toMap(
                        CartItem::getProductId,
                        Function.identity()
                ));

        // One query covers the validation and the returned cart.
        Set<Integer> productIds = new TreeSet<>(additions.keySet());
        productIds.addAll(itemsByProductId.keySet());

        Map<Integer, Product> products =
                findProducts(List.copyOf(productIds));

        // Validate the whole batch before changing anything.
        additions.forEach((productId, quantity) -> validateAddition(
                products.get(productId),
                itemsByProductId.get(productId),
                quantity
        ));

        List<CartItem> newItems = new ArrayList<>();

        additions.forEach((productId, quantity) ->
        {
            CartItem existing = itemsByProductId.get(productId);

            if (existing != null)
            {
                // Hibernate dirty checking persists the change.
                existing.setQuantity(existing.getQuantity() + quantity);
                return;
            }

            CartItem item = new CartItem();
            item.setUserId(userId);
            item.setProductId(productId);
            item.setQuantity(quantity);
            newItems.add(item);
        });

        shoppingCartRepository.saveAll(newItems);

        List<CartItem> allItems = new ArrayList<>(currentItems);
        allItems.addAll(newItems);

        return buildCart(allItems, products);
    }

    private void validateAddition(
            Product product, CartItem existing, int quantity)
    {
        if (quantity <= 0)
        {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Quantity must be greater than zero"
            );
        }

        if (product == null)
        {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A selected product is no longer available"
            );
        }

        int currentQuantity = existing == null ? 0 : existing.getQuantity();

        // Subtracting cannot overflow, unlike adding the two quantities.
        if (quantity > product.getStock() - currentQuantity)
        {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Insufficient stock for " + product.getName()
            );
        }
    }
}
