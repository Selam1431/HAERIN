package org.yearup.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.yearup.models.Order;

import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Integer>
{
    // One page, the newest order first. The ID decides between equal dates,
    // so an order never appears on two pages.
    Page<Order> findByUserIdOrderByDateDescOrderIdDesc(
            int userId, Pageable pageable);

    // Empty for an unknown order and for another customer's order alike
    Optional<Order> findByOrderIdAndUserId(int orderId, int userId);
}