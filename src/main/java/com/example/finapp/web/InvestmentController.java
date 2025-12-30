package com.example.finapp.web;

import com.example.finapp.entity.Investment;
import com.example.finapp.service.InvestmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
public class InvestmentController {

    public record CreateInvestmentRequest(
            @NotBlank String investmentType,
            @NotNull @Digits(integer = 12, fraction = 2) BigDecimal investmentAmount,
            LocalDate startDate,
            // optional
            com.example.finapp.entity.InvestmentStatus status,
            @Digits(integer = 12, fraction = 2) BigDecimal currentValue,
            String note
    ) {}

    public record UpdateInvestmentRequest(
            com.example.finapp.entity.InvestmentStatus status,
            @Digits(integer = 12, fraction = 2) BigDecimal currentValue
    ) {}

    private final InvestmentService service;

    public InvestmentController(InvestmentService service) {
        this.service = service;
    }

    @GetMapping("/api/accounts/{accountId}/investments")
    public List<Investment> listByAccount(@PathVariable long accountId) {
        return service.listByAccount(accountId);
    }

    @PostMapping("/api/accounts/{accountId}/investments")
    @ResponseStatus(HttpStatus.CREATED)
    public Investment create(@PathVariable long accountId, @Valid @RequestBody CreateInvestmentRequest req) {
        return service.create(accountId, new InvestmentService.CreateInvestmentRequest(
                req.investmentType(),
                req.investmentAmount(),
                req.startDate(),
                req.status(),
                req.currentValue(),
                req.note()
        ));
    }

    @PutMapping("/api/investments/{id}")
    public Investment update(@PathVariable long id, @Valid @RequestBody UpdateInvestmentRequest req) {
        return service.update(id, new InvestmentService.UpdateInvestmentRequest(req.status(), req.currentValue()));
    }

    @DeleteMapping("/api/investments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        service.delete(id);
    }
}
