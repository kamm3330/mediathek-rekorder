package android.app;

import android.content.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;
public class AlertDialog extends Dialog {
    private final Builder b;
    private final Button[] btn = new Button[3];
    private ListView list;
    private TextView msg;
    private ScrollView scroll;
    private AlertDialog(Builder b) { super(b.c); this.b = b; build(); }
    public Button getButton(int w) { return btn[-w - 1]; }
    public ListView getListView() { return list; }
    public void setMessage(CharSequence s) { b.msg = s; if (msg != null) msg.setText(s); }
    private int dp(float v) { return Math.round(v * ctx.getResources().getDisplayMetrics().density); }

    private void build() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(linux.App.panel());
        bg.setCornerRadius(dp(2));
        win.setBackgroundDrawable(bg);
        LinearLayout p = new LinearLayout(ctx);
        p.setOrientation(LinearLayout.VERTICAL);
        if (b.title != null) {
            TextView t = new TextView(ctx);
            t.setText(b.title);
            t.setTextSize(20);
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            t.setMaxLines(2);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(dp(24), dp(18), dp(24), 0);
            p.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        if (b.msg != null) {
            ScrollView s = scroll = new ScrollView(ctx);
            s.setFocusable(false);
            msg = new TextView(ctx);
            msg.setText(b.msg);
            msg.setTextSize(16);
            msg.setTextColor(0xDDFFFFFF);
            msg.setPadding(dp(24), dp(18), dp(24), dp(8));
            s.addView(msg);
            p.addView(s, new LinearLayout.LayoutParams(-1, -2, 1));
        }
        if (b.items != null) {
            list = new ListView(ctx);
            list.setPadding(0, dp(b.title != null ? 12 : 8), 0, dp(8));
            list.setAdapter(new ArrayAdapter<CharSequence>(ctx, 0, b.items) {
                @Override public View getView(int i, View v, ViewGroup g) {
                    TextView t = (TextView) super.getView(i, v, g);
                    t.setPadding(dp(24), dp(6), dp(24), dp(6));
                    if (b.single) {
                        android.text.SpannableStringBuilder s = new android.text.SpannableStringBuilder();
                        s.append(i == b.checked ? "◉   " : "○   ").append(b.items[i]);
                        t.setText(s);
                    }
                    return t;
                }
            });
            if (b.checked >= 0) list.setSelection(b.checked);
            list.setOnItemClickListener((a, v, i, id) -> {
                if (b.pick != null) b.pick.onClick(this, i);
                if (!b.single) dismiss();
            });
            p.addView(list, new LinearLayout.LayoutParams(-1, -2, 1));
        }
        if (b.view != null) {
            FrameLayout f = new FrameLayout(ctx);
            f.setPadding(0, dp(8), 0, 0);
            f.addView(b.view, new FrameLayout.LayoutParams(-1, -2));
            p.addView(f, new LinearLayout.LayoutParams(-1, -2, 1));
        }
        LinearLayout row = new LinearLayout(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(8), dp(16), dp(12));
        boolean any = false;
        for (int k : new int[]{2, 1, 0}) {
            if (b.label[k] != null) {
                any = true;
                Button x = btn[k] = new Button(ctx);
                x.setText(b.label[k]);
                x.setTextSize(15);
                x.setSingleLine(true);
                x.setMinHeight(dp(40)); x.setMinWidth(dp(64));
                x.setPadding(dp(16), dp(6), dp(16), dp(6));
                x.setBackground(linux.App.listSelector(ctx));
                x.setTextColor(linux.App.buttonText());
                x.setOnClickListener(v -> { if (b.on[k] != null) b.on[k].onClick(this, -k - 1); dismiss(); });
                // Langer Text: Hoch/Runter blättert, der Knopf behält den Fokus
                x.setOnKeyListener((v, c, e) -> {
                    if (scroll == null || b.view != null || c != KeyEvent.KEYCODE_DPAD_UP && c != KeyEvent.KEYCODE_DPAD_DOWN) return false;
                    if (e.getAction() == KeyEvent.ACTION_DOWN) scroll.scrollBy(0, dp(c == KeyEvent.KEYCODE_DPAD_UP ? -60 : 60));
                    return true;
                });
                row.addView(x, new LinearLayout.LayoutParams(-2, -2));
            }
            if (k == 2) row.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1));
        }
        if (any) p.addView(row, new LinearLayout.LayoutParams(-1, -2));
        setOnCancelListener(b.cancel);
        setOnDismissListener(b.dismiss);
        setCancelable(b.cancelable);
        setContentView(p);
    }

    public static class Builder {
        private final Context c; private CharSequence title, msg; private CharSequence[] items; private boolean single, cancelable = true; private int checked = -1; private View view;
        private final CharSequence[] label = new CharSequence[3]; private final DialogInterface.OnClickListener[] on = new DialogInterface.OnClickListener[3];
        private DialogInterface.OnClickListener pick; private DialogInterface.OnCancelListener cancel; private DialogInterface.OnDismissListener dismiss;
        public Builder(Context c) { this.c = c; }
        public Context getContext() { return c; }
        public Builder setTitle(CharSequence s) { title = s; return this; }
        public Builder setMessage(CharSequence s) { msg = s; return this; }
        public Builder setView(View v) { view = v; return this; }
        public Builder setItems(CharSequence[] i, DialogInterface.OnClickListener l) { items = i; pick = l; return this; }
        public Builder setSingleChoiceItems(CharSequence[] i, int ch, DialogInterface.OnClickListener l) { items = i; checked = ch; single = true; pick = l; return this; }
        public Builder setPositiveButton(CharSequence s, DialogInterface.OnClickListener l) { label[0] = s; on[0] = l; return this; }
        public Builder setNegativeButton(CharSequence s, DialogInterface.OnClickListener l) { label[1] = s; on[1] = l; return this; }
        public Builder setNeutralButton(CharSequence s, DialogInterface.OnClickListener l) { label[2] = s; on[2] = l; return this; }
        public Builder setOnCancelListener(DialogInterface.OnCancelListener l) { cancel = l; return this; }
        public Builder setOnDismissListener(DialogInterface.OnDismissListener l) { dismiss = l; return this; }
        public Builder setCancelable(boolean b) { cancelable = b; return this; }
        public AlertDialog create() { return new AlertDialog(this); }
        public AlertDialog show() { AlertDialog d = create(); d.show(); return d; }
    }
}
