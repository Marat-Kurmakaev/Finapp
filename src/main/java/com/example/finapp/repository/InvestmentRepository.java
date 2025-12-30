package com.example.finapp.repository;

import com.example.finapp.entity.Investment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InvestmentRepository extends JpaRepository<Investment, Long> {

    List<Investment> findByCustomerId(Long customerId);

    List<Investment> findByAccountId(Long accountId);

    boolean existsByAccountId(Long accountId);
}
