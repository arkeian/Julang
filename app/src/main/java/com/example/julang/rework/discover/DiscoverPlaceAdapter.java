package com.example.julang.rework.discover;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.JulangApplication;
import com.example.julang.R;
import com.example.julang.data.CulturePlace;
import com.example.julang.data.CultureRepository;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.places.CanonicalPlaceRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * RecyclerView adapter rendering PlaceRef cards using XML ViewHolders,
 * illustrated Nusantara category thumbnails, tactile press scale, and clean bookmark toggles.
 */
public final class DiscoverPlaceAdapter extends ListAdapter<DiscoverPlaceAdapter.PlaceRow, DiscoverPlaceAdapter.PlaceViewHolder> {

    public interface Listener {
        void onPlaceSelected(PlaceRef place);
        void onToggleSaved(PlaceRef place, boolean desiredSaved);
        String localizeCategory(String rawCategory);
    }

    static final class PlaceRow {
        final PlaceRef place;
        final boolean saved;
        final boolean saveEnabled;

        PlaceRow(PlaceRef place, boolean saved, boolean saveEnabled) {
            this.place = place;
            this.saved = saved;
            this.saveEnabled = saveEnabled;
        }
    }

    private static final DiffUtil.ItemCallback<PlaceRow> DIFF = new DiffUtil.ItemCallback<PlaceRow>() {
        @Override
        public boolean areItemsTheSame(@NonNull PlaceRow a, @NonNull PlaceRow b) {
            return Objects.equals(a.place.getPlaceId(), b.place.getPlaceId());
        }

        @Override
        public boolean areContentsTheSame(@NonNull PlaceRow a, @NonNull PlaceRow b) {
            return a.saved == b.saved
                    && a.saveEnabled == b.saveEnabled
                    && Objects.equals(a.place.getDisplayName(), b.place.getDisplayName())
                    && Objects.equals(a.place.getCategory(), b.place.getCategory())
                    && Objects.equals(a.place.getRegion(), b.place.getRegion());
        }
    };

    private final AndroidDiscoveryUi ui;
    private final CanonicalPlaceRepository repository;
    private final Listener listener;

    public DiscoverPlaceAdapter(
            AndroidDiscoveryUi ui,
            CanonicalPlaceRepository repository,
            Listener listener) {
        super(DIFF);
        this.ui = ui;
        this.repository = repository;
        this.listener = listener;
    }

    public void submitData(List<PlaceRef> nextItems, Set<String> nextSavedIds, boolean canSave) {
        List<PlaceRow> rows = new ArrayList<>();
        if (nextItems != null) {
            for (PlaceRef p : nextItems) {
                boolean isSaved = nextSavedIds != null && nextSavedIds.contains(p.getPlaceId());
                rows.add(new PlaceRow(p, isSaved, canSave));
            }
        }
        submitList(rows);
    }

    @NonNull
    @Override
    public PlaceViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.rw_discover_place_card, parent, false);
        return new PlaceViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull PlaceViewHolder h, int position) {
        PlaceRow row = getItem(position);
        h.bind(row.place, row.saved, row.saveEnabled, ui, repository, listener);
    }

    static final class PlaceViewHolder extends RecyclerView.ViewHolder {
        private final ImageView thumb;
        private final TextView badge;
        private final TextView region;
        private final TextView title;
        private final TextView excerpt;
        private final ImageButton saveChip;
        private final ImageView chevron;

        PlaceViewHolder(@NonNull View itemView) {
            super(itemView);
            thumb = itemView.findViewById(R.id.rw_discover_card_thumb);
            thumb.setClipToOutline(true);
            badge = itemView.findViewById(R.id.rw_discover_card_badge);
            region = itemView.findViewById(R.id.rw_discover_card_region);
            title = itemView.findViewById(R.id.rw_discover_card_title);
            excerpt = itemView.findViewById(R.id.rw_discover_card_excerpt);
            saveChip = itemView.findViewById(R.id.rw_discover_card_save_chip);
            chevron = itemView.findViewById(R.id.rw_discover_card_chevron);
        }

        void bind(
                PlaceRef p,
                boolean isSaved,
                boolean saveEnabled,
                AndroidDiscoveryUi ui,
                CanonicalPlaceRepository repository,
                Listener listener) {
            itemView.setBackground(ui.tactileCardBg());
            itemView.setContentDescription(ui.s(R.string.rw_discover_explore_place, p.getDisplayName()));
            itemView.setOnClickListener(v -> listener.onPlaceSelected(p));
            ui.applyTactilePress(itemView);

            thumb.setImageResource(realPhotoResForPlace(itemView.getContext(), p));

            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setColor(ui.tokens.primaryContainer);
            badgeBg.setCornerRadius(ui.dp(8));
            badge.setBackground(badgeBg);
            badge.setTextColor(ui.tokens.primary);
            badge.setText(listener.localizeCategory(p.getCategory()));

            region.setTextColor(ui.tokens.inkMuted);
            region.setText(p.getRegion() == null ? ui.s(R.string.rw_discover_region_unknown) : p.getRegion());

            title.setTextColor(ui.tokens.ink);
            title.setText(p.getDisplayName());

            CanonicalPlaceRepository.Detail d = repository.detail(p.getPlaceId());
            if (d.description != null && !d.description.trim().isEmpty()) {
                excerpt.setVisibility(View.VISIBLE);
                excerpt.setTextColor(ui.tokens.inkMuted);
                excerpt.setText(d.description);
            } else {
                excerpt.setVisibility(View.GONE);
            }

            saveChip.setImageResource(isSaved
                    ? R.drawable.rw_design_ic_bookmark_filled
                    : R.drawable.rw_design_ic_bookmark_outline);
            saveChip.setColorFilter(isSaved ? ui.tokens.primary : ui.tokens.inkMuted);
            saveChip.setContentDescription(ui.s(
                    isSaved ? R.string.rw_discover_saved_remove_named : R.string.rw_discover_saved_add_named,
                    p.getDisplayName()));
            saveChip.setSelected(isSaved);
            saveChip.setEnabled(saveEnabled);
            saveChip.setOnClickListener(v -> listener.onToggleSaved(p, !isSaved));

            if (chevron.getDrawable() != null) {
                DrawableCompat.setTint(DrawableCompat.wrap(chevron.getDrawable().mutate()), ui.tokens.inkMuted);
            }
        }

        private static int realPhotoResForPlace(Context ctx, PlaceRef place) {
            CultureRepository repo = ctx.getApplicationContext() instanceof JulangApplication
                    ? ((JulangApplication) ctx.getApplicationContext()).getCultureRepository()
                    : new CultureRepository(ctx.getApplicationContext());
            CulturePlace legacy = repo.byId(place.getPlaceId());
            if (legacy != null && legacy.imageName != null && !legacy.imageName.trim().isEmpty()) {
                int id = ctx.getResources().getIdentifier(
                        legacy.imageName.trim(), "drawable", ctx.getPackageName());
                if (id != 0) return id;
            }
            if ("Candi".equals(place.getCategory())) return R.drawable.photo_borobudur;
            if ("Masjid".equals(place.getCategory())) return R.drawable.photo_istiqlal;
            return R.drawable.photo_keraton;
        }
    }
}
