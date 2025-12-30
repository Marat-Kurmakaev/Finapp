package com.example.finapp.web;

import com.example.finapp.service.PortfolioService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
public class PortfolioController {

    public record CreateStockRequest(
            @NotBlank String stockSymbol,
            @NotBlank String companyName,
            @NotNull @Digits(integer = 12, fraction = 2) BigDecimal marketPrice,
            @NotNull @Min(0) Integer quantity,
            @Digits(integer = 12, fraction = 2) BigDecimal previousMonthPrice
    ) {}

    public record UpdateStockRequest(
            @Digits(integer = 12, fraction = 2) BigDecimal marketPrice,
            @Min(0) Integer quantity,
            @Digits(integer = 12, fraction = 2) BigDecimal previousMonthPrice
    ) {}

    private final PortfolioService service;

    public PortfolioController(PortfolioService service) {
        this.service = service;
    }

    @GetMapping("/api/customers/{customerId}/portfolios")
    public List<PortfolioService.PortfolioSummary> listByCustomer(@PathVariable long customerId) {
        return service.listByCustomer(customerId);
    }

    @PostMapping("/api/customers/{customerId}/portfolios")
    @ResponseStatus(HttpStatus.CREATED)
    public PortfolioService.PortfolioDetail create(@PathVariable long customerId) {
        return service.createPortfolio(customerId);
    }

    @GetMapping("/api/portfolios/{portfolioId}")
    public PortfolioService.PortfolioDetail get(@PathVariable long portfolioId) {
        return service.getDetail(portfolioId);
    }

    @DeleteMapping("/api/portfolios/{portfolioId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long portfolioId) {
        service.deletePortfolio(portfolioId);
    }

    @GetMapping("/api/portfolios/{portfolioId}/stocks")
    public List<PortfolioService.StockDto> listStocks(@PathVariable long portfolioId) {
        return service.listStocks(portfolioId);
    }

    @PostMapping("/api/portfolios/{portfolioId}/stocks")
    @ResponseStatus(HttpStatus.CREATED)
    public PortfolioService.StockDto addStock(@PathVariable long portfolioId, @Valid @RequestBody CreateStockRequest req) {
        return service.addStock(portfolioId, new PortfolioService.CreateStockRequest(
                req.stockSymbol(),
                req.companyName(),
                req.marketPrice(),
                req.quantity(),
                req.previousMonthPrice()
        ));
    }

    @PutMapping("/api/stocks/{stockId}")
    public PortfolioService.StockDto updateStock(@PathVariable long stockId, @Valid @RequestBody UpdateStockRequest req) {
        return service.updateStock(stockId, new PortfolioService.UpdateStockRequest(
                req.marketPrice(),
                req.quantity(),
                req.previousMonthPrice()
        ));
    }

    @DeleteMapping("/api/stocks/{stockId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteStock(@PathVariable long stockId) {
        service.deleteStock(stockId);
    }
}
