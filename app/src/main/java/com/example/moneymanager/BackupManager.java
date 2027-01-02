package com.example.moneymanager;

import android.content.Context;
import android.net.Uri;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Exports and restores a user's complete financial ledger as portable JSON without exposing credentials.
 */
public final class BackupManager {
    public static final class RestoreResult {
        public int importedTransactions;
        public int skippedTransactions;
        public int importedGoals;
        public int importedCategoryBudgets;
    }

    private BackupManager() {}

    public static void exportToUri(Context context, Uri uri, MoneyDatabase db) throws IOException {
        String json = serializeToJson(context, db);
        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IOException("Unable to open backup destination.");
            OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
            writer.write(json);
            writer.flush();
        }
    }

    public static RestoreResult restoreFromUri(Context context, Uri uri, MoneyDatabase db) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Unable to read backup file.");
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return restoreFromJson(context, db, sb.toString());
    }

    public static String serializeToJson(Context context, MoneyDatabase db) throws IOException {
        try {
            JSONObject root = new JSONObject();
            root.put("schema", 3);
            root.put("exportedAt", System.currentTimeMillis());

            JSONObject prefs = new JSONObject();
            prefs.put("currency", UserPreferences.currency(context));
            prefs.put("budgetMode", UserPreferences.budgetMode(context));
            prefs.put("budgetPercent", UserPreferences.budgetPercent(context));
            prefs.put("budgetLimit", UserPreferences.budgetLimit(context));
            prefs.put("budgetWarning", UserPreferences.budgetWarning(context));
            root.put("preferences", prefs);

            JSONArray txArray = new JSONArray();
            for (Transaction t : db.all()) {
                JSONObject o = new JSONObject();
                o.put("type", t.type);
                o.put("amount", t.amount);
                o.put("category", t.category);
                o.put("description", t.description);
                o.put("notes", t.notes);
                o.put("date", t.date);
                o.put("paymentMethod", t.paymentMethod);
                o.put("createdAt", t.createdAt);
                o.put("updatedAt", t.updatedAt);
                o.put("remoteId", t.remoteId);
                txArray.put(o);
            }
            root.put("transactions", txArray);

            JSONArray goalsArray = new JSONArray();
            for (SavingsGoal g : db.allGoals()) {
                JSONObject o = new JSONObject();
                o.put("name", g.name);
                o.put("target", g.target);
                o.put("saved", g.saved);
                o.put("targetDate", g.targetDate);
                goalsArray.put(o);
            }
            root.put("goals", goalsArray);

            JSONArray cbArray = new JSONArray();
            for (CategoryBudget cb : db.allCategoryBudgets()) {
                JSONObject o = new JSONObject();
                o.put("category", cb.category);
                o.put("amount", cb.amount);
                cbArray.put(o);
            }
            root.put("categoryBudgets", cbArray);

            JSONArray catArray = new JSONArray();
            for (String type : new String[]{"CREDIT", "DEBIT"}) {
                for (String c : db.customCategories(type)) {
                    JSONObject o = new JSONObject();
                    o.put("type", type);
                    o.put("name", c);
                    catArray.put(o);
                }
            }
            root.put("customCategories", catArray);

            JSONArray recArray = new JSONArray();
            for (RecurringTransaction r : db.allRecurring()) {
                JSONObject o = new JSONObject();
                o.put("type", r.type);
                o.put("amount", r.amount);
                o.put("category", r.category);
                o.put("description", r.description);
                o.put("notes", r.notes);
                o.put("paymentMethod", r.paymentMethod);
                o.put("frequency", r.frequency);
                o.put("nextRunDate", r.nextRunDate);
                o.put("lastRunDate", r.lastRunDate);
                o.put("active", r.active);
                recArray.put(o);
            }
            root.put("recurring", recArray);

            return root.toString(2);
        } catch (JSONException e) {
            throw new IOException("Failed to create backup.", e);
        }
    }

    public static RestoreResult restoreFromJson(Context context, MoneyDatabase db, String json) throws IOException {
        try {
            JSONObject root = new JSONObject(json);
            RestoreResult result = new RestoreResult();

            JSONArray catArray = root.optJSONArray("customCategories");
            if (catArray != null) {
                for (int i = 0; i < catArray.length(); i++) {
                    JSONObject o = catArray.getJSONObject(i);
                    db.addCategory(o.getString("type"), o.getString("name"));
                }
            }

            JSONArray cbArray = root.optJSONArray("categoryBudgets");
            if (cbArray != null) {
                for (int i = 0; i < cbArray.length(); i++) {
                    JSONObject o = cbArray.getJSONObject(i);
                    db.categoryBudget(o.getString("category"), o.getLong("amount"));
                    result.importedCategoryBudgets++;
                }
            }

            JSONArray goalsArray = root.optJSONArray("goals");
            if (goalsArray != null) {
                List<SavingsGoal> existing = db.allGoals();
                for (int i = 0; i < goalsArray.length(); i++) {
                    JSONObject o = goalsArray.getJSONObject(i);
                    String name = o.getString("name");
                    long target = o.getLong("target");
                    long saved = o.getLong("saved");
                    String targetDate = o.getString("targetDate");
                    boolean dup = false;
                    for (SavingsGoal eg : existing) {
                        if (eg.name.equals(name) && eg.target == target && eg.targetDate.equals(targetDate)) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) {
                        db.saveGoal(0, name, target, saved, targetDate);
                        result.importedGoals++;
                    }
                }
            }

            JSONArray txArray = root.optJSONArray("transactions");
            if (txArray != null) {
                List<Transaction> parsed = new ArrayList<>();
                for (int i = 0; i < txArray.length(); i++) {
                    JSONObject o = txArray.getJSONObject(i);
                    Transaction t = new Transaction(
                            o.getString("type"),
                            o.getLong("amount"),
                            o.getString("category"),
                            o.optString("description", ""),
                            o.getString("date")
                    );
                    t.notes = o.optString("notes", "");
                    t.paymentMethod = o.optString("paymentMethod", "Unspecified");
                    t.createdAt = o.optLong("createdAt", System.currentTimeMillis());
                    t.updatedAt = o.optLong("updatedAt", t.createdAt);
                    t.remoteId = o.optString("remoteId", "");
                    parsed.add(t);
                }
                // Import credits before debits so restored history never fails intermediate balance checks.
                parsed.sort(Comparator.comparing((Transaction t) -> "CREDIT".equals(t.type) ? 0 : 1)
                        .thenComparing(t -> t.date));
                for (Transaction t : parsed) {
                    if (db.importTransactionIdempotent(t)) result.importedTransactions++;
                    else result.skippedTransactions++;
                }
            }

            JSONArray recArray = root.optJSONArray("recurring");
            if (recArray != null) {
                List<RecurringTransaction> existingRec = db.allRecurring();
                for (int i = 0; i < recArray.length(); i++) {
                    JSONObject o = recArray.getJSONObject(i);
                    RecurringTransaction r = new RecurringTransaction(
                            o.getString("type"),
                            o.getLong("amount"),
                            o.getString("category"),
                            o.optString("description", ""),
                            o.optString("paymentMethod", "Unspecified"),
                            o.optString("frequency", RecurringTransaction.FREQ_MONTHLY),
                            o.getString("nextRunDate")
                    );
                    r.notes = o.optString("notes", "");
                    r.lastRunDate = o.optString("lastRunDate", "");
                    r.active = o.optBoolean("active", true);
                    boolean dup = false;
                    for (RecurringTransaction er : existingRec) {
                        if (er.type.equals(r.type) && er.amount == r.amount && er.category.equals(r.category)
                                && er.frequency.equals(r.frequency) && er.nextRunDate.equals(r.nextRunDate)) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) db.saveRecurring(r);
                }
            }

            JSONObject prefs = root.optJSONObject("preferences");
            if (prefs != null) {
                UserPreferences.setCurrency(context, prefs.optString("currency", "NPR"));
                String mode = prefs.optString("budgetMode", "off");
                if ("off".equals(mode)) UserPreferences.turnOffBudget(context);
                else UserPreferences.saveBudget(context, mode, prefs.optInt("budgetPercent", 80),
                        prefs.optLong("budgetLimit", 0), prefs.optInt("budgetWarning", 80));
            }

            return result;
        } catch (JSONException e) {
            throw new IOException("Invalid backup file format.", e);
        }
    }
}
