package com.example.finapp.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "portfolios")
public class Portfolio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private Customer customer;

    @JsonIgnore
    @OneToMany(mappedBy = "portfolio", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Stock> stocks = new ArrayList<>();

    @NotNull
    @Digits(integer = 12, fraction = 2, message = "Total value must have up to 2 decimal places")
    @Column(name = "total_value", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalValue = BigDecimal.ZERO;

    @Column(name = "last_updated")
    private OffsetDateTime lastUpdated;

    public Portfolio() {}

    public Portfolio(Customer customer) {
        this.customer = customer;
        this.totalValue = BigDecimal.ZERO;
        this.lastUpdated = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public Portfolio(Customer customer, BigDecimal totalValue, OffsetDateTime lastUpdated) {
        this.customer = customer;
        this.totalValue = (totalValue == null) ? BigDecimal.ZERO : totalValue;
        this.lastUpdated = lastUpdated;
    }

    @PrePersist
    void onCreate() {
        if (totalValue == null) totalValue = BigDecimal.ZERO;
        if (lastUpdated == null) lastUpdated = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public Long getId() {
        return id;
    }

    public Customer getCustomer() {
        return customer;
    }

    public List<Stock> getStocks() {
        return stocks;
    }

    public BigDecimal getTotalValue() {
        return totalValue;
    }

    public OffsetDateTime getLastUpdated() {
        return lastUpdated;
    }


    public void setTotalValue(BigDecimal totalValue) {
        this.totalValue = (totalValue == null) ? BigDecimal.ZERO : totalValue;
    }

    public void setLastUpdated(OffsetDateTime lastUpdated) {
        this.lastUpdated = lastUpdated;
    }
}
