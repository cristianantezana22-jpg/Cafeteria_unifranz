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
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.CascadeType;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "detalle_pedidos")
public class OrderItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id", nullable = false)
    private CustomerOrderEntity order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id", nullable = false)
    private ProductEntity product;

    @Column(name = "nombre_producto", nullable = false, length = 120)
    private String productName;

    @Column(name = "precio_unitario", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "cantidad", nullable = false)
    private int quantity;

    @Column(name = "subtotal", nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    @OneToMany(mappedBy = "orderItem", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItemOptionEntity> options = new ArrayList<>();

    protected OrderItemEntity() {
    }

    public OrderItemEntity(ProductEntity product, int quantity) {
        this(product, quantity, List.of());
    }

    public OrderItemEntity(ProductEntity product, int quantity, List<ProductOptionEntity> options) {
        this.product = product;
        this.productName = product.getName();
        BigDecimal optionPrice = options.stream()
                .map(ProductOptionEntity::getAdditionalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        this.unitPrice = product.getPrice().add(optionPrice);
        this.quantity = quantity;
        this.subtotal = unitPrice.multiply(BigDecimal.valueOf(quantity));
        this.options = options.stream()
                .map(option -> new OrderItemOptionEntity(this, option))
                .toList();
    }

    void setOrder(CustomerOrderEntity order) {
        this.order = order;
    }

    public Long getProductId() {
        return product.getId();
    }

    public String getProductName() {
        return productName;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public List<OrderItemOptionEntity> getOptions() {
        return List.copyOf(options);
    }
}
