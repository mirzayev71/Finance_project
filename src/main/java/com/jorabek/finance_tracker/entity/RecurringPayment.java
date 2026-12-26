package com.jorabek.finance_tracker.entity;

import com.jorabek.finance_tracker.service.MessageParserService;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.YearMonth;

@Entity
@Table(name = "recurring_payments")
public class RecurringPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private Double amount;

    @Column(nullable = false)
    private String type = "Expense"; // Expense or Income

    @Column(nullable = false)
    private String category;

    @Column(name = "day_of_month", nullable = false)
    private Integer dayOfMonth = 1;

    @Column(nullable = false)
    private Boolean active = true;

    @Column(name = "last_paid_date")
    private LocalDate lastPaidDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    public RecurringPayment() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public Double getAmount() { return amount != null ? amount : 0.0; }
    public void setAmount(Double amount) { this.amount = amount; }

    public String getType() { return type != null ? type : "Expense"; }
    public void setType(String type) { this.type = type; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public Integer getDayOfMonth() { return dayOfMonth != null ? Math.min(31, Math.max(1, dayOfMonth)) : 1; }
    public void setDayOfMonth(Integer dayOfMonth) { this.dayOfMonth = dayOfMonth; }

    public Boolean getActive() { return active != null ? active : true; }
    public void setActive(Boolean active) { this.active = active; }

    public LocalDate getLastPaidDate() { return lastPaidDate; }
    public void setLastPaidDate(LocalDate lastPaidDate) { this.lastPaidDate = lastPaidDate; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public boolean isPaidThisMonth() {
        if (lastPaidDate == null) return false;
        YearMonth now = YearMonth.now(MessageParserService.TASHKENT_ZONE);
        return YearMonth.from(lastPaidDate).equals(now);
    }

    public LocalDate getNextDueDate() {
        LocalDate today = LocalDate.now(MessageParserService.TASHKENT_ZONE);
        YearMonth ym = isPaidThisMonth() ? YearMonth.from(today).plusMonths(1) : YearMonth.from(today);
        int dom = Math.min(getDayOfMonth(), ym.lengthOfMonth());
        return ym.atDay(dom);
    }

    public boolean isDueSoonOrOverdue() {
        if (isPaidThisMonth()) return false;
        LocalDate today = LocalDate.now(MessageParserService.TASHKENT_ZONE);
        return !getNextDueDate().isAfter(today.plusDays(3));
    }
}
