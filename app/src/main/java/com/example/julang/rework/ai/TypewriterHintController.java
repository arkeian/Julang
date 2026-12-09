package com.example.julang.rework.ai;

import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;

import androidx.annotation.NonNull;

import java.util.List;

/**
 * Animated placeholder controller typing and deleting example prompts character-by-character
 * when the EditText is empty and unfocused/idle. Respects reduced motion cleanly.
 */
public final class TypewriterHintController {

    private static final long TYPE_STEP_MS = 46L;
    private static final long DELETE_STEP_MS = 24L;
    private static final long HOLD_COMPLETE_MS = 1750L;
    private static final long PAUSE_BETWEEN_MS = 380L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final EditText target;
    private final List<String> prompts;
    private final boolean reducedMotion;

    private int promptIndex = 0;
    private int charCount = 0;
    private boolean deleting = false;
    private boolean running = false;
    private boolean userTyping = false;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running || userTyping || prompts.isEmpty()) {
                return;
            }
            String current = prompts.get(promptIndex);
            if (!deleting) {
                charCount++;
                if (charCount >= current.length()) {
                    charCount = current.length();
                    target.setHint(current);
                    deleting = true;
                    handler.postDelayed(this, HOLD_COMPLETE_MS);
                } else {
                    target.setHint(current.substring(0, charCount));
                    handler.postDelayed(this, TYPE_STEP_MS);
                }
            } else {
                charCount--;
                if (charCount <= 0) {
                    charCount = 0;
                    target.setHint("");
                    deleting = false;
                    promptIndex = (promptIndex + 1) % prompts.size();
                    handler.postDelayed(this, PAUSE_BETWEEN_MS);
                } else {
                    target.setHint(current.substring(0, charCount));
                    handler.postDelayed(this, DELETE_STEP_MS);
                }
            }
        }
    };

    public TypewriterHintController(
            @NonNull EditText target,
            @NonNull List<String> prompts,
            boolean reducedMotion) {
        this.target = target;
        this.prompts = prompts;
        this.reducedMotion = reducedMotion;

        target.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                userTyping = s != null && s.length() > 0;
                if (userTyping) {
                    handler.removeCallbacks(tickRunnable);
                } else if (running && !reducedMotion) {
                    handler.removeCallbacks(tickRunnable);
                    handler.postDelayed(tickRunnable, PAUSE_BETWEEN_MS);
                }
            }
        });
    }

    public void start() {
        if (prompts.isEmpty()) {
            return;
        }
        if (reducedMotion) {
            target.setHint(prompts.get(0));
            return;
        }
        if (running) {
            return;
        }
        running = true;
        userTyping = target.getText() != null && target.getText().length() > 0;
        if (!userTyping) {
            handler.postDelayed(tickRunnable, PAUSE_BETWEEN_MS);
        }
    }

    public void stop() {
        running = false;
        handler.removeCallbacks(tickRunnable);
    }
}
