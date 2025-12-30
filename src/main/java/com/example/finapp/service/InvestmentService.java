package com.example.finapp.service;

import com.example.finapp.entity.*;
import com.example.finapp.repository.AccountRepository;
import com.example.finapp.repository.InvestmentRepository;
import com.example.finapp.repository.TransactionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
public class InvestmentService {

    public record CreateInvestmentRequest(
            String investmentType,
            BigDecimal investmentAmount,
            LocalDate startDate,
            InvestmentStatus status,
            BigDecimal currentValue,
            String note
    ) {}

    public record UpdateInvestmentRequest(
            InvestmentStatus status,
            BigDecimal currentValue
    ) {}

    private final AccountRepository accounts;
    private final InvestmentRepository investments;
    private final TransactionRepository txRepo;

    public InvestmentService(AccountRepository accounts, InvestmentRepository investments, TransactionRepository txRepo) {
        this.accounts = accounts;
        this.investments = investments;
        this.txRepo = txRepo;
    }

    @Transactional(readOnly = true)
    public List<Investment> listByAccount(long accountId) {
        if (!accounts.existsById(accountId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
        }
        return investments.findByAccountId(accountId);
    }

    /**
     * Creates investment bound to account. Does NOT modify account owner.
     * Also creates a PURCHASE transaction (negative amount) on the same account.
     */
    @Transactional
    public Investment create(long accountId, CreateInvestmentRequest req) {
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));

        Customer owner = account.getCustomer();
        if (owner == null) {
            // Should not happen if DB is consistent, but keep a clear error.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account has no owner");
        }

        String type = req.investmentType() == null ? "" : req.investmentType().trim();
        if (type.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "investmentType is required");
        }

        BigDecimal amount = req.investmentAmount();
        if (amount == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "investmentAmount is required");
        }
        if (amount.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "investmentAmount must be > 0");
        }

        BigDecimal currentValue = (req.currentValue() == null) ? amount : req.currentValue();
        if (currentValue.signum() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "currentValue must be >= 0");
        }

        InvestmentStatus status = (req.status() == null) ? InvestmentStatus.ACTIVE : req.status();

        Investment inv = new Investment(
                owner,
                account,
                type,
                amount,
                req.startDate(),
                status,
                currentValue
        );
        Investment saved = investments.save(inv);

        // Cash outflow from account
        OffsetDateTime ts = OffsetDateTime.now(ZoneOffset.UTC);
        String note = (req.note() == null || req.note().isBlank()) ? ("INVESTMENT: " + type) : req.note().trim();
        Transaction tx = new Transaction(
                account,
                ts,
                TransactionType.PURCHASE,
                amount.negate(),
                "INVESTMENT",
                note
        );
        txRepo.save(tx);

        return saved;
    }

    @Transactional
    public Investment update(long investmentId, UpdateInvestmentRequest req) {
        Investment inv = investments.findById(investmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Investment not found"));

        if (req.status() != null) {
            inv.setStatus(req.status());
        }
        if (req.currentValue() != null) {
            if (req.currentValue().signum() < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "currentValue must be >= 0");
            }
            inv.setCurrentValue(req.currentValue());
        }

        return investments.save(inv);
    }

    @Transactional
    public void delete(long investmentId) {
        if (!investments.existsById(investmentId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Investment not found");
        }
        investments.deleteById(investmentId);
    }
}
