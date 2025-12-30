package com.example.finapp.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

@Entity
@Table(name = "stocks")
public class Stock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;


    @JsonIgnore
    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "portfolio_id", nullable = false, updatable = false)
    private Portfolio portfolio;

    @NotBlank
    @Column(name = "stock_symbol", nullable = false)
    private String stockSymbol;

    @NotBlank
    @Column(name = "company_name", nullable = false)
    private String companyName;

    @NotNull
    @Digits(integer = 12, fraction = 2, message = "Market price must have up to 2 decimal places")
    @Column(name = "market_price", nullable = false, precision = 14, scale = 2)
    private BigDecimal marketPrice;

    @NotNull
    @Min(value = 0, message = "Quantity must be >= 0")
    @Column(nullable = false)
    private Integer quantity;

    @Digits(integer = 12, fraction = 2, message = "Previous month price must have up to 2 decimal places")
    @Column(name = "previous_month_price", precision = 14, scale = 2)
    private BigDecimal previousMonthPrice;

    public Stock() {}

    public Stock(Portfolio portfolio,
                 String stockSymbol,
                 String companyName,
                 BigDecimal marketPrice,
                 Integer quantity,
                 BigDecimal previousMonthPrice) {
        this.portfolio = portfolio;
        setStockSymbol(stockSymbol);
        setCompanyName(companyName);
        setMarketPrice(marketPrice);
        setQuantity(quantity);
        setPreviousMonthPrice(previousMonthPrice);
    }

    @PrePersist
    @PreUpdate
    void normalize() {
        if (stockSymbol != null) stockSymbol = stockSymbol.trim();
        if (companyName != null) companyName = companyName.trim();
    }

    public Long getId() {
        return id;
    }

    public Portfolio getPortfolio() {
        return portfolio;
    }

    public String getStockSymbol() {
        return stockSymbol;
    }

    public String getCompanyName() {
        return companyName;
    }

    public BigDecimal getMarketPrice() {
        return marketPrice;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public BigDecimal getPreviousMonthPrice() {
        return previousMonthPrice;
    }

    
    public void setStockSymbol(String stockSymbol) {
        this.stockSymbol = (stockSymbol == null) ? null : stockSymbol.trim();
    }

    public void setCompanyName(String companyName) {
        this.companyName = (companyName == null) ? null : companyName.trim();
    }

    public void setMarketPrice(BigDecimal marketPrice) {
        this.marketPrice = marketPrice;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public void setPreviousMonthPrice(BigDecimal previousMonthPrice) {
        this.previousMonthPrice = previousMonthPrice;
    }
}
