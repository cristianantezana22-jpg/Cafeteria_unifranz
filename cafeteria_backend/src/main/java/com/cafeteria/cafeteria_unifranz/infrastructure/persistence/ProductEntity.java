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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "productos")
public class ProductEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nombre", nullable = false, length = 120)
    private String name;

    @Column(name = "descripcion", nullable = false, length = 500)
    private String description;

    @Column(name = "precio", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "imagen_url", nullable = false, length = 1000)
    private String imageUrl;

    @Column(name = "disponible")
    private Boolean available;

    @Column(name = "menu_del_dia")
    private Boolean menuDelDia;

    @Column(name = "modificado_por", length = 100)
    private String modifiedBy;

    @Column(name = "modificado_cuando")
    private LocalDateTime modifiedAt;


    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private CategoryEntity category;

    @OneToOne(mappedBy = "product", fetch = FetchType.LAZY)
    private InventoryEntity inventory;

    @OneToMany(mappedBy = "product", fetch = FetchType.LAZY)
    private List<ProductOptionEntity> options = new ArrayList<>();

    protected ProductEntity() {
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public CategoryEntity getCategory() {
        return category;
    }
    public boolean isAvailable() {
        return (available == null || available) && inventory != null && inventory.getStock() > 0;
    }

    public int getStock() {
        return inventory == null ? 0 : inventory.getStock();
    }

    public boolean isMenuDelDia() {
        return Boolean.TRUE.equals(menuDelDia);
    }

    public List<ProductOptionEntity> getOptions() {
        return List.copyOf(options);
    }
    public void changeAvailability(boolean available, String modifiedBy) {
    this.available = available;
    this.modifiedBy = modifiedBy;
    this.modifiedAt = LocalDateTime.now();
    } 
}
