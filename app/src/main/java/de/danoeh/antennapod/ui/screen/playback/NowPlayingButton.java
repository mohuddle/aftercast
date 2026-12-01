package de.danoeh.antennapod.ui.screen.playback;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import com.google.android.material.imageview.ShapeableImageView;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.playback.BufferUpdateEvent;
import de.danoeh.antennapod.ui.common.ThemeUtils;
import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

/**
 * Circular Now Playing control: episode art, a progress ring, and a play glyph when paused.
 */
public class NowPlayingButton extends FrameLayout {
    public interface Listener {
        void onToggle();

        void onOpen();
    }

    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ringRect = new RectF();
    private final int ringStroke;
    private final int ringInset;
    private final int swipeSlop;
    private final int progressColor;
    private final int trackColor;

    private ShapeableImageView artView;
    private ImageView playView;
    private ProgressBar bufferView;
    private Listener listener;
    private boolean video;
    private boolean showPlay = true;
    private boolean paused = true;
    private boolean buffering;
    private int progress;
    private String title = "";
    private int announcedBucket = -1;
    private boolean announcedShowPlay = true;
    private String announcedTitle = "";
    private float downRawY;
    private boolean swiped;

    public NowPlayingButton(@NonNull Context context) {
        this(context, null);
    }

    public NowPlayingButton(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public NowPlayingButton(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        inflate(context, R.layout.now_playing_button, this);
        artView = findViewById(R.id.nowPlayingArt);
        playView = findViewById(R.id.nowPlayingPlay);
        bufferView = findViewById(R.id.nowPlayingBuffer);
        ringStroke = getResources().getDimensionPixelSize(R.dimen.now_playing_ring_stroke);
        ringInset = getResources().getDimensionPixelSize(R.dimen.now_playing_ring_inset);
        swipeSlop = getResources().getDimensionPixelSize(R.dimen.nav_pill_item_min_size);
        progressColor = ThemeUtils.getColorFromAttr(context, androidx.appcompat.R.attr.colorPrimary);
        int background = ThemeUtils.getColorFromAttr(context, android.R.attr.colorBackground);
        boolean light = Color.luminance(background) > 0.5f;
        trackColor = light ? 0x33000000 : 0x33FFFFFF;
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeCap(Paint.Cap.ROUND);
        ringPaint.setStrokeWidth(ringStroke);

        GradientDrawable surface = new GradientDrawable();
        surface.setShape(GradientDrawable.OVAL);
        surface.setColor(ThemeUtils.getColorFromAttr(context,
                com.google.android.material.R.attr.colorSurfaceContainer));
        if (background == Color.BLACK) {
            int stroke = Math.max(1, (int) (getResources().getDisplayMetrics().density + 0.5f));
            surface.setStroke(stroke, 0x1FFFFFFF);
        }
        setBackground(surface);
        setClipToOutline(true);
        setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        setClickable(true);
        setFocusable(true);
        setOnClickListener(v -> {
            if (listener != null) {
                listener.onToggle();
            }
        });
        setOnLongClickListener(v -> {
            if (listener != null && !video) {
                listener.onOpen();
            }
            return true;
        });
        ViewCompat.addAccessibilityAction(this, context.getString(R.string.open_player_label),
                (view, arguments) -> {
                    if (listener != null && !video) {
                        listener.onOpen();
                        return true;
                    }
                    return false;
                });
        updateDescription(true);
    }

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    public boolean isVideo() {
        return video;
    }

    public void setArtSize(int artPx) {
        resize(artView, artPx);
        resize(playView, artPx);
        int pad = artPx / 4;
        playView.setPadding(pad, pad, pad, pad);
    }

    public void bind(@Nullable String episodeTitle, boolean showPlayIcon, boolean isVideo, int progressPercent) {
        title = episodeTitle == null ? "" : episodeTitle;
        video = isVideo;
        paused = showPlayIcon;
        showPlay = showPlayIcon && !isVideo;
        setProgress(progressPercent);
        updatePlayGlyph(false);
        updateDescription(false);
    }

    public void setProgress(int progressPercent) {
        int next = Math.max(0, Math.min(100, progressPercent));
        if (next == progress) {
            return;
        }
        progress = next;
        invalidate();
        updateDescription(false);
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        super.dispatchDraw(canvas);
        float inset = ringInset + ringStroke / 2f;
        ringRect.set(inset, inset, getWidth() - inset, getHeight() - inset);
        if (ringRect.width() <= 0f) {
            return;
        }
        ringPaint.setColor(trackColor);
        canvas.drawArc(ringRect, 0f, 360f, false, ringPaint);
        if (progress > 0) {
            ringPaint.setColor(progressColor);
            canvas.drawArc(ringRect, -90f, 360f * progress / 100f, false, ringPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downRawY = event.getRawY();
                swiped = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (downRawY - event.getRawY() > swipeSlop) {
                    swiped = true;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
                if (swiped) {
                    swiped = false;
                    setPressed(false);
                    if (listener != null && !video) {
                        listener.onOpen();
                    }
                    return true;
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                swiped = false;
                break;
            default:
                break;
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().register(this);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().unregister(this);
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onBufferUpdate(BufferUpdateEvent event) {
        if (event.hasStarted()) {
            buffering = true;
        } else if (event.hasEnded()) {
            buffering = false;
        }
        updatePlayGlyph(true);
    }

    private void updatePlayGlyph(boolean animate) {
        boolean showGlyph = showPlay && !buffering;
        bufferView.setVisibility(buffering ? VISIBLE : GONE);
        playView.animate().cancel();
        if (showGlyph) {
            playView.setVisibility(VISIBLE);
            if (animate) {
                playView.setAlpha(0f);
                playView.animate().alpha(1f).setDuration(150).start();
            } else {
                playView.setAlpha(1f);
            }
        } else if (playView.getVisibility() == VISIBLE) {
            if (animate) {
                playView.animate().alpha(0f).setDuration(150)
                        .withEndAction(() -> playView.setVisibility(GONE)).start();
            } else {
                playView.setAlpha(0f);
                playView.setVisibility(GONE);
            }
        }
    }

    private void updateDescription(boolean force) {
        int bucket = progress / 10;
        if (!force && bucket == announcedBucket && paused == announcedShowPlay && title.equals(announcedTitle)) {
            return;
        }
        announcedBucket = bucket;
        announcedShowPlay = paused;
        announcedTitle = title;
        String state = getContext().getString(paused
                ? R.string.now_playing_state_paused : R.string.now_playing_state_playing);
        setContentDescription(getContext().getString(
                R.string.now_playing_description, title, state, bucket * 10));
        int actionLabel = video
                ? R.string.open_player_label
                : (paused ? R.string.play_label : R.string.pause_label);
        ViewCompat.replaceAccessibilityAction(this,
                AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                getContext().getString(actionLabel),
                (view, arguments) -> {
                    performClick();
                    return true;
                });
    }

    private static void resize(@Nullable View view, int size) {
        if (view == null) {
            return;
        }
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params != null && (params.width != size || params.height != size)) {
            params.width = size;
            params.height = size;
            view.setLayoutParams(params);
        }
    }
}
