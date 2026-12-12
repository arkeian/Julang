package com.example.julang.rework.discover;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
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

/** RecyclerView adapter rendering PlaceRef cards using XML ViewHolders and tactile bookmark toggles. */
public final class DiscoverPlaceAdapter extends ListAdapter<DiscoverPlaceAdapter.PlaceRow, DiscoverPlaceAdapter.PlaceViewHolder> {

    public interface Listener {
        void onPlaceSelected(PlaceRef place);
        void onToggleSaved(PlaceRef place, boolean desiredSaved);
        String localizeCategory(String rawCategory);
    }

    static final class PlaceRow {
        final PlaceRef place;
        final boolean saved, saveEnabled;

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
            return a.saved == b.saved && a.saveEnabled == b.saveEnabled
                    && Objects.equals(a.place.getDisplayName(), b.place.getDisplayName())
                    && Objects.equals(a.place.getCategory(), b.place.getCategory())
                    && Objects.equals(a.place.getRegion(), b.place.getRegion());
        }
    };

    private final AndroidDiscoveryUi ui;
    private final CanonicalPlaceRepository repository;
    private final Listener listener;

    public DiscoverPlaceAdapter(AndroidDiscoveryUi ui, CanonicalPlaceRepository repository, Listener listener) {
        super(DIFF);
        this.ui = ui;
        this.repository = repository;
        this.listener = listener;
    }

    public void submitData(List<PlaceRef> nextItems, Set<String> nextSavedIds, boolean canSave) {
        List<PlaceRow> rows = new ArrayList<>();
        if (nextItems != null) {
            for (PlaceRef p : nextItems) {
                rows.add(new PlaceRow(p, nextSavedIds != null && nextSavedIds.contains(p.getPlaceId()), canSave));
            }
        }
        submitList(rows);
    }

    @NonNull
    @Override
    public PlaceViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new PlaceViewHolder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.rw_discover_place_card, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull PlaceViewHolder h, int position) {
        PlaceRow row = getItem(position);
        h.bind(row.place, row.saved, row.saveEnabled, ui, repository, listener);
    }

    @DrawableRes
    static int photoResForPlace(Context ctx, PlaceRef place) {
        CulturePlace legacy = legacyPlace(ctx, place.getPlaceId());
        if (legacy != null && legacy.imageName != null) {
            int mapped = mapPhotoDrawable(legacy.imageName.trim());
            if (mapped != 0) return mapped;
        }
        return R.drawable.rw_discover_thumb_heritage;
    }

    static CulturePlace legacyPlace(Context ctx, String placeId) {
        Context app = ctx.getApplicationContext();
        CultureRepository repo = app instanceof JulangApplication
                ? ((JulangApplication) app).getCultureRepository()
                : new CultureRepository(app);
        return repo.byId(placeId);
    }

    @DrawableRes
    private static int mapPhotoDrawable(String name) {
        switch (name) {
            case "photo_ampel": return R.drawable.photo_ampel;
            case "photo_banda_neira": return R.drawable.photo_banda_neira;
            case "photo_borobudur": return R.drawable.photo_borobudur;
            case "photo_danau_toba": return R.drawable.photo_danau_toba;
            case "photo_gunung_padang": return R.drawable.photo_gunung_padang;
            case "photo_istiqlal": return R.drawable.photo_istiqlal;
            case "photo_kampung_naga": return R.drawable.photo_kampung_naga;
            case "photo_keraton": return R.drawable.photo_keraton;
            case "photo_kota_lama": return R.drawable.photo_kota_lama;
            case "photo_muaro_jambi": return R.drawable.photo_muaro_jambi;
            case "photo_prambanan": return R.drawable.photo_prambanan;
            case "photo_rumah_gadang": return R.drawable.photo_rumah_gadang;
            case "photo_tana_toraja": return R.drawable.photo_tana_toraja;
            case "photo_tirta_empul": return R.drawable.photo_tirta_empul;
            case "photo_trowulan": return R.drawable.photo_trowulan;
            case "photo_wae_rebo": return R.drawable.photo_wae_rebo;
            default: return 0;
        }
    }

    static final class PlaceViewHolder extends RecyclerView.ViewHolder {
        private final ImageView thumb, chevron;
        private final TextView badge, region, title, excerpt;
        private final ImageButton saveChip;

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

        void bind(PlaceRef p, boolean isSaved, boolean saveEnabled, AndroidDiscoveryUi ui,
                  CanonicalPlaceRepository repository, Listener listener) {
            itemView.setBackground(ui.tactileCardBg());
            itemView.setContentDescription(ui.s(R.string.rw_discover_explore_place, p.getDisplayName()));
            itemView.setOnClickListener(v -> listener.onPlaceSelected(p));
            ui.applyTactilePress(itemView);

            thumb.setImageResource(photoResForPlace(itemView.getContext(), p));
            badge.setBackground(null);
            badge.setPadding(0, 0, 0, 0);
            badge.setTextColor(ui.tokens.primary);
            badge.setText(listener.localizeCategory(p.getCategory()));
            region.setTextColor(ui.tokens.inkMuted);
            region.setText(p.getRegion() == null ? ui.s(R.string.rw_discover_region_unknown) : p.getRegion());
            title.setTextColor(ui.tokens.ink);
            title.setText(p.getDisplayName());

            CanonicalPlaceRepository.Detail d = repository.detail(p.getPlaceId());
            if (d != null && d.description != null && !d.description.trim().isEmpty()) {
                excerpt.setVisibility(View.VISIBLE);
                excerpt.setTextColor(ui.tokens.inkMuted);
                excerpt.setText(d.description);
            } else {
                excerpt.setVisibility(View.GONE);
            }

            saveChip.setImageResource(isSaved ? R.drawable.rw_design_ic_bookmark_filled : R.drawable.rw_design_ic_bookmark_outline);
            saveChip.setColorFilter(isSaved ? ui.tokens.primary : ui.tokens.inkMuted);
            saveChip.setContentDescription(ui.s(isSaved ? R.string.rw_discover_saved_remove_named : R.string.rw_discover_saved_add_named, p.getDisplayName()));
            saveChip.setSelected(isSaved);
            saveChip.setEnabled(saveEnabled);
            saveChip.setOnClickListener(v -> listener.onToggleSaved(p, !isSaved));
            if (chevron.getDrawable() != null) {
                DrawableCompat.setTint(DrawableCompat.wrap(chevron.getDrawable().mutate()), ui.tokens.inkMuted);
            }
        }
    }
}
