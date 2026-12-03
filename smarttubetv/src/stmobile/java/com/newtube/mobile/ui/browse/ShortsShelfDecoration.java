package com.newtube.mobile.ui.browse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * FLOW's compact Shorts shelf title, drawn as a scrolling decoration above the first row.
 * Keeping it outside the adapter preserves VideoCardAdapter's stable item positions and
 * thumbnail preloading while allowing Shorts cards to share the normal feed.
 */
final class ShortsShelfDecoration extends RecyclerView.ItemDecoration {
    private final int mHeaderHeight;
    private final int mHorizontalInset;
    private final int mCornerRadius;
    private final Paint mBackground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTitle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mDots = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean mVisible;

    ShortsShelfDecoration(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        float scaledDensity = context.getResources().getDisplayMetrics().scaledDensity;
        mHeaderHeight = Math.round(52 * density);
        mHorizontalInset = Math.round(2 * density);
        mCornerRadius = Math.round(16 * density);
        mBackground.setColor(0xFF1F1F1F);
        mTitle.setColor(0xFFFFFFFF);
        mTitle.setTextSize(21 * scaledDensity);
        mTitle.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        mDots.setColor(0xFFF5F5F5);
        mDots.setStrokeWidth(Math.max(1f, density));
    }

    int getHeaderHeight() {
        return mHeaderHeight;
    }

    void setVisible(boolean visible) {
        if (mVisible != visible) {
            mVisible = visible;
        }
    }

    @Override
    public void getItemOffsets(@NonNull Rect outRect, @NonNull View view,
            @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        outRect.set(0, 0, 0, 0);
        if (!mVisible) {
            return;
        }
        int position = parent.getChildAdapterPosition(view);
        RecyclerView.LayoutManager manager = parent.getLayoutManager();
        int columns = manager instanceof GridLayoutManager
                ? ((GridLayoutManager) manager).getSpanCount() : 1;
        // Apply the same top inset to every item in row one, so its two Shorts cards stay aligned.
        if (position >= 0 && position < Math.max(1, columns)
                && parent.getAdapter() instanceof VideoCardAdapter) {
            VideoCardAdapter adapter = (VideoCardAdapter) parent.getAdapter();
            java.util.List<com.liskovsoft.smartyoutubetv2.common.app.models.data.Video> items =
                    adapter.getCurrentList();
            if (position < items.size() && items.get(position) != null
                    && items.get(position).isShorts) {
                outRect.top = mHeaderHeight;
            }
        }
    }

    @Override
    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView parent,
            @NonNull RecyclerView.State state) {
        if (!mVisible || parent.getChildCount() == 0) {
            return;
        }

        View first = null;
        int firstTop = Integer.MAX_VALUE;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (parent.getChildAdapterPosition(child) == 0 && child.getTop() < firstTop) {
                first = child;
                firstTop = child.getTop();
            }
        }
        if (first == null) {
            return; // the shelf header has scrolled offscreen
        }

        float left = parent.getPaddingLeft() + mHorizontalInset;
        float right = parent.getWidth() - parent.getPaddingRight() - mHorizontalInset;
        float bottom = first.getTop();
        float top = bottom - mHeaderHeight;
        canvas.drawRoundRect(new RectF(left, top, right, bottom),
                mCornerRadius, mCornerRadius, mBackground);

        float density = parent.getResources().getDisplayMetrics().density;
        canvas.drawText("Shorts", left + 14 * density,
                bottom - 16 * density, mTitle);

        float dotX = right - 22 * density;
        float dotY = bottom - 25 * density;
        float dotRadius = 1.6f * density;
        canvas.drawCircle(dotX - 6 * density, dotY, dotRadius, mDots);
        canvas.drawCircle(dotX, dotY, dotRadius, mDots);
        canvas.drawCircle(dotX + 6 * density, dotY, dotRadius, mDots);
    }
}
