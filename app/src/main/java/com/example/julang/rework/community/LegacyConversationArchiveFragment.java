package com.example.julang.rework.community;

import android.os.Bundle;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.JulangApplication;
import com.example.julang.R;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangSubpageHeader;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.SystemAccessibilitySnapshot;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local-only historical conversations. No community identity, mutation or network adapter is used. */
public final class LegacyConversationArchiveFragment extends Fragment {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<String> roomCursors = new ArrayList<>(Collections.singletonList(null));
    private final List<LegacyConversationArchive.MessageCursor> messageCursors =
            new ArrayList<>(Collections.singletonList(null));
    private final ArchiveAdapter adapter = new ArchiveAdapter();
    private List<LegacyConversationArchive.Room> rooms = Collections.emptyList();
    private List<LegacyConversationArchive.Message> messages = Collections.emptyList();
    private String selectedRoom, nextRoom;
    private LegacyConversationArchive.MessageCursor nextMessage;
    private int roomPage, messagePage, generation;
    private boolean busy;
    private LegacyConversationArchive archive;
    private JulangTokens tokens;
    private PreferencesContract.PreferencesSnapshot preferences;
    private AccessibilityEffectApplier.AppliedProfile profile;
    private JulangSubpageHeader header;
    private TextView status;
    private JulangTactileButton previous, next, retry;
    private RecyclerView list;
    private OnBackPressedCallback roomBack;

    public static LegacyConversationArchiveFragment create() {
        return new LegacyConversationArchiveFragment();
    }

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        if (state != null) selectedRoom = state.getString("archive_room");
        archive = new LegacyConversationArchive(requireContext());
        preferences = ((JulangApplication) requireActivity().getApplication()).getPreferencesStore().snapshot();
        tokens = JulangThemeResolver.resolve(requireContext(), preferences);
        profile = AccessibilityEffectApplier.compute(preferences, SystemAccessibilitySnapshot.capture(requireContext()));
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(tokens.canvas);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(dp(16) + bars.left, bars.top, dp(16) + bars.right, dp(12) + bars.bottom);
            return insets;
        });
        header = new JulangSubpageHeader(requireContext());
        header.setTitle(getString(R.string.rw_legacy_archive_title));
        header.applyTokens(tokens, profile.fontScaleMultiplier);
        header.setOnBackClickListener(view -> {
            if (selectedRoom != null) showRooms();
            else getParentFragmentManager().popBackStack();
        });
        root.addView(header);
        TextView notice = text(getString(R.string.rw_legacy_archive_notice), false);
        root.addView(notice);
        status = text("", false);
        ViewCompat.setAccessibilityLiveRegion(status, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);
        retry = button(getString(R.string.rw_legacy_archive_retry), this::load);
        retry.setVisibility(View.GONE);
        root.addView(retry);
        list = new RecyclerView(requireContext());
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setItemAnimator(null);
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout controls = new LinearLayout(requireContext());
        previous = button(getString(R.string.rw_legacy_archive_previous), () -> changePage(-1));
        next = button(getString(R.string.rw_legacy_archive_next), () -> changePage(1));
        controls.addView(previous, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams nextParams = new LinearLayout.LayoutParams(0, -2, 1f);
        nextParams.setMarginStart(dp(8));
        controls.addView(next, nextParams);
        root.addView(controls);
        return root;
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        roomBack = new OnBackPressedCallback(selectedRoom != null) {
            @Override public void handleOnBackPressed() { showRooms(); }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), roomBack);
        load();
    }

    private void showRooms() {
        selectedRoom = null;
        roomBack.setEnabled(false);
        load();
    }

    private void changePage(int delta) {
        if (busy) return;
        if (selectedRoom == null) {
            if ((delta < 0 && roomPage == 0) || (delta > 0 && nextRoom == null)) return;
            if (delta > 0 && nextRoom != null && roomCursors.size() == roomPage + 1) roomCursors.add(nextRoom);
            roomPage += delta;
        } else {
            if ((delta < 0 && messagePage == 0) || (delta > 0 && nextMessage == null)) return;
            if (delta > 0 && nextMessage != null && messageCursors.size() == messagePage + 1) messageCursors.add(nextMessage);
            messagePage += delta;
        }
        load();
    }

    private void load() {
        final int request = ++generation;
        final String room = selectedRoom;
        final String roomCursor = roomCursors.get(roomPage);
        final LegacyConversationArchive.MessageCursor messageCursor = messageCursors.get(messagePage);
        busy = true;
        nextRoom = null;
        nextMessage = null;
        rooms = Collections.emptyList();
        messages = Collections.emptyList();
        adapter.notifyDataSetChanged();
        status.setText(R.string.rw_legacy_archive_loading);
        status.setVisibility(View.VISIBLE);
        retry.setVisibility(View.GONE);
        previous.setEnabled(false);
        next.setEnabled(false);
        header.setSubtitle(room == null ? null : getString(R.string.rw_legacy_archive_room, room));
        worker.execute(() -> {
            if (room == null) {
                AppResult<LegacyConversationArchive.RoomPage> result = archive.rooms(roomCursor, 40);
                main.post(() -> {
                    if (!accepts(request)) return;
                    if (result.hasData()) {
                        rooms = result.getData().rooms;
                        nextRoom = result.getData().nextRoomId;
                    }
                    finish(result.getState(), rooms.isEmpty());
                });
            } else {
                AppResult<LegacyConversationArchive.MessagePage> result = archive.messages(room, messageCursor, 40);
                main.post(() -> {
                    if (!accepts(request)) return;
                    if (result.hasData()) {
                        messages = result.getData().messages;
                        nextMessage = result.getData().nextCursor;
                    }
                    finish(result.getState(), messages.isEmpty());
                });
            }
        });
    }

    private boolean accepts(int request) {
        return request == generation && isAdded() && getView() != null;
    }

    private void finish(AppResult.State state, boolean empty) {
        busy = false;
        boolean error = state == AppResult.State.ERROR;
        status.setText(error ? R.string.rw_legacy_archive_error : R.string.rw_legacy_archive_empty);
        status.setVisibility(error || empty ? View.VISIBLE : View.GONE);
        retry.setVisibility(error ? View.VISIBLE : View.GONE);
        previous.setEnabled((selectedRoom == null ? roomPage : messagePage) > 0);
        next.setEnabled(!error && (selectedRoom == null ? nextRoom != null : nextMessage != null));
        adapter.notifyDataSetChanged();
        list.scrollToPosition(0);
    }

    private final class ArchiveAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemViewType(int position) { return selectedRoom == null ? 0 : 1; }
        @Override public int getItemCount() { return selectedRoom == null ? rooms.size() : messages.size(); }
        @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            View view;
            if (type == 0) view = button("", () -> {});
            else {
                LinearLayout row = new LinearLayout(requireContext());
                row.setOrientation(LinearLayout.VERTICAL);
                row.addView(text("", true));
                row.addView(text("", false));
                TextView body = text("", false);
                body.setTextIsSelectable(true);
                row.addView(body);
                view = row;
            }
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(-1, -2);
            params.bottomMargin = dp(12);
            view.setLayoutParams(params);
            return new RecyclerView.ViewHolder(view) {};
        }

        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (getItemViewType(position) == 0) {
                LegacyConversationArchive.Room room = rooms.get(position);
                JulangTactileButton button = (JulangTactileButton) holder.itemView;
                button.setText(getString(R.string.rw_legacy_archive_room, room.roomId) + "\n"
                        + getString(R.string.rw_legacy_archive_count, room.messageCount));
                button.setOnClickListener(view -> {
                    selectedRoom = room.roomId;
                    messagePage = 0;
                    messageCursors.clear();
                    messageCursors.add(null);
                    nextMessage = null;
                    roomBack.setEnabled(true);
                    load();
                });
            } else {
                LegacyConversationArchive.Message message = messages.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                ((TextView) row.getChildAt(0)).setText(getString(R.string.rw_legacy_archive_sender, message.senderLabel));
                ((TextView) row.getChildAt(1)).setText(DateFormat.getDateTimeInstance().format(new Date(message.createdAt)));
                ((TextView) row.getChildAt(2)).setText(message.text);
            }
        }
    }

    private TextView text(CharSequence content, boolean heading) {
        TextView view = new TextView(requireContext());
        view.setText(content);
        view.setTextColor(heading ? tokens.ink : tokens.inkMuted);
        view.setTextSize((heading ? 16 : 14) * profile.fontScaleMultiplier);
        view.setTypeface(view.getTypeface(), heading || profile.boldText ? Typeface.BOLD : Typeface.NORMAL);
        view.setPadding(0, dp(8), 0, dp(8));
        if (heading) ViewCompat.setAccessibilityHeading(view, true);
        return view;
    }

    private JulangTactileButton button(String label, Runnable action) {
        JulangTactileButton button = new JulangTactileButton(requireContext());
        button.setText(label);
        button.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        button.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                profile.soundAllowed, preferences.largerTouchTargets, profile.fontScaleMultiplier);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    @Override public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("archive_room", selectedRoom);
    }

    @Override public void onDestroyView() {
        generation++;
        main.removeCallbacksAndMessages(null);
        list.setAdapter(null);
        super.onDestroyView();
    }

    @Override public void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
