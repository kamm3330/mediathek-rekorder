package androidx.media3.common;

import java.util.*;
public class Tracks {
    public static class Group {
        public final int length = 1; private final TrackGroup g; private final boolean sel;
        public Group(TrackGroup g, boolean s) { this.g = g; sel = s; }
        public TrackGroup getMediaTrackGroup() { return g; }
        public int getType() { return g.type; }
        public Format getTrackFormat(int i) { return g.f; }
        public boolean isTrackSelected(int i) { return sel; }
        public boolean isTrackSupported(int i) { return true; }
        public boolean isSelected() { return sel; }
    }
    private final List<Group> l;
    public Tracks(List<Group> l) { this.l = l; }
    public List<Group> getGroups() { return l; }
    public boolean containsType(int t) { for (Group g : l) if (g.getType() == t) return true; return false; }
    public boolean isTypeSelected(int t) { for (Group g : l) if (g.getType() == t && g.sel) return true; return false; }
}
