package com.example.finapp.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * Strategy interface for forecasting based on a history series.
 * Used to demonstrate polymorphism (different implementations).
 */
public interface ForecastMethod {
    /** short id used in API, e.g. "lr" */
    String id();

    /**
     * @param history non-empty time series (Y values)
     * @param horizon number of future points to predict
     */
    List<BigDecimal> forecast(List<BigDecimal> history, int horizon);
}
