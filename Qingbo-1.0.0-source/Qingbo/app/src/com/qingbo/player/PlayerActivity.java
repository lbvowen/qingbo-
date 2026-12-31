package com.qingbo.player;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import com.qingbo.player.widget.AspectRatioFrameLayout;
import com.qingbo.player.widget.SeekBarView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

public class PlayerActivity extends Activity {
    public static final String EXTRA_ITEM = "qingbo.item";
    public static final String EXTRA_QUEUE = "qingbo.queue";
    public static final String EXTRA_QUEUE_INDEX = "qingbo.queue_index";
    public static final String EXTRA_SCOPE = "qingbo.scope";
    public static final String EXTRA_FILTER = "qingbo.filter";
    public static final int SCOPE_SINGLE = 0;
    public static final int SCOPE_RECENT = 1;
    public static final int SCOPE_LIBRARY = 2;

    private static final int MODE_NONE = 0;
    private static final int MODE_SEEK = 1;
    private static final int MODE_BRIGHTNESS = 2;
    private static final int MODE_VOLUME = 3;
    private static final int PANEL_NONE = 0;
    private static final int PANEL_MORE = 1;
    private static final int PANEL_SPEED = 2;
    private static final int PANEL_TRACKS = 3;
    private static final int PANEL_PLAYLIST = 4;
    private static final long HIDE_CONTROLS_DELAY = 3500L;
    private static final long UPDATE_INTERVAL = 250L;
    private static final long LONG_PRESS_DELAY = 450L;
    private static final long DOUBLE_TAP_DELAY = 300L;
    private static final float MIN_BRIGHTNESS = 0.02f;
    private static final float[] SPEED_OPTIONS = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f};

    private FrameLayout playerRoot;
    private AspectRatioFrameLayout videoContainer;
    private VideoView videoView;
    private LinearLayout audioPanel;
    private View gestureLayer;
    private ImageButton centerPlay;
    private LinearLayout playerTopBar;
    private LinearLayout playerBottomBar;
    private View gestureHud;
    private ImageView hudIcon;
    private TextView hudText;
    private ProgressBar hudProgress;
    private View loadingView;
    private View errorView;
    private TextView playerTitle;
    private TextView playerSubtitle;
    private TextView positionText;
    private TextView durationText;
    private TextView btnSpeed;
    private SeekBarView seekBar;
    private ImageButton btnBack;
    private ImageButton btnShare;
    private ImageButton btnLock;
    private ImageButton btnMore;
    private ImageButton btnPlay;
    private ImageButton btnPrev;
    private ImageButton btnNext;
    private ImageButton btnPlaylist;
    private View btnRetry;
    private ImageButton btnLockExit;
    private FrameLayout panelHost;
    private View panelScrim;
    private FrameLayout panelContent;
    private View panelSheet;
    private TextView panelListTitle;
    private ListView panelListView;
    private PlaylistAdapter playlistAdapter;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ExecutorService backgroundExecutor;
    private final List<MediaItem> queue = new ArrayList<>();
    private int queueIndex = -1;
    private MediaItem current;
    private int currentScope = SCOPE_SINGLE;
    private int currentFilter = MediaLibrary.FILTER_ALL;
    private int queueGeneration = 0;
    private boolean queueLoadStarted = false;
    private MediaPlayer player;
    private long durationMs = 0L;
    private long resumeTargetMs = 0L;
    private long pendingInitialSeekMs = 0L;
    private boolean prepared = false;
    private boolean preparing = false;
    private boolean buffering = false;
    private boolean isPlaying = false;
    private boolean playbackStarted = false;
    private boolean hasError = false;
    private boolean currentRecorded = false;
    private boolean controlsVisible = true;
    private boolean locked = false;
    private boolean manualOrientation = false;
    private boolean aspectProbed = false;
    private boolean seekDragging = false;
    private long pendingSeekMs = 0L;
    private float currentSpeed = 1.0f;
    private boolean hasAudioFocus = false;
    private Object audioFocusRequestObject = null;
    private AudioManager audioManager;
    private boolean noisyReceiverRegistered = false;
    private final List<Integer> audioTrackIndices = new ArrayList<>();
    private final List<String> audioTrackLabels = new ArrayList<>();
    private int selectedAudioTrackIndex = -1;

    private int topPadLeft;
    private int topPadTop;
    private int topPadRight;
    private int topPadBottom;
    private int bottomPadLeft;
    private int bottomPadTop;
    private int bottomPadRight;
    private int bottomPadBottom;

    private int panelMode = PANEL_NONE;
    private boolean panelOpen = false;
    private int panelAnimGeneration = 0;

    private boolean gestureActive = false;
    private int gestureMode = MODE_NONE;
    private float downX;
    private float downY;
    private long downTime;
    private boolean doubleCandidate = false;
    private boolean holdSpeedActive = false;
    private boolean hasPendingSingleTap = false;
    private long lastTapUpTime = 0L;
    private float lastTapX;
    private float lastTapY;
    private long seekGestureBaseMs = 0L;
    private long seekGestureDuration = 0L;
    private float startBrightness = 0.5f;
    private float startVolume = 0.5f;
    private long lastLockHintTime = 0L;

    private final Runnable updateRunnable = new Runnable() {
        @Override
        public void run() {
            if (!controlsVisible) {
                return;
            }
            updateProgress();
            handler.postDelayed(this, UPDATE_INTERVAL);
        }
    };

    private final Runnable hideControlsRunnable = new Runnable() {
        @Override
        public void run() {
            if (isPlaying && controlsVisible && !locked && !panelOpen
                    && !seekDragging && !preparing && !buffering && !hasError
                    && !holdSpeedActive) {
                hideControlsNow();
            }
        }
    };

    private final Runnable hideHudRunnable = new Runnable() {
        @Override
        public void run() {
            hideHud();
        }
    };

    private final Runnable singleTapRunnable = new Runnable() {
        @Override
        public void run() {
            if (!hasPendingSingleTap) {
                return;
            }
            hasPendingSingleTap = false;
            if (!locked) {
                toggleControls();
            }
        }
    };

    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (!gestureActive || locked || doubleCandidate || gestureMode != MODE_NONE
                    || !isPlaying || !prepared || player == null) {
                return;
            }
            if (applySpeedDirect(3.0f)) {
                holdSpeedActive = true;
                showHud(R.drawable.ic_fast_forward, getString(R.string.hold_speed_hint),
                        false, 0, false);
                handler.removeCallbacks(hideControlsRunnable);
            }
        }
    };

    private final AudioManager.OnAudioFocusChangeListener audioFocusListener =
            new AudioManager.OnAudioFocusChangeListener() {
                @Override
                public void onAudioFocusChange(final int focusChange) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            handleAudioFocusChange(focusChange);
                        }
                    });
                }
            };

    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())
                    && isPlaying) {
                pausePlayback(false);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
        }
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams params = window.getAttributes();
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(params);
        }
        setContentView(R.layout.activity_player);
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        backgroundExecutor = Executors.newSingleThreadExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "qingbo-player-io");
                thread.setDaemon(true);
                return thread;
            }
        });
        bindViews();
        setupInsets();
        setupPlayer();
        setupControls();
        setupGestures();
        applyImmersiveMode();
        handleIncomingIntent(getIntent());
    }

    private void bindViews() {
        playerRoot = findViewById(R.id.player_root);
        videoContainer = findViewById(R.id.video_container);
        videoView = findViewById(R.id.video_view);
        audioPanel = findViewById(R.id.audio_panel);
        gestureLayer = findViewById(R.id.gesture_layer);
        centerPlay = findViewById(R.id.center_play);
        playerTopBar = findViewById(R.id.player_top_bar);
        playerBottomBar = findViewById(R.id.player_bottom_bar);
        gestureHud = findViewById(R.id.gesture_hud);
        hudIcon = findViewById(R.id.hud_icon);
        hudText = findViewById(R.id.hud_text);
        hudProgress = findViewById(R.id.hud_progress);
        loadingView = findViewById(R.id.loading_view);
        errorView = findViewById(R.id.error_view);
        playerTitle = findViewById(R.id.player_title);
        playerSubtitle = findViewById(R.id.player_subtitle);
        positionText = findViewById(R.id.position_text);
        durationText = findViewById(R.id.duration_text);
        btnSpeed = findViewById(R.id.btn_speed);
        seekBar = findViewById(R.id.seek_bar);
        btnBack = findViewById(R.id.btn_back);
        btnShare = findViewById(R.id.btn_share);
        btnLock = findViewById(R.id.btn_lock);
        btnMore = findViewById(R.id.btn_more);
        btnPlay = findViewById(R.id.btn_play);
        btnPrev = findViewById(R.id.btn_prev);
        btnNext = findViewById(R.id.btn_next);
        btnPlaylist = findViewById(R.id.btn_playlist);
        btnRetry = findViewById(R.id.btn_retry);
        btnLockExit = findViewById(R.id.btn_lock_exit);
        panelHost = findViewById(R.id.panel_host);
        panelScrim = findViewById(R.id.panel_scrim);
        panelContent = findViewById(R.id.panel_content);
    }

    private void setupInsets() {
        topPadLeft = playerTopBar.getPaddingLeft();
        topPadTop = playerTopBar.getPaddingTop();
        topPadRight = playerTopBar.getPaddingRight();
        topPadBottom = playerTopBar.getPaddingBottom();
        bottomPadLeft = playerBottomBar.getPaddingLeft();
        bottomPadTop = playerBottomBar.getPaddingTop();
        bottomPadRight = playerBottomBar.getPaddingRight();
        bottomPadBottom = playerBottomBar.getPaddingBottom();
        playerRoot.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                int left = 0;
                int top = 0;
                int right = 0;
                int bottom = 0;
                if (Build.VERSION.SDK_INT >= 30) {
                    Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                    left = bars.left;
                    top = bars.top;
                    right = bars.right;
                    bottom = bars.bottom;
                } else {
                    left = insets.getSystemWindowInsetLeft();
                    top = insets.getSystemWindowInsetTop();
                    right = insets.getSystemWindowInsetRight();
                    bottom = insets.getSystemWindowInsetBottom();
                }
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        left = Math.max(left, cutout.getSafeInsetLeft());
                        top = Math.max(top, cutout.getSafeInsetTop());
                        right = Math.max(right, cutout.getSafeInsetRight());
                        bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                    }
                }
                playerTopBar.setPadding(topPadLeft + left, topPadTop + top,
                        topPadRight + right, topPadBottom);
                playerBottomBar.setPadding(bottomPadLeft + left, bottomPadTop,
                        bottomPadRight + right, bottomPadBottom + bottom);
                return insets;
            }
        });
        playerRoot.requestApplyInsets();
    }

    private void applyImmersiveMode() {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else {
            View decor = window.getDecorView();
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void setupPlayer() {
        videoView.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mp) {
                onPlayerPrepared(mp);
            }
        });
        videoView.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                onPlayerCompleted();
            }
        });
        videoView.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                onPlayerError();
                return true;
            }
        });
        videoView.setOnInfoListener(new MediaPlayer.OnInfoListener() {
            @Override
            public boolean onInfo(MediaPlayer mp, int what, int extra) {
                if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) {
                    buffering = true;
                    updateLoadingUi();
                } else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END) {
                    buffering = false;
                    updateLoadingUi();
                    scheduleHideControls();
                }
                return false;
            }
        });
    }

    private void setupControls() {
        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                finish();
            }
        });
        btnShare.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                shareCurrent();
            }
        });
        btnLock.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setLocked(true);
            }
        });
        btnMore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showPanel(PANEL_MORE);
            }
        });
        btnLockExit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setLocked(false);
            }
        });
        btnRetry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                retryPlayback();
            }
        });
        btnPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                togglePlay();
            }
        });
        centerPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                togglePlay();
            }
        });
        btnPrev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                playPrevious();
            }
        });
        btnNext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                playNext();
            }
        });
        btnSpeed.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showPanel(PANEL_SPEED);
            }
        });
        btnPlaylist.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showPanel(PANEL_PLAYLIST);
            }
        });
        panelScrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                hidePanel(true);
            }
        });
        seekBar.setOnSeekListener(new SeekBarView.OnSeekListener() {
            @Override
            public void onSeekStart() {
                seekDragging = true;
                handler.removeCallbacks(hideControlsRunnable);
            }

            @Override
            public void onSeekChanged(float progress) {
                if (durationMs > 0) {
                    pendingSeekMs = (long) (durationMs * progress);
                    positionText.setText(FormatUtils.formatTime(pendingSeekMs));
                }
            }

            @Override
            public void onSeekFinished(float progress) {
                seekDragging = false;
                if (durationMs <= 0) {
                    return;
                }
                long target = (long) (durationMs * progress);
                if (target < 0) {
                    target = 0;
                }
                if (target > durationMs) {
                    target = durationMs;
                }
                pendingSeekMs = target;
                if (prepared && player != null) {
                    try {
                        videoView.seekTo((int) target);
                    } catch (Throwable ignored) {
                    }
                }
                updateProgress();
                scheduleHideControls();
            }
        });
    }

    private void setupGestures() {
        gestureLayer.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                return handleGesture(event);
            }
        });
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null) {
            finish();
            return;
        }
        List<MediaItem> newQueue = new ArrayList<>();
        int index = 0;
        int scope = SCOPE_SINGLE;
        int filter = MediaLibrary.FILTER_ALL;
        MediaItem item = null;

        if (intent.hasExtra(EXTRA_QUEUE)) {
            ArrayList<MediaItem> provided = intent.getParcelableArrayListExtra(EXTRA_QUEUE);
            if (provided != null) {
                for (MediaItem media : provided) {
                    if (media != null && media.uri != null && !media.uri.isEmpty()) {
                        newQueue.add(media);
                    }
                }
            }
            if (!newQueue.isEmpty()) {
                index = intent.getIntExtra(EXTRA_QUEUE_INDEX, 0);
                if (index < 0 || index >= newQueue.size()) {
                    index = 0;
                }
                item = newQueue.get(index);
                scope = SCOPE_SINGLE;
            }
        } else if (intent.hasExtra(EXTRA_ITEM)) {
            MediaItem provided = intent.getParcelableExtra(EXTRA_ITEM);
            if (provided != null && provided.uri != null && !provided.uri.isEmpty()) {
                newQueue.add(provided);
                item = provided;
                index = 0;
                scope = intent.getIntExtra(EXTRA_SCOPE, SCOPE_SINGLE);
                filter = intent.getIntExtra(EXTRA_FILTER, MediaLibrary.FILTER_ALL);
            }
        } else {
            List<Uri> uris = extractIntentUris(intent);
            int hint = MediaUtils.typeFromMime(intent.getType());
            for (Uri uri : uris) {
                MediaItem media = MediaUtils.fromUri(PlayerActivity.this, uri, hint);
                if (media != null) {
                    newQueue.add(media);
                }
            }
            if (!newQueue.isEmpty()) {
                index = 0;
                item = newQueue.get(0);
                scope = SCOPE_SINGLE;
            }
        }

        if (newQueue.isEmpty() || item == null) {
            Toast.makeText(this, getString(R.string.empty_no_uri), Toast.LENGTH_SHORT).show();
            if (current == null) {
                finish();
            }
            return;
        }
        if (scope != SCOPE_RECENT && scope != SCOPE_LIBRARY) {
            scope = SCOPE_SINGLE;
        }
        if (filter != MediaLibrary.FILTER_VIDEO && filter != MediaLibrary.FILTER_AUDIO) {
            filter = MediaLibrary.FILTER_ALL;
        }

        if (current != null) {
            saveCurrentProgress(false);
        }
        if (locked) {
            setLocked(false);
        }
        endHoldSpeed();
        hideHud();
        resetGestureState();
        hidePanel(false);

        queue.clear();
        queue.addAll(newQueue);
        queueIndex = index;
        current = item;
        currentScope = scope;
        currentFilter = filter;
        queueLoadStarted = false;
        queueGeneration++;
        prepareCurrent();
        if (currentScope != SCOPE_SINGLE) {
            queueLoadStarted = true;
            rebuildQueueAsync();
        }
    }

    private List<Uri> extractIntentUris(Intent intent) {
        List<Uri> uris = new ArrayList<>();
        String action = intent.getAction();
        if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> streams = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (streams != null) {
                for (Uri uri : streams) {
                    if (uri != null) {
                        uris.add(uri);
                    }
                }
            } else {
                addClipUris(intent, uris);
            }
        } else if (Intent.ACTION_SEND.equals(action)) {
            Uri stream = (Uri) intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (stream != null) {
                uris.add(stream);
            } else {
                addClipUris(intent, uris);
            }
        } else if (Intent.ACTION_VIEW.equals(action) || intent.getData() != null) {
            if (intent.getData() != null) {
                uris.add(intent.getData());
            } else {
                addClipUris(intent, uris);
            }
        }
        return uris;
    }

    private void addClipUris(Intent intent, List<Uri> uris) {
        ClipData clip = intent.getClipData();
        if (clip == null) {
            return;
        }
        for (int i = 0; i < clip.getItemCount(); i++) {
            Uri uri = clip.getItemAt(i).getUri();
            if (uri != null) {
                uris.add(uri);
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void prepareCurrent() {
        if (current == null) {
            return;
        }
        releasePlayback();
        hideHud();
        resetGestureState();
        hidePanel(false);
        if (!controlsVisible) {
            controlsVisible = true;
        }
        preparing = true;
        prepared = false;
        buffering = false;
        isPlaying = false;
        playbackStarted = false;
        hasError = false;
        currentRecorded = false;
        durationMs = 0L;
        resumeTargetMs = 0L;
        pendingInitialSeekMs = 0L;
        pendingSeekMs = 0L;
        seekDragging = false;
        aspectProbed = false;
        player = null;
        audioTrackIndices.clear();
        audioTrackLabels.clear();
        selectedAudioTrackIndex = -1;

        MediaItem history = HistoryStore.find(this, current.uri);
        if (history != null) {
            current.lastPos = history.lastPos;
            if (current.duration <= 0) {
                current.duration = history.duration;
            }
        }
        resumeTargetMs = Math.max(0L, current.lastPos);

        errorView.setVisibility(View.GONE);
        updateHeader();
        updateSpeedLabel();
        updatePlaybackIcons();
        updateLoadingUi();
        updateProgress();
        seekBar.setSeekProgress(0f);

        boolean audio = current.type == MediaItem.TYPE_AUDIO;
        audioPanel.setVisibility(audio ? View.VISIBLE : View.GONE);
        videoContainer.setVisibility(audio ? View.GONE : View.VISIBLE);
        videoContainer.setAspectRatio(0f);
        if (!audio && current.width > 0 && current.height > 0) {
            videoContainer.setAspectRatio((float) current.width / (float) current.height);
        }
        applyOrientationPolicy();
        showControls();

        try {
            videoView.setVideoURI(Uri.parse(current.uri));
        } catch (Throwable throwable) {
            onPlayerError();
            return;
        }
        if (!audio) {
            probeVideoAspectAsync(current);
        }
    }

    private void onPlayerPrepared(MediaPlayer mp) {
        if (current == null) {
            return;
        }
        player = mp;
        prepared = true;
        preparing = false;
        buffering = false;
        hasError = false;
        durationMs = mp.getDuration();
        if (durationMs < 0) {
            durationMs = 0L;
        }
        if (durationMs > 0) {
            current.duration = durationMs;
        }
        if (current.type == MediaItem.TYPE_VIDEO && mp.getVideoWidth() > 0
                && mp.getVideoHeight() > 0) {
            current.width = mp.getVideoWidth();
            current.height = mp.getVideoHeight();
            if (!aspectProbed) {
                videoContainer.setAspectRatio((float) current.width / (float) current.height);
            }
        }
        refreshTracks();
        if (Math.abs(currentSpeed - 1.0f) > 0.001f) {
            applySpeedDirect(currentSpeed);
        }
        long target = resumeTargetMs;
        if (target > 0) {
            if (durationMs > 0) {
                target = Math.min(target, Math.max(0L, durationMs - 500L));
            }
            resumeTargetMs = target;
            pendingInitialSeekMs = target;
            Toast.makeText(this, getString(R.string.resume_hint, FormatUtils.formatTime(target)),
                    Toast.LENGTH_SHORT).show();
        } else {
            resumeTargetMs = 0L;
            pendingInitialSeekMs = 0L;
        }
        current.lastPos = resumeTargetMs;
        currentRecorded = true;
        HistoryStore.record(this, current);
        updateHeader();
        updateLoadingUi();
        startPlayback();
    }

    private void startPlayback() {
        if (current == null || !prepared || player == null || hasError) {
            return;
        }
        requestAudioFocus();
        try {
            if (durationMs > 0) {
                long position = videoView.getCurrentPosition();
                if (position >= durationMs - 300L) {
                    videoView.seekTo(0);
                    resumeTargetMs = 0L;
                }
            }
            videoView.start();
            isPlaying = true;
            playbackStarted = true;
            final long initialSeekMs = pendingInitialSeekMs;
            pendingInitialSeekMs = 0L;
            if (initialSeekMs > 0L && current != null) {
                final String initialSeekUri = current.uri;
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (prepared && player != null && current != null
                                && initialSeekUri.equals(current.uri)) {
                            try {
                                videoView.seekTo((int) initialSeekMs);
                                updateProgress();
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }, 120L);
            }
        } catch (Throwable throwable) {
            onPlayerError();
            return;
        }
        playerRoot.setKeepScreenOn(true);
        updatePlaybackIcons();
        updateLoadingUi();
        showControls();
        scheduleHideControls();
    }

    private void pausePlayback(boolean byUser) {
        if (current != null && currentRecorded && prepared) {
            saveCurrentProgress(false);
        }
        if (!isPlaying) {
            updatePlaybackIcons();
            if (byUser && !locked) {
                showControls();
            }
            return;
        }
        try {
            videoView.pause();
        } catch (Throwable ignored) {
        }
        isPlaying = false;
        if (current != null && currentRecorded) {
            saveCurrentProgress(false);
        }
        playerRoot.setKeepScreenOn(false);
        abandonAudioFocus();
        updatePlaybackIcons();
        if (!locked) {
            showControls();
        }
    }

    private void togglePlay() {
        if (current == null) {
            return;
        }
        if (hasError) {
            retryPlayback();
            return;
        }
        if (!prepared) {
            return;
        }
        if (isPlaying) {
            pausePlayback(true);
        } else {
            if (durationMs > 0) {
                try {
                    if (videoView.getCurrentPosition() >= durationMs - 300L) {
                        videoView.seekTo(0);
                    }
                } catch (Throwable ignored) {
                }
            }
            startPlayback();
        }
    }

    private void retryPlayback() {
        if (current == null) {
            return;
        }
        errorView.setVisibility(View.GONE);
        hasError = false;
        prepareCurrent();
    }

    private void playIndex(int index) {
        if (index < 0 || index >= queue.size()) {
            return;
        }
        if (index == queueIndex) {
            hidePanel(false);
            return;
        }
        saveCurrentProgress(false);
        endHoldSpeed();
        hideHud();
        resetGestureState();
        queueIndex = index;
        current = queue.get(index);
        prepareCurrent();
    }

    private void playNext() {
        if (queueIndex + 1 >= queue.size()) {
            Toast.makeText(this, getString(R.string.at_end), Toast.LENGTH_SHORT).show();
            return;
        }
        playIndex(queueIndex + 1);
    }

    private void playPrevious() {
        if (current == null) {
            return;
        }
        long position = 0L;
        if (prepared && player != null) {
            try {
                position = videoView.getCurrentPosition();
            } catch (Throwable ignored) {
            }
        }
        if (position > 3000L || queueIndex <= 0) {
            if (prepared && player != null) {
                try {
                    videoView.seekTo(0);
                } catch (Throwable ignored) {
                }
                updateProgress();
            }
            return;
        }
        saveCurrentProgress(false);
        endHoldSpeed();
        hideHud();
        resetGestureState();
        queueIndex--;
        current = queue.get(queueIndex);
        prepareCurrent();
    }

    private void onPlayerCompleted() {
        if (current == null) {
            return;
        }
        saveCurrentProgress(true);
        isPlaying = false;
        playerRoot.setKeepScreenOn(false);
        abandonAudioFocus();
        updatePlaybackIcons();
        if (queueIndex + 1 < queue.size()) {
            playIndex(queueIndex + 1);
        } else {
            showControls();
            updateProgress();
        }
    }

    private void onPlayerError() {
        preparing = false;
        prepared = false;
        buffering = false;
        isPlaying = false;
        hasError = true;
        player = null;
        try {
            videoView.stopPlayback();
        } catch (Throwable ignored) {
        }
        updateLoadingUi();
        updatePlaybackIcons();
        errorView.setVisibility(View.VISIBLE);
        if (!locked) {
            showControls();
        }
    }

    private void updateLoadingUi() {
        boolean loading = preparing || buffering;
        loadingView.setVisibility(loading ? View.VISIBLE : View.GONE);
        updateCenterPlay();
    }

    private void updateCenterPlay() {
        boolean show = controlsVisible && !locked && prepared && !isPlaying
                && !preparing && !buffering && !hasError;
        centerPlay.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void updatePlaybackIcons() {
        int icon = isPlaying ? R.drawable.ic_pause : R.drawable.ic_play;
        int description = isPlaying ? R.string.player_pause : R.string.player_play;
        btnPlay.setImageResource(icon);
        btnPlay.setContentDescription(getString(description));
        centerPlay.setImageResource(icon);
        centerPlay.setContentDescription(getString(description));
        updateCenterPlay();
    }

    private void updateSpeedLabel() {
        if (Math.abs(currentSpeed - 1.0f) < 0.001f) {
            btnSpeed.setText(R.string.player_speed);
        } else {
            btnSpeed.setText(FormatUtils.formatSpeed(currentSpeed));
        }
    }

    private void updateHeader() {
        if (current == null) {
            playerTitle.setText(R.string.app_name);
            playerSubtitle.setText("");
            return;
        }
        playerTitle.setText(current.displayTitle());
        StringBuilder builder = new StringBuilder(current.type == MediaItem.TYPE_VIDEO
                ? getString(R.string.label_video) : getString(R.string.label_audio));
        if (queue.size() > 1 && queueIndex >= 0) {
            builder.append(" · ").append(queueIndex + 1).append("/").append(queue.size());
        }
        if (Math.abs(currentSpeed - 1.0f) > 0.001f) {
            builder.append(" · ").append(FormatUtils.formatSpeed(currentSpeed));
        }
        playerSubtitle.setText(builder.toString());
    }

    private void updateProgress() {
        long position = 0L;
        if (prepared && player != null) {
            try {
                position = videoView.getCurrentPosition();
            } catch (Throwable ignored) {
            }
        }
        if (seekDragging) {
            position = pendingSeekMs;
        }
        if (position < 0) {
            position = 0L;
        }
        long duration = durationMs;
        if (duration < 0) {
            duration = 0L;
        }
        if (duration > 0 && position > duration) {
            position = duration;
        }
        positionText.setText(FormatUtils.formatTime(position));
        durationText.setText(FormatUtils.formatTime(duration));
        if (!seekBar.isDragging()) {
            seekBar.setSeekProgress(duration > 0 ? (float) position / (float) duration : 0f);
        }
    }

    private void showControls() {
        if (locked) {
            return;
        }
        controlsVisible = true;
        playerTopBar.setVisibility(View.VISIBLE);
        playerBottomBar.setVisibility(View.VISIBLE);
        updatePlaybackIcons();
        updateLoadingUi();
        updateProgress();
        handler.removeCallbacks(updateRunnable);
        handler.post(updateRunnable);
        scheduleHideControls();
    }

    private void hideControlsNow() {
        controlsVisible = false;
        playerTopBar.setVisibility(View.GONE);
        playerBottomBar.setVisibility(View.GONE);
        centerPlay.setVisibility(View.GONE);
        handler.removeCallbacks(updateRunnable);
        handler.removeCallbacks(hideControlsRunnable);
    }

    private void scheduleHideControls() {
        handler.removeCallbacks(hideControlsRunnable);
        if (isPlaying && controlsVisible && !locked && !panelOpen && !seekDragging
                && !preparing && !buffering && !hasError && !holdSpeedActive) {
            handler.postDelayed(hideControlsRunnable, HIDE_CONTROLS_DELAY);
        }
    }

    private void toggleControls() {
        if (locked) {
            return;
        }
        if (controlsVisible) {
            hideControlsNow();
        } else {
            showControls();
        }
    }

    private void saveCurrentProgress(boolean completed) {
        if (current == null || !currentRecorded) {
            return;
        }
        long position = 0L;
        if (!completed && prepared && player != null) {
            try {
                position = videoView.getCurrentPosition();
            } catch (Throwable ignored) {
            }
        }
        long duration = durationMs > 0 ? durationMs : current.duration;
        if (!completed && duration > 0 && position >= duration - 1000L) {
            position = 0L;
        }
        if (position < 0) {
            position = 0L;
        }
        current.lastPos = position;
        if (duration > 0) {
            current.duration = duration;
        }
        HistoryStore.updateProgress(this, current);
    }

    private void requestAudioFocus() {
        if (audioManager == null || hasAudioFocus) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                AudioAttributes attributes = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(current != null && current.type == MediaItem.TYPE_AUDIO
                                ? AudioAttributes.CONTENT_TYPE_MUSIC
                                : AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build();
                AudioFocusRequest request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(attributes)
                        .setOnAudioFocusChangeListener(audioFocusListener)
                        .build();
                audioFocusRequestObject = request;
                int result = audioManager.requestAudioFocus(request);
                hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            } else {
                int result = audioManager.requestAudioFocus(audioFocusListener,
                        AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
                hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            }
        } catch (Throwable ignored) {
            hasAudioFocus = false;
        }
    }

    private void abandonAudioFocus() {
        if (audioManager != null) {
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    if (audioFocusRequestObject instanceof AudioFocusRequest) {
                        audioManager.abandonAudioFocusRequest(
                                (AudioFocusRequest) audioFocusRequestObject);
                    }
                } else {
                    audioManager.abandonAudioFocus(audioFocusListener);
                }
            } catch (Throwable ignored) {
            }
        }
        hasAudioFocus = false;
        audioFocusRequestObject = null;
    }

    private void handleAudioFocusChange(int focusChange) {
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS
                || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            hasAudioFocus = false;
            if (isPlaying) {
                pausePlayback(false);
            }
        } else if (focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
            if (player != null) {
                try {
                    player.setVolume(0.25f, 0.25f);
                } catch (Throwable ignored) {
                }
            }
        } else if (focusChange == AudioManager.AUDIOFOCUS_GAIN) {
            if (player != null) {
                try {
                    player.setVolume(1.0f, 1.0f);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private boolean applySpeedDirect(float speed) {
        if (player == null) {
            return false;
        }
        try {
            PlaybackParams params = new PlaybackParams();
            params.setSpeed(speed);
            params.setPitch(1.0f);
            player.setPlaybackParams(params);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void setSpeed(float speed) {
        float old = currentSpeed;
        currentSpeed = speed;
        if (player != null) {
            if (!applySpeedDirect(speed)) {
                currentSpeed = old;
                Toast.makeText(this, getString(R.string.speed_unsupported), Toast.LENGTH_SHORT).show();
                return;
            }
            if (!isPlaying && playbackStarted) {
                try {
                    videoView.pause();
                } catch (Throwable ignored) {
                }
            }
        }
        updateSpeedLabel();
        updateHeader();
        Toast.makeText(this, getString(R.string.speed_selected, FormatUtils.formatSpeed(speed)),
                Toast.LENGTH_SHORT).show();
    }

    private void refreshTracks() {
        audioTrackIndices.clear();
        audioTrackLabels.clear();
        selectedAudioTrackIndex = -1;
        if (player == null) {
            return;
        }
        try {
            selectedAudioTrackIndex = player.getSelectedTrack(
                    MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO);
            MediaPlayer.TrackInfo[] infos = player.getTrackInfo();
            if (infos == null) {
                return;
            }
            for (int i = 0; i < infos.length; i++) {
                if (infos[i] != null && infos[i].getTrackType()
                        == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) {
                    audioTrackIndices.add(i);
                    String language = prettyLanguage(infos[i].getLanguage());
                    if (language == null) {
                        audioTrackLabels.add(getString(R.string.track_no_lang,
                                audioTrackIndices.size()));
                    } else {
                        audioTrackLabels.add(getString(R.string.track_with_lang,
                                audioTrackIndices.size(), language));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private String prettyLanguage(String language) {
        if (language == null || language.trim().isEmpty()
                || "und".equalsIgnoreCase(language)) {
            return null;
        }
        String lower = language.toLowerCase(Locale.US);
        if (lower.startsWith("zh") || lower.equals("chi") || lower.equals("zho")
                || lower.equals("cmn")) {
            return "中文";
        }
        if (lower.startsWith("en") || lower.equals("eng")) {
            return "英语";
        }
        if (lower.startsWith("ja") || lower.equals("jpn")) {
            return "日语";
        }
        if (lower.startsWith("ko") || lower.equals("kor")) {
            return "韩语";
        }
        if (lower.equals("yue")) {
            return "粤语";
        }
        if (lower.startsWith("fr") || lower.equals("fra") || lower.equals("fre")) {
            return "法语";
        }
        if (lower.startsWith("de") || lower.equals("deu") || lower.equals("ger")) {
            return "德语";
        }
        if (lower.startsWith("es") || lower.equals("spa")) {
            return "西班牙语";
        }
        if (lower.startsWith("ru") || lower.equals("rus")) {
            return "俄语";
        }
        if (lower.startsWith("pt") || lower.equals("por")) {
            return "葡萄牙语";
        }
        if (lower.startsWith("it") || lower.equals("ita")) {
            return "意大利语";
        }
        return uppercase(language);
    }

    private String uppercase(String value) {
        return value == null ? "" : value.toUpperCase(Locale.US);
    }

    private boolean hasMultipleAudioTracks() {
        return audioTrackIndices.size() > 1;
    }

    private void selectAudioTrack(final int trackIndex, final int ordinal) {
        if (player == null) {
            return;
        }
        try {
            player.selectTrack(trackIndex);
            selectedAudioTrackIndex = trackIndex;
            Toast.makeText(this, getString(R.string.track_selected, ordinal + 1),
                    Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
            Toast.makeText(this, getString(R.string.no_audio_tracks), Toast.LENGTH_SHORT).show();
        }
    }

    private void shareCurrent() {
        if (current == null) {
            return;
        }
        Uri uri = Uri.parse(current.uri);
        if ("file".equals(uri.getScheme())) {
            Toast.makeText(this, getString(R.string.share_unavailable), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(current.type == MediaItem.TYPE_VIDEO ? "video/*" : "audio/*");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.setClipData(ClipData.newRawUri("", uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, getString(R.string.share_title)));
        } catch (Throwable ignored) {
            Toast.makeText(this, getString(R.string.share_unavailable), Toast.LENGTH_SHORT).show();
        }
    }

    private void setLocked(boolean value) {
        if (locked == value) {
            return;
        }
        locked = value;
        if (locked) {
            lockToCurrentOrientation();
            hidePanel(false);
            hideHud();
            controlsVisible = false;
            playerTopBar.setVisibility(View.GONE);
            playerBottomBar.setVisibility(View.GONE);
            centerPlay.setVisibility(View.GONE);
            btnLockExit.setVisibility(View.VISIBLE);
            handler.removeCallbacks(updateRunnable);
            handler.removeCallbacks(hideControlsRunnable);
        } else {
            btnLockExit.setVisibility(View.GONE);
            controlsVisible = false;
            applyOrientationPolicy();
            showControls();
        }
    }

    private void lockToCurrentOrientation() {
        int orientation = getResources().getConfiguration().orientation;
        setRequestedOrientation(orientation == Configuration.ORIENTATION_LANDSCAPE
                ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    private void applyOrientationPolicy() {
        if (current == null) {
            return;
        }
        if (locked) {
            lockToCurrentOrientation();
            return;
        }
        if (manualOrientation) {
            return;
        }
        if (current.type == MediaItem.TYPE_VIDEO) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
    }

    private void toggleOrientation() {
        manualOrientation = true;
        int orientation = getResources().getConfiguration().orientation;
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
    }

    private void probeVideoAspectAsync(final MediaItem item) {
        if (item == null || item.type != MediaItem.TYPE_VIDEO) {
            return;
        }
        final String uriString = item.uri;
        try {
            backgroundExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    int width = 0;
                    int height = 0;
                    int rotation = 0;
                    MediaMetadataRetriever retriever = new MediaMetadataRetriever();
                    try {
                        Uri uri = Uri.parse(uriString);
                        if ("content".equals(uri.getScheme())) {
                            retriever.setDataSource(PlayerActivity.this, uri);
                        } else if (uri.getPath() != null) {
                            retriever.setDataSource(uri.getPath());
                        }
                        width = parseInt(retriever.extractMetadata(
                                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                        height = parseInt(retriever.extractMetadata(
                                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                        rotation = parseInt(retriever.extractMetadata(
                                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
                    } catch (Throwable ignored) {
                    } finally {
                        try {
                            retriever.release();
                        } catch (Throwable ignored) {
                        }
                    }
                    final int rawWidth = width;
                    final int rawHeight = height;
                    final int rawRotation = rotation;
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (current == null || !uriString.equals(current.uri)) {
                                return;
                            }
                            if (rawWidth <= 0 || rawHeight <= 0) {
                                return;
                            }
                            int displayWidth = rawWidth;
                            int displayHeight = rawHeight;
                            if (rawRotation == 90 || rawRotation == 270) {
                                int temp = displayWidth;
                                displayWidth = displayHeight;
                                displayHeight = temp;
                            }
                            aspectProbed = true;
                            videoContainer.setAspectRatio(
                                    (float) displayWidth / (float) displayHeight);
                            if (current.type == MediaItem.TYPE_VIDEO) {
                                current.width = displayWidth;
                                current.height = displayHeight;
                            }
                        }
                    });
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private int parseInt(String value) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private void rebuildQueueAsync() {
        if (current == null) {
            return;
        }
        final int scope = currentScope;
        final int filter = currentFilter;
        final String currentUri = current.uri;
        final int generation = ++queueGeneration;
        try {
            backgroundExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    List<MediaItem> result;
                    try {
                        if (scope == SCOPE_RECENT) {
                            List<MediaItem> history = HistoryStore.load(PlayerActivity.this);
                            result = MediaLibrary.filter(history, filter);
                        } else {
                            List<MediaItem> all = MediaLibrary.query(PlayerActivity.this,
                                    MediaLibrary.FILTER_ALL);
                            result = MediaLibrary.filter(all, filter);
                        }
                    } catch (Throwable ignored) {
                        result = new ArrayList<>();
                    }
                    final List<MediaItem> finalResult = result;
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (generation != queueGeneration || isFinishing()
                                    || current == null || !currentUri.equals(current.uri)) {
                                return;
                            }
                            int index = -1;
                            for (int i = 0; i < finalResult.size(); i++) {
                                if (currentUri.equals(finalResult.get(i).uri)) {
                                    index = i;
                                    break;
                                }
                            }
                            if (index < 0) {
                                return;
                            }
                            queue.clear();
                            queue.addAll(finalResult);
                            queue.set(index, current);
                            queueIndex = index;
                            updateHeader();
                            updatePlaylistPanelIfOpen();
                        }
                    });
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private void applySpeedForTemporaryHold() {
        applySpeedDirect(3.0f);
    }

    private void endHoldSpeed() {
        if (!holdSpeedActive) {
            return;
        }
        holdSpeedActive = false;
        if (player != null) {
            applySpeedDirect(currentSpeed);
        }
        scheduleHideHud(600L);
    }

    private boolean handleGesture(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (locked) {
                    showLockHint();
                    return true;
                }
                if (controlsVisible) {
                    handler.removeCallbacks(hideControlsRunnable);
                }
                gestureActive = true;
                gestureMode = MODE_NONE;
                downX = event.getX();
                downY = event.getY();
                downTime = System.currentTimeMillis();
                holdSpeedActive = false;
                doubleCandidate = hasPendingSingleTap
                        && (downTime - lastTapUpTime) < DOUBLE_TAP_DELAY
                        && Math.hypot(downX - lastTapX, downY - lastTapY) < dp(90);
                if (doubleCandidate) {
                    hasPendingSingleTap = false;
                    handler.removeCallbacks(singleTapRunnable);
                } else if (isPlaying && prepared && player != null) {
                    handler.removeCallbacks(longPressRunnable);
                    handler.postDelayed(longPressRunnable, LONG_PRESS_DELAY);
                }
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                cancelGesture();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!gestureActive) {
                    return true;
                }
                if (locked) {
                    return true;
                }
                if (!holdSpeedActive) {
                    if (gestureMode == MODE_NONE) {
                        float dx = event.getX() - downX;
                        float dy = event.getY() - downY;
                        if (Math.hypot(dx, dy) > dp(8)) {
                            handler.removeCallbacks(longPressRunnable);
                            doubleCandidate = false;
                            if (Math.abs(dx) > Math.abs(dy)) {
                                if (durationMs <= 0) {
                                    return true;
                                }
                                gestureMode = MODE_SEEK;
                                seekGestureBaseMs = getCurrentPositionSafe();
                                seekGestureDuration = durationMs;
                            } else {
                                if (downX < gestureLayer.getWidth() / 2f) {
                                    gestureMode = MODE_BRIGHTNESS;
                                    startBrightness = currentBrightness();
                                } else {
                                    gestureMode = MODE_VOLUME;
                                    startVolume = currentVolumeFraction();
                                }
                            }
                        }
                    }
                    if (gestureMode == MODE_SEEK) {
                        updateSeekGesture(event.getX());
                    } else if (gestureMode == MODE_BRIGHTNESS) {
                        updateBrightnessGesture(event.getY());
                    } else if (gestureMode == MODE_VOLUME) {
                        updateVolumeGesture(event.getY());
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
                handler.removeCallbacks(longPressRunnable);
                if (!gestureActive) {
                    return true;
                }
                if (holdSpeedActive) {
                    gestureActive = false;
                    endHoldSpeed();
                    scheduleHideControls();
                    return true;
                }
                gestureActive = false;
                if (locked) {
                    gestureMode = MODE_NONE;
                    return true;
                }
                if (gestureMode == MODE_SEEK) {
                    finishSeekGesture(event.getX());
                    gestureMode = MODE_NONE;
                    scheduleHideHud(700L);
                    scheduleHideControls();
                    return true;
                }
                if (gestureMode == MODE_BRIGHTNESS || gestureMode == MODE_VOLUME) {
                    gestureMode = MODE_NONE;
                    scheduleHideHud(700L);
                    scheduleHideControls();
                    return true;
                }
                if (doubleCandidate) {
                    doubleCandidate = false;
                    if (System.currentTimeMillis() - downTime < 400L) {
                        handleDoubleTap(event.getX());
                    }
                    scheduleHideControls();
                    return true;
                }
                hasPendingSingleTap = true;
                lastTapUpTime = System.currentTimeMillis();
                lastTapX = event.getX();
                lastTapY = event.getY();
                handler.removeCallbacks(singleTapRunnable);
                handler.postDelayed(singleTapRunnable, DOUBLE_TAP_DELAY);
                return true;
            case MotionEvent.ACTION_CANCEL:
                cancelGesture();
                return true;
            default:
                return true;
        }
    }

    private long getCurrentPositionSafe() {
        if (prepared && player != null) {
            try {
                return videoView.getCurrentPosition();
            } catch (Throwable ignored) {
            }
        }
        return 0L;
    }

    private void updateSeekGesture(float x) {
        if (seekGestureDuration <= 0) {
            return;
        }
        long delta = (long) ((x - downX) / (float) gestureLayer.getWidth() * seekGestureDuration);
        long target = Math.max(0L, Math.min(seekGestureDuration, seekGestureBaseMs + delta));
        pendingSeekMs = target;
        int percent = (int) (target * 1000L / seekGestureDuration);
        showHud(delta >= 0 ? R.drawable.ic_fast_forward : R.drawable.ic_fast_rewind,
                getString(R.string.seek_feedback, FormatUtils.formatTime(target),
                        FormatUtils.formatTime(seekGestureDuration)),
                true, percent, false);
    }

    private void finishSeekGesture(float x) {
        if (seekGestureDuration <= 0) {
            return;
        }
        long delta = (long) ((x - downX) / (float) gestureLayer.getWidth() * seekGestureDuration);
        long target = Math.max(0L, Math.min(seekGestureDuration, seekGestureBaseMs + delta));
        pendingSeekMs = target;
        if (prepared && player != null) {
            try {
                videoView.seekTo((int) target);
            } catch (Throwable ignored) {
            }
        }
        if (current != null) {
            current.lastPos = target;
        }
        updateProgress();
    }

    private void updateBrightnessGesture(float y) {
        float delta = (downY - y) / (gestureLayer.getHeight() * 0.7f);
        float value = clamp(startBrightness + delta, MIN_BRIGHTNESS, 1.0f);
        WindowManager.LayoutParams params = getWindow().getAttributes();
        params.screenBrightness = value;
        getWindow().setAttributes(params);
        int percent = Math.round(value * 100f);
        showHud(R.drawable.ic_brightness, getString(R.string.brightness_feedback, percent),
                true, percent * 10, false);
    }

    private void updateVolumeGesture(float y) {
        if (audioManager == null) {
            return;
        }
        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (max <= 0) {
            return;
        }
        float delta = (downY - y) / (gestureLayer.getHeight() * 0.7f);
        float value = clamp(startVolume + delta, 0.0f, 1.0f);
        int index = Math.round(value * max);
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0);
        int percent = Math.round(value * 100f);
        showHud(R.drawable.ic_volume, getString(R.string.volume_feedback, percent),
                true, percent * 10, false);
    }

    private float currentBrightness() {
        WindowManager.LayoutParams params = getWindow().getAttributes();
        if (params.screenBrightness >= 0f) {
            return clamp(params.screenBrightness, MIN_BRIGHTNESS, 1.0f);
        }
        try {
            int value = Settings.System.getInt(getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, 128);
            return clamp(value / 255f, MIN_BRIGHTNESS, 1.0f);
        } catch (Throwable ignored) {
            return 0.5f;
        }
    }

    private float currentVolumeFraction() {
        if (audioManager == null) {
            return 0.5f;
        }
        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (max <= 0) {
            return 0.5f;
        }
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) max;
    }

    private void handleDoubleTap(float x) {
        int width = gestureLayer.getWidth();
        if (width <= 0) {
            return;
        }
        if (x < width * 0.35f) {
            seekBy(-10000L);
        } else if (x > width * 0.65f) {
            seekBy(10000L);
        } else {
            togglePlay();
        }
    }

    private void seekBy(long deltaMs) {
        if (!prepared || player == null || durationMs <= 0) {
            return;
        }
        long currentPosition = getCurrentPositionSafe();
        long target = currentPosition + deltaMs;
        if (target < 0) {
            target = 0L;
        }
        if (target > durationMs) {
            target = durationMs;
        }
        try {
            videoView.seekTo((int) target);
        } catch (Throwable ignored) {
        }
        if (current != null) {
            current.lastPos = target;
        }
        String label = deltaMs >= 0 ? getString(R.string.double_tap_forward)
                : getString(R.string.double_tap_back);
        showHud(deltaMs >= 0 ? R.drawable.ic_fast_forward : R.drawable.ic_fast_rewind,
                label + "\n" + FormatUtils.formatTime(target), false, 0, true);
        updateProgress();
    }

    private void cancelGesture() {
        handler.removeCallbacks(longPressRunnable);
        if (holdSpeedActive) {
            holdSpeedActive = false;
            if (player != null) {
                applySpeedDirect(currentSpeed);
            }
        }
        gestureActive = false;
        gestureMode = MODE_NONE;
        doubleCandidate = false;
        if (controlsVisible && isPlaying) {
            scheduleHideControls();
        }
    }

    private void resetGestureState() {
        handler.removeCallbacks(longPressRunnable);
        handler.removeCallbacks(singleTapRunnable);
        if (holdSpeedActive) {
            holdSpeedActive = false;
            if (player != null) {
                applySpeedDirect(currentSpeed);
            }
        }
        gestureActive = false;
        gestureMode = MODE_NONE;
        doubleCandidate = false;
        hasPendingSingleTap = false;
    }

    private void showHud(int icon, CharSequence text, boolean showProgress,
                         int progress, boolean autoHide) {
        gestureHud.setVisibility(View.VISIBLE);
        hudIcon.setImageResource(icon);
        hudText.setText(text);
        hudProgress.setVisibility(showProgress ? View.VISIBLE : View.GONE);
        if (showProgress) {
            hudProgress.setProgress(Math.max(0, Math.min(1000, progress)));
        }
        handler.removeCallbacks(hideHudRunnable);
        if (autoHide) {
            handler.postDelayed(hideHudRunnable, 800L);
        }
    }

    private void scheduleHideHud(long delayMs) {
        handler.removeCallbacks(hideHudRunnable);
        handler.postDelayed(hideHudRunnable, delayMs);
    }

    private void hideHud() {
        gestureHud.setVisibility(View.GONE);
        handler.removeCallbacks(hideHudRunnable);
    }

    private void showLockHint() {
        long now = System.currentTimeMillis();
        if (now - lastLockHintTime > 1800L) {
            lastLockHintTime = now;
            Toast.makeText(this, getString(R.string.lock_hint), Toast.LENGTH_SHORT).show();
        }
    }

    private void showPanel(int mode) {
        if (locked || current == null) {
            return;
        }
        hidePanel(false);
        final int generation = ++panelAnimGeneration;
        LayoutInflater inflater = LayoutInflater.from(this);
        View sheet;
        if (mode == PANEL_PLAYLIST) {
            sheet = inflater.inflate(R.layout.panel_list, panelContent, false);
            panelListTitle = sheet.findViewById(R.id.panel_list_title);
            panelListView = sheet.findViewById(R.id.panel_list_view);
            playlistAdapter = new PlaylistAdapter();
            panelListView.setAdapter(playlistAdapter);
            panelListView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                @Override
                public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                    playIndex(position);
                    hidePanel(false);
                }
            });
            updatePlaylistTitle();
        } else {
            sheet = inflater.inflate(R.layout.panel_simple, panelContent, false);
            TextView title = sheet.findViewById(R.id.panel_simple_title);
            LinearLayout container = sheet.findViewById(R.id.panel_simple_items);
            if (mode == PANEL_MORE) {
                title.setText(R.string.player_more);
                populateMore(container);
            } else if (mode == PANEL_SPEED) {
                title.setText(R.string.player_speed);
                populateSpeed(container);
            } else {
                title.setText(R.string.track_title);
                populateTracks(container);
            }
        }
        panelSheet = sheet;
        panelContent.removeAllViews();
        panelContent.addView(sheet);
        panelMode = mode;
        panelOpen = true;
        handler.removeCallbacks(hideControlsRunnable);
        panelScrim.setAlpha(0f);
        sheet.setTranslationY(dp(600));
        panelHost.setVisibility(View.VISIBLE);
        sheet.animate().translationY(0f).setDuration(180L)
                .setInterpolator(new DecelerateInterpolator()).start();
        panelScrim.animate().alpha(1.0f).setDuration(180L).start();
    }

    private void populateMore(LinearLayout container) {
        container.addView(makeMenuRow(getString(R.string.menu_playlist),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        showPanel(PANEL_PLAYLIST);
                    }
                }));
        if (hasMultipleAudioTracks()) {
            container.addView(makeMenuRow(getString(R.string.menu_tracks),
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            showPanel(PANEL_TRACKS);
                        }
                    }));
        }
        container.addView(makeMenuRow(getString(R.string.player_speed),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        showPanel(PANEL_SPEED);
                    }
                }));
        container.addView(makeMenuRow(getString(R.string.player_rotate),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        hidePanel(true);
                        toggleOrientation();
                    }
                }));
    }

    private TextView makeMenuRow(String text, View.OnClickListener listener) {
        TextView row = new TextView(this);
        row.setText(text);
        row.setTextColor(getColor(R.color.text));
        row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), 0, dp(12), 0);
        row.setBackgroundResource(R.drawable.bg_menu_item);
        row.setClickable(true);
        row.setFocusable(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        params.bottomMargin = dp(2);
        row.setLayoutParams(params);
        row.setOnClickListener(listener);
        return row;
    }

    private void populateSpeed(LinearLayout container) {
        HorizontalScrollView scrollView = new HorizontalScrollView(this);
        scrollView.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(8), 0, dp(8), 0);
        for (final float speed : SPEED_OPTIONS) {
            TextView chip = new TextView(this);
            chip.setText(FormatUtils.formatSpeed(speed));
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            chip.setTextColor(getResources().getColorStateList(R.color.chip_text, getTheme()));
            chip.setBackgroundResource(R.drawable.bg_chip);
            chip.setSelected(Math.abs(speed - currentSpeed) < 0.001f);
            chip.setClickable(true);
            chip.setFocusable(true);
            chip.setPadding(dp(14), 0, dp(14), 0);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            params.rightMargin = dp(8);
            chip.setLayoutParams(params);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    setSpeed(speed);
                    hidePanel(true);
                }
            });
            row.addView(chip);
        }
        scrollView.addView(row);
        container.addView(scrollView);
    }

    private void populateTracks(LinearLayout container) {
        if (audioTrackIndices.isEmpty()) {
            TextView info = makeMenuRow(getString(R.string.no_audio_tracks), null);
            info.setClickable(false);
            info.setTextColor(getColor(R.color.text2));
            container.addView(info);
            return;
        }
        for (int i = 0; i < audioTrackIndices.size(); i++) {
            final int trackIndex = audioTrackIndices.get(i);
            final int ordinal = i;
            boolean selected = trackIndex == selectedAudioTrackIndex;
            TextView row = makeMenuRow((selected ? "✓ " : "") + audioTrackLabels.get(i),
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            selectAudioTrack(trackIndex, ordinal);
                            hidePanel(true);
                        }
                    });
            if (selected) {
                row.setTextColor(getColor(R.color.accent));
            }
            container.addView(row);
        }
    }

    private void updatePlaylistTitle() {
        if (panelListTitle != null) {
            panelListTitle.setText(getString(R.string.playlist_title) + " · "
                    + getString(R.string.playlist_count, queue.size()));
        }
    }

    private void updatePlaylistPanelIfOpen() {
        if (panelOpen && panelMode == PANEL_PLAYLIST) {
            updatePlaylistTitle();
            if (playlistAdapter != null) {
                playlistAdapter.notifyDataSetChanged();
            }
        }
    }

    private void hidePanel(boolean animate) {
        final int generation = ++panelAnimGeneration;
        handler.removeCallbacks(hideControlsRunnable);
        boolean wasOpen = panelOpen;
        panelOpen = false;
        if (panelSheet == null || panelHost.getVisibility() != View.VISIBLE) {
            panelHost.setVisibility(View.GONE);
            panelContent.removeAllViews();
            clearPanelRefs();
            if (wasOpen) {
                showControls();
                scheduleHideControls();
            }
            return;
        }
        if (!animate) {
            panelSheet.animate().cancel();
            panelScrim.animate().cancel();
            panelHost.setVisibility(View.GONE);
            panelContent.removeAllViews();
            clearPanelRefs();
            if (wasOpen) {
                showControls();
                scheduleHideControls();
            }
            return;
        }
        final View sheet = panelSheet;
        panelScrim.animate().cancel();
        sheet.animate().cancel();
        sheet.animate().translationY(Math.max(dp(600), sheet.getHeight()))
                .setDuration(160L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (generation != panelAnimGeneration) {
                            return;
                        }
                        panelHost.setVisibility(View.GONE);
                        panelContent.removeAllViews();
                        clearPanelRefs();
                        showControls();
                        scheduleHideControls();
                    }
                }).start();
        panelScrim.animate().alpha(0f).setDuration(160L).start();
    }

    private void clearPanelRefs() {
        panelSheet = null;
        panelListTitle = null;
        panelListView = null;
        playlistAdapter = null;
        panelMode = PANEL_NONE;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics()));
    }

    private float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private class PlaylistAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return queue.size();
        }

        @Override
        public Object getItem(int position) {
            return queue.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ViewHolder holder;
            if (convertView == null) {
                convertView = LayoutInflater.from(PlayerActivity.this)
                        .inflate(R.layout.item_playlist, parent, false);
                holder = new ViewHolder();
                holder.index = convertView.findViewById(R.id.pl_index);
                holder.title = convertView.findViewById(R.id.pl_title);
                holder.meta = convertView.findViewById(R.id.pl_meta);
                holder.duration = convertView.findViewById(R.id.pl_duration);
                convertView.setTag(holder);
            } else {
                holder = (ViewHolder) convertView.getTag();
            }
            MediaItem item = queue.get(position);
            boolean selected = position == queueIndex;
            convertView.setSelected(selected);
            holder.index.setText(selected ? "▶" : String.valueOf(position + 1));
            holder.index.setTextColor(getColor(selected ? R.color.accent : R.color.text2));
            holder.title.setText(item.displayTitle());
            holder.meta.setText(item.type == MediaItem.TYPE_VIDEO
                    ? getString(R.string.label_video) : getString(R.string.label_audio));
            if (item.duration > 0) {
                holder.duration.setText(FormatUtils.formatTime(item.duration));
                holder.duration.setVisibility(View.VISIBLE);
            } else {
                holder.duration.setVisibility(View.GONE);
            }
            return convertView;
        }
    }

    private static class ViewHolder {
        TextView index;
        TextView title;
        TextView meta;
        TextView duration;
    }

    private void registerNoisyReceiver() {
        if (noisyReceiverRegistered) {
            return;
        }
        try {
            IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(noisyReceiver, filter);
            }
            noisyReceiverRegistered = true;
        } catch (Throwable ignored) {
        }
    }

    private void unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) {
            return;
        }
        try {
            unregisterReceiver(noisyReceiver);
        } catch (Throwable ignored) {
        }
        noisyReceiverRegistered = false;
    }

    private void releasePlayback() {
        try {
            videoView.stopPlayback();
        } catch (Throwable ignored) {
        }
        player = null;
    }

    @Override
    protected void onStart() {
        super.onStart();
        registerNoisyReceiver();
        applyImmersiveMode();
        if (locked) {
            controlsVisible = false;
            playerTopBar.setVisibility(View.GONE);
            playerBottomBar.setVisibility(View.GONE);
            centerPlay.setVisibility(View.GONE);
            btnLockExit.setVisibility(View.VISIBLE);
        } else {
            showControls();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyImmersiveMode();
    }

    @Override
    protected void onPause() {
        if (gestureActive || holdSpeedActive) {
            cancelGesture();
        }
        hideHud();
        if (isPlaying) {
            pausePlayback(false);
        } else {
            saveCurrentProgress(false);
        }
        handler.removeCallbacks(updateRunnable);
        handler.removeCallbacks(hideControlsRunnable);
        handler.removeCallbacks(longPressRunnable);
        super.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();
        unregisterNoisyReceiver();
        abandonAudioFocus();
        handler.removeCallbacks(updateRunnable);
        handler.removeCallbacks(hideControlsRunnable);
    }

    @Override
    protected void onDestroy() {
        releasePlayback();
        abandonAudioFocus();
        unregisterNoisyReceiver();
        handler.removeCallbacksAndMessages(null);
        if (backgroundExecutor != null) {
            backgroundExecutor.shutdownNow();
        }
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyImmersiveMode();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyImmersiveMode();
        playerRoot.requestApplyInsets();
    }

    @Override
    public void onBackPressed() {
        if (panelOpen) {
            hidePanel(true);
            return;
        }
        if (locked) {
            showLockHint();
            return;
        }
        super.onBackPressed();
    }
}
