package com.cafeteria.cafeteria_unifranz.infrastructure.persistence;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "opciones_producto")
public class ProductOptionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id", nullable = false)
    private ProductEntity product;

    @Column(name = "grupo", nullable = false, length = 60)
    private String group;

    @Column(name = "nombre", nullable = false, length = 100)
    private String name;

    @Column(name = "precio_adicional", nullable = false, precision = 10, scale = 2)
    private BigDecimal additionalPrice;

    @Column(name = "requerido", nullable = false)
    private boolean required;

    @Column(name = "activo", nullable = false)
    private boolean active;

    protected ProductOptionEntity() {
    }

    public Long getId() {
        return id;
    }

    public ProductEntity getProduct() {
        return product;
    }

    public String getGroup() {
        return group;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getAdditionalPrice() {
        return additionalPrice;
    }

    public boolean isRequired() {
        return required;
    }

    public boolean isActive() {
        return active;
    }
}
