package com.jorabek.finance_tracker.service;

import com.jorabek.finance_tracker.entity.Debt;
import com.jorabek.finance_tracker.entity.Transaction;
import com.jorabek.finance_tracker.entity.User;
import com.jorabek.finance_tracker.repository.DebtRepository;
import com.jorabek.finance_tracker.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class DebtService {

    private final DebtRepository debtRepository;
    private final TransactionService transactionService;
    private final UserRepository userRepository;

    @Autowired
    public DebtService(DebtRepository debtRepository,
            TransactionService transactionService,
            UserRepository userRepository) {
        this.debtRepository = debtRepository;
        this.transactionService = transactionService;
        this.userRepository = userRepository;
    }

    private User getCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found: " + username));
    }

    public List<Debt> getAllDebts() {
        return debtRepository.findAllByUserOrderByLoanDateDesc(getCurrentUser());
    }

    public List<Debt> getTakenDebts() {
        return getAllDebts().stream()
                .filter(d -> "TAKEN".equals(d.getEffectiveDebtType()))
                .toList();
    }

    public List<Debt> getGivenDebts() {
        return getAllDebts().stream()
                .filter(d -> "GIVEN".equals(d.getEffectiveDebtType()))
                .toList();
    }

    public Optional<Debt> getDebtById(Long id) {
        User currentUser = getCurrentUser();
        return debtRepository.findById(id)
                .filter(d -> d.getUser() != null && d.getUser().getId().equals(currentUser.getId()));
    }

    public Debt saveDebt(Debt debt) {
        if (debt.getStatus() == null || debt.getStatus().isEmpty()) {
            debt.setStatus("Unpaid");
        }
        if (debt.getDebtType() == null || debt.getDebtType().isBlank()) {
            debt.setDebtType("TAKEN");
        } else {
            debt.setDebtType("GIVEN".equalsIgnoreCase(debt.getDebtType()) ? "GIVEN" : "TAKEN");
        }
        LocalDate today = LocalDate.now(MessageParserService.TASHKENT_ZONE);
        if (debt.getLoanDate() == null) {
            debt.setLoanDate(today);
        }
        if (debt.getReturnDate() == null) {
            debt.setReturnDate(today.plusDays(30));
        }
        debt.setUser(getCurrentUser());
        return debtRepository.save(debt);
    }

    public void deleteDebt(Long id) {
        User currentUser = getCurrentUser();
        debtRepository.findById(id)
                .filter(d -> d.getUser() != null && d.getUser().getId().equals(currentUser.getId()))
                .ifPresent(debtRepository::delete);
    }

    public Double getTotalUnpaidDebts() {
        Double total = debtRepository.calculateTotalUnpaidDebtsByUser(getCurrentUser());
        return total != null ? total : 0.0;
    }

    public Double getTotalTakenUnpaid() {
        return getTakenDebts().stream()
                .filter(d -> "Unpaid".equalsIgnoreCase(d.getStatus()))
                .mapToDouble(d -> d.getAmount() != null ? d.getAmount() : 0.0)
                .sum();
    }

    public Double getTotalGivenUnpaid() {
        return getGivenDebts().stream()
                .filter(d -> "Unpaid".equalsIgnoreCase(d.getStatus()))
                .mapToDouble(d -> d.getAmount() != null ? d.getAmount() : 0.0)
                .sum();
    }

    public void payDebt(Long debtId) {
        User currentUser = getCurrentUser();
        Optional<Debt> optionalDebt = debtRepository.findById(debtId)
                .filter(d -> d.getUser() != null && d.getUser().getId().equals(currentUser.getId()));

        if (optionalDebt.isPresent()) {
            Debt debt = optionalDebt.get();
            if ("Paid".equalsIgnoreCase(debt.getStatus())) {
                return;
            }
            debt.setStatus("Paid");
            debtRepository.save(debt);

            Transaction tx = new Transaction();
            tx.setAmount(debt.getAmount());
            tx.setDate(LocalDate.now(MessageParserService.TASHKENT_ZONE));
            if ("GIVEN".equals(debt.getEffectiveDebtType())) {
                tx.setDescription("Qarz qaytarildi: " + debt.getLenderName());
                tx.setType("Income");
                tx.setCategory("Qarz qaytishi");
            } else {
                tx.setDescription("Qarz to'landi: " + debt.getLenderName());
                tx.setType("Expense");
                tx.setCategory("Qarz to'lovi");
            }
            transactionService.saveTransaction(tx);
        }
    }
}
