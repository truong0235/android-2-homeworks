package org.gradle.samples;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(new AnimatedView(this));
    }

    private static class AnimatedView extends View {
        private final Paint paint = new Paint();
        private int x = 0;
        private int y = 0;
        private int dx = 5;
        private int dy = 2;
        private static final float RADIUS = 50f;

        public AnimatedView(Context context) {
            super(context);
            paint.setColor(Color.RED);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawCircle(x, y, RADIUS, paint);
            x += dx;
            y += dy;
            if (x > getWidth() - RADIUS || x < RADIUS) {
                dx = -dx;
            }
            if (y > getHeight() - RADIUS || y < RADIUS) {
                dy = -dy;
            }
            postInvalidateDelayed(10);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (x == 0 && y == 0) {
                x = (int) RADIUS;
                y = (int) RADIUS;
            }
        }
    }
}
