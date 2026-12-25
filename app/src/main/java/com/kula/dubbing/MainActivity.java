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
import android.widget.TextView;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQUEST_VIDEO = 4101;
    private TextView status;
    private TextView selectedFile;
    private Button sourceLanguageButton;
    private Button extractAudioButton;
    private Button downloadAsrButton;
    private Button transcribeButton;
    private TextView transcriptResult;
    private Uri selectedVideoUri;
    private java.io.File normalizedAudioFile;
    private java.io.File selectedAsrModel;
    private volatile long lastModelProgressMb = -1;
    private LanguageCatalog.LanguageOption selectedLanguage;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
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

        sourceLanguageButton = new Button(this);
        updateLanguageButton();
        sourceLanguageButton.setOnClickListener(v -> showLanguagePicker());
        root.addView(sourceLanguageButton);

        Button chooseVideo = new Button(this);
        chooseVideo.setText(R.string.choose_video);
        chooseVideo.setOnClickListener(v -> openVideoPicker()); root.addView(chooseVideo);

        extractAudioButton = new Button(this);
        extractAudioButton.setText(R.string.extract_audio);
        extractAudioButton.setEnabled(false);
        extractAudioButton.setOnClickListener(v -> extractSelectedAudio());
        root.addView(extractAudioButton);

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
        addUnavailableMode(root,R.string.web_dubbing,R.string.web_not_ready);
        addUnavailableMode(root,R.string.live_dubbing,R.string.live_not_ready);
        status = new TextView(this);
        status.setText(R.string.status_scaffold); status.setTextSize(16);
        status.setPadding(0,pad,0,0);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);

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

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
        refreshAsrControls();
    }

    private void updateLanguageButton() {
        String label=getString(R.string.source_language_selected,selectedLanguage.displayName());
        sourceLanguageButton.setText(label); sourceLanguageButton.setContentDescription(label);
    }

    private void showLanguagePicker() {
        List<LanguageCatalog.LanguageOption> languages=LanguageCatalog.all();
        String[] labels=new String[languages.size()];
        int selected=0;
        for(int i=0;i<languages.size();i++){
            labels[i]=languages.get(i).displayName();
            if(languages.get(i).localeTag.equals(selectedLanguage.localeTag)) selected=i;
        }
        new AlertDialog.Builder(this).setTitle(R.string.source_language_title)
            .setSingleChoiceItems(labels,selected,(dialog,which)->{
                selectedLanguage=languages.get(which); updateLanguageButton();
                status.setText(getString(R.string.source_language_changed,selectedLanguage.displayName()));
                refreshAsrControls();
                dialog.dismiss();
            }).setNegativeButton(android.R.string.cancel,null).show();
    }

    private void openVideoPicker() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("video/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(intent,REQUEST_VIDEO);}
        catch(Exception e){status.setText(R.string.file_picker_unavailable);}
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=REQUEST_VIDEO||resultCode!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        selectedVideoUri = uri;
        extractAudioButton.setEnabled(true);
        try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(SecurityException ignored){}
        String name=getDisplayName(uri),duration=getVideoDuration(uri);
        selectedFile.setText(getString(R.string.selected_video,name,duration));
        status.setText(R.string.video_selected_not_processed);
        status.announceForAccessibility(getString(R.string.video_selected_announcement,name));
    }

    private void extractSelectedAudio() {
        if (selectedVideoUri == null) return;
        final Uri source = selectedVideoUri;
        extractAudioButton.setEnabled(false);
        status.setText(R.string.audio_extracting);
        status.announceForAccessibility(getString(R.string.audio_extracting));
        new Thread(() -> {
            try {
                String outputName = "audio_" + System.currentTimeMillis();
                java.io.File audio = PcmAudioConverter.convertTo16kMonoWav(this, source, outputName);
                runOnUiThread(() -> {
                    normalizedAudioFile = audio;
                    String message = getString(R.string.audio_pcm_ready, audio.length());
                    status.setText(message);
                    status.announceForAccessibility(message);
                    extractAudioButton.setEnabled(true);
                    refreshAsrControls();
                });
            } catch (java.io.IOException e) {
                final boolean noTrack = e.getMessage() != null && e.getMessage().contains("NO_AUDIO_TRACK");
                runOnUiThread(() -> {
                    status.setText(noTrack ? R.string.audio_extract_no_track : R.string.audio_extract_failed);
                    status.announceForAccessibility(status.getText());
                    extractAudioButton.setEnabled(true);
                });
            }
        }, "KulaAudioExtract").start();
    }


    private void refreshAsrControls() {
        boolean supported = selectedLanguage.recognizerCode != null;
        if (selectedLanguage.localeTag.equals("km-KH")) {
            selectedAsrModel = AsrModelDownloader.getKhmerModelIfInstalled(this);
        } else {
            selectedAsrModel = AsrModelDownloader.getMultilingualModelIfInstalled(this);
        }
        downloadAsrButton.setEnabled(selectedAsrModel == null);
        transcribeButton.setEnabled(supported && normalizedAudioFile != null && selectedAsrModel != null);
        downloadAsrButton.setContentDescription(supported
                ? getString(R.string.download_asr_model)
                : getString(R.string.asr_language_not_supported));
    }

    private void downloadSelectedAsrModel() {
        if (selectedLanguage.recognizerCode == null) {
            status.setText(R.string.asr_language_not_supported);
            return;
        }
        final boolean khmer = selectedLanguage.localeTag.equals("km-KH");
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
                || selectedLanguage.recognizerCode == null) return;
        transcribeButton.setEnabled(false);
        status.setText(R.string.asr_transcribing);
        status.announceForAccessibility(getString(R.string.asr_transcribing));
        final String language = selectedLanguage.recognizerCode;
        final java.io.File wav = normalizedAudioFile;
        final java.io.File model = selectedAsrModel;
        new Thread(() -> {
            try {
                String transcript = OfflineWhisperEngine.transcribeWav(wav, model, language);
                runOnUiThread(() -> {
                    transcriptResult.setText(transcript.trim().isEmpty()
                            ? getString(R.string.transcript_no_speech) : transcript);
                    status.setText(R.string.asr_transcription_complete);
                    status.announceForAccessibility(getString(R.string.asr_transcription_complete));
                    refreshAsrControls();
                });
            } catch (java.io.IOException | UnsatisfiedLinkError e) {
                runOnUiThread(() -> {
                    status.setText(getString(R.string.asr_transcription_failed, e.getMessage()));
                    status.announceForAccessibility(status.getText());
                    refreshAsrControls();
                });
            }
        }, "KulaOfflineASR").start();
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
