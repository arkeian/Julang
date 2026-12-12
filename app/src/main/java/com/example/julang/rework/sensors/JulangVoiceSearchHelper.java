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
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.os.LocaleListCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;

import com.example.julang.R;
import com.example.julang.rework.design.JulangFeedback;

import java.util.ArrayList;
import java.util.Locale;

/** Native Android SpeechRecognizer + RecognizerIntent fallback + locale-aware TextToSpeech helper. */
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
    private int recognitionSession;
    private int viewSession;
    private int ttsSession;

    public JulangVoiceSearchHelper(@NonNull Fragment fragment) {
        this.fragment = fragment;
        this.micPermissionLauncher = fragment.registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    TranscriptCallback cb = pendingCallback;
                    pendingCallback = null;
                    if (cb == null) return;
                    dispatchToView(() -> {
                        if (granted) beginRecognition(cb);
                        else JulangFeedback.showError(fragment, fragment.getString(R.string.rw_voice_permission_required));
                    });
                });
        this.recognizerActivityLauncher = fragment.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    TranscriptCallback cb = pendingCallback;
                    pendingCallback = null;
                    if (cb == null) return;
                    dispatchToView(() -> {
                        if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                            ArrayList<String> matches = result.getData()
                                    .getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                            if (matches != null && !matches.isEmpty() && matches.get(0) != null) {
                                cb.onTranscript(matches.get(0).trim());
                            }
                        }
                    });
                });
    }

    public void startVoiceInput(@NonNull TranscriptCallback callback) {
        if (!canReceiveInput()) return;
        if (ContextCompat.checkSelfPermission(fragment.requireContext(), Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            pendingCallback = callback;
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
            return;
        }
        beginRecognition(callback);
    }

    private void beginRecognition(@NonNull TranscriptCallback callback) {
        if (!canReceiveInput()) return;
        Context ctx = fragment.requireContext();
        Locale activeLocale = resolveActiveLocale();

        if (SpeechRecognizer.isRecognitionAvailable(ctx)) {
            stopRecognizer();
            final int activeSession = recognitionSession;
            try {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(ctx);
                speechRecognizer.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle p) {
                        if (activeSession == recognitionSession && canReceiveInput()) {
                            JulangFeedback.showShort(fragment, fragment.getString(R.string.rw_voice_listening));
                        }
                    }
                    @Override public void onBeginningOfSpeech() {}
                    @Override public void onRmsChanged(float r) {}
                    @Override public void onBufferReceived(byte[] b) {}
                    @Override public void onEndOfSpeech() {}
                    @Override public void onPartialResults(Bundle p) {}
                    @Override public void onEvent(int t, Bundle p) {}

                    @Override
                    public void onError(int error) {
                        if (activeSession != recognitionSession) return;
                        stopRecognizer();
                        if (!canReceiveInput()) return;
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
                        if (activeSession != recognitionSession) return;
                        stopRecognizer();
                        if (!canReceiveInput()) return;
                        ArrayList<String> matches = results == null ? null
                                : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (matches != null && !matches.isEmpty() && matches.get(0) != null) {
                            callback.onTranscript(matches.get(0).trim());
                        } else {
                            JulangFeedback.showShort(fragment, fragment.getString(R.string.rw_voice_no_match));
                        }
                    }
                });
                speechRecognizer.startListening(buildSpeechIntent(activeLocale, true));
                return;
            } catch (Exception ignored) {
                stopRecognizer();
            }
        }
        launchExternalRecognizer(callback, activeLocale);
    }

    private static Intent buildSpeechIntent(Locale locale, boolean includeMax) {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag());
        if (includeMax) intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        return intent;
    }

    private void launchExternalRecognizer(@NonNull TranscriptCallback callback, @NonNull Locale locale) {
        if (!canReceiveInput()) return;
        Intent intent = buildSpeechIntent(locale, false);
        if (intent.resolveActivity(fragment.requireContext().getPackageManager()) != null) {
            pendingCallback = callback;
            try {
                recognizerActivityLauncher.launch(intent);
                return;
            } catch (RuntimeException e) {
                pendingCallback = null;
            }
        }
        JulangFeedback.showError(fragment, fragment.getString(R.string.rw_voice_unavailable));
    }

    public void speak(@NonNull Context context, @NonNull String text) {
        if (!canReceiveInput() || text.trim().isEmpty()) return;
        Locale locale = resolveActiveLocale();
        if (tts == null) {
            final int activeTtsSession = ++ttsSession;
            tts = new TextToSpeech(context.getApplicationContext(), status -> {
                if (activeTtsSession == ttsSession && canReceiveInput()
                        && status == TextToSpeech.SUCCESS && tts != null) {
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

    public void pause() {
        stopRecognizer();
        ++ttsSession;
        TextToSpeech stopped = tts;
        tts = null;
        ttsReady = false;
        if (stopped != null) {
            stopped.stop();
            stopped.shutdown();
        }
    }

    public void release() {
        ++viewSession;
        pendingCallback = null;
        pause();
    }

    private void stopRecognizer() {
        ++recognitionSession;
        SpeechRecognizer stopped = speechRecognizer;
        speechRecognizer = null;
        if (stopped != null) {
            try { stopped.destroy(); } catch (Exception ignored) {}
        }
    }

    private void dispatchToView(Runnable action) {
        View view = fragment.getView();
        final int activeViewSession = viewSession;
        if (view != null) {
            view.post(() -> {
                if (view == fragment.getView() && activeViewSession == viewSession && canReceiveInput()) {
                    action.run();
                }
            });
        }
    }

    private boolean canReceiveInput() {
        LifecycleOwner owner = fragment.getViewLifecycleOwnerLiveData().getValue();
        return fragment.isAdded() && owner != null
                && owner.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED);
    }

    @NonNull
    public static Locale resolveActiveLocale() {
        LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
        return (!locales.isEmpty() && locales.get(0) != null) ? locales.get(0) : new Locale("id", "ID");
    }
}
