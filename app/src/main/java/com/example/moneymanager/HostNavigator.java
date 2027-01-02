package com.example.moneymanager;

public interface HostNavigator {
    MoneyDatabase db();
    void openTab(int tabIndex);
    void openBudgetGoals();
    void openEntry(String type, long id);
    void openTransactionDetails(Transaction t);
    void launchCsvExport();
    void launchPdfExport();
    void launchPhotoPicker();
    void launchBackupExport();
    void launchBackupRestore();
    void openRecurringManager();
    void refreshAllPages();
    void requestNotificationPermissionIfNeeded();
}
