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
@Table(name = "detalle_pedido_opciones")
public class OrderItemOptionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "detalle_pedido_id", nullable = false)
    private OrderItemEntity orderItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "opcion_producto_id")
    private ProductOptionEntity productOption;

    @Column(name = "nombre_opcion", nullable = false, length = 100)
    private String optionName;

    @Column(name = "precio_adicional", nullable = false, precision = 10, scale = 2)
    private BigDecimal additionalPrice;

    protected OrderItemOptionEntity() {
    }

    OrderItemOptionEntity(OrderItemEntity orderItem, ProductOptionEntity productOption) {
        this.orderItem = orderItem;
        this.productOption = productOption;
        this.optionName = productOption.getName();
        this.additionalPrice = productOption.getAdditionalPrice();
    }

    public Long getId() {
        return id;
    }

    public OrderItemEntity getOrderItem() {
        return orderItem;
    }

    public ProductOptionEntity getProductOption() {
        return productOption;
    }

    public String getOptionName() {
        return optionName;
    }

    public BigDecimal getAdditionalPrice() {
        return additionalPrice;
    }
}
