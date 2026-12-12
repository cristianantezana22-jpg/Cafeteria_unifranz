package com.cafeteria.cafeteria_unifranz.infrastructure.persistence;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "inventario")
public class InventoryEntity {

    @Id
    @Column(name = "producto_id")
    private Long productId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id", nullable = false)
    private ProductEntity product;

    @Column(name = "stock", nullable = false)
    private int stock;

    @Column(name = "actualizado_cuando", nullable = false)
    private LocalDateTime updatedAt;

    protected InventoryEntity() {
    }

    public Long getProductId() {
        return productId;
    }

    public int getStock() {
        return stock;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
