package cn.remoteminimal.mobile;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Pointer overlay for screen captures that do not contain the system cursor. */
final class RemoteCursor extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();

    RemoteCursor(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale = getWidth() / 22f;
        canvas.save();
        canvas.scale(scale, scale);
        arrow.reset();
        arrow.moveTo(1.5f, 1.5f);
        arrow.lineTo(1.5f, 21f);
        arrow.lineTo(6.5f, 16f);
        arrow.lineTo(11f, 25f);
        arrow.lineTo(15f, 23f);
        arrow.lineTo(10.5f, 14f);
        arrow.lineTo(18f, 14f);
        arrow.close();
        paint.setColor(0xff24332c);
        paint.setStrokeWidth(2f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        canvas.drawPath(arrow, paint);
        paint.setColor(0xfff7fff8);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(arrow, paint);
        canvas.restore();
    }
}
