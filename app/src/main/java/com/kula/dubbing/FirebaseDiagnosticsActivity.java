package com.kula.dubbing;

import android.app.Activity;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;

/** Small, accessible end-to-end check for Firebase AI Logic translation and Khmer speech. */
public final class FirebaseDiagnosticsActivity extends Activity {
    private TextView status;
    private TextView translation;
    private Button testButton;
    private MediaPlayer player;
    private File audioFile;

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));

        TextView title = new TextView(this);
        title.setText("តេស្ត Firebase និងសំឡេងខ្មែរ");
        title.setTextSize(24);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        root.addView(title);

        TextView explanation = new TextView(this);
        explanation.setText("តេស្តនេះនឹងផ្ញើប្រយោគខ្លីមួយទៅ Gemini Developer API ដើម្បីបកប្រែជាភាសាខ្មែរ បន្ទាប់មកបង្កើត និងចាក់សំឡេងខ្មែរ។ ត្រូវការអ៊ីនធឺណិត និង Firebase AI Logic ដែលបានរៀបចំរួច។");
        explanation.setTextSize(18);
        explanation.setPadding(0, dp(12), 0, dp(20));
        root.addView(explanation);

        testButton = new Button(this);
        testButton.setText("ចាប់ផ្ដើមតេស្ត Gemini និង TTS");
        testButton.setAllCaps(false);
        testButton.setOnClickListener(v -> runTest());
        root.addView(testButton);

        status = new TextView(this);
        status.setTextSize(18);
        status.setPadding(0, dp(20), 0, dp(12));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setText(new CloudDubbingClient().isConfigured()
                ? "Firebase ត្រូវបានរកឃើញក្នុងកម្មវិធី។ មិនទាន់បានផ្ញើសំណើទៅ Gemini ទេ។"
                : "រកមិនឃើញ Firebase App Configuration។ សូមពិនិត្យ google-services.json។");
        root.addView(status);

        TextView resultHeading = new TextView(this);
        resultHeading.setText("លទ្ធផលបកប្រែ");
        resultHeading.setTextSize(20);
        resultHeading.setTypeface(null, android.graphics.Typeface.BOLD);
        if (android.os.Build.VERSION.SDK_INT >= 28) resultHeading.setAccessibilityHeading(true);
        resultHeading.setPadding(0, dp(16), 0, dp(8));
        root.addView(resultHeading);

        translation = new TextView(this);
        translation.setTextSize(20);
        translation.setTextIsSelectable(true);
        translation.setText("មិនទាន់មានលទ្ធផល។");
        root.addView(translation);

        Button back = new Button(this);
        back.setText("ត្រឡប់ក្រោយ");
        back.setAllCaps(false);
        back.setOnClickListener(v -> finish());
        root.addView(back);

        setContentView(root);
    }

    private void runTest() {
        if (!new CloudDubbingClient().isConfigured()) {
            status.setText("បរាជ័យ៖ Firebase មិនទាន់បានកំណត់ក្នុងកម្មវិធី។");
            status.announceForAccessibility(status.getText());
            return;
        }
        testButton.setEnabled(false);
        translation.setText("កំពុងរង់ចាំលទ្ធផល...");
        status.setText("ជំហានទី១៖ កំពុងសាកល្បងការបកប្រែតាម Gemini...");
        status.announceForAccessibility(status.getText());

        new Thread(() -> {
            try {
                CloudDubbingClient client = new CloudDubbingClient();
                String khmer = client.translate("Hello, how are you today?", "en");
                runOnUiThread(() -> {
                    translation.setText(khmer);
                    status.setText("ការបកប្រែជោគជ័យ។ ជំហានទី២៖ កំពុងបង្កើតសំឡេងខ្មែរ...");
                    status.announceForAccessibility(status.getText());
                });

                byte[] wav = client.synthesizeKhmer(khmer, "Kore",
                        "Speak clearly and naturally in Khmer.", 1.0);
                File dir = new File(getCacheDir(), "firebase-test");
                if (!dir.exists() && !dir.mkdirs()) throw new java.io.IOException("TEST_AUDIO_DIRECTORY_FAILED");
                File output = new File(dir, "khmer-tts-test.wav");
                try (FileOutputStream stream = new FileOutputStream(output)) {
                    stream.write(wav);
                    stream.flush();
                }
                runOnUiThread(() -> playTestAudio(output));
            } catch (Exception error) {
                String reason = error.getMessage() == null
                        ? error.getClass().getSimpleName() : error.getMessage();
                runOnUiThread(() -> {
                    status.setText("តេស្តបរាជ័យ៖ " + reason
                            + "\nសូមរក្សាទុកសារកំហុសនេះ ដើម្បីឱ្យយើងអាចកែតម្រូវបានត្រឹមត្រូវ។");
                    status.announceForAccessibility(status.getText());
                    testButton.setEnabled(true);
                });
            }
        }, "KulaFirebaseDiagnostics").start();
    }

    private void playTestAudio(File file) {
        releasePlayer();
        audioFile = file;
        try {
            player = new MediaPlayer();
            player.setDataSource(file.getAbsolutePath());
            player.setOnPreparedListener(mp -> {
                status.setText("ជោគជ័យ៖ Gemini បានបកប្រែ និងបង្កើតសំឡេងខ្មែរ។ កំពុងចាក់សំឡេងសាកល្បង។");
                status.announceForAccessibility(status.getText());
                mp.start();
            });
            player.setOnCompletionListener(mp -> {
                status.setText("តេស្តបានបញ្ចប់ដោយជោគជ័យ។");
                status.announceForAccessibility(status.getText());
                testButton.setEnabled(true);
                releasePlayer();
            });
            player.setOnErrorListener((mp, what, extra) -> {
                status.setText("បង្កើតសំឡេងបាន ប៉ុន្តែចាក់សំឡេងមិនបាន។ កំហុស MediaPlayer: "
                        + what + "/" + extra);
                status.announceForAccessibility(status.getText());
                testButton.setEnabled(true);
                releasePlayer();
                return true;
            });
            player.prepareAsync();
        } catch (Exception error) {
            status.setText("បង្កើតសំឡេងបាន ប៉ុន្តែចាក់មិនបាន៖ " + error.getMessage());
            status.announceForAccessibility(status.getText());
            testButton.setEnabled(true);
            releasePlayer();
        }
    }

    private void releasePlayer() {
        if (player != null) {
            try { player.release(); } catch (RuntimeException ignored) {}
            player = null;
        }
    }

    @Override protected void onDestroy() {
        releasePlayer();
        super.onDestroy();
    }
}
