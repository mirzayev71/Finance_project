package com.jorabek.finance_tracker.dto;

import com.jorabek.finance_tracker.entity.Wallet;
import java.util.Locale;

public class WalletViewDTO {
    private final Long id;
    private final String name;
    private final String walletType;
    private final String currency;
    private final double balance;
    private final double balanceInUzs;
    private final String icon;
    private final String color;

    public WalletViewDTO(Wallet w, double balance, double usdRate) {
        this.id = w.getId();
        this.name = w.getName();
        this.walletType = w.getWalletType();
        this.currency = w.getCurrency();
        this.balance = balance;
        this.balanceInUzs = "USD".equalsIgnoreCase(this.currency) ? balance * usdRate : balance;
        this.icon = w.getIcon();
        this.color = w.getColor();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getWalletType() { return walletType; }
    public String getCurrency() { return currency; }
    public double getBalance() { return balance; }
    public double getBalanceInUzs() { return balanceInUzs; }
    public String getIcon() { return icon; }
    public String getColor() { return color; }

    public String getFormattedBalance() {
        if ("USD".equalsIgnoreCase(currency)) {
            if (Math.abs(balance - Math.rint(balance)) < 0.005) {
                return "$" + String.format(Locale.US, "%,.0f", balance).replace(",", " ");
            }
            return "$" + String.format(Locale.US, "%,.2f", balance).replace(",", " ");
        }
        return String.format(Locale.US, "%,.0f", balance).replace(",", " ") + " so'm";
    }

    public String getFormattedUzsEquivalent() {
        return String.format(Locale.US, "%,.0f", balanceInUzs).replace(",", " ") + " so'm";
    }
}
