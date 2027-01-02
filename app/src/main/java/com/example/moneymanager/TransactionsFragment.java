package com.example.moneymanager;

import android.app.DatePickerDialog;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class TransactionsFragment extends Fragment implements RefreshablePage {
    private HostNavigator host;
    private View rootView;
    private TransactionAdapter adapter;
    private TextInputEditText searchInput;
    private Spinner typeSpinner, sortSpinner, categorySpinner;
    private MaterialButton dateButton, recurringButton;
    private RecyclerView recyclerView;
    private TextView countLabel, emptyView;

    private String search = "";
    private String filterType = "All types";
    private String filterCategory = "All categories";
    private String filterDate = "";
    private int sortPos = 0;
    private boolean bindingSpinners = false;

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof HostNavigator) host = (HostNavigator) context;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        rootView = inflater.inflate(R.layout.page_history, container, false);
        if (savedInstanceState != null) {
            search = savedInstanceState.getString("search", "");
            filterType = savedInstanceState.getString("filterType", "All types");
            filterCategory = savedInstanceState.getString("filterCategory", "All categories");
            filterDate = savedInstanceState.getString("filterDate", "");
            sortPos = savedInstanceState.getInt("sortPos", 0);
        }

        searchInput = rootView.findViewById(R.id.search);
        typeSpinner = rootView.findViewById(R.id.type_filter);
        sortSpinner = rootView.findViewById(R.id.sort_order);
        categorySpinner = rootView.findViewById(R.id.category_filter);
        dateButton = rootView.findViewById(R.id.date_filter);
        recurringButton = rootView.findViewById(R.id.manage_recurring);
        recyclerView = rootView.findViewById(R.id.history_list);
        countLabel = rootView.findViewById(R.id.tx_count_label);
        emptyView = rootView.findViewById(R.id.history_empty);

        adapter = new TransactionAdapter(requireContext(), t -> {
            if (host != null) host.openTransactionDetails(t);
        });
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setAdapter(adapter);

        searchInput.setText(search);
        searchInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                search = s == null ? "" : s.toString();
                applyFilterAndRender();
            }
            public void afterTextChanged(Editable s) {}
        });

        ArrayAdapter<String> sortAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Newest", "Oldest", "Highest amount", "Lowest amount"});
        sortSpinner.setAdapter(sortAdapter);
        sortSpinner.setSelection(sortPos);
        sortSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (bindingSpinners) return;
                sortPos = position;
                applyFilterAndRender();
            }
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        dateButton.setOnClickListener(v -> showDateOptions());
        recurringButton.setOnClickListener(v -> {
            if (host != null) host.openRecurringManager();
        });
        rootView.findViewById(R.id.clear_filters).setOnClickListener(v -> {
            search = "";
            filterType = "All types";
            filterCategory = "All categories";
            filterDate = "";
            sortPos = 0;
            searchInput.setText("");
            InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
            refreshData();
        });

        refreshData();
        return rootView;
    }

    private void showDateOptions() {
        String today = Money.date(System.currentTimeMillis());
        String month = today.substring(0, 7);
        new AlertDialog.Builder(requireContext())
                .setTitle("Filter by date")
                .setItems(new String[]{"All dates", "This month (" + month + ")", "Today (" + today + ")", "Pick specific date..."}, (d, which) -> {
                    if (which == 0) {
                        filterDate = "";
                        updateDateLabel();
                        applyFilterAndRender();
                    } else if (which == 1) {
                        filterDate = month;
                        updateDateLabel();
                        applyFilterAndRender();
                    } else if (which == 2) {
                        filterDate = today;
                        updateDateLabel();
                        applyFilterAndRender();
                    } else {
                        Calendar c = Calendar.getInstance();
                        DatePickerDialog picker = new DatePickerDialog(requireContext(), (dp, y, m, day) -> {
                            filterDate = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, day);
                            updateDateLabel();
                            applyFilterAndRender();
                        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
                        picker.show();
                    }
                })
                .show();
    }

    private void updateDateLabel() {
        if (dateButton == null) return;
        dateButton.setText(filterDate.isEmpty() ? "All dates" : filterDate);
    }

    @Override
    public void refreshData() {
        if (rootView == null || host == null || !isAdded()) return;
        bindingSpinners = true;

        List<String> types = Arrays.asList("All types", "Income", "Expense");
        ArrayAdapter<String> tAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item, types);
        tAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        typeSpinner.setAdapter(tAdapter);
        typeSpinner.setSelection(Math.max(0, types.indexOf(filterType)));
        typeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (bindingSpinners) return;
                filterType = types.get(pos);
                applyFilterAndRender();
            }
            public void onNothingSelected(AdapterView<?> p) {}
        });

        MoneyDatabase db = host.db();
        List<String> categories = new ArrayList<>();
        categories.add("All categories");
        for (String c : db.categories("CREDIT")) if (!categories.contains(c)) categories.add(c);
        for (String c : db.categories("DEBIT")) if (!categories.contains(c)) categories.add(c);
        ArrayAdapter<String> cAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item, categories);
        cAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        categorySpinner.setAdapter(cAdapter);
        categorySpinner.setSelection(Math.max(0, categories.indexOf(filterCategory)));
        categorySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (bindingSpinners) return;
                filterCategory = categories.get(pos);
                applyFilterAndRender();
            }
            public void onNothingSelected(AdapterView<?> p) {}
        });

        sortSpinner.setSelection(sortPos);
        updateDateLabel();

        int activeRecurring = 0;
        for (RecurringTransaction r : db.allRecurring()) if (r.active) activeRecurring++;
        recurringButton.setText(activeRecurring > 0 ? "Recurring (" + activeRecurring + ")" : "Recurring");

        bindingSpinners = false;
        applyFilterAndRender();
    }

    private void applyFilterAndRender() {
        if (host == null || adapter == null) return;
        List<Transaction> all = host.db().all();
        List<Transaction> result = new ArrayList<>();
        String query = search.trim().toLowerCase(Locale.ROOT);

        for (Transaction t : all) {
            if ("Income".equals(filterType) && !"CREDIT".equals(t.type)) continue;
            if ("Expense".equals(filterType) && !"DEBIT".equals(t.type)) continue;
            if (!"All categories".equals(filterCategory) && !filterCategory.equals(t.category)) continue;
            if (!filterDate.isEmpty() && !t.date.startsWith(filterDate)) continue;
            if (!query.isEmpty()) {
                String haystack = (t.category + " " + t.description + " " + t.notes + " "
                        + t.paymentMethod + " " + t.date + " "
                        + String.format(Locale.US, "%d.%02d", t.amount / 100, t.amount % 100))
                        .toLowerCase(Locale.ROOT);
                if (!haystack.contains(query)) continue;
            }
            result.add(t);
        }

        if (sortPos == 1) Collections.reverse(result);
        else if (sortPos == 2) result.sort((a, b) -> Long.compare(b.amount, a.amount));
        else if (sortPos == 3) result.sort((a, b) -> Long.compare(a.amount, b.amount));

        adapter.submitList(result);
        countLabel.setText(result.size() + " transaction(s) · Tap to view, edit, or delete");
        emptyView.setVisibility(result.isEmpty() ? View.VISIBLE : View.GONE);
        recyclerView.setVisibility(result.isEmpty() ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("search", search);
        outState.putString("filterType", filterType);
        outState.putString("filterCategory", filterCategory);
        outState.putString("filterDate", filterDate);
        outState.putInt("sortPos", sortPos);
    }
}
