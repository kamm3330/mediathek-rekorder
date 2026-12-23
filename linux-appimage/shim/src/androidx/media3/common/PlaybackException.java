package androidx.media3.common;

public class PlaybackException extends Exception {
    public static final int ERROR_CODE_UNSPECIFIED = 1000, ERROR_CODE_BEHIND_LIVE_WINDOW = 1002, ERROR_CODE_IO_UNSPECIFIED = 2000, ERROR_CODE_IO_NETWORK_CONNECTION_FAILED = 2001, ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT = 2002,
            ERROR_CODE_IO_BAD_HTTP_STATUS = 2004, ERROR_CODE_IO_FILE_NOT_FOUND = 2005, ERROR_CODE_PARSING_CONTAINER_MALFORMED = 3001, ERROR_CODE_PARSING_MANIFEST_MALFORMED = 3002, ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED = 3003,
            ERROR_CODE_DECODER_INIT_FAILED = 4001, ERROR_CODE_DECODER_QUERY_FAILED = 4002, ERROR_CODE_DECODING_FAILED = 4003, ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES = 4004, ERROR_CODE_DECODING_FORMAT_UNSUPPORTED = 4005,
            ERROR_CODE_AUDIO_TRACK_INIT_FAILED = 5001, ERROR_CODE_AUDIO_TRACK_WRITE_FAILED = 5002;
    public final int errorCode;
    public PlaybackException(String m, int c) { super(m); errorCode = c; }
    public String getErrorCodeName() {
        for (java.lang.reflect.Field f : PlaybackException.class.getFields())
            try { if (f.getName().startsWith("ERROR_CODE_") && f.getInt(null) == errorCode) return f.getName(); } catch (Exception ignored) { }
        return "ERROR_CODE_UNSPECIFIED";
    }
}
