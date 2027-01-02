package com.example.moneymanager;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class MoneyDatabase extends SQLiteOpenHelper {
    public static final int DB_VERSION = 4;
    public static final String LEGACY_USER_ID = "__legacy_unclaimed__";
    static final String DEFAULT_TEST_USER_ID = "__test_user__";

    private final Context appContext;
    private String fixedUserId;

    public MoneyDatabase(Context context) {
        super(context.getApplicationContext(), "money_manager.db", null, DB_VERSION);
        this.appContext = context.getApplicationContext();
        this.fixedUserId = null;
    }

    MoneyDatabase(Context context, String name) {
        this(context, name, DEFAULT_TEST_USER_ID);
    }

    public MoneyDatabase(Context context, String name, String fixedUserId) {
        super(context.getApplicationContext(), name, null, DB_VERSION);
        this.appContext = context.getApplicationContext();
        this.fixedUserId = fixedUserId;
    }

    public void setUserIdForTesting(String uid) {
        this.fixedUserId = uid;
    }

    public String activeUserId() {
        if (fixedUserId != null) return fixedUserId;
        String uid = SessionManager.getCurrentUserId(appContext);
        return uid == null ? "" : uid;
    }

    private String requireUserId() {
        String uid = activeUserId();
        if (uid.isEmpty()) {
            throw new IllegalStateException("Please log in to manage your account data.");
        }
        return uid;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        createUsersTable(db);
        db.execSQL("CREATE TABLE transactions ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id TEXT NOT NULL DEFAULT '" + LEGACY_USER_ID + "', "
                + "type TEXT NOT NULL CHECK(type IN ('CREDIT','DEBIT')), "
                + "amount INTEGER NOT NULL CHECK(amount > 0), "
                + "category TEXT NOT NULL, "
                + "description TEXT NOT NULL, "
                + "notes TEXT NOT NULL DEFAULT '', "
                + "transaction_date TEXT NOT NULL, "
                + "created_at INTEGER NOT NULL, "
                + "updated_at INTEGER NOT NULL DEFAULT 0, "
                + "payment_method TEXT NOT NULL DEFAULT 'Unspecified', "
                + "remote_id TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE TABLE savings_goals ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id TEXT NOT NULL DEFAULT '" + LEGACY_USER_ID + "', "
                + "name TEXT NOT NULL, "
                + "target INTEGER NOT NULL, "
                + "saved INTEGER NOT NULL, "
                + "target_date TEXT NOT NULL, "
                + "remote_id TEXT NOT NULL DEFAULT '', "
                + "updated_at INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE category_budgets ("
                + "user_id TEXT NOT NULL DEFAULT '" + LEGACY_USER_ID + "', "
                + "category TEXT NOT NULL, "
                + "amount INTEGER NOT NULL, "
                + "updated_at INTEGER NOT NULL DEFAULT 0, "
                + "PRIMARY KEY(user_id, category))");
        db.execSQL("CREATE TABLE custom_categories ("
                + "user_id TEXT NOT NULL DEFAULT '" + LEGACY_USER_ID + "', "
                + "type TEXT NOT NULL, "
                + "name TEXT NOT NULL, "
                + "PRIMARY KEY(user_id, type, name))");
        createRecurringTable(db);
        createIndexes(db);
    }

    private void createUsersTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS users ("
                + "uid TEXT PRIMARY KEY, "
                + "full_name TEXT NOT NULL, "
                + "email TEXT NOT NULL UNIQUE COLLATE NOCASE, "
                + "password_hash TEXT NOT NULL, "
                + "password_salt TEXT NOT NULL, "
                + "dob TEXT NOT NULL DEFAULT '', "
                + "address TEXT NOT NULL DEFAULT '', "
                + "nid_number TEXT NOT NULL DEFAULT '', "
                + "reset_code_hash TEXT NOT NULL DEFAULT '', "
                + "reset_code_expires INTEGER NOT NULL DEFAULT 0, "
                + "created_at INTEGER NOT NULL, "
                + "updated_at INTEGER NOT NULL, "
                + "cloud_synced_at INTEGER NOT NULL DEFAULT 0)");
    }

    private void createRecurringTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS recurring_transactions ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id TEXT NOT NULL, "
                + "type TEXT NOT NULL CHECK(type IN ('CREDIT','DEBIT')), "
                + "amount INTEGER NOT NULL CHECK(amount > 0), "
                + "category TEXT NOT NULL, "
                + "description TEXT NOT NULL, "
                + "notes TEXT NOT NULL DEFAULT '', "
                + "payment_method TEXT NOT NULL DEFAULT 'Unspecified', "
                + "frequency TEXT NOT NULL CHECK(frequency IN ('DAILY','WEEKLY','MONTHLY','YEARLY')), "
                + "next_run_date TEXT NOT NULL, "
                + "last_run_date TEXT NOT NULL DEFAULT '', "
                + "active INTEGER NOT NULL DEFAULT 1, "
                + "created_at INTEGER NOT NULL)");
    }

    private void createIndexes(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_tx_user_date ON transactions(user_id, transaction_date DESC, created_at DESC)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_goals_user ON savings_goals(user_id, target_date)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_recurring_user ON recurring_transactions(user_id, active, next_run_date)");
    }

    private void upgrade1To2(SQLiteDatabase db) {
        if (!hasColumn(db, "transactions", "payment_method")) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN payment_method TEXT NOT NULL DEFAULT 'Unspecified'");
        }
        db.execSQL("CREATE TABLE IF NOT EXISTS savings_goals (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, target INTEGER NOT NULL, saved INTEGER NOT NULL, target_date TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS category_budgets (category TEXT PRIMARY KEY, amount INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS custom_categories (type TEXT NOT NULL, name TEXT NOT NULL, PRIMARY KEY(type,name))");
    }

    private void upgrade2To3(SQLiteDatabase db) {
        createUsersTable(db);
        createRecurringTable(db);

        if (!hasColumn(db, "transactions", "user_id")) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN user_id TEXT NOT NULL DEFAULT '" + LEGACY_USER_ID + "'");
        }
        if (!hasColumn(db, "transactions", "notes")) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN notes TEXT NOT NULL DEFAULT ''");
        }
        if (!hasColumn(db, "transactions", "remote_id")) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN remote_id TEXT NOT NULL DEFAULT ''");
        }
        if (!hasColumn(db, "transactions", "updated_at")) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN updated_at INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE transactions SET updated_at = created_at WHERE updated_at = 0");
        }

        if (!hasColumn(db, "savings_goals", "user_id")) {
            db.execSQL("ALTER TABLE savings_goals ADD COLUMN user_id TEXT NOT NULL DEFAULT '" + LEGACY_USER_ID + "'");
        }
        if (!hasColumn(db, "savings_goals", "remote_id")) {
            db.execSQL("ALTER TABLE savings_goals ADD COLUMN remote_id TEXT NOT NULL DEFAULT ''");
        }
        if (!hasColumn(db, "savings_goals", "updated_at")) {
            db.execSQL("ALTER TABLE savings_goals ADD COLUMN updated_at INTEGER NOT NULL DEFAULT 0");
        }

        if (!hasColumn(db, "category_budgets", "user_id")) {
            db.execSQL("CREATE TABLE category_budgets_v3 ("
                    + "user_id TEXT NOT NULL DEFAULT '" + LEGACY_USER_ID + "', "
                    + "category TEXT NOT NULL, "
                    + "amount INTEGER NOT NULL, "
                    + "updated_at INTEGER NOT NULL DEFAULT 0, "
                    + "PRIMARY KEY(user_id, category))");
            db.execSQL("INSERT INTO category_budgets_v3 (user_id, category, amount, updated_at) "
                    + "SELECT '" + LEGACY_USER_ID + "', category, amount, 0 FROM category_budgets");
            db.execSQL("DROP TABLE category_budgets");
            db.execSQL("ALTER TABLE category_budgets_v3 RENAME TO category_budgets");
        }

        if (!hasColumn(db, "custom_categories", "user_id")) {
            db.execSQL("CREATE TABLE custom_categories_v3 ("
                    + "user_id TEXT NOT NULL DEFAULT '" + LEGACY_USER_ID + "', "
                    + "type TEXT NOT NULL, "
                    + "name TEXT NOT NULL, "
                    + "PRIMARY KEY(user_id, type, name))");
            db.execSQL("INSERT INTO custom_categories_v3 (user_id, type, name) "
                    + "SELECT '" + LEGACY_USER_ID + "', type, name FROM custom_categories");
            db.execSQL("DROP TABLE custom_categories");
            db.execSQL("ALTER TABLE custom_categories_v3 RENAME TO custom_categories");
        }

        createIndexes(db);
    }

    private void upgrade3To4(SQLiteDatabase db) {
        if (!hasColumn(db, "users", "dob")) {
            db.execSQL("ALTER TABLE users ADD COLUMN dob TEXT NOT NULL DEFAULT ''");
        }
        if (!hasColumn(db, "users", "address")) {
            db.execSQL("ALTER TABLE users ADD COLUMN address TEXT NOT NULL DEFAULT ''");
        }
        if (!hasColumn(db, "users", "nid_number")) {
            db.execSQL("ALTER TABLE users ADD COLUMN nid_number TEXT NOT NULL DEFAULT ''");
        }
    }

    private boolean hasColumn(SQLiteDatabase db, String table, String column) {
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            int nameIdx = c.getColumnIndex("name");
            while (c.moveToNext()) {
                if (nameIdx >= 0 && column.equals(c.getString(nameIdx))) return true;
            }
        }
        return false;
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 1 || newVersion < oldVersion) {
            throw new IllegalStateException("Unsupported database migration from " + oldVersion + " to " + newVersion);
        }
        if (oldVersion < 2) upgrade1To2(db);
        if (oldVersion < 3) upgrade2To3(db);
        if (oldVersion < 4) upgrade3To4(db);
    }

    // region Authentication & User Profile Management

    public User registerUser(String uid, String fullName, String email, String password) {
        return registerUserInternal(uid, fullName, email, password, "", "", "", false);
    }

    public User registerUser(String uid, String fullName, String email, String password,
                             String dob, String address, String nidNumber) {
        return registerUserInternal(uid, fullName, email, password, dob, address, nidNumber, true);
    }

    private User registerUserInternal(String uid, String fullName, String email, String password,
                                      String dob, String address, String nidNumber,
                                      boolean requireIdentityFields) {
        String nameErr = AuthValidator.validateName(fullName);
        if (nameErr != null) throw new IllegalArgumentException(nameErr);
        String emailErr = AuthValidator.validateEmail(email);
        if (emailErr != null) throw new IllegalArgumentException(emailErr);
        if (requireIdentityFields) {
            String dobErr = AuthValidator.validateDob(dob);
            if (dobErr != null) throw new IllegalArgumentException(dobErr);
            String addrErr = AuthValidator.validateAddress(address);
            if (addrErr != null) throw new IllegalArgumentException(addrErr);
            String nidErr = AuthValidator.validateNidNumber(nidNumber);
            if (nidErr != null) throw new IllegalArgumentException(nidErr);
        }
        String passErr = AuthValidator.validatePassword(password);
        if (passErr != null) throw new IllegalArgumentException(passErr);

        String normalizedEmail = AuthValidator.normalizeEmail(email);
        String trimmedName = fullName.trim();
        String trimmedDob = dob == null ? "" : dob.trim();
        String trimmedAddress = address == null ? "" : address.trim();
        String trimmedNid = nidNumber == null ? "" : nidNumber.trim();
        String effectiveUid = (uid == null || uid.trim().isEmpty()) ? UUID.randomUUID().toString() : uid.trim();

        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (findUserByEmailInternal(db, normalizedEmail) != null) {
                throw new IllegalArgumentException("An account with this email already exists.");
            }
            String salt = PasswordHasher.generateSalt();
            String hash = PasswordHasher.hash(password, salt);
            User user = new User(effectiveUid, trimmedName, normalizedEmail, hash, salt,
                    trimmedDob, trimmedAddress, trimmedNid);
            ContentValues v = new ContentValues();
            v.put("uid", user.uid);
            v.put("full_name", user.fullName);
            v.put("email", user.email);
            v.put("password_hash", user.passwordHash);
            v.put("password_salt", user.passwordSalt);
            v.put("dob", user.dob);
            v.put("address", user.address);
            v.put("nid_number", user.nidNumber);
            v.put("created_at", user.createdAt);
            v.put("updated_at", user.updatedAt);
            v.put("cloud_synced_at", 0);
            db.insertOrThrow("users", null, v);
            db.setTransactionSuccessful();
            return user;
        } finally {
            db.endTransaction();
        }
    }

    public User authenticateUser(String email, String password) {
        String emailErr = AuthValidator.validateEmail(email);
        if (emailErr != null) throw new IllegalArgumentException(emailErr);
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Please enter your password.");
        }
        String normalized = AuthValidator.normalizeEmail(email);
        User user = findUserByEmail(normalized);
        if (user == null || !PasswordHasher.verify(password, user.passwordSalt, user.passwordHash)) {
            throw new IllegalArgumentException("Invalid email or password.");
        }
        return user;
    }

    public User upsertFirebaseUser(String uid, String fullName, String email, String rawPassword) {
        return upsertFirebaseUser(uid, fullName, email, rawPassword, null, null, null);
    }

    public User upsertFirebaseUser(String uid, String fullName, String email, String rawPassword,
                                   String dob, String address, String nidNumber) {
        String normalized = AuthValidator.normalizeEmail(email);
        String displayName = (fullName == null || fullName.trim().isEmpty()) ? normalized : fullName.trim();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            User existingByUid = findUserByUidInternal(db, uid);
            String salt = PasswordHasher.generateSalt();
            String hash = PasswordHasher.hash(rawPassword != null && !rawPassword.isEmpty() ? rawPassword : UUID.randomUUID().toString(), salt);
            long now = System.currentTimeMillis();
            if (existingByUid != null) {
                ContentValues v = new ContentValues();
                v.put("full_name", displayName);
                v.put("email", normalized);
                putIdentityIfNonBlank(v, dob, address, nidNumber);
                if (rawPassword != null && !rawPassword.isEmpty()) {
                    v.put("password_salt", salt);
                    v.put("password_hash", hash);
                }
                v.put("updated_at", now);
                db.update("users", v, "uid=?", new String[]{uid});
                db.setTransactionSuccessful();
                return findUserByUidInternal(db, uid);
            }
            User existingByEmail = findUserByEmailInternal(db, normalized);
            if (existingByEmail != null) {
                // Rebind local records if an earlier local account matches the same verified email.
                String oldUid = existingByEmail.uid;
                if (!oldUid.equals(uid)) {
                    migrateUidReferences(db, oldUid, uid);
                }
                ContentValues v = new ContentValues();
                v.put("uid", uid);
                v.put("full_name", displayName);
                putIdentityIfNonBlank(v, dob, address, nidNumber);
                if (rawPassword != null && !rawPassword.isEmpty()) {
                    v.put("password_salt", salt);
                    v.put("password_hash", hash);
                }
                v.put("updated_at", now);
                db.update("users", v, "uid=?", new String[]{oldUid});
                db.setTransactionSuccessful();
                return findUserByUidInternal(db, uid);
            }
            ContentValues v = new ContentValues();
            v.put("uid", uid);
            v.put("full_name", displayName);
            v.put("email", normalized);
            v.put("password_hash", hash);
            v.put("password_salt", salt);
            v.put("dob", dob == null ? "" : dob.trim());
            v.put("address", address == null ? "" : address.trim());
            v.put("nid_number", nidNumber == null ? "" : nidNumber.trim());
            v.put("created_at", now);
            v.put("updated_at", now);
            v.put("cloud_synced_at", 0);
            db.insertOrThrow("users", null, v);
            db.setTransactionSuccessful();
            return findUserByUidInternal(db, uid);
        } finally {
            db.endTransaction();
        }
    }

    private static void putIdentityIfNonBlank(ContentValues v, String dob, String address, String nidNumber) {
        if (dob != null && !dob.trim().isEmpty()) v.put("dob", dob.trim());
        if (address != null && !address.trim().isEmpty()) v.put("address", address.trim());
        if (nidNumber != null && !nidNumber.trim().isEmpty()) v.put("nid_number", nidNumber.trim());
    }

    private void migrateUidReferences(SQLiteDatabase db, String oldUid, String newUid) {
        ContentValues txVals = new ContentValues();
        txVals.put("user_id", newUid);
        db.update("transactions", txVals, "user_id=?", new String[]{oldUid});
        db.update("savings_goals", txVals, "user_id=?", new String[]{oldUid});
        db.update("recurring_transactions", txVals, "user_id=?", new String[]{oldUid});
        db.execSQL("INSERT OR IGNORE INTO category_budgets (user_id, category, amount, updated_at) SELECT ?, category, amount, updated_at FROM category_budgets WHERE user_id=?", new Object[]{newUid, oldUid});
        db.delete("category_budgets", "user_id=?", new String[]{oldUid});
        db.execSQL("INSERT OR IGNORE INTO custom_categories (user_id, type, name) SELECT ?, type, name FROM custom_categories WHERE user_id=?", new Object[]{newUid, oldUid});
        db.delete("custom_categories", "user_id=?", new String[]{oldUid});
    }

    public User findUserByEmail(String email) {
        return findUserByEmailInternal(getReadableDatabase(), AuthValidator.normalizeEmail(email));
    }

    public User findUserByUid(String uid) {
        if (uid == null || uid.isEmpty()) return null;
        return findUserByUidInternal(getReadableDatabase(), uid);
    }

    public int userCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM users", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    private User findUserByEmailInternal(SQLiteDatabase db, String normalizedEmail) {
        try (Cursor c = db.rawQuery("SELECT * FROM users WHERE LOWER(email)=? LIMIT 1", new String[]{normalizedEmail})) {
            return c.moveToFirst() ? readUser(c) : null;
        }
    }

    private User findUserByUidInternal(SQLiteDatabase db, String uid) {
        try (Cursor c = db.rawQuery("SELECT * FROM users WHERE uid=? LIMIT 1", new String[]{uid})) {
            return c.moveToFirst() ? readUser(c) : null;
        }
    }

    private User readUser(Cursor c) {
        int dobIdx = c.getColumnIndex("dob");
        int addrIdx = c.getColumnIndex("address");
        int nidIdx = c.getColumnIndex("nid_number");
        User u = new User(
                c.getString(c.getColumnIndexOrThrow("uid")),
                c.getString(c.getColumnIndexOrThrow("full_name")),
                c.getString(c.getColumnIndexOrThrow("email")),
                c.getString(c.getColumnIndexOrThrow("password_hash")),
                c.getString(c.getColumnIndexOrThrow("password_salt")),
                dobIdx >= 0 ? c.getString(dobIdx) : "",
                addrIdx >= 0 ? c.getString(addrIdx) : "",
                nidIdx >= 0 ? c.getString(nidIdx) : ""
        );
        u.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        u.updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"));
        u.cloudSyncedAt = c.getLong(c.getColumnIndexOrThrow("cloud_synced_at"));
        return u;
    }

    public void updateProfileName(String uid, String fullName) {
        String err = AuthValidator.validateName(fullName);
        if (err != null) throw new IllegalArgumentException(err);
        ContentValues v = new ContentValues();
        v.put("full_name", fullName.trim());
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().update("users", v, "uid=?", new String[]{uid});
    }

    public void updateUserProfile(String uid, String fullName, String dob, String address, String nidNumber) {
        String nameErr = AuthValidator.validateName(fullName);
        if (nameErr != null) throw new IllegalArgumentException(nameErr);
        String dobErr = AuthValidator.validateDob(dob);
        if (dobErr != null) throw new IllegalArgumentException(dobErr);
        String addrErr = AuthValidator.validateAddress(address);
        if (addrErr != null) throw new IllegalArgumentException(addrErr);
        String nidErr = AuthValidator.validateNidNumber(nidNumber);
        if (nidErr != null) throw new IllegalArgumentException(nidErr);

        ContentValues v = new ContentValues();
        v.put("full_name", fullName.trim());
        v.put("dob", dob.trim());
        v.put("address", address.trim());
        v.put("nid_number", nidNumber.trim());
        v.put("updated_at", System.currentTimeMillis());
        int updated = getWritableDatabase().update("users", v, "uid=?", new String[]{uid});
        if (updated == 0) {
            throw new IllegalArgumentException("User account not found.");
        }
    }

    public User verifyIdentityForPasswordReset(String email, String dob, String address, String nidNumber) {
        String emailErr = AuthValidator.validateEmail(email);
        if (emailErr != null) throw new IllegalArgumentException(emailErr);
        String dobErr = AuthValidator.validateDob(dob);
        if (dobErr != null) throw new IllegalArgumentException(dobErr);
        String addrErr = AuthValidator.validateAddress(address);
        if (addrErr != null) throw new IllegalArgumentException(addrErr);
        String nidErr = AuthValidator.validateNidNumber(nidNumber);
        if (nidErr != null) throw new IllegalArgumentException(nidErr);

        User user = findUserByEmail(email);
        if (user == null) {
            throw new IllegalArgumentException("No account found with that email address.");
        }
        if (!user.hasIdentityDetails()) {
            throw new IllegalArgumentException("This account does not have DOB, address, and NID saved yet. Use the recovery code method.");
        }
        boolean dobMatches = dob.trim().equals(user.dob.trim());
        boolean addressMatches = AuthValidator.normalizeAddress(address).equals(AuthValidator.normalizeAddress(user.address));
        boolean nidMatches = AuthValidator.normalizeNid(nidNumber).equals(AuthValidator.normalizeNid(user.nidNumber));
        if (!dobMatches || !addressMatches || !nidMatches) {
            throw new IllegalArgumentException("Details do not match our records. Check your DOB, address, and NID number.");
        }
        return user;
    }

    public void resetPasswordWithIdentity(String email, String dob, String address, String nidNumber, String newPassword) {
        User user = verifyIdentityForPasswordReset(email, dob, address, nidNumber);
        String passErr = AuthValidator.validatePassword(newPassword);
        if (passErr != null) throw new IllegalArgumentException(passErr);

        String salt = PasswordHasher.generateSalt();
        String hash = PasswordHasher.hash(newPassword, salt);
        ContentValues v = new ContentValues();
        v.put("password_salt", salt);
        v.put("password_hash", hash);
        v.put("reset_code_hash", "");
        v.put("reset_code_expires", 0L);
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().update("users", v, "uid=?", new String[]{user.uid});
    }

    public void changePassword(String uid, String currentPassword, String newPassword) {
        User user = findUserByUid(uid);
        if (user == null) throw new IllegalArgumentException("User account not found.");
        if (!PasswordHasher.verify(currentPassword, user.passwordSalt, user.passwordHash)) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }
        String err = AuthValidator.validatePassword(newPassword);
        if (err != null) throw new IllegalArgumentException(err);
        String salt = PasswordHasher.generateSalt();
        String hash = PasswordHasher.hash(newPassword, salt);
        ContentValues v = new ContentValues();
        v.put("password_salt", salt);
        v.put("password_hash", hash);
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().update("users", v, "uid=?", new String[]{uid});
    }

    public String createPasswordResetCode(String email) {
        String emailErr = AuthValidator.validateEmail(email);
        if (emailErr != null) throw new IllegalArgumentException(emailErr);
        String normalized = AuthValidator.normalizeEmail(email);
        User user = findUserByEmail(normalized);
        if (user == null) throw new IllegalArgumentException("No account found with that email address.");
        int number = 100000 + new SecureRandom().nextInt(900000);
        String code = String.valueOf(number);
        ContentValues v = new ContentValues();
        v.put("reset_code_hash", PasswordHasher.sha256(normalized + ":" + code));
        v.put("reset_code_expires", System.currentTimeMillis() + 10 * 60 * 1000L);
        getWritableDatabase().update("users", v, "uid=?", new String[]{user.uid});
        return code;
    }

    public void resetPasswordWithCode(String email, String code, String newPassword) {
        String emailErr = AuthValidator.validateEmail(email);
        if (emailErr != null) throw new IllegalArgumentException(emailErr);
        if (code == null || code.trim().length() != 6) {
            throw new IllegalArgumentException("Enter the 6-digit recovery code.");
        }
        String passErr = AuthValidator.validatePassword(newPassword);
        if (passErr != null) throw new IllegalArgumentException(passErr);

        String normalized = AuthValidator.normalizeEmail(email);
        SQLiteDatabase db = getWritableDatabase();
        try (Cursor c = db.rawQuery("SELECT uid, reset_code_hash, reset_code_expires FROM users WHERE LOWER(email)=? LIMIT 1", new String[]{normalized})) {
            if (!c.moveToFirst()) throw new IllegalArgumentException("No account found with that email address.");
            String uid = c.getString(0);
            String expectedHash = c.getString(1);
            long expires = c.getLong(2);
            if (expectedHash.isEmpty() || System.currentTimeMillis() > expires) {
                throw new IllegalArgumentException("Recovery code has expired. Request a new one.");
            }
            String actualHash = PasswordHasher.sha256(normalized + ":" + code.trim());
            if (!expectedHash.equals(actualHash)) {
                throw new IllegalArgumentException("Invalid recovery code.");
            }
            String salt = PasswordHasher.generateSalt();
            String hash = PasswordHasher.hash(newPassword, salt);
            ContentValues v = new ContentValues();
            v.put("password_salt", salt);
            v.put("password_hash", hash);
            v.put("reset_code_hash", "");
            v.put("reset_code_expires", 0L);
            v.put("updated_at", System.currentTimeMillis());
            db.update("users", v, "uid=?", new String[]{uid});
        }
    }

    // endregion

    // region Legacy Data Migration (v1 / v2 -> user-scoped v3)

    public int legacyRecordCount() {
        return recordCountForUser(LEGACY_USER_ID);
    }

    public int legacyTransactionCount() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM transactions WHERE user_id=?",
                new String[]{LEGACY_USER_ID})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public int recordCountForUser(String uid) {
        if (uid == null || uid.trim().isEmpty()) return 0;
        SQLiteDatabase db = getReadableDatabase();
        int count = 0;
        String[] tables = {"transactions", "savings_goals", "category_budgets", "custom_categories", "recurring_transactions"};
        for (String table : tables) {
            try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + table + " WHERE user_id=?", new String[]{uid})) {
                if (c.moveToFirst()) count += c.getInt(0);
            }
        }
        return count;
    }

    public void claimLegacyDataForUser(String uid) {
        if (uid == null || uid.trim().isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            migrateUidReferences(db, LEGACY_USER_ID, uid);
            ensureRemoteIds(db, uid);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        UserPreferences.migrateLegacyPrefsToUser(appContext, uid);
        ProfilePhoto.migrateLegacyPhotoIfMissing(appContext, uid);
    }

    private void ensureRemoteIds(SQLiteDatabase db, String uid) {
        for (String table : new String[]{"transactions", "savings_goals"}) {
            try (Cursor c = db.rawQuery(
                    "SELECT id FROM " + table + " WHERE user_id=? AND (remote_id IS NULL OR remote_id='')",
                    new String[]{uid})) {
                while (c.moveToNext()) {
                    ContentValues v = new ContentValues();
                    v.put("remote_id", UUID.randomUUID().toString());
                    db.update(table, v, "id=?", new String[]{String.valueOf(c.getLong(0))});
                }
            }
        }
    }

    public void migrateGuestDataToUser(String targetUid) {
        if (targetUid == null || targetUid.trim().isEmpty() || SessionManager.GUEST_UID.equals(targetUid)) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            migrateUidReferences(db, SessionManager.GUEST_UID, targetUid);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        UserPreferences.migrateUserPrefs(appContext, SessionManager.GUEST_UID, targetUid);
        ProfilePhoto.migratePhotoBetweenUsers(appContext, SessionManager.GUEST_UID, targetUid);
    }

    // endregion

    // region Transactions

    private Transaction read(Cursor c) {
        Transaction t = new Transaction(
                c.getString(c.getColumnIndexOrThrow("type")),
                c.getLong(c.getColumnIndexOrThrow("amount")),
                c.getString(c.getColumnIndexOrThrow("category")),
                c.getString(c.getColumnIndexOrThrow("description")),
                c.getString(c.getColumnIndexOrThrow("transaction_date"))
        );
        t.id = c.getLong(c.getColumnIndexOrThrow("id"));
        t.userId = c.getString(c.getColumnIndexOrThrow("user_id"));
        t.notes = c.getString(c.getColumnIndexOrThrow("notes"));
        t.paymentMethod = c.getString(c.getColumnIndexOrThrow("payment_method"));
        t.remoteId = c.getString(c.getColumnIndexOrThrow("remote_id"));
        t.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        t.updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"));
        return t;
    }

    public List<Transaction> all() {
        String uid = activeUserId();
        List<Transaction> list = new ArrayList<>();
        if (uid.isEmpty()) return list;
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM transactions WHERE user_id=? ORDER BY transaction_date DESC, created_at DESC, id DESC",
                new String[]{uid})) {
            while (c.moveToNext()) list.add(read(c));
        }
        return list;
    }

    public Transaction byId(long id) {
        String uid = activeUserId();
        if (uid.isEmpty()) return null;
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM transactions WHERE id=? AND user_id=? LIMIT 1",
                new String[]{String.valueOf(id), uid})) {
            return c.moveToFirst() ? read(c) : null;
        }
    }

    private long balanceExcept(SQLiteDatabase db, String uid, long excluded) {
        long credit = 0, debit = 0;
        try (Cursor c = db.rawQuery(
                "SELECT type, amount FROM transactions WHERE user_id=? AND id != ?",
                new String[]{uid, String.valueOf(excluded)})) {
            while (c.moveToNext()) {
                if ("CREDIT".equals(c.getString(0))) credit = Math.addExact(credit, c.getLong(1));
                else debit = Math.addExact(debit, c.getLong(1));
            }
        }
        return Math.subtractExact(credit, debit);
    }

    public long balance() {
        String uid = activeUserId();
        if (uid.isEmpty()) return 0L;
        return balanceExcept(getReadableDatabase(), uid, -1);
    }

    public void save(Transaction t) {
        String uid = requireUserId();
        if (t == null || t.amount <= 0 || t.amount > 999999999999L
                || (!"CREDIT".equals(t.type) && !"DEBIT".equals(t.type))
                || t.category == null || t.category.trim().isEmpty()
                || t.description == null || t.date == null || t.date.isEmpty()) {
            throw new IllegalArgumentException("Please check all transaction fields.");
        }
        String notesVal = t.notes == null ? "" : t.notes.trim();
        String methodVal = (t.paymentMethod == null || t.paymentMethod.trim().isEmpty()) ? "Unspecified" : t.paymentMethod.trim();
        long now = System.currentTimeMillis();

        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (t.id != 0 && !exists(db, t.id, uid)) {
                throw new IllegalArgumentException("Transaction no longer exists.");
            }
            long available = balanceExcept(db, uid, t.id == 0 ? -1 : t.id);
            long result = "CREDIT".equals(t.type) ? Math.addExact(available, t.amount) : Math.subtractExact(available, t.amount);
            if (result < 0) {
                throw new IllegalArgumentException("Insufficient Balance! You only have " + Money.format(Math.max(0, available)) + " available.");
            }
            if (t.id == 0) {
                try (Cursor c = db.rawQuery(
                        "SELECT id FROM transactions WHERE user_id=? AND type=? AND amount=? AND category=? AND description=? AND notes=? AND transaction_date=? AND created_at >= ? LIMIT 1",
                        new String[]{uid, t.type, String.valueOf(t.amount), t.category.trim(), t.description.trim(), notesVal, t.date, String.valueOf(now - 10000)})) {
                    if (c.moveToFirst()) {
                        throw new IllegalArgumentException("This transaction was just saved. Please avoid duplicates.");
                    }
                }
            }
            ContentValues v = new ContentValues();
            v.put("user_id", uid);
            v.put("type", t.type);
            v.put("amount", t.amount);
            v.put("category", t.category.trim());
            v.put("description", t.description.trim());
            v.put("notes", notesVal);
            v.put("transaction_date", t.date);
            v.put("payment_method", methodVal);
            v.put("remote_id", (t.remoteId == null || t.remoteId.isEmpty()) ? UUID.randomUUID().toString() : t.remoteId);
            v.put("updated_at", now);
            if (t.id == 0) {
                if (t.createdAt <= 0) t.createdAt = now;
                v.put("created_at", t.createdAt);
                t.id = db.insertOrThrow("transactions", null, v);
            } else {
                db.update("transactions", v, "id=? AND user_id=?", new String[]{String.valueOf(t.id), uid});
            }
            t.userId = uid;
            t.updatedAt = now;
            db.setTransactionSuccessful();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("The total exceeds the supported amount.");
        } finally {
            db.endTransaction();
        }
    }

    /**
     * Used during cloud sync or backup restore: inserts/updates deduplicated by remoteId or exact signature,
     * keeping existing local history intact and preventing negative balance.
     */
    public boolean importTransactionIdempotent(Transaction t) {
        String uid = requireUserId();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (t.remoteId != null && !t.remoteId.isEmpty()) {
                try (Cursor c = db.rawQuery("SELECT id, updated_at FROM transactions WHERE user_id=? AND remote_id=? LIMIT 1",
                        new String[]{uid, t.remoteId})) {
                    if (c.moveToFirst()) {
                        long existingId = c.getLong(0);
                        long existingUpdated = c.getLong(1);
                        if (t.updatedAt > existingUpdated) {
                            t.id = existingId;
                            long avail = balanceExcept(db, uid, existingId);
                            long next = "CREDIT".equals(t.type) ? avail + t.amount : avail - t.amount;
                            if (next < 0) return false;
                            ContentValues upd = transactionValues(uid, t);
                            db.update("transactions", upd, "id=? AND user_id=?", new String[]{String.valueOf(existingId), uid});
                            db.setTransactionSuccessful();
                            return true;
                        }
                        return false;
                    }
                }
            }
            try (Cursor c = db.rawQuery(
                    "SELECT id FROM transactions WHERE user_id=? AND type=? AND amount=? AND category=? AND description=? AND transaction_date=? AND created_at=? LIMIT 1",
                    new String[]{uid, t.type, String.valueOf(t.amount), t.category, t.description, t.date, String.valueOf(t.createdAt)})) {
                if (c.moveToFirst()) return false;
            }
            long avail = balanceExcept(db, uid, -1);
            long next = "CREDIT".equals(t.type) ? Math.addExact(avail, t.amount) : Math.subtractExact(avail, t.amount);
            if (next < 0) return false;
            ContentValues v = transactionValues(uid, t);
            v.put("created_at", t.createdAt > 0 ? t.createdAt : System.currentTimeMillis());
            db.insertOrThrow("transactions", null, v);
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    private ContentValues transactionValues(String uid, Transaction t) {
        ContentValues v = new ContentValues();
        v.put("user_id", uid);
        v.put("type", t.type);
        v.put("amount", t.amount);
        v.put("category", t.category);
        v.put("description", t.description == null ? "" : t.description);
        v.put("notes", t.notes == null ? "" : t.notes);
        v.put("transaction_date", t.date);
        v.put("payment_method", (t.paymentMethod == null || t.paymentMethod.isEmpty()) ? "Unspecified" : t.paymentMethod);
        v.put("remote_id", (t.remoteId == null || t.remoteId.isEmpty()) ? UUID.randomUUID().toString() : t.remoteId);
        v.put("updated_at", t.updatedAt > 0 ? t.updatedAt : System.currentTimeMillis());
        return v;
    }

    private boolean exists(SQLiteDatabase db, long id, String uid) {
        try (Cursor c = db.rawQuery("SELECT id FROM transactions WHERE id=? AND user_id=?", new String[]{String.valueOf(id), uid})) {
            return c.moveToFirst();
        }
    }

    public void delete(long id) {
        String uid = requireUserId();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (!exists(db, id, uid)) {
                throw new IllegalArgumentException("Transaction not found.");
            }
            if (balanceExcept(db, uid, id) < 0) {
                throw new IllegalArgumentException("Deleting this transaction would make your balance negative.");
            }
            db.delete("transactions", "id=? AND user_id=?", new String[]{String.valueOf(id), uid});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // endregion

    // region Savings Goals

    public void saveGoal(long id, String name, long target, long saved, String date) {
        String uid = requireUserId();
        if (name == null || name.trim().isEmpty() || target <= 0 || saved < 0 || date == null || date.trim().isEmpty()) {
            throw new IllegalArgumentException("Check goal details.");
        }
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("user_id", uid);
        v.put("name", name.trim());
        v.put("target", target);
        v.put("saved", saved);
        v.put("target_date", date.trim());
        v.put("updated_at", now);
        if (id == 0) {
            v.put("remote_id", UUID.randomUUID().toString());
            getWritableDatabase().insertOrThrow("savings_goals", null, v);
        } else {
            getWritableDatabase().update("savings_goals", v, "id=? AND user_id=?", new String[]{String.valueOf(id), uid});
        }
    }

    public void addSavingsToGoal(long id, long delta) {
        if (delta <= 0) throw new IllegalArgumentException("Enter a positive amount to add.");
        String uid = requireUserId();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try (Cursor c = db.rawQuery("SELECT saved FROM savings_goals WHERE id=? AND user_id=?", new String[]{String.valueOf(id), uid})) {
            if (!c.moveToFirst()) throw new IllegalArgumentException("Goal not found.");
            long updated = Math.addExact(c.getLong(0), delta);
            ContentValues v = new ContentValues();
            v.put("saved", updated);
            v.put("updated_at", System.currentTimeMillis());
            db.update("savings_goals", v, "id=? AND user_id=?", new String[]{String.valueOf(id), uid});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void deleteGoal(long id) {
        String uid = requireUserId();
        getWritableDatabase().delete("savings_goals", "id=? AND user_id=?", new String[]{String.valueOf(id), uid});
    }

    public Cursor goals() {
        String uid = activeUserId();
        return getReadableDatabase().rawQuery(
                "SELECT id, name, target, saved, target_date, remote_id, updated_at FROM savings_goals WHERE user_id=? ORDER BY target_date",
                new String[]{uid});
    }

    public List<SavingsGoal> allGoals() {
        List<SavingsGoal> list = new ArrayList<>();
        try (Cursor c = goals()) {
            while (c.moveToNext()) {
                SavingsGoal g = new SavingsGoal(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getString(4));
                g.userId = activeUserId();
                g.updatedAt = c.getLong(6);
                list.add(g);
            }
        }
        return list;
    }

    // endregion

    // region Category Budgets & Custom Categories

    public void categoryBudget(String category, long amount) {
        String uid = requireUserId();
        if (category == null || category.trim().isEmpty() || amount <= 0) {
            throw new IllegalArgumentException("Enter a valid category and positive budget amount.");
        }
        ContentValues v = new ContentValues();
        v.put("user_id", uid);
        v.put("category", category.trim());
        v.put("amount", amount);
        v.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("category_budgets", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void deleteCategoryBudget(String category) {
        String uid = requireUserId();
        getWritableDatabase().delete("category_budgets", "user_id=? AND category=?", new String[]{uid, category});
    }

    public Cursor categoryBudgets() {
        String uid = activeUserId();
        return getReadableDatabase().rawQuery(
                "SELECT category, amount FROM category_budgets WHERE user_id=? ORDER BY category",
                new String[]{uid});
    }

    public List<CategoryBudget> allCategoryBudgets() {
        List<CategoryBudget> list = new ArrayList<>();
        try (Cursor c = categoryBudgets()) {
            while (c.moveToNext()) {
                CategoryBudget cb = new CategoryBudget(c.getString(0), c.getLong(1));
                cb.userId = activeUserId();
                list.add(cb);
            }
        }
        return list;
    }

    public void addCategory(String type, String name) {
        String uid = requireUserId();
        if ((!"CREDIT".equals(type) && !"DEBIT".equals(type)) || name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter a valid category name.");
        }
        ContentValues v = new ContentValues();
        v.put("user_id", uid);
        v.put("type", type);
        v.put("name", name.trim());
        getWritableDatabase().insertWithOnConflict("custom_categories", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public void deleteCustomCategory(String type, String name) {
        String uid = requireUserId();
        getWritableDatabase().delete("custom_categories", "user_id=? AND type=? AND name=?", new String[]{uid, type, name});
    }

    public List<String> customCategories(String type) {
        String uid = activeUserId();
        List<String> list = new ArrayList<>();
        if (uid.isEmpty()) return list;
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT name FROM custom_categories WHERE user_id=? AND type=? ORDER BY name",
                new String[]{uid, type})) {
            while (c.moveToNext()) list.add(c.getString(0));
        }
        return list;
    }

    public List<String> categories(String type) {
        List<String> result = new ArrayList<>(Arrays.asList("CREDIT".equals(type) ? Categories.CREDIT : Categories.DEBIT));
        for (String custom : customCategories(type)) {
            if (!result.contains(custom)) result.add(custom);
        }
        return result;
    }

    // endregion

    // region Recurring Transactions

    public long saveRecurring(RecurringTransaction r) {
        String uid = requireUserId();
        if (r == null || r.amount <= 0 || (!"CREDIT".equals(r.type) && !"DEBIT".equals(r.type))
                || r.category == null || r.category.trim().isEmpty()
                || r.nextRunDate == null || r.nextRunDate.trim().isEmpty()) {
            throw new IllegalArgumentException("Please check recurring transaction fields.");
        }
        ContentValues v = new ContentValues();
        v.put("user_id", uid);
        v.put("type", r.type);
        v.put("amount", r.amount);
        v.put("category", r.category.trim());
        v.put("description", r.description == null ? "" : r.description.trim());
        v.put("notes", r.notes == null ? "" : r.notes.trim());
        v.put("payment_method", (r.paymentMethod == null || r.paymentMethod.isEmpty()) ? "Unspecified" : r.paymentMethod);
        v.put("frequency", r.frequency);
        v.put("next_run_date", r.nextRunDate.trim());
        v.put("last_run_date", r.lastRunDate == null ? "" : r.lastRunDate);
        v.put("active", r.active ? 1 : 0);
        if (r.id == 0) {
            v.put("created_at", r.createdAt > 0 ? r.createdAt : System.currentTimeMillis());
            r.id = getWritableDatabase().insertOrThrow("recurring_transactions", null, v);
        } else {
            getWritableDatabase().update("recurring_transactions", v, "id=? AND user_id=?", new String[]{String.valueOf(r.id), uid});
        }
        return r.id;
    }

    public List<RecurringTransaction> allRecurring() {
        String uid = activeUserId();
        List<RecurringTransaction> list = new ArrayList<>();
        if (uid.isEmpty()) return list;
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM recurring_transactions WHERE user_id=? ORDER BY active DESC, next_run_date ASC",
                new String[]{uid})) {
            while (c.moveToNext()) {
                RecurringTransaction r = new RecurringTransaction(
                        c.getString(c.getColumnIndexOrThrow("type")),
                        c.getLong(c.getColumnIndexOrThrow("amount")),
                        c.getString(c.getColumnIndexOrThrow("category")),
                        c.getString(c.getColumnIndexOrThrow("description")),
                        c.getString(c.getColumnIndexOrThrow("payment_method")),
                        c.getString(c.getColumnIndexOrThrow("frequency")),
                        c.getString(c.getColumnIndexOrThrow("next_run_date"))
                );
                r.id = c.getLong(c.getColumnIndexOrThrow("id"));
                r.userId = uid;
                r.notes = c.getString(c.getColumnIndexOrThrow("notes"));
                r.lastRunDate = c.getString(c.getColumnIndexOrThrow("last_run_date"));
                r.active = c.getInt(c.getColumnIndexOrThrow("active")) == 1;
                r.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
                list.add(r);
            }
        }
        return list;
    }

    public void setRecurringActive(long id, boolean active) {
        String uid = requireUserId();
        ContentValues v = new ContentValues();
        v.put("active", active ? 1 : 0);
        getWritableDatabase().update("recurring_transactions", v, "id=? AND user_id=?", new String[]{String.valueOf(id), uid});
    }

    public void updateRecurringRunDates(long id, String lastRunDate, String nextRunDate) {
        String uid = requireUserId();
        ContentValues v = new ContentValues();
        v.put("last_run_date", lastRunDate);
        v.put("next_run_date", nextRunDate);
        getWritableDatabase().update("recurring_transactions", v, "id=? AND user_id=?", new String[]{String.valueOf(id), uid});
    }

    public void deleteRecurring(long id) {
        String uid = requireUserId();
        getWritableDatabase().delete("recurring_transactions", "id=? AND user_id=?", new String[]{String.valueOf(id), uid});
    }

    // endregion
}
