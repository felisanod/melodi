package dev.felisanod.melodi;
import org.json.*;
import java.util.*;
import java.io.*;
public class Checks {
    public static void main(String[] args)throws Exception{
        String base="https://example.org/sets/mix.m3u";
        Map<String,String> list=Streams.playlist(base,"#EXTM3U\r\n#EXTINF:0,Song\r\n../track.mp3\ntrack2.ogg");
        if(!"Song".equals(list.get("https://example.org/track.mp3"))||list.size()!=2)throw new AssertionError();
        for(String bad:new String[]{"http://example.org/file","file:///data/private","https://user:password@example.com/song","#EXT-X-VERSION:3\na.ts"}){
            try{Streams.playlist(base,bad);throw new AssertionError();}catch(IOException ok){}
        }
        Map<String,String> results=new HashMap<>();
        Catalog.walk(new JSONObject("{\"musicTwoRowItemRenderer\":{\"title\":{\"runs\":[{\"text\":\"Album\"}]},\"navigationEndpoint\":{\"browseEndpoint\":{\"browseId\":\"123\"}}}}"),results);
        if(!"Album".equals(results.get("b123")))throw new AssertionError();
        System.out.println("Playlist parsing, scheme validation and metadata fixture passed");
        if(args.length>0){
            if(!Lyrics.lookup(new Lyrics.Track("Melodi QA fixture 64b2aa","Melodi test fixture"),19000,Streams::text).isEmpty())throw new AssertionError();
            System.out.println("Live synthetic no-match passed");
            System.out.println("Radio metadata entries: "+Catalog.load("jNQXAC9IVRw",-3).size());
            System.out.println("Suggestions: "+Catalog.load("jazz",-2).size());
            for(String id:new String[]{"FEmusic_charts","FEmusic_explore","jazz"}){
                try{System.out.println(id+" results: "+Catalog.load(id,id.equals("jazz")?0:-1).size());}
                catch(Exception ex){System.out.println(ex);}
            }
        }
    }
}
