package com.example.finapp.web;

import com.example.finapp.service.AnalyticsService;
import com.example.finapp.service.ForecastPoint;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final AnalyticsService svc;

    public AnalyticsController(AnalyticsService svc) {
        this.svc = svc;
    }

    @GetMapping("/balances")
    public List<AnalyticsService.AccountBalance> balances() {
        return svc.balances();
    }

    @GetMapping("/type-stats")
    public List<AnalyticsService.GroupStat> typeStats(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        try {
            return svc.statsByType(from, to);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @GetMapping("/category-totals")
    public List<AnalyticsService.GroupStat> categoryTotals(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        try {
            return svc.totalsByCategory(from, to);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @GetMapping("/balance-forecast")
    public List<ForecastPoint> balanceForecast(
            @RequestParam long accountId,
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam(defaultValue = "7") int horizon,
            @RequestParam(defaultValue = "lr") String method
    ) {
        try {
            return svc.balanceForecast(accountId, from, to, horizon, method);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }
}
