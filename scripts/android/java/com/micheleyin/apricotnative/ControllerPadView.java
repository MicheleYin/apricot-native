package com.micheleyin.apricotnative;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathEffect;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.View;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class ControllerPadView extends View {
    private static final long PRESS_PULSE_MS = 760L;
    private static final Map<String, Prep> PREPS = new HashMap<>();
    private static PadArt art;
    private static String artError;

    private final PadArt.Live live = new PadArt.Live();
    private final Set<String> activeNames = new HashSet<>();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final float[] matrixValues = new float[9];
    private final int theme;
    private final int[] palette;
    private String kind = "generic";
    private String labelSet = "nintendo";
    private String[] labels;
    private PadArt.Kind artKind;
    private Prep prep;
    private final float tilt = 10f;
    private float shown = 10f;
    private long pulseUntil;
    private long lastFrame;

    ControllerPadView(Context context) {
        super(context);
        loadArt(context);
        int ground = PocketUi.col(context, ThemeIds.Role.BG);
        theme = PadArt.night(ground) ? 0 : 1;
        if (art != null) {
            palette = art.palette(theme == 0,
                    PocketUi.col(context, ThemeIds.Role.BANANA),
                    PocketUi.col(context, ThemeIds.Role.BANANA_DEEP),
                    PocketUi.col(context, ThemeIds.Role.ON_BANANA));
            selectArt();
        } else {
            palette = null;
            setContentDescription("Controller artwork could not be loaded: " + artError);
        }
        fill.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    void setDevice(InputDevice device) {
        String name = device == null ? "" : device.getName().toLowerCase(Locale.ROOT);
        int vendor = device == null ? 0 : device.getVendorId();
        kind = ControllerDiagnosticsModel.controllerArtKind(name, vendor);
        if (kind.equals("generic") && device != null && !device.isExternal()
                && Build.MODEL.toLowerCase(Locale.ROOT).contains("thor")) {
            kind = "thor";
        }
        labelSet = ControllerDiagnosticsModel.controllerArtLabels(kind);
        selectArt();
        Arrays.fill(live.on, false);
        activeNames.clear();
        live.lx = live.ly = live.rx = live.ry = live.lt = live.rt = 0f;
        live.pulse(null);
        invalidate();
    }

    void setState(Set<String> pressed, float leftX, float leftY, float rightX, float rightY,
            float leftTrigger, float rightTrigger) {
        Arrays.fill(live.on, false);
        for (String name : pressed) {
            String part = ControllerDiagnosticsModel.controllerArtPart(name, kind);
            if (part != null) {
                int index = PadArt.part(part);
                if (index >= 0 && index < live.on.length) live.on[index] = true;
                if (!activeNames.contains(name)) {
                    live.pulse(part);
                    pulseUntil = SystemClock.uptimeMillis() + PRESS_PULSE_MS;
                }
            }
        }
        activeNames.clear();
        activeNames.addAll(pressed);
        live.lx = leftX;
        live.ly = leftY;
        live.rx = rightX;
        live.ry = rightY;
        live.lt = leftTrigger;
        live.rt = rightTrigger;
        invalidate();
    }

    private void selectArt() {
        if (art == null) return;
        prep = prepared(kind, theme);
        artKind = art.kinds.get(kind);
        labels = art.labels.get(labelSet);
        setContentDescription("Peanuts controller illustration for " + kind
                + " with live button, stick, and trigger feedback");
    }

    private static void loadArt(Context context) {
        if (art != null || artError != null) return;
        try (Reader reader = new InputStreamReader(
                context.getAssets().open("controller-art.txt"), StandardCharsets.UTF_8)) {
            art = PadArt.read(reader).ready();
        } catch (IOException | RuntimeException error) {
            artError = error.getMessage() == null ? error.getClass().getSimpleName()
                    : error.getMessage();
            Log.e("ControllerPadView", "Unable to load controller-art.txt", error);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (art == null || prep == null || artKind == null) {
            text.setColor(PocketUi.textColor(getContext()));
            text.setTextSize(13f * getResources().getDisplayMetrics().density);
            canvas.drawText("Controller artwork unavailable", getWidth() / 2f,
                    getHeight() / 2f, text);
            return;
        }

        long now = SystemClock.uptimeMillis();
        boolean again = false;
        if (live.pulsing() && now < pulseUntil) {
            float phase = (now % 760L) / 760f;
            live.wave = 0.2f + 0.8f * (1f - Math.abs(2f * phase - 1f));
            again = true;
        } else if (live.pulsing()) {
            live.pulse(null);
        }

        float target = live.shoulder() ? PadArt.SHOULDER_TILT : tilt;
        if (shown != target) {
            float elapsed = now - lastFrame > 100L ? 16f : now - lastFrame;
            shown += (target - shown) * (float) (1d - Math.pow(0.75d, elapsed / 33.3d));
            if (Math.abs(shown - target) < 0.05f) shown = target;
            else again = true;
        }
        lastFrame = now;
        live.lidO = clamp(1f - shown / 6f, 0f, 1f);
        live.sink = PadArt.sink(artKind, shown);
        float scale = Math.min(getWidth() / PadArt.W, getHeight() / PadArt.H);
        canvas.save();
        canvas.translate((getWidth() - PadArt.W * scale) / 2f,
                (getHeight() - PadArt.H * scale) / 2f);
        canvas.scale(scale, scale);
        fill.setShader(null);
        fill.setColor(palette[art.floorKey()]);
        float floorY = PadArt.floorY(artKind, shown);
        float floorRadius = PadArt.floorRx(shown);
        canvas.drawOval(PadArt.W / 2f - floorRadius, floorY - 8f,
                PadArt.W / 2f + floorRadius, floorY + 8f, fill);
        for (int planeIndex = 0; planeIndex < artKind.planes.size(); planeIndex++) {
            PadArt.Plane plane = artKind.planes.get(planeIndex);
            float alpha = plane.type == PadArt.LID ? live.lidO : 1f;
            if (alpha <= 0f) continue;
            PadArt.matrix(artKind, plane, shown, matrixValues);
            matrix.setValues(matrixValues);
            canvas.save();
            canvas.concat(matrix);
            for (int itemIndex = 0; itemIndex < plane.items.size(); itemIndex++) {
                drawItem(canvas, plane, prep, planeIndex, itemIndex, alpha);
            }
            canvas.restore();
        }
        canvas.restore();
        if (again) postInvalidateOnAnimation();
    }

    private void drawItem(Canvas canvas, PadArt.Plane plane, Prep prepared, int planeIndex,
            int itemIndex, float planeAlpha) {
        PadArt.Item item = plane.items.get(itemIndex);
        float alpha = item.alpha * planeAlpha;
        for (int operation : item.ops) alpha *= live.num(operation, artKind);
        if (alpha < 0.004f) return;
        int saves = 0;
        if (item.mvx != 0 || item.mvy != 0) {
            canvas.save();
            saves++;
            canvas.translate(item.mvx == 0 ? 0f : live.num(item.mvx, artKind),
                    item.mvy == 0 ? 0f : live.num(item.mvy, artKind));
        }
        if (item.cr != null) {
            float x = coordinate(item, 0);
            float y = coordinate(item, 1);
            float width = coordinate(item, 2);
            float height = coordinate(item, 3);
            if (width <= 0f || height <= 0f) {
                restore(canvas, saves);
                return;
            }
            canvas.save();
            saves++;
            canvas.clipRect(x, y, x + width, y + height);
        }
        if (item.text) {
            String label = labels == null || item.label < 0 ? null : labels[item.label];
            if (label != null && !label.isEmpty()) {
                text.setTextSize(item.size);
                setColour(text, item.fillKind, item.fill, null, null, alpha);
                canvas.drawText(label, item.x,
                        item.yRef == 0 ? item.y : live.num(item.yRef, artKind), text);
            }
        } else {
            Path path = prepared.paths[planeIndex][itemIndex];
            if (item.fillKind != PadArt.NONE) {
                setColour(fill, item.fillKind, item.fill, prepared.fill[planeIndex][itemIndex],
                        prepared.unlit[planeIndex][itemIndex], alpha);
                canvas.drawPath(path, fill);
            }
            if (item.strokeKind != PadArt.NONE) {
                line.setStrokeWidth(item.width);
                line.setStrokeJoin(item.join == 'r' ? Paint.Join.ROUND
                        : item.join == 'b' ? Paint.Join.BEVEL : Paint.Join.MITER);
                line.setStrokeCap(item.cap == 'r' ? Paint.Cap.ROUND
                        : item.cap == 's' ? Paint.Cap.SQUARE : Paint.Cap.BUTT);
                line.setPathEffect(prepared.dash[planeIndex][itemIndex]);
                setColour(line, item.strokeKind, item.stroke,
                        prepared.stroke[planeIndex][itemIndex], null, alpha);
                canvas.drawPath(path, line);
            }
        }
        restore(canvas, saves);
    }

    private float coordinate(PadArt.Item item, int index) {
        return item.crRef[index] == 0 ? item.cr[index] : live.num(item.crRef[index], artKind);
    }

    private void setColour(Paint paint, int type, int value, Shader gradient, Shader unlit,
            float alpha) {
        int color;
        Shader shader = null;
        switch (type) {
            case PadArt.COLOUR:
                color = palette[value];
                break;
            case PadArt.ARGB:
                color = value;
                break;
            case PadArt.GRADIENT:
                color = Color.BLACK;
                shader = gradient;
                break;
            default:
                int key = live.paint(value, artKind, art);
                if (key == PadArt.UNLIT && unlit != null) {
                    color = Color.BLACK;
                    shader = unlit;
                } else {
                    color = palette[key == PadArt.UNLIT ? 0 : key];
                }
                break;
        }
        paint.setShader(shader);
        paint.setColor(color);
        paint.setAlpha(Math.round(Color.alpha(color) * alpha));
    }

    private static void restore(Canvas canvas, int saves) {
        for (int i = 0; i < saves; i++) canvas.restore();
    }

    private static Prep prepared(String name, int theme) {
        String key = name + theme;
        Prep prepared = PREPS.get(key);
        PadArt.Kind kind = art.kinds.get(name);
        if (prepared == null && kind != null) {
            prepared = new Prep(kind, theme);
            PREPS.put(key, prepared);
        }
        return prepared;
    }

    private static float clamp(float value, float minimum, float maximum) {
        if (Float.isNaN(value)) return minimum;
        if (value < minimum) return minimum;
        if (value > maximum) return maximum;
        return value;
    }

    private static final class Prep {
        final Path[][] paths;
        final Shader[][] fill;
        final Shader[][] stroke;
        final Shader[][] unlit;
        final PathEffect[][] dash;

        Prep(PadArt.Kind kind, int theme) {
            int planeCount = kind.planes.size();
            paths = new Path[planeCount][];
            fill = new Shader[planeCount][];
            stroke = new Shader[planeCount][];
            unlit = new Shader[planeCount][];
            dash = new PathEffect[planeCount][];
            for (int planeIndex = 0; planeIndex < planeCount; planeIndex++) {
                PadArt.Plane plane = kind.planes.get(planeIndex);
                int itemCount = plane.items.size();
                paths[planeIndex] = new Path[itemCount];
                fill[planeIndex] = new Shader[itemCount];
                stroke[planeIndex] = new Shader[itemCount];
                unlit[planeIndex] = new Shader[itemCount];
                dash[planeIndex] = new PathEffect[itemCount];
                for (int itemIndex = 0; itemIndex < itemCount; itemIndex++) {
                    PadArt.Item item = plane.items.get(itemIndex);
                    if (item.text) continue;
                    paths[planeIndex][itemIndex] = path(item);
                    if (item.fillKind == PadArt.GRADIENT) {
                        fill[planeIndex][itemIndex] =
                                shader(art.gradients.get(item.fill), item.bb, theme);
                    }
                    if (item.strokeKind == PadArt.GRADIENT) {
                        stroke[planeIndex][itemIndex] =
                                shader(art.gradients.get(item.stroke), item.bb, theme);
                    }
                    int gradient = item.fillKind == PadArt.LIVE
                            ? art.unlitGradient(item.fill, kind) : -1;
                    if (gradient >= 0) {
                        unlit[planeIndex][itemIndex] =
                                shader(art.gradients.get(gradient), item.bb, theme);
                    }
                    if (item.dash != null) {
                        dash[planeIndex][itemIndex] = new DashPathEffect(item.dash, 0f);
                    }
                }
            }
        }
    }

    private static Path path(PadArt.Item item) {
        Path path = new Path();
        float[] points = item.pts;
        int point = 0;
        for (byte verb : item.verbs) {
            switch (verb) {
                case 'M':
                    path.moveTo(points[point], points[point + 1]);
                    point += 2;
                    break;
                case 'L':
                    path.lineTo(points[point], points[point + 1]);
                    point += 2;
                    break;
                case 'C':
                    path.cubicTo(points[point], points[point + 1], points[point + 2],
                            points[point + 3], points[point + 4], points[point + 5]);
                    point += 6;
                    break;
                default:
                    path.close();
                    break;
            }
        }
        return path;
    }

    private static Shader shader(PadArt.Gradient gradient, float[] bounds, int theme) {
        int[] colors = new int[gradient.keys.length];
        for (int i = 0; i < colors.length; i++) {
            int color = art.colours[theme][gradient.keys[i]];
            colors[i] = (color & 0x00FFFFFF)
                    | Math.round(Color.alpha(color) * gradient.alphas[i]) << 24;
        }
        float x = bounds[0];
        float y = bounds[1];
        float width = Math.max(bounds[2], 0.01f);
        float height = Math.max(bounds[3], 0.01f);
        if (!gradient.radial) {
            return new LinearGradient(x + gradient.geo[0] * width,
                    y + gradient.geo[1] * height, x + gradient.geo[2] * width,
                    y + gradient.geo[3] * height, colors, gradient.offsets,
                    Shader.TileMode.CLAMP);
        }
        float centerX = x + gradient.geo[0] * width;
        float centerY = y + gradient.geo[1] * height;
        RadialGradient radial = new RadialGradient(centerX, centerY,
                gradient.geo[2] * width, colors, gradient.offsets, Shader.TileMode.CLAMP);
        if (height != width) {
            Matrix transform = new Matrix();
            transform.setScale(1f, height / width, centerX, centerY);
            radial.setLocalMatrix(transform);
        }
        return radial;
    }
}
