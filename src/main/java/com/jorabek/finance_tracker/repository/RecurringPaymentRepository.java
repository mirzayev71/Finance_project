package com.jorabek.finance_tracker.repository;

import com.jorabek.finance_tracker.entity.RecurringPayment;
import com.jorabek.finance_tracker.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RecurringPaymentRepository extends JpaRepository<RecurringPayment, Long> {
    List<RecurringPayment> findAllByUserAndActiveTrueOrderByDayOfMonthAsc(User user);
    List<RecurringPayment> findAllByActiveTrue();
}
