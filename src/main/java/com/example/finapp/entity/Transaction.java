package com.example.finapp.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    @JsonIgnore // important: avoid recursion / LAZY serialization
    private Account account;

    @NotNull
    @Column(name = "ts", nullable = false)
    private OffsetDateTime ts;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionType type;

    @NotNull
    @Digits(integer = 12, fraction = 2, message = "Amount must have up to 2 decimal places")
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @NotBlank
    @Column(nullable = false)
    private String category;

    @Column
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public Transaction() {}

    public Transaction(Account account,
                       OffsetDateTime ts,
                       TransactionType type,
                       BigDecimal amount,
                       String category,
                       String note) {
        this.account = account;
        setTs(ts);
        setType(type);
        setAmount(amount);
        setCategory(category);
        setNote(note);
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        }
        if (category != null) category = category.trim();
        if (note != null && note.isBlank()) note = null;
    }

    public Long getId() { return id; }
    public Account getAccount() { return account; }
    public OffsetDateTime getTs() { return ts; }
    public TransactionType getType() { return type; }
    public BigDecimal getAmount() { return amount; }
    public String getCategory() { return category; }
    public String getNote() { return note; }
    public OffsetDateTime getCreatedAt() { return createdAt; }

    public void setTs(OffsetDateTime ts) { this.ts = ts; }
    public void setType(TransactionType type) { this.type = type; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public void setCategory(String category) {
        this.category = (category == null) ? null : category.trim();
    }

    public void setNote(String note) {
        if (note == null || note.isBlank()) {
            this.note = null;
        } else {
            this.note = note.trim();
        }
    }
}
