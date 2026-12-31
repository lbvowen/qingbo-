package com.qingbo.player.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

public class AspectRatioFrameLayout extends FrameLayout {
    private float aspectRatio = 0f;

    public AspectRatioFrameLayout(Context context) {
        super(context);
    }

    public AspectRatioFrameLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public AspectRatioFrameLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setAspectRatio(float ratio) {
        if (ratio < 0.1f) {
            ratio = 0f;
        }
        if (Math.abs(aspectRatio - ratio) > 0.0005f) {
            aspectRatio = ratio;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int width = right - left;
        int height = bottom - top;
        View child = getChildCount() > 0 ? getChildAt(0) : null;
        if (child == null) {
            return;
        }
        if (aspectRatio <= 0f || width == 0 || height == 0) {
            child.layout(0, 0, width, height);
            return;
        }
        int childWidth;
        int childHeight;
        if ((float) width / (float) height > aspectRatio) {
            childHeight = height;
            childWidth = (int) (height * aspectRatio + 0.5f);
        } else {
            childWidth = width;
            childHeight = (int) (width / aspectRatio + 0.5f);
        }
        int childLeft = (width - childWidth) / 2;
        int childTop = (height - childHeight) / 2;
        child.layout(childLeft, childTop, childLeft + childWidth, childTop + childHeight);
    }
}
