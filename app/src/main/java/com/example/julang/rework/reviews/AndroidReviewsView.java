package com.example.julang.rework.reviews;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.discover.AndroidDiscoveryUi;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** XML-backed reviews and community photos panel with account isolation and idempotent retries. */
public final class AndroidReviewsView extends LinearLayout {
    private final AndroidDiscoveryUi ui;
    private final PlacesClient client;
    private final String place;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService imageIo = Executors.newFixedThreadPool(2);
    private final LinearLayout rows, editor, photos;
    private final TextView status, count, deleteChip;
    private final EditText comment;
    private final List<ImageButton> starButtons = new ArrayList<>(5);
    private int selectedRating;
    private String account, reviewId, cursor, key = UUID.randomUUID().toString();
    private volatile boolean closed;
    private boolean restoring, reviewsLoading, photosLoading, saving;
    private volatile int requestEpoch;
    private Runnable unsubscribe = () -> {};
    private AlertDialog activeDialog;

    public AndroidReviewsView(Context c) {
        this(c, new AndroidDiscoveryUi(c, PreferencesContract.PreferencesSnapshot.defaults()), null, "", null);
    }

    public AndroidReviewsView(Context c, AndroidDiscoveryUi ui, PlacesClient client, String place, Bundle saved) {
        super(c);
        this.ui = ui;
        this.client = client;
        this.place = place;
        setOrientation(VERTICAL);

        View panel = LayoutInflater.from(c).inflate(R.layout.rw_reviews_panel, this, true);
        ((TextView) panel.findViewById(R.id.rw_reviews_heading_tv)).setTextColor(ui.tokens.ink);
        ((TextView) panel.findViewById(R.id.rw_reviews_own_heading_tv)).setTextColor(ui.tokens.ink);
        ((TextView) panel.findViewById(R.id.rw_reviews_star_prompt_tv)).setTextColor(ui.tokens.inkMuted);

        LinearLayout reloadSlot = panel.findViewById(R.id.rw_reviews_reload_slot);
        if (client != null) {
            reloadSlot.addView(ui.chip(ui.s(R.string.rw_reviews_reload), ui.s(R.string.rw_reviews_reload), false, () -> load(false)));
        }
        count = panel.findViewById(R.id.rw_reviews_count_tv);
        count.setTextColor(ui.tokens.primary);
        status = panel.findViewById(R.id.rw_reviews_status_tv);
        status.setTextColor(ui.tokens.inkMuted);
        rows = panel.findViewById(R.id.rw_reviews_list_container);
        editor = panel.findViewById(R.id.rw_reviews_editor_card);
        editor.setBackground(ui.tactileCardBg());
        photos = panel.findViewById(R.id.rw_reviews_photos_container);

        LinearLayout starRow = panel.findViewById(R.id.rw_reviews_stars_row);
        int minSize = ui.dp(Math.max(48, ui.profile.minTouchTargetDp));
        for (int i = 1; i <= 5; i++) {
            final int val = i;
            ImageButton star = new ImageButton(c);
            star.setBackground(null);
            star.setMinimumWidth(minSize);
            star.setMinimumHeight(minSize);
            star.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
            star.setScaleType(ImageView.ScaleType.FIT_CENTER);
            star.setContentDescription(getResources().getQuantityString(R.plurals.rw_reviews_star_pick, val, val));
            ui.applyTactilePress(star);
            star.setOnClickListener(v -> {
                if (selectedRating != val && !restoring) key = UUID.randomUUID().toString();
                setSelectedRating(val);
            });
            starButtons.add(star);
            starRow.addView(star, new LayoutParams(minSize, minSize));
        }

        comment = ui.input(ui.s(R.string.rw_reviews_comment_hint), true);
        comment.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        ((LinearLayout) panel.findViewById(R.id.rw_reviews_comment_slot)).addView(comment);

        JulangTactileButton saveBtn = panel.findViewById(R.id.rw_reviews_save_btn);
        saveBtn.setText(ui.s(R.string.rw_reviews_save));
        saveBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
        saveBtn.applyTokens(ui.tokens, ui.profile.reducedMotionEffective, ui.profile.hapticsAllowed,
                ui.profile.soundAllowed, ui.profile.minTouchTargetDp >= 56, ui.profile.fontScaleMultiplier);
        saveBtn.setOnClickListener(v -> save());

        LinearLayout secondaryRow = panel.findViewById(R.id.rw_reviews_secondary_row);
        secondaryRow.addView(ui.chip(ui.s(R.string.rw_reviews_correction_action), ui.s(R.string.rw_reviews_correction_action), false, this::correct));
        deleteChip = ui.chip(ui.s(R.string.rw_reviews_delete_own), ui.s(R.string.rw_reviews_delete_own), false, this::delete);
        LayoutParams dcLp = new LayoutParams(-2, -2);
        dcLp.setMarginStart(ui.dp(8));
        secondaryRow.addView(deleteChip, dcLp);

        if (client == null) {
            status.setText(ui.s(R.string.rw_reviews_unconfigured));
            editor.setVisibility(GONE);
            setSelectedRating(0);
            return;
        }

        account = client.accountId();
        ReviewDraft draft = ReviewDraft.restore(account, saved == null ? null : saved.getString("draft"));
        restoring = true;
        comment.setText(draft.comment);
        setSelectedRating(draft.rating);
        key = draft.key;
        setReviewId(draft.reviewId);
        restoring = false;

        comment.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c1, int n) {}
            public void onTextChanged(CharSequence s, int a, int b, int c1) {
                if (!restoring) key = UUID.randomUUID().toString();
            }
            public void afterTextChanged(Editable e) {}
        });

        unsubscribe = client.subscribeAccount(() -> post(() -> {
            if (closed) return;
            requestEpoch++;
            reviewsLoading = photosLoading = saving = false;
            if (activeDialog != null) activeDialog.dismiss();
            account = client.accountId();
            restoring = true;
            comment.setText("");
            setSelectedRating(0);
            setReviewId(null);
            restoring = false;
            key = UUID.randomUUID().toString();
            editor.setVisibility(isGuest() ? GONE : VISIBLE);
            rows.removeAllViews();
            photos.removeAllViews();
            load(false);
            loadMine();
        }));
        editor.setVisibility(isGuest() ? GONE : VISIBLE);
        load(false);
        loadMine();
    }

    private boolean isGuest() {
        return account == null || "guest_local".equals(account);
    }

    private void setReviewId(String id) {
        reviewId = (id == null || id.isEmpty()) ? null : id;
        if (deleteChip != null) deleteChip.setVisibility(reviewId == null ? GONE : VISIBLE);
    }

    private void setSelectedRating(int ratingValue) {
        selectedRating = Math.max(0, Math.min(5, ratingValue));
        for (int i = 0; i < starButtons.size(); i++) {
            ImageButton btn = starButtons.get(i);
            boolean active = (i + 1) <= selectedRating;
            Drawable d = ContextCompat.getDrawable(getContext(), R.drawable.rw_design_ic_review_star);
            if (d != null) {
                Drawable wrapped = DrawableCompat.wrap(d.mutate());
                DrawableCompat.setTint(wrapped, active ? ui.tokens.warning : ui.tokens.outline);
                btn.setImageDrawable(wrapped);
            }
            btn.setContentDescription(active && (i + 1) == selectedRating
                    ? getResources().getQuantityString(R.plurals.rw_reviews_star_selected, selectedRating, selectedRating)
                    : getResources().getQuantityString(R.plurals.rw_reviews_star_pick, i + 1, i + 1));
        }
    }

    private void loadMine() {
        if (isGuest()) return;
        operation(() -> client.mine(place), result -> {
            if (result.hasData() && result.getData().has("review") && !result.getData().get("review").isJsonNull()) {
                JsonObject r = result.getData().getAsJsonObject("review");
                setReviewId(str(r, "reviewId"));
                if (comment.getText().length() == 0 && selectedRating == 0) {
                    restoring = true;
                    setSelectedRating(r.get("rating").getAsInt());
                    comment.setText(str(r, "comment"));
                    restoring = false;
                }
            }
        });
    }

    private void load(boolean more) {
        if (client == null || reviewsLoading) return;
        reviewsLoading = true;
        String requestedCursor = more ? cursor : null;
        editor.setVisibility(isGuest() ? GONE : VISIBLE);
        status.setText(ui.s(R.string.rw_reviews_loading));
        operation(() -> client.reviews(place, requestedCursor), result -> {
            reviewsLoading = false;
            if (!more) rows.removeAllViews();
            if (!result.hasData()) {
                status.setText(result.getUserRecoveryMessage());
                return;
            }
            JsonObject data = result.getData();
            JsonObject a = data.getAsJsonObject("aggregate");
            int n = a.get("reviewCount").getAsInt();
            count.setText(n == 0 ? ui.s(R.string.rw_reviews_empty)
                    : getResources().getQuantityString(R.plurals.rw_reviews_aggregate, n,
                            NumberFormat.getNumberInstance().format(a.get("averageRating").getAsDouble()), n));
            status.setText(result.getState() == AppResult.State.STALE
                    ? result.getUserRecoveryMessage() : ui.s(R.string.rw_reviews_opinion));

            LayoutInflater inflater = LayoutInflater.from(getContext());
            for (JsonElement el : data.getAsJsonArray("reviews")) {
                JsonObject r = el.getAsJsonObject();
                View card = inflater.inflate(R.layout.rw_reviews_item_card, rows, false);
                card.setBackground(ui.tactileCardBg());
                TextView badge = card.findViewById(R.id.rw_reviews_item_star_badge);
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(ui.tokens.primaryContainer);
                bg.setCornerRadius(ui.dp(99));
                badge.setBackground(bg);
                badge.setTextColor(ui.tokens.ink);
                badge.setText(ui.s(R.string.rw_reviews_stars_badge, r.get("rating").getAsInt()));

                TextView reportBtn = card.findViewById(R.id.rw_reviews_item_report_btn);
                boolean canReport = !isGuest() && !account.equals(str(r, "authorUserId"));
                reportBtn.setVisibility(canReport ? VISIBLE : GONE);
                if (canReport) {
                    reportBtn.setTextColor(ui.tokens.inkMuted);
                    reportBtn.setOnClickListener(v -> report("review", str(r, "reviewId")));
                }

                TextView bodyTv = card.findViewById(R.id.rw_reviews_item_body);
                bodyTv.setTextColor(ui.tokens.ink);
                String cText = str(r, "comment");
                bodyTv.setText(cText.isEmpty() ? ui.s(R.string.rw_reviews_rating_only) : cText);
                rows.addView(card);
            }

            cursor = str(data, "nextCursor");
            if (!cursor.isEmpty()) {
                JulangTactileButton next = ui.button(ui.s(R.string.rw_reviews_next), false, () -> {});
                next.setOnClickListener(v -> { rows.removeView(next); load(true); });
                rows.addView(next);
            }
            if (!more) loadPhotos(null);
        });
    }

    private void save() {
        if (saving || isGuest()) return;
        if (selectedRating < 1 || selectedRating > 5) {
            status.setText(ui.s(R.string.rw_reviews_rating_required));
            return;
        }
        int value = selectedRating;
        String draft = comment.getText().toString().trim();
        String retryKey = key;
        saving = true;
        operation(() -> client.save(place, value, draft, retryKey), r -> {
            saving = false;
            if (r.hasData()) {
                setReviewId(str(r.getData().getAsJsonObject("review"), "reviewId"));
                status.setText(ui.s(R.string.rw_reviews_saved));
                load(false);
            } else {
                status.setText(r.getUserRecoveryMessage());
            }
        });
    }

    private void delete() {
        if (saving || isGuest()) return;
        if (reviewId == null) {
            status.setText(ui.s(R.string.rw_reviews_own_missing));
            return;
        }
        String id = reviewId;
        String k = UUID.randomUUID().toString();
        activeDialog = new AlertDialog.Builder(getContext())
                .setTitle(ui.s(R.string.rw_reviews_delete_title))
                .setMessage(ui.s(R.string.rw_reviews_delete_body))
                .setNegativeButton(ui.s(R.string.rw_discover_cancel), null)
                .setPositiveButton(ui.s(R.string.rw_reviews_delete), (d, w) -> {
                    saving = true;
                    operation(() -> client.delete(place, id, k), r -> {
                        saving = false;
                        if (r.hasData()) {
                            restoring = true;
                            comment.setText("");
                            setSelectedRating(0);
                            setReviewId(null);
                            restoring = false;
                            load(false);
                        } else {
                            status.setText(r.getUserRecoveryMessage());
                        }
                    });
                }).show();
    }

    private void report(String kind, String id) {
        if (isGuest()) return;
        EditText reason = ui.input(ui.s(R.string.rw_reviews_report_reason), true);
        AlertDialog dialog = new AlertDialog.Builder(getContext())
                .setTitle(ui.s(R.string.rw_reviews_report_title))
                .setView(reason)
                .setNegativeButton(ui.s(R.string.rw_discover_cancel), null)
                .setPositiveButton(ui.s(R.string.rw_reviews_report_send), null)
                .create();
        activeDialog = dialog;
        dialog.setOnShowListener(s -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = reason.getText().toString().trim();
            if (text.isEmpty()) {
                reason.setError(ui.s(R.string.rw_reviews_report_reason));
                return;
            }
            dialog.dismiss();
            operation(() -> client.report(kind, id, text, UUID.randomUUID().toString()),
                    r -> status.setText(r.hasData() ? ui.s(R.string.rw_reviews_report_received) : r.getUserRecoveryMessage()));
        }));
        dialog.show();
    }

    private void correct() {
        if (isGuest()) return;
        EditText details = ui.input(ui.s(R.string.rw_reviews_correction_hint), true);
        AlertDialog dialog = new AlertDialog.Builder(getContext())
                .setTitle(ui.s(R.string.rw_reviews_correction_title))
                .setMessage(ui.s(R.string.rw_reviews_correction_body))
                .setView(details)
                .setNegativeButton(ui.s(R.string.rw_discover_cancel), null)
                .setPositiveButton(ui.s(R.string.rw_reviews_send), null)
                .create();
        activeDialog = dialog;
        dialog.setOnShowListener(s -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = details.getText().toString().trim();
            if (text.isEmpty()) {
                details.setError(ui.s(R.string.rw_reviews_correction_hint));
                return;
            }
            dialog.dismiss();
            operation(() -> client.correction(place, text, null, UUID.randomUUID().toString()),
                    r -> status.setText(r.hasData() ? ui.s(R.string.rw_reviews_correction_received) : r.getUserRecoveryMessage()));
        }));
        dialog.show();
    }

    private void loadPhotos(String photoCursor) {
        if (photosLoading) return;
        photosLoading = true;
        if (photoCursor == null) {
            photos.removeAllViews();
            TextView pHead = ui.text(ui.s(R.string.rw_reviews_photos_heading), 18, true);
            pHead.setPadding(0, ui.dp(14), 0, ui.dp(2));
            photos.addView(pHead);
            photos.addView(ui.text(ui.s(R.string.rw_reviews_photos_help), 13, false));
        }
        operation(() -> client.photos(place, photoCursor), result -> {
            photosLoading = false;
            if (!result.hasData()) {
                photos.addView(ui.text(result.getUserRecoveryMessage(), 14, false));
                return;
            }
            JsonArray entries = result.getData().getAsJsonArray("photos");
            if (entries.isEmpty()) photos.addView(ui.text(ui.s(R.string.rw_reviews_photos_empty), 14, false));
            for (JsonElement el : entries) addPhotoCard(el.getAsJsonObject());
            String nextCursor = str(result.getData(), "nextCursor");
            if (!nextCursor.isEmpty()) {
                JulangTactileButton next = ui.button(ui.s(R.string.rw_reviews_photos_next), false, () -> {});
                next.setOnClickListener(v -> { photos.removeView(next); loadPhotos(nextCursor); });
                photos.addView(next);
            }
        });
    }

    private void addPhotoCard(JsonObject p) {
        String id = str(p, "mediaId"), alt = str(p, "altDescription");
        LinearLayout card = ui.column();
        card.setBackground(ui.tactileCardBg());
        card.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(14));
        LayoutParams pcLp = new LayoutParams(-1, -2);
        pcLp.topMargin = ui.dp(8);

        ImageView image = new ImageView(getContext());
        image.setAdjustViewBounds(true);
        image.setMinimumHeight(ui.dp(160));
        image.setMaxHeight(ui.dp(180));
        image.setBackgroundColor(ui.tokens.surfaceElevated);
        image.setContentDescription(alt);
        card.addView(image);

        TextView meta = ui.text(ui.s(R.string.rw_reviews_photo_meta, alt, str(p, "license"),
                !"ACTIVE".equals(str(p, "moderationState")) ? ui.s(R.string.rw_reviews_photo_pending) : ui.s(R.string.rw_reviews_photo_public),
                str(p, "attributionName")), 13, false);
        meta.setPadding(0, ui.dp(6), 0, ui.dp(4));
        card.addView(meta);

        String expected = account;
        int epoch = requestEpoch;
        imageIo.execute(() -> {
            AppResult<byte[]> raw = client.asAccount(expected, () -> client.thumbnail(id));
            Bitmap bitmap = raw.hasData() && PlacesPayloadValidator.boundedThumbnail(raw.getData())
                    ? BitmapFactory.decodeByteArray(raw.getData(), 0, raw.getData().length) : null;
            post(() -> {
                if (!closed && epoch == requestEpoch && expected.equals(account) && expected.equals(client.accountId())) {
                    if (bitmap != null) image.setImageBitmap(bitmap);
                    else {
                        image.setContentDescription(ui.s(R.string.rw_reviews_photo_error, alt));
                        card.addView(ui.text(ui.s(R.string.rw_reviews_photo_error_visible), 13, false));
                    }
                } else if (bitmap != null) {
                    bitmap.recycle();
                }
            });
        });

        if (account.equals(str(p, "ownerUserId"))) {
            card.addView(ui.button(ui.s(R.string.rw_reviews_photo_delete), false, () ->
                    activeDialog = new AlertDialog.Builder(getContext())
                            .setTitle(ui.s(R.string.rw_reviews_photo_delete_title))
                            .setNegativeButton(ui.s(R.string.rw_discover_cancel), null)
                            .setPositiveButton(ui.s(R.string.rw_reviews_delete), (d, w) ->
                                    operation(() -> client.deletePhoto(id, UUID.randomUUID().toString()), r -> {
                                        if (r.hasData()) loadPhotos(null);
                                        else status.setText(r.getUserRecoveryMessage());
                                    })).show()));
        } else if (!isGuest()) {
            card.addView(ui.chip(ui.s(R.string.rw_reviews_photo_report), ui.s(R.string.rw_reviews_photo_report), false,
                    () -> report("photo", id)));
        }
        photos.addView(card, pcLp);
    }

    private void operation(Supplier<AppResult<JsonObject>> work, Consumer<AppResult<JsonObject>> done) {
        if (closed || client == null) return;
        String started = account;
        int epoch = requestEpoch;
        io.execute(() -> {
            AppResult<JsonObject> result;
            try {
                result = closed || epoch != requestEpoch || Thread.currentThread().isInterrupted()
                        ? AppResult.canceled() : client.asAccount(started, work);
            } catch (RuntimeException e) {
                result = AppResult.error(ui.s(R.string.rw_reviews_response_error), "places_response", false);
            }
            final AppResult<JsonObject> r = result;
            post(() -> {
                if (!closed && epoch == requestEpoch && Objects.equals(started, account) && Objects.equals(started, client.accountId())) {
                    done.accept(r);
                }
            });
        });
    }

    private static String str(JsonObject o, String k) {
        return !o.has(k) || o.get(k).isJsonNull() ? "" : o.get(k).getAsString();
    }

    public Bundle saveDraft() {
        Bundle b = new Bundle();
        if (account != null) {
            b.putString("draft", ReviewDraft.capture(account, selectedRating, comment.getText().toString(), key, reviewId).json());
        }
        return b;
    }

    public void close() {
        closed = true;
        requestEpoch++;
        if (activeDialog != null) activeDialog.dismiss();
        unsubscribe.run();
        io.shutdownNow();
        imageIo.shutdownNow();
    }
}
