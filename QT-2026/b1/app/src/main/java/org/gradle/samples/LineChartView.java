package org.gradle.samples;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;

public class LineChartView extends View {

    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<PointValue> data = new ArrayList<>();
    private String title = "7-day chart";
    private String currency = "VND";

    public LineChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        axisPaint.setColor(Color.GRAY);
        axisPaint.setStrokeWidth(3f);

        linePaint.setColor(Color.parseColor("#F9A825"));
        linePaint.setStrokeWidth(6f);
        linePaint.setStyle(Paint.Style.STROKE);

        pointPaint.setColor(Color.parseColor("#D84315"));
        pointPaint.setStyle(Paint.Style.FILL);

        textPaint.setColor(Color.DKGRAY);
        textPaint.setTextSize(28f);

        titlePaint.setColor(Color.BLACK);
        titlePaint.setTextSize(34f);
        titlePaint.setFakeBoldText(true);
    }

    public void setData(List<PointValue> points, String title, String currency) {
        data.clear();
        data.addAll(points);
        this.title = title;
        this.currency = currency;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float width = getWidth();
        float height = getHeight();
        float left = 100f;
        float top = 70f;
        float right = width - 40f;
        float bottom = height - 70f;

        canvas.drawColor(Color.WHITE);
        canvas.drawText(title, left, 40f, titlePaint);
        canvas.drawLine(left, top, left, bottom, axisPaint);
        canvas.drawLine(left, bottom, right, bottom, axisPaint);

        if (data.isEmpty()) {
            canvas.drawText("Không có dữ liệu biểu đồ", left + 20f, height / 2f, textPaint);
            return;
        }

        float min = Float.MAX_VALUE;
        float max = Float.MIN_VALUE;
        for (PointValue point : data) {
            min = Math.min(min, point.value);
            max = Math.max(max, point.value);
        }
        if (max == min) {
            max = min + 1f;
        }

        DecimalFormat shortFormat = new DecimalFormat("0.##E0");
        int axisSteps = 4;
        for (int i = 0; i <= axisSteps; i++) {
            float ratio = i / (float) axisSteps;
            float y = bottom - ((bottom - top) * ratio);
            float axisValue = min + ((max - min) * ratio);
            canvas.drawLine(left - 12f, y, left, y, axisPaint);
            canvas.drawText(shortFormat.format(axisValue) + " " + currency, 10f, y + 10f, textPaint);
        }

        float previousX = 0f;
        float previousY = 0f;
        for (int i = 0; i < data.size(); i++) {
            PointValue point = data.get(i);
            float x = left + ((right - left) * i / Math.max(1, data.size() - 1));
            float ratio = (point.value - min) / (max - min);
            float y = bottom - ((bottom - top) * ratio);

            if (i > 0) {
                canvas.drawLine(previousX, previousY, x, y, linePaint);
            }
            canvas.drawCircle(x, y, 8f, pointPaint);
            canvas.drawText(point.label, x - 28f, bottom + 32f, textPaint);

            previousX = x;
            previousY = y;
        }
    }

    public static class PointValue {
        public final String label;
        public final float value;

        public PointValue(String label, float value) {
            this.label = label;
            this.value = value;
        }
    }
}
