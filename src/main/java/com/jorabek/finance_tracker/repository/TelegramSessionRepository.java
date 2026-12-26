package com.jorabek.finance_tracker.repository;

import com.jorabek.finance_tracker.entity.TelegramSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TelegramSessionRepository extends JpaRepository<TelegramSession, Long> {
}
