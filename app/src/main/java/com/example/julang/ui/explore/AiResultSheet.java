package com.example.julang.ui.explore;

import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.example.julang.R;
import com.example.julang.data.AiResult;
import com.example.julang.databinding.SheetAiResultBinding;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;

/** Bottom sheet hasil pengenalan budaya AI. */
public final class AiResultSheet {

    public interface Listener {
        void onSeeOnMap(AiResult result);

        void onDiscuss(AiResult result);
    }

    private AiResultSheet() {
    }

    public static void show(AppCompatActivity activity, Bitmap image, AiResult result,
                            Listener listener) {
        if (activity == null || activity.isFinishing() || result == null) {
            return;
        }
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        SheetAiResultBinding binding = SheetAiResultBinding.inflate(
                LayoutInflater.from(activity), null, false);
        dialog.setContentView(binding.getRoot());
        BottomSheetBehavior<?> behavior = dialog.getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);

        if (image != null) {
            binding.imgAi.setImageBitmap(image);
        }
        binding.tvAiBadge.setText(result.offline
                ? R.string.explore_ai_local_badge : R.string.explore_ai_gemini_badge);
        binding.tvAiPlace.setText(result.placeName == null || result.placeName.isEmpty()
                ? activity.getString(R.string.ai_no_match) : result.placeName);
        binding.tvAiCategory.setText(result.category == null ? "" : result.category);
        binding.tvAiConfidence.setText(activity.getString(
                R.string.ai_confidence, result.confidence));
        binding.aiConfidenceBar.setProgressCompat(result.confidence, true);
        binding.tvAiDescription.setText(result.description);

        binding.chipAiValues.removeAllViews();
        if (result.culturalValues == null || result.culturalValues.isEmpty()) {
            binding.tvAiValuesTitle.setVisibility(View.GONE);
            binding.chipAiValues.setVisibility(View.GONE);
        } else {
            for (String value : result.culturalValues) {
                Chip chip = new Chip(activity);
                chip.setText(value);
                chip.setCheckable(false);
                chip.setClickable(false);
                chip.setChipBackgroundColorResource(R.color.primary_container);
                chip.setTextColor(activity.getColor(R.color.on_primary_container));
                chip.setTextSize(11);
                binding.chipAiValues.addView(chip);
            }
        }

        if (result.etiquette == null || result.etiquette.isEmpty()) {
            binding.tvAiEtiquetteTitle.setVisibility(View.GONE);
            binding.tvAiEtiquette.setVisibility(View.GONE);
        } else {
            StringBuilder sb = new StringBuilder();
            for (String e : result.etiquette) {
                sb.append("• ").append(e).append('\n');
            }
            binding.tvAiEtiquette.setText(sb.toString().trim());
        }

        if (result.bestPhotoSpot == null || result.bestPhotoSpot.isEmpty()) {
            binding.cardAiPhotoSpot.setVisibility(View.GONE);
        } else {
            binding.tvAiPhotoSpot.setText(result.bestPhotoSpot);
        }
        if (result.notes == null || result.notes.isEmpty()) {
            binding.tvAiNotes.setVisibility(View.GONE);
        } else {
            binding.tvAiNotes.setText(result.notes);
        }

        binding.btnAiMap.setOnClickListener(v -> {
            dialog.dismiss();
            if (listener != null) {
                listener.onSeeOnMap(result);
            }
        });
        binding.btnAiChat.setOnClickListener(v -> {
            dialog.dismiss();
            if (listener != null) {
                listener.onDiscuss(result);
            }
        });
        binding.btnAiClose.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
    }
}

