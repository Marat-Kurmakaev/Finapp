package com.example.finapp.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "investments")
public class Investment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Owner of the investment. Immutable.
     */
    @JsonIgnore
    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private Customer customer;

    /**
     * Settlement account of the investment. Immutable.
     * The account owner MUST match investment.customer.
     */
    @JsonIgnore
    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, updatable = false)
    private Account account;

    @NotBlank
    @Column(name = "investment_type", nullable = false)
    private String investmentType;

    @NotNull
    @Digits(integer = 12, fraction = 2, message = "Investment amount must have up to 2 decimal places")
    @Column(name = "investment_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal investmentAmount;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvestmentStatus status = InvestmentStatus.ACTIVE;

    @NotNull
    @Digits(integer = 12, fraction = 2, message = "Current value must have up to 2 decimal places")
    @Column(name = "current_value", nullable = false, precision = 14, scale = 2)
    private BigDecimal currentValue;

    public Investment() {}

    public Investment(Customer customer,
                      Account account,
                      String investmentType,
                      BigDecimal investmentAmount,
                      LocalDate startDate,
                      InvestmentStatus status,
                      BigDecimal currentValue) {
        this.customer = customer;
        this.account = account;
        setInvestmentType(investmentType);
        setInvestmentAmount(investmentAmount);
        setStartDate(startDate);
        setStatus(status);
        setCurrentValue(currentValue);
    }

    @PrePersist
    @PreUpdate
    void normalize() {
        if (investmentType != null) investmentType = investmentType.trim();
        if (investmentType != null && investmentType.isBlank()) investmentType = null;
        if (currentValue == null && investmentAmount != null) {
            currentValue = investmentAmount;
        }
    }

    public Long getId() { return id; }
    public Customer getCustomer() { return customer; }
    public Account getAccount() { return account; }
    public String getInvestmentType() { return investmentType; }
    public BigDecimal getInvestmentAmount() { return investmentAmount; }
    public LocalDate getStartDate() { return startDate; }
    public InvestmentStatus getStatus() { return status; }
    public BigDecimal getCurrentValue() { return currentValue; }

    // No setters for customer/account (immutable)

    public void setInvestmentType(String investmentType) {
        this.investmentType = (investmentType == null) ? null : investmentType.trim();
    }

    public void setInvestmentAmount(BigDecimal investmentAmount) {
        this.investmentAmount = investmentAmount;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public void setStatus(InvestmentStatus status) {
        this.status = (status == null) ? InvestmentStatus.ACTIVE : status;
    }

    public void setCurrentValue(BigDecimal currentValue) {
        this.currentValue = currentValue;
    }
}
