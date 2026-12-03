package cn.remoteminimal.mobile;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.StateListDrawable;
import android.os.Handler;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.FrameLayout;
import java.util.HashSet;
import java.util.Set;

/** Floating mouse buttons; dragging moves the pointer and overlay together. */
final class FloatingMouse extends FrameLayout {
    interface Actions {
        void button(int index, boolean down);
        void wheel(int delta);
        void move(float dx, float dy);
        void close();
    }

    private final Activity activity;
    private final Actions actions;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler();
    private final Set<Integer> held = new HashSet<>();
    private final Button left, right, up, down, middle, grip, close;
    private Runnable repeating;

    FloatingMouse(Activity activity, Actions actions) {
        super(activity);
        this.activity = activity;
        this.actions = actions;
        setWillNotDraw(false);
        setContentDescription("浮动鼠标，底部拖动移动左上角指针，左右键支持按住拖拽，上下箭头滚动，中间按钮为中键");
        left = button("", "鼠标左键");
        right = button("", "鼠标右键");
        grip = button("", "拖动移动鼠标指针");
        up = button("", "向上滚动");
        down = button("", "向下滚动");
        middle = button("", "鼠标中键");
        close = button("×", "关闭鼠标面板");
        bindPress(left, 0);
        bindPress(right, 1);
        bindPress(middle, 2);
        bindWheel(up, 120);
        bindWheel(down, -120);
        close.setOnClickListener(view -> { releaseAll(); actions.close(); });
        DragGesture gripDrag = new DragGesture();
        grip.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                gripDrag.begin(event);
            } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                gripDrag.move(event);
            }
            return true;
        });
    }

    private final class DragGesture {
        private final int slop = ViewConfiguration.get(activity).getScaledTouchSlop();
        private float startX, startY, lastX, lastY;
        private boolean dragging;

        void begin(MotionEvent event) {
            startX = lastX = event.getRawX();
            startY = lastY = event.getRawY();
            dragging = false;
        }

        void move(MotionEvent event) {
            // Local coordinates change when this overlay moves under the finger.
            // Raw coordinates keep each movement relative to the previous finger position.
            float rawX = event.getRawX(), rawY = event.getRawY();
            if (!dragging && Math.hypot(rawX - startX, rawY - startY) < slop) return;
            dragging = true;
            float dx = rawX - lastX, dy = rawY - lastY;
            lastX = rawX;
            lastY = rawY;
            if (dx != 0 || dy != 0) actions.move(dx, dy);
        }
    }

    private Button button(String label, String description) {
        Button button = new Button(activity);
        button.setText(label);
        button.setTextSize(23);
        button.setTextColor(0xff8c969c);
        button.setContentDescription(description);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(0, 0, 0, 0);
        button.setStateListAnimator(null);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_pressed}, Ui.background(0x5578a9db, 15));
        background.addState(new int[]{}, Ui.background(Color.TRANSPARENT, 15));
        button.setBackground(background);
        addView(button);
        return button;
    }

    private void bindPress(Button button, int index) {
        DragGesture drag = new DragGesture();
        button.setOnTouchListener((view, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                drag.begin(event);
                held.add(index);
                view.setPressed(true);
                actions.button(index, true);
            } else if (action == MotionEvent.ACTION_MOVE) {
                drag.move(event);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (held.remove(index)) actions.button(index, false);
                view.setPressed(false);
            }
            return true;
        });
        button.setOnClickListener(view -> { actions.button(index, true); actions.button(index, false); });
    }

    private void bindWheel(Button button, int delta) {
        button.setOnClickListener(view -> actions.wheel(delta));
        button.setOnTouchListener((view, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                stopRepeat();
                view.setPressed(true);
                actions.wheel(delta);
                repeating = new Runnable() {
                    @Override public void run() {
                        actions.wheel(delta);
                        handler.postDelayed(this, 100);
                    }
                };
                handler.postDelayed(repeating, 400);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                view.setPressed(false);
                stopRepeat();
            }
            return true;
        });
    }

    private void stopRepeat() {
        if (repeating != null) handler.removeCallbacks(repeating);
        repeating = null;
    }

    void releaseAll() {
        stopRepeat();
        for (int index : held) actions.button(index, false);
        held.clear();
        left.setPressed(false);
        right.setPressed(false);
        middle.setPressed(false);
        up.setPressed(false);
        down.setPressed(false);
    }

    @Override protected void onDetachedFromWindow() {
        releaseAll();
        super.onDetachedFromWindow();
    }

    private float unit(float value) { return getWidth() * value / 200f; }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        close.setTextSize(TypedValue.COMPLEX_UNIT_PX, unit(23));
        float width = getWidth() - unit(24);
        float top = unit(22);
        float height = getHeight() - top;
        float divider = top + height * .53f;
        float middleHalf = height * .085f;
        float center = width / 2;
        float wheelHalf = width * .13f;
        place(left, unit(5), top + unit(6), center - wheelHalf, divider - unit(4));
        place(right, center + wheelHalf, top + unit(6), width - unit(5), divider - unit(4));
        place(grip, unit(5), divider + middleHalf + unit(4), width - unit(5), getHeight() - unit(5));
        place(up, center - wheelHalf, top + height * .09f, center + wheelHalf, top + height * .255f);
        place(down, center - wheelHalf, top + height * .255f, center + wheelHalf, top + height * .42f);
        place(middle, center - wheelHalf, divider - middleHalf, center + wheelHalf, divider + middleHalf);
        place(close, getWidth() - unit(34), 0, getWidth(), unit(34));
    }

    private void place(View view, float left, float top, float right, float bottom) {
        view.measure(MeasureSpec.makeMeasureSpec(Math.round(right - left), MeasureSpec.EXACTLY),
                     MeasureSpec.makeMeasureSpec(Math.round(bottom - top), MeasureSpec.EXACTLY));
        view.layout(Math.round(left), Math.round(top), Math.round(right), Math.round(bottom));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth() - unit(24);
        float top = unit(22);
        float height = getHeight() - top;
        float divider = top + height * .53f;
        float middleHalf = height * .085f;
        float center = width / 2;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xeedce9ff);
        canvas.drawRoundRect(new RectF(unit(2), top, width - unit(2), getHeight() - unit(2)), width * .34f, width * .34f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(unit(2));
        paint.setColor(0xff969fa4);
        canvas.drawRoundRect(new RectF(unit(2), top, width - unit(2), getHeight() - unit(2)), width * .34f, width * .34f, paint);
        canvas.drawLine(center, top, center, top + height * .09f, paint);
        canvas.drawLine(center, top + height * .42f, center, divider - middleHalf, paint);
        canvas.drawLine(unit(2), divider, center - width * .13f, divider, paint);
        canvas.drawLine(center + width * .13f, divider, width - unit(2), divider, paint);
        canvas.drawRoundRect(new RectF(center - width * .13f, top + height * .09f, center + width * .13f, top + height * .42f), unit(12), unit(12), paint);
        canvas.drawRoundRect(new RectF(center - width * .13f, divider - middleHalf, center + width * .13f, divider + middleHalf), unit(12), unit(12), paint);
        canvas.drawLine(center - unit(10), top + height * .83f, center + unit(10), top + height * .83f, paint);
        canvas.drawLine(center - unit(10), top + height * .86f, center + unit(10), top + height * .86f, paint);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        paint.setColor(0xff59636b);
        paint.setStyle(Paint.Style.FILL);
        drawTriangle(canvas, up, true);
        drawTriangle(canvas, down, false);
        float centerX = (middle.getLeft() + middle.getRight()) / 2f;
        float centerY = (middle.getTop() + middle.getBottom()) / 2f;
        float half = unit(6);
        paint.setStrokeWidth(unit(2));
        canvas.drawLine(centerX - half, centerY - unit(3), centerX + half, centerY - unit(3), paint);
        canvas.drawLine(centerX - half, centerY + unit(3), centerX + half, centerY + unit(3), paint);
    }

    private void drawTriangle(Canvas canvas, View target, boolean upward) {
        float centerX = (target.getLeft() + target.getRight()) / 2f;
        float centerY = (target.getTop() + target.getBottom()) / 2f;
        float halfWidth = unit(4), halfHeight = unit(3);
        float direction = upward ? -1f : 1f;
        Path triangle = new Path();
        triangle.moveTo(centerX, centerY + direction * halfHeight);
        triangle.lineTo(centerX - halfWidth, centerY - direction * halfHeight);
        triangle.lineTo(centerX + halfWidth, centerY - direction * halfHeight);
        triangle.close();
        canvas.drawPath(triangle, paint);
    }
}
