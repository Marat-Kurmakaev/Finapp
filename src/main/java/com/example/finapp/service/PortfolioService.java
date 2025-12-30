package com.example.finapp.service;

import com.example.finapp.entity.Customer;
import com.example.finapp.entity.Portfolio;
import com.example.finapp.entity.Stock;
import com.example.finapp.repository.CustomerRepository;
import com.example.finapp.repository.PortfolioRepository;
import com.example.finapp.repository.StockRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;

@Service
public class PortfolioService {

    public record PortfolioSummary(
            Long id,
            Long customerId,
            BigDecimal totalValue,
            OffsetDateTime lastUpdated,
            int stocksCount,
            BigDecimal monthDelta
    ) {}

    public record StockDto(
            Long id,
            String stockSymbol,
            String companyName,
            BigDecimal marketPrice,
            Integer quantity,
            BigDecimal previousMonthPrice
    ) {}

    public record PortfolioDetail(
            Long id,
            Long customerId,
            BigDecimal totalValue,
            OffsetDateTime lastUpdated,
            BigDecimal monthDelta,
            List<StockDto> stocks
    ) {}

    public record CreateStockRequest(
            String stockSymbol,
            String companyName,
            BigDecimal marketPrice,
            Integer quantity,
            BigDecimal previousMonthPrice
    ) {}

    public record UpdateStockRequest(
            BigDecimal marketPrice,
            Integer quantity,
            BigDecimal previousMonthPrice
    ) {}

    private final CustomerRepository customers;
    private final PortfolioRepository portfolios;
    private final StockRepository stocks;

    public PortfolioService(CustomerRepository customers, PortfolioRepository portfolios, StockRepository stocks) {
        this.customers = customers;
        this.portfolios = portfolios;
        this.stocks = stocks;
    }

    @Transactional(readOnly = true)
    public List<PortfolioSummary> listByCustomer(long customerId) {
        if (!customers.existsById(customerId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found");
        }

        return portfolios.findByCustomerId(customerId).stream()
                .sorted(Comparator.comparing(Portfolio::getId))
                .map(p -> {
                    List<Stock> list = stocks.findByPortfolioId(p.getId());
                    Totals totals = computeTotals(list);
                    return new PortfolioSummary(
                            p.getId(),
                            customerId,
                            p.getTotalValue(),
                            p.getLastUpdated(),
                            list.size(),
                            totals.monthDelta
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public PortfolioDetail getDetail(long portfolioId) {
        Portfolio p = portfolios.findById(portfolioId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Portfolio not found"));

        List<Stock> list = stocks.findByPortfolioId(p.getId()).stream()
                .sorted(Comparator.comparing(Stock::getId))
                .toList();

        Totals totals = computeTotals(list);

        List<StockDto> dtos = list.stream()
                .map(this::toDto)
                .toList();

        return new PortfolioDetail(
                p.getId(),
                p.getCustomer().getId(),
                p.getTotalValue(),
                p.getLastUpdated(),
                totals.monthDelta,
                dtos
        );
    }

    @Transactional
    public PortfolioDetail createPortfolio(long customerId) {
        Customer owner = customers.findById(customerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));

        Portfolio p = new Portfolio(owner);
        portfolios.save(p);
        // portfolio starts empty; totals are 0
        return getDetail(p.getId());
    }

    @Transactional
    public void deletePortfolio(long portfolioId) {
        if (!portfolios.existsById(portfolioId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Portfolio not found");
        }
        portfolios.deleteById(portfolioId);
    }

    @Transactional(readOnly = true)
    public List<StockDto> listStocks(long portfolioId) {
        if (!portfolios.existsById(portfolioId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Portfolio not found");
        }

        return stocks.findByPortfolioId(portfolioId).stream()
                .sorted(Comparator.comparing(Stock::getId))
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public StockDto addStock(long portfolioId, CreateStockRequest req) {
        Portfolio portfolio = portfolios.findById(portfolioId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Portfolio not found"));

        String symbol = (req.stockSymbol() == null) ? "" : req.stockSymbol().trim();
        String company = (req.companyName() == null) ? "" : req.companyName().trim();

        if (symbol.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "stockSymbol is required");
        }
        if (company.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "companyName is required");
        }
        if (req.marketPrice() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "marketPrice is required");
        }
        if (req.marketPrice().scale() > 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "marketPrice must have up to 2 decimals");
        }
        if (req.quantity() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity is required");
        }
        if (req.quantity() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity must be >= 0");
        }
        if (req.previousMonthPrice() != null && req.previousMonthPrice().scale() > 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "previousMonthPrice must have up to 2 decimals");
        }

        Stock s = new Stock(
                portfolio,
                symbol,
                company,
                req.marketPrice(),
                req.quantity(),
                req.previousMonthPrice()
        );

        Stock saved = stocks.save(s);
        recalcAndSaveTotals(portfolio);
        return toDto(saved);
    }

    @Transactional
    public StockDto updateStock(long stockId, UpdateStockRequest req) {
        Stock s = stocks.findById(stockId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Stock not found"));

        if (req.marketPrice() != null) {
            if (req.marketPrice().scale() > 2) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "marketPrice must have up to 2 decimals");
            }
            s.setMarketPrice(req.marketPrice());
        }
        if (req.quantity() != null) {
            if (req.quantity() < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity must be >= 0");
            }
            s.setQuantity(req.quantity());
        }
        if (req.previousMonthPrice() != null && req.previousMonthPrice().scale() > 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "previousMonthPrice must have up to 2 decimals");
        }
        if (req.previousMonthPrice() != null) {
            s.setPreviousMonthPrice(req.previousMonthPrice());
        }

        Stock saved = stocks.save(s);
        recalcAndSaveTotals(s.getPortfolio());
        return toDto(saved);
    }

    @Transactional
    public void deleteStock(long stockId) {
        Stock s = stocks.findById(stockId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Stock not found"));

        Portfolio p = s.getPortfolio();
        stocks.deleteById(stockId);
        recalcAndSaveTotals(p);
    }

    private StockDto toDto(Stock s) {
        return new StockDto(
                s.getId(),
                s.getStockSymbol(),
                s.getCompanyName(),
                s.getMarketPrice(),
                s.getQuantity(),
                s.getPreviousMonthPrice()
        );
    }

    private static final class Totals {
        final BigDecimal totalValue;
        final BigDecimal monthDelta;

        private Totals(BigDecimal totalValue, BigDecimal monthDelta) {
            this.totalValue = totalValue;
            this.monthDelta = monthDelta;
        }
    }

    private static Totals computeTotals(List<Stock> list) {
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal delta = BigDecimal.ZERO;

        for (Stock s : list) {
            BigDecimal price = (s.getMarketPrice() == null) ? BigDecimal.ZERO : s.getMarketPrice();
            int qty = (s.getQuantity() == null) ? 0 : s.getQuantity();
            total = total.add(price.multiply(BigDecimal.valueOf(qty)));

            if (s.getPreviousMonthPrice() != null) {
                BigDecimal d = price.subtract(s.getPreviousMonthPrice()).multiply(BigDecimal.valueOf(qty));
                delta = delta.add(d);
            }
        }

        return new Totals(total, delta);
    }

    private void recalcAndSaveTotals(Portfolio portfolio) {
        List<Stock> list = stocks.findByPortfolioId(portfolio.getId());
        Totals totals = computeTotals(list);
        portfolio.setTotalValue(totals.totalValue);
        portfolio.setLastUpdated(OffsetDateTime.now(ZoneOffset.UTC));
        portfolios.save(portfolio);
    }
}
