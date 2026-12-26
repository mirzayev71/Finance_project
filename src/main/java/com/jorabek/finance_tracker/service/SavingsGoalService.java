package com.jorabek.finance_tracker.service;

import com.jorabek.finance_tracker.entity.SavingsGoal;
import com.jorabek.finance_tracker.entity.Transaction;
import com.jorabek.finance_tracker.entity.User;
import com.jorabek.finance_tracker.entity.Wallet;
import com.jorabek.finance_tracker.repository.SavingsGoalRepository;
import com.jorabek.finance_tracker.repository.TransactionRepository;
import com.jorabek.finance_tracker.repository.UserRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class SavingsGoalService {

    private final SavingsGoalRepository goalRepository;
    private final UserRepository userRepository;
    private final WalletService walletService;
    private final TransactionRepository transactionRepository;

    public SavingsGoalService(
            SavingsGoalRepository goalRepository,
            UserRepository userRepository,
            WalletService walletService,
            TransactionRepository transactionRepository) {
        this.goalRepository = goalRepository;
        this.userRepository = userRepository;
        this.walletService = walletService;
        this.transactionRepository = transactionRepository;
    }

    private User getCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found: " + username));
    }

    public List<SavingsGoal> getAllGoals() {
        return goalRepository.findAllByUserOrderByIdDesc(getCurrentUser());
    }

    public SavingsGoal createGoal(String title, Double targetAmount, Double currentAmount, LocalDate deadline, String icon) {
        User user = getCurrentUser();
        SavingsGoal goal = new SavingsGoal();
        goal.setUser(user);
        goal.setTitle(title.trim());
        goal.setTargetAmount(targetAmount != null ? targetAmount : 0.0);
        goal.setCurrentAmount(currentAmount != null ? currentAmount : 0.0);
        goal.setDeadline(deadline);
        goal.setIcon(icon != null && !icon.isBlank() ? icon : "bi-bullseye");
        goal.setColor("#2563eb");
        return goalRepository.save(goal);
    }

    @Transactional
    public void contribute(Long goalId, Double amount, Long walletId) {
        if (amount == null || amount <= 0) return;
        User user = getCurrentUser();
        Optional<SavingsGoal> opt = goalRepository.findById(goalId)
                .filter(g -> g.getUser() != null && g.getUser().getId().equals(user.getId()));
        if (opt.isEmpty()) return;

        SavingsGoal goal = opt.get();
        goal.setCurrentAmount(goal.getCurrentAmount() + amount);
        goalRepository.save(goal);

        if (walletId != null) {
            Optional<Wallet> optW = walletService.findOwnedWallet(user, walletId);
            if (optW.isPresent()) {
                Transaction tx = new Transaction();
                tx.setUser(user);
                tx.setWallet(optW.get());
                tx.setType("Expense");
                tx.setCategory("Jamg'arma");
                tx.setDescription("Maqsadga jamg'arma: " + goal.getTitle());
                tx.setAmount(amount);
                tx.setDate(LocalDate.now(MessageParserService.TASHKENT_ZONE));
                transactionRepository.save(tx);
            }
        }
    }

    public void deleteGoal(Long id) {
        User user = getCurrentUser();
        goalRepository.findById(id)
                .filter(g -> g.getUser() != null && g.getUser().getId().equals(user.getId()))
                .ifPresent(goalRepository::delete);
    }
}
