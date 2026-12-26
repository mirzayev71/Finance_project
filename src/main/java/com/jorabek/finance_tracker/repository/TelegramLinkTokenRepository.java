package com.jorabek.finance_tracker.repository;

import com.jorabek.finance_tracker.entity.TelegramLinkToken;
import com.jorabek.finance_tracker.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

@Repository
public interface TelegramLinkTokenRepository extends JpaRepository<TelegramLinkToken, String> {
    void deleteByUser(User user);
    void deleteByExpiresAtBefore(LocalDateTime cutoff);
}
