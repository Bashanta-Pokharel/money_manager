package com.example.moneymanager;

public class Transaction {
    public long id;
    public String userId = "";
    public String type, category, description, date;
    public String notes = "";
    public String paymentMethod = "Unspecified";
    public String remoteId = "";
    public long amount, createdAt, updatedAt; // Amount is stored in paisa.

    public Transaction(String type, long amount, String category, String description, String date) {
        this.type = type;
        this.amount = amount;
        this.category = category;
        this.description = description;
        this.date = date;
        long now = System.currentTimeMillis();
        this.createdAt = now;
        this.updatedAt = now;
    }
}
