package com.jorabek.finance_tracker.controller;

import com.jorabek.finance_tracker.entity.CategoryLimit;
import com.jorabek.finance_tracker.entity.Debt;
import com.jorabek.finance_tracker.entity.Transaction;
import com.jorabek.finance_tracker.entity.User;
import com.jorabek.finance_tracker.service.DebtService;
import com.jorabek.finance_tracker.service.ExcelExportService;
import com.jorabek.finance_tracker.service.MessageParserService;
import com.jorabek.finance_tracker.service.TelegramBotService;
import com.jorabek.finance_tracker.service.TransactionService;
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

    @Autowired
    public TransactionController(
            TransactionService transactionService,
            DebtService debtService,
            TelegramBotService telegramBotService,
            ExcelExportService excelExportService) {
        this.transactionService = transactionService;
        this.debtService = debtService;
        this.telegramBotService = telegramBotService;
        this.excelExportService = excelExportService;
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

        // Overall real wallet balance (all time)
        double overallBalance = transactionService.getBalance();

        // Period KPIs
        double periodIncome = transactionService.sumByType(periodTransactions, "Income");
        double periodExpense = transactionService.sumByType(periodTransactions, "Expense");
        double periodNet = periodIncome - periodExpense;
        int savingsRate = periodIncome > 0 ? (int) Math.round(((periodIncome - periodExpense) / periodIncome) * 100.0) : 0;

        // Previous month delta (when viewing monthly)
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

        // Model attributes — User & Telegram
        model.addAttribute("username", currentUser.getUsername());
        model.addAttribute("telegramLinked", telegramBotService.isUserLinked(currentUser));
        model.addAttribute("telegramBotUsername", telegramBotService.getBotUsername());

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
        model.addAttribute("formattedBalance", transactionService.formatClean(overallBalance));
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

    @PostMapping("/add")
    public String addTransaction(@ModelAttribute Transaction transaction, RedirectAttributes ra) {
        transactionService.saveTransaction(transaction);
        ra.addFlashAttribute("toastSuccess", "Tranzaksiya muvaffaqiyatli saqlandi!");
        return "redirect:/";
    }

    @PostMapping("/edit/{id}")
    public String editTransaction(@PathVariable Long id, @ModelAttribute Transaction transaction, RedirectAttributes ra) {
        transactionService.updateTransaction(id, transaction);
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