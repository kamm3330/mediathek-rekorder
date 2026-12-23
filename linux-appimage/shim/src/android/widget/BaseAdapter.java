package android.widget;

public abstract class BaseAdapter implements ListAdapter {
    private final java.util.List<Runnable> obs = new java.util.ArrayList<>();
    @Override public void registerObserver(Runnable r) { obs.add(r); }
    @Override public void unregisterObserver(Runnable r) { obs.remove(r); }
    public void notifyDataSetChanged() { for (Runnable r : new java.util.ArrayList<>(obs)) r.run(); }
    public boolean hasStableIds() { return false; }
    @Override public int getItemViewType(int i) { return 0; }
    @Override public int getViewTypeCount() { return 1; }
    @Override public boolean isEmpty() { return getCount() == 0; }
    @Override public boolean areAllItemsEnabled() { return true; }
    @Override public boolean isEnabled(int i) { return true; }
}
