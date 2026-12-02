package com.example.julang.ui.discussion;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.julang.JulangApplication;
import com.example.julang.R;
import com.example.julang.data.AppPrefs;
import com.example.julang.data.ChatMessage;
import com.example.julang.data.DiscussionRepository;
import com.example.julang.databinding.ActivityChatBinding;
import com.example.julang.util.UiUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/** Ruang chat satu destinasi. */
public class ChatActivity extends AppCompatActivity {

    public static final String EXTRA_PLACE_ID = "place_id";
    public static final String EXTRA_PLACE_NAME = "place_name";
    public static final String EXTRA_DRAFT = "draft";

    private ActivityChatBinding binding;
    private DiscussionRepository repository;
    private ChatAdapter adapter;
    private String roomId;
    private String displayName;
    private DiscussionRepository.MessagesListener currentListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applyInsets();

        roomId = getIntent().getStringExtra(EXTRA_PLACE_ID);
        String placeName = getIntent().getStringExtra(EXTRA_PLACE_NAME);
        if (roomId == null || roomId.isEmpty()) {
            UiUtils.toast(this, R.string.discussion_empty);
            finish();
            return;
        }
        displayName = AppPrefs.getDisplayName(this);

        binding.chatToolbar.setTitle(R.string.discussion_title);
        binding.chatToolbar.setSubtitle(placeName == null ? "" : placeName);
        binding.chatToolbar.setNavigationOnClickListener(v -> finish());

        repository = ((JulangApplication) getApplication())
                .getDiscussionFactory().get();
        setupModeBanner();
        setupRecycler();
        setupInput();
        ensureDisplayName();
        listenMessages();

        String draft = getIntent().getStringExtra(EXTRA_DRAFT);
        if (draft != null && !draft.trim().isEmpty()) {
            binding.etMessage.setText(draft);
            binding.etMessage.setSelection(binding.etMessage.getText().length());
        }
    }

    private void applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.chatRoot, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, bars.top, 0, 0);
            binding.chatInputBar.setPadding(
                    UiUtils.dp(this, 14), UiUtils.dp(this, 8),
                    UiUtils.dp(this, 14), UiUtils.dp(this, 8) + bars.bottom);
            return insets;
        });
    }

    private void setupModeBanner() {
        if (repository.isOnline()) {
            binding.tvChatMode.setBackgroundResource(R.drawable.bg_online_banner);
            binding.tvChatMode.setTextColor(getColor(R.color.on_primary_container));
            binding.tvChatMode.setText(R.string.discussion_online_chat);
        } else {
            binding.tvChatMode.setBackgroundResource(R.drawable.bg_local_banner);
            binding.tvChatMode.setTextColor(getColor(R.color.on_secondary_container));
            binding.tvChatMode.setText(R.string.discussion_local_chat);
        }
    }

    private void setupRecycler() {
        adapter = new ChatAdapter(displayName);
        LinearLayoutManager manager = new LinearLayoutManager(this);
        manager.setStackFromEnd(false);
        binding.rvMessages.setLayoutManager(manager);
        binding.rvMessages.setAdapter(adapter);
    }

    private void setupInput() {
        binding.btnSend.setEnabled(false);
        binding.btnSend.setAlpha(0.45f);
        binding.etMessage.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                boolean has = s != null && s.toString().trim().length() > 0;
                binding.btnSend.setEnabled(has);
                binding.btnSend.setAlpha(has ? 1f : 0.45f);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        binding.btnSend.setOnClickListener(v -> sendMessage());
    }

    private void ensureDisplayName() {
        if (AppPrefs.hasDisplayName(this)) {
            return;
        }
        EditText input = new EditText(this);
        input.setHint(R.string.discussion_name_hint);
        input.setText(displayName);
        input.setSingleLine(true);
        FrameLayout wrapper = new FrameLayout(this);
        int pad = UiUtils.dp(this, 22);
        wrapper.setPadding(pad, 0, pad, 0);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wrapper.addView(input, params);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.discussion_name_title)
                .setMessage(R.string.discussion_name_message)
                .setView(wrapper)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (!name.isEmpty()) {
                        displayName = name;
                        AppPrefs.setDisplayName(this, name);
                        adapter = new ChatAdapter(displayName);
                        binding.rvMessages.setAdapter(adapter);
                        listenMessages();
                    }
                })
                .setNegativeButton(R.string.not_now, null)
                .show();
    }

    private void listenMessages() {
        if (currentListener != null) {
            repository.removeListener(roomId, currentListener);
        }
        binding.chatProgress.setVisibility(View.VISIBLE);
        currentListener = new DiscussionRepository.MessagesListener() {
            @Override
            public void onMessages(List<ChatMessage> messages) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                binding.chatProgress.setVisibility(View.GONE);
                adapter.submit(messages);
                binding.emptyChat.setVisibility(
                        messages == null || messages.isEmpty() ? View.VISIBLE : View.GONE);
                if (messages != null && !messages.isEmpty()) {
                    binding.rvMessages.post(() ->
                            binding.rvMessages.scrollToPosition(messages.size() - 1));
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                binding.chatProgress.setVisibility(View.GONE);
                UiUtils.toast(ChatActivity.this,
                        message == null ? getString(R.string.error_network) : message);
            }
        };
        repository.listen(roomId, currentListener);
    }

    private void sendMessage() {
        String text = binding.etMessage.getText().toString().trim();
        if (text.isEmpty()) {
            UiUtils.toast(this, R.string.discussion_send_empty);
            return;
        }
        if (text.length() > 700) {
            text = text.substring(0, 700);
        }
        binding.btnSend.setEnabled(false);
        repository.send(roomId, displayName,
                text, new DiscussionRepository.SendCallback() {
                    @Override
                    public void onSuccess() {
                        binding.etMessage.setText("");
                    }

                    @Override
                    public void onError(String message) {
                        binding.btnSend.setEnabled(true);
                        UiUtils.toast(ChatActivity.this,
                                message == null ? getString(R.string.discussion_send_failed)
                                        : message);
                    }
                });
    }

    @Override
    protected void onDestroy() {
        if (repository != null && roomId != null && currentListener != null) {
            repository.removeListener(roomId, currentListener);
        }
        super.onDestroy();
    }
}
