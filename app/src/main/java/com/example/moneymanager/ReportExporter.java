package com.example.moneymanager;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ReportExporter {
    private ReportExporter() {}

    private static String csv(String value) {
        if (value == null) value = "";
        if (!value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    public static void write(Context context, Uri uri, List<Transaction> rows, boolean pdf) throws IOException {
        String currency = Money.currencyCode(context);
        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IOException("Unable to open document.");
            if (!pdf) {
                OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
                writer.write("Date,Type,Category,Amount " + currency + ",Payment Method,Description,Notes\n");
                for (Transaction t : rows) {
                    writer.write(csv(t.date) + ","
                            + csv("CREDIT".equals(t.type) ? "Income" : "Expense") + ","
                            + csv(t.category) + ","
                            + String.format(Locale.US, "%d.%02d", t.amount / 100, t.amount % 100) + ","
                            + csv(t.paymentMethod) + ","
                            + csv(t.description) + ","
                            + csv(t.notes) + "\n");
                }
                writer.flush();
            } else {
                writePdf(context, out, rows, currency);
            }
        }
    }

    private static void writePdf(Context context, OutputStream out, List<Transaction> rows, String currency)
            throws IOException {
        long totalCredit = 0, totalDebit = 0;
        Map<String, Long> categoryTotals = new LinkedHashMap<>();
        for (Transaction t : rows) {
            if ("CREDIT".equals(t.type)) {
                totalCredit += t.amount;
            } else {
                totalDebit += t.amount;
                categoryTotals.put(t.category, categoryTotals.getOrDefault(t.category, 0L) + t.amount);
            }
        }
        long net = totalCredit - totalDebit;
        String userName = SessionManager.getCurrentUserName(context);
        String today = Money.date(System.currentTimeMillis());

        PdfDocument doc = new PdfDocument();
        try {
            Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            titlePaint.setColor(Color.rgb(15, 45, 107));
            titlePaint.setTextSize(20);
            titlePaint.setFakeBoldText(true);

            Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            subPaint.setColor(Color.rgb(90, 104, 128));
            subPaint.setTextSize(10.5f);

            Paint headerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            headerPaint.setColor(Color.rgb(15, 23, 42));
            headerPaint.setTextSize(11);
            headerPaint.setFakeBoldText(true);

            Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bodyPaint.setColor(Color.rgb(30, 41, 59));
            bodyPaint.setTextSize(10.5f);

            Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            linePaint.setColor(Color.rgb(215, 224, 238));
            linePaint.setStrokeWidth(1f);

            int pageNumber = 0;
            int idx = 0;
            do {
                pageNumber++;
                PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(595, 842, pageNumber).create());
                Canvas canvas = page.getCanvas();
                int y = 44;

                canvas.drawText("Money Manager · Financial Statement", 36, y, titlePaint);
                y += 18;
                String meta = (userName.isEmpty() ? "Account Holder" : userName) + " · Generated " + today + " · Currency: " + currency;
                canvas.drawText(meta, 36, y, subPaint);
                y += 12;
                canvas.drawLine(36, y, 559, y, linePaint);
                y += 18;

                if (pageNumber == 1) {
                    canvas.drawText("Summary", 36, y, headerPaint);
                    y += 16;
                    canvas.drawText("Total Income: " + formatPdfMoney(currency, totalCredit)
                            + "    |    Total Expenses: " + formatPdfMoney(currency, totalDebit)
                            + "    |    Net Balance: " + formatPdfMoney(currency, net), 36, y, bodyPaint);
                    y += 16;
                    if (!categoryTotals.isEmpty()) {
                        StringBuilder cats = new StringBuilder("Top Categories: ");
                        int shown = 0;
                        for (Map.Entry<String, Long> e : categoryTotals.entrySet()) {
                            if (shown > 0) cats.append("  ·  ");
                            cats.append(e.getKey()).append(" ").append(formatPdfMoney(currency, e.getValue()));
                            if (++shown >= 4) break;
                        }
                        String catLine = cats.length() > 92 ? cats.substring(0, 92) + "..." : cats.toString();
                        canvas.drawText(catLine, 36, y, subPaint);
                        y += 14;
                    }
                    canvas.drawLine(36, y, 559, y, linePaint);
                    y += 18;
                }

                canvas.drawText("Date", 36, y, headerPaint);
                canvas.drawText("Type", 108, y, headerPaint);
                canvas.drawText("Category", 162, y, headerPaint);
                canvas.drawText("Payment", 272, y, headerPaint);
                canvas.drawText("Amount", 365, y, headerPaint);
                canvas.drawText("Description", 450, y, headerPaint);
                y += 8;
                canvas.drawLine(36, y, 559, y, linePaint);
                y += 16;

                if (rows.isEmpty()) {
                    canvas.drawText("No transactions recorded.", 36, y, bodyPaint);
                } else {
                    while (idx < rows.size() && y <= 792) {
                        Transaction t = rows.get(idx++);
                        canvas.drawText(t.date, 36, y, bodyPaint);
                        canvas.drawText("CREDIT".equals(t.type) ? "Income" : "Expense", 108, y, bodyPaint);
                        canvas.drawText(truncate(t.category, 16), 162, y, bodyPaint);
                        canvas.drawText(truncate(t.paymentMethod, 13), 272, y, bodyPaint);
                        canvas.drawText(formatPdfMoney(currency, t.amount), 365, y, bodyPaint);
                        String noteText = t.description.isEmpty() ? t.notes : t.description;
                        canvas.drawText(truncate(noteText.isEmpty() ? "—" : noteText, 20), 450, y, bodyPaint);
                        y += 20;
                    }
                }

                canvas.drawText("Page " + pageNumber, 515, 822, subPaint);
                doc.finishPage(page);
            } while (idx < rows.size());

            doc.writeTo(out);
        } finally {
            doc.close();
        }
    }

    private static String formatPdfMoney(String currency, long paisa) {
        long abs = Math.abs(paisa);
        return (paisa < 0 ? "-" : "") + currency + " " + String.format(Locale.US, "%,d.%02d", abs / 100, abs % 100);
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
