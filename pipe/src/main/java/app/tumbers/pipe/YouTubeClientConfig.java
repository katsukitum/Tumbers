package app.tumbers.pipe;

/** Public application identity shared by metadata and media requests. */
public final class YouTubeClientConfig {
    private YouTubeClientConfig() {}
    public static final String AGENT="TumberLegenda/2.0 (Android)";
    public static boolean matches(String host){
        return host.equals("youtube.com") || host.endsWith(".youtube.com") ||
            host.equals("youtubei.googleapis.com") || host.equals("googlevideo.com") || host.endsWith(".googlevideo.com");
    }
}
