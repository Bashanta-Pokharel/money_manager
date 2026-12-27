package com.example.moneymanager;

public class Transaction {
    public long id;
    public String type, category, description, date;
    public long amount, createdAt; // Amount is stored in paisa.
    public Transaction(String type, long amount, String category, String description, String date) {
        this.type = type;
        this.amount = amount;
        this.category = category;
        this.description = description;
        this.date = date;
        this.createdAt = System.currentTimeMillis();
    }
}
