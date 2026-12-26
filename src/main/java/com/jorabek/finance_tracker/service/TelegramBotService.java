package com.jorabek.finance_tracker.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jorabek.finance_tracker.entity.TelegramSession;
import com.jorabek.finance_tracker.entity.Transaction;
import com.jorabek.finance_tracker.entity.User;
import com.jorabek.finance_tracker.repository.DebtRepository;
import com.jorabek.finance_tracker.repository.TelegramSessionRepository;
import com.jorabek.finance_tracker.repository.TransactionRepository;
import com.jorabek.finance_tracker.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class TelegramBotService {

    private static final Logger log = LoggerFactory.getLogger(TelegramBotService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final TelegramSessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final TransactionRepository transactionRepository;
    private final DebtRepository debtRepository;
    private final PasswordEncoder passwordEncoder;
    private final MessageParserService messageParserService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String botToken;

    public TelegramBotService(
            TelegramSessionRepository sessionRepository,
            UserRepository userRepository,
            TransactionRepository transactionRepository,
            DebtRepository debtRepository,
            PasswordEncoder passwordEncoder,
            MessageParserService messageParserService,
            ObjectMapper objectMapper,
            @Value("${telegram.bot.token:}") String botToken) {
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.transactionRepository = transactionRepository;
        this.debtRepository = debtRepository;
        this.passwordEncoder = passwordEncoder;
        this.messageParserService = messageParserService;
        this.objectMapper = objectMapper;
        this.botToken = botToken != null ? botToken.trim() : "";
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public void handleUpdate(JsonNode update) {
        if (botToken.isEmpty() || update == null) {
            return;
        }
        try {
            if (update.has("callback_query")) {
                handleCallbackQuery(update.get("callback_query"));
                return;
            }
            if (update.has("message")) {
                handleMessage(update.get("message"));
            }
        } catch (Exception e) {
            log.error("Error processing Telegram update", e);
        }
    }

    private void handleMessage(JsonNode message) {
        Long chatId = message.path("chat").path("id").asLong(0);
        if (chatId == 0) return;

        Integer messageId = message.has("message_id") ? message.get("message_id").asInt() : null;
        String text = message.has("text") ? message.get("text").asText("").trim() : "";

        // Handle commands first
        if (text.startsWith("/")) {
            String cmd = text.split("\\s+")[0].toLowerCase(Locale.ROOT);
            int atIdx = cmd.indexOf('@');
            if (atIdx > 0) cmd = cmd.substring(0, atIdx);

            switch (cmd) {
                case "/start" -> handleStart(chatId);
                case "/login" -> startLoginFlow(chatId);
                case "/logout" -> handleLogout(chatId);
                case "/balans", "/balance" -> handleBalance(chatId);
                case "/oxirgi", "/recent" -> handleRecent(chatId);
                case "/yordam", "/help" -> handleHelp(chatId);
                default -> sendMessage(chatId, "Noma'lum buyruq. Yordam uchun /yordam bosing.");
            }
            return;
        }

        Optional<TelegramSession> optSession = sessionRepository.findById(chatId);
        if (optSession.isEmpty()) {
            startLoginFlow(chatId);
            return;
        }

        TelegramSession session = optSession.get();
        String state = session.getState();

        if (TelegramSession.STATE_AWAITING_USERNAME.equals(state)) {
            if (text.isEmpty()) {
                sendMessage(chatId, "Iltimos, username (login) ni matn ko'rinishida kiriting:");
                return;
            }
            session.setPendingUsername(text);
            session.setState(TelegramSession.STATE_AWAITING_PASSWORD);
            sessionRepository.save(session);
            sendMessage(chatId, "🔑 Endi *" + escapeMd(text) + "* akkaunti uchun parolni kiriting:");
            return;
        }

        if (TelegramSession.STATE_AWAITING_PASSWORD.equals(state)) {
            // Delete password message from chat immediately for security
            if (messageId != null) {
                deleteMessage(chatId, messageId);
            }
            if (text.isEmpty()) {
                sendMessage(chatId, "Iltimos, parolni matn ko'rinishida kiriting:");
                return;
            }
            String username = session.getPendingUsername();
            Optional<User> optUser = username != null ? userRepository.findByUsername(username) : Optional.empty();
            if (optUser.isPresent() && passwordEncoder.matches(text, optUser.get().getPassword())) {
                User user = optUser.get();
                session.setUser(user);
                session.setPendingUsername(null);
                session.setState(TelegramSession.STATE_AUTHENTICATED);
                sessionRepository.save(session);

                String voiceLine = messageParserService.isGeminiEnabled()
                        ? "\n🎙 Ovozli xabar ham yuborishingiz mumkin — AI o'zi tahlil qilib yozadi!"
                        : "";
                sendMessage(chatId,
                        "✅ Muvaffaqiyatli kirdingiz, *" + escapeMd(user.getUsername()) + "*!\n\n"
                                + "Endi xarajat yoki tushumlarni oddiy xabar qilib yuboring — avtomatik kategoriya bilan saqlanadi:\n"
                                + "• `Tushlik 45000`\n"
                                + "• `Taksi 15 ming`\n"
                                + "• `Oylik tushdi 5 mln`\n"
                                + "• `Bozorlik 120 000`"
                                + voiceLine + "\n\n"
                                + "📊 /balans — joriy balans\n"
                                + "🧾 /oxirgi — oxirgi 5 ta yozuv\n"
                                + "🌐 Web: https://finance.yeta.uz\n"
                                + "🚪 /logout — chiqish");
            } else {
                session.setPendingUsername(null);
                session.setState(TelegramSession.STATE_AWAITING_USERNAME);
                sessionRepository.save(session);
                sendMessage(chatId,
                        "❌ Username yoki parol noto'g'ri.\n\n"
                                + "Qayta urinish uchun *username* ni kiriting\n"
                                + "(Akkauntingiz yo'q bo'lsa: https://finance.yeta.uz/register):");
            }
            return;
        }

        // Authenticated state
        User user = session.getUser();
        if (!TelegramSession.STATE_AUTHENTICATED.equals(state) || user == null) {
            startLoginFlow(chatId);
            return;
        }

        // Voice or audio message
        if (message.has("voice") || message.has("audio")) {
            handleVoiceOrAudio(chatId, user, message);
            return;
        }

        // Regular text transaction
        if (!text.isEmpty()) {
            handleTransactionText(chatId, user, text);
            return;
        }

        sendMessage(chatId, "Iltimos, xarajat/tushumni matn (yoki ovozli xabar) ko'rinishida yuboring. Masalan: `Tushlik 45000`");
    }

    private void handleStart(Long chatId) {
        Optional<TelegramSession> opt = sessionRepository.findById(chatId);
        if (opt.isPresent()
                && TelegramSession.STATE_AUTHENTICATED.equals(opt.get().getState())
                && opt.get().getUser() != null) {
            User user = opt.get().getUser();
            sendMessage(chatId,
                    "👋 Salom, *" + escapeMd(user.getUsername()) + "*! Siz tizimga kirgansiz.\n\n"
                            + "Xarajat yoki tushum yuboring (masalan: `Kofe 25 ming` yoki `Oylik 5 mln`).\n\n"
                            + "📊 /balans — balansni ko'rish\n"
                            + "🧾 /oxirgi — oxirgi yozuvlar\n"
                            + "❓ /yordam — misollar\n"
                            + "🚪 /logout — boshqa akkauntga o'tish\n"
                            + "🌐 https://finance.yeta.uz");
        } else {
            startLoginFlow(chatId);
        }
    }

    private void startLoginFlow(Long chatId) {
        TelegramSession session = sessionRepository.findById(chatId)
                .orElse(new TelegramSession(chatId, TelegramSession.STATE_AWAITING_USERNAME));
        session.setUser(null);
        session.setPendingUsername(null);
        session.setState(TelegramSession.STATE_AWAITING_USERNAME);
        sessionRepository.save(session);

        sendMessage(chatId,
                "👋 *Finance.yeta.uz* botiga xush kelibsiz!\n\n"
                        + "Avval akkauntingizga kiring.\n"
                        + "👤 *Username* (login) ni kiriting:\n\n"
                        + "_Akkauntingiz bo'lmasa avval saytda ro'yxatdan o'ting: https://finance.yeta.uz/register_");
    }

    private void handleLogout(Long chatId) {
        sessionRepository.deleteById(chatId);
        sendMessage(chatId, "🚪 Akkauntdan chiqdingiz. Qayta kirish uchun /start bosing.");
    }

    private void handleBalance(Long chatId) {
        User user = getAuthenticatedUser(chatId);
        if (user == null) {
            startLoginFlow(chatId);
            return;
        }
        Double income = transactionRepository.calculateTotalIncomeByUser(user);
        Double expense = transactionRepository.calculateTotalExpenseByUser(user);
        Double unpaidDebts = debtRepository.calculateTotalUnpaidDebtsByUser(user);
        double inc = income != null ? income : 0.0;
        double exp = expense != null ? expense : 0.0;
        double bal = inc - exp;
        double debts = unpaidDebts != null ? unpaidDebts : 0.0;

        sendMessage(chatId,
                "📊 *Moliyaviy holat (" + escapeMd(user.getUsername()) + ")*\n\n"
                        + "💰 *Balans:* " + formatMoney(bal) + " so'm\n"
                        + "📥 *Jami tushum:* +" + formatMoney(inc) + " so'm\n"
                        + "📤 *Jami xarajat:* -" + formatMoney(exp) + " so'm\n"
                        + "📌 *To'lanmagan qarzlar:* " + formatMoney(debts) + " so'm\n\n"
                        + "🌐 Batafsil: https://finance.yeta.uz");
    }

    private void handleRecent(Long chatId) {
        User user = getAuthenticatedUser(chatId);
        if (user == null) {
            startLoginFlow(chatId);
            return;
        }
        List<Transaction> recent = transactionRepository.findTop5ByUserOrderByIdDesc(user);
        if (recent.isEmpty()) {
            sendMessage(chatId, "Hozircha tranzaksiyalar yo'q. Birinchi xarajatingizni yuboring: `Tushlik 45000`");
            return;
        }
        StringBuilder sb = new StringBuilder("🧾 *Oxirgi 5 ta yozuv:*\n\n");
        for (Transaction t : recent) {
            String icon = "Income".equals(t.getType()) ? "📥 +" : "📤 -";
            sb.append(icon)
                    .append(formatMoney(t.getAmount()))
                    .append(" so'm — ")
                    .append(escapeMd(t.getDescription()))
                    .append(" _(").append(escapeMd(t.getCategory())).append(", ")
                    .append(t.getDate().format(DATE_FMT)).append(")_\n");
        }
        sb.append("\n🌐 https://finance.yeta.uz");
        sendMessage(chatId, sb.toString());
    }

    private void handleHelp(Long chatId) {
        String voiceNote = messageParserService.isGeminiEnabled()
                ? "🎙 *Ovozli xabar:* \"Bugun tushlikka 45 ming va taksiga 20 ming ketdi\" deb aytsangiz ham bo'ladi!\n\n"
                : "🎙 *Ovozli xabar:* Gemini API ulansa ovozli xabarlarni ham avtomatik tahlil qiladi.\n\n";
        sendMessage(chatId,
                "❓ *Qanday foydalaniladi?*\n\n"
                        + "Oddiy xabar yozing:\n"
                        + "• `Tushlik 45000` → Xarajat (Oziq-ovqat)\n"
                        + "• `Taksi 15 ming` → Xarajat (Transport)\n"
                        + "• `Internet 120 000` → Xarajat (Aloqa va Internet)\n"
                        + "• `Kecha dori 85 ming` → Kecha sanasi bilan (Sog'liq)\n"
                        + "• `Oylik tushdi 5 mln` → Tushum (Oylik / Maosh)\n"
                        + "• `+500 ming zakaz` → Tushum (Biznes / Frilans)\n"
                        + "• Bir nechta qatorda ham yozsa bo'ladi!\n\n"
                        + voiceNote
                        + "Buyruqlar: /balans, /oxirgi, /logout");
    }

    private void handleTransactionText(Long chatId, User user, String text) {
        List<MessageParserService.ParsedTransaction> parsed = messageParserService.parseTextSmart(text);
        if (parsed.isEmpty()) {
            sendMessage(chatId,
                    "🤔 Summani aniqlay olmadim.\n"
                            + "Iltimos, summa va izoh bilan yozing. Masalan:\n"
                            + "• `Tushlik 45000`\n"
                            + "• `Taksi 15 ming`\n"
                            + "• `Oylik tushdi 5 mln`");
            return;
        }
        saveAndConfirmTransactions(chatId, user, parsed);
    }

    private void handleVoiceOrAudio(Long chatId, User user, JsonNode message) {
        if (!messageParserService.isGeminiEnabled()) {
            sendMessage(chatId,
                    "🎙 Ovozli xabarlarni tahlil qilish uchun Gemini API ulanishi kerak.\n"
                            + "Hozircha xarajatlarni matn ko'rinishida yuboring (masalan: `Tushlik 45 ming`).");
            return;
        }
        JsonNode media = message.has("voice") ? message.get("voice") : message.get("audio");
        String fileId = media.path("file_id").asText("");
        String mimeType = media.path("mime_type").asText("audio/ogg");
        int duration = media.path("duration").asInt(0);

        if (duration > 120) {
            sendMessage(chatId, "⚠️ Ovozli xabar juda uzun (maksimal 2 daqiqa). Qisqaroq xabar yuboring.");
            return;
        }
        if (fileId.isEmpty()) {
            sendMessage(chatId, "❌ Ovozli faylni o'qib bo'lmadi.");
            return;
        }

        sendChatAction(chatId, "typing");
        byte[] audioBytes = downloadTelegramFile(fileId);
        if (audioBytes == null || audioBytes.length == 0) {
            sendMessage(chatId, "❌ Ovozli faylni yuklab olishda xatolik yuz berdi.");
            return;
        }

        List<MessageParserService.ParsedTransaction> parsed = messageParserService.parseWithGeminiAudio(audioBytes, mimeType);
        if (parsed.isEmpty()) {
            sendMessage(chatId, "🤔 Ovozli xabardan xarajat yoki tushum ajratib bo'lmadi. Iltimos, aniqroq aytib qayta yuboring.");
            return;
        }
        saveAndConfirmTransactions(chatId, user, parsed);
    }

    private void saveAndConfirmTransactions(Long chatId, User user, List<MessageParserService.ParsedTransaction> items) {
        for (MessageParserService.ParsedTransaction item : items) {
            Transaction tx = new Transaction();
            tx.setUser(user);
            tx.setType(item.type());
            tx.setAmount(item.amount());
            tx.setCategory(item.category());
            tx.setDescription(item.description());
            tx.setDate(item.date());
            Transaction saved = transactionRepository.save(tx);

            boolean isIncome = "Income".equals(saved.getType());
            String typeLabel = isIncome ? "📥 Tushum" : "📤 Xarajat";
            String sign = isIncome ? "+" : "-";
            String aiTag = "gemini".equals(item.source()) ? " ✨" : "";

            String msg = "✅ *Saqlandi!*" + aiTag + "\n"
                    + typeLabel + ": *" + sign + formatMoney(saved.getAmount()) + " so'm*\n"
                    + "🏷 Kategoriya: *" + escapeMd(saved.getCategory()) + "*\n"
                    + "📝 Izoh: " + escapeMd(saved.getDescription()) + "\n"
                    + "📅 Sana: " + saved.getDate().format(DATE_FMT);

            List<List<Map<String, String>>> keyboard = List.of(List.of(
                    Map.of("text", "🗑 Bekor qilish", "callback_data", "del_tx:" + saved.getId())
            ));
            sendMessageWithKeyboard(chatId, msg, keyboard);
        }
    }

    private void handleCallbackQuery(JsonNode query) {
        String queryId = query.path("id").asText("");
        String data = query.path("data").asText("");
        Long chatId = query.path("message").path("chat").path("id").asLong(0);
        Integer messageId = query.path("message").has("message_id") ? query.path("message").get("message_id").asInt() : null;

        if (chatId == 0 || !data.startsWith("del_tx:")) {
            answerCallbackQuery(queryId, "");
            return;
        }

        User user = getAuthenticatedUser(chatId);
        if (user == null) {
            answerCallbackQuery(queryId, "Avval tizimga kiring (/start)");
            return;
        }

        try {
            Long txId = Long.parseLong(data.substring("del_tx:".length()));
            Optional<Transaction> opt = transactionRepository.findById(txId)
                    .filter(t -> t.getUser() != null && t.getUser().getId().equals(user.getId()));
            if (opt.isPresent()) {
                transactionRepository.delete(opt.get());
                answerCallbackQuery(queryId, "O'chirildi!");
                if (messageId != null) {
                    editMessageText(chatId, messageId, "🗑 Tranzaksiya bekor qilindi va o'chirildi.");
                }
            } else {
                answerCallbackQuery(queryId, "Tranzaksiya topilmadi");
            }
        } catch (Exception e) {
            answerCallbackQuery(queryId, "Xatolik yuz berdi");
        }
    }

    private User getAuthenticatedUser(Long chatId) {
        return sessionRepository.findById(chatId)
                .filter(s -> TelegramSession.STATE_AUTHENTICATED.equals(s.getState()) && s.getUser() != null)
                .map(TelegramSession::getUser)
                .orElse(null);
    }

    // ================== TELEGRAM HTTP API HELPERS ==================

    private byte[] downloadTelegramFile(String fileId) {
        try {
            String getFileUrl = "https://api.telegram.org/bot" + botToken + "/getFile?file_id=" + fileId;
            HttpRequest req = HttpRequest.newBuilder().uri(URI.create(getFileUrl)).GET().timeout(Duration.ofSeconds(15)).build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) return null;

            JsonNode root = objectMapper.readTree(resp.body());
            String filePath = root.path("result").path("file_path").asText("");
            if (filePath.isEmpty()) return null;

            String downloadUrl = "https://api.telegram.org/file/bot" + botToken + "/" + filePath;
            HttpRequest dlReq = HttpRequest.newBuilder().uri(URI.create(downloadUrl)).GET().timeout(Duration.ofSeconds(25)).build();
            HttpResponse<byte[]> dlResp = httpClient.send(dlReq, HttpResponse.BodyHandlers.ofByteArray());
            return dlResp.statusCode() == 200 ? dlResp.body() : null;
        } catch (Exception e) {
            log.warn("Failed to download Telegram file: {}", e.getMessage());
            return null;
        }
    }

    private void sendMessage(Long chatId, String text) {
        callTelegramApi("sendMessage", Map.of(
                "chat_id", chatId,
                "text", text,
                "parse_mode", "Markdown",
                "disable_web_page_preview", true
        ));
    }

    private void sendMessageWithKeyboard(Long chatId, String text, List<List<Map<String, String>>> inlineKeyboard) {
        callTelegramApi("sendMessage", Map.of(
                "chat_id", chatId,
                "text", text,
                "parse_mode", "Markdown",
                "reply_markup", Map.of("inline_keyboard", inlineKeyboard)
        ));
    }

    private void editMessageText(Long chatId, Integer messageId, String text) {
        callTelegramApi("editMessageText", Map.of(
                "chat_id", chatId,
                "message_id", messageId,
                "text", text
        ));
    }

    private void deleteMessage(Long chatId, Integer messageId) {
        callTelegramApi("deleteMessage", Map.of(
                "chat_id", chatId,
                "message_id", messageId
        ));
    }

    private void sendChatAction(Long chatId, String action) {
        callTelegramApi("sendChatAction", Map.of(
                "chat_id", chatId,
                "action", action
        ));
    }

    private void answerCallbackQuery(String callbackQueryId, String text) {
        if (callbackQueryId == null || callbackQueryId.isEmpty()) return;
        callTelegramApi("answerCallbackQuery", Map.of(
                "callback_query_id", callbackQueryId,
                "text", text
        ));
    }

    private void callTelegramApi(String method, Map<String, Object> payload) {
        try {
            String url = "https://api.telegram.org/bot" + botToken + "/" + method;
            String body = objectMapper.writeValueAsString(payload);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                log.warn("Telegram API {} returned HTTP {}: {}", method, resp.statusCode(), resp.body());
            }
        } catch (Exception e) {
            log.warn("Telegram API {} error: {}", method, e.getMessage());
        }
    }

    private String formatMoney(Double amount) {
        if (amount == null) return "0";
        if (amount == Math.floor(amount)) {
            return String.format(Locale.US, "%,.0f", amount).replace(",", " ");
        }
        return String.format(Locale.US, "%,.2f", amount).replace(",", " ");
    }

    private String escapeMd(String s) {
        if (s == null) return "";
        return s.replace("_", "\\_").replace("*", "\\*").replace("`", "\\`").replace("[", "\\[");
    }
}
