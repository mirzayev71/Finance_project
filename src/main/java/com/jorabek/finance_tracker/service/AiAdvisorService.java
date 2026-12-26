package com.jorabek.finance_tracker.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jorabek.finance_tracker.dto.BudgetStatusDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;

@Service
public class AiAdvisorService {

    private static final Logger log = LoggerFactory.getLogger(AiAdvisorService.class);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String geminiApiKey;
    private final String geminiModel;

    public AiAdvisorService(
            ObjectMapper objectMapper,
            @Value("${gemini.api.key:}") String geminiApiKey,
            @Value("${gemini.model:gemini-3.5-flash-lite}") String geminiModel) {
        this.objectMapper = objectMapper;
        this.geminiApiKey = geminiApiKey != null ? geminiApiKey.trim() : "";
        this.geminiModel = (geminiModel != null && !geminiModel.isBlank()) ? geminiModel.trim() : "gemini-3.5-flash-lite";
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public boolean isGeminiEnabled() {
        return !geminiApiKey.isEmpty();
    }

    public Map<String, Object> analyzeFinances(
            String periodLabel,
            double income,
            double expense,
            double netWorthUzs,
            double takenDebts,
            double givenDebts,
            List<Object[]> topCategories,
            List<BudgetStatusDTO> budgets) {

        int savingsRate = income > 0 ? (int) Math.round(((income - expense) / income) * 100.0) : 0;
        int score = calculateHealthScore(income, expense, savingsRate, takenDebts, budgets);

        // Try Gemini AI if API key is configured
        if (isGeminiEnabled()) {
            String geminiText = callGeminiAdvisor(periodLabel, income, expense, netWorthUzs, takenDebts, givenDebts, savingsRate, topCategories, budgets);
            if (geminiText != null && !geminiText.isBlank()) {
                return Map.of(
                        "source", "gemini",
                        "score", score,
                        "analysis", geminiText
                );
            }
        }

        // Smart rule-based fallback so the button ALWAYS delivers high-value Uzbek insights
        return Map.of(
                "source", "smart",
                "score", score,
                "analysis", buildSmartLocalAnalysis(periodLabel, income, expense, netWorthUzs, takenDebts, givenDebts, savingsRate, topCategories, budgets)
        );
    }

    private int calculateHealthScore(double income, double expense, int savingsRate, double takenDebts, List<BudgetStatusDTO> budgets) {
        if (income <= 0 && expense <= 0) return 7;
        int score = 6;
        if (savingsRate >= 30) score += 3;
        else if (savingsRate >= 15) score += 2;
        else if (savingsRate >= 5) score += 1;
        else if (expense > income) score -= 2;

        if (takenDebts > income && income > 0) score -= 2;
        else if (takenDebts == 0) score += 1;

        long overBudgets = budgets.stream().filter(BudgetStatusDTO::isOverLimit).count();
        score -= (int) Math.min(2, overBudgets);
        return Math.max(1, Math.min(10, score));
    }

    private String buildSmartLocalAnalysis(
            String periodLabel, double income, double expense, double netWorthUzs,
            double takenDebts, double givenDebts, int savingsRate,
            List<Object[]> topCategories, List<BudgetStatusDTO> budgets) {

        StringBuilder sb = new StringBuilder();
        sb.append("📅 Davr: ").append(periodLabel).append("\n\n");

        if (income <= 0 && expense <= 0) {
            sb.append("Hali bu davrda yetarli operatsiya kiritilmagan. Bir nechta xarajat va daromad qo'shsangiz, aniq moliyaviy tahlil va tejash rejasini tuzib beraman.");
            return sb.toString();
        }

        // 1. Cashflow & Savings Rate
        sb.append("1. Kirim-chiqim va jamg'arma holati:\n");
        if (income > 0 && expense <= income) {
            sb.append("• Daromadingizning ").append(savingsRate).append("% qismini saqlab qolgansiz (");
            sb.append(fmt(income - expense)).append(" so'm sof foyda). ");
            if (savingsRate >= 20) {
                sb.append("Ajoyib natija — 50/30/20 qoidasiga to'liq mos!\n");
            } else {
                sb.append("Ideal maqsad kamida 20% jamg'arish — yana ").append(20 - savingsRate).append("% ga oshirishga harakat qiling.\n");
            }
        } else if (expense > income) {
            sb.append("• Diqqat: xarajatlar daromaddan ").append(fmt(expense - income))
                    .append(" so'mga oshib ketgan. Keraksiz xarajatlarni zudlik bilan qisqartirish tavsiya etiladi.\n");
        }

        // 2. Top Category Analysis
        if (!topCategories.isEmpty() && expense > 0) {
            String topCat = String.valueOf(topCategories.get(0)[0]);
            double topAmt = ((Number) topCategories.get(0)[1]).doubleValue();
            int topPct = (int) Math.round((topAmt / expense) * 100.0);
            sb.append("\n2. Eng katta xarajat manbai:\n");
            sb.append("• \"").append(topCat).append("\" — ").append(fmt(topAmt)).append(" so'm (jami xarajatning ").append(topPct).append("% qismi). ");
            if (topPct >= 40) {
                sb.append("Bu kategoriya juda yuqori ulushni egallagan — unga oylik budjet limiti o'rnatib, 15-20% qisqartirish orqali oyiga ~")
                        .append(fmt(topAmt * 0.15)).append(" so'm tejashingiz mumkin.\n");
            } else {
                sb.append("Taqsimot nisbatan muvozanatli.\n");
            }
        }

        // 3. Debts & Budgets
        sb.append("\n3. Aniq tavsiyalar:\n");
        if (takenDebts > 0) {
            sb.append("• To'lanmagan qarzlaringiz: ").append(fmt(takenDebts)).append(" so'm. Har daromad tushganda kamida 10-15% ni qarz yopishga ajrating.\n");
        }
        if (givenDebts > 0) {
            sb.append("• Sizga qaytarilishi kerak bo'lgan qarzlar: ").append(fmt(givenDebts)).append(" so'm — qaytarish sanalarini nazorat qiling.\n");
        }
        long overCount = budgets.stream().filter(BudgetStatusDTO::isOverLimit).count();
        if (overCount > 0) {
            sb.append("• ").append(overCount).append(" ta kategoriyada oylik limit oshib ketgan — shu kategoriyalarda kunlik limit belgilang.\n");
        } else if (budgets.isEmpty()) {
            sb.append("• Eng ko'p xarajat qiladigan 2-3 ta kategoriyaga Oylik Budjet limiti qo'ying — 80% ga yetganda Telegram bot sizni ogohlantiradi.\n");
        }
        sb.append("• Umumiy sof kapitalingiz (barcha hamyonlar): ").append(fmt(netWorthUzs)).append(" so'm.");
        return sb.toString();
    }

    private String callGeminiAdvisor(
            String periodLabel, double income, double expense, double netWorthUzs,
            double takenDebts, double givenDebts, int savingsRate,
            List<Object[]> topCategories, List<BudgetStatusDTO> budgets) {
        try {
            StringBuilder data = new StringBuilder();
            data.append("Davr: ").append(periodLabel)
                    .append("\nDaromad: ").append(fmt(income)).append(" so'm")
                    .append("\nXarajat: ").append(fmt(expense)).append(" so'm")
                    .append("\nJamg'arma foizi: ").append(savingsRate).append("%")
                    .append("\nUmumiy balans (barcha hamyonlar): ").append(fmt(netWorthUzs)).append(" so'm")
                    .append("\nOlingan qarzlar: ").append(fmt(takenDebts)).append(" so'm")
                    .append("\nBerilgan qarzlar: ").append(fmt(givenDebts)).append(" so'm\nTop xarajatlar: ");
            for (int i = 0; i < Math.min(5, topCategories.size()); i++) {
                data.append(topCategories.get(i)[0]).append("=").append(fmt(((Number) topCategories.get(i)[1]).doubleValue())).append("; ");
            }
            if (!budgets.isEmpty()) {
                data.append("\nBudjet limitlari: ");
                for (BudgetStatusDTO b : budgets) {
                    data.append(b.getCategory()).append(" ").append(b.getRoundedPercentage()).append("%; ");
                }
            }

            String prompt = "Sen professional shaxsiy moliyaviy maslahatchisan. Quyidagi foydalanuvchi ma'lumotlari asosida O'ZBEK tilida qisqa, aniq va foydali tahlil ber (maksimal 180 so'z, markdown belgilarsiz toza matn va • nuqtalar bilan):\n"
                    + "1) Umumiy baho\n2) Eng muhim kuzatuv\n3) 3 ta amaliy tejash/reja tavsiyasi\n\n" + data;

            Map<String, Object> body = Map.of(
                    "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                    "generationConfig", Map.of("temperature", 0.4)
            );
            String jsonBody = objectMapper.writeValueAsString(body);
            for (String model : List.of(geminiModel, "gemini-3.5-flash-lite", "gemini-2.5-flash-lite")) {
                String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + geminiApiKey;
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(20))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                        .build();
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() == 200) {
                    JsonNode root = objectMapper.readTree(resp.body());
                    String txt = root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("").trim();
                    if (!txt.isBlank()) return txt;
                }
            }
        } catch (Exception e) {
            log.warn("Gemini advisor call failed, falling back to local analyzer: {}", e.getMessage());
        }
        return null;
    }

    private String fmt(double val) {
        return String.format(Locale.US, "%,.0f", val).replace(",", " ");
    }
}
