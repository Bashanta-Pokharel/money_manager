package com.example.moneymanager;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.navigationrail.NavigationRailView;
import java.io.IOException;
import java.util.List;

public class MainActivity extends BaseActivity implements HostNavigator {
    private static final String[] TITLES = {
            "Money Manager", "Transactions", "Budget & Goals", "Analytics", "Profile"
    };
    private static final int[] MENU_IDS = {
            R.id.nav_home, R.id.nav_history, R.id.nav_budget, R.id.nav_reports, R.id.nav_settings
    };

    private MoneyDatabase db;
    private int currentTab = 0;
    private boolean exportPdf = false;
    private boolean lockPromptActive = false;
    private long lastPromptedLockGen = -1L;
    private boolean updatingNavSelection = false;

    private BottomNavigationView bottomNav;
    private NavigationRailView navRail;
    private FloatingActionButton fab;
    private View lockOverlay;

    private final ActivityResultLauncher<Intent> entryLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK) {
                    refreshAllPages();
                    evaluateBudgetAlerts();
                }
            });

    private final ActivityResultLauncher<String> photoPicker = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                AppLockManager.clearSuppressedBackgroundLock();
                if (uri == null) return;
                try {
                    ProfilePhoto.save(this, uri);
                    refreshAllPages();
                    Toast.makeText(this, "Profile photo saved", Toast.LENGTH_SHORT).show();
                } catch (IOException | RuntimeException e) {
                    Toast.makeText(this, "Could not save this photo", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<String> exportFile = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/octet-stream"),
            uri -> {
                AppLockManager.clearSuppressedBackgroundLock();
                if (uri == null) return;
                try {
                    ReportExporter.write(this, uri, db.all(), exportPdf);
                    Toast.makeText(this, exportPdf ? "PDF report exported" : "CSV report exported", Toast.LENGTH_SHORT).show();
                } catch (IOException e) {
                    Toast.makeText(this, "Export failed", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<String> backupExportLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"),
            uri -> {
                AppLockManager.clearSuppressedBackgroundLock();
                if (uri == null) return;
                try {
                    BackupManager.exportToUri(this, uri, db);
                    Toast.makeText(this, "Backup saved successfully", Toast.LENGTH_SHORT).show();
                } catch (IOException e) {
                    Toast.makeText(this, "Backup failed", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<String[]> backupRestoreLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> {
                AppLockManager.clearSuppressedBackgroundLock();
                if (uri == null) return;
                try {
                    BackupManager.RestoreResult res = BackupManager.restoreFromUri(this, uri, db);
                    refreshAllPages();
                    Toast.makeText(
                            this,
                            "Restored " + res.importedTransactions + " transactions, " + res.importedGoals + " goals",
                            Toast.LENGTH_LONG
                    ).show();
                } catch (IOException e) {
                    Toast.makeText(this, "Could not restore backup: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });

    private final ActivityResultLauncher<String> notificationPermLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> AppLockManager.clearSuppressedBackgroundLock());

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!SessionManager.hasActiveSession(this)) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        db = new MoneyDatabase(this);
        setContentView(R.layout.activity_main);
        fitSystemBars();

        bottomNav = findViewById(R.id.bottom_nav);
        navRail = findViewById(R.id.nav_rail);
        fab = findViewById(R.id.fab_add_transaction);
        lockOverlay = findViewById(R.id.lock_overlay);

        if (state != null) {
            currentTab = state.getInt("currentTab", 0);
        } else {
            currentTab = getIntent().getIntExtra("initial_tab", 0);
        }

        findViewById(R.id.toggle_amounts).setOnClickListener(v -> {
            UserPreferences.setAmountsHidden(this, !Money.hidden(this));
            updateTopBar();
            refreshAllPages();
        });

        fab.setOnClickListener(v -> openQuickAddChooser());

        findViewById(R.id.unlock_button).setOnClickListener(v -> promptAppLock());
        MaterialButton lockLogout = findViewById(R.id.lock_logout_button);
        lockLogout.setText(SessionManager.isGuest(this) ? "Exit guest mode" : "Log out instead");
        lockLogout.setOnClickListener(v -> {
            SessionManager.logout(this);
            Intent intent = new Intent(this, LoginActivity.class);
            intent.putExtra(LoginActivity.EXTRA_FROM_LOGOUT, true);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });

        setupNavigation();
        showTab(currentTab, false);
    }

    private void setupNavigation() {
        if (bottomNav != null) {
            bottomNav.setOnItemSelectedListener(item -> {
                if (updatingNavSelection) return true;
                int idx = indexForMenuId(item.getItemId());
                if (idx >= 0) {
                    if (idx != currentTab) showTab(idx, true);
                    return true;
                }
                return false;
            });
        }
        if (navRail != null) {
            navRail.setOnItemSelectedListener(item -> {
                if (updatingNavSelection) return true;
                int idx = indexForMenuId(item.getItemId());
                if (idx >= 0) {
                    if (idx != currentTab) showTab(idx, true);
                    return true;
                }
                return false;
            });
        }
    }

    private int indexForMenuId(int menuId) {
        for (int i = 0; i < MENU_IDS.length; i++) {
            if (MENU_IDS[i] == menuId) return i;
        }
        return -1;
    }

    private Fragment createFragmentForTab(int index) {
        switch (index) {
            case 1: return new TransactionsFragment();
            case 2: return new BudgetFragment();
            case 3: return new AnalyticsFragment();
            case 4: return new ProfileFragment();
            default: return new DashboardFragment();
        }
    }

    private void showTab(int index, boolean animate) {
        if (index < 0 || index >= MENU_IDS.length) index = 0;
        currentTab = index;

        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction tx = fm.beginTransaction();
        if (animate) {
            tx.setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out);
        }

        for (int i = 0; i < MENU_IDS.length; i++) {
            String tag = "tab_" + i;
            Fragment f = fm.findFragmentByTag(tag);
            if (i == index) {
                if (f == null) {
                    f = createFragmentForTab(i);
                    tx.add(R.id.fragment_container, f, tag);
                } else {
                    tx.show(f);
                }
            } else if (f != null && !f.isHidden()) {
                tx.hide(f);
            }
        }
        tx.commitNowAllowingStateLoss();

        updatingNavSelection = true;
        try {
            if (bottomNav != null && bottomNav.getSelectedItemId() != MENU_IDS[index]) {
                bottomNav.setSelectedItemId(MENU_IDS[index]);
            }
            if (navRail != null && navRail.getSelectedItemId() != MENU_IDS[index]) {
                navRail.setSelectedItemId(MENU_IDS[index]);
            }
        } finally {
            updatingNavSelection = false;
        }
        updateTopBar();

        Fragment active = fm.findFragmentByTag("tab_" + index);
        if (active instanceof RefreshablePage) {
            ((RefreshablePage) active).refreshData();
        }
    }

    private void updateTopBar() {
        ((TextView) findViewById(R.id.page_title)).setText(TITLES[currentTab]);
        MaterialButton toggle = findViewById(R.id.toggle_amounts);
        boolean hidden = Money.hidden(this);
        toggle.setVisibility(currentTab == 4 ? View.GONE : View.VISIBLE);
        toggle.setText(hidden ? "Show" : "Hide");
        toggle.setIconResource(hidden ? R.drawable.ic_hidden : R.drawable.ic_visible);
        toggle.setContentDescription(hidden ? "Show monetary amounts" : "Hide monetary amounts");
    }

    private void openQuickAddChooser() {
        new AlertDialog.Builder(this)
                .setTitle("New transaction")
                .setItems(new String[]{"Add Income (+)", "Add Expense (−)"}, (d, which) ->
                        openEntry(which == 0 ? "CREDIT" : "DEBIT", 0))
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!SessionManager.hasActiveSession(this)) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        if (!SessionManager.isAppUnlocked(this)) {
            lockOverlay.setVisibility(View.VISIBLE);
            long gen = SessionManager.getLockGeneration();
            if (!lockPromptActive && lastPromptedLockGen != gen) {
                lastPromptedLockGen = gen;
                promptAppLock();
            }
            return;
        } else {
            lastPromptedLockGen = -1L;
            lockOverlay.setVisibility(View.GONE);
        }

        RecurringProcessor.ProcessResult rec = RecurringProcessor.processDue(db, Money.date(System.currentTimeMillis()));
        if (rec.postedCount > 0) {
            Toast.makeText(this, "Posted " + rec.postedCount + " recurring transaction(s)", Toast.LENGTH_SHORT).show();
        }
        if (!rec.skippedReasons.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Recurring transaction skipped")
                    .setMessage(String.join("\n", rec.skippedReasons))
                    .setPositiveButton("OK", null)
                    .show();
        }

        refreshAllPages();
        evaluateBudgetAlerts();
    }

    private void promptAppLock() {
        lockPromptActive = true;
        AppLockManager.authenticate(
                this,
                "Unlock Money Manager",
                "Verify your identity to access your finances",
                new AppLockManager.Callback() {
                    @Override
                    public void onSuccess() {
                        lockPromptActive = false;
                        lastPromptedLockGen = -1L;
                        SessionManager.markUnlocked();
                        lockOverlay.setVisibility(View.GONE);
                        refreshAllPages();
                        evaluateBudgetAlerts();
                    }

                    @Override
                    public void onFailure(String message) {
                        lockPromptActive = false;
                        Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void evaluateBudgetAlerts() {
        List<BudgetNotificationHelper.AlertResult> alerts = BudgetNotificationHelper.evaluateAndNotify(this, db);
        if (!alerts.isEmpty() && !isFinishing()) {
            BudgetNotificationHelper.AlertResult first = alerts.get(0);
            new AlertDialog.Builder(this)
                    .setTitle(first.title)
                    .setMessage(first.message)
                    .setPositiveButton("OK", null)
                    .setNeutralButton("View Budget", (d, w) -> openTab(2))
                    .show();
        }
    }

    // region HostNavigator implementation

    @Override
    public MoneyDatabase db() {
        return db;
    }

    @Override
    public void openTab(int tabIndex) {
        showTab(tabIndex, true);
    }

    @Override
    public void openBudgetGoals() {
        showTab(2, true);
        Fragment f = getSupportFragmentManager().findFragmentByTag("tab_2");
        if (f instanceof BudgetFragment) {
            ((BudgetFragment) f).showGoalsSection();
        }
    }

    @Override
    public void openEntry(String type, long id) {
        Intent intent = new Intent(this, EntryActivity.class)
                .putExtra("type", type)
                .putExtra("id", id);
        entryLauncher.launch(intent);
    }

    @Override
    public void openTransactionDetails(Transaction t) {
        TextView body = (TextView) LayoutInflater.from(this).inflate(R.layout.dialog_details, null);
        String details = "Type:  " + ("CREDIT".equals(t.type) ? "Income" : "Expense")
                + "\nAmount:  " + Money.display(this, t.amount)
                + "\nCategory:  " + t.category
                + "\nPayment:  " + t.paymentMethod
                + "\nDate:  " + t.date
                + "\nTime:  " + Money.time(t.createdAt)
                + "\nDescription:  " + (t.description.isEmpty() ? "—" : t.description)
                + "\nNotes:  " + (t.notes == null || t.notes.isEmpty() ? "—" : t.notes);
        body.setText(details);

        new AlertDialog.Builder(this)
                .setTitle("Transaction details")
                .setView(body)
                .setPositiveButton("Edit", (d, w) -> openEntry(t.type, t.id))
                .setNegativeButton("Close", null)
                .setNeutralButton("Delete", (d, w) -> confirmDeleteTransaction(t))
                .show();
    }

    private void confirmDeleteTransaction(Transaction t) {
        new AlertDialog.Builder(this)
                .setTitle("Delete transaction?")
                .setMessage("This will permanently remove the record and recalculate your balance.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> {
                    try {
                        db.delete(t.id);
                        refreshAllPages();
                        Toast.makeText(this, "Transaction deleted", Toast.LENGTH_SHORT).show();
                    } catch (IllegalArgumentException e) {
                        new AlertDialog.Builder(this)
                                .setTitle("Unable to delete")
                                .setMessage(e.getMessage())
                                .setPositiveButton("OK", null)
                                .show();
                    }
                })
                .show();
    }

    @Override
    public void launchCsvExport() {
        exportPdf = false;
        AppLockManager.suppressNextBackgroundLock();
        exportFile.launch("money-report-" + Money.date(System.currentTimeMillis()) + ".csv");
    }

    @Override
    public void launchPdfExport() {
        exportPdf = true;
        AppLockManager.suppressNextBackgroundLock();
        exportFile.launch("money-report-" + Money.date(System.currentTimeMillis()) + ".pdf");
    }

    @Override
    public void launchPhotoPicker() {
        AppLockManager.suppressNextBackgroundLock();
        photoPicker.launch("image/*");
    }

    @Override
    public void launchBackupExport() {
        AppLockManager.suppressNextBackgroundLock();
        backupExportLauncher.launch("moneymanager-backup-" + Money.date(System.currentTimeMillis()) + ".json");
    }

    @Override
    public void launchBackupRestore() {
        AppLockManager.suppressNextBackgroundLock();
        backupRestoreLauncher.launch(new String[]{"application/json", "text/plain", "*/*"});
    }

    @Override
    public void openRecurringManager() {
        List<RecurringTransaction> rules = db.allRecurring();
        if (rules.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Recurring transactions")
                    .setMessage("No recurring income or expenses scheduled yet.\n\nTurn on \"Repeat automatically\" when adding a transaction to schedule daily, weekly, monthly, or yearly entries.")
                    .setPositiveButton("Create recurring", (d, w) -> openEntry("DEBIT", 0))
                    .setNegativeButton("Close", null)
                    .show();
            return;
        }
        String[] labels = new String[rules.size()];
        for (int i = 0; i < rules.size(); i++) {
            RecurringTransaction r = rules.get(i);
            labels[i] = (r.active ? "● " : "⏸ ")
                    + ("CREDIT".equals(r.type) ? "+ " : "− ")
                    + Money.display(this, r.amount) + " · " + r.category
                    + " (" + r.frequency + ", next " + r.nextRunDate + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("Recurring schedules")
                .setItems(labels, (d, idx) -> {
                    RecurringTransaction selected = rules.get(idx);
                    String toggleLabel = selected.active ? "Pause schedule" : "Resume schedule";
                    new AlertDialog.Builder(this)
                            .setTitle(selected.category + " · " + Money.display(this, selected.amount))
                            .setItems(new String[]{toggleLabel, "Delete schedule"}, (d2, action) -> {
                                if (action == 0) {
                                    db.setRecurringActive(selected.id, !selected.active);
                                    refreshAllPages();
                                    Toast.makeText(this, selected.active ? "Paused" : "Resumed", Toast.LENGTH_SHORT).show();
                                } else {
                                    new AlertDialog.Builder(this)
                                            .setTitle("Delete recurring schedule?")
                                            .setMessage("Previously posted transactions will stay in your history.")
                                            .setNegativeButton("Cancel", null)
                                            .setPositiveButton("Delete", (d3, w3) -> {
                                                db.deleteRecurring(selected.id);
                                                refreshAllPages();
                                            })
                                            .show();
                                }
                            })
                            .show();
                })
                .setPositiveButton("New recurring", (d, w) -> openEntry("DEBIT", 0))
                .setNegativeButton("Close", null)
                .show();
    }

    @Override
    public void refreshAllPages() {
        FragmentManager fm = getSupportFragmentManager();
        for (int i = 0; i < MENU_IDS.length; i++) {
            Fragment f = fm.findFragmentByTag("tab_" + i);
            if (f instanceof RefreshablePage && f.isAdded()) {
                ((RefreshablePage) f).refreshData();
            }
        }
    }

    @Override
    public void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                AppLockManager.suppressNextBackgroundLock();
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    // endregion

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("currentTab", currentTab);
    }

    @Override
    protected void onDestroy() {
        if (db != null) db.close();
        super.onDestroy();
    }
}
