package com.example.moneymanager;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class RecurringAndBackupTest {
    private static final String DB_NAME = "rec_backup_test.db";
    private Context context;
    private MoneyDatabase db;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(DB_NAME);
        db = new MoneyDatabase(context, DB_NAME, "user_rec_test");
    }

    @After
    public void tearDown() {
        if (db != null) db.close();
        context.deleteDatabase(DB_NAME);
    }

    @Test
    public void recurringPostsWithoutDuplicatesAndSkipsOverspend() {
        db.save(new Transaction("CREDIT", 50000, "Salary", "Initial", "2026-12-01"));

        RecurringTransaction bill = new RecurringTransaction(
                "DEBIT", 30000, "Rent", "Monthly room", "Bank transfer",
                RecurringTransaction.FREQ_MONTHLY, "2026-12-10");
        db.saveRecurring(bill);

        RecurringProcessor.ProcessResult first = RecurringProcessor.processDue(db, "2026-12-29");
        assertEquals(1, first.postedCount);
        assertEquals(20000, db.balance());

        // Second run on same day must not duplicate
        RecurringProcessor.ProcessResult second = RecurringProcessor.processDue(db, "2026-12-29");
        assertEquals(0, second.postedCount);
        assertEquals(20000, db.balance());

        // Rule larger than remaining balance must be safely skipped
        RecurringTransaction huge = new RecurringTransaction(
                "DEBIT", 90000, "Shopping", "Too big", "Card",
                RecurringTransaction.FREQ_DAILY, "2026-12-29");
        db.saveRecurring(huge);

        RecurringProcessor.ProcessResult third = RecurringProcessor.processDue(db, "2026-12-29");
        assertEquals(0, third.postedCount);
        assertFalse(third.skippedReasons.isEmpty());
        assertEquals(20000, db.balance());
    }

    @Test
    public void jsonBackupAndRestorePreservesAllRecordsWithoutDuplicates() throws Exception {
        db.save(new Transaction("CREDIT", 200000, "Salary", "December salary", "2026-12-01"));
        Transaction exp = new Transaction("DEBIT", 45000, "Food", "Groceries", "2026-12-05");
        exp.notes = "Vegetables and milk";
        exp.paymentMethod = "Mobile wallet";
        db.save(exp);
        db.saveGoal(0, "Emergency", 500000, 100000, "2027-12-01");
        db.categoryBudget("Food", 60000);
        db.addCategory("DEBIT", "Subscriptions");

        String json = BackupManager.serializeToJson(context, db);
        assertTrue(json.contains("Emergency"));
        assertTrue(json.contains("Vegetables and milk"));

        // Restore into a second isolated user ledger
        MoneyDatabase restoredDb = new MoneyDatabase(context, DB_NAME, "user_restored");
        BackupManager.RestoreResult res = BackupManager.restoreFromJson(context, restoredDb, json);
        assertEquals(2, res.importedTransactions);
        assertEquals(1, res.importedGoals);
        assertEquals(155000, restoredDb.balance());
        assertTrue(restoredDb.categories("DEBIT").contains("Subscriptions"));

        // Restoring same backup again does not duplicate
        BackupManager.RestoreResult second = BackupManager.restoreFromJson(context, restoredDb, json);
        assertEquals(0, second.importedTransactions);
        assertEquals(155000, restoredDb.balance());
        restoredDb.close();
    }
}
