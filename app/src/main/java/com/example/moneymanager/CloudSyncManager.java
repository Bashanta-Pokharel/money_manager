package com.example.moneymanager;

import android.content.Context;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bidirectional Cloud Firestore synchronization scoped strictly by authenticated user UID.
 */
public final class CloudSyncManager {
    public interface SyncCallback {
        void onComplete(boolean success, String message);
    }

    private CloudSyncManager() {}

    public static void syncNow(Context context, MoneyDatabase db, SyncCallback callback) {
        if (!FirebaseBridge.isConfigured(context)) {
            callback.onComplete(false, "Firebase is not configured yet. Using encrypted local storage.");
            return;
        }
        FirebaseAuth auth = FirebaseBridge.auth(context);
        FirebaseFirestore fs = FirebaseBridge.firestore(context);
        if (auth == null || fs == null || auth.getCurrentUser() == null) {
            callback.onComplete(false, "Sign in with your cloud account to synchronize.");
            return;
        }
        FirebaseUser fbUser = auth.getCurrentUser();
        String uid = fbUser.getUid();

        // 1. Push local profile & preferences
        User localUser = db.findUserByUid(uid);
        Map<String, Object> profileDoc = new HashMap<>();
        profileDoc.put("fullName", SessionManager.getCurrentUserName(context));
        profileDoc.put("email", SessionManager.getCurrentUserEmail(context));
        if (localUser != null) {
            if (!localUser.dob.isEmpty()) profileDoc.put("dob", localUser.dob);
            if (!localUser.address.isEmpty()) profileDoc.put("address", localUser.address);
            if (!localUser.nidNumber.isEmpty()) profileDoc.put("nidNumber", localUser.nidNumber);
        }
        profileDoc.put("currency", UserPreferences.currency(context));
        profileDoc.put("budgetMode", UserPreferences.budgetMode(context));
        profileDoc.put("budgetPercent", UserPreferences.budgetPercent(context));
        profileDoc.put("budgetLimit", UserPreferences.budgetLimit(context));
        profileDoc.put("budgetWarning", UserPreferences.budgetWarning(context));
        profileDoc.put("updatedAt", System.currentTimeMillis());

        fs.collection("users").document(uid).set(profileDoc, SetOptions.merge())
                .addOnSuccessListener(unused -> pushAndPullCollections(context, fs, uid, db, callback))
                .addOnFailureListener(e -> callback.onComplete(false, "Cloud sync failed. Check your connection."));
    }

    private static void pushAndPullCollections(
            Context context,
            FirebaseFirestore fs,
            String uid,
            MoneyDatabase db,
            SyncCallback callback) {
        List<Transaction> localTx = db.all();
        for (Transaction t : localTx) {
            String remoteId = (t.remoteId == null || t.remoteId.isEmpty())
                    ? "tx_" + t.id + "_" + t.createdAt
                    : t.remoteId;
            Map<String, Object> map = new HashMap<>();
            map.put("type", t.type);
            map.put("amount", t.amount);
            map.put("category", t.category);
            map.put("description", t.description);
            map.put("notes", t.notes);
            map.put("date", t.date);
            map.put("paymentMethod", t.paymentMethod);
            map.put("createdAt", t.createdAt);
            map.put("updatedAt", t.updatedAt);
            fs.collection("users").document(uid).collection("transactions")
                    .document(t.remoteId).set(map, SetOptions.merge());
        }

        for (SavingsGoal g : db.allGoals()) {
            String docId = "goal_" + Math.abs((g.name + "_" + g.targetDate).hashCode());
            Map<String, Object> map = new HashMap<>();
            map.put("name", g.name);
            map.put("target", g.target);
            map.put("saved", g.saved);
            map.put("targetDate", g.targetDate);
            map.put("updatedAt", g.updatedAt);
            fs.collection("users").document(uid).collection("savings_goals")
                    .document(docId).set(map, SetOptions.merge());
        }

        for (CategoryBudget cb : db.allCategoryBudgets()) {
            Map<String, Object> map = new HashMap<>();
            map.put("category", cb.category);
            map.put("amount", cb.amount);
            fs.collection("users").document(uid).collection("category_budgets")
                    .document(cb.category).set(map, SetOptions.merge());
        }

        fs.collection("users").document(uid).collection("transactions").get()
                .addOnSuccessListener(snapshot -> {
                    List<Transaction> incoming = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        String type = doc.getString("type");
                        Long amount = doc.getLong("amount");
                        String category = doc.getString("category");
                        String date = doc.getString("date");
                        if (type == null || amount == null || category == null || date == null) continue;
                        Transaction t = new Transaction(
                                type,
                                amount,
                                category,
                                doc.getString("description") == null ? "" : doc.getString("description"),
                                date
                        );
                        t.notes = doc.getString("notes") == null ? "" : doc.getString("notes");
                        t.paymentMethod = doc.getString("paymentMethod") == null ? "Unspecified" : doc.getString("paymentMethod");
                        Long created = doc.getLong("createdAt");
                        Long updated = doc.getLong("updatedAt");
                        t.createdAt = created == null ? System.currentTimeMillis() : created;
                        t.updatedAt = updated == null ? t.createdAt : updated;
                        t.remoteId = doc.getId();
                        incoming.add(t);
                    }
                    incoming.sort(Comparator.comparing((Transaction t) -> "CREDIT".equals(t.type) ? 0 : 1)
                            .thenComparing(t -> t.date));
                    int imported = 0;
                    for (Transaction t : incoming) {
                        if (db.importTransactionIdempotent(t)) imported++;
                    }
                    long now = System.currentTimeMillis();
                    UserPreferences.setLastCloudSyncAt(context, now);
                    callback.onComplete(true, "Synced with cloud (" + imported + " new updates).");
                })
                .addOnFailureListener(e -> callback.onComplete(false, "Could not fetch cloud transactions."));
    }
}
