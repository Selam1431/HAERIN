package org.yearup.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.yearup.models.OrderLineItem;

import java.util.Collection;
import java.util.List;

@Repository
public interface OrderLineItemRepository
        extends JpaRepository<OrderLineItem, Integer>
{
    boolean existsByProductId(int productId);

    // Items of several orders in one query, in the order they were saved
    List<OrderLineItem> findByOrderIdInOrderByOrderLineItemId(
            Collection<Integer> orderIds);
}