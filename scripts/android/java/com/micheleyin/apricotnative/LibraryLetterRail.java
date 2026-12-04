package com.micheleyin.apricotnative;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Touch-and-drag alphabet index for the library. */
final class LibraryLetterRail extends View {
    interface Listener {
        void onLetterSelected(String letter);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private List<String> letters = new ArrayList<>();
    private Listener listener;
    private int active = -1;

    LibraryLetterRail(Context context, Listener listener) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        this.listener = listener;
        setClickable(true);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    void setLetters(List<String> values) {
        letters = values == null ? new ArrayList<>() : new ArrayList<>(values);
        active = -1;
        setContentDescription("Alphabet navigation, " + String.join(", ", letters));
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = resolveSize(Math.round(26 * density), widthMeasureSpec);
        int height = resolveSize(Math.round(letters.size() * 18 * density), heightMeasureSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (letters.isEmpty()) return;
        paint.setTextSize(10 * density);
        Paint.FontMetrics metrics = paint.getFontMetrics();
        float slotHeight = (float) getHeight() / letters.size();
        float centerX = getWidth() / 2f;
        for (int i = 0; i < letters.size(); i++) {
            paint.setColor(i == active ? PocketUi.accentColor(getContext())
                    : PocketUi.mutedColor(getContext()));
            float centerY = slotHeight * (i + 0.5f);
            canvas.drawText(letters.get(i), centerX,
                    centerY - (metrics.ascent + metrics.descent) / 2f, paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (letters.isEmpty()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                int index = Math.max(0, Math.min(letters.size() - 1,
                        (int) (event.getY() * letters.size() / Math.max(1, getHeight()))));
                if (active != index) {
                    active = index;
                    invalidate();
                    if (listener != null) listener.onLetterSelected(letters.get(index));
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                active = -1;
                invalidate();
                return true;
            default:
                return false;
        }
    }
}
