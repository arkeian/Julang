package com.example.julang.ui.discussion;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.julang.JulangApplication;
import com.example.julang.MainActivity;
import com.example.julang.R;
import com.example.julang.data.DiscussionRepository;
import com.example.julang.databinding.FragmentDiscussionBinding;

/** Daftar ruang diskusi per destinasi. */
public class DiscussionFragment extends Fragment {

    private FragmentDiscussionBinding binding;
    private RoomAdapter adapter;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDiscussionBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        MainActivity main = (MainActivity) requireActivity();
        DiscussionRepository repository = main.getDiscussionRepository();
        adapter = new RoomAdapter(place ->
                main.openChat(place.id, null));
        binding.rvRooms.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvRooms.setAdapter(adapter);
        adapter.submit(main.getCultureRepository().getPlaces());
        binding.emptyState.setVisibility(
                main.getCultureRepository().getPlaces().isEmpty() ? View.VISIBLE : View.GONE);

        boolean online = repository.isOnline();
        if (online) {
            binding.tvDiscussionMode.setBackgroundResource(R.drawable.bg_online_banner);
            binding.tvDiscussionMode.setTextColor(
                    requireContext().getColor(R.color.on_primary_container));
            binding.tvDiscussionMode.setText(R.string.discussion_online_banner);
        } else {
            binding.tvDiscussionMode.setBackgroundResource(R.drawable.bg_local_banner);
            binding.tvDiscussionMode.setTextColor(
                    requireContext().getColor(R.color.on_secondary_container));
            binding.tvDiscussionMode.setText(R.string.discussion_local_banner);
        }
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
