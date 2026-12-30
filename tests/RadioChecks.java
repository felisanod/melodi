package dev.felisanod.melodi;

import java.util.*;
import org.json.JSONObject;

/** Station directory and title feeds. No request in this test uses an audio URL. */
public final class RadioChecks {
    static void check(boolean valid,String message){
        if(!valid)throw new AssertionError(message);
    }
    public static void main(String[] args)throws Exception{
        Set<String> urls=new HashSet<>(),genres=new HashSet<>();
        List<String> ids=new ArrayList<>();
        int feeds=0,reachable=0;
        boolean live=args.length>0&&"live".equals(args[0]);
        for(RadioStation station:RadioStation.all()){
            check(RadioStation.get(station.id)==station&&station.id.startsWith("radio:"),"Invalid key");
            ids.add(station.id);
            genres.add(station.genre);
            check(urls.add(Streams.checked(station.stream).toString()),"Duplicate station");
            check(station.matches(station.genre,"")&&station.matches("All",station.name),"Search by name");
            if(!station.metadata.isEmpty()){
                feeds++;
                String path=Streams.checked(station.metadata).getPath();
                check(path.endsWith("/current_song")||path.startsWith("/api/nowplaying/"),"Unexpected feed");
                if(live){
                    try{station.currentSong();reachable++;}
                    catch(Exception e){System.out.println("Title feed unavailable for "+station.id+": "+e);}
                }
            }
        }
        check(ids.size()==24&&genres.size()==5&&feeds==8,"Incomplete directory");
        check(!RadioStation.isRadio("radio:unknown")&&!RadioStation.isRadio("radio:https://example.org"),"Invalid station");
        check(RadioStation.get("radio:kizazi").matches("East Africa","flava BONGO"),"Style query");
        check(!RadioStation.get("radio:kizazi").matches("Hits","bongo"),"Genre filter");
        check(RadioStation.get("radio:power").matches("All","hiphop"),"Hyphenated style");
        check(ids.get(0).equals(AudioQueue.next(ids,ids.get(ids.size()-1),1,true,RadioStation::isRadio)),"Wrap stations");
        JSONObject song=new JSONObject().put("type","song").put("title","Fixture\n Title")
            .put("artist",new JSONObject().put("name","Example"));
        check("Example · Fixture Title".equals(RadioStation.parseTitle(song)),"laut.fm format");
        check(RadioStation.parseTitle(song.put("type","ad")).isEmpty(),"Ignore ad");
        JSONObject azura=new JSONObject().put("now_playing",new JSONObject().put("song",new JSONObject().put("text","Test metadata")));
        check("Test metadata".equals(RadioStation.parseTitle(azura)),"AzuraCast format");
        check(RadioStation.parseTitle(azura.put("is_online",false)).isEmpty(),"Ignore offline station");
        System.out.println("Radio directory, filters, station queue and metadata fixtures passed");
        if(live){
            System.out.println("Radio metadata feeds responding: "+reachable+"/"+feeds);
            check(reachable>0,"No station metadata available");
        }
    }
}
