package android.widget;

import android.content.Context;
import android.view.*;
import java.util.*;
public class ArrayAdapter<T> extends BaseAdapter {
    private final Context c; private final List<T> l;
    public ArrayAdapter(Context c, int res, List<T> l) { this.c = c; this.l = l; }
    public ArrayAdapter(Context c, int res, T[] l) { this(c, res, Arrays.asList(l)); }
    public Context getContext() { return c; }
    @Override public int getCount() { return l.size(); }
    @Override public T getItem(int i) { return l.get(i); }
    @Override public long getItemId(int i) { return i; }
    public void add(T t) { l.add(t); notifyDataSetChanged(); }
    public void clear() { l.clear(); notifyDataSetChanged(); }
    @Override public View getView(int i, View v, ViewGroup p) {
        TextView t = v instanceof TextView ? (TextView) v : new TextView(c);
        if (v == null) {
            float d = c.getResources().getDisplayMetrics().density;
            t.setTextSize(16);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setMinHeight(Math.round(48 * d));
            t.setPadding(Math.round(16 * d), 0, Math.round(16 * d), 0);
        }
        t.setText(String.valueOf(l.get(i)));
        return t;
    }
}
