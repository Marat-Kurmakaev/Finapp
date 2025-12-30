package com.example.finapp.web;

import com.example.finapp.entity.Account;
import com.example.finapp.entity.AccountStatus;
import com.example.finapp.entity.Customer;
import com.example.finapp.repository.AccountRepository;
import com.example.finapp.repository.CustomerRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {

    public record CreateCustomerRequest(
            @NotBlank String firstName,
            @NotBlank String lastName,
            @Email @NotBlank String email,
            String phone,
            String address
    ) {}

    public record UpdateCustomerRequest(
            @NotBlank String firstName,
            @NotBlank String lastName,
            @Email @NotBlank String email,
            String phone,
            String address
    ) {}

    public record CreateCustomerAccountRequest(
            @NotBlank
            @Pattern(regexp = "^[A-Za-z0-9_]{2,16}$", message = "Code must be 2..16 chars: letters, digits, _")
            String code,
            @NotBlank String name,
            @NotBlank @Pattern(regexp = "^[A-Za-z]{3}$") String currency
    ) {}

    private final CustomerRepository customers;
    private final AccountRepository accounts;

    public CustomerController(CustomerRepository customers, AccountRepository accounts) {
        this.customers = customers;
        this.accounts = accounts;
    }

    @GetMapping
    public List<Customer> list() {
        return customers.findAll();
    }

    @GetMapping("/{id}")
    public Customer get(@PathVariable long id) {
        return customers.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Customer create(@Valid @RequestBody CreateCustomerRequest req) {
        if (customers.existsByEmailIgnoreCase(req.email().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }
        Customer c = new Customer(
                req.firstName().trim(),
                req.lastName().trim(),
                req.email().trim().toLowerCase(),
                req.phone() == null ? null : req.phone().trim(),
                req.address() == null ? null : req.address().trim()
        );
        return customers.save(c);
    }

    @PutMapping("/{id}")
    public Customer update(@PathVariable long id, @Valid @RequestBody UpdateCustomerRequest req) {
        Customer c = customers.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));

        String email = req.email().trim();
        if (!c.getEmail().equalsIgnoreCase(email) && customers.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }

        c.setFirstName(req.firstName().trim());
        c.setLastName(req.lastName().trim());
        c.setEmail(email.toLowerCase());
        c.setPhone(req.phone() == null ? null : req.phone().trim());
        c.setAddress(req.address() == null ? null : req.address().trim());
        return customers.save(c);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        if (!customers.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found");
        }
        customers.deleteById(id);
    }

    /**
     * Convenience endpoint: create an account under a customer.
     * Owner is immutable.
     */
    @PostMapping("/{customerId}/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public Account createAccount(@PathVariable long customerId, @Valid @RequestBody CreateCustomerAccountRequest req) {
        Customer owner = customers.findById(customerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));

        String code = req.code().trim().toUpperCase();
        if (accounts.existsByCodeIgnoreCase(code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account code already exists");
        }

        Account a = new Account(owner, code, req.name().trim(), req.currency().trim().toUpperCase(), AccountStatus.ACTIVE);
        return accounts.save(a);
    }

    @GetMapping("/{customerId}/accounts")
    public List<Account> listAccounts(@PathVariable long customerId) {
        if (!customers.existsById(customerId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found");
        }
        return accounts.findByCustomerIdOrderByIdAsc(customerId);
    }
}
