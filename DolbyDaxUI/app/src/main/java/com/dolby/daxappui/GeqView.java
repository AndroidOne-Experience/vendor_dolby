package com.dolby.daxappui;

import com.dolby.dax.SpatialAudioProfile;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import java.math.BigDecimal;
import java.math.RoundingMode;

public class GeqView extends View {
    private static final String PREFS_NAME = "dax_settings";
    private static final String PREF_EQ_GRAPH_LOCKED = "eq_graph_locked"; // Legacy global key.
    private static final String PREF_EQ_GRAPH_LOCKED_PROFILE = "eq_graph_locked_profile_";
    private static final String[] FREQ_LABELS = {
            "32", "64", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"
    };

    private int mInteractionProfile = 0;
    private DAXConfiguration mConfiguration;
    private Context mContext;
    private float mCurrentYPosition;
    private float mDragGain;
    private IDsFragObserver mFObserver;
    private float[] mGeqData;
    public int mSelectedBar;
    private int[] mUserGain;
    private boolean mGestureChanged;

    private Paint mTrackPaint;
    private Paint mActivePaint;
    private Paint mGridPaint;
    private Paint mZeroLinePaint;
    private Paint mCurvePaint;
    private Paint mCurveFillPaint;
    private Paint mCutoutPaint;
    private Paint mHaloPaint;
    private Paint mFreqLabelPaint;
    private Paint mPillTextPaint;
    private Paint mValueBgPaint;
    private Paint mValueStrokePaint;
    private Paint mValueTextPaint;
    private Paint mTooltipBgPaint;
    private Paint mTooltipStrokePaint;
    private Paint mTooltipTextPaint;
    private Path mCurvePath;
    private Path mFillPath;
    private final RectF mTempRect = new RectF();

    private void init() {
        setClickable(true);
        setFocusable(true);
        float density = getResources().getDisplayMetrics().density;

        mTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mGridPaint.setStrokeWidth(density);

        mZeroLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mZeroLinePaint.setStyle(Paint.Style.STROKE);
        mZeroLinePaint.setStrokeWidth(1.2f * density);
        mZeroLinePaint.setPathEffect(new DashPathEffect(new float[]{4.0f * density, 4.0f * density}, 0.0f));

        mCurvePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mCurvePaint.setStyle(Paint.Style.STROKE);
        mCurvePaint.setStrokeWidth(2.8f * density);
        mCurvePaint.setStrokeCap(Paint.Cap.ROUND);
        mCurvePaint.setStrokeJoin(Paint.Join.ROUND);

        mCurveFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mCurveFillPaint.setStyle(Paint.Style.FILL);

        mCutoutPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        mFreqLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mFreqLabelPaint.setTextAlign(Paint.Align.CENTER);
        mFreqLabelPaint.setTextSize(9.5f * density);

        mPillTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mPillTextPaint.setTextSize(9.5f * density);
        mPillTextPaint.setTypeface(Typeface.DEFAULT_BOLD);
        mPillTextPaint.setTextAlign(Paint.Align.CENTER);

        mValueBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mValueStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mValueStrokePaint.setStyle(Paint.Style.STROKE);
        mValueStrokePaint.setStrokeWidth(0.8f * density);

        mValueTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mValueTextPaint.setTextAlign(Paint.Align.CENTER);
        mValueTextPaint.setTypeface(Typeface.DEFAULT_BOLD);
        mValueTextPaint.setTextSize(8.5f * density);

        mTooltipBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mTooltipStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mTooltipStrokePaint.setStyle(Paint.Style.STROKE);
        mTooltipStrokePaint.setStrokeWidth(1.0f * density);

        mTooltipTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mTooltipTextPaint.setTextAlign(Paint.Align.CENTER);
        mTooltipTextPaint.setTextSize(10.5f * density);
        mTooltipTextPaint.setTypeface(Typeface.DEFAULT_BOLD);

        mCurvePath = new Path();
        mFillPath = new Path();

        updateThisData(this.mGeqData);
    }

    private void updateUserGain() {
        if (this.mConfiguration == null) {
            return;
        }
        float gain = GeqScale.clamp(mGeqData[mSelectedBar],
                mConfiguration.getMinEditGain(), mConfiguration.getMaxEditGain());
        mGeqData[mSelectedBar] = GeqScale.fromUnits(GeqScale.toUnits(gain));
        if (this.mSelectedBar == 0) {
            this.mUserGain[this.mSelectedBar] = (int) (this.mGeqData[this.mSelectedBar] * 16.0f);
            this.mUserGain[this.mSelectedBar + 1] = (int) (((this.mGeqData[this.mSelectedBar] + this.mGeqData[this.mSelectedBar + 1]) / 2.0f) * 16.0f);
        } else if (this.mSelectedBar == 9) {
            this.mUserGain[(this.mSelectedBar * 2) - 1] = (int) (((this.mGeqData[this.mSelectedBar - 1] + this.mGeqData[this.mSelectedBar]) / 2.0f) * 16.0f);
            this.mUserGain[this.mSelectedBar * 2] = (int) (this.mGeqData[this.mSelectedBar] * 16.0f);
            this.mUserGain[(this.mSelectedBar * 2) + 1] = (int) (this.mGeqData[this.mSelectedBar] * 16.0f);
        } else {
            this.mUserGain[(this.mSelectedBar * 2) - 1] = (int) (((this.mGeqData[this.mSelectedBar - 1] + this.mGeqData[this.mSelectedBar]) / 2.0f) * 16.0f);
            this.mUserGain[this.mSelectedBar * 2] = (int) (this.mGeqData[this.mSelectedBar] * 16.0f);
            this.mUserGain[(this.mSelectedBar * 2) + 1] = (int) (((this.mGeqData[this.mSelectedBar] + this.mGeqData[this.mSelectedBar + 1]) / 2.0f) * 16.0f);
        }
        DsClientSettings.INSTANCE.setGraphicEqualizerBandGains(this.mFObserver, this.mUserGain);
    }

    public GeqView(Context context) {
        super(context);
        this.mGeqData = new float[]{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
        this.mUserGain = new int[20];
        this.mSelectedBar = -1;
        init();
        try {
            this.mFObserver = (IDsFragObserver) context;
            this.mContext = context;
            this.mConfiguration = DAXConfiguration.getInstance(this.mContext.getApplicationContext());
        } catch (ClassCastException e) {
            throw new ClassCastException(context.toString() + " must implement IDsFragObserver");
        }
    }

    public GeqView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.mGeqData = new float[]{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
        this.mUserGain = new int[20];
        this.mSelectedBar = -1;
        init();
        try {
            this.mFObserver = (IDsFragObserver) context;
            this.mContext = context;
            this.mConfiguration = DAXConfiguration.getInstance(this.mContext.getApplicationContext());
        } catch (ClassCastException e) {
            throw new ClassCastException(context.toString() + " must implement IDsFragObserver");
        }
    }

    public void updateThisData(float[] fArr) {
        this.mGeqData = fArr;
        postInvalidate();
    }

    private float getEffectiveWidth() {
        if (getResources().getBoolean(R.bool.tabletLayout)) {
            return Math.max(0.0f, getWidth() - getResources().getDimensionPixelSize(R.dimen.geq_bar_end_padding));
        }
        return getWidth();
    }

    private float getTrackTop() {
        float density = getResources().getDisplayMetrics().density;
        return getResources().getDimensionPixelSize(R.dimen.geq_border_vertical_margin) + (6.0f * density);
    }

    private float getBottomReserved() {
        return 22.0f * getResources().getDisplayMetrics().density;
    }

    private float getTrackHeight() {
        return Math.max(0.0f, getHeight() - getTrackTop() - getBottomReserved());
    }

    float getFirstBarLeft() {
        float density = getResources().getDisplayMetrics().density;
        float width = getEffectiveWidth();
        float startX = 6.0f * density;
        float endX = Math.max(startX, width - (6.0f * density));
        float colStep = (endX - startX) / this.mGeqData.length;
        return startX + (colStep * 0.16f);
    }

    float getGainY(float gain) {
        return GeqScale.gainToY(gain, getTrackTop(), getTrackHeight(),
                mConfiguration.getMinEditGain(), mConfiguration.getMaxEditGain());
    }

    private int findBand(float x) {
        float density = getResources().getDisplayMetrics().density;
        float width = getEffectiveWidth();
        float startX = 6.0f * density;
        float endX = Math.max(startX, width - (6.0f * density));
        if (endX <= startX || x < 0.0f || x > width) {
            return -1;
        }
        float colStep = (endX - startX) / this.mGeqData.length;
        int band = (int) ((x - startX) / colStep);
        if (band < 0) {
            band = 0;
        } else if (band >= this.mGeqData.length) {
            band = this.mGeqData.length - 1;
        }
        return band;
    }

    public void setInteractionProfile(int profile) {
        if (SpatialAudioProfile.isVisible(profile)) {
            mInteractionProfile = profile;
        }
        if (isInteractionLocked()) {
            mSelectedBar = -1;
        }
        invalidate();
    }

    private String getInteractionLockKey() {
        return PREF_EQ_GRAPH_LOCKED_PROFILE + mInteractionProfile;
    }

    public boolean isInteractionLocked() {
        return getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(getInteractionLockKey(), false);
    }

    public void setInteractionLocked(boolean locked) {
        getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(getInteractionLockKey(), locked)
                .apply();
        if (locked) {
            mSelectedBar = -1;
        }
        invalidate();
    }

    public static void clearAllInteractionLocks(Context context) {
        android.content.SharedPreferences.Editor editor = context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(PREF_EQ_GRAPH_LOCKED);
        for (int profile = 0; profile < SpatialAudioProfile.count(); profile++) {
            editor.remove(PREF_EQ_GRAPH_LOCKED_PROFILE + profile);
        }
        editor.apply();
    }

    public int getEqStyle() {
        Context ctx = this.mContext != null ? this.mContext : getContext();
        if (ctx == null) {
            return DAXApplication.DEFAULT_EQ_STYLE;
        }
        int style = ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .getInt(DAXApplication.APPEARANCE_EQ_STYLE, DAXApplication.DEFAULT_EQ_STYLE);
        if (style == DAXApplication.EQ_STYLE_SPLINE_CURVE
                || style == DAXApplication.EQ_STYLE_PILL_SLIDERS
                || style == DAXApplication.EQ_STYLE_CAPSULE_BARS) {
            return style;
        }
        return DAXApplication.DEFAULT_EQ_STYLE;
    }

    public boolean isShowGainValues() {
        Context ctx = this.mContext != null ? this.mContext : getContext();
        if (ctx == null) {
            return false;
        }
        return ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .getBoolean(DAXApplication.APPEARANCE_SHOW_EQ_VALUES, false);
    }

    public void setShowGainValues(boolean show) {
        Context ctx = this.mContext != null ? this.mContext : getContext();
        if (ctx == null) {
            return;
        }
        ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(DAXApplication.APPEARANCE_SHOW_EQ_VALUES, show)
                .apply();
        invalidate();
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private static boolean isDarkColor(int color) {
        double luminance = (0.299 * Color.red(color))
                + (0.587 * Color.green(color))
                + (0.114 * Color.blue(color));
        return luminance < 128.0;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (isInteractionLocked()) return false;
        if (!isEnabled() || mConfiguration == null || getTrackHeight() <= 0) return false;
        float y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mSelectedBar = findBand(event.getX());
                if (mSelectedBar == -1) return false;
                mGestureChanged = false;
                mDragGain = mGeqData[mSelectedBar];
                mCurrentYPosition = y;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (mSelectedBar == -1) return false;
                // Keep the unrounded drag value so slow sub-unit movements accumulate.
                mDragGain = GeqScale.dragGain(mDragGain, mCurrentYPosition - y,
                        getTrackHeight(), mConfiguration.getMinEditGain(),
                        mConfiguration.getMaxEditGain());
                mCurrentYPosition = y;
                mGeqData[mSelectedBar] = mDragGain;
                updateUserGain();
                mGestureChanged = true;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                // MOVE already sent the displayed native gain; releasing must not snap it.
                mSelectedBar = -1;
                if (mGestureChanged && mFObserver != null) {
                    mFObserver.profileModificationChanged(mInteractionProfile);
                }
                mGestureChanged = false;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mConfiguration == null) {
            return;
        }
        Context ctx = this.mContext != null ? this.mContext : getContext();
        if (ctx == null) {
            return;
        }
        DsClientSettings dsClientSettings = DsClientSettings.INSTANCE;
        IDsFragObserver iDsFragObserver = this.mFObserver;
        boolean graphicEqualizerOn = iDsFragObserver == null
                || dsClientSettings.getGraphicEqualizerOn(iDsFragObserver, iDsFragObserver.getActivePort());

        float density = ctx.getResources().getDisplayMetrics().density;
        float height = getTrackHeight();
        float width = getEffectiveWidth();
        if (height <= 0.0f || width <= 0.0f) {
            return;
        }

        float trackTop = getTrackTop();
        float trackBottom = trackTop + height;
        float zeroY = getGainY(0.0f);
        float startX = 6.0f * density;
        float endX = Math.max(startX, width - (6.0f * density));
        float colStep = (endX - startX) / this.mGeqData.length;

        int primary = DAXApplication.resolveThemeColor(ctx, R.attr.m3Primary, R.color.colorGeqBar);
        int onPrimary = DAXApplication.resolveThemeColor(ctx, R.attr.m3OnPrimary, R.color.colorGeqGainText);
        int surfaceLow = DAXApplication.resolveThemeColor(ctx, R.attr.m3SurfaceContainerLow, R.color.colorCardBackground);
        int surfaceHigh = DAXApplication.resolveThemeColor(ctx, R.attr.m3SurfaceContainerHigh, R.color.colorGeqBackgroundBar);
        int surfaceHighest = DAXApplication.resolveThemeColor(ctx, R.attr.m3SurfaceContainerHighest, R.color.dialogue_seekbar_track_background);
        int onSurface = DAXApplication.resolveThemeColor(ctx, R.attr.m3OnSurface, R.color.colorGeqTrackText);
        int onSurfaceVariant = DAXApplication.resolveThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.colorProfileDesText);
        boolean darkSurface = isDarkColor(surfaceLow);
        int gridLineColor = withAlpha(onSurface, darkSurface ? 46 : 36);
        int zeroLineColor = withAlpha(onSurface, darkSurface ? 112 : 96);

        int eqStyle = getEqStyle();
        boolean showValues = isShowGainValues();
        switch (eqStyle) {
            case DAXApplication.EQ_STYLE_SPLINE_CURVE:
                drawSplineCurveStyle(canvas, density, startX, colStep, trackTop, trackBottom, zeroY,
                        graphicEqualizerOn, primary, onPrimary, surfaceLow, gridLineColor, zeroLineColor);
                if (graphicEqualizerOn && showValues) {
                    drawBandValueLabels(canvas, density, startX, endX, colStep, trackBottom,
                            9.5f * density, surfaceLow, onSurface);
                }
                break;
            case DAXApplication.EQ_STYLE_PILL_SLIDERS:
                drawPillSlidersStyle(canvas, density, startX, colStep, trackTop, trackBottom, zeroY,
                        graphicEqualizerOn, primary, surfaceLow, surfaceHighest, gridLineColor, zeroLineColor);
                if (graphicEqualizerOn && showValues) {
                    drawBandValueLabels(canvas, density, startX, endX, colStep, trackBottom,
                            9.0f * density, surfaceLow, onSurface);
                }
                break;
            case DAXApplication.EQ_STYLE_CAPSULE_BARS:
            default:
                drawCapsuleBarsStyle(canvas, density, startX, endX, colStep, trackTop, trackBottom, zeroY,
                        graphicEqualizerOn, showValues, primary, onPrimary, surfaceHigh, onSurface,
                        gridLineColor, zeroLineColor);
                break;
        }

        drawFrequencyLabels(canvas, density, startX, colStep, trackBottom, graphicEqualizerOn, primary, onSurfaceVariant);

        if (graphicEqualizerOn && this.mSelectedBar >= 0 && this.mSelectedBar < this.mGeqData.length) {
            float activeX = startX + ((this.mSelectedBar + 0.5f) * colStep);
            float activeY = getGainY(this.mGeqData[this.mSelectedBar]);
            drawDragTooltip(canvas, density, startX, endX, trackBottom,
                    activeX, activeY, this.mGeqData[this.mSelectedBar], primary, onPrimary, surfaceLow);
        }
    }

    private void drawReferenceGrid(
            Canvas canvas, float gridLeft, float gridRight,
            float trackTop, float trackBottom, float zeroY,
            int gridLineColor, int zeroLineColor) {
        mGridPaint.setColor(gridLineColor);
        float plusSixY = getGainY(6.0f);
        float minusSixY = getGainY(-6.0f);
        canvas.drawLine(gridLeft, trackTop, gridRight, trackTop, mGridPaint);
        canvas.drawLine(gridLeft, plusSixY, gridRight, plusSixY, mGridPaint);
        canvas.drawLine(gridLeft, minusSixY, gridRight, minusSixY, mGridPaint);
        canvas.drawLine(gridLeft, trackBottom, gridRight, trackBottom, mGridPaint);

        mZeroLinePaint.setColor(zeroLineColor);
        canvas.drawLine(gridLeft, zeroY, gridRight, zeroY, mZeroLinePaint);
    }

    private void drawSplineCurveStyle(
            Canvas canvas, float density, float startX, float colStep,
            float trackTop, float trackBottom, float zeroY, boolean graphicEqualizerOn,
            int primary, int onPrimary, int surfaceLow, int gridLineColor, int zeroLineColor) {
        float firstCenterX = startX + (0.5f * colStep);
        float lastCenterX = startX + ((this.mGeqData.length - 0.5f) * colStep);

        mGridPaint.setColor(gridLineColor);
        for (int i = 0; i < this.mGeqData.length; i++) {
            float cx = startX + ((i + 0.5f) * colStep);
            canvas.drawLine(cx, trackTop, cx, trackBottom, mGridPaint);
        }

        drawReferenceGrid(canvas, firstCenterX, lastCenterX,
                trackTop, trackBottom, zeroY, gridLineColor, zeroLineColor);

        if (!graphicEqualizerOn) {
            return;
        }

        int count = this.mGeqData.length;
        float[] xs = new float[count];
        float[] ys = new float[count];
        for (int i = 0; i < count; i++) {
            xs[i] = startX + ((i + 0.5f) * colStep);
            ys[i] = getGainY(this.mGeqData[i]);
        }

        mCurvePath.reset();
        mFillPath.reset();
        mCurvePath.moveTo(xs[0], ys[0]);
        mFillPath.moveTo(xs[0], zeroY);
        mFillPath.lineTo(xs[0], ys[0]);

        for (int i = 0; i < count - 1; i++) {
            float midX = (xs[i] + xs[i + 1]) * 0.5f;
            mCurvePath.cubicTo(midX, ys[i], midX, ys[i + 1], xs[i + 1], ys[i + 1]);
            mFillPath.cubicTo(midX, ys[i], midX, ys[i + 1], xs[i + 1], ys[i + 1]);
        }

        mFillPath.lineTo(xs[count - 1], zeroY);
        mFillPath.close();

        mCurveFillPaint.setShader(new LinearGradient(
                0.0f, trackTop, 0.0f, trackBottom,
                new int[]{withAlpha(primary, 96), withAlpha(primary, 16), withAlpha(primary, 96)},
                new float[]{0.0f, 0.5f, 1.0f},
                Shader.TileMode.CLAMP));
        canvas.drawPath(mFillPath, mCurveFillPaint);

        mCurvePaint.setColor(primary);
        canvas.drawPath(mCurvePath, mCurvePaint);

        mCutoutPaint.setColor(surfaceLow);
        for (int i = 0; i < count; i++) {
            boolean active = i == this.mSelectedBar;
            if (active) {
                mHaloPaint.setColor(withAlpha(primary, 54));
                canvas.drawCircle(xs[i], ys[i], 13.0f * density, mHaloPaint);
            }
            canvas.drawCircle(xs[i], ys[i], (active ? 7.5f : 5.6f) * density, mCutoutPaint);
            mActivePaint.setColor(primary);
            canvas.drawCircle(xs[i], ys[i], (active ? 5.6f : 4.0f) * density, mActivePaint);
            if (active) {
                mActivePaint.setColor(onPrimary);
                canvas.drawCircle(xs[i], ys[i], 2.0f * density, mActivePaint);
            }
        }
    }

    private void drawPillSlidersStyle(
            Canvas canvas, float density, float startX, float colStep,
            float trackTop, float trackBottom, float zeroY, boolean graphicEqualizerOn,
            int primary, int surfaceLow, int surfaceHighest, int gridLineColor, int zeroLineColor) {
        float firstCenterX = startX + (0.5f * colStep);
        float lastCenterX = startX + ((this.mGeqData.length - 0.5f) * colStep);
        float trackWidth = Math.min(8.0f * density, colStep * 0.34f);
        float trackHalf = trackWidth * 0.5f;

        mTrackPaint.setColor(surfaceHighest);
        for (int i = 0; i < this.mGeqData.length; i++) {
            float cx = startX + ((i + 0.5f) * colStep);
            mTempRect.set(cx - trackHalf, trackTop, cx + trackHalf, trackBottom);
            canvas.drawRoundRect(mTempRect, trackHalf, trackHalf, mTrackPaint);
        }

        drawReferenceGrid(canvas, firstCenterX - (6.0f * density), lastCenterX + (6.0f * density),
                trackTop, trackBottom, zeroY, gridLineColor, zeroLineColor);

        if (!graphicEqualizerOn) {
            return;
        }

        for (int i = 0; i < this.mGeqData.length; i++) {
            float cx = startX + ((i + 0.5f) * colStep);
            float gainY = getGainY(this.mGeqData[i]);
            float fillTop = Math.min(zeroY, gainY);
            float fillBottom = Math.max(zeroY, gainY);
            if (fillBottom - fillTop >= 1.5f * density) {
                mTempRect.set(cx - trackHalf, fillTop, cx + trackHalf, fillBottom);
                mActivePaint.setColor(primary);
                canvas.drawRoundRect(mTempRect, trackHalf, trackHalf, mActivePaint);
            }

            boolean active = i == this.mSelectedBar;
            if (active) {
                float haloW = Math.min(colStep * 0.88f, 30.0f * density);
                float haloH = 15.0f * density;
                mTempRect.set(cx - haloW * 0.5f, gainY - haloH * 0.5f, cx + haloW * 0.5f, gainY + haloH * 0.5f);
                mHaloPaint.setColor(withAlpha(primary, 42));
                canvas.drawRoundRect(mTempRect, haloH * 0.5f, haloH * 0.5f, mHaloPaint);
            }

            float gapW = Math.min(colStep * 0.78f, (active ? 24.0f : 20.0f) * density);
            float gapH = (active ? 11.0f : 9.0f) * density;
            mTempRect.set(cx - gapW * 0.5f, gainY - gapH * 0.5f, cx + gapW * 0.5f, gainY + gapH * 0.5f);
            mCutoutPaint.setColor(surfaceLow);
            canvas.drawRoundRect(mTempRect, gapH * 0.5f, gapH * 0.5f, mCutoutPaint);

            float thumbW = Math.min(colStep * 0.68f, (active ? 20.0f : 16.0f) * density);
            float thumbH = (active ? 7.0f : 5.5f) * density;
            mTempRect.set(cx - thumbW * 0.5f, gainY - thumbH * 0.5f, cx + thumbW * 0.5f, gainY + thumbH * 0.5f);
            mActivePaint.setColor(primary);
            canvas.drawRoundRect(mTempRect, thumbH * 0.5f, thumbH * 0.5f, mActivePaint);
        }
    }

    private void drawCapsuleBarsStyle(
            Canvas canvas, float density, float startX, float endX, float colStep,
            float trackTop, float trackBottom, float zeroY, boolean graphicEqualizerOn, boolean showValues,
            int primary, int onPrimary, int surfaceHigh, int onSurface, int gridLineColor, int zeroLineColor) {
        float inset = colStep * 0.16f;
        for (int i = 0; i < this.mGeqData.length; i++) {
            float colLeft = startX + (i * colStep) + inset;
            float colRight = startX + ((i + 1) * colStep) - inset;
            float radius = (colRight - colLeft) * 0.5f;
            mTempRect.set(colLeft, trackTop, colRight, trackBottom);
            mTrackPaint.setColor(surfaceHigh);
            canvas.drawRoundRect(mTempRect, radius, radius, mTrackPaint);
        }

        drawReferenceGrid(canvas, startX + inset, endX - inset,
                trackTop, trackBottom, zeroY, gridLineColor, zeroLineColor);

        if (!graphicEqualizerOn) {
            return;
        }

        for (int i = 0; i < this.mGeqData.length; i++) {
            float gain = this.mGeqData[i];
            float colLeft = startX + (i * colStep) + inset;
            float colRight = startX + ((i + 1) * colStep) - inset;
            float radius = (colRight - colLeft) * 0.5f;
            float gainTop = getGainY(gain);

            mTempRect.set(colLeft, gainTop, colRight, trackBottom);
            mActivePaint.setColor(primary);
            canvas.drawRoundRect(mTempRect, radius, radius, mActivePaint);

            if (!showValues || i == this.mSelectedBar) {
                continue;
            }

            String valStr = (gain > 0.0f ? "+" : "") + new BigDecimal(gain).setScale(1, RoundingMode.HALF_UP).toString();
            float centerX = (colLeft + colRight) * 0.5f;
            float halfLabel = mPillTextPaint.measureText(valStr) * 0.5f;
            float labelInset = radius + halfLabel + (4.0f * density);
            float textY;
            int textColor;
            if (trackBottom - gainTop < labelInset * 2.0f) {
                textY = gainTop - labelInset;
                textColor = onSurface;
            } else {
                textY = gainTop + labelInset;
                textColor = onPrimary;
            }
            textY = Math.max(trackTop + labelInset, Math.min(trackBottom - labelInset, textY));

            mPillTextPaint.setColor(textColor);
            canvas.save();
            canvas.rotate(-90.0f, centerX, textY);
            Paint.FontMetrics metrics = mPillTextPaint.getFontMetrics();
            canvas.drawText(valStr, centerX, textY - (metrics.ascent + metrics.descent) * 0.5f, mPillTextPaint);
            canvas.restore();
        }
    }

    private void drawFrequencyLabels(
            Canvas canvas, float density, float startX, float colStep,
            float trackBottom, boolean graphicEqualizerOn, int primary, int onSurfaceVariant) {
        float baseline = trackBottom + (15.0f * density);
        for (int i = 0; i < this.mGeqData.length && i < FREQ_LABELS.length; i++) {
            boolean active = graphicEqualizerOn && i == this.mSelectedBar;
            mFreqLabelPaint.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            mFreqLabelPaint.setColor(active ? primary : onSurfaceVariant);
            float cx = startX + ((i + 0.5f) * colStep);
            canvas.drawText(FREQ_LABELS[i], cx, baseline, mFreqLabelPaint);
        }
    }

    private void drawBandValueLabels(
            Canvas canvas, float density, float startX, float endX, float colStep,
            float trackBottom, float anchorGap, int surfaceLow, int onSurface) {
        float textSize = 8.5f * density;
        mValueTextPaint.setTextSize(textSize);
        float maxBadgeW = colStep * 0.90f;
        float sampleW = mValueTextPaint.measureText("-12.0") + (6.0f * density);
        if (sampleW > maxBadgeW && sampleW > 0.0f) {
            textSize *= (maxBadgeW / sampleW);
            mValueTextPaint.setTextSize(textSize);
        }

        Paint.FontMetrics fm = mValueTextPaint.getFontMetrics();
        float textH = fm.descent - fm.ascent;
        float pillH = textH + (4.5f * density);
        float padH = 5.5f * density;
        float radius = pillH * 0.5f;

        mValueBgPaint.setColor(withAlpha(surfaceLow, 224));
        mValueStrokePaint.setColor(withAlpha(onSurface, 42));
        mValueTextPaint.setColor(onSurface);

        for (int i = 0; i < this.mGeqData.length; i++) {
            if (i == this.mSelectedBar) {
                continue;
            }
            BigDecimal rounded = new BigDecimal(this.mGeqData[i]).setScale(1, RoundingMode.HALF_UP);
            float val = rounded.floatValue();
            String label = (val > 0.0f ? "+" : "") + rounded.toString();

            float pillW = mValueTextPaint.measureText(label) + padH;
            float rawX = startX + ((i + 0.5f) * colStep);
            float cx = Math.max(startX + (pillW * 0.5f), Math.min(endX - (pillW * 0.5f), rawX));
            float nodeY = getGainY(this.mGeqData[i]);
            float cy = nodeY - anchorGap - (pillH * 0.5f);
            if (cy - (pillH * 0.5f) < 2.0f * density) {
                cy = Math.min(trackBottom - (pillH * 0.5f), nodeY + anchorGap + (pillH * 0.5f));
            }

            mTempRect.set(cx - (pillW * 0.5f), cy - (pillH * 0.5f), cx + (pillW * 0.5f), cy + (pillH * 0.5f));
            canvas.drawRoundRect(mTempRect, radius, radius, mValueBgPaint);
            canvas.drawRoundRect(mTempRect, radius, radius, mValueStrokePaint);
            canvas.drawText(label, cx, cy - ((fm.ascent + fm.descent) * 0.5f), mValueTextPaint);
        }
    }

    private void drawDragTooltip(
            Canvas canvas, float density, float startX, float endX,
            float trackBottom, float activeX, float activeY,
            float gain, int primary, int onPrimary, int surfaceLow) {
        BigDecimal rounded = new BigDecimal(gain).setScale(1, RoundingMode.HALF_UP);
        float val = rounded.floatValue();
        String label = (val > 0.0f ? "+" : "") + rounded.toString() + " dB";

        float textW = mTooltipTextPaint.measureText(label);
        Paint.FontMetrics fm = mTooltipTextPaint.getFontMetrics();
        float textH = fm.descent - fm.ascent;
        float pillW = textW + (14.0f * density);
        float pillH = textH + (8.0f * density);

        float cx = Math.max(startX + pillW * 0.5f, Math.min(endX - pillW * 0.5f, activeX));
        float cy = activeY - (14.0f * density) - (pillH * 0.5f);
        if (cy - pillH * 0.5f < 2.0f * density) {
            cy = Math.min(trackBottom - pillH * 0.5f, activeY + (14.0f * density) + (pillH * 0.5f));
        }

        float radius = pillH * 0.5f;
        mTempRect.set(cx - pillW * 0.5f, cy - pillH * 0.5f, cx + pillW * 0.5f, cy + pillH * 0.5f);

        mTooltipBgPaint.setColor(primary);
        mTooltipStrokePaint.setColor(surfaceLow);
        canvas.drawRoundRect(mTempRect, radius, radius, mTooltipBgPaint);
        canvas.drawRoundRect(mTempRect, radius, radius, mTooltipStrokePaint);

        mTooltipTextPaint.setColor(onPrimary);
        canvas.drawText(label, cx, cy - (fm.ascent + fm.descent) * 0.5f, mTooltipTextPaint);
    }

    @Override // android.view.View
    protected void onMeasure(int i, int i2) {
        super.onMeasure(i, i2);
    }

    public void onUpdateGeqData() {
        mUserGain = DsClientSettings.INSTANCE.getGraphicEqualizerBandGains(mFObserver);
        if (mConfiguration == null || mUserGain == null) return;
        boolean gainWasClamped = false;
        for (int band = 0; band < mGeqData.length; band++) {
            int index = 2 * band;
            mGeqData[band] = mUserGain[index] / 16.0f;
            if (mGeqData[band] > mConfiguration.getMaxEditGain()) {
                mGeqData[band] = mConfiguration.getMaxEditGain();
                gainWasClamped = true;
            } else if (mGeqData[band] < mConfiguration.getMinEditGain()) {
                mGeqData[band] = mConfiguration.getMinEditGain();
                gainWasClamped = true;
            }
            // The flag deliberately persists across bands, matching the original Smali.
            if (gainWasClamped) {
                if (band == 0) {
                    mUserGain[band] = (int) (mGeqData[band] * 16.0f);
                    mUserGain[band + 1] = (int) (((mGeqData[band] + mGeqData[band + 1]) / 2.0f) * 16.0f);
                } else if (band == 9) {
                    mUserGain[index - 1] = (int) (((mGeqData[band - 1] + mGeqData[band]) / 2.0f) * 16.0f);
                    mUserGain[index] = (int) (mGeqData[band] * 16.0f);
                    mUserGain[index + 1] = (int) (mGeqData[band] * 16.0f);
                } else {
                    mUserGain[index - 1] = (int) (((mGeqData[band - 1] + mGeqData[band]) / 2.0f) * 16.0f);
                    mUserGain[index] = (int) (mGeqData[band] * 16.0f);
                    mUserGain[index + 1] = (int) (((mGeqData[band] + mGeqData[band + 1]) / 2.0f) * 16.0f);
                }
            }
        }
        if (gainWasClamped) DsClientSettings.INSTANCE.setGraphicEqualizerBandGains(mFObserver, mUserGain);
        updateThisData(mGeqData);
    }
}
