package com.example.finapp.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Linear regression forecast (y = a + b*x) for a time series.
 * This is the required "mathematical method".
 */
@Component
public class LinearRegressionForecastMethod implements ForecastMethod {

    @Override
    public String id() {
        return "lr";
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

        double sumX = 0.0;
        double sumY = 0.0;
        double sumXX = 0.0;
        double sumXY = 0.0;

        for (int i = 0; i < n; i++) {
            double x = i;
            double y = history.get(i).doubleValue();
            sumX += x;
            sumY += y;
            sumXX += x * x;
            sumXY += x * y;
        }

        double denom = n * sumXX - sumX * sumX;
        if (denom == 0.0) {
            // Degenerate case; return flat forecast
            BigDecimal last = history.get(n - 1);
            List<BigDecimal> flat = new ArrayList<>(horizon);
            for (int i = 0; i < horizon; i++) flat.add(last);
            return flat;
        }

        double b = (n * sumXY - sumX * sumY) / denom;
        double a = (sumY - b * sumX) / n;

        List<BigDecimal> out = new ArrayList<>(horizon);
        for (int i = 0; i < horizon; i++) {
            double x = n + i;
            double yHat = a + b * x;
            out.add(BigDecimal.valueOf(yHat).setScale(2, RoundingMode.HALF_UP));
        }
        return out;
    }
}
