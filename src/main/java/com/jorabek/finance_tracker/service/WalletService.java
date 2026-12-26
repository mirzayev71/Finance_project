package com.jorabek.finance_tracker.service;

import com.jorabek.finance_tracker.dto.WalletViewDTO;
import com.jorabek.finance_tracker.entity.Transaction;
import com.jorabek.finance_tracker.entity.User;
import com.jorabek.finance_tracker.entity.Wallet;
import com.jorabek.finance_tracker.repository.TransactionRepository;
import com.jorabek.finance_tracker.repository.UserRepository;
import com.jorabek.finance_tracker.repository.WalletRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
public class WalletService {

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final CurrencyService currencyService;

    public WalletService(
            WalletRepository walletRepository,
            TransactionRepository transactionRepository,
            UserRepository userRepository,
            CurrencyService currencyService) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
        this.currencyService = currencyService;
    }

    private User getCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found: " + username));
    }

    @Transactional
    public List<Wallet> ensureDefaultWallets(User user) {
        List<Wallet> wallets = walletRepository.findAllByUserOrderByIdAsc(user);
        if (wallets.isEmpty()) {
            wallets = walletRepository.saveAll(List.of(
                    new Wallet("Naqd pul", "CASH", "UZS", 0.0, "bi-cash-stack", "#10b981", user),
                    new Wallet("Karta (Uzcard/Humo)", "CARD", "UZS", 0.0, "bi-credit-card-2-front-fill", "#2563eb", user),
                    new Wallet("Dollar ($)", "USD", "USD", 0.0, "bi-currency-dollar", "#8b5cf6", user)
            ));
        }
        return wallets;
    }

    public List<Wallet> getUserWallets() {
        return ensureDefaultWallets(getCurrentUser());
    }

    public Optional<Wallet> findOwnedWallet(User user, Long walletId) {
        if (walletId == null) return Optional.empty();
        return walletRepository.findById(walletId)
                .filter(w -> w.getUser() != null && w.getUser().getId().equals(user.getId()));
    }

    public List<WalletViewDTO> getWalletViews(User user) {
        List<Wallet> wallets = ensureDefaultWallets(user);
        List<Transaction> allTxs = transactionRepository.findAllByUserOrderByDateDesc(user);
        double usdRate = currencyService.getUsdRate();

        // Attribute legacy null-wallet transactions to first UZS wallet so total net worth is 100% consistent
        Long defaultUzsWalletId = wallets.stream()
                .filter(w -> "UZS".equalsIgnoreCase(w.getCurrency()))
                .map(Wallet::getId)
                .findFirst()
                .orElse(wallets.get(0).getId());

        Map<Long, Double> deltaByWallet = new HashMap<>();
        for (Transaction t : allTxs) {
            if (t.getAmount() == null) continue;
            Long wId = t.getWallet() != null ? t.getWallet().getId() : defaultUzsWalletId;
            String type = t.getType() != null ? t.getType() : "Expense";
            double delta = switch (type) {
                case "Income", "TransferIn" -> t.getAmount();
                case "Expense", "TransferOut" -> -t.getAmount();
                default -> 0.0;
            };
            deltaByWallet.merge(wId, delta, Double::sum);
        }

        List<WalletViewDTO> views = new ArrayList<>();
        for (Wallet w : wallets) {
            double bal = w.getInitialBalance() + deltaByWallet.getOrDefault(w.getId(), 0.0);
            views.add(new WalletViewDTO(w, bal, usdRate));
        }
        return views;
    }

    public double getTotalNetWorthInUzs(User user) {
        return getWalletViews(user).stream()
                .mapToDouble(WalletViewDTO::getBalanceInUzs)
                .sum();
    }

    public Wallet createWallet(String name, String walletType, String currency, Double initialBalance) {
        User user = getCurrentUser();
        String cur = "USD".equalsIgnoreCase(currency) ? "USD" : "UZS";
        String type = walletType != null && !walletType.isBlank() ? walletType.toUpperCase(Locale.ROOT) : "CARD";
        String icon = switch (type) {
            case "CASH" -> "bi-cash-stack";
            case "USD" -> "bi-currency-dollar";
            case "BANK" -> "bi-bank2";
            default -> "bi-credit-card-2-front-fill";
        };
        String color = switch (type) {
            case "CASH" -> "#10b981";
            case "USD" -> "#8b5cf6";
            case "BANK" -> "#0ea5e9";
            default -> "#2563eb";
        };
        Wallet w = new Wallet(name.trim(), type, cur, initialBalance != null ? initialBalance : 0.0, icon, color, user);
        return walletRepository.save(w);
    }

    @Transactional
    public boolean deleteWallet(Long walletId) {
        User user = getCurrentUser();
        List<Wallet> all = walletRepository.findAllByUserOrderByIdAsc(user);
        if (all.size() <= 1) {
            return false; // Always keep at least 1 wallet
        }
        Optional<Wallet> target = findOwnedWallet(user, walletId);
        if (target.isEmpty()) return false;

        // Safely unlink transactions before removing wallet
        List<Transaction> txs = transactionRepository.findAllByUserOrderByDateDesc(user);
        for (Transaction t : txs) {
            if (t.getWallet() != null && t.getWallet().getId().equals(walletId)) {
                t.setWallet(null);
                transactionRepository.save(t);
            }
        }
        walletRepository.delete(target.get());
        return true;
    }

    @Transactional
    public boolean transfer(Long fromWalletId, Long toWalletId, Double amount, Double customRate, String note) {
        if (fromWalletId == null || toWalletId == null || fromWalletId.equals(toWalletId) || amount == null || amount <= 0) {
            return false;
        }
        User user = getCurrentUser();
        Optional<Wallet> optFrom = findOwnedWallet(user, fromWalletId);
        Optional<Wallet> optTo = findOwnedWallet(user, toWalletId);
        if (optFrom.isEmpty() || optTo.isEmpty()) return false;

        Wallet from = optFrom.get();
        Wallet to = optTo.get();
        double rate = (customRate != null && customRate > 0) ? customRate : currencyService.getUsdRate();

        double outAmount = amount;
        double inAmount = amount;
        if ("UZS".equalsIgnoreCase(from.getCurrency()) && "USD".equalsIgnoreCase(to.getCurrency())) {
            inAmount = Math.round((amount / rate) * 100.0) / 100.0;
        } else if ("USD".equalsIgnoreCase(from.getCurrency()) && "UZS".equalsIgnoreCase(to.getCurrency())) {
            inAmount = Math.round(amount * rate);
        }

        LocalDate today = LocalDate.now(MessageParserService.TASHKENT_ZONE);
        String suffix = (note != null && !note.isBlank()) ? " (" + note.trim() + ")" : "";

        Transaction outTx = new Transaction();
        outTx.setUser(user);
        outTx.setWallet(from);
        outTx.setType("TransferOut");
        outTx.setCategory("O'tkazma");
        outTx.setDescription("O'tkazma → " + to.getName() + suffix);
        outTx.setAmount(outAmount);
        outTx.setDate(today);

        Transaction inTx = new Transaction();
        inTx.setUser(user);
        inTx.setWallet(to);
        inTx.setType("TransferIn");
        inTx.setCategory("O'tkazma");
        inTx.setDescription("O'tkazma ← " + from.getName() + suffix);
        inTx.setAmount(inAmount);
        inTx.setDate(today);

        transactionRepository.save(outTx);
        transactionRepository.save(inTx);
        return true;
    }
}
