package com.example.finapp.repository;

import com.example.finapp.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<Account> findByCodeIgnoreCase(String code);

    List<Account> findByCustomerIdOrderByIdAsc(Long customerId);
}
