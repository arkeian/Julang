package com.example.julang.rework.downloads;

import android.app.AlertDialog;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.StatFs;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.JulangApplication;
import com.example.julang.R;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.settings.JulangPreferencesStore;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tactile XML + RecyclerView optional scene/pack download manager ([3D015]-[3D017], [PER002]-[PER004]).
 * Enforces explicit download consent, Wi-Fi preference, SHA-256 verification, and delete reclamation.
 */
public final class AssetPacksFragment extends Fragment implements AssetPackAdapter.Listener {
    public interface Host {
        String assetPacksBaseUrl();
    }

    private static final String PACK_CATALOG_ASSET = "rework/landmarks/pack_catalog_v1.json";

    private final ExecutorService downloadExecutor = Executors.newSingleThreadExecutor();
    private JulangTokens tokens;
    private JulangPreferencesStore prefsStore;
    private AssetPackDownloadManager manager;
    private AssetPackAdapter adapter;
    private final List<AssetPackManifest> manifests = new ArrayList<>();
    private SwitchCompat wifiSwitch;
    private TextView emptyTv;
    private AlertDialog activeDialog;
    private String baseEndpoint = "http://127.0.0.1:8080";

    public void setBaseEndpoint(String endpoint) {
        if (endpoint != null && !endpoint.trim().isEmpty()) {
            this.baseEndpoint = endpoint.trim();
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        if (getActivity() instanceof Host) {
            setBaseEndpoint(((Host) getActivity()).assetPacksBaseUrl());
        }
        prefsStore = requireContext().getApplicationContext() instanceof JulangApplication
                ? ((JulangApplication) requireContext().getApplicationContext()).getPreferencesStore()
                : JulangPreferencesStore.create(requireContext(), "guest_local");
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        tokens = JulangThemeResolver.resolve(requireContext(), snap);

        View root = inflater.inflate(R.layout.rw_downloads_fragment, container, false);
        root.setBackgroundColor(tokens.canvas);
        LinearLayout body = root.findViewById(R.id.rw_downloads_body);
        ViewCompat.setOnApplyWindowInsetsListener(body, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(dp(20), dp(12) + bars.top, dp(20), dp(28) + bars.bottom);
            return insets;
        });

        ImageButton backBtn = root.findViewById(R.id.rw_downloads_back_btn);
        backBtn.setColorFilter(tokens.ink);
        backBtn.setOnClickListener(v -> {
            if (isAdded()) getParentFragmentManager().popBackStack();
        });

        ((TextView) root.findViewById(R.id.rw_downloads_title_tv)).setTextColor(tokens.ink);
        ((TextView) root.findViewById(R.id.rw_downloads_intro_tv)).setTextColor(tokens.inkMuted);
        wifiSwitch = root.findViewById(R.id.rw_downloads_wifi_switch);
        wifiSwitch.setTextColor(tokens.ink);
        wifiSwitch.setChecked(snap.wifiOnlyDownloads);
        wifiSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (prefsStore != null && prefsStore.snapshot().wifiOnlyDownloads != checked) {
                prefsStore.setWifiOnlyDownloads(checked);
            }
        });
        emptyTv = root.findViewById(R.id.rw_downloads_empty_tv);

        File packsRoot = new File(requireContext().getNoBackupFilesDir(), "rw_packs");
        manager = new AssetPackDownloadManager(packsRoot, createHttpTransport());
        adapter = new AssetPackAdapter(tokens, snap != null && snap.reducedMotion, this);

        RecyclerView rv = root.findViewById(R.id.rw_downloads_recycler);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        loadManifests();
        refreshList();
        return root;
    }

    private void loadManifests() {
        manifests.clear();
        try (InputStream is = requireContext().getAssets().open(PACK_CATALOG_ASSET)) {
            AssetPackManifest.Catalog catalog = AssetPackManifest.catalogFromStream(is);
            manifests.addAll(catalog.safePacks());
            for (AssetPackManifest m : manifests) {
                manager.inspectInitialState(m);
            }
        } catch (Exception ignored) {
            // Empty list shows explicit empty state message
        }
    }

    private void refreshList() {
        if (manifests.isEmpty()) {
            emptyTv.setVisibility(View.VISIBLE);
            adapter.submitList(null);
            return;
        }
        emptyTv.setVisibility(View.GONE);
        List<AssetPackDownloadManager.PackState> next = new ArrayList<>();
        for (AssetPackManifest m : manifests) {
            AssetPackDownloadManager.PackState s = manager.getState(m.packId);
            if (s != null) next.add(s);
        }
        adapter.submitList(next);
    }

    @Override
    public void onRequestDownload(AssetPackManifest pack) {
        if (activeDialog != null) activeDialog.dismiss();
        activeDialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.rw_downloads_confirm_title)
                .setMessage(getString(R.string.rw_downloads_confirm_body,
                        pack.title, AssetPackAdapter.PackViewHolder.formatBytes(pack.byteSize)))
                .setNegativeButton(R.string.rw_downloads_confirm_no, null)
                .setPositiveButton(R.string.rw_downloads_confirm_yes, (d, w) -> startTransfer(pack))
                .show();
    }

    private void startTransfer(AssetPackManifest pack) {
        boolean wifiOnly = wifiSwitch == null || wifiSwitch.isChecked();
        boolean unmetered = isUnmeteredNetwork();
        long usable = new StatFs(requireContext().getNoBackupFilesDir().getAbsolutePath()).getAvailableBytes();

        downloadExecutor.execute(() -> manager.startOrResume(pack, wifiOnly, unmetered, usable, state -> {
            if (getView() != null) {
                requireView().post(this::refreshList);
            }
        }));
    }

    @Override
    public void onPause(AssetPackManifest pack) {
        manager.pause(pack, state -> refreshList());
    }

    @Override
    public void onCancel(AssetPackManifest pack) {
        manager.cancel(pack, state -> refreshList());
    }

    @Override
    public void onDelete(AssetPackManifest pack) {
        if (activeDialog != null) activeDialog.dismiss();
        activeDialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.rw_downloads_delete_title)
                .setMessage(getString(R.string.rw_downloads_delete_body, pack.title))
                .setNegativeButton(R.string.rw_downloads_confirm_no, null)
                .setPositiveButton(R.string.rw_downloads_delete_yes, (d, w) ->
                        manager.deleteInstalled(pack, state -> refreshList()))
                .show();
    }

    private boolean isUnmeteredNetwork() {
        ConnectivityManager cm = (ConnectivityManager) requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
    }

    private AssetPackDownloadManager.Transport createHttpTransport() {
        return (manifest, offsetBytes, consumer, canceled) -> {
            URL url = new URL(baseEndpoint + manifest.downloadPath);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(10000);
            if (offsetBytes > 0L) {
                conn.setRequestProperty("Range", "bytes=" + offsetBytes + "-");
            }
            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                conn.disconnect();
                throw new IOException("HTTP " + code);
            }
            if (offsetBytes > 0 && code == HttpURLConnection.HTTP_PARTIAL) {
                String range = conn.getHeaderField("Content-Range");
                if (range == null || !range.startsWith("bytes " + offsetBytes + "-")) {
                    conn.disconnect();
                    throw new IOException("Unexpected Content-Range");
                }
            }
            byte[] buf = new byte[8192];
            try (InputStream is = conn.getInputStream()) {
                if (offsetBytes > 0 && code == HttpURLConnection.HTTP_OK) {
                    long remaining = offsetBytes;
                    while (remaining > 0) {
                        int n = is.read(buf, 0, (int) Math.min(buf.length, remaining));
                        if (n < 0) throw new IOException("Short full response");
                        remaining -= n;
                    }
                }
                int n;
                while (!canceled.isCanceledOrPaused() && (n = is.read(buf)) != -1) {
                    consumer.onChunk(buf, n);
                }
            } finally {
                conn.disconnect();
            }
        };
    }

    @Override
    public void onDestroyView() {
        if (activeDialog != null) {
            activeDialog.dismiss();
            activeDialog = null;
        }
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        downloadExecutor.shutdownNow();
        super.onDestroy();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
