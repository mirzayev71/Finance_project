package com.jorabek.finance_tracker.controller;

import com.jorabek.finance_tracker.dto.BudgetStatusDTO;
import com.jorabek.finance_tracker.dto.WalletViewDTO;
import com.jorabek.finance_tracker.entity.CategoryLimit;
import com.jorabek.finance_tracker.entity.Debt;
import com.jorabek.finance_tracker.entity.Transaction;
import com.jorabek.finance_tracker.entity.User;
import com.jorabek.finance_tracker.service.*;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/")
public class TransactionController {

    private final TransactionService transactionService;
    private final DebtService debtService;
    private final TelegramBotService telegramBotService;
    private final ExcelExportService excelExportService;
    private final WalletService walletService;
    private final CurrencyService currencyService;
    private final SavingsGoalService savingsGoalService;
    private final RecurringPaymentService recurringPaymentService;
    private final AiAdvisorService aiAdvisorService;
    private final UserService userService;

    @Autowired
    public TransactionController(
            TransactionService transactionService,
            DebtService debtService,
            TelegramBotService telegramBotService,
            ExcelExportService excelExportService,
            WalletService walletService,
            CurrencyService currencyService,
            SavingsGoalService savingsGoalService,
            RecurringPaymentService recurringPaymentService,
            AiAdvisorService aiAdvisorService,
            UserService userService) {
        this.transactionService = transactionService;
        this.debtService = debtService;
        this.telegramBotService = telegramBotService;
        this.excelExportService = excelExportService;
        this.walletService = walletService;
        this.currencyService = currencyService;
        this.savingsGoalService = savingsGoalService;
        this.recurringPaymentService = recurringPaymentService;
        this.aiAdvisorService = aiAdvisorService;
        this.userService = userService;
    }

    private YearMonth parseMonth(String monthParam) {
        if (monthParam != null && !monthParam.isBlank()) {
            try {
                return YearMonth.parse(monthParam.trim());
            } catch (Exception ignored) {}
        }
        return YearMonth.now(MessageParserService.TASHKENT_ZONE);
    }

    @GetMapping
    public String index(
            Model model,
            @RequestParam(value = "period", defaultValue = "month") String period,
            @RequestParam(value = "month", required = false) String monthParam,
            @RequestParam(value = "type", required = false, defaultValue = "") String typeFilter,
            @RequestParam(value = "category", required = false, defaultValue = "") String categoryFilter,
            @RequestParam(value = "q", required = false, defaultValue = "") String searchQuery,
            @RequestParam(value = "sortBy", defaultValue = "date") String sortBy,
            @RequestParam(value = "direction", defaultValue = "desc") String direction) {

        User currentUser = transactionService.getCurrentUser();
        YearMonth selectedMonth = parseMonth(monthParam);
        YearMonth prevMonth = selectedMonth.minusMonths(1);
        YearMonth nextMonth = selectedMonth.plusMonths(1);

        LocalDate[] range = transactionService.resolveDateRange(period, selectedMonth);
        List<Transaction> periodTransactions = transactionService.getTransactionsByDateRange(range[0], range[1], sortBy, direction);
        List<Transaction> filteredTransactions = transactionService.filterTransactions(periodTransactions, typeFilter, categoryFilter, searchQuery);

        // Multi-wallet balances & consolidated net worth in UZS (using live CBU USD rate)
        List<WalletViewDTO> wallets = walletService.getWalletViews(currentUser);
        double overallBalanceUzs = wallets.stream().mapToDouble(WalletViewDTO::getBalanceInUzs).sum();

        // Period KPIs
        double periodIncome = transactionService.sumByType(periodTransactions, "Income");
        double periodExpense = transactionService.sumByType(periodTransactions, "Expense");
        double periodNet = periodIncome - periodExpense;
        int savingsRate = periodIncome > 0 ? (int) Math.round(((periodIncome - periodExpense) / periodIncome) * 100.0) : 0;

        // Previous month delta
        Integer incomeChangePct = null;
        Integer expenseChangePct = null;
        if ("month".equalsIgnoreCase(period)) {
            List<Transaction> prevTxs = transactionService.getTransactionsByDateRange(
                    prevMonth.atDay(1), prevMonth.atEndOfMonth(), "date", "desc");
            incomeChangePct = transactionService.calculateChangePct(periodIncome, transactionService.sumByType(prevTxs, "Income"));
            expenseChangePct = transactionService.calculateChangePct(periodExpense, transactionService.sumByType(prevTxs, "Expense"));
        }

        // Two-way debts
        List<Debt> takenDebts = debtService.getTakenDebts();
        List<Debt> givenDebts = debtService.getGivenDebts();
        double totalTakenUnpaid = debtService.getTotalTakenUnpaid();
        double totalGivenUnpaid = debtService.getTotalGivenUnpaid();

        // Charts
        List<Object[]> expenseByCategory = transactionService.getExpenseByCategoryForTransactions(periodTransactions);
        List<Object[]> chartStats = transactionService.getChartDataForPeriod(period, selectedMonth, periodTransactions);

        // User, Telegram & AI
        model.addAttribute("username", currentUser.getUsername());
        model.addAttribute("telegramLinked", telegramBotService.isUserLinked(currentUser));
        model.addAttribute("telegramBotUsername", telegramBotService.getBotUsername());
        model.addAttribute("geminiEnabled", aiAdvisorService.isGeminiEnabled());

        // Wallets, Currency, Goals, Recurring
        model.addAttribute("wallets", wallets);
        model.addAttribute("usdRateFormatted", currencyService.getFormattedUsdRate());
        model.addAttribute("usdRateRaw", currencyService.getUsdRate());
        model.addAttribute("usdRateDate", currencyService.getRateDate());
        model.addAttribute("goals", savingsGoalService.getAllGoals());
        model.addAttribute("recurringPayments", recurringPaymentService.getAllActive());

        // Period & Filters
        model.addAttribute("period", period);
        model.addAttribute("selectedMonth", selectedMonth.toString());
        model.addAttribute("prevMonth", prevMonth.toString());
        model.addAttribute("nextMonth", nextMonth.toString());
        model.addAttribute("monthLabel", transactionService.getMonthLabelUz(selectedMonth));
        model.addAttribute("typeFilter", typeFilter);
        model.addAttribute("categoryFilter", categoryFilter);
        model.addAttribute("searchQuery", searchQuery);
        model.addAttribute("sortBy", sortBy);
        model.addAttribute("direction", direction);
        model.addAttribute("reverseDirection", "asc".equalsIgnoreCase(direction) ? "desc" : "asc");

        // Formatted KPIs
        model.addAttribute("formattedBalance", transactionService.formatClean(overallBalanceUzs));
        model.addAttribute("formattedPeriodNet", transactionService.formatClean(periodNet));
        model.addAttribute("periodNetPositive", periodNet >= 0);
        model.addAttribute("formattedIncome", transactionService.formatClean(periodIncome));
        model.addAttribute("formattedExpense", transactionService.formatClean(periodExpense));
        model.addAttribute("formattedTakenDebts", transactionService.formatClean(totalTakenUnpaid));
        model.addAttribute("formattedGivenDebts", transactionService.formatClean(totalGivenUnpaid));
        model.addAttribute("periodIncomeRaw", periodIncome);
        model.addAttribute("periodExpenseRaw", periodExpense);
        model.addAttribute("savingsRate", savingsRate);
        model.addAttribute("incomeChangePct", incomeChangePct);
        model.addAttribute("expenseChangePct", expenseChangePct);

        // Charts & Lists
        model.addAttribute("expenseByCategory", expenseByCategory);
        model.addAttribute("chartStats", chartStats);
        model.addAttribute("transactions", filteredTransactions);
        model.addAttribute("totalPeriodCount", periodTransactions.size());
        model.addAttribute("takenDebts", takenDebts);
        model.addAttribute("givenDebts", givenDebts);
        model.addAttribute("takenUnpaidCount", takenDebts.stream().filter(d -> "Unpaid".equalsIgnoreCase(d.getStatus())).count());
        model.addAttribute("givenUnpaidCount", givenDebts.stream().filter(d -> "Unpaid".equalsIgnoreCase(d.getStatus())).count());

        // Categories & Monthly Budget Limits
        model.addAttribute("expenseCategories", transactionService.getAllExpenseCategories());
        model.addAttribute("incomeCategories", transactionService.getAllIncomeCategories());
        model.addAttribute("filterCategories", transactionService.getAllFilterCategories(periodTransactions));
        model.addAttribute("budgetStatuses", transactionService.getBudgetStatusesForMonth(selectedMonth));

        // Form backing objects
        model.addAttribute("transaction", new Transaction());
        model.addAttribute("debt", new Debt());
        model.addAttribute("newLimit", new CategoryLimit());
        model.addAttribute("todayIso", LocalDate.now(MessageParserService.TASHKENT_ZONE).toString());

        return "index";
    }

    // ================== TRANSACTIONS ==================

    @PostMapping("/add")
    public String addTransaction(
            @ModelAttribute Transaction transaction,
            @RequestParam(value = "walletId", required = false) Long walletId,
            RedirectAttributes ra) {
        transactionService.saveTransaction(transaction, walletId);
        ra.addFlashAttribute("toastSuccess", "Tranzaksiya muvaffaqiyatli saqlandi!");
        return "redirect:/";
    }

    @PostMapping("/edit/{id}")
    public String editTransaction(
            @PathVariable Long id,
            @ModelAttribute Transaction transaction,
            @RequestParam(value = "walletId", required = false) Long walletId,
            RedirectAttributes ra) {
        transactionService.updateTransaction(id, transaction, walletId);
        ra.addFlashAttribute("toastSuccess", "Tranzaksiya yangilandi!");
        return "redirect:/";
    }

    @PostMapping("/delete/{id}")
    public String deleteTransactionPost(@PathVariable Long id, RedirectAttributes ra) {
        transactionService.deleteTransaction(id);
        ra.addFlashAttribute("toastInfo", "Tranzaksiya o'chirildi.");
        return "redirect:/";
    }

    @GetMapping("/delete/{id}")
    public String deleteTransaction(@PathVariable Long id, RedirectAttributes ra) {
        transactionService.deleteTransaction(id);
        ra.addFlashAttribute("toastInfo", "Tranzaksiya o'chirildi.");
        return "redirect:/";
    }

    // ================== WALLETS & TRANSFERS ==================

    @PostMapping("/wallets/add")
    public String addWallet(
            @RequestParam("name") String name,
            @RequestParam(value = "walletType", defaultValue = "CARD") String walletType,
            @RequestParam(value = "currency", defaultValue = "UZS") String currency,
            @RequestParam(value = "initialBalance", defaultValue = "0") Double initialBalance,
            RedirectAttributes ra) {
        walletService.createWallet(name, walletType, currency, initialBalance);
        ra.addFlashAttribute("toastSuccess", "Yangi hamyon qo'shildi!");
        return "redirect:/#wallets-section";
    }

    @PostMapping("/wallets/transfer")
    public String transferBetweenWallets(
            @RequestParam("fromWalletId") Long fromWalletId,
            @RequestParam("toWalletId") Long toWalletId,
            @RequestParam("amount") Double amount,
            @RequestParam(value = "customRate", required = false) Double customRate,
            @RequestParam(value = "note", required = false) String note,
            RedirectAttributes ra) {
        boolean ok = walletService.transfer(fromWalletId, toWalletId, amount, customRate, note);
        if (ok) {
            ra.addFlashAttribute("toastSuccess", "Hamyonlar o'rtasida o'tkazma bajarildi!");
        } else {
            ra.addFlashAttribute("toastInfo", "O'tkazma bajarilmadi: turli hamyonlar va musbat summa kiriting.");
        }
        return "redirect:/#wallets-section";
    }

    @PostMapping("/wallets/delete/{id}")
    public String deleteWallet(@PathVariable Long id, RedirectAttributes ra) {
        boolean ok = walletService.deleteWallet(id);
        ra.addFlashAttribute("toastInfo", ok ? "Hamyon o'chirildi." : "Kamida 1 ta hamyon qolishi kerak.");
        return "redirect:/#wallets-section";
    }

    // ================== SAVINGS GOALS ==================

    @PostMapping("/goals/add")
    public String addGoal(
            @RequestParam("title") String title,
            @RequestParam("targetAmount") Double targetAmount,
            @RequestParam(value = "currentAmount", defaultValue = "0") Double currentAmount,
            @RequestParam(value = "deadline", required = false) String deadlineStr,
            @RequestParam(value = "icon", defaultValue = "bi-bullseye") String icon,
            RedirectAttributes ra) {
        LocalDate deadline = null;
        if (deadlineStr != null && !deadlineStr.isBlank()) {
            try { deadline = LocalDate.parse(deadlineStr.trim()); } catch (Exception ignored) {}
        }
        savingsGoalService.createGoal(title, targetAmount, currentAmount, deadline, icon);
        ra.addFlashAttribute("toastSuccess", "Jamg'arma maqsadi yaratildi!");
        return "redirect:/#goals-section";
    }

    @PostMapping("/goals/contribute/{id}")
    public String contributeGoal(
            @PathVariable Long id,
            @RequestParam("amount") Double amount,
            @RequestParam(value = "walletId", required = false) Long walletId,
            RedirectAttributes ra) {
        savingsGoalService.contribute(id, amount, walletId);
        ra.addFlashAttribute("toastSuccess", "Maqsadga pul qo'shildi!");
        return "redirect:/#goals-section";
    }

    @PostMapping("/goals/delete/{id}")
    public String deleteGoal(@PathVariable Long id, RedirectAttributes ra) {
        savingsGoalService.deleteGoal(id);
        ra.addFlashAttribute("toastInfo", "Maqsad o'chirildi.");
        return "redirect:/#goals-section";
    }

    // ================== RECURRING PAYMENTS ==================

    @PostMapping("/recurring/add")
    public String addRecurring(
            @RequestParam("title") String title,
            @RequestParam("amount") Double amount,
            @RequestParam(value = "type", defaultValue = "Expense") String type,
            @RequestParam(value = "category", defaultValue = "Kommunal") String category,
            @RequestParam(value = "dayOfMonth", defaultValue = "1") Integer dayOfMonth,
            RedirectAttributes ra) {
        recurringPaymentService.create(title, amount, type, category, dayOfMonth);
        ra.addFlashAttribute("toastSuccess", "Takroriy to'lov qo'shildi!");
        return "redirect:/#recurring-section";
    }

    @PostMapping("/recurring/pay/{id}")
    public String payRecurring(
            @PathVariable Long id,
            @RequestParam(value = "walletId", required = false) Long walletId,
            RedirectAttributes ra) {
        recurringPaymentService.markPaidNow(id, walletId);
        ra.addFlashAttribute("toastSuccess", "Oylik to'lov tasdiqlandi va tranzaksiya yaratildi!");
        return "redirect:/#recurring-section";
    }

    @PostMapping("/recurring/delete/{id}")
    public String deleteRecurring(@PathVariable Long id, RedirectAttributes ra) {
        recurringPaymentService.delete(id);
        ra.addFlashAttribute("toastInfo", "Takroriy to'lov o'chirildi.");
        return "redirect:/#recurring-section";
    }

    // ================== DEBTS & BUDGET LIMITS ==================

    @PostMapping("/debts/add")
    public String addDebt(@ModelAttribute Debt debt, RedirectAttributes ra) {
        debtService.saveDebt(debt);
        ra.addFlashAttribute("toastSuccess", "Qarz yozuvi qo'shildi!");
        return "redirect:/#debts-section";
    }

    @PostMapping("/debts/pay/{id}")
    public String payDebtPost(@PathVariable Long id, RedirectAttributes ra) {
        debtService.payDebt(id);
        ra.addFlashAttribute("toastSuccess", "Qarz yopildi va tranzaksiya avtomatik qo'shildi!");
        return "redirect:/#debts-section";
    }

    @GetMapping("/debts/pay/{id}")
    public String payDebt(@PathVariable Long id, RedirectAttributes ra) {
        debtService.payDebt(id);
        ra.addFlashAttribute("toastSuccess", "Qarz yopildi va tranzaksiya avtomatik qo'shildi!");
        return "redirect:/#debts-section";
    }

    @PostMapping("/debts/delete/{id}")
    public String deleteDebtPost(@PathVariable Long id, RedirectAttributes ra) {
        debtService.deleteDebt(id);
        ra.addFlashAttribute("toastInfo", "Qarz yozuvi o'chirildi.");
        return "redirect:/#debts-section";
    }

    @GetMapping("/debts/delete/{id}")
    public String deleteDebt(@PathVariable Long id, RedirectAttributes ra) {
        debtService.deleteDebt(id);
        ra.addFlashAttribute("toastInfo", "Qarz yozuvi o'chirildi.");
        return "redirect:/#debts-section";
    }

    @PostMapping("/limits/add")
    public String addLimit(@ModelAttribute CategoryLimit categoryLimit, RedirectAttributes ra) {
        transactionService.saveCategoryLimit(categoryLimit);
        ra.addFlashAttribute("toastSuccess", "Oylik budjet limiti saqlandi!");
        return "redirect:/#budget-section";
    }

    @PostMapping("/limits/delete/{id}")
    public String deleteLimitPost(@PathVariable Long id, RedirectAttributes ra) {
        transactionService.deleteCategoryLimit(id);
        ra.addFlashAttribute("toastInfo", "Budjet limiti o'chirildi.");
        return "redirect:/#budget-section";
    }

    @GetMapping("/limits/delete/{id}")
    public String deleteLimit(@PathVariable Long id, RedirectAttributes ra) {
        transactionService.deleteCategoryLimit(id);
        ra.addFlashAttribute("toastInfo", "Budjet limiti o'chirildi.");
        return "redirect:/#budget-section";
    }

    // ================== AI ADVISOR & PROFILE ==================

    @PostMapping("/api/ai/analyze")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> analyzeWithAi(
            @RequestParam(value = "period", defaultValue = "month") String period,
            @RequestParam(value = "month", required = false) String monthParam) {
        User currentUser = transactionService.getCurrentUser();
        YearMonth ym = parseMonth(monthParam);
        LocalDate[] range = transactionService.resolveDateRange(period, ym);
        List<Transaction> periodTxs = transactionService.getTransactionsByDateRange(range[0], range[1], "date", "desc");

        double income = transactionService.sumByType(periodTxs, "Income");
        double expense = transactionService.sumByType(periodTxs, "Expense");
        double netWorth = walletService.getTotalNetWorthInUzs(currentUser);
        double takenDebts = debtService.getTotalTakenUnpaid();
        double givenDebts = debtService.getTotalGivenUnpaid();
        List<Object[]> topCats = transactionService.getExpenseByCategoryForTransactions(periodTxs);
        List<BudgetStatusDTO> budgets = transactionService.getBudgetStatusesForMonth(ym);

        String label = "month".equalsIgnoreCase(period) ? transactionService.getMonthLabelUz(ym)
                : ("week".equalsIgnoreCase(period) ? "Oxirgi 7 kun" : ("year".equalsIgnoreCase(period) ? ym.getYear() + "-yil" : "Barcha vaqt"));

        return ResponseEntity.ok(aiAdvisorService.analyzeFinances(
                label, income, expense, netWorth, takenDebts, givenDebts, topCats, budgets));
    }

    @PostMapping("/profile/change-password")
    public String changePassword(
            @RequestParam("currentPassword") String currentPassword,
            @RequestParam("newPassword") String newPassword,
            RedirectAttributes ra) {
        User user = transactionService.getCurrentUser();
        boolean ok = userService.changePassword(user, currentPassword, newPassword);
        if (ok) {
            ra.addFlashAttribute("toastSuccess", "Parol muvaffaqiyatli yangilandi!");
        } else {
            ra.addFlashAttribute("toastInfo", "Joriy parol noto'g'ri yoki yangi parol 4 ta belgidan kam.");
        }
        return "redirect:/";
    }

    // ================== EXPORTS & TELEGRAM ==================

    @GetMapping("/export/csv")
    public void exportToCsv(
            @RequestParam(value = "period", defaultValue = "month") String period,
            @RequestParam(value = "month", required = false) String monthParam,
            HttpServletResponse response) throws IOException {
        YearMonth ym = parseMonth(monthParam);
        LocalDate[] range = transactionService.resolveDateRange(period, ym);
        List<Transaction> txs = transactionService.getTransactionsByDateRange(range[0], range[1], "date", "desc");

        String filename = "finance_" + period + "_" + ym + ".csv";
        response.setContentType("text/csv; charset=UTF-8");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"");
        response.getWriter().write(transactionService.generateCsvExport(txs));
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportToExcel(
            @RequestParam(value = "period", defaultValue = "month") String period,
            @RequestParam(value = "month", required = false) String monthParam) throws IOException {
        YearMonth ym = parseMonth(monthParam);
        LocalDate[] range = transactionService.resolveDateRange(period, ym);
        List<Transaction> txs = transactionService.getTransactionsByDateRange(range[0], range[1], "date", "desc");

        byte[] xlsx = excelExportService.generateTransactionsXlsx(txs, "Finance " + ym);
        String filename = "finance_" + period + "_" + ym + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(xlsx);
    }

    @PostMapping("/telegram/link")
    @ResponseBody
    public ResponseEntity<Map<String, String>> generateTelegramLink() {
        User currentUser = transactionService.getCurrentUser();
        String url = telegramBotService.createDeepLinkUrl(currentUser);
        return ResponseEntity.ok(Map.of("url", url));
    }

    @PostMapping("/telegram/unlink")
    public String unlinkTelegram(RedirectAttributes ra) {
        telegramBotService.unlinkUser(transactionService.getCurrentUser());
        ra.addFlashAttribute("toastInfo", "Telegram bot akkauntdan uzildi.");
        return "redirect:/";
    }
}