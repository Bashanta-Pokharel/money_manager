package com.example.moneymanager;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

public class TransactionAdapter {
    public interface Listener { void onClick(Transaction transaction); }
    private final Context context;
    private final Listener listener;
    public TransactionAdapter(Context context, Listener listener) { this.context = context; this.listener = listener; }
    public void render(LinearLayout container, List<Transaction> transactions) {
        container.removeAllViews();
        if (transactions.isEmpty()) {
            TextView empty = (TextView) LayoutInflater.from(context).inflate(R.layout.empty_state, container, false);
            container.addView(empty);
            return;
        }
        for (Transaction t : transactions) {
            View row = LayoutInflater.from(context).inflate(R.layout.item_transaction, container, false);
            ((TextView)row.findViewById(R.id.item_category)).setText(t.category);
            TextView amount = row.findViewById(R.id.item_amount);
            boolean credit = "CREDIT".equals(t.type);
            amount.setText((credit ? "+ " : "− ") + Money.display(context, t.amount));
            amount.setTextColor(context.getColor(credit ? R.color.credit : R.color.debit));
            ((TextView)row.findViewById(R.id.item_meta)).setText((credit ? "Credit" : "Debit") + " · " + t.date + " · " + Money.time(t.createdAt));
            TextView description = row.findViewById(R.id.item_description);
            description.setText(t.description);
            description.setVisibility(t.description.isEmpty() ? View.GONE : View.VISIBLE);
            row.setOnClickListener(v -> listener.onClick(t));
            container.addView(row);
        }
    }
}
