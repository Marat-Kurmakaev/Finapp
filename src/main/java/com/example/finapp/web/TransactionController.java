package com.example.finapp.web;

import com.example.finapp.entity.Account;
import com.example.finapp.entity.Transaction;
import com.example.finapp.entity.TransactionType;
import com.example.finapp.repository.AccountRepository;
import com.example.finapp.repository.TransactionRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

@RestController
public class TransactionController {

    public record CreateTxRequest(
            @NotNull LocalDate date,
            @NotNull TransactionType type,
            @NotNull @Digits(integer = 12, fraction = 2) BigDecimal amount,
            @NotBlank String category,
            String note
    ) {}

    public record UpdateTxRequest(
            @NotNull LocalDate date,
            @NotNull TransactionType type,
            @NotNull @Digits(integer = 12, fraction = 2) BigDecimal amount,
            @NotBlank String category,
            String note
    ) {}

    private final AccountRepository accounts;
    private final TransactionRepository txRepo;

    public TransactionController(AccountRepository accounts, TransactionRepository txRepo) {
        this.accounts = accounts;
        this.txRepo = txRepo;
    }

    // Search/filter: from/to/category/type
    @GetMapping("/api/accounts/{accountId}/transactions")
    public List<Transaction> list(
            @PathVariable long accountId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) TransactionType type
    ) {
        if (!accounts.existsById(accountId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
        }

        List<Transaction> base = txRepo.findByAccountIdOrderByTsDesc(accountId);

        return base.stream()
                .filter(t -> from == null || !t.getTs().isBefore(from.atStartOfDay().atOffset(ZoneOffset.UTC)))
                .filter(t -> to == null || t.getTs().isBefore(to.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC)))
                .filter(t -> category == null || category.isBlank() || t.getCategory().equalsIgnoreCase(category.trim()))
                .filter(t -> type == null || t.getType() == type)
                .toList();
    }

    @PostMapping("/api/accounts/{accountId}/transactions")
    @ResponseStatus(HttpStatus.CREATED)
    public Transaction add(@PathVariable long accountId, @Valid @RequestBody CreateTxRequest req) {
        Account acc = accounts.findById(accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));

        OffsetDateTime ts = req.date().atStartOfDay().atOffset(ZoneOffset.UTC);
        Transaction t = new Transaction(
                acc, ts, req.type(), req.amount(), req.category().trim(),
                (req.note() == null || req.note().isBlank()) ? null : req.note().trim()
        );
        return txRepo.save(t);
    }

    @PutMapping("/api/transactions/{id}")
    public Transaction update(@PathVariable long id, @Valid @RequestBody UpdateTxRequest req) {
        Transaction t = txRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found"));

        t.setTs(req.date().atStartOfDay().atOffset(ZoneOffset.UTC));
        t.setType(req.type());
        t.setAmount(req.amount());
        t.setCategory(req.category());
        t.setNote(req.note());

        return txRepo.save(t);
    }

    @DeleteMapping("/api/transactions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        if (!txRepo.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found");
        }
        txRepo.deleteById(id);
    }
}
