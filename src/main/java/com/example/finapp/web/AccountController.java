package com.example.finapp.web;

import com.example.finapp.entity.Account;
import com.example.finapp.entity.AccountStatus;
import com.example.finapp.entity.Customer;
import com.example.finapp.repository.AccountRepository;
import com.example.finapp.repository.CustomerRepository;
import com.example.finapp.repository.InvestmentRepository;
import com.example.finapp.repository.TransactionRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    public record CreateAccountRequest(
            @NotNull Long customerId,
            @NotBlank
            @Pattern(regexp = "^[A-Za-z0-9_]{2,16}$", message = "Code must be 2..16 chars: letters, digits, _")
            String code,
            @NotBlank String name,
            @NotBlank @Pattern(regexp = "^[A-Za-z]{3}$") String currency
    ) {}

    public record UpdateAccountRequest(
            @NotBlank String name,
            @NotBlank @Pattern(regexp = "^[A-Za-z]{3}$") String currency,
            AccountStatus status
    ) {}

    private final AccountRepository accounts;
    private final CustomerRepository customers;
    private final TransactionRepository txRepo;
    private final InvestmentRepository invRepo;

    public AccountController(AccountRepository accounts,
                             CustomerRepository customers,
                             TransactionRepository txRepo,
                             InvestmentRepository invRepo) {
        this.accounts = accounts;
        this.customers = customers;
        this.txRepo = txRepo;
        this.invRepo = invRepo;
    }

    @GetMapping
    public List<Account> list() {
        return accounts.findAll().stream()
                .sorted(Comparator.comparing(Account::getId))
                .toList();
    }

    @GetMapping("/{id}")
    public Account get(@PathVariable long id) {
        return accounts.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
    }

    /**
     * Creates an account for a customer.
     * Owner is immutable: there is no endpoint to change customerId.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Account create(@Valid @RequestBody CreateAccountRequest req) {
        String code = req.code().trim().toUpperCase();
        if (accounts.existsByCodeIgnoreCase(code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account code already exists");
        }

        Customer owner = customers.findById(req.customerId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));

        Account a = new Account(owner, code, req.name().trim(), req.currency().trim().toUpperCase(), AccountStatus.ACTIVE);
        return accounts.save(a);
    }

    @PutMapping("/{id}")
    public Account update(@PathVariable long id, @Valid @RequestBody UpdateAccountRequest req) {
        Account a = accounts.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));

        a.setName(req.name());
        a.setCurrency(req.currency());
        if (req.status() != null) a.setStatus(req.status());

        return accounts.save(a);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        if (!accounts.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
        }
        if (txRepo.existsByAccountId(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Account cannot be deleted because it has transactions. Delete transactions first."
            );
        }
        if (invRepo.existsByAccountId(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Account cannot be deleted because it has investments. Delete investments first."
            );
        }
        accounts.deleteById(id);
    }
}
