package app.tumbers.pipe;

import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import org.schabi.newpipe.extractor.*;
import org.schabi.newpipe.extractor.downloader.*;
import org.schabi.newpipe.extractor.localization.*;
import org.schabi.newpipe.extractor.stream.*;
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem;
import org.schabi.newpipe.extractor.channel.ChannelInfoItem;
import java.io.IOException;
import java.util.*;

public final class Pipe {
    private Pipe() {}
    public static final String AGENT=YouTubeClientConfig.AGENT;
    public static void init(OkHttpClient client) {
        NewPipe.init(new Downloader() {
            @Override public Response execute(Request request) throws IOException {
                if (!request.url().startsWith("https://")) throw new IOException("HTTPS required");
                okhttp3.Request.Builder b = new okhttp3.Request.Builder().url(request.url());
                request.headers().forEach((key,values)->values.forEach(v->b.addHeader(key,v)));
                b.header("Accept-Language","ru-RU,ru;q=0.9,en;q=0.5");
                String host=java.net.URI.create(request.url()).getHost();
                if(YouTubeClientConfig.matches(host))
                    b.header("User-Agent",AGENT).removeHeader("Cookie");
                byte[] bytes=request.dataToSend();
                b.method(request.httpMethod(),bytes==null?null:RequestBody.create(bytes,null));
                try(okhttp3.Response r=client.newCall(b.build()).execute()) {
                    if(r.code()==429)throw new IOException("HTTP 429");
                    return new Response(r.code(),r.message(),r.headers().toMultimap(),
                        r.body()==null?"":r.body().string(),r.request().url().toString());
                }
            }
        }, new Localization("ru", "RU"), new ContentCountry("RU"));
    }
    public static final class Hit {
        public final String url,title,by,art;
        public final long seconds;
        Hit(InfoItem row){
            url=row.getUrl();title=row.getName();
            by=row instanceof StreamInfoItem s?s.getUploaderName():
                row instanceof PlaylistInfoItem p?p.getUploaderName():"";
            seconds=row instanceof StreamInfoItem s?s.getDuration():0;
            art=row.getThumbnails().stream().max(Comparator.comparingInt(Image::getHeight)).map(Image::getUrl).orElse(null);
        }
    }
    private static List<Hit> hits(List<? extends InfoItem> items,String kind){
        List<Hit> result=new ArrayList<>();
        for(InfoItem item:items){
            if(("Artist".equals(kind)&&item instanceof ChannelInfoItem)||
                ("Playlist".equals(kind)&&item instanceof PlaylistInfoItem)||
                ("Track".equals(kind)&&item instanceof StreamInfoItem))result.add(new Hit(item));
        }
        return result;
    }
    public static List<Hit> search(boolean youtube,String query,String kind)throws Exception{
        StreamingService service=youtube?ServiceList.YouTube:ServiceList.SoundCloud;
        String filter="Artist".equals(kind)?(youtube?"channels":"users"):
            "Playlist".equals(kind)?"playlists":(youtube?"videos":"tracks");
        var search=service.getSearchExtractor(query,Collections.singletonList(filter),"");
        search.fetchPage();
        return hits(search.getInitialPage().getItems(),kind);
    }
    // Only catalogue metadata. This path never opens the actual media.
    public static List<Hit> related(String url)throws Exception{
        var item=NewPipe.getServiceByUrl(url).getStreamExtractor(url);
        item.fetchPage();
        var rows=item.getRelatedItems();
        return rows==null?Collections.emptyList():hits(rows.getItems(),"Track");
    }
    public static List<Hit> expand(String url,boolean artist)throws Exception{
        var service=NewPipe.getServiceByUrl(url);
        if(artist){
            var channel=service.getChannelExtractor(url);
            channel.fetchPage();
            var tab=service.getChannelTabExtractor(channel.getTabs().get(0));
            tab.fetchPage();
            return hits(tab.getInitialPage().getItems(),"Track");
        }
        var playlist=service.getPlaylistExtractor(url);
        playlist.fetchPage();
        return hits(playlist.getInitialPage().getItems(),"Track");
    }
    public static final class Audio {
        public final String url,delivery;
        public final int bitrate;
        Audio(AudioStream s){
            url=s.getContent();delivery=s.getDeliveryMethod().name();bitrate=s.getAverageBitrate();
        }
    }
    public static List<Audio> audio(String url)throws Exception{
        var service=NewPipe.getServiceByUrl(url);
        if(service!=ServiceList.YouTube&&service!=ServiceList.SoundCloud)throw new IOException("Unknown service");
        var page=service.getStreamExtractor(url);
        page.fetchPage();
        List<Audio> result=new ArrayList<>();
        for(AudioStream s:page.getAudioStreams()){
            if(!s.isUrl()||!s.getContent().startsWith("https://"))continue;
            var method=s.getDeliveryMethod();
            if(method==DeliveryMethod.PROGRESSIVE_HTTP||method==DeliveryMethod.HLS||method==DeliveryMethod.DASH)
                result.add(new Audio(s));
        }
        result.sort((a,b)->Integer.compare(b.bitrate,a.bitrate));
        return result;
    }
}
