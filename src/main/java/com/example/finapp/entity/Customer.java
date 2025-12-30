package com.example.finapp.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "customers")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(name = "first_name", nullable = false)
    private String firstName;

    @NotBlank
    @Column(name = "last_name", nullable = false)
    private String lastName;

    @Email
    @NotBlank
    @Column(nullable = false, unique = true)
    private String email;

    @Column
    private String phone;

    @Column
    private String address;

    @Column(name = "created_at", insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @JsonIgnore
    @OneToMany(mappedBy = "customer", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Portfolio> portfolios = new ArrayList<>();

    @JsonIgnore
    @OneToMany(mappedBy = "customer", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Investment> investments = new ArrayList<>();

    public Customer() {}

    public Customer(String firstName, String lastName, String email, String phone, String address) {
        setFirstName(firstName);
        setLastName(lastName);
        setEmail(email);
        setPhone(phone);
        setAddress(address);
    }

    @PrePersist
    @PreUpdate
    void normalize() {
        if (firstName != null) firstName = firstName.trim();
        if (lastName != null) lastName = lastName.trim();
        if (email != null) email = email.trim().toLowerCase();
        if (phone != null) {
            phone = phone.trim();
            if (phone.isBlank()) phone = null;
        }
        if (address != null) {
            address = address.trim();
            if (address.isBlank()) address = null;
        }
    }

    public Long getId() { return id; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getAddress() { return address; }
    public OffsetDateTime getCreatedAt() { return createdAt; }

    public List<Portfolio> getPortfolios() { return portfolios; }
    public List<Investment> getInvestments() { return investments; }

    public void setFirstName(String firstName) {
        this.firstName = (firstName == null) ? null : firstName.trim();
    }

    public void setLastName(String lastName) {
        this.lastName = (lastName == null) ? null : lastName.trim();
    }

    public void setEmail(String email) {
        this.email = (email == null) ? null : email.trim().toLowerCase();
    }

    public void setPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            this.phone = null;
        } else {
            this.phone = phone.trim();
        }
    }

    public void setAddress(String address) {
        if (address == null || address.isBlank()) {
            this.address = null;
        } else {
            this.address = address.trim();
        }
    }
}
