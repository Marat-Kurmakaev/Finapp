package com.example.finapp.service;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ForecastPoint(
        LocalDate date,
        BigDecimal predictedBalance,
        String method
) {}
