package com.example.moneymanager;

public class CategoryBudget {
    public String userId = "";
    public String category;
    public long amount;

    public CategoryBudget(String category, long amount) {
        this.category = category;
        this.amount = amount;
    }
}
