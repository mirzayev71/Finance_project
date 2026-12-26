package com.jorabek.finance_tracker.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jorabek.finance_tracker.entity.CategoryLimit;
import com.jorabek.finance_tracker.entity.TelegramLinkToken;
import com.jorabek.finance_tracker.entity.TelegramSession;
import com.jorabek.finance_tracker.entity.Transaction;
import com.jorabek.finance_tracker.entity.User;
import com.jorabek.finance_tracker.repository.CategoryLimitRepository;
import com.jorabek.finance_tracker.repository.DebtRepository;
import com.jorabek.finance_tracker.repository.TelegramLinkTokenRepository;
import com.jorabek.finance_tracker.repository.TelegramSessionRepository;
import com.jorabek.finance_tracker.repository.TransactionRepository;
import com.jorabek.finance_tracker.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class TelegramBotService {

    private static final Logger log = LoggerFactory.getLogger(TelegramBotService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final TelegramSessionRepository sessionRepository;
    private final TelegramLinkTokenRepository linkTokenRepository;
    private final UserRepository userRepository;
    private final TransactionRepository transactionRepository;
    private final DebtRepository debtRepository;
    private final CategoryLimitRepository categoryLimitRepository;
    private final PasswordEncoder passwordEncoder;
    private final MessageParserService messageParserService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String botToken;
    private final String botUsername;

    public TelegramBotService(
            TelegramSessionRepository sessionRepository,
            TelegramLinkTokenRepository linkTokenRepository,
            UserRepository userRepository,
            TransactionRepository transactionRepository,
            DebtRepository debtRepository,
            CategoryLimitRepository categoryLimitRepository,
            PasswordEncoder passwordEncoder,
            MessageParserService messageParserService,
            ObjectMapper objectMapper,
            @Value("${telegram.bot.token:}") String botToken,
            @Value("${telegram.bot.username:financeyeta_bot}") String botUsername) {
        this.sessionRepository = sessionRepository;
        this.linkTokenRepository = linkTokenRepository;
        this.userRepository = userRepository;
        this.transactionRepository = transactionRepository;
        this.debtRepository = debtRepository;
        this.categoryLimitRepository = categoryLimitRepository;
        this.passwordEncoder = passwordEncoder;
        this.messageParserService = messageParserService;
        this.objectMapper = objectMapper;
        this.botToken = botToken != null ? botToken.trim() : "";
        this.botUsername = (botUsername != null && !botUsername.isBlank()) ? botUsername.trim() : "financeyeta_bot";
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public String getBotUsername() {
        return botUsername;
    }

    public boolean isUserLinked(User user) {
        if (user == null) return false;
        return !sessionRepository.findAllByUserAndState(user, TelegramSession.STATE_AUTHENTICATED).isEmpty();
    }

    @Transactional
    public String createDeepLinkUrl(User user) {
        linkTokenRepository.deleteByExpiresAtBefore(LocalDateTime.now());
        linkTokenRepository.deleteByUser(user);
        byte[] bytes = new byte[18];
        SECURE_RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        linkTokenRepository.save(new TelegramLinkToken(token, user, LocalDateTime.now().plusMinutes(15)));
        return "https://t.me/" + botUsername + "?start=link_" + token;
    }

    @Transactional
    public void unlinkUser(User user) {
        List<TelegramSession> sessions = sessionRepository.findAllByUserAndState(user, TelegramSession.STATE_AUTHENTICATED);
        for (TelegramSession s : sessions) {
            sendMessage(s.getChatId(), "🔌 Telegram bot web panel orqali uzildi. Qayta ulash uchun /start bosing.");
            sessionRepository.delete(s);
        }
    }

    public void notifyBudgetAlert(User user, String category, double spent, double limit, int pct) {
        if (botToken.isEmpty() || user == null) return;
        List<TelegramSession> sessions = sessionRepository.findAllByUserAndState(user, TelegramSession.STATE_AUTHENTICATED);
        if (sessions.isEmpty()) return;

        String header = pct >= 100
                ? "🚨 *Budjet limiti oshib ketdi!*"
                : "⚠️ *Budjet limiti ogohlantirishi!*";
        String msg = header + "\n\n"
                + "🏷 Kategoriya: *" + escapeMd(category) + "*\n"
                + "📊 Ishlatildi: *" + pct + "%*\n"
                + "💸 Sarflangan: *" + formatMoney(spent) + " so'm*\n"
                + "🎯 Oylik limit: *" + formatMoney(limit) + " so'm*\n\n"
                + "🌐 https://finance.yeta.uz";
        for (TelegramSession s : sessions) {
            sendMessage(s.getChatId(), msg);
        }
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
            String[] parts = text.split("\\s+", 2);
            String cmd = parts[0].toLowerCase(Locale.ROOT);
            String arg = parts.length > 1 ? parts[1].trim() : "";
            int atIdx = cmd.indexOf('@');
            if (atIdx > 0) cmd = cmd.substring(0, atIdx);

            switch (cmd) {
                case "/start" -> handleStart(chatId, arg);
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
                completeAuth(chatId, session, optUser.get());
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

        if (message.has("voice") || message.has("audio")) {
            handleVoiceOrAudio(chatId, user, message);
            return;
        }

        if (message.has("photo")) {
            handleReceiptPhoto(chatId, user, message);
            return;
        }

        if (!text.isEmpty()) {
            handleTransactionText(chatId, user, text);
            return;
        }

        sendMessage(chatId, "Iltimos, xarajat/tushumni matn, ovozli xabar yoki chek rasmi ko'rinishida yuboring. Masalan: `Tushlik 45000`");
    }

    private void handleReceiptPhoto(Long chatId, User user, JsonNode message) {
        if (!messageParserService.isGeminiEnabled()) {
            sendMessage(chatId,
                    "🧾 Chek rasmini avtomatik o'qish (OCR) uchun Gemini API ulanishi kerak.\n"
                            + "Hozircha xarajatlarni matn ko'rinishida yuboring (masalan: `Korzinka 145 ming`).");
            return;
        }
        JsonNode photos = message.get("photo");
        if (!photos.isArray() || photos.isEmpty()) {
            sendMessage(chatId, "❌ Rasmni o'qib bo'lmadi.");
            return;
        }
        // Highest resolution photo is last in Telegram's photo array
        String fileId = photos.get(photos.size() - 1).path("file_id").asText("");
        String caption = message.has("caption") ? message.get("caption").asText("") : "";
        if (fileId.isEmpty()) {
            sendMessage(chatId, "❌ Rasm fayli topilmadi.");
            return;
        }
        sendChatAction(chatId, "typing");
        byte[] imageBytes = downloadTelegramFile(fileId);
        if (imageBytes == null || imageBytes.length == 0) {
            sendMessage(chatId, "❌ Rasmni yuklab olishda xatolik yuz berdi.");
            return;
        }
        List<MessageParserService.ParsedTransaction> parsed = messageParserService.parseWithGeminiImage(imageBytes, "image/jpeg", caption);
        if (parsed.isEmpty()) {
            sendMessage(chatId, "🤔 Rasmdan to'lov summasini aniqlab bo'lmadi. Iltimos, aniqroq chek rasmini yuboring yoki matn yozing.");
            return;
        }
        saveAndConfirmTransactions(chatId, user, parsed);
    }

    public void sendRecurringReminder(User user, String title, double amount, String whenLabel) {
        if (botToken.isEmpty() || user == null) return;
        List<TelegramSession> sessions = sessionRepository.findAllByUserAndState(user, TelegramSession.STATE_AUTHENTICATED);
        if (sessions.isEmpty()) return;

        String msg = "🔔 *Takroriy to'lov eslatmasi (" + whenLabel + ")*\n\n"
                + "📌 *" + escapeMd(title) + "*\n"
                + "💰 Summa: *" + formatMoney(amount) + " so'm*\n\n"
                + "To'laganingizdan so'ng saytda 1 bosishda tasdiqlang: https://finance.yeta.uz/#recurring-section";
        for (TelegramSession s : sessions) {
            sendMessage(s.getChatId(), msg);
        }
    }

    public void sendWeeklyDigestToAllUsers() {
        if (botToken.isEmpty()) return;
        LocalDate today = LocalDate.now(MessageParserService.TASHKENT_ZONE);
        LocalDate weekStart = today.minusDays(6);
        List<TelegramSession> allSessions = sessionRepository.findAll();
        for (TelegramSession s : allSessions) {
            if (!TelegramSession.STATE_AUTHENTICATED.equals(s.getState()) || s.getUser() == null) continue;
            User user = s.getUser();
            List<Transaction> weekTxs = transactionRepository.findAllByUserOrderByDateDesc(user).stream()
                    .filter(t -> t.getDate() != null && !t.getDate().isBefore(weekStart) && !t.getDate().isAfter(today))
                    .toList();
            double inc = weekTxs.stream().filter(t -> "Income".equalsIgnoreCase(t.getType()) && t.getAmount() != null)
                    .mapToDouble(Transaction::getAmount).sum();
            double exp = weekTxs.stream().filter(t -> "Expense".equalsIgnoreCase(t.getType()) && t.getAmount() != null)
                    .mapToDouble(Transaction::getAmount).sum();

            Map<String, Double> byCat = new HashMap<>();
            for (Transaction t : weekTxs) {
                if ("Expense".equalsIgnoreCase(t.getType()) && t.getAmount() != null) {
                    byCat.merge(t.getCategory() != null ? t.getCategory() : "Boshqa", t.getAmount(), Double::sum);
                }
            }
            String topCat = byCat.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(e -> e.getKey() + " (" + formatMoney(e.getValue()) + " so'm)")
                    .orElse("Yo'q");

            String msg = "📈 *Haftalik moliyaviy xulosa*\n"
                    + "_(" + weekStart.format(DATE_FMT) + " — " + today.format(DATE_FMT) + ")_\n\n"
                    + "📥 Daromad: *+" + formatMoney(inc) + " so'm*\n"
                    + "📤 Xarajat: *-" + formatMoney(exp) + " so'm*\n"
                    + "💰 Sof natija: *" + (inc - exp >= 0 ? "+" : "") + formatMoney(inc - exp) + " so'm*\n"
                    + "🏷 Eng katta xarajat: *" + escapeMd(topCat) + "*\n\n"
                    + "🌐 Batafsil tahlil: https://finance.yeta.uz";
            sendMessage(s.getChatId(), msg);
        }
    }

    private void completeAuth(Long chatId, TelegramSession session, User user) {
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
    }

    private void handleStart(Long chatId, String arg) {
        // 1-click Deep Link authentication: /start link_<token>
        if (arg != null && arg.startsWith("link_")) {
            String token = arg.substring("link_".length()).trim();
            Optional<TelegramLinkToken> optToken = linkTokenRepository.findById(token);
            if (optToken.isPresent() && optToken.get().getExpiresAt().isAfter(LocalDateTime.now())) {
                User user = optToken.get().getUser();
                linkTokenRepository.delete(optToken.get());
                TelegramSession session = sessionRepository.findById(chatId)
                        .orElse(new TelegramSession(chatId, TelegramSession.STATE_AUTHENTICATED));
                completeAuth(chatId, session, user);
                return;
            } else {
                sendMessage(chatId, "⏰ Ulash havolasi eskirgan. Saytdan qayta \"Telegram botni ulash\" tugmasini bosing yoki /login orqali kiring.");
                return;
            }
        }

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
                        + "💰 *Umumiy balans:* " + formatMoney(bal) + " so'm\n"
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
        YearMonth currentMonth = YearMonth.now(MessageParserService.TASHKENT_ZONE);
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

            // Check monthly budget threshold
            if (!isIncome && saved.getDate() != null && YearMonth.from(saved.getDate()).equals(currentMonth)) {
                checkBudgetAlertForExpense(user, saved.getCategory(), saved.getAmount(), currentMonth);
            }
        }
    }

    private void checkBudgetAlertForExpense(User user, String category, double addedAmount, YearMonth ym) {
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
                .filter(t -> "Expense".equals(t.getType())
                        && t.getDate() != null && !t.getDate().isBefore(start) && !t.getDate().isAfter(end)
                        && t.getCategory() != null && t.getCategory().trim().equalsIgnoreCase(category.trim()))
                .mapToDouble(Transaction::getAmount)
                .sum();
        double before = spent - addedAmount;
        if ((before < limit && spent >= limit) || (before < limit * 0.8 && spent >= limit * 0.8)) {
            int pct = (int) Math.round((spent / limit) * 100.0);
            notifyBudgetAlert(user, optLimit.get().getCategory(), spent, limit, pct);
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
        return String.format(Locale.US, "%,.0f", amount).replace(",", " ");
    }

    private String escapeMd(String s) {
        if (s == null) return "";
        return s.replace("_", "\\_").replace("*", "\\*").replace("`", "\\`").replace("[", "\\[");
    }
}
