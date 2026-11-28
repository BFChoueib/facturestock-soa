package com.choueib.tax.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "tax_rate")
public class TaxRate {

    @Id
    @Column(length = 30)
    private String category;

    // fraction: 0.1900 means 19 %
    @Column(nullable = false, precision = 6, scale = 4)
    private BigDecimal rate;

    protected TaxRate() {
    }

    public TaxRate(String category, BigDecimal rate) {
        this.category = category;
        this.rate = rate;
    }

    public String getCategory() { return category; }
    public BigDecimal getRate() { return rate; }
}