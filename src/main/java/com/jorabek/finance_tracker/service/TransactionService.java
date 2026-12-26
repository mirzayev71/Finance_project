package com.jorabek.finance_tracker.service;

import com.jorabek.finance_tracker.dto.BudgetStatusDTO;
import com.jorabek.finance_tracker.entity.CategoryLimit;
import com.jorabek.finance_tracker.entity.Transaction;
import com.jorabek.finance_tracker.entity.User;
import com.jorabek.finance_tracker.repository.CategoryLimitRepository;
import com.jorabek.finance_tracker.repository.TransactionRepository;
import com.jorabek.finance_tracker.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TransactionService {

    public static final List<String> DEFAULT_EXPENSE_CATEGORIES = List.of(
            "Oziq-ovqat",
            "Transport",
            "Kommunal",
            "Aloqa va Internet",
            "Kiyim-kechak",
            "Sog'liq",
            "Ta'lim",
            "O'yin-kulgi",
            "Sovg'a va Xayriya",
            "Qarz to'lovi",
            "Jamg'arma",
            "Boshqa"
    );

    public static final List<String> DEFAULT_INCOME_CATEGORIES = List.of(
            "Oylik / Maosh",
            "Biznes / Frilans",
            "Qarz qaytishi",
            "Daromad"
    );

    private static final String[] UZ_MONTHS_SHORT = {
            "Yan", "Fev", "Mar", "Apr", "May", "Iyn", "Iyl", "Avg", "Sen", "Okt", "Noy", "Dek"
    };

    private static final String[] UZ_MONTHS_FULL = {
            "Yanvar", "Fevral", "Mart", "Aprel", "May", "Iyun",
            "Iyul", "Avgust", "Sentyabr", "Oktyabr", "Noyabr", "Dekabr"
    };

    private final TransactionRepository transactionRepository;
    private final CategoryLimitRepository categoryLimitRepository;
    private final UserRepository userRepository;
    private final TelegramBotService telegramBotService;
    private final WalletService walletService;

    @Autowired
    public TransactionService(
            TransactionRepository transactionRepository,
            CategoryLimitRepository categoryLimitRepository,
            UserRepository userRepository,
            TelegramBotService telegramBotService,
            WalletService walletService) {
        this.transactionRepository = transactionRepository;
        this.categoryLimitRepository = categoryLimitRepository;
        this.userRepository = userRepository;
        this.telegramBotService = telegramBotService;
        this.walletService = walletService;
    }

    public User getCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found: " + username));
    }

    public String getMonthLabelUz(YearMonth ym) {
        return UZ_MONTHS_FULL[ym.getMonthValue() - 1] + " " + ym.getYear();
    }

    public List<String> getAllExpenseCategories() {
        LinkedHashSet<String> set = new LinkedHashSet<>(DEFAULT_EXPENSE_CATEGORIES);
        for (CategoryLimit l : categoryLimitRepository.findAllByUser(getCurrentUser())) {
            if (l.getCategory() != null && !l.getCategory().isBlank()) {
                set.add(l.getCategory().trim());
            }
        }
        return new ArrayList<>(set);
    }

    public List<String> getAllIncomeCategories() {
        return new ArrayList<>(DEFAULT_INCOME_CATEGORIES);
    }

    public List<String> getAllFilterCategories(List<Transaction> periodTxs) {
        LinkedHashSet<String> set = new LinkedHashSet<>(getAllExpenseCategories());
        set.addAll(DEFAULT_INCOME_CATEGORIES);
        for (Transaction t : periodTxs) {
            if (t.getCategory() != null && !t.getCategory().isBlank()) {
                set.add(t.getCategory().trim());
            }
        }
        return new ArrayList<>(set);
    }

    public LocalDate[] resolveDateRange(String period, YearMonth selectedMonth) {
        LocalDate today = LocalDate.now(MessageParserService.TASHKENT_ZONE);
        String p = period != null ? period.toLowerCase(Locale.ROOT) : "month";
        return switch (p) {
            case "week" -> new LocalDate[]{today.minusDays(6), today};
            case "year" -> new LocalDate[]{LocalDate.of(selectedMonth.getYear(), 1, 1), LocalDate.of(selectedMonth.getYear(), 12, 31)};
            case "all" -> new LocalDate[]{null, null};
            default -> new LocalDate[]{selectedMonth.atDay(1), selectedMonth.atEndOfMonth()};
        };
    }

    public List<Transaction> getAllTransactions(String sortBy, String direction) {
        User user = getCurrentUser();
        if (sortBy == null || sortBy.isEmpty() || !Set.of("date", "category", "description", "amount", "type").contains(sortBy)) {
            return transactionRepository.findAllByUserOrderByDateDesc(user);
        }
        Sort sort = Sort.by(sortBy);
        sort = "asc".equalsIgnoreCase(direction) ? sort.ascending() : sort.descending();
        return transactionRepository.findAllByUser(user, sort);
    }

    public List<Transaction> getAllTransactions() {
        return getAllTransactions("date", "desc");
    }

    public List<Transaction> getTransactionsByDateRange(LocalDate start, LocalDate end, String sortBy, String direction) {
        List<Transaction> all = getAllTransactions(sortBy, direction);
        if (start == null && end == null) {
            return all;
        }
        return all.stream()
                .filter(t -> t.getDate() != null
                        && (start == null || !t.getDate().isBefore(start))
                        && (end == null || !t.getDate().isAfter(end)))
                .collect(Collectors.toList());
    }

    public List<Transaction> filterTransactions(List<Transaction> source, String typeFilter, String categoryFilter, String query) {
        return source.stream()
                .filter(t -> typeFilter == null || typeFilter.isBlank() || typeFilter.equalsIgnoreCase(t.getType()))
                .filter(t -> categoryFilter == null || categoryFilter.isBlank()
                        || (t.getCategory() != null && t.getCategory().trim().equalsIgnoreCase(categoryFilter.trim())))
                .filter(t -> {
                    if (query == null || query.isBlank()) return true;
                    String q = query.trim().toLowerCase(Locale.ROOT);
                    String d = t.getDescription() != null ? t.getDescription().toLowerCase(Locale.ROOT) : "";
                    String c = t.getCategory() != null ? t.getCategory().toLowerCase(Locale.ROOT) : "";
                    return d.contains(q) || c.contains(q);
                })
                .collect(Collectors.toList());
    }

    public double sumByType(List<Transaction> txs, String type) {
        return txs.stream()
                .filter(t -> type.equalsIgnoreCase(t.getType()) && t.getAmount() != null)
                .mapToDouble(Transaction::getAmount)
                .sum();
    }

    public Transaction saveTransaction(Transaction transaction) {
        return saveTransaction(transaction, null);
    }

    public Transaction saveTransaction(Transaction transaction, Long walletId) {
        User user = getCurrentUser();
        if (transaction.getDate() == null) {
            transaction.setDate(LocalDate.now(MessageParserService.TASHKENT_ZONE));
        }
        if (transaction.getCategory() != null) {
            transaction.setCategory(transaction.getCategory().trim());
        }
        if (transaction.getDescription() != null) {
            transaction.setDescription(transaction.getDescription().trim());
        }
        if (walletId != null) {
            walletService.findOwnedWallet(user, walletId).ifPresent(transaction::setWallet);
        }
        transaction.setUser(user);
        Transaction saved = transactionRepository.save(transaction);

        // Notify via Telegram if expense crossed 80% or 100% of current month's budget limit
        if ("Expense".equalsIgnoreCase(saved.getType()) && saved.getAmount() != null && saved.getAmount() > 0) {
            YearMonth currentMonth = YearMonth.now(MessageParserService.TASHKENT_ZONE);
            if (YearMonth.from(saved.getDate()).equals(currentMonth)) {
                checkAndNotifyBudgetThreshold(user, saved.getCategory(), saved.getAmount(), currentMonth);
            }
        }
        return saved;
    }

    public void updateTransaction(Long id, Transaction updated, Long walletId) {
        User currentUser = getCurrentUser();
        transactionRepository.findById(id)
                .filter(t -> t.getUser() != null && t.getUser().getId().equals(currentUser.getId()))
                .ifPresent(existing -> {
                    existing.setDescription(updated.getDescription() != null ? updated.getDescription().trim() : existing.getDescription());
                    if (updated.getAmount() != null && updated.getAmount() > 0) {
                        existing.setAmount(updated.getAmount());
                    }
                    if (updated.getType() != null && (updated.getType().equals("Income") || updated.getType().equals("Expense"))) {
                        existing.setType(updated.getType());
                    }
                    if (updated.getCategory() != null && !updated.getCategory().isBlank()) {
                        existing.setCategory(updated.getCategory().trim());
                    }
                    if (updated.getDate() != null) {
                        existing.setDate(updated.getDate());
                    }
                    if (walletId != null) {
                        walletService.findOwnedWallet(currentUser, walletId).ifPresent(existing::setWallet);
                    }
                    transactionRepository.save(existing);
                });
    }

    public void deleteTransaction(Long id) {
        User currentUser = getCurrentUser();
        transactionRepository.findById(id)
                .filter(t -> t.getUser() != null && t.getUser().getId().equals(currentUser.getId()))
                .ifPresent(transactionRepository::delete);
    }

    public Double getTotalIncome() {
        Double total = transactionRepository.calculateTotalIncomeByUser(getCurrentUser());
        return total != null ? total : 0.0;
    }

    public Double getTotalExpense() {
        Double total = transactionRepository.calculateTotalExpenseByUser(getCurrentUser());
        return total != null ? total : 0.0;
    }

    public Double getBalance() {
        return getTotalIncome() - getTotalExpense();
    }

    public List<Object[]> getExpenseByCategoryForTransactions(List<Transaction> txs) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (Transaction t : txs) {
            if ("Expense".equalsIgnoreCase(t.getType()) && t.getAmount() != null && t.getAmount() > 0) {
                String cat = (t.getCategory() != null && !t.getCategory().isBlank()) ? t.getCategory().trim() : "Boshqa";
                map.merge(cat, t.getAmount(), Double::sum);
            }
        }
        return map.entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .map(e -> new Object[]{e.getKey(), e.getValue()})
                .collect(Collectors.toList());
    }

    public List<Object[]> getChartDataForPeriod(String period, YearMonth selectedMonth, List<Transaction> periodTxs) {
        List<Object[]> result = new ArrayList<>();
        String p = period != null ? period.toLowerCase(Locale.ROOT) : "month";

        if ("week".equals(p)) {
            LocalDate today = LocalDate.now(MessageParserService.TASHKENT_ZONE);
            LocalDate start = today.minusDays(6);
            DateTimeFormatter labelFmt = DateTimeFormatter.ofPattern("dd.MM");
            Map<LocalDate, double[]> byDay = new HashMap<>();
            for (Transaction t : periodTxs) {
                if (t.getDate() == null || t.getAmount() == null) continue;
                double[] arr = byDay.computeIfAbsent(t.getDate(), k -> new double[2]);
                if ("Income".equalsIgnoreCase(t.getType())) arr[0] += t.getAmount();
                else if ("Expense".equalsIgnoreCase(t.getType())) arr[1] += t.getAmount();
            }
            for (int i = 0; i < 7; i++) {
                LocalDate d = start.plusDays(i);
                double[] arr = byDay.getOrDefault(d, new double[]{0.0, 0.0});
                result.add(new Object[]{d.format(labelFmt), arr[0], arr[1]});
            }
        } else if ("year".equals(p) || "all".equals(p)) {
            int targetYear = selectedMonth.getYear();
            double[][] byMonth = new double[12][2];
            for (Transaction t : periodTxs) {
                if (t.getDate() == null || t.getAmount() == null) continue;
                if ("year".equals(p) && t.getDate().getYear() != targetYear) continue;
                int mIdx = t.getDate().getMonthValue() - 1;
                if ("Income".equalsIgnoreCase(t.getType())) byMonth[mIdx][0] += t.getAmount();
                else if ("Expense".equalsIgnoreCase(t.getType())) byMonth[mIdx][1] += t.getAmount();
            }
            for (int m = 0; m < 12; m++) {
                result.add(new Object[]{UZ_MONTHS_SHORT[m], byMonth[m][0], byMonth[m][1]});
            }
        } else {
            // Selected month: daily breakdown
            int daysInMonth = selectedMonth.lengthOfMonth();
            double[][] byDay = new double[daysInMonth][2];
            for (Transaction t : periodTxs) {
                if (t.getDate() == null || t.getAmount() == null) continue;
                if (YearMonth.from(t.getDate()).equals(selectedMonth)) {
                    int idx = t.getDate().getDayOfMonth() - 1;
                    if ("Income".equalsIgnoreCase(t.getType())) byDay[idx][0] += t.getAmount();
                    else if ("Expense".equalsIgnoreCase(t.getType())) byDay[idx][1] += t.getAmount();
                }
            }
            for (int d = 1; d <= daysInMonth; d++) {
                String label = String.format("%02d.%02d", d, selectedMonth.getMonthValue());
                result.add(new Object[]{label, byDay[d - 1][0], byDay[d - 1][1]});
            }
        }
        return result;
    }

    public Integer calculateChangePct(double current, double previous) {
        if (previous <= 0) {
            return null;
        }
        return (int) Math.round(((current - previous) / previous) * 100.0);
    }

    // ================== BUDGET LIMITS (MONTHLY SCOPED) ==================

    public CategoryLimit saveCategoryLimit(CategoryLimit limit) {
        if (limit.getCategory() != null) {
            limit.setCategory(limit.getCategory().trim());
        }
        User user = getCurrentUser();
        limit.setUser(user);

        Optional<CategoryLimit> existing = categoryLimitRepository.findAllByUser(user).stream()
                .filter(l -> l.getCategory() != null && l.getCategory().trim().equalsIgnoreCase(limit.getCategory()))
                .findFirst();
        if (existing.isPresent()) {
            CategoryLimit l = existing.get();
            l.setLimitAmount(limit.getLimitAmount());
            return categoryLimitRepository.save(l);
        }
        return categoryLimitRepository.save(limit);
    }

    public List<CategoryLimit> getAllCategoryLimits() {
        return categoryLimitRepository.findAllByUser(getCurrentUser());
    }

    public void deleteCategoryLimit(Long id) {
        User currentUser = getCurrentUser();
        categoryLimitRepository.findById(id)
                .filter(l -> l.getUser() != null && l.getUser().getId().equals(currentUser.getId()))
                .ifPresent(categoryLimitRepository::delete);
    }

    public List<BudgetStatusDTO> getBudgetStatusesForMonth(YearMonth ym) {
        User user = getCurrentUser();
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();
        List<Transaction> monthTxs = getTransactionsByDateRange(start, end, "date", "desc");
        List<CategoryLimit> limits = categoryLimitRepository.findAllByUser(user);

        List<BudgetStatusDTO> statuses = new ArrayList<>();
        for (CategoryLimit l : limits) {
            String limitCategory = l.getCategory() != null ? l.getCategory().trim() : "";
            double spent = monthTxs.stream()
                    .filter(t -> "Expense".equalsIgnoreCase(t.getType())
                            && t.getCategory() != null
                            && t.getCategory().trim().equalsIgnoreCase(limitCategory)
                            && t.getAmount() != null)
                    .mapToDouble(Transaction::getAmount)
                    .sum();
            statuses.add(new BudgetStatusDTO(l.getId(), limitCategory, l.getLimitAmount(), spent));
        }
        statuses.sort((a, b) -> Double.compare(b.getPercentage(), a.getPercentage()));
        return statuses;
    }

    private void checkAndNotifyBudgetThreshold(User user, String category, double addedAmount, YearMonth ym) {
        if (category == null || category.isBlank()) return;
        Optional<CategoryLimit> optLimit = categoryLimitRepository.findAllByUser(user).stream()
                .filter(l -> l.getCategory() != null && l.getCategory().trim().equalsIgnoreCase(category.trim()))
                .findFirst();
        if (optLimit.isEmpty() || optLimit.get().getLimitAmount() == null || optLimit.get().getLimitAmount() <= 0) {
            return;
        }
        double limit = optLimit.get().getLimitAmount();
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();
        double spent = transactionRepository.findAllByUserOrderByDateDesc(user).stream()
                .filter(t -> "Expense".equalsIgnoreCase(t.getType())
                        && t.getDate() != null && !t.getDate().isBefore(start) && !t.getDate().isAfter(end)
                        && t.getCategory() != null && t.getCategory().trim().equalsIgnoreCase(category.trim())
                        && t.getAmount() != null)
                .mapToDouble(Transaction::getAmount)
                .sum();
        double before = spent - addedAmount;
        if ((before < limit && spent >= limit) || (before < limit * 0.8 && spent >= limit * 0.8)) {
            int pct = (int) Math.round((spent / limit) * 100.0);
            telegramBotService.notifyBudgetAlert(user, optLimit.get().getCategory(), spent, limit, pct);
        }
    }

    // ================== FORMATTING & CSV EXPORT ==================

    public String formatClean(Double amount) {
        if (amount == null) return "0";
        return String.format(Locale.US, "%,.0f", amount).replace(",", " ");
    }

    public String formatSmart(Double amount) {
        if (amount == null) return "0";
        double abs = Math.abs(amount);
        if (abs >= 1_000_000_000) {
            return String.format(Locale.US, "%.2f mlrd", amount / 1_000_000_000.0);
        } else if (abs >= 10_000_000) {
            return String.format(Locale.US, "%.1f mln", amount / 1_000_000.0);
        } else {
            return formatClean(amount);
        }
    }

    public String generateCsvExport(List<Transaction> transactions) {
        StringBuilder csv = new StringBuilder();
        csv.append("\uFEFF"); // UTF-8 BOM for Excel Uzbek compatibility
        csv.append("ID,Sana,Turi,Kategoriya,Tavsif,Summa\n");
        for (Transaction t : transactions) {
            String desc = t.getDescription() != null ? t.getDescription().replace("\"", "\"\"") : "";
            String cat = t.getCategory() != null ? t.getCategory().replace("\"", "\"\"") : "";
            csv.append(t.getId()).append(",")
                    .append(t.getDate()).append(",")
                    .append("Income".equalsIgnoreCase(t.getType()) ? "Daromad" : "Xarajat").append(",")
                    .append("\"").append(cat).append("\",")
                    .append("\"").append(desc).append("\",")
                    .append(t.getAmount() != null ? String.format(Locale.US, "%.0f", t.getAmount()) : "0")
                    .append("\n");
        }
        return csv.toString();
    }
}
