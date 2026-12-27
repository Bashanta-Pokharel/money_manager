<<<<<<< HEAD
# Money Manager

An offline Android personal finance ledger built with Java, XML, Material Components and SQLite. Settings allows an optional local display name. Guest and named use share the same on-device ledger.

## 1. Open in Android Studio

Open this directory as a project and allow Gradle sync. The existing project uses application ID `com.example.moneymanager`, minimum SDK 24, compile/target SDK 37 and Java 11 source compatibility. Install the matching Android SDK platform and use the Gradle JDK supported by the included Android Gradle Plugin. Select an emulator or Android device and run the app.

For a new project, choose Empty Views Activity, Java, and minimum SDK 24, then use the files and Gradle configuration in this project.

## 2. Project structure

- `app/build.gradle.kts` — Android configuration and dependencies.
- `gradle/libs.versions.toml` — dependency versions.
- `app/src/main/AndroidManifest.xml` — launcher and screen declarations.
- `app/src/main/java/com/example/moneymanager/` — Java source.
  - `SplashActivity`, `MainActivity`, `EntryActivity` — screens and navigation.
  - `BaseActivity` — system bar spacing.
  - `MoneyDatabase` — SQLite operations and balance validation.
  - `Transaction`, `Money`, `Categories` — model, currency and category helpers.
  - `TransactionAdapter` — transaction rows.
- `app/src/main/res/layout/` — all screen, dialog and row XML layouts.
- `app/src/main/res/drawable/` — shapes and icons.
- `app/src/main/res/values/` — theme and colors.
- `app/src/test/` — currency unit tests.
- `app/src/androidTest/` — SQLite instrumentation tests.

## 3. Dependencies

The version catalog declares AndroidX AppCompat, Material Components, JUnit and AndroidX test libraries. SQLiteOpenHelper is provided by Android. Gradle resolves the declared dependencies during sync.

## 4. Database

The `transactions` table contains `id`, `type`, `amount`, `category`, `description`, `transaction_date` and `created_at`. Amounts are integer paisa, with 100 paisa per rupee. Dates use ISO yyyy-MM-dd and creation time uses Unix milliseconds. The balance is the sum of credits minus debits. Insert, edit and delete operations validate the resulting balance inside a SQLite transaction. Identical entries submitted within ten seconds are rejected. The budget mode, amount or percentage, and warning point are stored in local preferences.

## 5. Screens and workflow

The XML layouts in `res/layout` are connected to the Java activities. Add money or spend from Home. Select a history row to view details, edit or delete it. History supports type, category, date and text filters. Reports show the latest seven recorded spending dates, six recorded spending months and all-time category spending. In Settings, choose a fixed monthly limit or a percentage of the current month’s credits. For example, 80% of Rs. 10,000 gives a limit of Rs. 8,000. Choose an alert point of 80%, 90% or 100% of that limit. Home shows spending, remaining budget and status. Percentage limits update as monthly credits change. With no credits, the percentage limit waits for income. Budget warnings do not block expenses that pass the balance check.

## 6. Test

Run `./gradlew :app:testDebugUnitTest` for currency tests and `./gradlew :app:connectedDebugAndroidTest -PisolatedTests=true` with a connected emulator or device for ledger tests. The flag uses a separate application ID to preserve any installed app data. The instrumentation tests use a separate database.

For a manual check, add Rs. 10,000, spend Rs. 1,325 on Medicine and Rs. 500 on Food. The balance should be Rs. 8,175. Attempt to spend Rs. 9,000 and verify the record is rejected. Open History, filter and search, edit an expense, and confirm deletion. Attempt to delete the original credit while expenses remain and verify the operation is rejected. Close and reopen the app to verify persistence.

## Source file locations

Complete main source inventory

```text
app/src/main/
  AndroidManifest.xml
  java/com/example/moneymanager/BaseActivity.java
  java/com/example/moneymanager/Categories.java
  java/com/example/moneymanager/EntryActivity.java
  java/com/example/moneymanager/MainActivity.java
  java/com/example/moneymanager/Money.java
  java/com/example/moneymanager/MoneyDatabase.java
  java/com/example/moneymanager/MonthlyBudget.java
  java/com/example/moneymanager/SplashActivity.java
  java/com/example/moneymanager/Transaction.java
  java/com/example/moneymanager/TransactionAdapter.java
  keepRules/rules.keep
  res/drawable/balance_bg.xml
  res/drawable/card_bg.xml
  res/drawable/ic_history.xml
  res/drawable/ic_home.xml
  res/drawable/ic_launcher_background.xml
  res/drawable/ic_launcher_foreground.xml
  res/drawable/ic_reports.xml
  res/drawable/ic_settings.xml
  res/layout/activity_entry.xml
  res/layout/activity_main.xml
  res/layout/activity_splash.xml
  res/layout/dialog_details.xml
  res/layout/empty_state.xml
  res/layout/item_chart.xml
  res/layout/item_transaction.xml
  res/layout/page_dashboard.xml
  res/layout/page_history.xml
  res/layout/page_reports.xml
  res/layout/page_settings.xml
  res/mipmap-anydpi-v26/ic_launcher.xml
  res/mipmap-anydpi-v26/ic_launcher_round.xml
  res/mipmap-hdpi/ic_launcher.webp
  res/mipmap-hdpi/ic_launcher_round.webp
  res/mipmap-mdpi/ic_launcher.webp
  res/mipmap-mdpi/ic_launcher_round.webp
  res/mipmap-xhdpi/ic_launcher.webp
  res/mipmap-xhdpi/ic_launcher_round.webp
  res/mipmap-xxhdpi/ic_launcher.webp
  res/mipmap-xxhdpi/ic_launcher_round.webp
  res/mipmap-xxxhdpi/ic_launcher.webp
  res/mipmap-xxxhdpi/ic_launcher_round.webp
  res/values-night/themes.xml
  res/values/colors.xml
  res/values/strings.xml
  res/values/themes.xml
  res/xml/backup_rules.xml
  res/xml/data_extraction_rules.xml
```
=======
# money_manager
android app money manager
>>>>>>> ca0a4765459cac260eb5527d7ae3d81e812157e4
