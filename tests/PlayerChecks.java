package dev.felisanod.melodi;

import java.util.*;
import org.json.*;

public final class PlayerChecks {
    static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
    }
    static JSONObject item(String title,String artist,int duration,String data)throws Exception{
        return new JSONObject().put("trackName",title).put("artistName",artist).put("duration",duration).put("syncedLyrics",data);
    }
    public static void main(String[] args)throws Exception{
        List<String> mixed=Arrays.asList("a","video","b","video2");
        java.util.function.Predicate<String> audio=k->!k.startsWith("video");
        check("b".equals(AudioQueue.next(mixed,"a",1,false,audio)),"skip foreground-only item");
        check("video".equals(AudioQueue.next(mixed,"a",1,false,k->true)),"visible foreground item");
        check(AudioQueue.next(mixed,"b",1,false,audio)==null,"end without wrap");
        check("a".equals(AudioQueue.next(mixed,"b",1,true,audio)),"next wraps");
        check("b".equals(AudioQueue.next(mixed,"a",-1,true,audio)),"previous wraps");
        check("b".equals(AudioQueue.next(mixed,"removed",-1,true,audio)),"previous after removal");
        check(AudioQueue.next(mixed,"removed",1,false,audio)==null,"removed current track");
        check(AudioQueue.next(mixed,"a",1,true,k->false)==null,"no background tracks");
        check(AudioQueue.next(Collections.emptyList(),"a",1,true,audio)==null,"empty queue");
        System.out.println("Mixed queue eligibility, wrap, removal and end-of-queue checks passed");
        String id="Ab-12345_XY";
        check(YoutubeId.from("https://music.youtube.com/watch?v="+id+"&list=abc").equals(id),"music link");
        check(YoutubeId.from("https://youtu.be/"+id+"?t=5").equals(id),"share link");
        check(YoutubeId.from("https://example.com/watch?v="+id).isEmpty(),"host");
        check(YoutubeId.from("https://www.youtube.com/watch?v="+id+"%27").isEmpty(),"invalid ID");
        check(!YoutubeId.valid("yt:undefined"),"invalid key");
        TreeMap<Integer,String> lrc=Lyrics.parse("[offset:+150]\r\n[00:01.5][00:03.050]Step A\n[00:02:20]Step B\n[01:00]\n[00:99]invalid");
        check(lrc.size()==4&&lrc.firstKey()==1350&&lrc.lastKey()==59850,"global offset");
        check("Step B".equals(lrc.floorEntry(2050).getValue()),"timestamp");
        check("Step A".equals(lrc.floorEntry(3100).getValue()),"repeated stamp");
        check(lrc.floorEntry(1000)==null,"seek to intro");
        check("Step A".equals(lrc.floorEntry(1900).getValue()),"seek back");
        Lyrics.Track track=Lyrics.Track.from("Fixture (Official Audio)\nSong • Test Artist & Guest • Test Album • 2:00");
        check(track.artist.equals("Test Artist")&&track.title.equals("Fixture"),"metadata");
        JSONArray items=new JSONArray().put(item("Fixture","Other",120,"[00:00]incorrect"))
            .put(item("Fixture","Test Artist",110,"[00:00]long intro"))
            .put(item("Fixture","Test Artist",119,"[00:00]best"))
            .put(item("Fixture","Test Artist",120,"untimed"))
            .put(item("Fixture Remix","Test Artist",120,"[00:00]remix"));
        check("best".equals(Lyrics.choose(items,track,120000).get(0)),"closest match");
        check(Lyrics.choose(items,track,180000).isEmpty(),"different version");
        check(Lyrics.Track.from("Test Artist - Fixture (Official Video)").label().equals("Test Artist - Fixture"),"video");
        System.out.println("Player links, LRC fractions, offsets, seeks, metadata cleanup and matching passed");
    }
}
