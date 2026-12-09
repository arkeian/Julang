package com.example.julang.rework.sensors;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.os.LocaleListCompat;
import androidx.fragment.app.Fragment;

import com.example.julang.R;
import com.example.julang.rework.design.JulangFeedback;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Native Android SpeechRecognizer + RecognizerIntent fallback + locale-aware TextToSpeech helper.
 * Registered safely during Fragment.onCreate and bound cleanly to search/AI mic buttons.
 */
public final class JulangVoiceSearchHelper {

    public interface TranscriptCallback {
        void onTranscript(@NonNull String text);
    }

    private final Fragment fragment;
    private final ActivityResultLauncher<String> micPermissionLauncher;
    private final ActivityResultLauncher<Intent> recognizerActivityLauncher;
    @Nullable private TranscriptCallback pendingCallback;
    @Nullable private SpeechRecognizer speechRecognizer;
    @Nullable private TextToSpeech tts;
    private boolean ttsReady;

    public JulangVoiceSearchHelper(@NonNull Fragment fragment) {
        this.fragment = fragment;
        this.micPermissionLauncher = fragment.registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    TranscriptCallback cb = pendingCallback;
                    pendingCallback = null;
                    if (granted && cb != null) {
                        beginRecognition(cb);
                    } else if (!granted && fragment.isAdded()) {
                        JulangFeedback.showError(fragment, fragment.getString(R.string.rw_voice_permission_required));
                    }
                });
        this.recognizerActivityLauncher = fragment.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    TranscriptCallback cb = pendingCallback;
                    pendingCallback = null;
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null && cb != null) {
                        ArrayList<String> matches = result.getData()
                                .getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                        if (matches != null && !matches.isEmpty() && matches.get(0) != null) {
                            cb.onTranscript(matches.get(0).trim());
                        }
                    }
                });
    }

    public void startVoiceInput(@NonNull TranscriptCallback callback) {
        if (!fragment.isAdded()) return;
        Context ctx = fragment.requireContext();
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            pendingCallback = callback;
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
            return;
        }
        beginRecognition(callback);
    }

    private void beginRecognition(@NonNull TranscriptCallback callback) {
        if (!fragment.isAdded()) return;
        Context ctx = fragment.requireContext();
        Locale activeLocale = resolveActiveLocale();

        if (SpeechRecognizer.isRecognitionAvailable(ctx)) {
            stopRecognizer();
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(ctx);
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {
                    if (fragment.isAdded()) {
                        JulangFeedback.showShort(fragment, fragment.getString(R.string.rw_voice_listening));
                    }
                }
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onPartialResults(Bundle partialResults) {}
                @Override public void onEvent(int eventType, Bundle params) {}

                @Override
                public void onError(int error) {
                    stopRecognizer();
                    if (!fragment.isAdded()) return;
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        JulangFeedback.showShort(fragment, fragment.getString(R.string.rw_voice_no_match));
                    } else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        JulangFeedback.showError(fragment, fragment.getString(R.string.rw_voice_permission_required));
                    } else {
                        launchExternalRecognizer(callback, activeLocale);
                    }
                }

                @Override
                public void onResults(Bundle results) {
                    stopRecognizer();
                    if (!fragment.isAdded()) return;
                    ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches != null && !matches.isEmpty() && matches.get(0) != null) {
                        callback.onTranscript(matches.get(0).trim());
                    } else {
                        JulangFeedback.showShort(fragment, fragment.getString(R.string.rw_voice_no_match));
                    }
                }
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLocale.toLanguageTag());
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            try {
                speechRecognizer.startListening(intent);
                return;
            } catch (Exception ignored) {
                stopRecognizer();
            }
        }
        launchExternalRecognizer(callback, activeLocale);
    }

    private void launchExternalRecognizer(@NonNull TranscriptCallback callback, @NonNull Locale locale) {
        if (!fragment.isAdded()) return;
        Context ctx = fragment.requireContext();
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag());
        if (intent.resolveActivity(ctx.getPackageManager()) != null) {
            pendingCallback = callback;
            recognizerActivityLauncher.launch(intent);
        } else {
            JulangFeedback.showError(fragment, fragment.getString(R.string.rw_voice_unavailable));
        }
    }

    public void speak(@NonNull Context context, @NonNull String text) {
        if (text.trim().isEmpty()) return;
        Locale locale = resolveActiveLocale();
        if (tts == null) {
            tts = new TextToSpeech(context.getApplicationContext(), status -> {
                if (status == TextToSpeech.SUCCESS && tts != null) {
                    ttsReady = true;
                    tts.setLanguage(locale);
                    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "julang_tts");
                }
            });
        } else if (ttsReady) {
            tts.setLanguage(locale);
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "julang_tts");
        }
    }

    public void release() {
        stopRecognizer();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
            ttsReady = false;
        }
    }

    private void stopRecognizer() {
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
            } catch (Exception ignored) {
            }
            speechRecognizer = null;
        }
    }

    @NonNull
    public static Locale resolveActiveLocale() {
        LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
        if (!locales.isEmpty() && locales.get(0) != null) {
            return locales.get(0);
        }
        return new Locale("id", "ID");
    }
}
