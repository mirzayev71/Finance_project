package com.jorabek.finance_tracker.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

@Service
public class CurrencyService {

    private static final Logger log = LoggerFactory.getLogger(CurrencyService.class);
    private static final String CBU_USD_URL = "https://cbu.uz/uz/arkhiv-kursov-valyut/json/USD/";
    private static final Duration CACHE_TTL = Duration.ofHours(6);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    private volatile double cachedUsdRate = 12186.46;
    private volatile String cachedDate = "MB";
    private volatile Instant lastFetched = Instant.EPOCH;

    public CurrencyService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public double getUsdRate() {
        refreshIfNeeded();
        return cachedUsdRate;
    }

    public String getRateDate() {
        refreshIfNeeded();
        return cachedDate;
    }

    public String getFormattedUsdRate() {
        return String.format(Locale.US, "%,.0f", getUsdRate()).replace(",", " ");
    }

    private synchronized void refreshIfNeeded() {
        if (Duration.between(lastFetched, Instant.now()).compareTo(CACHE_TTL) < 0) {
            return;
        }
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(CBU_USD_URL))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 200) {
                JsonNode arr = objectMapper.readTree(resp.body());
                if (arr.isArray() && !arr.isEmpty()) {
                    double rate = arr.get(0).path("Rate").asDouble(0.0);
                    String date = arr.get(0).path("Date").asText("MB");
                    if (rate > 1000) {
                        cachedUsdRate = rate;
                        cachedDate = date;
                        lastFetched = Instant.now();
                        log.info("Updated CBU USD rate: {} UZS ({})", rate, date);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Could not refresh CBU USD rate, using cached {}: {}", cachedUsdRate, e.getMessage());
            lastFetched = Instant.now().minus(CACHE_TTL).plus(Duration.ofMinutes(15));
        }
    }
}
