package com.example.finapp.repository;

import com.example.finapp.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    List<Transaction> findByAccountIdOrderByTsDesc(Long accountId);

    List<Transaction> findAllByOrderByTsDesc();

    boolean existsByAccountId(Long accountId);
}
