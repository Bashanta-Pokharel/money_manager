# Money Manager Upgrade Summary

The project remains Java and XML with `SQLiteOpenHelper` (`MoneyDatabase`), upgraded to Material Design 3 (`Theme.Material3.DayNight.NoActionBar`) with a deep navy/blue and teal fintech palette supporting light and dark themes.

## Key Upgrades

- **Authentication & Per-User Isolation (`LoginActivity`, `SignupActivity`, `PasswordHasher`, `SessionManager`, `AuthValidator`, `UserPreferences`, `MoneyDatabase` v3)**:
  - Salted `PBKDF2WithHmacSHA256` (120,000 iterations) password hashing; no plaintext passwords stored or logged.
  - Signup, Login, Continue as Guest (local offline ledger with no login required and optional migration to a new account), Remember Me, Forgot Password / local 6-digit recovery code (and Firebase reset email when configured), Change Password, and Logout confirmation.
  - Safe SQLite v1/v2 -> v3 migration preserving existing transactions, goals, category budgets, and custom categories and scoping all records by `user_id`.
  - Hybrid Firebase Auth & Cloud Firestore sync (`FirebaseBridge`, `CloudSyncManager`, `firestore.rules`) that activates automatically when `app/google-services.json` is added, while operating reliably offline in local encrypted mode.
- **Navigation & Dashboard (`MainActivity`, `DashboardFragment`)**:
  - 5-section Material 3 `BottomNavigationView` (and `NavigationRailView` on tablets) with `Fragment` hide/show state preservation and a Floating Action Button.
  - Dashboard displays Total Balance, Total Income, Total Expenses, Monthly Savings, Monthly Spending Summary, Monthly Budget Progress, `IncomeExpenseChartView`, Quick Actions, and Recent Transactions.
- **Transactions & Recurring Rules (`TransactionsFragment`, `EntryActivity`, `RecurringProcessor`)**:
  - Search, type/category/date filtering, sorting (newest, oldest, highest, lowest), custom categories, payment method tracking, transaction descriptions and notes, negative-balance protection, duplicate submission protection, and automated recurring schedules (`DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY`).
- **Budgets, Alerts & Savings Goals (`BudgetFragment`, `BudgetNotificationHelper`)**:
  - Overall monthly spending limit (fixed or % of monthly income), individual category budgets, 80% warning and 100%+ exceeded alerts via Android `NotificationChannel` and in-app banners/dialogs, plus full savings goal management with quick progress updates.
- **Analytics, Exports, Security & Backup (`AnalyticsFragment`, `ReportExporter`, `AppLockManager`, `BackupManager`)**:
  - Daily/Weekly/Monthly/Yearly expense trend chart (`TrendLineChartView`), Income vs Expense comparison chart, Category donut breakdown (`CategoryDonutChartView`), Payment method breakdown, Monthly summaries, formatted CSV/PDF exports, portable JSON Backup/Restore, configurable currency (NPR default), and Biometric / Device PIN App Lock.
