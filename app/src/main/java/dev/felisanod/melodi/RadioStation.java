package dev.felisanod.melodi;

import java.util.*;
import org.json.JSONObject;

/** Public station directory metadata from Radio Browser and the laut.fm API.
 * Persist only station IDs. Neither search nor opening the panel tunes a station. */
final class RadioStation {
    final String id,name,genre,detail,stream,metadata;
    private static final Map<String,RadioStation> stations=new LinkedHashMap<>();
    static {
        add("rising","Afrobeats Rising Radio","Afrobeats","Afropop & Amapiano",
            "https://radio.nitro-server.uk/listen/frobeatsisingadio/radio.mp3","https://radio.nitro-server.uk/api/nowplaying/frobeatsisingadio");
        add("hit-radio","Hit-Radio","Hits","Pop & chart hits",
            "https://hit-radio.stream.laut.fm/hit-radio","https://api.laut.fm/station/hit-radio/current_song");
        add("east","East Africa Radio FM","East Africa","Tanzania · Pop, sport & talk",
            "https://eatv.radioca.st/stream","");
        add("kizazi","KiZaZi Radio","East Africa","Bongo Flava & Afrobeats",
            "https://a4.asurahosting.com:8430/radio.mp3","");
        add("pop","Pop","Hits","International pop",
            "https://pop.stream.laut.fm/pop","https://api.laut.fm/station/pop/current_song");
        add("africahit","Africa Hit Radio","Afrobeats","Afrobeats & African hits",
            "https://streaming.radio.co/s9d16ca848/listen","");
        add("power","PowerHitz Power1","Hip-hop","Hip-hop & R&B",
            "https://live.powerhitz.com/1power","");
        add("piano","Amapiano FM","Amapiano","South Africa",
            "https://stream.zeno.fm/xs6zeac1ts8uv","");
        add("charts","Charts","Hits","Chart hits",
            "https://charts.stream.laut.fm/charts","https://api.laut.fm/station/charts/current_song");
        add("kisstz","Kiss FM Tanzania","East Africa","Tanzania",
            "https://s3.radio.co/sbe50ddddb/listen","");
        add("softlife","Softlife Afrofusion Radio","Afrobeats","Afro R&B & love songs",
            "https://a10.asurahosting.com:7540/radio.mp3","");
        add("southside","Southside Stereo","Amapiano","Hip-hop & Amapiano",
            "https://radio.southsidestereo.co.za/listen/southsidestereo/radio.mp3","https://radio.southsidestereo.co.za/api/nowplaying/southsidestereo");
        add("bigfm","bigFM Afrobeats","Afrobeats","Afrobeats & dancehall",
            "https://stream.bigfm.de/dancehall/mp3-128/radio-browser","");
        add("kisske","Kiss FM 100","East Africa","Kenya · Hip-hop & R&B",
            "https://atunwadigital.streamguys1.com/kiss100fm","");
        add("top40","Top 40","Hits","Top 40 & throwbacks",
            "https://top40.stream.laut.fm/top40","https://api.laut.fm/station/top40/current_song");
        add("efm","E-FM Radio","East Africa","Tanzania",
            "https://efmradio-atunwadigital.streamguys1.com/efmradio","");
        add("bantz","Bantz Radio","Afrobeats","Lagos · Afrobeats & hip-hop",
            "https://radio.bantz.tv/live.mp3","");
        add("1live","1LIVE RnB & Hip Hop","Hip-hop","R&B & hip-hop",
            "https://wdr-1live-hiphoprnb.icecast.wdr.de/wdr/1live/hiphoprnb/mp3/128/stream.mp3","");
        add("afri","AfriOnde Afrobeat","Afrobeats","Afropop & Amapiano",
            "https://live.afrionde.fr/afrionde8","");
        add("fumba","Fumba Town Radio","East Africa","Zanzibar · Pop & community",
            "https://stream.perspektiveausland.app/listen/fumba_town_radio/radio.mp3","https://stream.perspektiveausland.app/api/nowplaying/fumba_town_radio");
        add("city","City HipHop R&B","Hip-hop","Hip-hop & R&B",
            "https://play.global.audio/cityrabhi.aac","");
        add("hits1","Hits 1","Hits","Pop & dance",
            "https://radio7.pro-fhi.net/radio/9006/hits1hd","");
        add("hits","Hits","Hits","Pop, dance & rock",
            "https://hits.stream.laut.fm/hits","https://api.laut.fm/station/hits/current_song");
        add("drums","Drums Radio","Amapiano","Afro house & dance",
            "https://uksoutha.streaming.broadcast.radio/drums-radio","");
    }
    private RadioStation(String key,String name,String genre,String detail,String stream,String metadata){
        this.id="radio:"+key;this.name=name;this.genre=genre;this.detail=detail;
        this.stream=stream;this.metadata=metadata;
    }
    private static void add(String key,String name,String genre,String detail,String stream,String metadata){
        RadioStation s=new RadioStation(key,name,genre,detail,stream,metadata);
        stations.put(s.id,s);
    }
    static RadioStation get(String key){return stations.get(key);}
    static boolean isRadio(String key){return stations.containsKey(key);}
    static Collection<RadioStation> all(){return Collections.unmodifiableCollection(stations.values());}
    boolean matches(String group,String query){
        if(!group.equals("All")&&!genre.equals(group))return false;
        String text=(name+" "+genre+" "+detail).toLowerCase(Locale.ROOT).replace("-","");
        for(String word:query.toLowerCase(Locale.ROOT).trim().replace("-","").split("\\s+"))
            if(!text.contains(word))return false;
        return true;
    }
    String currentSong()throws Exception{
        return metadata.isEmpty()?"":parseTitle(new JSONObject(Streams.text(metadata)));
    }
    static String parseTitle(JSONObject item){
        JSONObject now=item.optJSONObject("now_playing");
        if(now!=null){
            if(!item.optBoolean("is_online",true))return "";
            JSONObject song=now.optJSONObject("song");
            return song==null?"":sanitize(song.optString("text",""));
        }
        if(!"song".equals(item.optString("type")))return "";
        JSONObject artist=item.optJSONObject("artist");
        String who=artist==null?"":artist.optString("name",""),title=item.optString("title","");
        return title.isEmpty()?"":sanitize(who.isEmpty()?title:who+" · "+title);
    }
    private static String sanitize(String title){
        String cleaned=title.replaceAll("\\s+"," ").trim();
        return cleaned.substring(0,Math.min(cleaned.length(),160));
    }
}
