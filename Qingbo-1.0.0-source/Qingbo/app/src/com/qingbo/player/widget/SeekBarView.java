package com.qingbo.player.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

public class SeekBarView extends View {
    public interface OnSeekListener {
        void onSeekStart();

        void onSeekChanged(float progress);

        void onSeekFinished(float progress);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float progress = 0f;
    private boolean dragging = false;
    private OnSeekListener listener;
    private float trackHeight;
    private float thumbRadius;

    public SeekBarView(Context context) {
        super(context);
        init(context);
    }

    public SeekBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public SeekBarView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        trackHeight = 3f * density;
        thumbRadius = 6f * density;
        setFocusable(true);
        setClickable(true);
    }

    public void setOnSeekListener(OnSeekListener listener) {
        this.listener = listener;
    }

    public void setSeekProgress(float value) {
        if (dragging) {
            return;
        }
        progress = clamp(value);
        invalidate();
    }

    public boolean isDragging() {
        return dragging;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int defaultHeight = (int) (30f * getResources().getDisplayMetrics().density + 0.5f);
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = resolveSize(defaultHeight, heightMeasureSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0) {
            return;
        }
        float centerY = height / 2f;
        float left = thumbRadius;
        float right = width - thumbRadius;
        if (right <= left) {
            return;
        }
        float top = centerY - trackHeight / 2f;
        float bottom = centerY + trackHeight / 2f;
        float radius = trackHeight / 2f;
        paint.setColor(0x33FFFFFF);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
        float thumbX = left + (right - left) * progress;
        if (thumbX > left) {
            paint.setColor(0xFFFB7299);
            canvas.drawRoundRect(left, top, thumbX, bottom, radius, radius, paint);
        }
        paint.setColor(0xFFFFFFFF);
        float drawRadius = dragging ? thumbRadius + 1.5f : thumbRadius;
        canvas.drawCircle(thumbX, centerY, drawRadius, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return super.onTouchEvent(event);
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                updateFromTouch(event.getX());
                if (listener != null) {
                    listener.onSeekStart();
                    listener.onSeekChanged(progress);
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    updateFromTouch(event.getX());
                    if (listener != null) {
                        listener.onSeekChanged(progress);
                    }
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    updateFromTouch(event.getX());
                    if (listener != null) {
                        listener.onSeekChanged(progress);
                    }
                    dragging = false;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    if (listener != null) {
                        listener.onSeekFinished(progress);
                    }
                    invalidate();
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    if (listener != null) {
                        listener.onSeekFinished(progress);
                    }
                    invalidate();
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void updateFromTouch(float x) {
        float left = thumbRadius;
        float right = getWidth() - thumbRadius;
        if (right <= left) {
            progress = 0f;
            return;
        }
        progress = clamp((x - left) / (right - left));
    }

    private float clamp(float value) {
        if (value < 0f) {
            return 0f;
        }
        if (value > 1f) {
            return 1f;
        }
        return value;
    }
}
