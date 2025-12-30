package com.example.finapp.repository;

import com.example.finapp.entity.Portfolio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PortfolioRepository extends JpaRepository<Portfolio, Long> {
    List<Portfolio> findByCustomerId(Long customerId);
}
