package com.jorabek.finance_tracker.repository;

import com.jorabek.finance_tracker.entity.User;
import com.jorabek.finance_tracker.entity.Wallet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WalletRepository extends JpaRepository<Wallet, Long> {
    List<Wallet> findAllByUserOrderByIdAsc(User user);
}
