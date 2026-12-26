package com.kula.dubbing;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Accessible manual timing editor for timestamped ASR segments. */
public final class DubTimelineEditor {
    public interface Callback { void onSaved(String transcript); }

    private DubTimelineEditor() {}

    public static void show(Context context, String transcript, Callback callback) {
        List<Row> rows = parse(transcript);
        if (rows.isEmpty()) {
            new AlertDialog.Builder(context)
                    .setMessage("មិនមានប្រយោគដែលមានពេលវេលាត្រឹមត្រូវសម្រាប់កែទេ។")
                    .setPositiveButton(android.R.string.ok, null).show();
            return;
        }

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context, 16);
        content.setPadding(pad, pad, pad, pad);
        TextView help = new TextView(context);
        help.setText("កែពេលចាប់ផ្ដើមរបស់ប្រយោគនីមួយៗ ជាមីលីវិនាទី។ ពេលបញ្ចប់បង្ហាញជាព័ត៌មានយោងប៉ុណ្ណោះនៅជំនាន់នេះ។ ការកែនេះមិនមែនជាការស្គាល់អ្នកនិយាយស្វ័យប្រវត្តិទេ។");
        help.setTextSize(16);
        content.addView(help);

        List<EditText[]> fields = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            TextView text = new TextView(context);
            text.setText((i + 1) + ". " + row.text);
            text.setTextSize(17);
            text.setPadding(0, dp(context, 18), 0, dp(context, 6));
            content.addView(text);

            LinearLayout times = new LinearLayout(context);
            times.setOrientation(LinearLayout.HORIZONTAL);
            EditText start = timeField(context, "ចាប់ផ្ដើម (ms)", row.startMs);
            TextView end = new TextView(context);
            end.setText("បញ្ចប់៖ " + row.endMs + " ms");
            end.setTextSize(15);
            end.setGravity(android.view.Gravity.CENTER_VERTICAL);
            times.addView(start, new LinearLayout.LayoutParams(0, dp(context, 56), 1));
            LinearLayout.LayoutParams endParams = new LinearLayout.LayoutParams(0, dp(context, 56), 1);
            endParams.leftMargin = dp(context, 8);
            times.addView(end, endParams);
            content.addView(times);
            fields.add(new EditText[]{start});
        }

        ScrollView scroll = new ScrollView(context);
        scroll.addView(content);
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("កែសម្រួលពេលវេលា")
                .setView(scroll)
                .setNegativeButton("បោះបង់", null)
                .setPositiveButton("រក្សាទុក", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            save.setOnClickListener(v -> {
                List<Row> edited = new ArrayList<>();
                for (int i = 0; i < rows.size(); i++) {
                    try {
                        long start = Long.parseLong(fields.get(i)[0].getText().toString().trim());
                        if (start < 0 || start > Integer.MAX_VALUE) {
                            fields.get(i)[0].setError("ពេលចាប់ផ្ដើមមិនត្រឹមត្រូវ");
                            fields.get(i)[0].requestFocus();
                            return;
                        }
                        Row old = rows.get(i);
                        edited.add(new Row((int) start, old.endMs, old.text));
                    } catch (NumberFormatException error) {
                        fields.get(i)[0].setError("សូមបញ្ចូលពេលវេលាជាលេខ");
                        fields.get(i)[0].requestFocus();
                        return;
                    }
                }
                Collections.sort(edited, Comparator.comparingInt(value -> value.startMs));
                StringBuilder result = new StringBuilder();
                for (Row row : edited) {
                    result.append('[').append(row.startMs).append('-').append(row.endMs)
                            .append("] ").append(row.text).append('\n');
                }
                callback.onSaved(result.toString().trim());
                dialog.dismiss();
            });
        });
        dialog.show();
    }

    private static EditText timeField(Context context, String label, int value) {
        EditText field = new EditText(context);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setHint(label);
        field.setContentDescription(label);
        field.setText(String.valueOf(value));
        field.setSelectAllOnFocus(true);
        return field;
    }

    private static List<Row> parse(String transcript) {
        List<Row> rows = new ArrayList<>();
        if (transcript == null) return rows;
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(
                "^\\s*\\[(\\d+)\\s*-\\s*(\\d+)\\]\\s*(.+?)\\s*$");
        for (String line : transcript.split("\\r?\\n")) {
            java.util.regex.Matcher matcher = pattern.matcher(line);
            if (!matcher.matches()) continue;
            try {
                int start = Integer.parseInt(matcher.group(1));
                int end = Integer.parseInt(matcher.group(2));
                if (end > start) rows.add(new Row(start, end, matcher.group(3).trim()));
            } catch (NumberFormatException ignored) { }
        }
        return rows;
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static final class Row {
        final int startMs;
        final int endMs;
        final String text;
        Row(int start, int end, String value) {
            startMs = start;
            endMs = end;
            text = value;
        }
    }
}
