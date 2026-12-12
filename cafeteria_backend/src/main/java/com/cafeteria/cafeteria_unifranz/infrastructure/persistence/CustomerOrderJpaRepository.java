package com.cafeteria.cafeteria_unifranz.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerOrderJpaRepository extends JpaRepository<CustomerOrderEntity, Long> {
}
