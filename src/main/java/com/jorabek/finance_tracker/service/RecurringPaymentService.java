package com.jorabek.finance_tracker.service;

import com.jorabek.finance_tracker.entity.RecurringPayment;
import com.jorabek.finance_tracker.entity.Transaction;
import com.jorabek.finance_tracker.entity.User;
import com.jorabek.finance_tracker.repository.RecurringPaymentRepository;
import com.jorabek.finance_tracker.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class RecurringPaymentService {

    private static final Logger log = LoggerFactory.getLogger(RecurringPaymentService.class);

    private final RecurringPaymentRepository recurringRepository;
    private final UserRepository userRepository;
    private final TransactionService transactionService;
    private final WalletService walletService;
    private final TelegramBotService telegramBotService;

    public RecurringPaymentService(
            RecurringPaymentRepository recurringRepository,
            UserRepository userRepository,
            TransactionService transactionService,
            WalletService walletService,
            TelegramBotService telegramBotService) {
        this.recurringRepository = recurringRepository;
        this.userRepository = userRepository;
        this.transactionService = transactionService;
        this.walletService = walletService;
        this.telegramBotService = telegramBotService;
    }

    private User getCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found: " + username));
    }

    public List<RecurringPayment> getAllActive() {
        return recurringRepository.findAllByUserAndActiveTrueOrderByDayOfMonthAsc(getCurrentUser());
    }

    public RecurringPayment create(String title, Double amount, String type, String category, Integer dayOfMonth) {
        User user = getCurrentUser();
        RecurringPayment rp = new RecurringPayment();
        rp.setUser(user);
        rp.setTitle(title.trim());
        rp.setAmount(amount != null ? amount : 0.0);
        rp.setType("Income".equalsIgnoreCase(type) ? "Income" : "Expense");
        rp.setCategory(category != null && !category.isBlank() ? category.trim() : "Kommunal");
        rp.setDayOfMonth(dayOfMonth != null ? Math.min(31, Math.max(1, dayOfMonth)) : 1);
        rp.setActive(true);
        return recurringRepository.save(rp);
    }

    @Transactional
    public void markPaidNow(Long id, Long walletId) {
        User user = getCurrentUser();
        Optional<RecurringPayment> opt = recurringRepository.findById(id)
                .filter(r -> r.getUser() != null && r.getUser().getId().equals(user.getId()));
        if (opt.isEmpty()) return;

        RecurringPayment rp = opt.get();
        LocalDate today = LocalDate.now(MessageParserService.TASHKENT_ZONE);
        rp.setLastPaidDate(today);
        recurringRepository.save(rp);

        Transaction tx = new Transaction();
        tx.setDescription(rp.getTitle() + " (Oylik to'lov)");
        tx.setAmount(rp.getAmount());
        tx.setType(rp.getType());
        tx.setCategory(rp.getCategory());
        tx.setDate(today);
        if (walletId != null) {
            walletService.findOwnedWallet(user, walletId).ifPresent(tx::setWallet);
        }
        transactionService.saveTransaction(tx);
    }

    public void delete(Long id) {
        User user = getCurrentUser();
        recurringRepository.findById(id)
                .filter(r -> r.getUser() != null && r.getUser().getId().equals(user.getId()))
                .ifPresent(recurringRepository::delete);
    }

    // Daily 09:00 Tashkent reminder for recurring payments due today or tomorrow
    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Tashkent")
    public void sendDailyRecurringReminders() {
        try {
            LocalDate today = LocalDate.now(MessageParserService.TASHKENT_ZONE);
            LocalDate tomorrow = today.plusDays(1);
            List<RecurringPayment> activeList = recurringRepository.findAllByActiveTrue();
            for (RecurringPayment rp : activeList) {
                if (rp.isPaidThisMonth()) continue;
                LocalDate due = rp.getNextDueDate();
                if (due.equals(today) || due.equals(tomorrow)) {
                    String when = due.equals(today) ? "BUGUN" : "ERTAGA";
                    telegramBotService.sendRecurringReminder(rp.getUser(), rp.getTitle(), rp.getAmount(), when);
                }
            }
        } catch (Exception e) {
            log.warn("Recurring reminder job error: {}", e.getMessage());
        }
    }

    // Weekly Sunday 20:00 Tashkent financial digest via Telegram
    @Scheduled(cron = "0 0 20 * * SUN", zone = "Asia/Tashkent")
    public void sendWeeklyTelegramDigest() {
        try {
            telegramBotService.sendWeeklyDigestToAllUsers();
        } catch (Exception e) {
            log.warn("Weekly digest job error: {}", e.getMessage());
        }
    }
}
