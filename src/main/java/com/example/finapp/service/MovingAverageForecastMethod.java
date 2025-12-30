package com.example.finapp.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Simple baseline: predicts next values by continuing the average daily change.
 * Exists mainly to demonstrate polymorphism (an alternative strategy).
 */
@Component
public class MovingAverageForecastMethod implements ForecastMethod {

    @Override
    public String id() {
        return "ma";
    }

    @Override
    public List<BigDecimal> forecast(List<BigDecimal> history, int horizon) {
        if (history == null || history.size() < 2) {
            throw new IllegalArgumentException("At least 2 history points required");
        }
        if (horizon <= 0) {
            throw new IllegalArgumentException("horizon must be > 0");
        }

        int n = history.size();
        int window = Math.min(7, n - 1);

        BigDecimal sumDelta = BigDecimal.ZERO;
        for (int i = n - window; i < n; i++) {
            BigDecimal delta = history.get(i).subtract(history.get(i - 1));
            sumDelta = sumDelta.add(delta);
        }
        BigDecimal avgDelta = sumDelta.divide(BigDecimal.valueOf(window), 10, RoundingMode.HALF_UP);

        BigDecimal last = history.get(n - 1);
        List<BigDecimal> out = new ArrayList<>(horizon);
        for (int i = 0; i < horizon; i++) {
            last = last.add(avgDelta);
            out.add(last.setScale(2, RoundingMode.HALF_UP));
        }
        return out;
    }
}
