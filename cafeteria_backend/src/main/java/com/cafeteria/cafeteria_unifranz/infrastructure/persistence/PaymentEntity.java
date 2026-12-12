package com.cafeteria.cafeteria_unifranz.infrastructure.persistence;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "pagos")
public class PaymentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id", nullable = false)
    private CustomerOrderEntity order;

    @Column(name = "metodo_pago", nullable = false, length = 30)
    private String method;

    @Column(name = "estado_pago", nullable = false, length = 30)
    private String status;

    @Column(name = "referencia_transaccion", length = 80)
    private String transactionReference;

    @Column(name = "monto", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "fecha_pago")
    private LocalDateTime paidAt;

    protected PaymentEntity() {
    }

    public Long getId() {
        return id;
    }

    public CustomerOrderEntity getOrder() {
        return order;
    }

    public String getMethod() {
        return method;
    }

    public String getStatus() {
        return status;
    }

    public String getTransactionReference() {
        return transactionReference;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDateTime getPaidAt() {
        return paidAt;
    }
}
