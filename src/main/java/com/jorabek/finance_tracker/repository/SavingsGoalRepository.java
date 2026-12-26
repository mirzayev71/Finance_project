package com.jorabek.finance_tracker.repository;

import com.jorabek.finance_tracker.entity.SavingsGoal;
import com.jorabek.finance_tracker.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SavingsGoalRepository extends JpaRepository<SavingsGoal, Long> {
    List<SavingsGoal> findAllByUserOrderByIdDesc(User user);
}
