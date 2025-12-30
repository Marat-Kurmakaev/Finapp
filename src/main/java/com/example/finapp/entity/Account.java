package com.example.finapp.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    @JsonIgnore
    private Customer customer;

    @NotBlank
    @Pattern(regexp = "^[A-Za-z0-9_]{2,16}$", message = "Code must be 2..16 chars: letters, digits, _")
    @Column(nullable = false, unique = true, length = 16)
    private String code;

    @NotBlank
    @Column(nullable = false)
    private String name;

    @NotBlank
    @Pattern(regexp = "^[A-Za-z]{3}$", message = "Currency must be 3 letters, e.g. RUB")
    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status = AccountStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public Account() {}

    public Account(Customer customer, String code, String name, String currency, AccountStatus status) {
        this.customer = customer;
        setCode(code);
        setName(name);
        setCurrency(currency);
        setStatus(status);
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        }
        if (code != null) code = code.trim().toUpperCase();
        if (currency != null) currency = currency.trim().toUpperCase();
        if (name != null) name = name.trim();
        if (status == null) status = AccountStatus.ACTIVE;
    }

    public Long getId() { return id; }
    public Customer getCustomer() { return customer; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getCurrency() { return currency; }
    public AccountStatus getStatus() { return status; }
    public OffsetDateTime getCreatedAt() { return createdAt; }


    public void setCode(String code) {
        this.code = (code == null) ? null : code.trim().toUpperCase();
    }

    public void setName(String name) {
        this.name = (name == null) ? null : name.trim();
    }

    public void setCurrency(String currency) {
        this.currency = (currency == null) ? null : currency.trim().toUpperCase();
    }

    public void setStatus(AccountStatus status) {
        this.status = (status == null) ? AccountStatus.ACTIVE : status;
    }
}
