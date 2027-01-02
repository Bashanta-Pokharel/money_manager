package com.example.moneymanager;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class AuthAndIsolationTest {
    private static final String DB_NAME = "auth_isolation_test.db";
    private Context context;
    private MoneyDatabase db;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(DB_NAME);
        db = new MoneyDatabase(context, DB_NAME, "");
    }

    @After
    public void tearDown() {
        if (db != null) db.close();
        context.deleteDatabase(DB_NAME);
    }

    @Test
    public void signupLoginDuplicateAndResetWorkSecurely() {
        User alice = db.registerUser(null, "Alice Gurung", "Alice@Example.com", "AlicePass1");
        assertEquals("alice@example.com", alice.email);
        assertNotEquals("AlicePass1", alice.passwordHash);

        // Plaintext password must never exist in users table
        try (Cursor c = db.getReadableDatabase().rawQuery("SELECT password_hash, password_salt FROM users WHERE uid=?", new String[]{alice.uid})) {
            assertTrue(c.moveToFirst());
            assertFalse(c.getString(0).contains("AlicePass1"));
            assertFalse(c.getString(1).isEmpty());
        }

        // Duplicate account registration rejected (case-insensitive)
        try {
            db.registerUser(null, "Alice Duplicate", "alice@example.com", "AlicePass1");
            fail();
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("already exists"));
        }

        // Wrong password rejected
        try {
            db.authenticateUser("alice@example.com", "WrongPass1");
            fail();
        } catch (IllegalArgumentException expected) {}

        // Valid login succeeds
        User authed = db.authenticateUser("ALICE@example.com", "AlicePass1");
        assertEquals(alice.uid, authed.uid);

        // Password recovery flow
        String code = db.createPasswordResetCode("alice@example.com");
        assertEquals(6, code.length());
        try {
            db.resetPasswordWithCode("alice@example.com", "000000", "NewAlicePass2");
            fail();
        } catch (IllegalArgumentException expected) {}

        db.resetPasswordWithCode("alice@example.com", code, "NewAlicePass2");
        try {
            db.authenticateUser("alice@example.com", "AlicePass1");
            fail();
        } catch (IllegalArgumentException expected) {}
        assertEquals(alice.uid, db.authenticateUser("alice@example.com", "NewAlicePass2").uid);

        // Change password
        db.changePassword(alice.uid, "NewAlicePass2", "FinalPass3");
        assertEquals(alice.uid, db.authenticateUser("alice@example.com", "FinalPass3").uid);
    }

    @Test
    public void isolatesTransactionsBudgetsGoalsAndCategoriesPerUser() {
        User userA = db.registerUser(null, "User A", "a@example.com", "Password1A");
        User userB = db.registerUser(null, "User B", "b@example.com", "Password1B");

        db.setUserIdForTesting(userA.uid);
        db.save(new Transaction("CREDIT", 100000, "Salary", "Payday", "2026-12-01"));
        db.save(new Transaction("DEBIT", 25000, "Food", "Dinner", "2026-12-02"));
        db.saveGoal(0, "Bike", 500000, 50000, "2027-06-01");
        db.categoryBudget("Food", 30000);
        db.addCategory("DEBIT", "Gadgets");
        long aTxId = db.all().get(0).id;

        assertEquals(75000, db.balance());
        assertEquals(2, db.all().size());
        assertEquals(1, db.allGoals().size());
        assertEquals(1, db.allCategoryBudgets().size());
        assertTrue(db.categories("DEBIT").contains("Gadgets"));

        // Switch to User B: must see zero of User A's records
        db.setUserIdForTesting(userB.uid);
        assertEquals(0, db.balance());
        assertEquals(0, db.all().size());
        assertEquals(0, db.allGoals().size());
        assertEquals(0, db.allCategoryBudgets().size());
        assertFalse(db.categories("DEBIT").contains("Gadgets"));

        // User B cannot delete User A's transaction
        try {
            db.delete(aTxId);
            fail();
        } catch (IllegalArgumentException expected) {}

        // User B can have an independent Food budget without overwriting User A's
        db.categoryBudget("Food", 80000);
        assertEquals(80000, db.allCategoryBudgets().get(0).amount);

        db.setUserIdForTesting(userA.uid);
        assertEquals(30000, db.allCategoryBudgets().get(0).amount);
        assertEquals(75000, db.balance());
    }

    @Test
    public void upgradesLegacyV1AndV2DatabasesSafely() {
        db.close();
        context.deleteDatabase(DB_NAME);

        // Create a genuine v1 SQLite database on disk
        SQLiteDatabase raw = context.openOrCreateDatabase(DB_NAME, Context.MODE_PRIVATE, null);
        raw.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, amount INTEGER NOT NULL, category TEXT NOT NULL, description TEXT NOT NULL, transaction_date TEXT NOT NULL, created_at INTEGER NOT NULL)");
        raw.execSQL("INSERT INTO transactions (type, amount, category, description, transaction_date, created_at) VALUES ('CREDIT', 500000, 'Salary', 'Old income', '2026-10-01', 1000)");
        raw.execSQL("INSERT INTO transactions (type, amount, category, description, transaction_date, created_at) VALUES ('DEBIT', 120000, 'Food', 'Old expense', '2026-10-02', 2000)");
        raw.setVersion(1);
        raw.close();

        db = new MoneyDatabase(context, DB_NAME, "");
        assertEquals(2, db.legacyRecordCount());

        User firstUser = db.registerUser(null, "Owner", "owner@example.com", "OwnerPass1");
        User secondUser = db.registerUser(null, "Other", "other@example.com", "OtherPass1");

        // Before claiming, neither user sees legacy rows
        db.setUserIdForTesting(firstUser.uid);
        assertEquals(0, db.all().size());

        // Claim legacy data for first user
        assertEquals(2, db.legacyTransactionCount());
        db.claimLegacyDataForUser(firstUser.uid);
        assertEquals(0, db.legacyRecordCount());
        assertEquals(0, db.legacyTransactionCount());
        assertEquals(2, db.all().size());
        assertEquals(380000, db.balance());
        for (Transaction t : db.all()) {
            assertNotNull(t.remoteId);
            assertFalse(t.remoteId.isEmpty());
        }

        // Second user still isolated
        db.setUserIdForTesting(secondUser.uid);
        assertEquals(0, db.all().size());
        assertEquals(0, db.balance());
    }

    @Test
    public void guestLedgerIsIsolatedAndCanUpgradeToRegisteredAccount() {
        User registered = db.registerUser(null, "Reg User", "reg@example.com", "RegPass123");

        // Save records as Guest
        db.setUserIdForTesting(SessionManager.GUEST_UID);
        db.save(new Transaction("CREDIT", 25000, "Gift", "Guest cash", "2026-12-20"));
        db.saveGoal(0, "Headphones", 30000, 10000, "2027-02-01");
        assertEquals(25000, db.balance());

        // Registered user must NOT see guest data
        db.setUserIdForTesting(registered.uid);
        assertEquals(0, db.balance());
        assertEquals(0, db.all().size());
        assertEquals(0, db.allGoals().size());

        // Upgrade Guest data to a new user account
        User upgraded = db.registerUser(null, "New Owner", "newowner@example.com", "NewPass123");
        db.migrateGuestDataToUser(upgraded.uid);

        db.setUserIdForTesting(upgraded.uid);
        assertEquals(25000, db.balance());
        assertEquals(1, db.all().size());
        assertEquals(1, db.allGoals().size());

        db.setUserIdForTesting(SessionManager.GUEST_UID);
        assertEquals(0, db.balance());
        assertEquals(0, db.all().size());
    }

    @Test
    public void fullProfileAndIdentityPasswordResetWorkAndValidateInputs() {
        User fullUser = db.registerUser(
                null,
                "Sita Adhikari",
                "sita@example.com",
                "SitaPass1",
                "2001-04-12",
                "Lakeside-6, Pokhara",
                "458-920-1123"
        );
        assertTrue(fullUser.hasIdentityDetails());
        assertEquals("2001-04-12", fullUser.dob);
        assertEquals("Lakeside-6, Pokhara", fullUser.address);
        assertEquals("458-920-1123", fullUser.nidNumber);

        // Wrong NID or DOB or address must fail verification
        try {
            db.resetPasswordWithIdentity("sita@example.com", "2001-04-12", "Lakeside-6, Pokhara", "9999999999", "NewSita2");
            fail();
        } catch (IllegalArgumentException expected) {}

        try {
            db.resetPasswordWithIdentity("sita@example.com", "2000-04-12", "Lakeside-6, Pokhara", "458-920-1123", "NewSita2");
            fail();
        } catch (IllegalArgumentException expected) {}

        // Case/whitespace/hyphen-normalized match succeeds directly
        db.resetPasswordWithIdentity(
                "SITA@example.com",
                "2001-04-12",
                "  lakeside-6,   pokhara ",
                "4589201123",
                "NewSitaPass2"
        );
        try {
            db.authenticateUser("sita@example.com", "SitaPass1");
            fail();
        } catch (IllegalArgumentException expected) {}
        assertEquals(fullUser.uid, db.authenticateUser("sita@example.com", "NewSitaPass2").uid);

        // Update profile details and verify persistence & subsequent reset
        db.updateUserProfile(fullUser.uid, "Sita Karki", "2001-04-13", "Patan, Lalitpur", "NID-998877");
        User reloaded = db.findUserByUid(fullUser.uid);
        assertNotNull(reloaded);
        assertEquals("Sita Karki", reloaded.fullName);
        assertEquals("2001-04-13", reloaded.dob);
        assertEquals("Patan, Lalitpur", reloaded.address);
        assertEquals("NID-998877", reloaded.nidNumber);

        db.resetPasswordWithIdentity("sita@example.com", "2001-04-13", "patan, lalitpur", "nid998877", "FinalSita3");
        assertEquals(fullUser.uid, db.authenticateUser("sita@example.com", "FinalSita3").uid);
    }

    @Test
    public void upgradesV3UsersTableToV4Safely() {
        db.close();
        context.deleteDatabase(DB_NAME);

        SQLiteDatabase raw = context.openOrCreateDatabase(DB_NAME, Context.MODE_PRIVATE, null);
        raw.execSQL("CREATE TABLE users (uid TEXT PRIMARY KEY, full_name TEXT NOT NULL, email TEXT NOT NULL UNIQUE COLLATE NOCASE, password_hash TEXT NOT NULL, password_salt TEXT NOT NULL, reset_code_hash TEXT NOT NULL DEFAULT '', reset_code_expires INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, cloud_synced_at INTEGER NOT NULL DEFAULT 0)");
        String salt = PasswordHasher.generateSalt();
        String hash = PasswordHasher.hash("LegacyPass1", salt);
        raw.execSQL("INSERT INTO users (uid, full_name, email, password_hash, password_salt, created_at, updated_at) VALUES ('u_v3', 'V3 User', 'v3@example.com', ?, ?, 1000, 1000)", new Object[]{hash, salt});
        raw.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id TEXT NOT NULL, type TEXT NOT NULL, amount INTEGER NOT NULL, category TEXT NOT NULL, description TEXT NOT NULL, notes TEXT NOT NULL DEFAULT '', transaction_date TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL DEFAULT 0, payment_method TEXT NOT NULL DEFAULT 'Unspecified', remote_id TEXT NOT NULL DEFAULT '')");
        raw.execSQL("CREATE TABLE savings_goals (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id TEXT NOT NULL, name TEXT NOT NULL, target INTEGER NOT NULL, saved INTEGER NOT NULL, target_date TEXT NOT NULL, remote_id TEXT NOT NULL DEFAULT '', updated_at INTEGER NOT NULL DEFAULT 0)");
        raw.execSQL("CREATE TABLE category_budgets (user_id TEXT NOT NULL, category TEXT NOT NULL, amount INTEGER NOT NULL, updated_at INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(user_id, category))");
        raw.execSQL("CREATE TABLE custom_categories (user_id TEXT NOT NULL, type TEXT NOT NULL, name TEXT NOT NULL, PRIMARY KEY(user_id, type, name))");
        raw.execSQL("CREATE TABLE recurring_transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id TEXT NOT NULL, type TEXT NOT NULL, amount INTEGER NOT NULL, category TEXT NOT NULL, description TEXT NOT NULL, notes TEXT NOT NULL DEFAULT '', payment_method TEXT NOT NULL DEFAULT 'Unspecified', frequency TEXT NOT NULL, next_run_date TEXT NOT NULL, last_run_date TEXT NOT NULL DEFAULT '', active INTEGER NOT NULL DEFAULT 1, created_at INTEGER NOT NULL)");
        raw.setVersion(3);
        raw.close();

        db = new MoneyDatabase(context, DB_NAME, "");
        User authed = db.authenticateUser("v3@example.com", "LegacyPass1");
        assertEquals("u_v3", authed.uid);
        assertFalse(authed.hasIdentityDetails());

        db.updateUserProfile(authed.uid, "V3 Updated", "1999-09-09", "Kathmandu", "1122334455");
        User updated = db.findUserByUid(authed.uid);
        assertNotNull(updated);
        assertTrue(updated.hasIdentityDetails());
    }
}
