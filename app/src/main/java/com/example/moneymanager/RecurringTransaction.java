package com.example.moneymanager;

public class RecurringTransaction {
    public static final String FREQ_DAILY = "DAILY";
    public static final String FREQ_WEEKLY = "WEEKLY";
    public static final String FREQ_MONTHLY = "MONTHLY";
    public static final String FREQ_YEARLY = "YEARLY";

    public long id;
    public String userId = "";
    public String type;
    public long amount;
    public String category;
    public String description;
    public String notes = "";
    public String paymentMethod = "Unspecified";
    public String frequency = FREQ_MONTHLY;
    public String nextRunDate;
    public String lastRunDate = "";
    public boolean active = true;
    public long createdAt;

    public RecurringTransaction(String type, long amount, String category, String description,
                                String paymentMethod, String frequency, String nextRunDate) {
        this.type = type;
        this.amount = amount;
        this.category = category;
        this.description = description;
        this.paymentMethod = paymentMethod;
        this.frequency = frequency;
        this.nextRunDate = nextRunDate;
        this.createdAt = System.currentTimeMillis();
    }
}
