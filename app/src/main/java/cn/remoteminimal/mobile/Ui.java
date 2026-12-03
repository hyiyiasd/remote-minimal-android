package cn.remoteminimal.mobile;

import android.app.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class Ui {
    static final int GREEN = Color.rgb(32,104,76), INK = Color.rgb(23,61,48), PAPER = Color.rgb(243,246,243);
    static int dp(Activity activity, int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
    static GradientDrawable background(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color); shape.setCornerRadius(radius); return shape;
    }
    static LinearLayout column(Activity activity) {
        LinearLayout layout = new LinearLayout(activity); layout.setOrientation(LinearLayout.VERTICAL); return layout;
    }
    static LinearLayout row(Activity activity) {
        LinearLayout layout = new LinearLayout(activity); layout.setGravity(Gravity.CENTER_VERTICAL); return layout;
    }
    static void pad(Activity activity, View view, int value) { int p = dp(activity, value); view.setPadding(p,p,p,p); }
    static TextView text(Activity activity, String text, int size) {
        TextView view = new TextView(activity); view.setText(text); view.setTextSize(size); view.setTextColor(INK); return view;
    }
    static TextView heading(Activity activity, String text, int size) {
        TextView view = text(activity, text, size); view.setTypeface(null, Typeface.BOLD); return view;
    }
    static Button button(Activity activity, String label, Runnable action) {
        Button button = new Button(activity); button.setText(label); button.setAllCaps(false); button.setTextSize(13);
        button.setTextColor(GREEN); button.setOnClickListener(v -> action.run()); return button;
    }
    static Button primary(Activity activity, String label, Runnable action) {
        Button button = button(activity, label, action); button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(GREEN));
        button.setTextColor(Color.WHITE); return button;
    }
    static void space(Activity activity, LinearLayout parent, int height) {
        View view = new View(activity); parent.addView(view, new LinearLayout.LayoutParams(1, dp(activity,height)));
    }
    static EditText input(Activity activity, LinearLayout parent, String label, String value) {
        parent.addView(text(activity,label,13)); EditText input = new EditText(activity); input.setText(value);
        input.setSingleLine(true); input.setTextSize(16); parent.addView(input); space(activity,parent,12); return input;
    }
    static void error(Activity activity, Throwable error) {
        String message = error.getMessage();
        if (!activity.isFinishing()) new AlertDialog.Builder(activity).setTitle("操作未完成")
            .setMessage(message == null ? error.toString() : message).setPositiveButton("确定",null).show();
    }
}
