package com.micheleyin.apricotnative;

import android.content.Context;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;

/** Materializes library rows near the viewport while retaining lightweight row slots. */
final class LazyLibraryGrid {
    interface CellFactory {
        View create(int index);
    }

    private final Context context;
    private final ScrollView viewport;
    private final LinearLayout container;
    private final int itemCount;
    private final int columns;
    private final int cellGap;
    private final int rowGap;
    private final int estimatedRowHeight;
    private final CellFactory cellFactory;
    private final List<Row> rows = new ArrayList<>();
    private final ViewTreeObserver.OnPreDrawListener preDrawListener =
            this::prepareViewportRows;
    private boolean stopped;

    LazyLibraryGrid(Context context, ScrollView viewport, LinearLayout container,
            int itemCount, int columns, int cellGap, int rowGap, int estimatedRowHeight,
            int selectedIndex, CellFactory cellFactory) {
        this.context = context;
        this.viewport = viewport;
        this.container = container;
        this.itemCount = Math.max(0, itemCount);
        this.columns = Math.max(1, columns);
        this.cellGap = Math.max(0, cellGap);
        this.rowGap = Math.max(0, rowGap);
        this.estimatedRowHeight = Math.max(1, estimatedRowHeight);
        this.cellFactory = cellFactory;

        int rowCount = (this.itemCount + this.columns - 1) / this.columns;
        Row reference = null;
        for (int i = 0; i < rowCount; i++) {
            Row row = new Row(context, reference);
            if (reference == null) reference = row;
            rows.add(row);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = this.rowGap;
            container.addView(row, params);
        }

        if (!rows.isEmpty()) {
            materialize(rows.get(0));
            int visibleHeight = viewport.getHeight();
            if (visibleHeight <= 0) {
                visibleHeight = context.getResources().getDisplayMetrics().heightPixels;
            }
            int initialRows = Math.max(3, visibleHeight / this.estimatedRowHeight + 2);
            for (int i = 1; i < Math.min(rows.size(), initialRows); i++) {
                materialize(rows.get(i));
            }
            if (selectedIndex >= 0 && selectedIndex < this.itemCount) {
                Row selected = rows.get(selectedIndex / this.columns);
                selected.forceVisible = true;
                materialize(selected);
            }
        }
        viewport.getViewTreeObserver().addOnPreDrawListener(preDrawListener);
    }

    void showCell(int index) {
        if (stopped || index < 0 || index >= itemCount) return;
        Row row = rows.get(index / columns);
        row.forceVisible = true;
        materialize(row);
        row.setVisibility(View.VISIBLE);
    }

    void stop() {
        if (stopped) return;
        stopped = true;
        ViewTreeObserver observer = viewport.getViewTreeObserver();
        if (observer.isAlive()) observer.removeOnPreDrawListener(preDrawListener);
    }

    private void materialize(Row row) {
        if (row.materialized) return;
        row.removeAllViews();
        int firstIndex = row.index * columns;
        int end = Math.min(itemCount, firstIndex + columns);
        for (int index = firstIndex; index < end; index++) {
            View cell = cellFactory.create(index);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (index - firstIndex < columns - 1) params.rightMargin = cellGap;
            row.addView(cell, params);
        }
        for (int i = end - firstIndex; i < columns; i++) {
            View spacer = new View(context);
            spacer.setFocusable(false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < columns - 1) params.rightMargin = cellGap;
            row.addView(spacer, params);
        }
        row.materialized = true;
        row.requestLayout();
    }

    private boolean prepareViewportRows() {
        if (stopped || viewport.getHeight() == 0) return true;
        Rect bounds = new Rect();
        int buffer = viewport.getHeight();
        int scrollAdjustment = 0;
        for (Row row : rows) {
            if (row.adjustAfterBuild && row.materialized) {
                int difference = row.getHeight() - row.heightBeforeBuild;
                scrollAdjustment += difference;
                row.adjustAfterBuild = false;
            }
        }
        if (scrollAdjustment != 0) {
            viewport.scrollBy(0, scrollAdjustment);
            return false;
        }

        boolean layoutChanged = false;
        for (Row row : rows) {
            viewport.offsetDescendantRectToMyCoords(row, bounds);
            boolean near = bounds.bottom > -buffer
                    && bounds.top < viewport.getHeight() + buffer;
            if (near && !row.materialized) {
                if (bounds.bottom <= 0) {
                    row.heightBeforeBuild = row.getHeight();
                    row.adjustAfterBuild = row.heightBeforeBuild > 0;
                }
                materialize(row);
                layoutChanged = true;
            }
            boolean visible = near || row.forceVisible;
            int visibility = visible ? View.VISIBLE : View.INVISIBLE;
            if (row.getVisibility() != visibility) {
                row.setVisibility(visibility);
                layoutChanged = true;
            }
            if (near) row.forceVisible = false;
        }
        return !layoutChanged;
    }

    private final class Row extends LinearLayout {
        final int index;
        final Row reference;
        boolean materialized;
        boolean forceVisible;
        boolean adjustAfterBuild;
        int heightBeforeBuild;

        Row(Context context, Row reference) {
            super(context);
            this.index = rows.size();
            this.reference = reference;
            setOrientation(LinearLayout.HORIZONTAL);
            setGravity(Gravity.TOP);
            setFocusable(false);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (!materialized && reference != null
                    && reference.getMeasuredHeight() > 0) {
                int width = resolveSize(MeasureSpec.getSize(widthMeasureSpec), widthMeasureSpec);
                int height = resolveSize(reference.getMeasuredHeight(), heightMeasureSpec);
                setMeasuredDimension(width, height);
                return;
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }
}
