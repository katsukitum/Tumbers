package app.tumbers.pipe;

import okhttp3.*;
import org.junit.*;
import java.util.List;
import java.util.concurrent.TimeUnit;
public class LiveTest{
    final OkHttpClient client=new OkHttpClient.Builder().callTimeout(18,TimeUnit.SECONDS).build();
    @Before public void init(){
        Assume.assumeTrue(Boolean.getBoolean("live"));
        Pipe.init(client);
    }
    @Test public void blenderMetadataAndHead(){probe("https://www.youtube.com/watch?v=YE7VzlLtp-4",false);}
    @Test public void radioMetadata() throws Exception {
        // Public non-music examples. Only request recommendation metadata.
        int total = 0;
        for (String page : new String[]{
            "https://soundcloud.com/nasa/apollo-11-thats-one-small-step-for-a-man",
            "https://www.youtube.com/watch?v=jNQXAC9IVRw"
        }) {
            boolean youtube = page.contains("youtube.com");
            String name = youtube ? "YouTube" : "SoundCloud";
            List<Pipe.Hit> related;
            try {
                related = Pipe.related(page);
            } catch (Exception unavailable) {
                System.out.println(name + " related " + unavailable.getClass().getSimpleName());
                related = java.util.Collections.emptyList();
            }
            System.out.println(name + " related rows: " + related.size());
            if (related.isEmpty()) {
                related = Pipe.search(youtube, youtube ? "zoo elephant facts" : "NASA Apollo speech", "Track");
                System.out.println(name+" search rows: "+related.size());
            }
            Assert.assertTrue(name,related.stream().anyMatch(row -> !row.url.isEmpty() && !row.title.isEmpty()));
            total += related.size();
        }
        Assert.assertTrue(total > 1);
    }
    @Test public void zooRange()throws Exception{range("jNQXAC9IVRw");}
    @Test public void snowRange()throws Exception{range("LeAltgu_pbM");}
    @Test public void speechRange()throws Exception{range("naFUKwxI3JI");}
    void range(String id)throws Exception{
        var stream=Pipe.audio("https://www.youtube.com/watch?v="+id).stream()
            .filter(a->a.delivery.equals("PROGRESSIVE_HTTP")).findFirst().orElseThrow();
        for(int size:new int[]{1025,65536}){
            var request=new Request.Builder().url(stream.url).header("User-Agent",YouTubeClientConfig.AGENT)
                .header("Range","bytes=0-"+(size-1)).build();
            try(var r=client.newCall(request).execute()){
                System.out.println(id+" HTTP "+r.code()+" "+r.header("Content-Type"));
                Assert.assertTrue(r.code()==200||r.code()==206);
                Assert.assertTrue(r.header("Content-Type","").startsWith("audio/"));
                if(r.code()==206)Assert.assertTrue(r.header("Content-Range","").startsWith("bytes 0-"));
                byte[] data=r.body().source().readByteArray(size);
                Assert.assertTrue((data[0]==0x1a && data[1]==0x45 && data[2]==(byte)0xdf && data[3]==(byte)0xa3)
                    || new String(data,4,4,java.nio.charset.StandardCharsets.US_ASCII).equals("ftyp"));
                System.out.println("Bytes read: "+data.length);
            }
        }
    }
    @Test public void dashManifest()throws Exception{
        var request=new Request.Builder().url("https://dash.akamaized.net/akamai/bbb_30fps/bbb_30fps.mpd").build();
        try(var r=client.newCall(request).execute()){
            System.out.println("DASH manifest HTTP "+r.code());
            Assert.assertEquals(200,r.code());
            String xml=r.body().string();
            Assert.assertTrue(xml.contains("<MPD") && xml.contains("audio/mp4"));
        }
    }
    @Test public void nasaSpeechHls(){probe("https://soundcloud.com/nasa/apollo-11-thats-one-small-step-for-a-man",true);}
    void probe(String page,boolean hls){
        try {
            long start=System.nanoTime(); var stream=Pipe.audio(page).stream().filter(a->!hls||a.delivery.equals("HLS")).findFirst();
            Assert.assertTrue("No eligible audio",stream.isPresent());
            var selected=stream.get(); System.out.println("Resolution ms "+(System.nanoTime()-start)/1000000);
            var b=new Request.Builder().header("User-Agent",Pipe.AGENT).url(selected.url);
            if(!hls)b.head();
            try(var r=client.newCall(b.build()).execute()){
                System.out.println(selected.delivery+" HTTP "+r.code()+" "+r.header("Content-Type"));
                Assert.assertEquals(200,r.code());
                if(hls){
                    String playlist=r.body().string().trim();
                    Assert.assertTrue(playlist.startsWith("#EXTM3U"));
                    String relative=playlist.lines().map(String::trim).filter(x->!x.isBlank()&&!x.startsWith("#")).findFirst().orElseThrow();
                    Assert.assertTrue(playlist.contains("#EXTINF:"));
                    var segment=r.request().url().resolve(relative);
                    Assert.assertTrue(segment!=null&&segment.isHttps());
                    try(var chunk=client.newCall(new Request.Builder().header("User-Agent",Pipe.AGENT).url(segment).build()).execute()){
                        System.out.println("HLS segment HTTP "+chunk.code()+" "+chunk.header("Content-Type"));
                        Assert.assertEquals(200,chunk.code());
                        Assert.assertTrue(chunk.peekBody(256).bytes().length>0);
                    }
                }
                else Assert.assertTrue(String.valueOf(r.header("Content-Type")).startsWith("audio/"));
            }
        }catch(Exception e){
            Throwable t=e;
            while(t.getCause()!=null)t=t.getCause();
            Assert.fail(t.getClass().getSimpleName()+" "+String.valueOf(t.getMessage()).replaceAll("https?://[^ ]+","[url]").substring(0,Math.min(90,String.valueOf(t.getMessage()).replaceAll("https?://[^ ]+","[url]").length())));
        }
    }
}


