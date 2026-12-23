package android.widget;

import android.content.Context;
import android.view.*;
public class Button extends TextView {
    public Button(Context c) {
        super(c);
        focusable = clickable = true;
        gravity = Gravity.CENTER;
        float d = c.getResources().getDisplayMetrics().density;
        minTextH = Math.round(48 * d); minTextW = Math.round(88 * d);
        setPadding(Math.round(12 * d), Math.round(6 * d), Math.round(12 * d), Math.round(6 * d));
    }
}
