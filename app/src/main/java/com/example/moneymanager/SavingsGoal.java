package com.example.moneymanager;

public class SavingsGoal {
    public long id;
    public String userId = "";
    public String name;
    public long target;
    public long saved;
    public String targetDate;
    public long updatedAt;

    public SavingsGoal(long id, String name, long target, long saved, String targetDate) {
        this.id = id;
        this.name = name;
        this.target = target;
        this.saved = saved;
        this.targetDate = targetDate;
        this.updatedAt = System.currentTimeMillis();
    }
}
