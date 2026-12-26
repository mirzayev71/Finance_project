package com.jorabek.finance_tracker.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "savings_goals")
public class SavingsGoal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(name = "target_amount", nullable = false)
    private Double targetAmount;

    @Column(name = "current_amount", nullable = false)
    private Double currentAmount = 0.0;

    private LocalDate deadline;
    private String icon;
    private String color;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    public SavingsGoal() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public Double getTargetAmount() { return targetAmount != null ? targetAmount : 0.0; }
    public void setTargetAmount(Double targetAmount) { this.targetAmount = targetAmount; }

    public Double getCurrentAmount() { return currentAmount != null ? currentAmount : 0.0; }
    public void setCurrentAmount(Double currentAmount) { this.currentAmount = currentAmount; }

    public LocalDate getDeadline() { return deadline; }
    public void setDeadline(LocalDate deadline) { this.deadline = deadline; }

    public String getIcon() { return icon != null && !icon.isBlank() ? icon : "bi-bullseye"; }
    public void setIcon(String icon) { this.icon = icon; }

    public String getColor() { return color != null && !color.isBlank() ? color : "#2563eb"; }
    public void setColor(String color) { this.color = color; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public int getPercentage() {
        double target = getTargetAmount();
        if (target <= 0) return 0;
        return (int) Math.min(100, Math.round((getCurrentAmount() / target) * 100.0));
    }

    public double getRemainingAmount() {
        return Math.max(0.0, getTargetAmount() - getCurrentAmount());
    }

    public boolean isCompleted() {
        return getTargetAmount() > 0 && getCurrentAmount() >= getTargetAmount();
    }
}
