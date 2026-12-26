package com.jorabek.finance_tracker.dto;

public class BudgetStatusDTO {
    private final Long id;
    private final String category;
    private final Double limitAmount;
    private final Double spentAmount;
    private final Double percentage;

    public BudgetStatusDTO(Long id, String category, Double limitAmount, Double spentAmount) {
        this.id = id;
        this.category = category;
        this.limitAmount = limitAmount != null ? limitAmount : 0.0;
        this.spentAmount = spentAmount != null ? spentAmount : 0.0;

        if (this.limitAmount <= 0) {
            this.percentage = (this.spentAmount > 0) ? 100.0 : 0.0;
        } else {
            this.percentage = (this.spentAmount / this.limitAmount) * 100.0;
        }
    }

    public Long getId() {
        return id;
    }

    public String getCategory() {
        return category;
    }

    public Double getLimitAmount() {
        return limitAmount;
    }

    public Double getSpentAmount() {
        return spentAmount;
    }

    public Double getPercentage() {
        return percentage;
    }

    public double getSafePercentage() {
        if (Double.isNaN(percentage) || Double.isInfinite(percentage)) {
            return 0.0;
        }
        return Math.min(100.0, Math.max(0.0, percentage));
    }

    public int getRoundedPercentage() {
        if (Double.isNaN(percentage) || Double.isInfinite(percentage)) {
            return 0;
        }
        return (int) Math.round(percentage);
    }

    public double getRemainingAmount() {
        return limitAmount - spentAmount;
    }

    public boolean isOverLimit() {
        return spentAmount > limitAmount && limitAmount > 0;
    }

    public String getColorClass() {
        if (percentage >= 100) return "bg-danger";
        if (percentage >= 80) return "bg-warning";
        return "bg-success";
    }
}
