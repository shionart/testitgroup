package com.testitgroup.checkstock.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

	@Query("SELECT * FROM orders WHERE order_id = ?1")
	Order getOrder(Long orderId);
	
	@Modifying
	@Query("INSERT INTO orders (customer_id, product_id, quantity) VALUES (?1, ?2, ?3) RETURNING order_id")
	Long createOrder(Order order);
	
}

