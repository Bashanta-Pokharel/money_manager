package com.example.moneymanager;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

public class MoneyDatabase extends SQLiteOpenHelper {
    public MoneyDatabase(Context context) { this(context, "money_manager.db"); }
    MoneyDatabase(Context context, String name) { super(context, name, null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL CHECK(type IN ('CREDIT','DEBIT')), amount INTEGER NOT NULL CHECK(amount > 0), category TEXT NOT NULL, description TEXT NOT NULL, transaction_date TEXT NOT NULL, created_at INTEGER NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("No migration defined for this database version.");
    }
    private Transaction read(Cursor c) {
        Transaction t = new Transaction(c.getString(c.getColumnIndexOrThrow("type")),
                c.getLong(c.getColumnIndexOrThrow("amount")), c.getString(c.getColumnIndexOrThrow("category")),
                c.getString(c.getColumnIndexOrThrow("description")), c.getString(c.getColumnIndexOrThrow("transaction_date")));
        t.id = c.getLong(c.getColumnIndexOrThrow("id"));
        t.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        return t;
    }
    public List<Transaction> all() {
        List<Transaction> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM transactions ORDER BY transaction_date DESC, created_at DESC, id DESC", null)) {
            while (c.moveToNext()) list.add(read(c));
        }
        return list;
    }
    private long balanceExcept(SQLiteDatabase db, long excluded) {
        // Sum credits and debits separately to avoid depending on row order.
        long credit = 0, debit = 0;
        try (Cursor c = db.rawQuery("SELECT type, amount FROM transactions WHERE id != ?", new String[]{String.valueOf(excluded)})) {
            while (c.moveToNext()) {
                if ("CREDIT".equals(c.getString(0))) credit = Math.addExact(credit, c.getLong(1));
                else debit = Math.addExact(debit, c.getLong(1));
            }
        }
        return Math.subtractExact(credit, debit);
    }
    public long balance() { return balanceExcept(getReadableDatabase(), -1); }

    public void save(Transaction t) {
        if (t.amount <= 0 || t.amount > 999999999999L || (!"CREDIT".equals(t.type) && !"DEBIT".equals(t.type))
                || t.category == null || t.category.trim().isEmpty() || t.description == null || t.date == null || t.date.isEmpty())
            throw new IllegalArgumentException("Please check all transaction fields.");
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (t.id != 0 && !exists(db, t.id)) throw new IllegalArgumentException("Transaction no longer exists.");
            long available = balanceExcept(db, t.id == 0 ? -1 : t.id);
            long result = "CREDIT".equals(t.type) ? Math.addExact(available, t.amount) : Math.subtractExact(available, t.amount);
            if (result < 0) throw new IllegalArgumentException("Insufficient Balance! You only have " + Money.format(Math.max(0, available)) + " available.");
            if (t.id == 0) {
                try (Cursor c = db.rawQuery("SELECT id FROM transactions WHERE type=? AND amount=? AND category=? AND description=? AND transaction_date=? AND created_at >= ? LIMIT 1",
                        new String[]{t.type, String.valueOf(t.amount), t.category, t.description, t.date, String.valueOf(System.currentTimeMillis() - 10000)})) {
                    if (c.moveToFirst()) throw new IllegalArgumentException("This transaction was just saved. Please avoid duplicates.");
                }
            }
            ContentValues v = new ContentValues();
            v.put("type", t.type); v.put("amount", t.amount); v.put("category", t.category);
            v.put("description", t.description); v.put("transaction_date", t.date);
            if (t.id == 0) {
                v.put("created_at", t.createdAt);
                db.insertOrThrow("transactions", null, v);
            } else db.update("transactions", v, "id=?", new String[]{String.valueOf(t.id)});
            db.setTransactionSuccessful();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("The total exceeds the supported amount.");
        } finally { db.endTransaction(); }
    }
    private boolean exists(SQLiteDatabase db, long id) {
        try (Cursor c = db.rawQuery("SELECT id FROM transactions WHERE id=?", new String[]{String.valueOf(id)})) { return c.moveToFirst(); }
    }
    public void delete(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (balanceExcept(db, id) < 0) throw new IllegalArgumentException("Deleting this transaction would make your balance negative.");
            db.delete("transactions", "id=?", new String[]{String.valueOf(id)});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
}
