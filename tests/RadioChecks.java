package dev.felisanod.melodi;

import java.io.*;
import java.util.*;
import org.json.*;

/** Local directory checks only. No test requests broadcast audio. */
public final class RadioChecks {
    static void check(boolean valid,String msg){if(!valid)throw new AssertionError(msg);}
    public static void main(String[] args)throws Exception{
        Directory d=new Directory(new FileInputStream(args[0]));
        List<String> all=d.select("","",""),east=d.select("EA","",""),tz=d.select("TZ","","");
        check(all.size()==122&&east.size()==104&&tz.size()==45,"Station counts");
        check(new HashSet<>(all).size()==all.size()&&tz.get(0).equals("radio:east"),"Identity and order");
        check(!east.contains("radio:pop")&&east.contains("radio:simba"),"Regional selection");
        for(String cc:Directory.REGIONS.keySet())check(!d.select(cc,"","").isEmpty(),"Missing "+cc);
        for(String genre:Directory.GENRES){
            check(!d.select("TZ",genre,"").isEmpty(),"Missing "+genre);
            check(!d.select("TZ","",Directory.style(genre,true)).isEmpty(),"Kiswahili query");
        }
        check(d.select("TZ","Music","Bongo Flava").contains("radio:clouds"),"Bongo Flava");
        check(d.select("","News","TAIFA habari").contains("radio:taifa"),"Swahili");
        check(d.select("","Music","Zanzibar").contains("radio:fumba"),"City");
        check(d.select("","Music","eFM dar").contains("radio:efm"),"Hyphenation");
        check(d.select("KE","","Kiss").equals(Collections.singletonList("radio:kisske")),"Country filter");
        check(d.select("CD","","ndule").contains("radio:ndule"),"Accents");
        check(d.select("TZ","","Radio Simba").isEmpty(),"Wrong country");
        List<String> migrated=d.restore("[\"radio:east\",\"yt:old\",\"content://old\",\"radio:east\",\"radio:pop\"]");
        check(migrated.equals(Arrays.asList("radio:east","radio:pop")),"Saved migration");
        check(d.restore("invalid").isEmpty(),"Invalid preferences");
        check("radio:east".equals(Directory.adjacent(migrated,"radio:pop",1)),"Next wraps");
        check("radio:pop".equals(Directory.adjacent(migrated,"radio:east",-1)),"Previous wraps");
        check(Directory.adjacent(Collections.emptyList(),"radio:east",1)==null,"Empty queue");
        int metadata=0;
        for(String id:all){
            RadioStation s=d.get(id);
            File image=new File(new File(args[0]).getParentFile(),"logos/"+s.logo);
            check(image.isFile()&&image.length()>0,"Missing artwork for "+id);
            check(!s.description(true).isEmpty()&&!s.description(false).isEmpty(),"Station subtitle");
            check(s.stream.startsWith("https://")&&!s.stream.contains("zt="),"Persistent HTTPS");
            if(!s.metadata.isEmpty()){
                check(s.metadata.contains("/api/nowplaying/")||s.metadata.endsWith("/current_song"),"Title endpoint");
                metadata++;
            }
        }
        check(metadata==8,"Metadata coverage");
        JSONObject song=new JSONObject().put("type","song").put("title","Fixture\n Title")
            .put("artist",new JSONObject().put("name","Example"));
        check("Example · Fixture Title".equals(RadioStation.parseTitle(song)),"laut.fm format");
        check(RadioStation.parseTitle(song.put("type","ad")).isEmpty(),"Ignore ad");
        JSONObject azura=new JSONObject().put("now_playing",new JSONObject().put("song",new JSONObject().put("text","Test metadata")));
        check("Test metadata".equals(RadioStation.parseTitle(azura)),"AzuraCast format");
        check(RadioStation.parseTitle(azura.put("is_online",false)).isEmpty(),"Offline station");
        for(String url:new String[]{"http://example.com","https://name@example.com","file://example.com"}){
            try{Streams.checked(url);throw new AssertionError("Unsafe URL accepted");}catch(IOException expected){}
        }
        System.out.println("PASS: "+all.size()+" stations, "+east.size()+" regional, "+tz.size()+" Tanzanian");
        System.out.println("Directory, genre and bilingual search, migration, queue, metadata and URL checks passed");
    }
}
