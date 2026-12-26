package com.kula.dubbing;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Khmer-first workflow launcher. The file-dubbing workflow opens the existing
 * implementation; unfinished workflows are identified honestly and never
 * presented as working controls.
 */
public final class WorkflowHomeActivity extends Activity {
    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(24), dp(20), dp(24));
        content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

        TextView title = new TextView(this);
        title.setText("Kula Dubbing");
        title.setTextSize(28);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        content.addView(title);

        TextView intro = new TextView(this);
        intro.setText("ជ្រើសរើសរបៀបបកប្រែ និងបញ្ចូលសំឡេង។ កម្មវិធីផ្តោតលើភាសាខ្មែរ និងគាំទ្រ TalkBack។");
        intro.setTextSize(18);
        intro.setPadding(0, dp(10), 0, dp(20));
        content.addView(intro);

        addWorkflow(content, "បកប្រែឯកសារវីដេអូ ឬសំឡេង",
                "ជ្រើសរើសឯកសារ ស្គាល់សំឡេង បកប្រែ និងបង្កើតសំឡេងខ្មែរ។", () ->
                startActivity(new Intent(this, MainActivity.class)));

        addWorkflow(content, "តេស្ត Firebase និងសំឡេងខ្មែរ",
                "សាកល្បងការបកប្រែ Gemini និងការបង្កើតសំឡេងខ្មែរដោយមិនចាំបាច់ជ្រើសរើសឯកសារ។", () ->
                startActivity(new Intent(this, FirebaseDiagnosticsActivity.class)));

        addWorkflow(content, "បកប្រែសំឡេងផ្ទាល់ (Live Voice)",
                "មិនទាន់ភ្ជាប់សេវា Live និងមិនទាន់អាចដំណើរការបកប្រែផ្ទាល់បានទេ។", () ->
                showStatus("Live Voice", "មុខងារនេះកំពុងអភិវឌ្ឍ។ វាត្រូវការសេវា Live ខាងម៉ាស៊ីនមេ និងការសាកល្បងសំឡេងផ្ទាល់ មុនពេលបើកប្រើ។"));

        addWorkflow(content, "បកប្រែសំឡេងពីកម្មវិធីផ្សេង",
                "មុខងារចាប់យកសំឡេងពីកម្មវិធីផ្សេងមិនទាន់បានអនុវត្ត។", () ->
                showStatus("Dub Another App", "មុខងារនេះមិនទាន់ដំណើរការទេ។ ត្រូវរៀបចំការអនុញ្ញាតចាប់យកសំឡេងប្រព័ន្ធ និងសាកល្បងលើ Android ជាមុន។"));

        addWorkflow(content, "បកប្រែសំឡេងតាមគេហទំព័រ",
                "មុខងារគេហទំព័រមិនទាន់បានភ្ជាប់។", () ->
                showStatus("Dub Website", "មុខងារនេះកំពុងរង់ចាំការអនុវត្តផ្នែក Browser និងសំឡេងផ្ទាល់។"));

        addWorkflow(content, "DubTheater — កែសម្រួលពេលវេលា និងសំឡេង",
                "បើកការងារវីដេអូ រួចស្គាល់សំឡេង ដើម្បីកែអត្ថបទ ពេលវេលា និងអ្នកនិយាយតាម Timeline។", () -> {
                    Intent theater = new Intent(this, MainActivity.class);
                    theater.putExtra(MainActivity.EXTRA_OPEN_DUB_THEATER, true);
                    startActivity(theater);
                });

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content);
        setContentView(scroll);
    }

    private void addWorkflow(LinearLayout parent, String title, String description, Runnable action) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(title + "\n" + description);
        button.setTextSize(17);
        button.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
        button.setPadding(dp(16), dp(14), dp(16), dp(14));
        button.setMinHeight(dp(76));
        button.setContentDescription(title + ". " + description);
        button.setOnClickListener(view -> action.run());
        parent.addView(button, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        View gap = new View(this);
        parent.addView(gap, new LinearLayout.LayoutParams(1, dp(10)));
    }

    private void showStatus(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("យល់ព្រម", null)
                .show();
    }
}
