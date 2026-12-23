package android.widget;

import android.content.Context;
import android.view.*;
public abstract class AdapterView<T extends Adapter> extends ViewGroup {
    public static final int INVALID_POSITION = -1;
    public interface OnItemClickListener { void onItemClick(AdapterView<?> p, View v, int i, long id); }
    public interface OnItemLongClickListener { boolean onItemLongClick(AdapterView<?> p, View v, int i, long id); }
    public interface OnItemSelectedListener { void onItemSelected(AdapterView<?> p, View v, int i, long id); void onNothingSelected(AdapterView<?> p); }
    protected OnItemClickListener click; protected OnItemLongClickListener lclick; protected OnItemSelectedListener onSel;
    public AdapterView(Context c) { super(c); }
    public void setOnItemClickListener(OnItemClickListener l) { click = l; }
    public void setOnItemLongClickListener(OnItemLongClickListener l) { lclick = l; longClickable = true; }
    public void setOnItemSelectedListener(OnItemSelectedListener l) { onSel = l; }
    public OnItemClickListener getOnItemClickListener() { return click; }
}
