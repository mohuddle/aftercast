package de.danoeh.antennapod.activity;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.EditText;
import android.widget.RelativeLayout;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StyleRes;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentContainerView;
import androidx.fragment.app.FragmentManager;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.FragmentTransaction;
import androidx.recyclerview.widget.RecyclerView;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import com.bumptech.glide.Glide;
import androidx.media3.session.MediaController;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.snackbar.Snackbar;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.EpisodeDownloadEvent;
import de.danoeh.antennapod.event.FeedUpdateRunningEvent;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.event.StreamingConfirmationEvent;
import de.danoeh.antennapod.model.download.DownloadStatus;
import de.danoeh.antennapod.net.download.service.feed.FeedUpdateManagerImpl;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterface;
import de.danoeh.antennapod.net.download.serviceinterface.FeedUpdateManager;
import de.danoeh.antennapod.net.common.NetworkUtils;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueue;
import de.danoeh.antennapod.playback.cast.CastEnabledActivity;
import de.danoeh.antennapod.playback.service.PlaybackController;
import de.danoeh.antennapod.storage.databasemaintenanceservice.DatabaseMaintenanceWorker;
import de.danoeh.antennapod.storage.importexport.AutomaticDatabaseExportWorker;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.TransitionEffect;
import de.danoeh.antennapod.ui.appstartintent.MainActivityStarter;
import de.danoeh.antennapod.ui.appstartintent.MediaButtonStarter;
import de.danoeh.antennapod.ui.common.NavigationToolbarActivity;
import de.danoeh.antennapod.ui.common.ThemeSwitcher;
import de.danoeh.antennapod.ui.common.ThemeUtils;
import de.danoeh.antennapod.ui.discovery.DiscoveryFragment;
import de.danoeh.antennapod.ui.screen.FavoritesFragment;
import de.danoeh.antennapod.ui.screen.AddFeedFragment;
import de.danoeh.antennapod.ui.screen.AllEpisodesFragment;
import de.danoeh.antennapod.ui.screen.InboxFragment;
import de.danoeh.antennapod.ui.screen.PlaybackHistoryFragment;
import de.danoeh.antennapod.ui.screen.SearchFragment;
import de.danoeh.antennapod.ui.screen.download.CompletedDownloadsFragment;
import de.danoeh.antennapod.ui.screen.download.DownloadLogFragment;
import de.danoeh.antennapod.ui.screen.drawer.BottomNavigation;
import de.danoeh.antennapod.ui.screen.drawer.NavDrawerFragment;
import de.danoeh.antennapod.ui.screen.drawer.NavigationNames;
import de.danoeh.antennapod.ui.screen.episode.ItemPagerFragment;
import de.danoeh.antennapod.ui.screen.feed.FeedItemlistFragment;
import de.danoeh.antennapod.ui.screen.home.HomeFragment;
import de.danoeh.antennapod.ui.episodeslist.EpisodeItemListRecyclerView;
import de.danoeh.antennapod.ui.screen.playback.NowPlayingButton;
import de.danoeh.antennapod.ui.screen.playback.audio.AudioPlayerFragment;
import de.danoeh.antennapod.ui.screen.playback.audio.ExternalPlayerFragment;
import de.danoeh.antennapod.ui.screen.preferences.PreferenceActivity;
import de.danoeh.antennapod.ui.screen.queue.QueueFragment;
import de.danoeh.antennapod.ui.screen.rating.RatingDialogManager;
import de.danoeh.antennapod.ui.screen.subscriptions.SubscriptionFragment;
import de.danoeh.antennapod.ui.statistics.StatisticsFragment;
import de.danoeh.antennapod.ui.view.BottomSheetBackPressedCallback;
import de.danoeh.antennapod.ui.view.FloatingSelectMenu;
import de.danoeh.antennapod.ui.view.LockableBottomSheetBehavior;
import org.apache.commons.lang3.ArrayUtils;
import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The activity that is shown when the user launches the app.
 */
public class MainActivity extends CastEnabledActivity implements NavigationToolbarActivity {

    private static final String TAG = "MainActivity";
    public static final String MAIN_FRAGMENT_TAG = "main";

    public static final String PREF_NAME = "MainActivityPrefs";
    public static final String PREF_IS_FIRST_LAUNCH = "prefMainActivityIsFirstLaunch";

    public static final String EXTRA_REFRESH_ON_START = "refresh_on_start";
    public static final String KEY_GENERATED_VIEW_ID = "generated_view_id";

    private @Nullable DrawerLayout drawerLayout;
    private @Nullable ActionBarDrawerToggle drawerToggle;
    private BottomNavigation bottomNavigation;
    private View navDrawer;
    private LockableBottomSheetBehavior<FragmentContainerView> sheetBehavior;
    private BottomSheetBackPressedCallback bottomSheetBackPressedCallback;
    private OnBackPressedCallback openDefaultPageBackPressedCallback;
    private final RecyclerView.RecycledViewPool recycledViewPool = new RecyclerView.RecycledViewPool();
    private int lastTheme = 0;
    private Insets systemBarInsets = Insets.NONE;
    private NowPlayingButton nowPlayingButton;

    private View nowPlayingAnchor;
    private float sheetOffset;
    private boolean imeVisible;
    private boolean circleWanted;
    private Animator circleAnimator;
    private static final int NAV_SCROLL_SLOP_PX = 4;
    private final Map<View, Integer> navScrollOffsets = new IdentityHashMap<>();
    private int navScrollDirection;
    private boolean navScrollAtTop;
    private final RecyclerView.OnScrollListener navRecyclerScrollListener = new RecyclerView.OnScrollListener() {
        @Override
        public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
            if (dy == 0 || recyclerView.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) {
                return;
            }
            onContentScrolled();
        }
    };
    private final ViewTreeObserver.OnScrollChangedListener navScrollListener = this::onContentScrolled;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        lastTheme = ThemeSwitcher.getNoTitleTheme(this);
        setTheme(lastTheme);
        if (savedInstanceState != null) {
            ensureGeneratedViewIdGreaterThan(savedInstanceState.getInt(KEY_GENERATED_VIEW_ID, 0));
        }
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.main);
        recycledViewPool.setMaxRecycledViews(R.id.view_type_episode_item, 25);
        checkFirstLaunch();

        drawerLayout = findViewById(R.id.drawer_layout);
        navDrawer = findViewById(R.id.navDrawerFragment);
        bottomNavigation = new BottomNavigation(findViewById(R.id.bottomNavigationView)) {
            @Override
            public void onItemSelected(@IdRes int itemId) {
                sheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
                if (itemId == R.id.bottom_navigation_settings) {
                    startActivity(new Intent(MainActivity.this, PreferenceActivity.class));
                    return;
                }
                loadFragment(NavigationNames.getBottomNavigationFragmentTag(itemId), null);
            }
        };
        if (UserPreferences.isBottomNavigationEnabled()) {
            bottomNavigation.buildMenu();
            if (drawerLayout == null) { // Tablet mode
                navDrawer.setVisibility(View.GONE);
            } else {
                drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
            }
            drawerLayout = null;
            bottomNavigation.onCreateView();
        } else {
            bottomNavigation.hide();
            bottomNavigation = null;
            setNavDrawerSize();
        }
        nowPlayingButton = findViewById(R.id.nowPlayingButton);
        nowPlayingAnchor = findViewById(R.id.nowPlayingAnchor);
        wireNowPlaying();
        openDefaultPageBackPressedCallback = new OpenDefaultPageBackPressedCallback();
        if (drawerLayout != null) {
            drawerLayout.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
                @Override
                public void onDrawerOpened(View drawerView) {
                    updateMainBackCallbackEnabledState();
                }

                @Override
                public void onDrawerClosed(View drawerView) {
                    updateMainBackCallbackEnabledState();
                }
            });
        }

        // Consume navigation bar insets - we apply them in setPlayerVisible()
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main_view), (v, insets) -> {
            systemBarInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            boolean ime = insets.isVisible(WindowInsetsCompat.Type.ime());
            if (ime != imeVisible) {
                imeVisible = ime;
                applySplitChromeVisibility();
            }
            updateInsets();
            return new WindowInsetsCompat.Builder(insets)
                    .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.NONE)
                    .build();
        });

        final FragmentManager fm = getSupportFragmentManager();
        fm.addOnBackStackChangedListener(() -> {
            syncBottomNavigationWithBackStack();
            updateMainBackCallbackEnabledState();
        });
        if (fm.findFragmentByTag(MAIN_FRAGMENT_TAG) == null) {
            if (!UserPreferences.DEFAULT_PAGE_REMEMBER.equals(UserPreferences.getDefaultPage())) {
                loadFragment(UserPreferences.getDefaultPage(), null);
            } else {
                String lastFragment = NavDrawerFragment.getLastNavFragment(this);
                if (ArrayUtils.contains(getResources().getStringArray(R.array.nav_drawer_section_tags), lastFragment)) {
                    loadFragment(lastFragment, null);
                } else {
                    try {
                        loadFeedFragmentById(Integer.parseInt(lastFragment), null);
                    } catch (NumberFormatException e) {
                        // it's not a number, this happens if we removed
                        // a label from the NAV_DRAWER_TAGS
                        // give them a nice default...
                        loadFragment(HomeFragment.TAG, null);
                    }
                }
            }
        }

        FragmentTransaction transaction = fm.beginTransaction();
        NavDrawerFragment navDrawerFragment = new NavDrawerFragment();
        transaction.replace(R.id.navDrawerFragment, navDrawerFragment, NavDrawerFragment.TAG);
        AudioPlayerFragment audioPlayerFragment = new AudioPlayerFragment();
        transaction.replace(R.id.audioplayerFragment, audioPlayerFragment, AudioPlayerFragment.TAG);
        transaction.commit();

        FragmentContainerView bottomSheet = findViewById(R.id.audioplayerFragment);
        sheetBehavior = (LockableBottomSheetBehavior<FragmentContainerView>) BottomSheetBehavior.from(bottomSheet);
        sheetBehavior.setHideable(false);
        sheetBehavior.addBottomSheetCallback(bottomSheetCallback);
        bottomSheetBackPressedCallback = new BottomSheetBackPressedCallback(false, sheetBehavior, bottomSheet);

        FeedUpdateManager.getInstance().restartUpdateAlarm(this, false);
        SynchronizationQueue.getInstance().syncIfNotSyncedRecently();
        AutomaticDatabaseExportWorker.enqueueIfNeeded(this, false);
        DatabaseMaintenanceWorker.enqueueIfNeeded(this);

        WorkManager.getInstance(this)
                .getWorkInfosByTagLiveData(FeedUpdateManagerImpl.WORK_TAG_FEED_UPDATE)
                .observe(this, workInfos -> {
                    boolean isRefreshingFeeds = false;
                    for (WorkInfo workInfo : workInfos) {
                        if (workInfo.getState() == WorkInfo.State.RUNNING) {
                            isRefreshingFeeds = true;
                        } else if (workInfo.getState() == WorkInfo.State.ENQUEUED) {
                            isRefreshingFeeds = true;
                        }
                    }
                    EventBus.getDefault().postSticky(new FeedUpdateRunningEvent(isRefreshingFeeds));
                });
        WorkManager.getInstance(this)
                .getWorkInfosByTagLiveData(DownloadServiceInterface.WORK_TAG)
                .observe(this, workInfos -> {
                    Map<String, DownloadStatus> updatedEpisodes = new HashMap<>();
                    for (WorkInfo workInfo : workInfos) {
                        String downloadUrl = null;
                        for (String tag : workInfo.getTags()) {
                            if (tag.startsWith(DownloadServiceInterface.WORK_TAG_EPISODE_URL)) {
                                downloadUrl = tag.substring(DownloadServiceInterface.WORK_TAG_EPISODE_URL.length());
                            }
                        }
                        if (downloadUrl == null) {
                            continue;
                        }
                        int status;
                        if (workInfo.getState() == WorkInfo.State.RUNNING) {
                            status = DownloadStatus.STATE_RUNNING;
                        } else if (workInfo.getState() == WorkInfo.State.ENQUEUED
                                || workInfo.getState() == WorkInfo.State.BLOCKED) {
                            status = DownloadStatus.STATE_QUEUED;
                        } else {
                            status = DownloadStatus.STATE_COMPLETED;
                        }
                        int progress = workInfo.getProgress().getInt(DownloadServiceInterface.WORK_DATA_PROGRESS, -1);
                        if (progress == -1 && status != DownloadStatus.STATE_COMPLETED) {
                            status = DownloadStatus.STATE_QUEUED;
                            progress = 0;
                        }
                        if (updatedEpisodes.containsKey(downloadUrl) && status == DownloadStatus.STATE_COMPLETED) {
                            continue; // In case of a duplicate, prefer running/queued over completed
                        }
                        updatedEpisodes.put(downloadUrl, new DownloadStatus(status, progress));
                    }
                    DownloadServiceInterface.get().setCurrentDownloads(updatedEpisodes);
                    EventBus.getDefault().postSticky(new EpisodeDownloadEvent(updatedEpisodes));
                });
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateInsets();
    }

    /**
     * View.generateViewId stores the current ID in a static variable.
     * When the process is killed, the variable gets reset.
     * This makes sure that we do not get ID collisions
     * and therefore errors when trying to restore state from another view.
     */
    @SuppressWarnings("StatementWithEmptyBody")
    private void ensureGeneratedViewIdGreaterThan(int minimum) {
        while (View.generateViewId() <= minimum) {
            // Generate new IDs
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_GENERATED_VIEW_ID, View.generateViewId());
    }

    private final BottomSheetBehavior.BottomSheetCallback bottomSheetCallback = new AntennaPodBottomSheetCallback();

    private class AntennaPodBottomSheetCallback extends BottomSheetBehavior.BottomSheetCallback {
        @Override
        public void onStateChanged(@NonNull View view, int state) {
            if (state == BottomSheetBehavior.STATE_COLLAPSED) {
                onSlide(view, 0.0f);
                bottomSheetBackPressedCallback.setEnabled(false);
            } else if (state == BottomSheetBehavior.STATE_EXPANDED) {
                onSlide(view, 1.0f);
                bottomSheetBackPressedCallback.setEnabled(true);
            } else if (state == BottomSheetBehavior.STATE_HIDDEN) {
                PlaybackController.bindToMedia3Service(MainActivity.this, controller -> {
                    controller.clearMediaItems();
                    controller.stop();
                });
                PlaybackPreferences.writeNoMediaPlaying();
                setPlayerVisible(false);
                bottomSheetBackPressedCallback.setEnabled(false);
            }
        }

        @Override
        public void onSlide(@NonNull View view, float slideOffset) {
            if (Float.isNaN(slideOffset)) {
                slideOffset = 0f;
            }
            sheetOffset = Math.max(0f, slideOffset);
            applySplitChromeVisibility();
            AudioPlayerFragment audioPlayer = (AudioPlayerFragment) getSupportFragmentManager()
                    .findFragmentByTag(AudioPlayerFragment.TAG);
            if (audioPlayer == null) {
                return;
            }

            if (slideOffset == 0.0f) { //STATE_COLLAPSED
                audioPlayer.scrollToPage(AudioPlayerFragment.POS_COVER);
            }

            audioPlayer.fadePlayerToToolbar(slideOffset);
        }
    }

    @Override
    public void setupToolbarToggle(@NonNull MaterialToolbar toolbar, boolean displayUpArrow) {
        if (drawerLayout != null) { // Tablet layout does not have a drawer
            if (drawerToggle != null) {
                drawerLayout.removeDrawerListener(drawerToggle);
            }
            drawerToggle = new ActionBarDrawerToggle(this, drawerLayout, toolbar,
                    R.string.drawer_open, R.string.drawer_close);
            drawerLayout.addDrawerListener(drawerToggle);
            drawerToggle.syncState();
            drawerToggle.setDrawerIndicatorEnabled(!displayUpArrow);
            drawerToggle.setToolbarNavigationClickListener(v -> getSupportFragmentManager().popBackStack());
        } else if (!displayUpArrow) {
            toolbar.setNavigationIcon(null);
        } else {
            toolbar.setNavigationIcon(ThemeUtils.getDrawableFromAttr(this, R.attr.homeAsUpIndicator));
            toolbar.setNavigationOnClickListener(v -> getSupportFragmentManager().popBackStack());
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (drawerLayout != null && drawerToggle != null) {
            drawerLayout.removeDrawerListener(drawerToggle);
        }
        if (bottomNavigation != null) {
            bottomNavigation.onDestroyView();
        }
    }

    private void checkFirstLaunch() {
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        if (prefs.getBoolean(PREF_IS_FIRST_LAUNCH, true)) {
            FeedUpdateManager.getInstance().restartUpdateAlarm(this, true);

            SharedPreferences.Editor edit = prefs.edit();
            edit.putBoolean(PREF_IS_FIRST_LAUNCH, false);
            edit.apply();
        }
    }

    public boolean isDrawerOpen() {
        return drawerLayout != null && navDrawer != null && drawerLayout.isDrawerOpen(navDrawer);
    }

    public LockableBottomSheetBehavior<FragmentContainerView> getBottomSheet() {
        return sheetBehavior;
    }

    private void updateInsets() {
        setPlayerVisible(findViewById(R.id.audioplayerFragment).getVisibility() == View.VISIBLE);
    }

    public void setPlayerVisible(boolean visible) {
        getBottomSheet().setLocked(!visible);
        findViewById(R.id.audioplayerFragment).setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            bottomSheetCallback.onStateChanged(null, getBottomSheet().getState()); // Update toolbar visibility
        } else {
            getBottomSheet().setState(BottomSheetBehavior.STATE_COLLAPSED);
        }
        applySplitChromeInsets();
        FragmentContainerView mainView = findViewById(R.id.main_content_view);
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) mainView.getLayoutParams();
        params.setMargins(systemBarInsets.left, 0, systemBarInsets.right, 0);
        mainView.setLayoutParams(params);
        sheetBehavior.setPeekHeight(0);
        sheetBehavior.setHideable(false);
        sheetBehavior.setGestureInsetBottomIgnored(true);

        FragmentContainerView playerView = findViewById(R.id.playerFragment);
        if (playerView != null) {
            ViewGroup.MarginLayoutParams playerParams = (ViewGroup.MarginLayoutParams) playerView.getLayoutParams();
            playerParams.height = 0;
            playerParams.setMargins(systemBarInsets.left, 0, systemBarInsets.right, 0);
            playerView.setLayoutParams(playerParams);
        }
        RelativeLayout playerContent = findViewById(R.id.playerContent);
        if (playerContent != null) {
            playerContent.setPadding(systemBarInsets.left, systemBarInsets.top, systemBarInsets.right, 0);
        }
        setCircleWanted(visible);
        applyContentClearance(mainView);
    }

    public int getSplitChromeClearance() {
        int size = getResources().getDimensionPixelSize(R.dimen.now_playing_size);
        int extra = getResources().getDimensionPixelSize(R.dimen.split_chrome_bottom_extra);
        int slack = getResources().getDimensionPixelSize(R.dimen.split_chrome_list_slack);
        return size + extra + systemBarInsets.bottom + slack;
    }

    public static int splitChromeClearance(Context context) {
        MainActivity activity = findMainActivity(context);
        if (activity == null) {
            return 0;
        }
        return activity.getSplitChromeClearance();
    }

    /** Bottom padding for a scrolling list. {@code extra} is added above the chrome, for a select menu or loader. */
    public static void setBottomClearance(View view, int extra) {
        if (view == null) {
            return;
        }
        int base = splitChromeClearance(view.getContext());
        if (view instanceof ViewGroup group) {
            group.setClipToPadding(false);
        }
        view.setPadding(view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(),
                base + Math.max(0, extra));
        view.setTag(R.id.split_chrome_padding, base);
    }

    public void showPillPlayer(String title, boolean showPlay, boolean video, int progress) {
        if (nowPlayingButton != null) {
            nowPlayingButton.bind(title, showPlay, video, progress);
        }
        setCircleWanted(true);
    }

    public void setPillPlayerProgress(int progress) {
        if (nowPlayingButton != null) {
            nowPlayingButton.setProgress(progress);
        }
    }

    private void wireNowPlaying() {
        if (nowPlayingButton == null) {
            return;
        }
        nowPlayingButton.setListener(new NowPlayingButton.Listener() {
            @Override
            public void onToggle() {
                ExternalPlayerFragment player = findExternalPlayer();
                if (player == null) {
                    return;
                }
                if (nowPlayingButton.isVideo()) {
                    player.openPlayer();
                } else {
                    player.togglePlayback();
                }
            }

            @Override
            public void onOpen() {
                ExternalPlayerFragment player = findExternalPlayer();
                if (player != null && !nowPlayingButton.isVideo()) {
                    player.openPlayer();
                }
            }
        });
    }

    private void setCircleWanted(boolean wanted) {
        if (nowPlayingButton == null || wanted == circleWanted) {
            return;
        }
        circleWanted = wanted;
        animateCircle(wanted);
    }

    private void animateCircle(boolean show) {
        if (circleAnimator != null) {
            Animator previous = circleAnimator;
            circleAnimator = null;
            previous.cancel();
        }
        if (show) {
            nowPlayingButton.setVisibility(View.VISIBLE);
            nowPlayingButton.setScaleX(0.8f);
            nowPlayingButton.setScaleY(0.8f);
            nowPlayingButton.setAlpha(0f);
        } else if (nowPlayingButton.getVisibility() != View.VISIBLE) {
            return;
        }
        float end = show ? 1f : 0f;
        float endScale = show ? 1f : 0.8f;
        AnimatorSet set = new AnimatorSet();
        set.playTogether(
                ObjectAnimator.ofFloat(nowPlayingButton, View.ALPHA, end),
                ObjectAnimator.ofFloat(nowPlayingButton, View.SCALE_X, endScale),
                ObjectAnimator.ofFloat(nowPlayingButton, View.SCALE_Y, endScale));
        set.setDuration(200);
        set.setInterpolator(new AccelerateDecelerateInterpolator());
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (animation != circleAnimator) {
                    return;
                }
                circleAnimator = null;
                if (!circleWanted) {
                    nowPlayingButton.setVisibility(View.GONE);
                }
            }
        });
        circleAnimator = set;
        set.start();
    }

    private void applySplitChromeInsets() {
        View chrome = findViewById(R.id.split_chrome);
        if (chrome == null) {
            return;
        }
        boolean narrow = getResources().getConfiguration().screenWidthDp < 340;
        int side = getResources().getDimensionPixelSize(narrow
                ? R.dimen.split_chrome_side_margin_narrow : R.dimen.split_chrome_side_margin);
        int extra = getResources().getDimensionPixelSize(R.dimen.split_chrome_bottom_extra);
        chrome.setPadding(systemBarInsets.left + side, chrome.getPaddingTop(),
                systemBarInsets.right + side, systemBarInsets.bottom + extra);
        if (nowPlayingAnchor == null) {
            return;
        }
        int gap = getResources().getDimensionPixelSize(narrow
                ? R.dimen.split_chrome_gap_narrow : R.dimen.split_chrome_gap);
        int size = getResources().getDimensionPixelSize(narrow
                ? R.dimen.now_playing_size_narrow : R.dimen.now_playing_size);
        int art = getResources().getDimensionPixelSize(narrow
                ? R.dimen.now_playing_art_size_narrow : R.dimen.now_playing_art_size);
        ViewGroup.MarginLayoutParams anchorParams = (ViewGroup.MarginLayoutParams) nowPlayingAnchor.getLayoutParams();
        anchorParams.width = size;
        anchorParams.height = size;
        placeNowPlaying(anchorParams, gap);
        nowPlayingAnchor.setLayoutParams(anchorParams);
        if (nowPlayingButton != null) {
            nowPlayingButton.setArtSize(art);
        }
    }

    /**
     * Circle on the right keeps the nav pill on the left. Circle on the left parks the pill on the
     * right. The pill does not move when the circle hides.
     */
    private void placeNowPlaying(ViewGroup.MarginLayoutParams anchorParams, int gap) {
        View bottomNav = findViewById(R.id.bottomNavigationView);
        if (!(anchorParams instanceof ConstraintLayout.LayoutParams anchorConstraints)
                || bottomNav == null
                || !(bottomNav.getLayoutParams() instanceof ConstraintLayout.LayoutParams navParams)) {
            anchorParams.setMarginStart(gap);
            return;
        }
        if (UserPreferences.nowPlayingOnLeft()) {
            navParams.startToStart = ConstraintLayout.LayoutParams.UNSET;
            navParams.startToEnd = ConstraintLayout.LayoutParams.UNSET;
            navParams.endToStart = ConstraintLayout.LayoutParams.UNSET;
            navParams.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID;
            anchorConstraints.startToStart = ConstraintLayout.LayoutParams.PARENT_ID;
            anchorConstraints.startToEnd = ConstraintLayout.LayoutParams.UNSET;
            anchorConstraints.endToEnd = ConstraintLayout.LayoutParams.UNSET;
            anchorConstraints.endToStart = R.id.bottomNavigationView;
            anchorConstraints.horizontalBias = 0f;
            anchorConstraints.setMarginStart(0);
            anchorConstraints.setMarginEnd(gap);
        } else {
            navParams.startToStart = ConstraintLayout.LayoutParams.PARENT_ID;
            navParams.startToEnd = ConstraintLayout.LayoutParams.UNSET;
            navParams.endToStart = ConstraintLayout.LayoutParams.UNSET;
            navParams.endToEnd = ConstraintLayout.LayoutParams.UNSET;
            anchorConstraints.startToStart = ConstraintLayout.LayoutParams.UNSET;
            anchorConstraints.startToEnd = R.id.bottomNavigationView;
            anchorConstraints.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID;
            anchorConstraints.endToStart = ConstraintLayout.LayoutParams.UNSET;
            anchorConstraints.horizontalBias = 1f;
            anchorConstraints.setMarginStart(gap);
            anchorConstraints.setMarginEnd(0);
        }
        bottomNav.setLayoutParams(navParams);
    }

    private void applySplitChromeVisibility() {
        View chrome = findViewById(R.id.split_chrome);
        if (chrome == null) {
            return;
        }
        if (imeVisible || sheetOffset > 0.25f) {
            chrome.setVisibility(View.INVISIBLE);
            chrome.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            return;
        }
        chrome.setVisibility(View.VISIBLE);
        chrome.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        chrome.setAlpha(1f - Math.min(1f, sheetOffset / 0.25f));
    }

    private void applyContentClearance(View view) {
        if (view == null) {
            return;
        }
        if (view instanceof EpisodeItemListRecyclerView
                || view.getId() == R.id.homeScrollView
                || view.getId() == R.id.subscriptions_grid) {
            adjustBottomPadding(view);
        }
        if (view instanceof FloatingSelectMenu || view.getId() == R.id.subscriptions_add) {
            ViewGroup.LayoutParams params = view.getLayoutParams();
            if (params instanceof ViewGroup.MarginLayoutParams marginParams) {
                int base = getSplitChromeClearance();
                if (marginParams.bottomMargin != base) {
                    marginParams.bottomMargin = base;
                    view.setLayoutParams(marginParams);
                }
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyContentClearance(group.getChildAt(i));
            }
        }
    }

    private void adjustBottomPadding(View view) {
        int base = getSplitChromeClearance();
        Object tag = view.getTag(R.id.split_chrome_padding);
        int extra = 0;
        if (tag instanceof Integer previous) {
            extra = view.getPaddingBottom() - previous;
            if (extra < 0) {
                extra = 0;
            }
        }
        int target = base + extra;
        if (view.getPaddingBottom() != target) {
            if (view instanceof ViewGroup group) {
                group.setClipToPadding(false);
            }
            view.setPadding(view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), target);
        }
        view.setTag(R.id.split_chrome_padding, base);
    }

    private static MainActivity findMainActivity(Context context) {
        Context current = context;
        while (current instanceof ContextWrapper) {
            if (current instanceof MainActivity activity) {
                return activity;
            }
            current = ((ContextWrapper) current).getBaseContext();
        }
        return null;
    }

    private ExternalPlayerFragment findExternalPlayer() {
        Fragment audio = getSupportFragmentManager().findFragmentByTag(AudioPlayerFragment.TAG);
        if (!(audio instanceof AudioPlayerFragment)) {
            return null;
        }
        Fragment external = ((AudioPlayerFragment) audio).getChildFragmentManager()
                .findFragmentByTag(ExternalPlayerFragment.TAG);
        return external instanceof ExternalPlayerFragment player ? player : null;
    }

    public RecyclerView.RecycledViewPool getRecycledViewPool() {
        return recycledViewPool;
    }

    public Fragment createFragmentInstance(String tag, Bundle args) {
        Log.d(TAG, "loadFragment(tag: " + tag + ", args: " + args + ")");
        Fragment fragment;
        switch (tag) {
            case HomeFragment.TAG:
                fragment = new HomeFragment();
                break;
            case QueueFragment.TAG:
                fragment = new QueueFragment();
                break;
            case InboxFragment.TAG:
                fragment = new InboxFragment();
                break;
            case AllEpisodesFragment.TAG:
                fragment = new AllEpisodesFragment();
                break;
            case CompletedDownloadsFragment.TAG:
                fragment = new CompletedDownloadsFragment();
                break;
            case PlaybackHistoryFragment.TAG:
                fragment = new PlaybackHistoryFragment();
                break;
            case FavoritesFragment.TAG:
                fragment = new FavoritesFragment();
                break;
            case AddFeedFragment.TAG:
                fragment = new AddFeedFragment();
                break;
            case SubscriptionFragment.TAG:
                fragment = new SubscriptionFragment();
                break;
            case StatisticsFragment.TAG:
                fragment = new StatisticsFragment();
                break;
            case DiscoveryFragment.TAG:
                fragment = new DiscoveryFragment();
                break;
            default:
                // default to home screen
                fragment = new HomeFragment();
                args = null;
                break;
        }
        if (args != null) {
            fragment.setArguments(args);
        }
        return fragment;
    }

    public void loadFragment(String tag, Bundle args) {
        NavDrawerFragment.saveLastNavFragment(this, tag);
        if (bottomNavigation != null) {
            bottomNavigation.updateSelectedItem(tag);
        }
        loadFragment(createFragmentInstance(tag, args));
    }

    public void loadFeedFragmentById(long feedId, Bundle args) {
        Fragment fragment = FeedItemlistFragment.newInstance(feedId);
        if (args != null) {
            fragment.setArguments(args);
        }
        NavDrawerFragment.saveLastNavFragment(this, String.valueOf(feedId));
        loadFragment(fragment);
    }

    public void loadFragment(Fragment fragment) {
        FragmentManager fragmentManager = getSupportFragmentManager();
        // Clear all synchronously to avoid conflicting with predictive back gesture cancellation
        fragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        FragmentTransaction t = fragmentManager.beginTransaction();
        t.replace(R.id.main_content_view, fragment, MAIN_FRAGMENT_TAG);
        // TODO: we have to allow state loss here
        // since this function can get called from an AsyncTask which
        // could be finishing after our app has already committed state
        // and is about to get shutdown.  What we *should* do is
        // not commit anything in an AsyncTask, but that's a bigger
        // change than we want now.
        t.commitNowAllowingStateLoss();

        if (drawerLayout != null) { // Tablet layout does not have a drawer
            drawerLayout.closeDrawer(navDrawer);
        }
        updateMainBackCallbackEnabledState();
    }

    public void loadChildFragment(Fragment fragment, TransitionEffect transition, String navigationTag) {
        Objects.requireNonNull(fragment);
        if (navigationTag != null && bottomNavigation != null) {
            bottomNavigation.updateSelectedItem(navigationTag);
        }
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();

        if (transition == TransitionEffect.FADE) {
            transaction.setCustomAnimations(R.anim.fade_in, R.anim.fade_out);
        } else if (transition == TransitionEffect.SLIDE) {
            transaction.setCustomAnimations(
                    R.anim.slide_right_in,
                    R.anim.slide_left_out,
                    R.anim.slide_left_in,
                    R.anim.slide_right_out);
        }

        transaction
                .hide(getSupportFragmentManager().findFragmentByTag(MAIN_FRAGMENT_TAG))
                .add(R.id.main_content_view, fragment, MAIN_FRAGMENT_TAG)
                .addToBackStack(navigationTag)
                .commit();
        updateMainBackCallbackEnabledState();
    }

    public void loadChildFragment(Fragment fragment, String navigationTag) {
        loadChildFragment(fragment, TransitionEffect.NONE, navigationTag);
    }

    public void loadChildFragment(Fragment fragment, TransitionEffect transition) {
        loadChildFragment(fragment, transition, null);
    }

    public void loadChildFragment(Fragment fragment) {
        loadChildFragment(fragment, TransitionEffect.NONE);
    }

    @Override
    protected void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        if (drawerToggle != null) { // Tablet layout does not have a drawer
            drawerToggle.syncState();
        }
    }

    private void restartActivity() {
        finish();
        startActivity(new Intent(this, MainActivity.class));
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (drawerToggle != null) { // Tablet layout does not have a drawer
            drawerToggle.onConfigurationChanged(newConfig);
        }
        setNavDrawerSize();

        @StyleRes int requiredTheme = ThemeSwitcher.getNoTitleTheme(this);
        if (requiredTheme != lastTheme) {
            restartActivity();
        }
    }

    private void setNavDrawerSize() {
        if (drawerToggle == null) { // Tablet layout does not have a drawer
            return;
        }
        float screenPercent = getResources().getInteger(R.integer.nav_drawer_screen_size_percent) * 0.01f;
        int width = (int) (getScreenWidth() * screenPercent);
        int maxWidth = (int) getResources().getDimension(R.dimen.nav_drawer_max_screen_size);

        navDrawer.getLayoutParams().width = Math.min(width, maxWidth);
    }

    private int getScreenWidth() {
        DisplayMetrics displayMetrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(displayMetrics);
        return displayMetrics.widthPixels;
    }

    @Override
    protected void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);

        if (getBottomSheet().getState() == BottomSheetBehavior.STATE_EXPANDED) {
            bottomSheetCallback.onSlide(null, 1.0f);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (bottomNavigation != null && ev.getActionMasked() == MotionEvent.ACTION_DOWN
                && isNavScrollRegion(ev)) {
            watchNavScrollables(findViewById(R.id.main_content_view));
        }
        return super.dispatchTouchEvent(ev);
    }

    private boolean isNavScrollRegion(MotionEvent ev) {
        if (containsRaw(findViewById(R.id.split_chrome), ev)
                || containsRaw(findViewById(R.id.bottomNavigationView), ev)
                || containsRaw(findViewById(R.id.nowPlayingButton), ev)) {
            return false;
        }
        View player = findViewById(R.id.audioplayerFragment);
        return player == null || player.getVisibility() != View.VISIBLE || !containsRaw(player, ev);
    }

    private boolean containsRaw(View view, MotionEvent ev) {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return false;
        }
        Rect rect = new Rect();
        return view.getGlobalVisibleRect(rect) && rect.contains((int) ev.getRawX(), (int) ev.getRawY());
    }

    private void onContentScrolled() {
        if (bottomNavigation == null || bottomNavigation.isAdjustingSize()) {
            navScrollOffsets.clear();
            return;
        }
        navScrollDirection = 0;
        navScrollAtTop = true;
        readScrollPosition(findViewById(R.id.main_content_view));
        if (navScrollAtTop || navScrollDirection < 0) {
            bottomNavigation.setCollapsed(false);
        } else if (navScrollDirection > 0) {
            bottomNavigation.setCollapsed(true);
        }
    }

    private void readScrollPosition(View view) {
        if (view instanceof NestedScrollView scrollView) {
            recordScrollOffset(scrollView, scrollView.getScrollY());
        } else if (view instanceof RecyclerView recyclerView && scrollsVertically(recyclerView)) {
            recordScrollOffset(recyclerView, recyclerView.computeVerticalScrollOffset());
        } else if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                readScrollPosition(group.getChildAt(i));
            }
        }
    }

    private void recordScrollOffset(View view, int offset) {
        Integer previous = navScrollOffsets.put(view, offset);
        if (previous != null) {
            int delta = offset - previous;
            if (delta > NAV_SCROLL_SLOP_PX) {
                navScrollDirection = 1;
            } else if (delta < -NAV_SCROLL_SLOP_PX) {
                navScrollDirection = -1;
            }
        }
        if (offset > NAV_SCROLL_SLOP_PX) {
            navScrollAtTop = false;
        }
    }

    private boolean scrollsVertically(RecyclerView recyclerView) {
        return recyclerView.canScrollVertically(-1) || recyclerView.canScrollVertically(1);
    }

    private void watchNavScrollables(View view) {
        if (view instanceof RecyclerView recyclerView) {
            if (recyclerView.getTag(R.id.nav_scroll_watch) == null) {
                recyclerView.setTag(R.id.nav_scroll_watch, Boolean.TRUE);
                recyclerView.addOnScrollListener(navRecyclerScrollListener);
            }
        } else if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                watchNavScrollables(group.getChildAt(i));
            }
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        View content = findViewById(R.id.main_content_view);
        ViewTreeObserver observer = content.getViewTreeObserver();
        if (observer.isAlive()) {
            observer.addOnScrollChangedListener(navScrollListener);
        }
        EventBus.getDefault().register(this);
        new RatingDialogManager(this).showIfNeeded();
        getOnBackPressedDispatcher().addCallback(this, openDefaultPageBackPressedCallback);
        getOnBackPressedDispatcher().addCallback(this, bottomSheetBackPressedCallback);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handleNavIntent();

        boolean hasBottomNavigation = bottomNavigation != null;
        if (lastTheme != ThemeSwitcher.getNoTitleTheme(this)
                || hasBottomNavigation != UserPreferences.isBottomNavigationEnabled()) {
            restartActivity();
        } else {
            applySplitChromeInsets();
        }
        if (UserPreferences.getHiddenDrawerItems().contains(NavDrawerFragment.getLastNavFragment(this))) {
            loadFragment(UserPreferences.getDefaultPage(), null);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        lastTheme = ThemeSwitcher.getNoTitleTheme(this); // Don't recreate activity when a result is pending
    }

    @Override
    protected void onStop() {
        super.onStop();
        View content = findViewById(R.id.main_content_view);
        ViewTreeObserver observer = content.getViewTreeObserver();
        if (observer.isAlive()) {
            observer.removeOnScrollChangedListener(navScrollListener);
        }
        EventBus.getDefault().unregister(this);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        Glide.get(this).trimMemory(level);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        Glide.get(this).clearMemory();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (drawerToggle != null && drawerToggle.onOptionsItemSelected(item)) { // Tablet layout does not have a drawer
            return true;
        } else if (item.getItemId() == android.R.id.home) {
            if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
                getSupportFragmentManager().popBackStack();
            }
            return true;
        } else {
            return super.onOptionsItemSelected(item);
        }
    }

    /**
     * Home sections open Inbox and Subscriptions on the back stack. Name those entries with the
     * destination tag so the pill follows them, and follows back to the page underneath.
     */
    private void syncBottomNavigationWithBackStack() {
        if (bottomNavigation == null) {
            return;
        }
        FragmentManager fragmentManager = getSupportFragmentManager();
        int count = fragmentManager.getBackStackEntryCount();
        if (count == 0) {
            String root = NavDrawerFragment.getLastNavFragment(this);
            if (ArrayUtils.contains(getResources().getStringArray(R.array.nav_drawer_section_tags), root)) {
                bottomNavigation.updateSelectedItem(root);
            }
            return;
        }
        String name = fragmentManager.getBackStackEntryAt(count - 1).getName();
        if (name != null) {
            bottomNavigation.updateSelectedItem(name);
        }
    }

    private void updateMainBackCallbackEnabledState() {
        String defaultPage = UserPreferences.getDefaultPage();
        boolean shouldEnable = getSupportFragmentManager().getBackStackEntryCount() > 0
                || (!NavDrawerFragment.getLastNavFragment(this).equals(defaultPage)
                        && !UserPreferences.DEFAULT_PAGE_REMEMBER.equals(defaultPage))
                || (UserPreferences.backButtonOpensDrawer() && drawerLayout != null
                        && bottomNavigation == null && !drawerLayout.isDrawerOpen(navDrawer));
        openDefaultPageBackPressedCallback.setEnabled(shouldEnable);
    }

    class OpenDefaultPageBackPressedCallback extends OnBackPressedCallback {
        OpenDefaultPageBackPressedCallback() {
            super(false);
        }

        @Override
        public void handleOnBackPressed() {
            String defaultPage = UserPreferences.getDefaultPage();
            if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
                getSupportFragmentManager().popBackStack();
            } else if (!NavDrawerFragment.getLastNavFragment(MainActivity.this).equals(defaultPage)
                    && !UserPreferences.DEFAULT_PAGE_REMEMBER.equals(defaultPage)) {
                loadFragment(defaultPage, null);
            } else if (UserPreferences.backButtonOpensDrawer() && drawerLayout != null && bottomNavigation == null) {
                drawerLayout.openDrawer(navDrawer);
            } else {
                finish();
            }
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventMainThread(MessageEvent event) {
        Log.d(TAG, "onEvent(" + event + ")");
        Snackbar snackbar;
        if (getBottomSheet().getState() == BottomSheetBehavior.STATE_EXPANDED) {
            snackbar = Snackbar.make(findViewById(android.R.id.content), event.message, Snackbar.LENGTH_LONG);
            anchorSnackbarAbovePlayer(snackbar);
        } else {
            snackbar = Snackbar.make(findViewById(R.id.main_content_view), event.message, Snackbar.LENGTH_LONG);
            anchorSnackbarAbovePlayer(snackbar);
        }
        snackbar.show();

        if (event.action != null) {
            snackbar.setAction(event.actionText, v -> event.action.accept(this));
        }
    }

    private void anchorSnackbarAbovePlayer(Snackbar snackbar) {
        View chrome = findViewById(R.id.split_chrome);
        if (chrome != null && chrome.getVisibility() == View.VISIBLE) {
            snackbar.setAnchorView(chrome);
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onStreamingConfirmation(StreamingConfirmationEvent event) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.stream_label)
                .setMessage(NetworkUtils.isNetworkRestricted() && NetworkUtils.isVpnOverWifi()
                        ? getString(R.string.confirm_mobile_streaming_notification_message)
                                + "\n\n" + getString(R.string.confirm_mobile_download_dialog_message_vpn)
                        : getString(R.string.confirm_mobile_streaming_notification_message))
                .setPositiveButton(R.string.confirm_mobile_streaming_button_once, (dialog, which) ->
                        PlaybackController.bindToMedia3Service(this, MediaController::play))
                .setNegativeButton(R.string.confirm_mobile_streaming_button_always, (dialog, which) -> {
                    UserPreferences.setAllowMobileStreaming(true);
                    PlaybackController.bindToMedia3Service(this, MediaController::play);
                })
                .setNeutralButton(R.string.cancel_label, null)
                .show();
    }

    private void handleNavIntent() {
        Log.d(TAG, "handleNavIntent()");
        Intent intent = getIntent();
        if (intent.hasExtra(MainActivityStarter.EXTRA_EPISODE_ID)) {
            long episodeId = intent.getLongExtra(MainActivityStarter.EXTRA_EPISODE_ID, 0);
            if (episodeId <= 0) {
                return;
            }
            loadChildFragment(ItemPagerFragment.newInstance(episodeId));
            sheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        } else if (intent.hasExtra(MainActivityStarter.EXTRA_FEED_ID)) {
            long feedId = intent.getLongExtra(MainActivityStarter.EXTRA_FEED_ID, 0);
            Bundle args = intent.getBundleExtra(MainActivityStarter.EXTRA_FRAGMENT_ARGS);
            if (feedId > 0) {
                if (intent.getBooleanExtra(MainActivityStarter.EXTRA_CLEAR_BACK_STACK, true)) {
                    loadFeedFragmentById(feedId, args);
                } else {
                    loadChildFragment(FeedItemlistFragment.newInstance(feedId));
                }
            }
            sheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        } else if (intent.hasExtra(MainActivityStarter.EXTRA_FRAGMENT_TAG)) {
            String tag = intent.getStringExtra(MainActivityStarter.EXTRA_FRAGMENT_TAG);
            Bundle args = intent.getBundleExtra(MainActivityStarter.EXTRA_FRAGMENT_ARGS);
            if (tag != null) {
                if (intent.getBooleanExtra(MainActivityStarter.EXTRA_CLEAR_BACK_STACK, true)) {
                    loadFragment(tag, null);
                } else {
                    loadChildFragment(createFragmentInstance(tag, args), TransitionEffect.NONE, tag);
                }
            }
            sheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        } else if (intent.getBooleanExtra(MainActivityStarter.EXTRA_OPEN_PLAYER, false)) {
            sheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            bottomSheetCallback.onSlide(null, 1.0f);
        } else {
            handleDeeplink(intent.getData());
        }

        if (intent.getBooleanExtra(MainActivityStarter.EXTRA_OPEN_DRAWER, false) && drawerLayout != null) {
            drawerLayout.open();
        }
        if (intent.getBooleanExtra(MainActivityStarter.EXTRA_OPEN_DOWNLOAD_LOGS, false)) {
            new DownloadLogFragment().show(getSupportFragmentManager(), DownloadLogFragment.TAG);
        }
        if (intent.getBooleanExtra(EXTRA_REFRESH_ON_START, false)) {
            FeedUpdateManager.getInstance().runOnceOrAsk(this);
        }
        // to avoid handling the intent twice when the configuration changes
        setIntent(new Intent(MainActivity.this, MainActivity.class));
        updateMainBackCallbackEnabledState();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleNavIntent();
    }

    /**
     * Handles the deep link incoming via App Actions.
     * Performs an in-app search or opens the relevant feature of the app
     * depending on the query.
     *
     * @param uri incoming deep link
     */
    private void handleDeeplink(Uri uri) {
        if (uri == null || uri.getPath() == null) {
            return;
        }
        Log.d(TAG, "Handling deeplink: " + uri.toString());
        switch (uri.getPath()) {
            case "/deeplink/search":
                String query = uri.getQueryParameter("query");
                if (query == null) {
                    return;
                }

                this.loadChildFragment(SearchFragment.newInstance(query));
                break;
            case "/deeplink/main":
                String feature = uri.getQueryParameter("page");
                if (feature == null) {
                    return;
                }
                switch (feature) {
                    case "DOWNLOADS":
                        loadFragment(CompletedDownloadsFragment.TAG, null);
                        break;
                    case "HISTORY":
                        loadFragment(PlaybackHistoryFragment.TAG, null);
                        break;
                    case "EPISODES":
                        loadFragment(AllEpisodesFragment.TAG, null);
                        break;
                    case "QUEUE":
                        loadFragment(QueueFragment.TAG, null);
                        break;
                    case "SUBSCRIPTIONS":
                        loadFragment(SubscriptionFragment.TAG, null);
                        break;
                    case "STATISTICS":
                        loadFragment(StatisticsFragment.TAG, null);
                        break;
                    default:
                        EventBus.getDefault().post(new MessageEvent(getString(R.string.app_action_not_found, feature)));
                        return;
                }
                break;
            default:
                break;
        }
    }
  
    //Hardware keyboard support
    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        View currentFocus = getCurrentFocus();
        if (currentFocus instanceof EditText) {
            return super.onKeyUp(keyCode, event);
        }

        AudioManager audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        Integer customKeyCode = null;
        EventBus.getDefault().post(event);

        switch (keyCode) {
            case KeyEvent.KEYCODE_P:
                customKeyCode = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
                break;
            case KeyEvent.KEYCODE_J: //Fallthrough
            case KeyEvent.KEYCODE_A:
            case KeyEvent.KEYCODE_COMMA:
                customKeyCode = KeyEvent.KEYCODE_MEDIA_REWIND;
                break;
            case KeyEvent.KEYCODE_K: //Fallthrough
            case KeyEvent.KEYCODE_D:
            case KeyEvent.KEYCODE_PERIOD:
                customKeyCode = KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
                break;
            case KeyEvent.KEYCODE_PLUS: //Fallthrough
            case KeyEvent.KEYCODE_W:
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
                return true;
            case KeyEvent.KEYCODE_MINUS: //Fallthrough
            case KeyEvent.KEYCODE_S:
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
                return true;
            case KeyEvent.KEYCODE_M:
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI);
                return true;
            default:
                break;
        }

        if (customKeyCode != null) {
            sendBroadcast(MediaButtonStarter.createIntent(this, customKeyCode));
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }
}
