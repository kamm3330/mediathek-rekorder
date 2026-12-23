package android.os;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

/** Haupt-Thread = AWT-Ereignis-Thread. */
public class Handler {
    private static final ScheduledThreadPoolExecutor TIMER = new ScheduledThreadPoolExecutor(1, r -> {
        Thread t = new Thread(r, "handler-timer");
        t.setDaemon(true);
        return t;
    });
    static { TIMER.setRemoveOnCancelPolicy(true); }

    private static final class Item { Runnable r; ScheduledFuture<?> f; volatile boolean dead; }

    private final List<Item> items = new ArrayList<>();

    public Handler() { }
    public Handler(Looper l) { }

    public boolean post(Runnable r) { return postDelayed(r, 0); }

    public boolean postDelayed(Runnable r, long ms) {
        Item i = new Item();
        i.r = r;
        synchronized (items) { items.add(i); }
        Runnable run = () -> {
            synchronized (items) { if (i.dead || !items.remove(i)) return; }
            try { r.run(); } catch (Throwable t) { linux.App.crash(t); }
        };
        if (ms <= 0) java.awt.EventQueue.invokeLater(run);
        else i.f = TIMER.schedule(() -> java.awt.EventQueue.invokeLater(run), ms, TimeUnit.MILLISECONDS);
        return true;
    }

    public void removeCallbacks(Runnable r) { drop(r); }
    public void removeCallbacksAndMessages(Object token) { drop(null); }

    public boolean hasCallbacks(Runnable r) {
        synchronized (items) { for (Item i : items) if (i.r == r) return true; }
        return false;
    }

    private void drop(Runnable r) {
        synchronized (items) {
            for (int n = items.size() - 1; n >= 0; n--) {
                Item i = items.get(n);
                if (r != null && i.r != r) continue;
                i.dead = true;
                if (i.f != null) i.f.cancel(false);
                items.remove(n);
            }
        }
    }
}
