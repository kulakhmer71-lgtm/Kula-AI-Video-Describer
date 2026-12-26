package com.kula.dubbing;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;
import android.widget.MediaController;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    public static final String EXTRA_OPEN_DUB_THEATER = "com.kula.dubbing.OPEN_DUB_THEATER";
    private static final int REQUEST_VIDEO = 4101;
    private static final int REQUEST_SAVE_AUDIO = 4102;
    private static final int REQUEST_SAVE_VIDEO = 4103;
    private boolean openTimelineWhenReady;
    private TextView status;
    private TextView selectedFile;
    private VideoView sourceVideoPlayer;
    private Button playSourceVideoButton;
    private MediaController sourceVideoController;
    private Button sourceLanguageButton;
    private Button extractAudioButton;
    private Button downloadAsrButton;
    private Button transcribeButton;
    private TextView transcriptResult;
    private Button editTimelineButton;
    private Button autoSpeakerButton;
    private Button createDubbingButton;
    private Button playDubbingButton;
    private Button saveDubbingButton;
    private Button saveDubVideoButton;
    private TextView translatedResult;
    private Spinner voiceSelector;
    private Spinner speakerBVoiceSelector;
    private Spinner speakerCVoiceSelector;
    private Spinner originalAudioMixSelector;
    private SeekBar speakingRateBar;
    private TextView speakingRateLabel;
    private String transcriptText = "";
    private java.io.File dubbedAudioFile;
    private Uri selectedVideoUri;
    private java.io.File normalizedAudioFile;
    private java.io.File selectedAsrModel;
    private volatile long lastModelProgressMb = -1;
    private LanguageCatalog.LanguageOption selectedLanguage;
    private boolean autoDetectSourceLanguage = true;
    private String detectedSourceLanguageCode = "";
    private boolean selectedMediaIsVideo;
    // Invalidates background work when the selected file or source language changes.
    private long workflowGeneration;
    private volatile boolean systemKhmerTtsReady;
    private static final String[] REFERENCE_TTS_VOICES = new String[]{
            "Kore","Achernar","Achird","Algenib","Algieba","Alnilam","Aoede","Autonoe",
            "Callirrhoe","Charon","Despina","Enceladus","Erinome","Fenrir","Gacrux",
            "Iapetus","Laomedeia","Leda","Orus","Puck","Pulcherrima","Rasalgethi",
            "Sadachbia","Sadaltager","Schedar","Sulafat","Umbriel","Vindemiatrix",
            "Zephyr","Zubenelgenubi"
    };


    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        openTimelineWhenReady = getIntent().getBooleanExtra(EXTRA_OPEN_DUB_THEATER, false);
        selectedLanguage = LanguageCatalog.all().get(4);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(24 * getResources().getDisplayMetrics().density);
        root.setPadding(pad,pad,pad,pad);
        root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        TextView title = new TextView(this);
        title.setText(R.string.home_title); title.setTextSize(26);
        title.setTypeface(null,android.graphics.Typeface.BOLD);
        if(android.os.Build.VERSION.SDK_INT>=28) title.setAccessibilityHeading(true);
        root.addView(title);
        TextView intro = new TextView(this);
        intro.setText(R.string.home_intro); intro.setTextSize(18);
        intro.setPadding(0,pad/2,0,pad); root.addView(intro);

        addStepHeading(root, R.string.dub_step_1);
        sourceLanguageButton = new Button(this);
        updateLanguageButton();
        sourceLanguageButton.setOnClickListener(v -> showLanguagePicker());
        root.addView(sourceLanguageButton);

        Button chooseVideo = new Button(this);
        chooseVideo.setText(R.string.choose_media);
        chooseVideo.setOnClickListener(v -> openVideoPicker()); root.addView(chooseVideo);

        TextView videoPreviewHeading = new TextView(this);
        videoPreviewHeading.setText(R.string.video_preview_heading);
        videoPreviewHeading.setTextSize(20);
        videoPreviewHeading.setTypeface(null, android.graphics.Typeface.BOLD);
        videoPreviewHeading.setVisibility(View.GONE);
        root.addView(videoPreviewHeading);
        sourceVideoPlayer = new VideoView(this);
        sourceVideoPlayer.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(220)));
        sourceVideoPlayer.setBackgroundColor(android.graphics.Color.BLACK);
        sourceVideoPlayer.setContentDescription(getString(R.string.video_preview_description));
        sourceVideoPlayer.setVisibility(View.GONE);
        sourceVideoController = new MediaController(this);
        sourceVideoController.setAnchorView(sourceVideoPlayer);
        sourceVideoPlayer.setMediaController(sourceVideoController);
        sourceVideoPlayer.setOnPreparedListener(mp -> {
            playSourceVideoButton.setEnabled(true);
            sourceVideoPlayer.seekTo(1);
        });
        sourceVideoPlayer.setOnCompletionListener(mp -> {
            playSourceVideoButton.setText(R.string.play_source_video);
            sourceVideoPlayer.seekTo(1);
        });
        sourceVideoPlayer.setOnErrorListener((mp, what, extra) -> {
            playSourceVideoButton.setEnabled(false);
            status.setText(R.string.video_playback_failed);
            status.announceForAccessibility(getString(R.string.video_playback_failed));
            return true;
        });
        root.addView(sourceVideoPlayer);
        playSourceVideoButton = new Button(this);
        playSourceVideoButton.setText(R.string.play_source_video);
        playSourceVideoButton.setEnabled(false);
        playSourceVideoButton.setVisibility(View.GONE);
        playSourceVideoButton.setOnClickListener(v -> {
            if (sourceVideoPlayer.isPlaying()) {
                sourceVideoPlayer.pause();
                playSourceVideoButton.setText(R.string.play_source_video);
            } else {
                sourceVideoPlayer.start();
                playSourceVideoButton.setText(R.string.pause_source_video);
            }
        });
        root.addView(playSourceVideoButton);

        addStepHeading(root, R.string.dub_step_2);
        extractAudioButton = new Button(this);
        extractAudioButton.setText(R.string.extract_audio);
        extractAudioButton.setEnabled(false);
        extractAudioButton.setOnClickListener(v -> extractSelectedAudio());
        root.addView(extractAudioButton);

        addStepHeading(root, R.string.dub_step_3);
        downloadAsrButton = new Button(this);
        downloadAsrButton.setText(R.string.download_asr_model);
        downloadAsrButton.setOnClickListener(v -> downloadSelectedAsrModel());
        root.addView(downloadAsrButton);

        transcribeButton = new Button(this);
        transcribeButton.setText(R.string.transcribe_audio);
        transcribeButton.setEnabled(false);
        transcribeButton.setOnClickListener(v -> transcribeSelectedAudio());
        root.addView(transcribeButton);

        selectedFile = new TextView(this);
        selectedFile.setText(R.string.no_video_selected); selectedFile.setTextSize(16);
        selectedFile.setPadding(0,pad/2,0,pad/2); root.addView(selectedFile);
        addUnavailableMode(root,R.string.live_dubbing,R.string.live_not_ready);
        status = new TextView(this);
        status.setText(R.string.status_scaffold); status.setTextSize(16);
        status.setPadding(0,pad,0,0);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);

        addStepHeading(root, R.string.dub_step_4);
        TextView transcriptHeading = new TextView(this);
        transcriptHeading.setText(R.string.transcript_heading);
        transcriptHeading.setTextSize(20);
        transcriptHeading.setTypeface(null, android.graphics.Typeface.BOLD);
        if (android.os.Build.VERSION.SDK_INT >= 28) transcriptHeading.setAccessibilityHeading(true);
        root.addView(transcriptHeading);

        transcriptResult = new TextView(this);
        transcriptResult.setText(R.string.transcript_empty);
        transcriptResult.setTextSize(18);
        transcriptResult.setPadding(0, pad / 2, 0, pad);
        transcriptResult.setTextIsSelectable(true);
        root.addView(transcriptResult);
        editTimelineButton = new Button(this);
        editTimelineButton.setText(R.string.edit_timeline);
        editTimelineButton.setEnabled(false);
        editTimelineButton.setOnClickListener(v -> openDubTimelineEditor());
        root.addView(editTimelineButton);
        autoSpeakerButton = new Button(this);
        autoSpeakerButton.setText("ស្គាល់អ្នកនិយាយដោយស្វ័យប្រវត្តិ");
        autoSpeakerButton.setEnabled(false);
        autoSpeakerButton.setOnClickListener(v -> detectSpeakersAutomatically());
        root.addView(autoSpeakerButton);

        addStepHeading(root, R.string.dub_step_5);
        TextView translatedHeading = new TextView(this);
        translatedHeading.setText(R.string.khmer_translation_heading);
        translatedHeading.setTextSize(20);
        translatedHeading.setTypeface(null, android.graphics.Typeface.BOLD);
        if (android.os.Build.VERSION.SDK_INT >= 28) translatedHeading.setAccessibilityHeading(true);
        root.addView(translatedHeading);
        translatedResult = new TextView(this);
        translatedResult.setText(R.string.translated_text_empty);
        translatedResult.setTextSize(18);
        translatedResult.setTextIsSelectable(true);
        root.addView(translatedResult);

        addStepHeading(root, R.string.dub_step_6);
        TextView voiceLabel = new TextView(this);
        voiceLabel.setText(R.string.khmer_voice_label);
        voiceLabel.setTextSize(18);
        root.addView(voiceLabel);
        voiceSelector = new Spinner(this);
        setVoiceOptions(voiceSelector, java.util.Collections.singletonList("កំពុងពិនិត្យសំឡេងខ្មែរ..."));
        root.addView(voiceSelector);

        TextView speakerBLabel = new TextView(this);
        speakerBLabel.setText("សំឡេងសម្រាប់អ្នកនិយាយ B");
        speakerBLabel.setTextSize(18);
        root.addView(speakerBLabel);
        speakerBVoiceSelector = new Spinner(this);
        setVoiceOptions(speakerBVoiceSelector, java.util.Collections.singletonList("កំពុងពិនិត្យសំឡេងខ្មែរ..."));
        root.addView(speakerBVoiceSelector);

        TextView speakerCLabel = new TextView(this);
        speakerCLabel.setText("សំឡេងសម្រាប់អ្នកនិយាយ C");
        speakerCLabel.setTextSize(18);
        root.addView(speakerCLabel);
        speakerCVoiceSelector = new Spinner(this);
        setVoiceOptions(speakerCVoiceSelector, java.util.Collections.singletonList("កំពុងពិនិត្យសំឡេងខ្មែរ..."));
        root.addView(speakerCVoiceSelector);

        TextView mixLabel = new TextView(this);
        mixLabel.setText(R.string.original_audio_mix_label);
        mixLabel.setTextSize(18);
        root.addView(mixLabel);
        originalAudioMixSelector = new Spinner(this);
        String[] mixModes = new String[]{getString(R.string.mix_original_muted), getString(R.string.mix_equal), getString(R.string.mix_original_lower)};
        ArrayAdapter<String> mixAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, mixModes);
        mixAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        originalAudioMixSelector.setAdapter(mixAdapter);
        originalAudioMixSelector.setSelection(2);
        root.addView(originalAudioMixSelector);

        speakingRateLabel = new TextView(this);
        speakingRateLabel.setText(getString(R.string.speaking_rate_value, 105));
        speakingRateLabel.setTextSize(18);
        root.addView(speakingRateLabel);
        speakingRateBar = new SeekBar(this);
        speakingRateBar.setMin(50);
        speakingRateBar.setMax(200);
        speakingRateBar.setProgress(105);
        speakingRateBar.setContentDescription(getString(R.string.speaking_rate_label));
        speakingRateBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int value = Math.max(50, progress);
                speakingRateLabel.setText(getString(R.string.speaking_rate_value, value));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        root.addView(speakingRateBar);

        addStepHeading(root, R.string.dub_step_7);
        createDubbingButton = new Button(this);
        createDubbingButton.setText(R.string.create_khmer_dub);
        createDubbingButton.setEnabled(false);
        createDubbingButton.setOnClickListener(v -> createKhmerDub());
        root.addView(createDubbingButton);

        playDubbingButton = new Button(this);
        playDubbingButton.setText(R.string.play_khmer_dub);
        playDubbingButton.setEnabled(false);
        playDubbingButton.setOnClickListener(v -> playKhmerDub());
        root.addView(playDubbingButton);

        saveDubbingButton = new Button(this);
        saveDubbingButton.setText(R.string.save_khmer_dub);
        saveDubbingButton.setEnabled(false);
        saveDubbingButton.setOnClickListener(v -> saveKhmerDub());
        root.addView(saveDubbingButton);

        saveDubVideoButton = new Button(this);
        saveDubVideoButton.setText(R.string.save_dubbed_video);
        saveDubVideoButton.setEnabled(false);
        saveDubVideoButton.setOnClickListener(v -> saveDubbedVideo());
        root.addView(saveDubVideoButton);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
        refreshAsrControls();
        loadSystemKhmerVoices();
    }

    private void setVoiceOptions(Spinner spinner, List<String> voices) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, voices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    private void loadSystemKhmerVoices() {
        new Thread(() -> {
            List<String> localVoices = java.util.Collections.emptyList();
            try (AndroidSystemTtsEngine engine = new AndroidSystemTtsEngine(getApplicationContext())) {
                localVoices = engine.getAvailableKhmerVoices();
            } catch (Exception ignored) {}
            final List<String> installedKhmerVoices = localVoices;
            CloudDubbingClient cloud = new CloudDubbingClient();
            final boolean cloudConfigured = cloud.isConfigured();
            runOnUiThread(() -> {
                List<String> choices = cloudConfigured
                        ? java.util.Arrays.asList(REFERENCE_TTS_VOICES)
                        : installedKhmerVoices;
                systemKhmerTtsReady = cloudConfigured || !installedKhmerVoices.isEmpty();
                if (choices.isEmpty()) {
                    String unavailable = "មិនមានម៉ាស៊ីន TTS ខ្មែរដែលអាចប្រើបាន";
                    setVoiceOptions(voiceSelector, java.util.Collections.singletonList(unavailable));
                    setVoiceOptions(speakerBVoiceSelector, java.util.Collections.singletonList(unavailable));
                    setVoiceOptions(speakerCVoiceSelector, java.util.Collections.singletonList(unavailable));
                    createDubbingButton.setEnabled(false);
                    status.setText(unavailable + "។ Cloud TTS នឹងដំណើរការបន្ទាប់ពីភ្ជាប់ Firebase។");
                    status.announceForAccessibility(status.getText());
                    return;
                }
                setVoiceOptions(voiceSelector, choices);
                setVoiceOptions(speakerBVoiceSelector, choices);
                setVoiceOptions(speakerCVoiceSelector, choices);
                if (choices.size() > 1) speakerBVoiceSelector.setSelection(1);
                if (choices.size() > 2) speakerCVoiceSelector.setSelection(2);
                createDubbingButton.setEnabled(transcriptText != null && !transcriptText.isEmpty());
                String message = cloudConfigured
                        ? "បានត្រៀម Cloud proxyTTS និងសំឡេង DubMog reference ចំនួន " + choices.size() + " ជម្រើស"
                        : "រកឃើញសំឡេងខ្មែរ Android TTS ចំនួន " + choices.size() + " សំឡេង។ Cloud proxyTTS នៅរង់ចាំការកំណត់ Firebase។";
                status.setText(message);
                status.announceForAccessibility(message);
            });
        }, "KulaKhmerTtsDiscovery").start();
    }

    private void addStepHeading(LinearLayout parent, int textResource) {
        TextView heading = new TextView(this);
        heading.setText(textResource);
        heading.setTextSize(20);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.setPadding(0, dp(18), 0, dp(8));
        if (android.os.Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        parent.addView(heading);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void updateLanguageButton() {
        String label = autoDetectSourceLanguage
                ? getString(R.string.source_language_auto)
                : getString(R.string.source_language_selected, selectedLanguage.displayName());
        sourceLanguageButton.setText(label);
        sourceLanguageButton.setContentDescription(label + ". "
                + getString(R.string.source_language_picker_hint));
    }

    private void showLanguagePicker() {
        List<LanguageCatalog.LanguageOption> languages = LanguageCatalog.all();
        String[] labels = new String[languages.size() + 1];
        labels[0] = getString(R.string.source_language_auto_option);
        int selected = autoDetectSourceLanguage ? 0 : 1;
        for (int i = 0; i < languages.size(); i++) {
            labels[i + 1] = languages.get(i).displayName();
            if (!autoDetectSourceLanguage
                    && languages.get(i).localeTag.equals(selectedLanguage.localeTag)) selected = i + 1;
        }
        new AlertDialog.Builder(this).setTitle(R.string.source_language_title)
            .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                workflowGeneration++;
                detectedSourceLanguageCode = "";
                if (which == 0) {
                    autoDetectSourceLanguage = true;
                } else {
                    autoDetectSourceLanguage = false;
                    selectedLanguage = languages.get(which - 1);
                }
                updateLanguageButton();
                transcriptText = "";
                transcriptResult.setText(R.string.transcript_empty);
                translatedResult.setText(R.string.translated_text_empty);
                createDubbingButton.setEnabled(false);
                playDubbingButton.setEnabled(false);
                saveDubbingButton.setEnabled(false);
                saveDubVideoButton.setEnabled(false);
                refreshAsrControls();
                String message = autoDetectSourceLanguage
                        ? getString(R.string.source_language_auto_enabled)
                        : getString(R.string.source_language_changed, selectedLanguage.displayName());
                if (!autoDetectSourceLanguage && selectedLanguage.recognizerCode == null) {
                    message = getString(R.string.asr_language_not_supported);
                }
                status.setText(message);
                status.announceForAccessibility(message);
                dialog.dismiss();
            }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void openVideoPicker() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"video/*", "audio/*"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(intent,REQUEST_VIDEO);}
        catch(Exception e){status.setText(R.string.file_picker_unavailable);}
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if (requestCode == REQUEST_SAVE_AUDIO) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null && dubbedAudioFile != null) {
                copyDubToUri(data.getData());
            }
            return;
        }
        if (requestCode == REQUEST_SAVE_VIDEO) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                exportDubbedVideo(data.getData());
            }
            return;
        }
        if(requestCode!=REQUEST_VIDEO||resultCode!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        workflowGeneration++;
        selectedVideoUri = uri;
        String selectedMime = getContentResolver().getType(uri);
        selectedMediaIsVideo = selectedMime != null && selectedMime.toLowerCase(Locale.ROOT).startsWith("video/");
        if (selectedMediaIsVideo) {
            sourceVideoPlayer.setVisibility(View.VISIBLE);
            playSourceVideoButton.setVisibility(View.VISIBLE);
            playSourceVideoButton.setEnabled(false);
            playSourceVideoButton.setText(R.string.play_source_video);
            sourceVideoPlayer.setVideoURI(uri);
        } else {
            sourceVideoPlayer.stopPlayback();
            sourceVideoPlayer.setVisibility(View.GONE);
            playSourceVideoButton.setVisibility(View.GONE);
            playSourceVideoButton.setEnabled(false);
        }
        normalizedAudioFile = null;
        transcriptText = "";
        editTimelineButton.setEnabled(false);
        dubbedAudioFile = null;
        transcriptResult.setText(R.string.transcript_empty);
        translatedResult.setText(R.string.translated_text_empty);
        playDubbingButton.setEnabled(false);
        saveDubbingButton.setEnabled(false);
        saveDubVideoButton.setEnabled(false);
        createDubbingButton.setEnabled(false);
        extractAudioButton.setEnabled(true);
        try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(SecurityException ignored){}
        String name=getDisplayName(uri),duration=getVideoDuration(uri);
        selectedFile.setText(getString(R.string.selected_media,name,duration));
        status.setText(R.string.video_selected_not_processed);
        status.announceForAccessibility(getString(R.string.video_selected_announcement,name));
    }

    private void extractSelectedAudio() {
        if (selectedVideoUri == null) return;
        final Uri source = selectedVideoUri;
        final long generation = workflowGeneration;
        extractAudioButton.setEnabled(false);
        status.setText(R.string.audio_extracting);
        status.announceForAccessibility(getString(R.string.audio_extracting));
        new Thread(() -> {
            try {
                String outputName = "audio_" + System.currentTimeMillis();
                java.io.File audio = PcmAudioConverter.convertTo16kMonoWav(this, source, outputName);
                runOnUiThread(() -> {
                    if (generation != workflowGeneration || !source.equals(selectedVideoUri)) return;
                    normalizedAudioFile = audio;
                    String message = getString(R.string.audio_pcm_ready, audio.length());
                    status.setText(message);
                    status.announceForAccessibility(message);
                    extractAudioButton.setEnabled(true);
                    refreshAsrControls();
                });
            } catch (Exception e) {
                final boolean noTrack = e.getMessage() != null && e.getMessage().contains("NO_AUDIO_TRACK");
                runOnUiThread(() -> {
                    if (generation != workflowGeneration || !source.equals(selectedVideoUri)) return;
                    status.setText(noTrack ? R.string.audio_extract_no_track : R.string.audio_extract_failed);
                    status.announceForAccessibility(status.getText());
                    // Never leave the extraction action disabled after a codec,
                    // provider, permission, or unexpected runtime failure.
                    extractAudioButton.setEnabled(true);
                });
            }
        }, "KulaAudioExtract").start();
    }


    private void refreshAsrControls() {
        boolean supported = autoDetectSourceLanguage || selectedLanguage.recognizerCode != null;
        if (!autoDetectSourceLanguage && selectedLanguage.localeTag.equals("km-KH")) {
            selectedAsrModel = AsrModelDownloader.getKhmerModelIfInstalled(this);
        } else {
            selectedAsrModel = AsrModelDownloader.getMultilingualModelIfInstalled(this);
        }
        downloadAsrButton.setEnabled(supported && selectedAsrModel == null);
        transcribeButton.setEnabled(supported && normalizedAudioFile != null && selectedAsrModel != null);
        downloadAsrButton.setContentDescription(supported
                ? getString(R.string.download_asr_model)
                : getString(R.string.asr_language_not_supported));
    }

    private void downloadSelectedAsrModel() {
        if (!autoDetectSourceLanguage && selectedLanguage.recognizerCode == null) {
            status.setText(R.string.asr_language_not_supported);
            return;
        }
        final boolean khmer = !autoDetectSourceLanguage && selectedLanguage.localeTag.equals("km-KH");
        lastModelProgressMb = -1;
        downloadAsrButton.setEnabled(false);
        status.setText(R.string.asr_model_downloading);
        status.announceForAccessibility(getString(R.string.asr_model_downloading));
        new Thread(() -> {
            try {
                java.io.File model = khmer
                        ? AsrModelDownloader.downloadKhmerModel(this,
                            (downloaded, total) -> announceModelProgress(downloaded, total))
                        : AsrModelDownloader.downloadMultilingualModel(this,
                            (downloaded, total) -> announceModelProgress(downloaded, total));
                runOnUiThread(() -> {
                    selectedAsrModel = model;
                    status.setText(R.string.asr_model_ready);
                    status.announceForAccessibility(getString(R.string.asr_model_ready));
                    refreshAsrControls();
                });
            } catch (java.io.IOException e) {
                runOnUiThread(() -> {
                    status.setText(getString(R.string.asr_model_download_failed, e.getMessage()));
                    status.announceForAccessibility(status.getText());
                    refreshAsrControls();
                });
            }
        }, "KulaAsrModelDownload").start();
    }

    private void announceModelProgress(long downloaded, long total) {
        final long downloadedMb = downloaded / (1024 * 1024);
        final long totalMb = total > 0 ? total / (1024 * 1024) : 0;
        if (downloadedMb == lastModelProgressMb || downloadedMb % 5 != 0) return;
        lastModelProgressMb = downloadedMb;
        runOnUiThread(() -> status.setText(getString(
                R.string.asr_model_progress, downloadedMb, totalMb)));
    }

    private void transcribeSelectedAudio() {
        if (normalizedAudioFile == null || selectedAsrModel == null
                || (!autoDetectSourceLanguage && selectedLanguage.recognizerCode == null)) return;
        transcribeButton.setEnabled(false);
        status.setText(R.string.asr_transcribing);
        status.announceForAccessibility(getString(R.string.asr_transcribing));
        final long generation = workflowGeneration;
        final boolean autoDetection = autoDetectSourceLanguage;
        final String language = autoDetection ? "auto" : selectedLanguage.recognizerCode;
        final java.io.File wav = normalizedAudioFile;
        final java.io.File model = selectedAsrModel;
        new Thread(() -> {
            try {
                OfflineWhisperEngine.TranscriptionResult result =
                        OfflineWhisperEngine.transcribeWavWithDetection(wav, model, language);
                runOnUiThread(() -> {
                    if (generation != workflowGeneration || wav != normalizedAudioFile
                            || autoDetection != autoDetectSourceLanguage
                            || (!autoDetection && !language.equals(selectedLanguage.recognizerCode))) return;
                    transcriptText = result.transcript.trim();
                    detectedSourceLanguageCode = result.detectedLanguageCode == null
                            ? "" : result.detectedLanguageCode;
                    editTimelineButton.setEnabled(!transcriptText.isEmpty());
                    autoSpeakerButton.setEnabled(!transcriptText.isEmpty() && normalizedAudioFile != null);
                    translatedResult.setText(R.string.translated_text_empty);
                    transcriptResult.setText(transcriptText.isEmpty()
                            ? getString(R.string.transcript_no_speech) : transcriptText);
                    String completionMessage;
                    if (autoDetection) {
                        completionMessage = detectedSourceLanguageCode.isEmpty()
                                ? getString(R.string.asr_language_detection_uncertain)
                                : getString(R.string.asr_transcription_complete_detected,
                                    LanguageCatalog.displayNameForRecognizerCode(detectedSourceLanguageCode));
                    } else {
                        completionMessage = getString(R.string.asr_transcription_complete);
                    }
                    status.setText(completionMessage);
                    createDubbingButton.setEnabled(!transcriptText.isEmpty() && systemKhmerTtsReady);
                    status.announceForAccessibility(completionMessage);
                    refreshAsrControls();
                    if (openTimelineWhenReady && !transcriptText.isEmpty()) {
                        openTimelineWhenReady = false;
                        openDubTimelineEditor();
                    }
                });
            } catch (java.io.IOException | UnsatisfiedLinkError e) {
                runOnUiThread(() -> {
                    if (generation != workflowGeneration || wav != normalizedAudioFile
                            || autoDetection != autoDetectSourceLanguage
                            || (!autoDetection && !language.equals(selectedLanguage.recognizerCode))) return;
                    status.setText(getString(R.string.asr_transcription_failed, e.getMessage()));
                    status.announceForAccessibility(status.getText());
                    refreshAsrControls();
                });
            }
        }, "KulaOfflineASR").start();
    }


    private void detectSpeakersAutomatically() {
        if (normalizedAudioFile == null || transcriptText == null || transcriptText.trim().isEmpty()) {
            status.setText("សូមជ្រើសឯកសារ និងបម្លែងសំឡេងទៅជាអត្ថបទជាមុនសិន។");
            status.announceForAccessibility(status.getText());
            return;
        }
        autoSpeakerButton.setEnabled(false);
        status.setText("កំពុងរៀបចំប្រព័ន្ធស្គាល់អ្នកនិយាយ...");
        status.announceForAccessibility(status.getText());
        final long generation = workflowGeneration;
        final java.io.File wav = normalizedAudioFile;
        final String originalTranscript = transcriptText;
        new Thread(() -> {
            try {
                java.io.File[] models = OfflineSpeakerDiarizationEngine.ensureModels(
                        getApplicationContext(), (stage, percent) -> {
                            if (percent == 0 || percent == 100 || percent % 10 == 0) {
                                runOnUiThread(() -> {
                                    if (generation == workflowGeneration && wav == normalizedAudioFile) {
                                        String label = "DOWNLOADING_SEGMENTATION".equals(stage)
                                                ? "ម៉ូដែលបែងចែកសំឡេងអ្នកនិយាយ"
                                                : "ម៉ូដែលស្គាល់លក្ខណៈសំឡេងអ្នកនិយាយ";
                                        status.setText("កំពុងទាញយក " + label + "៖ " + percent + "%");
                                    }
                                });
                            }
                        });
                List<OfflineSpeakerDiarizationEngine.SpeakerTurn> turns =
                        OfflineSpeakerDiarizationEngine.diarizeWav(wav, models[0], models[1]);
                String adjusted = OfflineSpeakerDiarizationEngine.applyToTranscript(originalTranscript, turns);
                runOnUiThread(() -> {
                    if (generation != workflowGeneration || wav != normalizedAudioFile) return;
                    transcriptText = adjusted;
                    transcriptResult.setText(adjusted);
                    createDubbingButton.setEnabled(!adjusted.trim().isEmpty() && systemKhmerTtsReady);
                    status.setText(turns.isEmpty()
                            ? "មិនអាចកំណត់អ្នកនិយាយបានច្បាស់ទេ។ អ្នកអាចកែ Speaker ដោយដៃក្នុង Timeline។"
                            : "ការស្គាល់អ្នកនិយាយបានបញ្ចប់។ សូមពិនិត្យ Speaker A/B/C មុនបង្កើតសំឡេងខ្មែរ។");
                    status.announceForAccessibility(status.getText());
                    autoSpeakerButton.setEnabled(true);
                });
            } catch (Exception | UnsatisfiedLinkError error) {
                runOnUiThread(() -> {
                    if (generation != workflowGeneration || wav != normalizedAudioFile) return;
                    status.setText("មិនអាចស្គាល់អ្នកនិយាយបានទេ៖ " + error.getMessage());
                    status.announceForAccessibility(status.getText());
                    autoSpeakerButton.setEnabled(true);
                });
            }
        }, "KulaSpeakerDiarization").start();
    }


    private void openDubTimelineEditor() {
        if (transcriptText == null || transcriptText.trim().isEmpty()) {
            status.setText(R.string.transcript_empty);
            status.announceForAccessibility(getString(R.string.transcript_empty));
            return;
        }
        DubTimelineEditor.show(this, transcriptText, normalizedAudioFile, edited -> {
            transcriptText = edited;
            transcriptResult.setText(edited);
            createDubbingButton.setEnabled(!edited.isEmpty() && systemKhmerTtsReady);
            status.setText(R.string.timeline_saved);
            status.announceForAccessibility(getString(R.string.timeline_saved));
        });
    }

    private void createKhmerDub() {
        if (!systemKhmerTtsReady) {
            status.setText("មិនមានសំឡេងខ្មែរ Android TTS ដែលអាចប្រើបាន។ សូមដំឡើងសំឡេង km-KH ក្នុងម៉ាស៊ីន Android ជាមុន។");
            status.announceForAccessibility(status.getText());
            return;
        }
        if (normalizedAudioFile == null || transcriptText.isEmpty()) {
            status.setText(R.string.dub_missing_source);
            return;
        }
        // Firebase AI Logic uses the configured Firebase project directly; no Functions URL is needed.
        CloudDubbingClient cloud = new CloudDubbingClient();
        if (!cloud.isConfigured()) {
            status.setText(R.string.dub_backend_not_configured);
            status.announceForAccessibility(getString(R.string.dub_backend_not_configured));
            return;
        }
        createDubbingButton.setEnabled(false);
        playDubbingButton.setEnabled(false);
        saveDubbingButton.setEnabled(false);
        saveDubVideoButton.setEnabled(false);
        status.setText(R.string.dub_pipeline_starting);
        status.announceForAccessibility(getString(R.string.dub_pipeline_starting));
        // Tie this cloud job to the exact file/language selection that started it.
        // Selecting another file or source language increments workflowGeneration.
        final long jobGeneration = workflowGeneration;
        java.io.File source = normalizedAudioFile;
        String transcript = transcriptText;
        String language = autoDetectSourceLanguage ? "auto" : selectedLanguage.translationCode;
        String voice = (String) voiceSelector.getSelectedItem();
        double rate = speakingRateBar.getProgress() / 100.0;
        int mixMode = originalAudioMixSelector.getSelectedItemPosition();
        float originalGain = mixMode == 0 ? 0.0f : mixMode == 1 ? 0.55f : 0.20f;
        float voiceGain = mixMode == 1 ? 0.55f : 0.92f;
        translatedResult.setText(R.string.translated_text_empty);
        new Thread(() -> {
            try {
                java.io.File directory = new java.io.File(getCacheDir(), "dubbed");
                if (!directory.exists() && !directory.mkdirs()) throw new java.io.IOException("DUB_OUTPUT_DIR_FAILED");
                java.io.File output = new java.io.File(directory, "Kula-Dubbing-" + System.currentTimeMillis() + ".wav");
                java.io.File result;
                AndroidSystemTtsEngine localTts = null;
                try { localTts = new AndroidSystemTtsEngine(getApplicationContext()); }
                catch (Exception ignored) {}
                try (TtsEngine ttsEngine = new PreferredTtsEngine(cloud, localTts)) {
                    result = DubFilePipeline.create(source, transcript, language, output,
                        new String[]{voice, (String) speakerBVoiceSelector.getSelectedItem(), (String) speakerCVoiceSelector.getSelectedItem()},
                        rate, originalGain, voiceGain, cloud, ttsEngine,
                        new DubFilePipeline.Progress() {
                            @Override public void update(int current, int total, String stage) {
                                runOnUiThread(() -> {
                                    if (jobGeneration != workflowGeneration) return;
                                    String message = getString(R.string.dub_pipeline_progress, current, total,
                                            stage.equals("TRANSLATING") ? getString(R.string.dub_stage_translate)
                                            : stage.equals("SYNTHESIZING") ? getString(R.string.dub_stage_speech)
                                            : getString(R.string.dub_stage_mix));
                                    status.setText(message);
                                });
                            }
                            @Override public void onTranslated(String sourceText, String khmerText) {
                                runOnUiThread(() -> {
                                    if (jobGeneration != workflowGeneration) return;
                                    CharSequence old = translatedResult.getText();
                                    String updated = old.toString().equals(getString(R.string.translated_text_empty))
                                            ? khmerText : old + "\n" + khmerText;
                                    translatedResult.setText(updated);
                                });
                            }
                        });
                }
                runOnUiThread(() -> {
                    if (jobGeneration != workflowGeneration || source != normalizedAudioFile) {
                        // The user selected a different source while this job was running.
                        // Do not expose an output generated from the previous selection.
                        //noinspection ResultOfMethodCallIgnored
                        result.delete();
                        return;
                    }
                    dubbedAudioFile = result;
                    status.setText(R.string.dub_pipeline_complete);
                    status.announceForAccessibility(getString(R.string.dub_pipeline_complete));
                    playDubbingButton.setEnabled(true);
                    saveDubbingButton.setEnabled(true);
                    saveDubVideoButton.setEnabled(selectedMediaIsVideo);
                    createDubbingButton.setEnabled(true);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (jobGeneration != workflowGeneration || source != normalizedAudioFile) return;
                    String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                    status.setText(getString(R.string.dub_pipeline_failed, reason));
                    status.announceForAccessibility(status.getText());
                    createDubbingButton.setEnabled(true);
                });
            }
        }, "KulaFileDubbing").start();
    }

    private void playKhmerDub() {
        if (dubbedAudioFile == null || !dubbedAudioFile.isFile()) return;
        try {
            android.media.MediaPlayer player = new android.media.MediaPlayer();
            player.setDataSource(dubbedAudioFile.getAbsolutePath());
            player.setOnPreparedListener(android.media.MediaPlayer::start);
            player.setOnCompletionListener(android.media.MediaPlayer::release);
            player.setOnErrorListener((mp, what, extra) -> {
                mp.release();
                status.setText(R.string.dub_playback_failed);
                return true;
            });
            player.prepareAsync();
            status.setText(R.string.dub_playback_starting);
        } catch (Exception e) {
            status.setText(R.string.dub_playback_failed);
        }
    }

    @Override protected void onPause() {
        if (sourceVideoPlayer != null && sourceVideoPlayer.isPlaying()) {
            sourceVideoPlayer.pause();
            if (playSourceVideoButton != null) playSourceVideoButton.setText(R.string.play_source_video);
        }
        super.onPause();
    }

    private void saveKhmerDub() {
        if (dubbedAudioFile == null || !dubbedAudioFile.isFile()) return;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/wav");
        intent.putExtra(Intent.EXTRA_TITLE, "Kula-Dubbing-Khmer.wav");
        try { startActivityForResult(intent, REQUEST_SAVE_AUDIO); }
        catch (Exception e) { status.setText(R.string.dub_save_failed); }
    }


    private void saveDubbedVideo() {
        if (dubbedAudioFile == null || !dubbedAudioFile.isFile() || selectedVideoUri == null) return;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/mp4");
        intent.putExtra(Intent.EXTRA_TITLE, "Kula-Dubbing-Khmer.mp4");
        try { startActivityForResult(intent, REQUEST_SAVE_VIDEO); }
        catch (Exception e) { status.setText(R.string.dub_video_save_failed); }
    }

    private void exportDubbedVideo(Uri destination) {
        if (selectedVideoUri == null || dubbedAudioFile == null || !dubbedAudioFile.isFile()) {
            status.setText(R.string.dub_video_export_missing);
            return;
        }
        final Uri sourceUri = selectedVideoUri;
        final java.io.File wav = dubbedAudioFile;
        saveDubVideoButton.setEnabled(false);
        status.setText(R.string.dub_video_exporting);
        status.announceForAccessibility(getString(R.string.dub_video_exporting));
        new Thread(() -> {
            java.io.File output = null;
            try {
                java.io.File directory = new java.io.File(getCacheDir(), "dubbed");
                if (!directory.exists() && !directory.mkdirs()) {
                    throw new java.io.IOException("MP4_OUTPUT_DIRECTORY_FAILED");
                }
                output = new java.io.File(directory, "Kula-Dubbing-" + System.currentTimeMillis() + ".mp4");
                Mp4DubbingMuxer.create(this, sourceUri, wav, output);
                try (java.io.InputStream input = new java.io.FileInputStream(output);
                     java.io.OutputStream stream = getContentResolver().openOutputStream(destination, "w")) {
                    if (stream == null) throw new java.io.IOException("MP4_SAVE_STREAM_UNAVAILABLE");
                    byte[] buffer = new byte[65536];
                    int count;
                    while ((count = input.read(buffer)) != -1) stream.write(buffer, 0, count);
                    stream.flush();
                }
                runOnUiThread(() -> {
                    status.setText(R.string.dub_video_saved);
                    status.announceForAccessibility(getString(R.string.dub_video_saved));
                    saveDubVideoButton.setEnabled(true);
                });
            } catch (Exception e) {
                final String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                runOnUiThread(() -> {
                    status.setText(getString(R.string.dub_video_export_failed, reason));
                    status.announceForAccessibility(status.getText());
                    saveDubVideoButton.setEnabled(true);
                });
            } finally {
                if (output != null && output.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    output.delete();
                }
            }
        }, "KulaMp4Export").start();
    }

    private void copyDubToUri(Uri destination) {
        new Thread(() -> {
            try (java.io.InputStream input = new java.io.FileInputStream(dubbedAudioFile);
                 java.io.OutputStream output = getContentResolver().openOutputStream(destination, "w")) {
                if (output == null) throw new java.io.IOException("SAVE_STREAM_UNAVAILABLE");
                byte[] buffer = new byte[65536];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                output.flush();
                runOnUiThread(() -> {
                    status.setText(R.string.dub_saved);
                    status.announceForAccessibility(getString(R.string.dub_saved));
                });
            } catch (Exception e) {
                runOnUiThread(() -> status.setText(R.string.dub_save_failed));
            }
        }, "KulaDubSave").start();
    }

    private String getDisplayName(Uri uri) {
        try(Cursor cursor=getContentResolver().query(uri,null,null,null,null)){
            if(cursor!=null&&cursor.moveToFirst()){
                int index=cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if(index>=0)return cursor.getString(index);
            }
        }catch(Exception ignored){}
        return uri.getLastPathSegment()==null?getString(R.string.unknown_file):uri.getLastPathSegment();
    }

    private String getVideoDuration(Uri uri) {
        MediaMetadataRetriever retriever=new MediaMetadataRetriever();
        try{
            retriever.setDataSource(this,uri);
            String raw=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if(raw==null)return getString(R.string.duration_unknown);
            long seconds=Long.parseLong(raw)/1000L;
            return String.format(Locale.getDefault(),"%02d:%02d:%02d",seconds/3600,(seconds%3600)/60,seconds%60);
        }catch(Exception e){return getString(R.string.duration_unavailable);}
        finally{try{retriever.release();}catch(Exception ignored){}}
    }

    private void addUnavailableMode(LinearLayout root,int label,int message) {
        Button button=new Button(this); button.setText(label);
        button.setContentDescription(getString(label)+". "+getString(R.string.not_available_yet));
        button.setOnClickListener(v->status.setText(message)); root.addView(button);
    }
}
