package com.jorabek.finance_tracker.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.jorabek.finance_tracker.service.TelegramBotService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/telegram")
public class TelegramWebhookController {

    private final TelegramBotService telegramBotService;
    private final String webhookSecret;

    public TelegramWebhookController(
            TelegramBotService telegramBotService,
            @Value("${telegram.webhook.secret:}") String webhookSecret) {
        this.telegramBotService = telegramBotService;
        this.webhookSecret = webhookSecret != null ? webhookSecret.trim() : "";
    }

    @PostMapping("/webhook")
    public ResponseEntity<String> onWebhook(
            @RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false) String secretHeader,
            @RequestBody JsonNode update) {
        if (!webhookSecret.isEmpty() && !webhookSecret.equals(secretHeader)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        telegramBotService.handleUpdate(update);
        return ResponseEntity.ok("OK");
    }
}
