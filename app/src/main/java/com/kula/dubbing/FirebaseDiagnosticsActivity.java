package com.kula.dubbing;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.AppCheckToken;

import java.io.File;
import java.io.FileOutputStream;

/** Accessible Firebase AI Logic and App Check diagnostics for debug builds. */
public final class FirebaseDiagnosticsActivity extends Activity {
    private TextView status;
    private TextView translation;
    private TextView debugToken;
    private Button testButton;
    private Button getTokenButton;
    private Button copyTokenButton;
    private MediaPlayer player;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int testGeneration = 0;
    private boolean testRunning = false;

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView makeHeading(String value) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(20);
        view.setTypeface(null, android.graphics.Typeface.BOLD);
        if (android.os.Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        return view;
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));

        TextView title = makeHeading("តេស្ត Firebase និង App Check");
        title.setTextSize(24);
        root.addView(title);

        TextView appCheckInfo = new TextView(this);
        appCheckInfo.setTextSize(18);
        appCheckInfo.setPadding(0, dp(12), 0, dp(12));
        if (BuildConfig.DEBUG) {
            appCheckInfo.setText("នេះជាកំណែ Debug។ ចុចប៊ូតុងខាងក្រោម ដើម្បីបង្កើត ឬយក Debug App Check Token ពីឧបករណ៍នេះ។");
        } else {
            appCheckInfo.setText("នេះជាកំណែ Release។ Debug Token មិនត្រូវបានបង្ហាញក្នុងកំណែនេះទេ។");
        }
        root.addView(appCheckInfo);

        getTokenButton = new Button(this);
        getTokenButton.setText("បង្ហាញ Debug Token");
        getTokenButton.setAllCaps(false);
        getTokenButton.setEnabled(BuildConfig.DEBUG);
        getTokenButton.setOnClickListener(v -> fetchDebugToken());
        root.addView(getTokenButton);

        debugToken = new TextView(this);
        debugToken.setTextSize(16);
        debugToken.setTextIsSelectable(true);
        debugToken.setPadding(0, dp(12), 0, dp(12));
        debugToken.setText("មិនទាន់បានស្នើសុំ Token ទេ។");
        debugToken.setContentDescription("Firebase App Check Debug Token");
        root.addView(debugToken);

        copyTokenButton = new Button(this);
        copyTokenButton.setText("ចម្លង Debug Token");
        copyTokenButton.setAllCaps(false);
        copyTokenButton.setEnabled(false);
        copyTokenButton.setOnClickListener(v -> copyDebugToken());
        root.addView(copyTokenButton);

        TextView privacy = new TextView(this);
        privacy.setTextSize(16);
        privacy.setPadding(0, dp(8), 0, dp(20));
        privacy.setText("សុវត្ថិភាព៖ Token នេះជាកូដសម្ងាត់សម្រាប់ឧបករណ៍ Debug របស់អ្នក។ សូមដាក់វាតែក្នុង Firebase Console → App Check → Debug tokens។ កុំផ្ញើវាទៅអ្នកដទៃ ឬដាក់ក្នុង GitHub។");
        root.addView(privacy);

        root.addView(makeHeading("តេស្ត Gemini និងសំឡេងខ្មែរ"));
        TextView explanation = new TextView(this);
        explanation.setText("តេស្តនេះនឹងផ្ញើប្រយោគខ្លីមួយទៅ Gemini Developer API ដើម្បីបកប្រែជាភាសាខ្មែរ បន្ទាប់មកបង្កើត និងចាក់សំឡេងខ្មែរ។ ត្រូវការអ៊ីនធឺណិត។");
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

        root.addView(makeHeading("លទ្ធផលបកប្រែ"));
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

    private void fetchDebugToken() {
        if (!BuildConfig.DEBUG) {
            debugToken.setText("Debug Token មានសម្រាប់កំណែ Debug ប៉ុណ្ណោះ។");
            return;
        }
        getTokenButton.setEnabled(false);
        copyTokenButton.setEnabled(false);
        debugToken.setText("កំពុងបង្កើត Debug Token នៅលើទូរស័ព្ទ...");
        debugToken.announceForAccessibility(debugToken.getText());
        try {
            FirebaseApp app = FirebaseApp.getInstance();
            // Requesting an App Check token initializes the Debug provider. The
            // provider persists its locally generated debug secret before trying
            // to exchange it with Firebase. The exchange can return 403 until
            // that secret is allow-listed, so do NOT display the exchange error
            // as if it meant that no local debug secret exists.
            FirebaseAppCheck.getInstance(app).getAppCheckToken(false)
                    .addOnSuccessListener(this, token -> showStoredDebugSecret(app, null))
                    .addOnFailureListener(this, error -> {
                        String message = error.getMessage() == null
                                ? error.getClass().getSimpleName() : error.getMessage();
                        showStoredDebugSecret(app, message);
                    });
        } catch (Exception error) {
            String message = error.getMessage() == null
                    ? error.getClass().getSimpleName() : error.getMessage();
            showStoredDebugSecret(FirebaseApp.getInstance(), message);
        }
    }

    private void showStoredDebugSecret(FirebaseApp app, String exchangeError) {
        // Firebase Android App Check Debug SDK currently stores its generated
        // secret in this private preferences entry. This is read locally only;
        // the secret is never sent to logs, network services, or GitHub.
        String preferencesName =
                "com.google.firebase.appcheck.debug.store." + app.getPersistenceKey();
        android.content.SharedPreferences preferences =
                getSharedPreferences(preferencesName, Context.MODE_PRIVATE);
        String secret = preferences.getString(
                "com.google.firebase.appcheck.debug.DEBUG_SECRET", null);

        runOnUiThread(() -> {
            if (secret != null && !secret.trim().isEmpty()) {
                debugToken.setText(secret.trim());
                copyTokenButton.setEnabled(true);
                debugToken.announceForAccessibility(
                        "បានរកឃើញ Debug Token នៅលើទូរស័ព្ទ។ ចុចប៊ូតុង ចម្លង Debug Token ដើម្បីចម្លងទៅ Firebase Console។");
            } else {
                String detail = exchangeError == null ? "" : "\nព័ត៌មានកំហុស៖ " + exchangeError;
                debugToken.setText(
                        "មិនទាន់រកឃើញ Debug Token ក្នុងទូរស័ព្ទទេ។ សូមពិនិត្យថា Debug Provider បានដំឡើងត្រឹមត្រូវ។"
                                + detail);
                copyTokenButton.setEnabled(false);
                debugToken.announceForAccessibility(debugToken.getText());
            }
            getTokenButton.setEnabled(true);
        });
    }

    private void copyDebugToken() {
        CharSequence value = debugToken.getText();
        if (value == null || value.length() < 20 || value.toString().contains(" ")) {
            debugToken.announceForAccessibility("មិនមាន Token ត្រឹមត្រូវសម្រាប់ចម្លងទេ។");
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("Firebase App Check Debug Token", value));
            debugToken.announceForAccessibility("បានចម្លង Debug Token។ សូមបិទភ្ជាប់វាក្នុង Firebase Console។");
        }
    }

    private void runTest() {
        if (!new CloudDubbingClient().isConfigured()) {
            status.setText("បរាជ័យ៖ Firebase មិនទាន់បានកំណត់ក្នុងកម្មវិធី។");
            status.announceForAccessibility(status.getText());
            return;
        }
        testButton.setEnabled(false);
        testRunning = true;
        final int runId = ++testGeneration;
        translation.setText("កំពុងរង់ចាំលទ្ធផល...");
        status.setText("ជំហានទី១៖ កំពុងសាកល្បងការបកប្រែតាម Gemini...");
        status.announceForAccessibility(status.getText());

        // A UI watchdog makes sure the diagnostics screen never stays on the
        // translation spinner forever, even if SDK/model initialization stalls
        // before the bounded network future wait begins.
        Runnable translationWatchdog = () -> {
            if (testRunning && testGeneration == runId) {
                testRunning = false;
                status.setText("តេស្តបរាជ័យ៖ GEMINI_TRANSLATION_UI_TIMEOUT។ "
                        + "Gemini មិនបានផ្តល់លទ្ធផលក្នុងរយៈពេល 110 វិនាទីទេ។ "
                        + "សូមពិនិត្យអ៊ីនធឺណិត និង App Check ហើយសាកល្បងម្ដងទៀត។");
                status.announceForAccessibility(status.getText());
                testButton.setEnabled(true);
            }
        };
        mainHandler.postDelayed(translationWatchdog, 110000);

        new Thread(() -> {
            try {
                CloudDubbingClient client = new CloudDubbingClient();
                String khmer = client.translate("Hello, how are you today?", "en");
                runOnUiThread(() -> {
                    if (!testRunning || testGeneration != runId) return;
                    mainHandler.removeCallbacks(translationWatchdog);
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
                runOnUiThread(() -> {
                    if (!testRunning || testGeneration != runId) return;
                    playTestAudio(output);
                });
            } catch (Exception error) {
                String reason = error.getMessage() == null
                        ? error.getClass().getSimpleName() : error.getMessage();
                runOnUiThread(() -> {
                    if (!testRunning || testGeneration != runId) return;
                    mainHandler.removeCallbacks(translationWatchdog);
                    testRunning = false;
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
                testRunning = false;
                status.announceForAccessibility(status.getText());
                testButton.setEnabled(true);
                releasePlayer();
            });
            player.setOnErrorListener((mp, what, extra) -> {
                status.setText("បង្កើតសំឡេងបាន ប៉ុន្តែចាក់សំឡេងមិនបាន។ កំហុស MediaPlayer: "
                        + what + "/" + extra);
                status.announceForAccessibility(status.getText());
                testRunning = false;
                testButton.setEnabled(true);
                releasePlayer();
                return true;
            });
            player.prepareAsync();
        } catch (Exception error) {
            status.setText("បង្កើតសំឡេងបាន ប៉ុន្តែចាក់មិនបាន៖ " + error.getMessage());
            status.announceForAccessibility(status.getText());
            testRunning = false;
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
        testGeneration++;
        testRunning = false;
        mainHandler.removeCallbacksAndMessages(null);
        releasePlayer();
        super.onDestroy();
    }
}