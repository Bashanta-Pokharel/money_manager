package com.example.moneymanager;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TransactionAdapter extends RecyclerView.Adapter<TransactionAdapter.VH> {
    public interface Listener { void onClick(Transaction transaction); }

    private final Context context;
    private final Listener listener;
    private final List<Transaction> items = new ArrayList<>();

    public TransactionAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void submitList(List<Transaction> transactions) {
        items.clear();
        if (transactions != null) items.addAll(transactions);
        notifyDataSetChanged();
    }

    public void render(LinearLayout container, List<Transaction> transactions) {
        container.removeAllViews();
        if (transactions == null || transactions.isEmpty()) {
            View empty = LayoutInflater.from(context).inflate(R.layout.empty_state, container, false);
            container.addView(empty);
            return;
        }
        for (Transaction t : transactions) {
            View row = LayoutInflater.from(context).inflate(R.layout.item_transaction, container, false);
            bindRow(row, t);
            container.addView(row);
        }
    }

    private void bindRow(View row, Transaction t) {
        boolean credit = "CREDIT".equals(t.type);
        TextView badge = row.findViewById(R.id.item_badge);
        String letter = t.category == null || t.category.trim().isEmpty()
                ? (credit ? "+" : "−")
                : t.category.trim().substring(0, 1).toUpperCase(Locale.ROOT);
        badge.setText(letter);
        badge.setBackgroundResource(credit ? R.drawable.pill_credit_bg : R.drawable.pill_debit_bg);
        badge.setTextColor(context.getColor(credit ? R.color.credit : R.color.debit));

        ((TextView) row.findViewById(R.id.item_category)).setText(t.category);

        TextView amount = row.findViewById(R.id.item_amount);
        amount.setText((credit ? "+ " : "− ") + Money.display(context, t.amount));
        amount.setTextColor(context.getColor(credit ? R.color.credit : R.color.debit));

        String meta = t.date + " · " + Money.time(t.createdAt) + " · " + t.paymentMethod;
        if (t.notes != null && !t.notes.isEmpty()) meta += " · Note";
        ((TextView) row.findViewById(R.id.item_meta)).setText(meta);

        TextView description = row.findViewById(R.id.item_description);
        String descText = (t.description != null && !t.description.isEmpty())
                ? t.description
                : (t.notes != null && !t.notes.isEmpty() ? t.notes : "");
        description.setText(descText);
        description.setVisibility(descText.isEmpty() ? View.GONE : View.VISIBLE);

        row.setOnClickListener(v -> listener.onClick(t));
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_transaction, parent, false);
        return new VH(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        bindRow(holder.itemView, items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class VH extends RecyclerView.ViewHolder {
        VH(@NonNull View itemView) { super(itemView); }
    }
}
