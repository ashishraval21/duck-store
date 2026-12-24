package com.digitalharbor.duckstore.warehouse.entity;

import com.digitalharbor.duckstore.warehouse.api.Color;
import com.digitalharbor.duckstore.warehouse.api.Size;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;

/**
 * One inventory line. Color and size are fixed for the life of the record; only price and quantity
 * change. Rows are created through the repository's atomic upsert and are never physically removed.
 * Never serialised directly: the API exposes DTOs.
 */
@Entity
@Table(name = "duck")
public class Duck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Color color;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Size size;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private boolean deleted;

    /** Optimistic lock. The upsert and the delete statement increment it as well. */
    @Version
    private long version;

    protected Duck() {
        // for JPA
    }

    /**
     * Applies the two editable attributes.
     *
     * @param newPrice    unit price in USD
     * @param newQuantity units in stock
     */
    public void changePriceAndQuantity(BigDecimal newPrice, int newQuantity) {
        this.price = newPrice;
        this.quantity = newQuantity;
    }

    public Long getId() {
        return id;
    }

    public Color getColor() {
        return color;
    }

    public Size getSize() {
        return size;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getQuantity() {
        return quantity;
    }

    public long getVersion() {
        return version;
    }
}
