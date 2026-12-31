package com.qingbo.player;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

public class MainActivity extends android.app.Activity {
    private static final int REQUEST_PICK = 1001;
    private static final int REQUEST_PERMISSION = 1002;
    private static final int TAB_RECENT = 0;
    private static final int TAB_LIBRARY = 1;
    private static final int EMPTY_NONE = 0;
    private static final int EMPTY_OPEN_FILE = 1;
    private static final int EMPTY_REQUEST_PERMISSION = 2;
    private static final int EMPTY_VIEW_ALL = 3;

    private SharedPreferences prefs;
    private ListView listView;
    private MediaAdapter adapter;
    private ThumbnailLoader thumbnails;
    private final List<MediaItem> items = new ArrayList<>();
    private final List<MediaItem> libraryAll = new ArrayList<>();
    private View emptyState;
    private ImageView emptyIcon;
    private TextView emptyTitle;
    private TextView emptySubtitle;
    private TextView emptyAction;
    private TextView resultCount;
    private TextView tabRecentText;
    private TextView tabLibraryText;
    private View tabRecentIndicator;
    private View tabLibraryIndicator;
    private View loadingView;
    private int currentTab = TAB_RECENT;
    private int currentFilter = MediaLibrary.FILTER_ALL;
    private int emptyActionMode = EMPTY_NONE;
    private int recentTotal = 0;
    private boolean libraryLoaded = false;
    private boolean refreshToast = false;
    private boolean spinnerPending = false;
    private int libraryGeneration = 0;
    private boolean firstResume = true;
    private int permissionAttempts = 0;
    private ExecutorService ioExecutor;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final Runnable showLoadingRunnable = new Runnable() {
        @Override
        public void run() {
            if (spinnerPending && currentTab == TAB_LIBRARY && !isFinishing() && !isDestroyed()) {
                listView.setVisibility(View.GONE);
                emptyState.setVisibility(View.GONE);
                loadingView.setVisibility(View.VISIBLE);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("qingbo_ui", MODE_PRIVATE);
        permissionAttempts = prefs.getInt("perm_attempts", 0);
        ioExecutor = Executors.newSingleThreadExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "qingbo-main-io");
                thread.setDaemon(true);
                return thread;
            }
        });
        bindViews();
        currentTab = prefs.getInt("tab", TAB_RECENT);
        if (currentTab != TAB_RECENT && currentTab != TAB_LIBRARY) {
            currentTab = TAB_RECENT;
        }
        updateTabs();
        updateFilters();
        loadData();
        firstResume = true;
    }

    private void bindViews() {
        listView = findViewById(R.id.media_list);
        emptyState = findViewById(R.id.empty_state);
        emptyIcon = findViewById(R.id.empty_icon);
        emptyTitle = findViewById(R.id.empty_title);
        emptySubtitle = findViewById(R.id.empty_subtitle);
        emptyAction = findViewById(R.id.empty_action);
        resultCount = findViewById(R.id.result_count);
        loadingView = findViewById(R.id.loading);
        tabRecentText = findViewById(R.id.tab_recent_text);
        tabLibraryText = findViewById(R.id.tab_library_text);
        tabRecentIndicator = findViewById(R.id.tab_recent_indicator);
        tabLibraryIndicator = findViewById(R.id.tab_library_indicator);

        thumbnails = new ThumbnailLoader(this);
        adapter = new MediaAdapter(this, items, MediaAdapter.MODE_RECENT, thumbnails);
        listView.setAdapter(adapter);

        findViewById(R.id.open_file_button).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openPicker();
            }
        });
        findViewById(R.id.refresh_button).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                refreshCurrent();
            }
        });
        findViewById(R.id.tab_recent).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                switchTab(TAB_RECENT);
            }
        });
        findViewById(R.id.tab_library).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                switchTab(TAB_LIBRARY);
            }
        });
        findViewById(R.id.filter_all).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setFilter(MediaLibrary.FILTER_ALL);
            }
        });
        findViewById(R.id.filter_video).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setFilter(MediaLibrary.FILTER_VIDEO);
            }
        });
        findViewById(R.id.filter_audio).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setFilter(MediaLibrary.FILTER_AUDIO);
            }
        });
        emptyAction.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (emptyActionMode == EMPTY_OPEN_FILE) {
                    openPicker();
                } else if (emptyActionMode == EMPTY_REQUEST_PERMISSION) {
                    requestMediaPermissions();
                } else if (emptyActionMode == EMPTY_VIEW_ALL) {
                    setFilter(MediaLibrary.FILTER_ALL);
                }
            }
        });
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= items.size()) {
                    return;
                }
                openPlayer(items.get(position));
            }
        });
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                if (currentTab != TAB_RECENT || position < 0 || position >= items.size()) {
                    return false;
                }
                final MediaItem item = items.get(position);
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.remove_history_title)
                        .setMessage(R.string.remove_history_message)
                        .setPositiveButton(R.string.remove, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                HistoryStore.remove(MainActivity.this, item.uri);
                                loadData();
                            }
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show();
                return true;
            }
        });
    }

    private void switchTab(int tab) {
        currentTab = tab;
        prefs.edit().putInt("tab", tab).apply();
        updateTabs();
        loadData();
    }

    private void setFilter(int filter) {
        if (currentFilter == filter) {
            return;
        }
        currentFilter = filter;
        updateFilters();
        if (currentTab == TAB_LIBRARY && libraryLoaded
                && MediaLibrary.hasMediaPermission(this)) {
            applyLibraryFilter();
        } else {
            loadData();
        }
    }

    private void refreshCurrent() {
        if (currentTab == TAB_RECENT) {
            loadData();
            showToast(getString(R.string.refresh_done));
        } else {
            refreshLibrary(items.isEmpty(), true);
        }
    }

    private void updateTabs() {
        boolean recent = currentTab == TAB_RECENT;
        tabRecentText.setSelected(recent);
        tabLibraryText.setSelected(!recent);
        tabRecentIndicator.setVisibility(recent ? View.VISIBLE : View.INVISIBLE);
        tabLibraryIndicator.setVisibility(recent ? View.INVISIBLE : View.VISIBLE);
    }

    private void updateFilters() {
        findViewById(R.id.filter_all).setSelected(currentFilter == MediaLibrary.FILTER_ALL);
        findViewById(R.id.filter_video).setSelected(currentFilter == MediaLibrary.FILTER_VIDEO);
        findViewById(R.id.filter_audio).setSelected(currentFilter == MediaLibrary.FILTER_AUDIO);
    }

    private void loadData() {
        if (currentTab == TAB_RECENT) {
            libraryGeneration++;
            spinnerPending = false;
            refreshToast = false;
            mainHandler.removeCallbacks(showLoadingRunnable);
            loadingView.setVisibility(View.GONE);
            List<MediaItem> history = HistoryStore.load(this);
            recentTotal = history.size();
            List<MediaItem> filtered = MediaLibrary.filter(history, currentFilter);
            items.clear();
            items.addAll(filtered);
            adapter.setMode(MediaAdapter.MODE_RECENT);
            adapter.notifyDataSetChanged();
            showListOrEmpty();
        } else {
            if (!MediaLibrary.hasMediaPermission(this)) {
                showPermissionEmpty();
                return;
            }
            if (libraryLoaded) {
                applyLibraryFilter();
                refreshLibrary(false, false);
            } else {
                refreshLibrary(true, false);
            }
        }
    }

    private void applyLibraryFilter() {
        items.clear();
        items.addAll(MediaLibrary.filter(libraryAll, currentFilter));
        adapter.setMode(MediaAdapter.MODE_LIBRARY);
        adapter.notifyDataSetChanged();
        showListOrEmpty();
    }

    private void refreshLibrary(boolean spinnerRequested, boolean manual) {
        if (!MediaLibrary.hasMediaPermission(this)) {
            showPermissionEmpty();
            return;
        }
        final int generation = ++libraryGeneration;
        spinnerPending = spinnerRequested || !libraryLoaded;
        refreshToast = manual;
        mainHandler.removeCallbacks(showLoadingRunnable);
        if (spinnerPending) {
            mainHandler.postDelayed(showLoadingRunnable, 120);
        }
        try {
            ioExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    List<MediaItem> result;
                    try {
                        result = MediaLibrary.query(MainActivity.this, MediaLibrary.FILTER_ALL);
                        MediaLibrary.mergeHistory(MainActivity.this, result);
                    } catch (Throwable ignored) {
                        result = new ArrayList<>();
                    }
                    final List<MediaItem> finalResult = result;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (generation != libraryGeneration || isFinishing() || isDestroyed()) {
                                return;
                            }
                            spinnerPending = false;
                            mainHandler.removeCallbacks(showLoadingRunnable);
                            loadingView.setVisibility(View.GONE);
                            libraryAll.clear();
                            libraryAll.addAll(finalResult);
                            libraryLoaded = true;
                            if (currentTab == TAB_LIBRARY) {
                                applyLibraryFilter();
                                if (refreshToast) {
                                    refreshToast = false;
                                    showToast(getString(R.string.refresh_done));
                                }
                            } else {
                                refreshToast = false;
                            }
                        }
                    });
                }
            });
        } catch (Exception ignored) {
            spinnerPending = false;
            if (manual) {
                refreshToast = false;
            }
        }
    }

    private void showListOrEmpty() {
        boolean hasItems = !items.isEmpty();
        loadingView.setVisibility(View.GONE);
        listView.setVisibility(hasItems ? View.VISIBLE : View.GONE);
        if (hasItems) {
            emptyState.setVisibility(View.GONE);
            resultCount.setText(getString(R.string.item_count, items.size()));
        } else {
            resultCount.setText(getString(R.string.item_count, 0));
            configureEmpty();
            emptyState.setVisibility(View.VISIBLE);
        }
    }

    private void configureEmpty() {
        if (currentTab == TAB_RECENT) {
            if (recentTotal == 0) {
                setEmpty(R.drawable.ic_history, R.string.empty_recent_title,
                        R.string.empty_recent_subtitle, R.string.empty_recent_action,
                        EMPTY_OPEN_FILE);
            } else {
                setEmpty(R.drawable.ic_folder, R.string.empty_filter_title,
                        R.string.empty_filter_subtitle, R.string.empty_filter_action,
                        EMPTY_VIEW_ALL);
            }
        } else {
            if (!MediaLibrary.hasMediaPermission(this)) {
                showPermissionEmpty();
                return;
            }
            if (libraryLoaded && !libraryAll.isEmpty()) {
                setEmpty(R.drawable.ic_folder, R.string.empty_filter_title,
                        R.string.empty_filter_subtitle, R.string.empty_filter_action,
                        EMPTY_VIEW_ALL);
            } else {
                setEmpty(R.drawable.ic_folder, R.string.empty_library_title,
                        R.string.empty_library_subtitle, R.string.empty_library_action,
                        EMPTY_OPEN_FILE);
            }
        }
    }

    private void showPermissionEmpty() {
        libraryGeneration++;
        spinnerPending = false;
        refreshToast = false;
        libraryLoaded = false;
        mainHandler.removeCallbacks(showLoadingRunnable);
        libraryAll.clear();
        items.clear();
        adapter.notifyDataSetChanged();
        loadingView.setVisibility(View.GONE);
        listView.setVisibility(View.GONE);
        resultCount.setText(getString(R.string.item_count, 0));
        setEmpty(R.drawable.ic_folder, R.string.empty_library_perm_title,
                R.string.empty_library_perm_subtitle, R.string.empty_library_perm_action,
                EMPTY_REQUEST_PERMISSION);
        emptyState.setVisibility(View.VISIBLE);
    }

    private void setEmpty(int icon, int title, int subtitle, int action, int mode) {
        emptyIcon.setImageResource(icon);
        emptyTitle.setText(title);
        emptySubtitle.setText(subtitle);
        emptyAction.setText(action);
        emptyActionMode = mode;
    }

    private void requestMediaPermissions() {
        if (permissionAttempts > 0 && !shouldShowPermissionRationale()) {
            openAppSettings();
            return;
        }
        String[] permissions;
        if (Build.VERSION.SDK_INT >= 34) {
            permissions = new String[]{
                    Manifest.permission.READ_MEDIA_VIDEO,
                    Manifest.permission.READ_MEDIA_AUDIO,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            };
        } else if (Build.VERSION.SDK_INT >= 33) {
            permissions = new String[]{
                    Manifest.permission.READ_MEDIA_VIDEO,
                    Manifest.permission.READ_MEDIA_AUDIO
            };
        } else {
            permissions = new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
        }
        permissionAttempts++;
        prefs.edit().putInt("perm_attempts", permissionAttempts).apply();
        requestPermissions(permissions, REQUEST_PERMISSION);
    }

    private boolean shouldShowPermissionRationale() {
        if (Build.VERSION.SDK_INT >= 34) {
            return shouldShowRequestPermissionRationale(Manifest.permission.READ_MEDIA_VIDEO)
                    || shouldShowRequestPermissionRationale(Manifest.permission.READ_MEDIA_AUDIO)
                    || shouldShowRequestPermissionRationale(
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            return shouldShowRequestPermissionRationale(Manifest.permission.READ_MEDIA_VIDEO)
                    || shouldShowRequestPermissionRationale(Manifest.permission.READ_MEDIA_AUDIO);
        }
        return shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE);
    }

    private void openAppSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null));
            startActivity(intent);
        } catch (Exception ignored) {
            showToast(getString(R.string.permission_settings_guide));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_PERMISSION) {
            return;
        }
        if (MediaLibrary.hasMediaPermission(this)) {
            if (currentTab == TAB_LIBRARY) {
                loadData();
            }
        } else {
            showToast(getString(R.string.permission_denied_toast));
            if (currentTab == TAB_LIBRARY) {
                showPermissionEmpty();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (firstResume) {
            firstResume = false;
            return;
        }
        if (currentTab == TAB_RECENT) {
            loadData();
        } else if (!MediaLibrary.hasMediaPermission(this)) {
            showPermissionEmpty();
        } else if (!libraryLoaded) {
            loadData();
        }
    }

    private void openPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"video/*", "audio/*"});
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.putExtra(Intent.EXTRA_TITLE, getString(R.string.chooser_pick));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQUEST_PICK);
        } catch (Exception ignored) {
            showToast(getString(R.string.empty_no_uri));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_PICK || resultCode != RESULT_OK || data == null) {
            return;
        }
        List<Uri> uris = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri uri = clip.getItemAt(i).getUri();
                if (uri != null && seen.add(uri.toString())) {
                    uris.add(uri);
                }
            }
        }
        if (data.getData() != null && seen.add(data.getData().toString())) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) {
            return;
        }
        int takeFlags = data.getFlags()
                & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        for (Uri uri : uris) {
            try {
                if ((takeFlags & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0) {
                    getContentResolver().takePersistableUriPermission(uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            } catch (Exception ignored) {
                // Some document providers do not support persistable grants.
            }
        }
        ArrayList<MediaItem> picked = new ArrayList<>();
        for (Uri uri : uris) {
            MediaItem item = MediaUtils.fromUri(this, uri, -1);
            if (item == null) {
                continue;
            }
            if (item.mime != null && !item.mime.startsWith("video/")
                    && !item.mime.startsWith("audio/")) {
                continue;
            }
            picked.add(item);
        }
        if (picked.isEmpty()) {
            showToast(getString(R.string.empty_no_uri));
            return;
        }
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putParcelableArrayListExtra(PlayerActivity.EXTRA_QUEUE, picked);
        intent.putExtra(PlayerActivity.EXTRA_QUEUE_INDEX, 0);
        intent.putExtra(PlayerActivity.EXTRA_SCOPE, PlayerActivity.SCOPE_SINGLE);
        startActivity(intent);
    }

    private void openPlayer(MediaItem item) {
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_ITEM, item);
        intent.putExtra(PlayerActivity.EXTRA_SCOPE,
                currentTab == TAB_RECENT ? PlayerActivity.SCOPE_RECENT
                        : PlayerActivity.SCOPE_LIBRARY);
        intent.putExtra(PlayerActivity.EXTRA_FILTER, currentFilter);
        startActivity(intent);
    }

    private void showToast(String text) {
        Toast.makeText(getApplicationContext(), text, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        if (ioExecutor != null) {
            ioExecutor.shutdownNow();
        }
        if (thumbnails != null) {
            thumbnails.shutdown();
        }
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
