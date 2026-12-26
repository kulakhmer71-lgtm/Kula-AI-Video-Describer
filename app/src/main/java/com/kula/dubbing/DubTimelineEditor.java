package com.kula.dubbing;

import android.app.AlertDialog;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.io.File;
import java.io.IOException;

/** Accessible manual timeline editor with explicit speaker labels A/B/C. */
public final class DubTimelineEditor {
    public interface Callback { void onSaved(String transcript); }
    private DubTimelineEditor() {}

    public static void show(Context context, String transcript, File sourceAudio, Callback callback) {
        List<Row> rows = parse(transcript);
        if (rows.isEmpty()) {
            new AlertDialog.Builder(context).setMessage("មិនមានប្រយោគដែលមានពេលវេលាត្រឹមត្រូវសម្រាប់កែទេ។")
                    .setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context, 16);
        content.setPadding(pad, pad, pad, pad);
        TextView help = new TextView(context);
        help.setText("កែអត្ថបទ ពេលចាប់ផ្ដើម/បញ្ចប់ និងជ្រើសអ្នកនិយាយ A, B ឬ C សម្រាប់ប្រយោគនីមួយៗ។ ការកំណត់អ្នកនិយាយនៅជំហាននេះធ្វើដោយដៃ មិនមែនការស្គាល់អ្នកនិយាយស្វ័យប្រវត្តិទេ។");
        help.setTextSize(16);
        content.addView(help);
        List<EditText[]> fields = new ArrayList<>();
        List<Spinner> speakers = new ArrayList<>();
        final MediaPlayer[] previewPlayer = new MediaPlayer[1];
        final Handler previewHandler = new Handler(Looper.getMainLooper());
        final Runnable[] stopPreview = new Runnable[1];
        String[] speakerLabels = new String[]{"A — អ្នកនិយាយទី១", "B — អ្នកនិយាយទី២", "C — អ្នកនិយាយទី៣"};
        TextView playbackLabel = new TextView(context);
        playbackLabel.setText("សំឡេងដើមទាំងមូល");
        playbackLabel.setTextSize(17);
        playbackLabel.setPadding(0, dp(context, 14), 0, dp(context, 6));
        content.addView(playbackLabel);
        SeekBar playbackPosition = new SeekBar(context);
        playbackPosition.setMax(1000);
        playbackPosition.setProgress(0);
        playbackPosition.setContentDescription("ទីតាំងចាក់សំឡេងដើម");
        playbackPosition.setEnabled(sourceAudio != null && sourceAudio.isFile());
        content.addView(playbackPosition);
        Button playAll = new Button(context);
        playAll.setText("ចាក់សំឡេងដើមទាំងមូល");
        playAll.setEnabled(sourceAudio != null && sourceAudio.isFile());
        content.addView(playAll);
        Button stopAll = new Button(context);
        stopAll.setText("បញ្ឈប់ការចាក់សំឡេង");
        stopAll.setEnabled(false);
        content.addView(stopAll);
        playAll.setOnClickListener(v -> {
            releasePreview(previewPlayer, previewHandler, stopPreview);
            MediaPlayer player = new MediaPlayer();
            previewPlayer[0] = player;
            playAll.setEnabled(false);
            stopAll.setEnabled(true);
            try {
                player.setDataSource(sourceAudio.getAbsolutePath());
                player.setOnPreparedListener(mp -> {
                    if (previewPlayer[0] != mp) return;
                    playbackPosition.setMax(Math.max(1, mp.getDuration()));
                    playbackPosition.setProgress(0);
                    mp.start();
                    Runnable ticker = new Runnable() {
                        @Override public void run() {
                            if (previewPlayer[0] != mp) return;
                            if (mp.isPlaying()) playbackPosition.setProgress(mp.getCurrentPosition());
                            previewHandler.postDelayed(this, 250);
                        }
                    };
                    previewHandler.post(ticker);
                });
                player.setOnCompletionListener(mp -> {
                    if (previewPlayer[0] == mp) {
                        playbackPosition.setProgress(playbackPosition.getMax());
                        releasePreview(previewPlayer, previewHandler, stopPreview);
                        playAll.setEnabled(true);
                        stopAll.setEnabled(false);
                    }
                });
                player.setOnErrorListener((mp, what, extra) -> {
                    if (previewPlayer[0] == mp) releasePreview(previewPlayer, previewHandler, stopPreview);
                    playAll.setEnabled(true);
                    stopAll.setEnabled(false);
                    return true;
                });
                player.prepareAsync();
            } catch (IOException | IllegalStateException error) {
                releasePreview(previewPlayer, previewHandler, stopPreview);
                playAll.setEnabled(true);
                stopAll.setEnabled(false);
                new AlertDialog.Builder(context).setMessage("មិនអាចចាក់សំឡេងដើមបានទេ។")
                        .setPositiveButton(android.R.string.ok, null).show();
            }
        });
        stopAll.setOnClickListener(v -> {
            releasePreview(previewPlayer, previewHandler, stopPreview);
            playAll.setEnabled(true);
            stopAll.setEnabled(false);
        });
        playbackPosition.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && previewPlayer[0] != null) {
                    try { previewPlayer[0].seekTo(progress); } catch (IllegalStateException ignored) { }
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            TextView heading = new TextView(context);
            heading.setText("ប្រយោគទី " + (i + 1));
            heading.setTextSize(17);
            heading.setPadding(0, dp(context, 18), 0, dp(context, 6));
            content.addView(heading);
            EditText text = new EditText(context);
            text.setText(row.text);
            text.setHint("អត្ថបទប្រយោគ");
            text.setContentDescription("អត្ថបទប្រយោគទី " + (i + 1));
            text.setTextSize(16);
            text.setMinLines(2);
            text.setMaxLines(4);
            text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            content.addView(text);
            Spinner speaker = new Spinner(context);
            ArrayAdapter<String> adapter = new ArrayAdapter<>(context, android.R.layout.simple_spinner_item, speakerLabels);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            speaker.setAdapter(adapter);
            speaker.setSelection("B".equals(row.speaker) ? 1 : "C".equals(row.speaker) ? 2 : 0);
            speaker.setContentDescription("អ្នកនិយាយសម្រាប់ប្រយោគទី " + (i + 1));
            content.addView(speaker);
            speakers.add(speaker);
            LinearLayout times = new LinearLayout(context);
            times.setOrientation(LinearLayout.HORIZONTAL);
            EditText start = timeField(context, "ចាប់ផ្ដើម (ms)", row.startMs, "ពេលចាប់ផ្ដើមប្រយោគទី " + (i + 1));
            EditText end = timeField(context, "បញ្ចប់ (ms)", row.endMs, "ពេលបញ្ចប់ប្រយោគទី " + (i + 1));
            times.addView(start, new LinearLayout.LayoutParams(0, dp(context, 56), 1));
            LinearLayout.LayoutParams endParams = new LinearLayout.LayoutParams(0, dp(context, 56), 1);
            endParams.leftMargin = dp(context, 8);
            times.addView(end, endParams);
            content.addView(times);
            Button preview = new Button(context);
            preview.setText("ស្តាប់សំឡេងដើមតាមប្រយោគនេះ");
            preview.setContentDescription("ចាក់សំឡេងដើមពីពេលចាប់ផ្ដើមដល់ពេលបញ្ចប់ សម្រាប់ប្រយោគទី " + (i + 1));
            preview.setEnabled(sourceAudio != null && sourceAudio.isFile());
            preview.setOnClickListener(v -> {
                long from;
                long to;
                try {
                    from = Long.parseLong(start.getText().toString().trim());
                    to = Long.parseLong(end.getText().toString().trim());
                    if (from < 0 || to <= from) throw new NumberFormatException();
                } catch (NumberFormatException error) {
                    start.setError("សូមពិនិត្យពេលវេលា");
                    end.setError("ពេលបញ្ចប់ត្រូវធំជាងពេលចាប់ផ្ដើម");
                    return;
                }
                releasePreview(previewPlayer, previewHandler, stopPreview);
                playAll.setEnabled(true);
                stopAll.setEnabled(false);
                MediaPlayer player = new MediaPlayer();
                previewPlayer[0] = player;
                try {
                    player.setDataSource(sourceAudio.getAbsolutePath());
                    player.setOnPreparedListener(mp -> {
                        if (previewPlayer[0] != mp) return;
                        mp.seekTo((int) Math.min(from, Integer.MAX_VALUE));
                        mp.start();
                        Runnable stopper = () -> {
                            if (previewPlayer[0] == mp) releasePreview(previewPlayer, previewHandler, stopPreview);
                        };
                        stopPreview[0] = stopper;
                        previewHandler.postDelayed(stopper, Math.max(1L, to - from));
                    });
                    player.setOnErrorListener((mp, what, extra) -> {
                        if (previewPlayer[0] == mp) releasePreview(previewPlayer, previewHandler, stopPreview);
                        return true;
                    });
                    player.prepareAsync();
                } catch (IOException | IllegalStateException error) {
                    releasePreview(previewPlayer, previewHandler, stopPreview);
                    new AlertDialog.Builder(context).setMessage("មិនអាចចាក់សំឡេងដើមសម្រាប់ប្រយោគនេះបានទេ។")
                            .setPositiveButton(android.R.string.ok, null).show();
                }
            });
            content.addView(preview);
            fields.add(new EditText[]{text, start, end});
        }
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.addView(content);
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle("កែអត្ថបទ ពេលវេលា និងអ្នកនិយាយ")
                .setView(scroll).setNegativeButton("បោះបង់", null).setPositiveButton("រក្សាទុក", null).create();
        dialog.setOnDismissListener(ignored -> {
            releasePreview(previewPlayer, previewHandler, stopPreview);
            playAll.setEnabled(true);
            stopAll.setEnabled(false);
        });
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            List<Row> edited = new ArrayList<>();
            for (int i = 0; i < rows.size(); i++) {
                EditText[] rowFields = fields.get(i);
                String segmentText = rowFields[0].getText().toString().trim();
                if (segmentText.isEmpty()) {
                    rowFields[0].setError("សូមបញ្ចូលអត្ថបទប្រយោគ");
                    rowFields[0].requestFocus();
                    return;
                }
                try {
                    long start = Long.parseLong(rowFields[1].getText().toString().trim());
                    long end = Long.parseLong(rowFields[2].getText().toString().trim());
                    if (start < 0 || end <= start || end > Integer.MAX_VALUE) {
                        rowFields[2].setError("ពេលបញ្ចប់ត្រូវធំជាងពេលចាប់ផ្ដើម");
                        rowFields[2].requestFocus();
                        return;
                    }
                    String speaker = speakers.get(i).getSelectedItemPosition() == 1 ? "B"
                            : speakers.get(i).getSelectedItemPosition() == 2 ? "C" : "A";
                    edited.add(new Row((int) start, (int) end, speaker, segmentText));
                } catch (NumberFormatException error) {
                    rowFields[1].setError("សូមបញ្ចូលពេលវេលាជាលេខ");
                    rowFields[1].requestFocus();
                    return;
                }
            }
            Collections.sort(edited, Comparator.comparingInt(value -> value.startMs));
            StringBuilder result = new StringBuilder();
            for (Row row : edited) {
                result.append('[').append(row.startMs).append('-').append(row.endMs)
                        .append("][speaker=").append(row.speaker).append("] ").append(row.text).append('\n');
            }
            callback.onSaved(result.toString().trim());
            dialog.dismiss();
        }));
        dialog.show();
    }

    private static void releasePreview(MediaPlayer[] playerRef, Handler handler, Runnable[] stopRef) {
        if (stopRef[0] != null) handler.removeCallbacks(stopRef[0]);
        stopRef[0] = null;
        MediaPlayer old = playerRef[0];
        playerRef[0] = null;
        if (old != null) {
            try { if (old.isPlaying()) old.stop(); } catch (IllegalStateException ignored) { }
            try { old.reset(); } catch (IllegalStateException ignored) { }
            old.release();
        }
    }

    private static EditText timeField(Context context, String hint, int value, String description) {
        EditText field = new EditText(context);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setHint(hint);
        field.setContentDescription(description);
        field.setText(String.valueOf(value));
        field.setSelectAllOnFocus(true);
        field.setGravity(Gravity.CENTER_VERTICAL);
        return field;
    }

    private static List<Row> parse(String transcript) {
        List<Row> rows = new ArrayList<>();
        if (transcript == null) return rows;
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(
                "^\\s*\\[(\\d+)\\s*-\\s*(\\d+)\\]\\s*(?:\\[speaker=([ABC])\\]\\s*)?(.+?)\\s*$");
        for (String line : transcript.split("\\r?\\n")) {
            java.util.regex.Matcher matcher = pattern.matcher(line);
            if (!matcher.matches()) continue;
            try {
                int start = Integer.parseInt(matcher.group(1));
                int end = Integer.parseInt(matcher.group(2));
                String speaker = matcher.group(3) == null ? "A" : matcher.group(3);
                if (end > start) rows.add(new Row(start, end, speaker, matcher.group(4).trim()));
            } catch (NumberFormatException ignored) { }
        }
        return rows;
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }
    private static final class Row {
        final int startMs, endMs;
        final String speaker, text;
        Row(int start, int end, String speakerId, String value) {
            startMs = start; endMs = end; speaker = speakerId; text = value;
        }
    }
}
