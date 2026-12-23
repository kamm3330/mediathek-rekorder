package androidx.media3.common;

import java.util.*;
public class TrackSelectionParameters {
    public String lang; public int maxCh = 99; public List<String> mimes = new ArrayList<>(); public final Set<Integer> off = new HashSet<>(); public final Map<Integer, TrackGroup> over = new HashMap<>();
    public Builder buildUpon() { return new Builder(this); }
    public static class Builder {
        private final TrackSelectionParameters p = new TrackSelectionParameters();
        Builder(TrackSelectionParameters o) { p.lang = o.lang; p.maxCh = o.maxCh; p.mimes = o.mimes; p.off.addAll(o.off); p.over.putAll(o.over); }
        public Builder setPreferredAudioLanguage(String l) { p.lang = l; return this; }
        public Builder setMaxAudioChannelCount(int n) { p.maxCh = n; return this; }
        public Builder setPreferredAudioMimeTypes(String... m) { p.mimes = Arrays.asList(m); return this; }
        public Builder setTrackTypeDisabled(int t, boolean d) { if (d) p.off.add(t); else p.off.remove(t); return this; }
        public Builder clearOverridesOfType(int t) { p.over.remove(t); return this; }
        public Builder setOverrideForType(TrackSelectionOverride o) { p.over.put(o.g.type, o.g); return this; }
        public TrackSelectionParameters build() { return p; }
    }
}
