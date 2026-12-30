package org.yearup.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.yearup.models.Order;
import org.yearup.models.OrderLineItem;
import org.yearup.models.CartItem;
import org.yearup.models.Product;
import org.yearup.models.Profile;

import org.yearup.models.dto.OrderResponseDto;
import org.yearup.models.dto.OrderItemResponseDto;

import org.yearup.repository.OrderRepository;
import org.yearup.repository.OrderLineItemRepository;
import org.yearup.repository.ShoppingCartRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrderService
{
    private final OrderRepository orderRepository;
    private final OrderLineItemRepository orderLineItemRepository;
    private final ShoppingCartRepository shoppingCartRepository;
    private final ProductService productService;
    private final ProfileService profileService;
    private final UserService userService;

    public OrderService(
            OrderRepository orderRepository,
            OrderLineItemRepository orderLineItemRepository,
            ShoppingCartRepository shoppingCartRepository,
            ProductService productService,
            ProfileService profileService,
            UserService userService)
    {
        this.orderRepository = orderRepository;
        this.orderLineItemRepository = orderLineItemRepository;
        this.shoppingCartRepository = shoppingCartRepository;
        this.productService = productService;
        this.profileService = profileService;
        this.userService = userService;
    }

    @Transactional
    public OrderResponseDto checkout(int userId)
    {
        // 1. Lock the customer to prevent simultaneous checkout
        // and shopping cart modifications.
        userService.lockUserForCartUpdate(userId);

        // 2. Retrieve the customer's shopping cart.
        List<CartItem> cartItems =
                shoppingCartRepository.findByUserId(userId);

        if (cartItems.isEmpty())
        {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Shopping cart is empty"
            );
        }

        // 3. Retrieve and validate the shipping address.
        Profile profile = profileService.getByUserId(userId);

        validateShippingAddress(profile);

        // 4. Collect distinct product IDs in consistent order
        // to help reduce the risk of database deadlocks.
        List<Integer> productIds = cartItems.stream()
                .map(CartItem::getProductId)
                .distinct()
                .sorted()
                .toList();

        // 5. Retrieve and lock all products in one batch.
        // A map provides efficient product lookups.
        Map<Integer, Product> products =
                productService.getByIdsForUpdate(productIds)
                        .stream()
                        .collect(Collectors.toMap(
                                Product::getProductId,
                                Function.identity()
                        ));

        // 6. Validate all cart items before modifying inventory.
        for (CartItem cartItem : cartItems)
        {
            Product product =
                    products.get(cartItem.getProductId());

            if (product == null)
            {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "A product in your cart is unavailable"
                );
            }

            if (cartItem.getQuantity() <= 0)
            {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid cart item quantity"
                );
            }

            if (cartItem.getQuantity() > product.getStock())
            {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Insufficient stock for " + product.getName()
                );
            }
        }

        // 7. Create the order and preserve the shipping address.
        Order order = new Order(
                userId,
                LocalDateTime.now(ZoneOffset.UTC),
                profile.getAddress(),
                profile.getCity(),
                profile.getState(),
                profile.getZip(),
                new BigDecimal("0.00")
        );

        Order savedOrder = orderRepository.save(order);

        // 8. Prepare database entities and API response items.
        List<OrderLineItem> orderLineItems =
                new ArrayList<>(cartItems.size());

        List<OrderItemResponseDto> responseItems =
                new ArrayList<>(cartItems.size());

        BigDecimal subtotal = new BigDecimal("0.00");
        BigDecimal totalDiscount = new BigDecimal("0.00");

        // 9. Snapshot product prices, calculate totals,
        // and deduct inventory.
        for (CartItem cartItem : cartItems)
        {
            Product product =
                    products.get(cartItem.getProductId());

            int quantity = cartItem.getQuantity();

            BigDecimal salesPrice = product.getPrice();

            BigDecimal lineDiscount = new BigDecimal("0.00");

            // Calculate the price before discounts.
            BigDecimal lineSubtotal = salesPrice.multiply(
                    BigDecimal.valueOf(quantity)
            );

            // Calculate the final line item total.
            BigDecimal lineTotal =
                    lineSubtotal.subtract(lineDiscount);

            // Create the persistent order line item.
            OrderLineItem lineItem = new OrderLineItem(
                    savedOrder.getOrderId(),
                    product.getProductId(),
                    salesPrice,
                    quantity,
                    lineDiscount
            );

            orderLineItems.add(lineItem);

            // Create the response DTO for the frontend.
            responseItems.add(new OrderItemResponseDto(
                    product.getProductId(),
                    product.getName(),
                    salesPrice,
                    quantity,
                    lineDiscount,
                    lineTotal
            ));

            // Accumulate order totals.
            subtotal = subtotal.add(lineSubtotal);

            totalDiscount = totalDiscount.add(lineDiscount);

            // Deduct purchased quantities from inventory.
            // Hibernate dirty checking persists the change.
            product.setStock(product.getStock() - quantity);
        }

        // 10. Persist all purchased items.
        orderLineItemRepository.saveAll(orderLineItems);

        // 11. Clear only the authenticated customer's cart.
        shoppingCartRepository.deleteByUserId(userId);

        // 12. Calculate the final order total.
        BigDecimal total = subtotal
                .subtract(totalDiscount)
                .add(savedOrder.getShippingAmount());

        // 13. Return the complete order confirmation.
        return new OrderResponseDto(
                savedOrder.getOrderId(),
                savedOrder.getDate(),
                savedOrder.getAddress(),
                savedOrder.getCity(),
                savedOrder.getState(),
                savedOrder.getZip(),
                responseItems,
                subtotal,
                savedOrder.getShippingAmount(),
                totalDiscount,
                total
        );
    }

    // Validate required shipping address fields.
    private void validateShippingAddress(Profile profile)
    {
        if (isBlank(profile.getAddress())
                || isBlank(profile.getCity())
                || isBlank(profile.getState())
                || isBlank(profile.getZip()))
        {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Please complete your shipping address before checkout"
            );
        }
    }

    // Safely check for null, empty, or whitespace-only values.
    private boolean isBlank(String value)
    {
        return value == null || value.isBlank();
    }
}