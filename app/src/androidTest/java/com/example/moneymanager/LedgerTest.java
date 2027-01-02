package com.example.moneymanager;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LedgerTest {
    private Context context;
    private MoneyDatabase db;
    private static final String NAME = "ledger_test.db";
    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(NAME);
        db = new MoneyDatabase(context, NAME);
    }
    @After public void tearDown() { db.close(); context.deleteDatabase(NAME); }
    private Transaction transaction(String type, long amount, String category) {
        return new Transaction(type, amount, category, "", "2026-12-01");
    }
    @Test public void goalsAndCategoryBudgetsPersist() {
        db.saveGoal(0, "Laptop", 100000, 25000, "2027-12-01");
        db.categoryBudget("Food", 50000);
        db.addCategory("DEBIT", "Books");
        try (android.database.Cursor c = db.goals()) {
            assertTrue(c.moveToFirst());
            assertEquals(25000, c.getLong(c.getColumnIndexOrThrow("saved")));
            db.deleteGoal(c.getLong(c.getColumnIndexOrThrow("id")));
        }
        assertTrue(db.categories("DEBIT").contains("Books"));
        try (android.database.Cursor c = db.categoryBudgets()) { assertTrue(c.moveToFirst()); }
    }
    @Test public void creditDebitAndRejectOverspend() {
        db.save(transaction("CREDIT", 1000000, "Salary"));
        db.save(transaction("DEBIT", 132500, "Medicine"));
        db.save(transaction("DEBIT", 50000, "Food"));
        assertEquals(817500, db.balance());
        try { db.save(transaction("DEBIT", 900000, "Rent")); fail(); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("Insufficient Balance")); }
        assertEquals(817500, db.balance());
        assertEquals(3, db.all().size());
    }
    @Test public void editsAndDeletesPreserveBalance() {
        db.save(transaction("CREDIT", 100000, "Salary"));
        long creditId = db.all().get(0).id;
        db.save(transaction("DEBIT", 60000, "Food"));
        Transaction credit = null;
        for (Transaction t : db.all()) if (t.id == creditId) credit = t;
        assertNotNull(credit);
        credit.amount = 50000;
        try { db.save(credit); fail(); } catch (IllegalArgumentException expected) {}
        try { db.delete(creditId); fail(); } catch (IllegalArgumentException expected) {}
        assertEquals(40000, db.balance());
        credit.amount = 120000;
        db.save(credit);
        assertEquals(60000, db.balance());
        try { db.delete(creditId); fail(); } catch (IllegalArgumentException expected) {}
        for (Transaction t : db.all()) if ("DEBIT".equals(t.type)) db.delete(t.id);
        db.delete(creditId);
        assertEquals(0, db.balance());
    }
    @Test public void historyIsSortedAndPersists() {
        Transaction earlier = transaction("CREDIT", 50000, "Salary");
        earlier.date = "2026-11-01";
        db.save(earlier);
        db.save(transaction("DEBIT", 10000, "Food"));
        db.close();
        db = new MoneyDatabase(context, NAME);
        assertEquals("Food", db.all().get(0).category);
        assertEquals("Salary", db.all().get(1).category);
        assertEquals(40000, db.balance());
    }
    @Test public void duplicateIsRejected() {
        db.save(transaction("CREDIT", 10000, "Gift"));
        try { db.save(transaction("CREDIT", 10000, "Gift")); fail(); }
        catch (IllegalArgumentException expected) {}
        assertEquals(1, db.all().size());
    }
}
