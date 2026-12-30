package dev.felisanod.melodi;

import java.io.*;
import java.util.*;
import org.json.*;

public class OnlineChecks {
    public static void main(String[] args)throws Exception{
        Set<String> seen=new HashSet<>();
        List<OnlineMusic> tracks=OnlineMusic.featured(new FileInputStream(args[0]));
        if(tracks.size()<100||!tracks.get(0).matches("rainbows world"))throw new AssertionError("Search");
        for(OnlineMusic t:tracks){
            if(!seen.add(t.url)||t.title.isEmpty()||t.artist.isEmpty()||t.seconds<=0)throw new AssertionError("Bad track");
        }
        String cdn="https://cdn.freesound.org/previews/11/11234_5678-hq.mp3";
        JSONObject valid=new JSONObject().put("url",cdn).put("artist","Fixture").put("title","Online test")
            .put("duration",127500).put("source","freesound").put("license","cc0").put("mature",false);
        JSONArray rows=new JSONArray().put(valid).put(valid);
        for(String key:new String[]{"source","url","license","duration","mature","title"}){
            JSONObject invalid=new JSONObject(valid.toString());
            invalid.put("url",cdn.replace("5678","12"+rows.length()));
            invalid.remove(key);
            rows.put(invalid);
        }
        if(OnlineMusic.parse(new JSONObject().put("results",rows).toString()).size()!=1)
            throw new AssertionError("Unexpected search result");
        for(String bad:new String[]{"http://cdn.freesound.org/previews/11/11234_5678-hq.mp3",
            "https://archive.org/download/freepd/../other/song.mp3","https://archive.org.evil.com/download/freepd/example.mp3",
            "https://archive.org/download/other/something.mp3"})
            if(OnlineMusic.trusted(bad))throw new AssertionError("Bad URL accepted");
        System.out.println(tracks.size()+" unique streams, backup hosts, filtering and search checks passed");
        if(args.length>1){
            List<OnlineMusic> live=OnlineMusic.search("jazz");
            if(live.isEmpty())throw new AssertionError("Live results empty");
            System.out.println("Live CC0 search found "+live.size()+" tracks");
        }
    }
}
