package com.jorabek.finance_tracker.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class MessageParserService {

    private static final Logger log = LoggerFactory.getLogger(MessageParserService.class);
    public static final ZoneId TASHKENT_ZONE = ZoneId.of("Asia/Tashkent");

    public record ParsedTransaction(
            String type,        // "Income" or "Expense"
            Double amount,
            String category,
            String description,
            LocalDate date,
            String source       // "local" or "gemini"
    ) {}

    private static final Pattern AMOUNT_PATTERN = Pattern.compile(
            "(?<sign>[+-])?\\s*(?<num>\\d{1,3}(?:[\\s,_]\\d{3})+|\\d+(?:[.,]\\d+)?)\\s*(?<unit>mlrd|milliard|млрд|mln|million|млн|ming(?:ga|dan|lik)?|тыс(?:яч[аи]?)?|k|к|m|м)?\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static final List<String> INCOME_KEYWORDS = List.of(
            "oylik", "maosh", "tushdi", "tushum", "daromad", "kirim", "keldi",
            "avans", "bonus", "mukofot", "sotdim", "sotuv", "foyda", "qaytardi",
            "berdi", "stipendiya", "olindi", "salary", "income", "earned",
            "зарплата", "доход", "пришло", "поступление", "перевели", "премия"
    );

    private static final Map<String, List<String>> EXPENSE_CATEGORY_KEYWORDS = new LinkedHashMap<>();
    static {
        EXPENSE_CATEGORY_KEYWORDS.put("Oziq-ovqat", List.of(
                "non", "ovqat", "tushlik", "nonushta", "kechki", "choy", "kofe", "qahva",
                "osh", "plov", "somsa", "shashlik", "lavash", "burger", "pitsa", "pizza",
                "bozor", "bozorlik", "market", "korzinka", "havas", "makro", "baraka",
                "meva", "sabzavot", "gosht", "go'sht", "sut", "suv", "kola", "cola",
                "ichimlik", "shirinlik", "tort", "kafe", "restoran", "food", "lunch",
                "dinner", "coffee", "grocery", "еда", "обед", "завтрак", "ужин", "продукты", "кофе", "магазин"
        ));
        EXPENSE_CATEGORY_KEYWORDS.put("Transport", List.of(
                "taksi", "taxi", "yandex", "avtobus", "metro", "benzin", "metan", "propan",
                "zapravka", "yolkira", "yo'lkira", "yol", "yo'l", "moyka", "mashina",
                "avto", "parkovka", "transport", "bilet", "poyezd", "samolyot",
                "такси", "метро", "автобус", "бензин", "проезд"
        ));
        EXPENSE_CATEGORY_KEYWORDS.put("Kommunal", List.of(
                "svet", "elektr", "gaz", "kommunal", "ijara", "kvartira", "arenda",
                "musor", "issiq", "isitish", "uy", "komunal", "коммуналка", "аренда", "свет", "квартира"
        ));
        EXPENSE_CATEGORY_KEYWORDS.put("Aloqa va Internet", List.of(
                "internet", "wifi", "wi-fi", "telefon", "paynet", "beeline", "ucell",
                "uzmobile", "mobiuz", "tarif", "megabayt", "aloqa", "sim", "связь", "интернет", "телефон"
        ));
        EXPENSE_CATEGORY_KEYWORDS.put("Kiyim-kechak", List.of(
                "kiyim", "oyoq", "krossovka", "tufli", "koylak", "ko'ylak", "shim",
                "kurtka", "futbolka", "shapka", "palto", "clothing", "shoes", "одежда", "обувь"
        ));
        EXPENSE_CATEGORY_KEYWORDS.put("Sog'liq", List.of(
                "dori", "dorixona", "apteka", "shifokor", "doktor", "vrach", "klinika",
                "analiz", "tish", "stomatolog", "kasalxona", "vitamin", "health", "аптека", "врач", "лекарство"
        ));
        EXPENSE_CATEGORY_KEYWORDS.put("Ta'lim", List.of(
                "kurs", "kitob", "daftar", "ruchka", "kontrakt", "oqish", "o'qish",
                "repetitor", "dars", "universitet", "maktab", "talim", "ta'lim", "udemy",
                "education", "book", "course", "обучение", "книга", "курс"
        ));
        EXPENSE_CATEGORY_KEYWORDS.put("O'yin-kulgi", List.of(
                "kino", "teatr", "park", "oyin", "o'yin", "playstation", "ps5", "billiard",
                "bowling", "sayohat", "dam", "konsert", "sport", "zal", "fitnes", "кино", "развлечения"
        ));
        EXPENSE_CATEGORY_KEYWORDS.put("Sovg'a va Xayriya", List.of(
                "sovga", "sovg'a", "gul", "toy", "to'y", "tugilgan", "tug'ilgan",
                "ehson", "sadaqa", "xayriya", "gift", "подарок"
        ));
        EXPENSE_CATEGORY_KEYWORDS.put("Qarz to'lovi", List.of(
                "qarz", "kredit", "nasiya", "muddatli", "rassrochka", "debt", "loan", "долг", "кредит"
        ));
    }

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String geminiApiKey;
    private final String geminiModel;

    public MessageParserService(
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

    public List<ParsedTransaction> parseTextSmart(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return List.of();
        }
        String trimmed = rawText.trim();
        String[] lines = trimmed.split("\\r?\\n");

        // Try local parser line-by-line first (0 API quota, <1ms latency)
        List<ParsedTransaction> localResults = new ArrayList<>();
        boolean allLinesParsed = true;
        boolean hasAmbiguousCategory = false;

        for (String line : lines) {
            String clean = line.trim();
            if (clean.isEmpty()) continue;

            // If a single line contains multiple distinct amounts (e.g., "tushlik 40 ming va taksi 15 ming"), prefer Gemini if available
            if (isGeminiEnabled() && countAmountMatches(clean) > 1) {
                allLinesParsed = false;
                break;
            }

            Optional<ParsedTransaction> parsed = parseSingleLineLocally(clean);
            if (parsed.isPresent()) {
                ParsedTransaction tx = parsed.get();
                if ("Boshqa".equals(tx.category())) {
                    hasAmbiguousCategory = true;
                }
                localResults.add(tx);
            } else {
                allLinesParsed = false;
            }
        }

        // If Gemini is enabled and local parser couldn't parse everything cleanly (or category was unknown "Boshqa"), try Gemini
        if (isGeminiEnabled() && (!allLinesParsed || (localResults.isEmpty()) || hasAmbiguousCategory)) {
            List<ParsedTransaction> geminiResults = parseWithGeminiText(trimmed);
            if (!geminiResults.isEmpty()) {
                return geminiResults;
            }
        }

        return localResults;
    }

    private int countAmountMatches(String text) {
        Matcher m = AMOUNT_PATTERN.matcher(text);
        int count = 0;
        while (m.find()) {
            Double val = parseAmountFromMatch(m);
            if (val != null && val >= 100) {
                count++;
            }
        }
        return count;
    }

    public Optional<ParsedTransaction> parseSingleLineLocally(String line) {
        Matcher m = AMOUNT_PATTERN.matcher(line);
        Double bestAmount = null;
        int matchStart = -1;
        int matchEnd = -1;
        String detectedSign = null;

        while (m.find()) {
            Double val = parseAmountFromMatch(m);
            if (val != null && val > 0) {
                // Prefer the largest or first meaningful number (skip tiny numbers like "2 ta" if larger price exists)
                if (bestAmount == null || (bestAmount < 100 && val >= 100) || (m.group("unit") != null && bestAmount < val)) {
                    bestAmount = val;
                    matchStart = m.start();
                    matchEnd = m.end();
                    detectedSign = m.group("sign");
                }
            }
        }

        if (bestAmount == null || bestAmount <= 0) {
            return Optional.empty();
        }

        String lower = normalizeUzbek(line);
        String type = detectType(lower, detectedSign);
        String category = detectCategory(lower, type);
        LocalDate date = detectDate(lower);

        // Build clean description
        String descPart = (line.substring(0, matchStart) + " " + line.substring(matchEnd))
                .replaceAll("(?i)\\b(so'?m(?:ga|dan)?|sum(?:ga|dan)?|uzs|kecha|bugun)\\b", " ")
                .replaceAll("^[\\s,:;\\-+]+|[\\s,:;\\-]+$", "")
                .replaceAll("\\s+", " ")
                .trim();
        if (descPart.isEmpty()) {
            descPart = category;
        } else {
            descPart = Character.toUpperCase(descPart.charAt(0)) + descPart.substring(1);
        }

        return Optional.of(new ParsedTransaction(type, bestAmount, category, descPart, date, "local"));
    }

    private Double parseAmountFromMatch(Matcher m) {
        String numStr = m.group("num");
        String unit = m.group("unit");
        if (numStr == null) return null;

        String cleaned = numStr.replace(" ", "").replace("_", "");
        // Distinguish thousand separator (e.g., 50,000 or 50.000) from decimal (e.g., 1.5 mln)
        if (cleaned.matches("\\d{1,3}([.,]\\d{3})+")) {
            cleaned = cleaned.replace(",", "").replace(".", "");
        } else {
            cleaned = cleaned.replace(",", ".");
        }

        double base;
        try {
            base = Double.parseDouble(cleaned);
        } catch (NumberFormatException e) {
            return null;
        }

        if (unit != null && !unit.isBlank()) {
            String u = unit.toLowerCase(Locale.ROOT);
            if (u.startsWith("mlrd") || u.startsWith("milliard") || u.startsWith("млрд")) {
                base *= 1_000_000_000.0;
            } else if (u.startsWith("mln") || u.startsWith("million") || u.startsWith("млн") || u.equals("m") || u.equals("м")) {
                base *= 1_000_000.0;
            } else if (u.startsWith("ming") || u.startsWith("тыс") || u.equals("k") || u.equals("к")) {
                base *= 1_000.0;
            }
        }
        return base;
    }

    private String detectType(String normalizedLower, String sign) {
        if ("+".equals(sign)) return "Income";
        if ("-".equals(sign)) return "Expense";
        for (String kw : INCOME_KEYWORDS) {
            if (normalizedLower.contains(kw)) {
                return "Income";
            }
        }
        return "Expense";
    }

    private String detectCategory(String normalizedLower, String type) {
        if ("Income".equals(type)) {
            if (containsAny(normalizedLower, List.of("oylik", "maosh", "avans", "bonus", "stipendiya", "salary", "зарплата"))) {
                return "Oylik / Maosh";
            }
            if (containsAny(normalizedLower, List.of("zakaz", "buyurtma", "loyiha", "proyekt", "frilans", "savdo", "sotdim", "foyda", "klient", "mijoz"))) {
                return "Biznes / Frilans";
            }
            if (containsAny(normalizedLower, List.of("qarz", "qaytardi"))) {
                return "Qarz qaytishi";
            }
            return "Daromad";
        }

        for (Map.Entry<String, List<String>> entry : EXPENSE_CATEGORY_KEYWORDS.entrySet()) {
            if (containsAny(normalizedLower, entry.getValue())) {
                return entry.getKey();
            }
        }
        return "Boshqa";
    }

    private LocalDate detectDate(String normalizedLower) {
        LocalDate today = LocalDate.now(TASHKENT_ZONE);
        if (normalizedLower.contains("kecha") || normalizedLower.contains("вчера") || normalizedLower.contains("yesterday")) {
            return today.minusDays(1);
        }
        return today;
    }

    private boolean containsAny(String text, List<String> keywords) {
        for (String kw : keywords) {
            if (text.contains(normalizeUzbek(kw))) {
                return true;
            }
        }
        return false;
    }

    private String normalizeUzbek(String s) {
        return s.toLowerCase(Locale.ROOT)
                .replace("ʻ", "'")
                .replace("’", "'")
                .replace("`", "'")
                .replace("‘", "'");
    }

    // ================== GEMINI API (TEXT + VOICE) ==================

    public List<ParsedTransaction> parseWithGeminiText(String text) {
        if (!isGeminiEnabled()) return List.of();
        try {
            Map<String, Object> body = Map.of(
                    "contents", List.of(Map.of(
                            "parts", List.of(
                                    Map.of("text", buildGeminiPrompt() + "\n\nFoydalanuvchi xabari:\n" + text)
                            )
                    )),
                    "generationConfig", Map.of(
                            "temperature", 0.1,
                            "responseMimeType", "application/json"
                    )
            );
            return callGeminiWithFallback(body);
        } catch (Exception e) {
            log.warn("Gemini text parsing failed: {}", e.getMessage());
            return List.of();
        }
    }

    public List<ParsedTransaction> parseWithGeminiAudio(byte[] audioBytes, String mimeType) {
        if (!isGeminiEnabled() || audioBytes == null || audioBytes.length == 0) {
            return List.of();
        }
        try {
            String base64Audio = Base64.getEncoder().encodeToString(audioBytes);
            String resolvedMime = (mimeType != null && !mimeType.isBlank()) ? mimeType : "audio/ogg";
            Map<String, Object> body = Map.of(
                    "contents", List.of(Map.of(
                            "parts", List.of(
                                    Map.of("text", buildGeminiPrompt() + "\n\nYuqoridagi qoidalarga muvofiq quyidagi ovozli xabardagi barcha xarajat va daromadlarni JSON ro'yxat sifatida ajratib ber."),
                                    Map.of("inline_data", Map.of(
                                            "mime_type", resolvedMime,
                                            "data", base64Audio
                                    ))
                            )
                    )),
                    "generationConfig", Map.of(
                            "temperature", 0.1,
                            "responseMimeType", "application/json"
                    )
            );
            return callGeminiWithFallback(body);
        } catch (Exception e) {
            log.warn("Gemini audio parsing failed: {}", e.getMessage());
            return List.of();
        }
    }

    public List<ParsedTransaction> parseWithGeminiImage(byte[] imageBytes, String mimeType, String caption) {
        if (!isGeminiEnabled() || imageBytes == null || imageBytes.length == 0) {
            return List.of();
        }
        try {
            String base64Img = Base64.getEncoder().encodeToString(imageBytes);
            String resolvedMime = (mimeType != null && !mimeType.isBlank()) ? mimeType : "image/jpeg";
            String captionNote = (caption != null && !caption.isBlank()) ? ("\nFoydalanuvchi izohi: " + caption) : "";
            String prompt = buildGeminiPrompt()
                    + "\n\nQuyidagi chek (kvitansiya) yoki to'lov skrinshoti rasmidan yakuniy to'langan umumiy summani (JAMI / ИТОГО / TOTAL), do'kon yoki xizmat nomini va mos kategoriyani aniqlab bitta JSON element (massiv ichida) qaytargin."
                    + captionNote;
            Map<String, Object> body = Map.of(
                    "contents", List.of(Map.of(
                            "parts", List.of(
                                    Map.of("text", prompt),
                                    Map.of("inline_data", Map.of(
                                            "mime_type", resolvedMime,
                                            "data", base64Img
                                    ))
                            )
                    )),
                    "generationConfig", Map.of(
                            "temperature", 0.1,
                            "responseMimeType", "application/json"
                    )
            );
            return callGeminiWithFallback(body);
        } catch (Exception e) {
            log.warn("Gemini receipt OCR failed: {}", e.getMessage());
            return List.of();
        }
    }

    private String buildGeminiPrompt() {
        LocalDate today = LocalDate.now(TASHKENT_ZONE);
        return "Sen shaxsiy moliya (Finance Tracker) yordamchisisisan. Bugungi sana (Toshkent vaqti): " + today + ".\n"
                + "Foydalanuvchining o'zbek, rus yoki ingliz tilidagi matn yoki ovozli xabaridan barcha moliyaviy operatsiyalarni (xarajat yoki daromad) ajratib, FAQAT JSON massiv qaytargin.\n"
                + "Har bir element formati:\n"
                + "{\"type\": \"Expense\" yoki \"Income\", \"amount\": raqam (so'mda, masalan 45000), \"category\": \"kategoriya nomi\", \"description\": \"qisqa aniq izoh o'zbek tilida\", \"date\": \"YYYY-MM-DD\"}\n"
                + "Xarajat kategoriyalari: Oziq-ovqat, Transport, Kommunal, Aloqa va Internet, Kiyim-kechak, Sog'liq, Ta'lim, O'yin-kulgi, Sovg'a va Xayriya, Qarz to'lovi, Boshqa.\n"
                + "Daromad kategoriyalari: Oylik / Maosh, Biznes / Frilans, Qarz qaytishi, Daromad.\n"
                + "Qoidalar:\n"
                + "- '45 ming' = 45000, '1.5 mln' = 1500000.\n"
                + "- Agar sana aytilmasa bugungi sanani (" + today + ") qo'y, 'kecha' deyilsa " + today.minusDays(1) + ".\n"
                + "- Agar xabarda hech qanday pul/tranzaksiya topilmasa [] qaytar.";
    }

    private List<ParsedTransaction> callGeminiWithFallback(Map<String, Object> body) throws Exception {
        String jsonBody = objectMapper.writeValueAsString(body);
        List<String> models = new ArrayList<>();
        models.add(geminiModel);
        for (String fallback : List.of("gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-2.5-flash-lite", "gemini-2.5-flash")) {
            if (!models.contains(fallback)) {
                models.add(fallback);
            }
        }

        for (String model : models) {
            String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + geminiApiKey;
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(25))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 200) {
                return extractTransactionsFromGeminiResponse(resp.body());
            }
            log.warn("Gemini model {} returned HTTP {}: {}", model, resp.statusCode(),
                    resp.body().length() > 250 ? resp.body().substring(0, 250) : resp.body());
            if (resp.statusCode() == 400 || resp.statusCode() == 401 || resp.statusCode() == 403) {
                // Invalid key or bad payload — don't retry other models
                break;
            }
        }
        return List.of();
    }

    private List<ParsedTransaction> extractTransactionsFromGeminiResponse(String responseBody) {
        List<ParsedTransaction> results = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
            if (textNode.isMissingNode() || textNode.asText().isBlank()) {
                return results;
            }
            String rawJson = textNode.asText().trim();
            if (rawJson.startsWith("```")) {
                rawJson = rawJson.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "").trim();
            }

            JsonNode parsed = objectMapper.readTree(rawJson);
            LocalDate today = LocalDate.now(TASHKENT_ZONE);

            Iterable<JsonNode> nodes = parsed.isArray() ? parsed : List.of(parsed);
            for (JsonNode item : nodes) {
                double amount = item.path("amount").asDouble(0.0);
                if (amount <= 0) continue;

                String type = "Income".equalsIgnoreCase(item.path("type").asText("Expense")) ? "Income" : "Expense";
                String category = item.path("category").asText("Income".equals(type) ? "Daromad" : "Boshqa").trim();
                if (category.isEmpty()) category = "Income".equals(type) ? "Daromad" : "Boshqa";
                String description = item.path("description").asText(category).trim();
                if (description.isEmpty()) description = category;

                LocalDate date = today;
                String dateStr = item.path("date").asText("");
                if (!dateStr.isBlank()) {
                    try {
                        date = LocalDate.parse(dateStr);
                    } catch (Exception ignored) {}
                }
                results.add(new ParsedTransaction(type, amount, category, description, date, "gemini"));
            }
        } catch (Exception e) {
            log.warn("Failed to parse Gemini JSON output: {}", e.getMessage());
        }
        return results;
    }
}
