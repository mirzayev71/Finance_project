package com.jorabek.finance_tracker.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "telegram_sessions")
public class TelegramSession {

    public static final String STATE_AWAITING_USERNAME = "AWAITING_USERNAME";
    public static final String STATE_AWAITING_PASSWORD = "AWAITING_PASSWORD";
    public static final String STATE_AUTHENTICATED = "AUTHENTICATED";

    @Id
    @Column(name = "chat_id")
    private Long chatId;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false)
    private String state;

    @Column(name = "pending_username")
    private String pendingUsername;

    public TelegramSession() {
    }

    public TelegramSession(Long chatId, String state) {
        this.chatId = chatId;
        this.state = state;
    }

    public Long getChatId() {
        return chatId;
    }

    public void setChatId(Long chatId) {
        this.chatId = chatId;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public String getPendingUsername() {
        return pendingUsername;
    }

    public void setPendingUsername(String pendingUsername) {
        this.pendingUsername = pendingUsername;
    }
}
