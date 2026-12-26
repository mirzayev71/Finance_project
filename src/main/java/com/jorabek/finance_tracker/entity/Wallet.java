package com.jorabek.finance_tracker.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "wallets")
public class Wallet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(name = "wallet_type", nullable = false)
    private String walletType; // CASH, CARD, USD, BANK

    @Column(nullable = false, length = 10)
    private String currency = "UZS"; // UZS or USD

    @Column(name = "initial_balance", nullable = false)
    private Double initialBalance = 0.0;

    private String icon;
    private String color;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    public Wallet() {
    }

    public Wallet(String name, String walletType, String currency, Double initialBalance, String icon, String color, User user) {
        this.name = name;
        this.walletType = walletType;
        this.currency = currency != null ? currency : "UZS";
        this.initialBalance = initialBalance != null ? initialBalance : 0.0;
        this.icon = icon;
        this.color = color;
        this.user = user;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getWalletType() { return walletType; }
    public void setWalletType(String walletType) { this.walletType = walletType; }

    public String getCurrency() { return currency != null ? currency : "UZS"; }
    public void setCurrency(String currency) { this.currency = currency; }

    public Double getInitialBalance() { return initialBalance != null ? initialBalance : 0.0; }
    public void setInitialBalance(Double initialBalance) { this.initialBalance = initialBalance; }

    public String getIcon() { return icon != null ? icon : "bi-wallet2"; }
    public void setIcon(String icon) { this.icon = icon; }

    public String getColor() { return color != null ? color : "#2563eb"; }
    public void setColor(String color) { this.color = color; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
}
