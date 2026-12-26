package com.jorabek.finance_tracker.repository;

import com.jorabek.finance_tracker.entity.TelegramSession;
import com.jorabek.finance_tracker.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TelegramSessionRepository extends JpaRepository<TelegramSession, Long> {
    List<TelegramSession> findAllByUserAndState(User user, String state);
}
