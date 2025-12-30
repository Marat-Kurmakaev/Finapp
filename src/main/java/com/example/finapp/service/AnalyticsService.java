package com.example.finapp.service;

import com.example.finapp.entity.Account;
import com.example.finapp.entity.Transaction;
import com.example.finapp.repository.AccountRepository;
import com.example.finapp.repository.TransactionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {

    public record AccountBalance(Long accountId, String code, String name, String currency, BigDecimal balance) {}
    public record GroupStat(String key, long count, BigDecimal total) {}

    private final AccountRepository accounts;
    private final TransactionRepository txRepo;
    private final Map<String, ForecastMethod> forecastMethods;

    public AnalyticsService(AccountRepository accounts, TransactionRepository txRepo, List<ForecastMethod> forecastMethods) {
        this.accounts = accounts;
        this.txRepo = txRepo;
        this.forecastMethods = forecastMethods.stream()
                .collect(Collectors.toUnmodifiableMap(ForecastMethod::id, m -> m));
    }

    // Баланс по каждому счёту: сумма amount по всем транзакциям
    // Important: touches t.getAccount().getId() (LAZY) => transactional
    @Transactional(readOnly = true)
    public List<AccountBalance> balances() {
        Map<Long, BigDecimal> sumByAccountId = txRepo.findAll().stream()
                .collect(Collectors.groupingBy(
                        t -> t.getAccount().getId(),
                        Collectors.mapping(Transaction::getAmount,
                                Collectors.reducing(BigDecimal.ZERO, BigDecimal::add))
                ));

        return accounts.findAll().stream()
                .sorted(Comparator.comparing(Account::getId))
                .map(a -> new AccountBalance(
                        a.getId(),
                        a.getCode(),
                        a.getName(),
                        a.getCurrency(),
                        sumByAccountId.getOrDefault(a.getId(), BigDecimal.ZERO)
                ))
                .toList();
    }

    // Статистика по типам транзакций: count и sum
    @Transactional(readOnly = true)
    public List<GroupStat> statsByType(LocalDate from, LocalDate toInclusive) {
        validatePeriod(from, toInclusive);

        List<Transaction> tx = filterByPeriod(txRepo.findAll(), from, toInclusive);

        return tx.stream()
                .collect(Collectors.groupingBy(
                        t -> t.getType().name(),
                        Collectors.collectingAndThen(Collectors.toList(), list -> {
                            long count = list.size();
                            BigDecimal total = list.stream()
                                    .map(Transaction::getAmount)
                                    .reduce(BigDecimal.ZERO, BigDecimal::add);
                            return new GroupStat(list.get(0).getType().name(), count, total);
                        })
                ))
                .values().stream()
                .sorted(Comparator.comparing(GroupStat::total).reversed())
                .toList();
    }

    // Суммы по категориям: count и sum
    @Transactional(readOnly = true)
    public List<GroupStat> totalsByCategory(LocalDate from, LocalDate toInclusive) {
        validatePeriod(from, toInclusive);

        List<Transaction> tx = filterByPeriod(txRepo.findAll(), from, toInclusive);

        return tx.stream()
                .collect(Collectors.groupingBy(
                        t -> normalizeCategory(t.getCategory()),
                        Collectors.collectingAndThen(Collectors.toList(), list -> {
                            long count = list.size();
                            BigDecimal total = list.stream()
                                    .map(Transaction::getAmount)
                                    .reduce(BigDecimal.ZERO, BigDecimal::add);
                            String key = normalizeCategory(list.get(0).getCategory());
                            return new GroupStat(key, count, total);
                        })
                ))
                .values().stream()
                .sorted(Comparator.comparing(GroupStat::total).reversed())
                .toList();
    }

    private static String normalizeCategory(String category) {
        if (category == null) return "";
        return category.trim();
    }

    private static void validatePeriod(LocalDate from, LocalDate toInclusive) {
        if (from == null || toInclusive == null) {
            throw new IllegalArgumentException("from and to are required");
        }
        if (toInclusive.isBefore(from)) {
            throw new IllegalArgumentException("to must be >= from");
        }
    }

    private static List<Transaction> filterByPeriod(List<Transaction> tx, LocalDate from, LocalDate toInclusive) {
        OffsetDateTime fromTs = from.atStartOfDay().atOffset(ZoneOffset.UTC);
        OffsetDateTime toTs = toInclusive.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC); // upper bound exclusive
        return tx.stream()
                .filter(t -> !t.getTs().isBefore(fromTs) && t.getTs().isBefore(toTs))
                .toList();
    }

    /**
     * Forecast account balance for the next N days using a selected method ("lr" or "ma").
     * History is taken as daily balances within [from..to].
     */
    @Transactional(readOnly = true)
    public List<ForecastPoint> balanceForecast(long accountId,
                                               LocalDate from,
                                               LocalDate toInclusive,
                                               int horizonDays,
                                               String methodId) {
        validatePeriod(from, toInclusive);

        if (!accounts.existsById(accountId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
        }

        if (horizonDays < 1 || horizonDays > 365) {
            throw new IllegalArgumentException("horizon must be 1..365");
        }

        ForecastMethod method = forecastMethods.get(methodId);
        if (method == null) {
            throw new IllegalArgumentException("Unknown method: " + methodId + " (use lr or ma)");
        }

        List<Transaction> all = txRepo.findByAccountIdOrderByTsDesc(accountId);

        Map<LocalDate, BigDecimal> sumByDate = all.stream()
                .collect(Collectors.groupingBy(
                        t -> t.getTs().toLocalDate(),
                        Collectors.mapping(Transaction::getAmount,
                                Collectors.reducing(BigDecimal.ZERO, BigDecimal::add))
                ));

        BigDecimal balance = all.stream()
                .filter(t -> t.getTs().toLocalDate().isBefore(from))
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long days = ChronoUnit.DAYS.between(from, toInclusive) + 1;
        if (days < 2) {
            throw new IllegalArgumentException("History range must contain at least 2 days");
        }

        List<BigDecimal> history = new ArrayList<>((int) days);
        for (LocalDate d = from; !d.isAfter(toInclusive); d = d.plusDays(1)) {
            balance = balance.add(sumByDate.getOrDefault(d, BigDecimal.ZERO));
            history.add(balance);
        }

        List<BigDecimal> predicted = method.forecast(history, horizonDays);

        List<ForecastPoint> out = new ArrayList<>(horizonDays);
        LocalDate start = toInclusive.plusDays(1);
        for (int i = 0; i < horizonDays; i++) {
            out.add(new ForecastPoint(start.plusDays(i), predicted.get(i), method.id()));
        }
        return out;
    }
}
