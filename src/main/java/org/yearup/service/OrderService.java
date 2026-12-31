package org.yearup.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.yearup.models.Order;
import org.yearup.models.OrderLineItem;
import org.yearup.models.CartItem;
import org.yearup.models.Product;
import org.yearup.models.Profile;

import org.yearup.models.dto.OrderPageRequestDto;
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
import java.util.stream.Stream;

/**
 * Turns carts into orders and reads a customer's order history. There is no
 * payment step: checkout records the order only.
 */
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

    /**
     * Turns the customer's cart into an order, as one database transaction. Either
     * the order is saved, the stock goes down and the cart is cleared, or nothing
     * changes at all.
     *
     * <p>Two kinds of locks make this safe. The customer lock stops a double click
     * from creating two orders. The product locks stop two customers from buying
     * the same last item.
     *
     * <p>The order keeps its own copy of the prices, product names, customer name
     * and address, so later changes do not alter an old receipt.
     *
     * @param userId the customer
     * @return the order confirmation
     * @throws ResponseStatusException 400 if the cart is empty, the shipping
     *         address is incomplete or a quantity is not above zero; 409 if a
     *         product is unavailable or has too little stock
     */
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

        // 7. Create the order and preserve the shipping address and name.
        Order order = new Order(
                userId,
                LocalDateTime.now(ZoneOffset.UTC),
                profile.getAddress(),
                profile.getCity(),
                profile.getState(),
                profile.getZip(),
                new BigDecimal("0.00")
        );
        order.setCustomerName(fullName(profile));

        Order savedOrder = orderRepository.save(order);

        // 8. Prepare database entities and API response items.
        List<OrderLineItem> orderLineItems =
                new ArrayList<>(cartItems.size());

        List<OrderItemResponseDto> responseItems =
                new ArrayList<>(cartItems.size());

        BigDecimal subtotal = new BigDecimal("0.00");
        BigDecimal totalDiscount = new BigDecimal("0.00");

        // 9. Snapshot product prices and names, calculate totals,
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

            lineItem.setProductName(product.getName());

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
                savedOrder.getCustomerName(),
                savedOrder.getAddress(),
                savedOrder.getCity(),
                savedOrder.getState(),
                savedOrder.getZip(),
                responseItems,
                true,
                subtotal,
                savedOrder.getShippingAmount(),
                totalDiscount,
                total
        );
    }

    /**
     * Returns one page of the customer's orders, newest first.
     *
     * @param userId      the customer
     * @param pageRequest the page number, from 0, and the page size
     * @return the orders of this page and the total number of orders
     */
    @Transactional(readOnly = true)
    public Page<OrderResponseDto> getOrders(
            int userId, OrderPageRequestDto pageRequest)
    {
        Page<Order> orders = orderRepository
                .findByUserIdOrderByDateDescOrderIdDesc(userId,
                        PageRequest.of(pageRequest.page(), pageRequest.size()));

        return new PageImpl<>(toResponses(orders.getContent()),
                orders.getPageable(), orders.getTotalElements());
    }

    /**
     * Returns one of the customer's own orders.
     *
     * @param userId  the customer
     * @param orderId the order
     * @return the order as it was at checkout
     * @throws ResponseStatusException 404 if the order does not exist or belongs to
     *         someone else; both cases give the same answer on purpose
     */
    @Transactional(readOnly = true)
    public OrderResponseDto getOrder(int userId, int orderId)
    {
        // The same answer for an unknown order and for another customer's,
        // so that changing the ID reveals nothing.
        Order order = orderRepository.findByOrderIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Order not found"
                ));

        return toResponses(List.of(order)).getFirst();
    }

    // Rebuilds confirmations from what checkout saved. Prices, quantities,
    // discounts, the address and the names are historical.
    // One more query however many orders there are, or two when an order is
    // older than the saved names. Its products then show their present names,
    // and productNamesRecorded says so.
    private List<OrderResponseDto> toResponses(List<Order> orders)
    {
        if (orders.isEmpty())
        {
            return List.of();
        }

        Map<Integer, List<OrderLineItem>> itemsByOrderId =
                orderLineItemRepository
                        .findByOrderIdInOrderByOrderLineItemId(
                                orders.stream().map(Order::getOrderId).toList())
                        .stream()
                        .collect(Collectors.groupingBy(
                                OrderLineItem::getOrderId));

        List<Integer> productIds = itemsByOrderId.values().stream()
                .flatMap(List::stream)
                .filter(item -> item.getProductName() == null)
                .map(OrderLineItem::getProductId)
                .distinct()
                .sorted()
                .toList();

        Map<Integer, String> presentNames = productIds.isEmpty()
                ? Map.of()
                : productService.getByIds(productIds).stream()
                        .collect(Collectors.toMap(
                                Product::getProductId,
                                Product::getName
                        ));

        return orders.stream()
                .map(order -> toResponse(
                        order,
                        itemsByOrderId.getOrDefault(
                                order.getOrderId(), List.of()),
                        presentNames
                ))
                .toList();
    }

    private OrderResponseDto toResponse(
            Order order,
            List<OrderLineItem> lineItems,
            Map<Integer, String> presentNames)
    {
        List<OrderItemResponseDto> items = new ArrayList<>(lineItems.size());

        BigDecimal subtotal = new BigDecimal("0.00");
        BigDecimal totalDiscount = new BigDecimal("0.00");

        // The same calculation as at checkout
        for (OrderLineItem lineItem : lineItems)
        {
            BigDecimal lineSubtotal = lineItem.getSalesPrice().multiply(
                    BigDecimal.valueOf(lineItem.getQuantity())
            );

            items.add(new OrderItemResponseDto(
                    lineItem.getProductId(),
                    lineItem.getProductName() != null
                            ? lineItem.getProductName()
                            : presentNames.get(lineItem.getProductId()),
                    lineItem.getSalesPrice(),
                    lineItem.getQuantity(),
                    lineItem.getDiscount(),
                    lineSubtotal.subtract(lineItem.getDiscount())
            ));

            subtotal = subtotal.add(lineSubtotal);
            totalDiscount = totalDiscount.add(lineItem.getDiscount());
        }

        return new OrderResponseDto(
                order.getOrderId(),
                order.getDate(),
                order.getCustomerName(),
                order.getAddress(),
                order.getCity(),
                order.getState(),
                order.getZip(),
                items,
                lineItems.stream().allMatch(
                        item -> item.getProductName() != null),
                subtotal,
                order.getShippingAmount(),
                totalDiscount,
                subtotal.subtract(totalDiscount)
                        .add(order.getShippingAmount())
        );
    }

    // The name as the receipt shows it, or null if the profile has none
    private String fullName(Profile profile)
    {
        String name = Stream.of(profile.getFirstName(), profile.getLastName())
                .filter(part -> !isBlank(part))
                .map(String::strip)
                .collect(Collectors.joining(" "));

        return name.isEmpty() ? null : name;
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