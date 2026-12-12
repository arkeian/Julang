package com.example.julang.rework.map;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.RouteRef;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.settings.AccessibilityEffectApplier;

import java.util.ArrayList;
import java.util.List;

/**
 * Accessible RecyclerView adapter displaying either search hits or turn-by-turn maneuvers ([MAP003]).
 */
public final class MapPlaceListAdapter extends RecyclerView.Adapter<MapPlaceListAdapter.Holder> {

    public interface OnPlaceSelectedListener {
        void onPlaceSelected(CanonicalPlaceSearchEngine.SearchHit hit);
    }

    private final List<CanonicalPlaceSearchEngine.SearchHit> placeHits = new ArrayList<>();
    private final List<RouteRef.Maneuver> maneuvers = new ArrayList<>();
    private boolean showingManeuvers;
    private JulangTokens tokens;
    private AccessibilityEffectApplier.AppliedProfile profile;
    private final OnPlaceSelectedListener listener;

    public MapPlaceListAdapter(
            JulangTokens tokens,
            AccessibilityEffectApplier.AppliedProfile profile,
            OnPlaceSelectedListener listener) {
        this.tokens = tokens;
        this.profile = profile;
        this.listener = listener;
    }

    public void submitPlaces(
            List<CanonicalPlaceSearchEngine.SearchHit> hits,
            JulangTokens tokens,
            AccessibilityEffectApplier.AppliedProfile profile) {
        this.showingManeuvers = false;
        this.placeHits.clear();
        if (hits != null) {
            this.placeHits.addAll(hits);
        }
        this.tokens = tokens;
        this.profile = profile;
        notifyDataSetChanged();
    }

    public void submitManeuvers(
            List<RouteRef.Maneuver> steps,
            JulangTokens tokens,
            AccessibilityEffectApplier.AppliedProfile profile) {
        this.showingManeuvers = true;
        this.maneuvers.clear();
        if (steps != null) {
            this.maneuvers.addAll(steps);
        }
        this.tokens = tokens;
        this.profile = profile;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return showingManeuvers ? maneuvers.size() : placeHits.size();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.rw_map_item_place, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Context ctx = holder.root.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;
        int minPx = Math.round(profile.minTouchTargetDp * density);
        holder.root.setMinimumHeight(minPx);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(14 * density);
        bg.setColor(tokens.surface);
        bg.setStroke(Math.round(tokens.outlineStrokeDp * density), tokens.outline);
        holder.root.setBackground(bg);

        holder.title.setTextColor(tokens.ink);
        holder.subtitle.setTextColor(tokens.inkMuted);
        holder.distance.setTextColor(tokens.primary);
        holder.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * profile.fontScaleMultiplier);
        holder.subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * profile.fontScaleMultiplier);
        holder.distance.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * profile.fontScaleMultiplier);
        holder.subtitle.setTypeface(null, profile.boldText ? Typeface.BOLD : Typeface.NORMAL);
        holder.icon.setColorFilter(tokens.primary);

        if (showingManeuvers) {
            RouteRef.Maneuver mv = maneuvers.get(position);
            holder.icon.setImageResource(R.drawable.rw_design_ic_navigation);
            String cleanInstruction = mv.instructionText == null ? "" : mv.instructionText
                    .replaceFirst("\\s*\\(\\d+(?:[.,]\\d+)?\\s*(?:m|km)\\)\\s*$", "");
            holder.title.setText(cleanInstruction);
            holder.subtitle.setText(mv.roadName.isEmpty() ? "Langkah navigasi" : mv.roadName);
            holder.distance.setText(MapGeoMath.formatDistanceIndonesian(mv.distanceMeters));
            holder.root.setOnClickListener(null);
            holder.root.setClickable(false);
        } else {
            CanonicalPlaceSearchEngine.SearchHit hit = placeHits.get(position);
            holder.icon.setImageResource(MapPlacePresentation.icon(hit.place.getCategory()));
            holder.title.setText(hit.displayTitle);
            String regionText = hit.place.getRegion() == null ? hit.place.getCategory()
                    : hit.place.getCategory() + " · " + hit.place.getRegion();
            holder.subtitle.setText(regionText);
            holder.distance.setText(hit.distanceLabel);
            holder.root.setClickable(true);
            holder.root.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onPlaceSelected(hit);
                }
            });
        }
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final View root;
        final ImageView icon;
        final TextView title;
        final TextView subtitle;
        final TextView distance;

        Holder(@NonNull View itemView) {
            super(itemView);
            root = itemView.findViewById(R.id.rw_map_place_item_root);
            icon = itemView.findViewById(R.id.rw_map_place_item_icon);
            title = itemView.findViewById(R.id.rw_map_place_item_title);
            subtitle = itemView.findViewById(R.id.rw_map_place_item_subtitle);
            distance = itemView.findViewById(R.id.rw_map_place_item_distance);
        }
    }
}
