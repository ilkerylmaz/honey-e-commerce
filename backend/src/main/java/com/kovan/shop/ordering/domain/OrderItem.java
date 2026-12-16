package com.kovan.shop.ordering.domain;

import com.kovan.shop.cart.PurchasableLine;
import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.catalog.VariantSnapshot;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** A line of an order: the variant as it was when the order was placed. Never changes. */
@Entity
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    private Order order;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private UUID variantId;

    @Column(name = "line_no", nullable = false, updatable = false)
    private short lineNo;

    @Column(nullable = false, length = 64, updatable = false)
    private String sku;

    @Column(name = "product_name", nullable = false, length = 200, updatable = false)
    private String productName;

    @Column(name = "product_slug", nullable = false, length = 120, updatable = false)
    private String productSlug;

    @Column(name = "weight_grams", updatable = false)
    private Integer weightGrams;

    @Column(name = "volume_ml", updatable = false)
    private Integer volumeMl;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, updatable = false)
    private Packaging packaging;

    @Column(name = "origin_region", length = 100, updatable = false)
    private String originRegion;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal unitPrice;

    @Column(name = "tax_rate", nullable = false, updatable = false)
    private short taxRate;

    @Column(nullable = false, updatable = false)
    private int quantity;

    @Column(name = "line_total", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal lineTotal;

    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal taxAmount;

    protected OrderItem() {}

    OrderItem(Order order, int lineNo, PurchasableLine line) {
        VariantSnapshot variant = line.variant();
        this.order = order;
        this.variantId = variant.variantId();
        this.lineNo = (short) lineNo;
        this.sku = variant.sku();
        this.productName = variant.productName();
        this.productSlug = variant.productSlug();
        this.weightGrams = variant.weightGrams();
        this.volumeMl = variant.volumeMl();
        this.packaging = variant.packaging();
        this.originRegion = variant.originRegion();
        this.unitPrice = variant.price();
        this.taxRate = (short) variant.taxRate();
        this.quantity = line.quantity();
        this.lineTotal = line.lineTotal();
        this.taxAmount = Vat.includedIn(line.lineTotal(), variant.taxRate());
    }

    public UUID getId() {
        return id;
    }

    public UUID getVariantId() {
        return variantId;
    }

    public int getLineNo() {
        return lineNo;
    }

    public String getSku() {
        return sku;
    }

    public String getProductName() {
        return productName;
    }

    public String getProductSlug() {
        return productSlug;
    }

    public Integer getWeightGrams() {
        return weightGrams;
    }

    public Integer getVolumeMl() {
        return volumeMl;
    }

    public Packaging getPackaging() {
        return packaging;
    }

    public String getOriginRegion() {
        return originRegion;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public int getTaxRate() {
        return taxRate;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }
}
