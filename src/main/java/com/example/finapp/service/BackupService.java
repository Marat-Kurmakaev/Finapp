package com.example.finapp.service;

import com.example.finapp.entity.*;
import com.example.finapp.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class BackupService {

    /**
     * Backup is intentionally a stable “data contract” for this project.
     * For customers/accounts we use stable keys (email, accountCode).
     * For portfolios there is no natural stable key, so we use an internal reference (portfolioRef)
     * that is unique within the backup file and used by stock rows.
     */
    public record Backup(
            List<CustomerRow> customers,
            List<AccountRow> accounts,
            List<PortfolioRow> portfolios,
            List<StockRow> stocks,
            List<InvestmentRow> investments,
            List<TxRow> transactions
    ) {}

    public record CustomerRow(String email, String firstName, String lastName, String phone, String address) {}

    public record AccountRow(String code, String name, String currency, AccountStatus status, String customerEmail) {}

    public record PortfolioRow(
            String portfolioRef,
            String customerEmail,
            BigDecimal totalValue,
            OffsetDateTime lastUpdated
    ) {}

    public record StockRow(
            String portfolioRef,
            String stockSymbol,
            String companyName,
            BigDecimal marketPrice,
            Integer quantity,
            BigDecimal previousMonthPrice
    ) {}

    public record InvestmentRow(
            String accountCode,
            String investmentType,
            BigDecimal investmentAmount,
            LocalDate startDate,
            InvestmentStatus status,
            BigDecimal currentValue
    ) {}

    public record TxRow(
            String accountCode,
            OffsetDateTime ts,
            TransactionType type,
            BigDecimal amount,
            String category,
            String note
    ) {}

    private final CustomerRepository customers;
    private final AccountRepository accounts;
    private final PortfolioRepository portfolios;
    private final StockRepository stocks;
    private final InvestmentRepository investments;
    private final TransactionRepository txRepo;
    private final ObjectMapper mapper;

    public BackupService(CustomerRepository customers,
                         AccountRepository accounts,
                         PortfolioRepository portfolios,
                         StockRepository stocks,
                         InvestmentRepository investments,
                         TransactionRepository txRepo,
                         ObjectMapper mapper) {
        this.customers = customers;
        this.accounts = accounts;
        this.portfolios = portfolios;
        this.stocks = stocks;
        this.investments = investments;
        this.txRepo = txRepo;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public Path exportTo(Path file) throws IOException {
        Objects.requireNonNull(file, "file");
        Path target = file.toAbsolutePath().normalize();

        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        List<CustomerRow> cust = customers.findAll().stream()
                .sorted(Comparator.comparing(Customer::getId))
                .map(c -> new CustomerRow(
                        c.getEmail(),
                        c.getFirstName(),
                        c.getLastName(),
                        c.getPhone(),
                        c.getAddress()
                ))
                .toList();

        List<AccountRow> acc = accounts.findAll().stream()
                .sorted(Comparator.comparing(Account::getId))
                .map(a -> new AccountRow(
                        a.getCode(),
                        a.getName(),
                        a.getCurrency(),
                        a.getStatus(),
                        a.getCustomer().getEmail()
                ))
                .toList();

        // Portfolios: generate deterministic refs within this backup
        Map<Long, String> portfolioIdToRef = new HashMap<>();
        List<PortfolioRow> port = portfolios.findAll().stream()
                .sorted(Comparator.comparing(Portfolio::getId))
                .map(pf -> {
                    String ref = "P" + pf.getId();
                    portfolioIdToRef.put(pf.getId(), ref);
                    return new PortfolioRow(
                            ref,
                            pf.getCustomer().getEmail(),
                            pf.getTotalValue(),
                            pf.getLastUpdated()
                    );
                })
                .toList();

        List<StockRow> stockRows = stocks.findAll().stream()
                .sorted(Comparator.comparing(Stock::getId))
                .map(s -> new StockRow(
                        portfolioIdToRef.getOrDefault(s.getPortfolio().getId(), ""),
                        s.getStockSymbol(),
                        s.getCompanyName(),
                        s.getMarketPrice(),
                        s.getQuantity(),
                        s.getPreviousMonthPrice()
                ))
                .toList();

        List<InvestmentRow> inv = investments.findAll().stream()
                .sorted(Comparator.comparing(Investment::getId))
                .map(i -> new InvestmentRow(
                        i.getAccount().getCode(),
                        i.getInvestmentType(),
                        i.getInvestmentAmount(),
                        i.getStartDate(),
                        i.getStatus(),
                        i.getCurrentValue()
                ))
                .toList();

        // Important: touches t.getAccount().getCode() (LAZY) => method must be transactional
        List<TxRow> tx = txRepo.findAllByOrderByTsDesc().stream()
                .map(t -> new TxRow(
                        t.getAccount().getCode(),
                        t.getTs(),
                        t.getType(),
                        t.getAmount(),
                        t.getCategory(),
                        t.getNote()
                ))
                .toList();

        Backup payload = new Backup(cust, acc, port, stockRows, inv, tx);

        // Write atomically to avoid corrupting an existing backup on partial write/crash.
        Path tmp = (parent != null)
                ? Files.createTempFile(parent, "backup-", ".json")
                : Files.createTempFile("backup-", ".json");

        try {
            mapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), payload);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }

        return target;
    }

    @Transactional
    public void importFrom(Path file) throws IOException {
        Objects.requireNonNull(file, "file");
        Path source = file.toAbsolutePath().normalize();

        if (!Files.exists(source)) {
            throw new NoSuchFileException(source.toString());
        }

        Backup backup = mapper.readValue(source.toFile(), Backup.class);
        if (backup == null) {
            throw new IllegalArgumentException("Backup file is empty");
        }

        requireArray(backup.customers(), "customers");
        requireArray(backup.accounts(), "accounts");
        requireArray(backup.portfolios(), "portfolios");
        requireArray(backup.stocks(), "stocks");
        requireArray(backup.investments(), "investments");
        requireArray(backup.transactions(), "transactions");

        // Normalize & validate customers
        Map<String, CustomerRow> uniqCustomers = new LinkedHashMap<>();
        for (CustomerRow r : backup.customers()) {
            if (r == null) continue;
            String email = normEmail(r.email());
            if (email.isEmpty()) {
                throw new IllegalArgumentException("Customer email is empty in backup");
            }
            if (uniqCustomers.containsKey(email)) {
                throw new IllegalArgumentException("Duplicate customer email in backup: " + email);
            }
            uniqCustomers.put(email, new CustomerRow(
                    email,
                    reqTrim(r.firstName(), "Customer firstName is required"),
                    reqTrim(r.lastName(), "Customer lastName is required"),
                    optTrim(r.phone()),
                    optTrim(r.address())
            ));
        }
        if (uniqCustomers.isEmpty()) {
            throw new IllegalArgumentException("Backup must contain at least one customer");
        }

        // Normalize & validate accounts
        Map<String, AccountRow> uniqAccounts = new LinkedHashMap<>();
        for (AccountRow r : backup.accounts()) {
            if (r == null) continue;
            String code = normCode(r.code());
            if (code.isEmpty()) {
                throw new IllegalArgumentException("Account code is empty in backup");
            }
            if (uniqAccounts.containsKey(code)) {
                throw new IllegalArgumentException("Duplicate account code in backup: " + code);
            }
            String ownerEmail = normEmail(r.customerEmail());
            if (!uniqCustomers.containsKey(ownerEmail)) {
                throw new IllegalArgumentException("Account references unknown customerEmail: " + ownerEmail + " (accountCode=" + code + ")");
            }
            uniqAccounts.put(code, new AccountRow(
                    code,
                    reqTrim(r.name(), "Account name is required"),
                    normCur(r.currency()),
                    (r.status() == null ? AccountStatus.ACTIVE : r.status()),
                    ownerEmail
            ));
        }
        if (uniqAccounts.isEmpty()) {
            throw new IllegalArgumentException("Backup must contain at least one account");
        }

        // Normalize & validate portfolios
        Map<String, PortfolioRow> uniqPortfolios = new LinkedHashMap<>();
        for (PortfolioRow r : backup.portfolios()) {
            if (r == null) continue;
            String ref = reqTrim(r.portfolioRef(), "Portfolio portfolioRef is required");
            if (uniqPortfolios.containsKey(ref)) {
                throw new IllegalArgumentException("Duplicate portfolioRef in backup: " + ref);
            }
            String ownerEmail = normEmail(r.customerEmail());
            if (!uniqCustomers.containsKey(ownerEmail)) {
                throw new IllegalArgumentException("Portfolio references unknown customerEmail: " + ownerEmail + " (portfolioRef=" + ref + ")");
            }
            BigDecimal tv = (r.totalValue() == null) ? BigDecimal.ZERO : r.totalValue();
            if (tv.scale() > 2) {
                throw new IllegalArgumentException("Portfolio totalValue has more than 2 decimal places (portfolioRef=" + ref + ")");
            }
            uniqPortfolios.put(ref, new PortfolioRow(ref, ownerEmail, tv, r.lastUpdated()));
        }

        // Validate stocks
        List<StockRow> stockRows = backup.stocks().stream().filter(Objects::nonNull).toList();
        for (StockRow s : stockRows) {
            String pref = reqTrim(s.portfolioRef(), "Stock portfolioRef is required");
            if (!uniqPortfolios.containsKey(pref)) {
                throw new IllegalArgumentException("Stock references unknown portfolioRef: " + pref);
            }
            if (s.stockSymbol() == null || s.stockSymbol().trim().isEmpty()) {
                throw new IllegalArgumentException("Stock symbol is empty (portfolioRef=" + pref + ")");
            }
            if (s.companyName() == null || s.companyName().trim().isEmpty()) {
                throw new IllegalArgumentException("Stock companyName is empty (portfolioRef=" + pref + ")");
            }
            if (s.marketPrice() == null) {
                throw new IllegalArgumentException("Stock marketPrice is null (portfolioRef=" + pref + ")");
            }
            if (s.marketPrice().scale() > 2) {
                throw new IllegalArgumentException("Stock marketPrice has more than 2 decimal places (portfolioRef=" + pref + ")");
            }
            if (s.quantity() == null || s.quantity() < 0) {
                throw new IllegalArgumentException("Stock quantity must be >= 0 (portfolioRef=" + pref + ")");
            }
            if (s.previousMonthPrice() != null && s.previousMonthPrice().scale() > 2) {
                throw new IllegalArgumentException("Stock previousMonthPrice has more than 2 decimal places (portfolioRef=" + pref + ")");
            }
        }

        // Validate investments
        List<InvestmentRow> invRows = backup.investments().stream().filter(Objects::nonNull).toList();
        for (InvestmentRow r : invRows) {
            String accCode = normCode(r.accountCode());
            if (!uniqAccounts.containsKey(accCode)) {
                throw new IllegalArgumentException("Investment references unknown accountCode: " + accCode);
            }
            if (r.investmentType() == null || r.investmentType().trim().isEmpty()) {
                throw new IllegalArgumentException("Investment type is empty (accountCode=" + accCode + ")");
            }
            if (r.investmentAmount() == null) {
                throw new IllegalArgumentException("Investment amount is null (accountCode=" + accCode + ")");
            }
            if (r.investmentAmount().scale() > 2) {
                throw new IllegalArgumentException("Investment amount has more than 2 decimal places (accountCode=" + accCode + ")");
            }
            if (r.currentValue() == null) {
                throw new IllegalArgumentException("Investment currentValue is null (accountCode=" + accCode + ")");
            }
            if (r.currentValue().scale() > 2) {
                throw new IllegalArgumentException("Investment currentValue has more than 2 decimal places (accountCode=" + accCode + ")");
            }
        }

        // Validate transactions
        List<TxRow> txRows = backup.transactions().stream().filter(Objects::nonNull).toList();
        for (TxRow t : txRows) {
            String code = normCode(t.accountCode());
            if (code.isEmpty()) {
                throw new IllegalArgumentException("Transaction accountCode is empty in backup");
            }
            if (!uniqAccounts.containsKey(code)) {
                throw new IllegalArgumentException("Transactions reference unknown accountCode: " + code);
            }
            if (t.ts() == null) {
                throw new IllegalArgumentException("Transaction ts is null (accountCode=" + code + ")");
            }
            if (t.type() == null) {
                throw new IllegalArgumentException("Transaction type is null (accountCode=" + code + ", ts=" + t.ts() + ")");
            }
            if (t.amount() == null) {
                throw new IllegalArgumentException("Transaction amount is null (accountCode=" + code + ", ts=" + t.ts() + ")");
            }
            if (t.amount().scale() > 2) {
                throw new IllegalArgumentException("Transaction amount has more than 2 decimal places (accountCode=" + code + ", ts=" + t.ts() + ")");
            }
            if (t.category() == null || t.category().trim().isEmpty()) {
                throw new IllegalArgumentException("Transaction category is empty (accountCode=" + code + ")");
            }
        }

        // Wipe data (correct order)
        txRepo.deleteAllInBatch();
        investments.deleteAllInBatch();
        stocks.deleteAllInBatch();
        portfolios.deleteAllInBatch();
        accounts.deleteAllInBatch();
        customers.deleteAllInBatch();

        // Insert customers
        Map<String, Customer> customerByEmail = new HashMap<>();
        for (CustomerRow r : uniqCustomers.values()) {
            Customer c = new Customer(r.firstName(), r.lastName(), r.email(), r.phone(), r.address());
            customerByEmail.put(r.email(), customers.save(c));
        }

        // Insert accounts
        Map<String, Account> accountByCode = new HashMap<>();
        for (AccountRow r : uniqAccounts.values()) {
            Customer owner = customerByEmail.get(r.customerEmail());
            if (owner == null) {
                throw new IllegalArgumentException("Unknown customerEmail: " + r.customerEmail());
            }
            Account a = new Account(owner, r.code(), r.name(), r.currency(), r.status());
            accountByCode.put(a.getCode(), accounts.save(a));
        }

        // Insert portfolios
        Map<String, Portfolio> portfolioByRef = new HashMap<>();
        for (PortfolioRow r : uniqPortfolios.values()) {
            Customer owner = customerByEmail.get(r.customerEmail());
            if (owner == null) {
                throw new IllegalArgumentException("Unknown customerEmail: " + r.customerEmail());
            }
            Portfolio pf = new Portfolio(owner, BigDecimal.ZERO, r.lastUpdated());
            portfolioByRef.put(r.portfolioRef(), portfolios.save(pf));
        }

        // Insert stocks
        for (StockRow s : stockRows) {
            Portfolio pf = portfolioByRef.get(s.portfolioRef());
            if (pf == null) {
                throw new IllegalArgumentException("Unknown portfolioRef: " + s.portfolioRef());
            }
            Stock st = new Stock(
                    pf,
                    s.stockSymbol().trim(),
                    s.companyName().trim(),
                    s.marketPrice(),
                    s.quantity(),
                    s.previousMonthPrice()
            );
            stocks.save(st);
        }

        // Recalculate portfolio totals to be consistent with stocks
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        for (Portfolio pf : portfolioByRef.values()) {
            BigDecimal total = stocks.findByPortfolioId(pf.getId()).stream()
                    .map(s -> s.getMarketPrice().multiply(BigDecimal.valueOf(s.getQuantity())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            pf.setTotalValue(total);
            if (pf.getLastUpdated() == null) {
                pf.setLastUpdated(now);
            }
            portfolios.save(pf);
        }

        // Insert investments
        for (InvestmentRow r : invRows) {
            Account acc = accountByCode.get(normCode(r.accountCode()));
            if (acc == null) {
                throw new IllegalArgumentException("Unknown accountCode: " + r.accountCode());
            }
            Investment inv = new Investment(
                    acc.getCustomer(),
                    acc,
                    r.investmentType().trim(),
                    r.investmentAmount(),
                    r.startDate(),
                    (r.status() == null ? InvestmentStatus.ACTIVE : r.status()),
                    r.currentValue()
            );
            investments.save(inv);
        }

        // Insert transactions
        for (TxRow t : txRows) {
            Account acc = accountByCode.get(normCode(t.accountCode()));
            if (acc == null) {
                throw new IllegalArgumentException("Unknown accountCode: " + t.accountCode());
            }
            Transaction tx = new Transaction(
                    acc,
                    t.ts(),
                    t.type(),
                    t.amount(),
                    t.category().trim(),
                    normalizeNote(t.note())
            );
            txRepo.save(tx);
        }
    }

    private static void requireArray(Object arr, String name) {
        if (arr == null) throw new IllegalArgumentException("Backup has no " + name + " array");
    }

    private static String normCode(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }

    private static String normEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    private static String normCur(String cur) {
        String c = (cur == null ? "" : cur.trim().toUpperCase());
        if (!c.matches("^[A-Z]{3}$")) {
            throw new IllegalArgumentException("Invalid currency in backup: " + cur);
        }
        return c;
    }

    private static String normalizeNote(String note) {
        if (note == null) return null;
        String n = note.trim();
        return n.isEmpty() ? null : n;
    }

    private static String reqTrim(String value, String err) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(err);
        return value.trim();
    }

    private static String optTrim(String value) {
        if (value == null) return null;
        String v = value.trim();
        return v.isEmpty() ? null : v;
    }
}
