package dev.felisanod.melodi;

import java.util.*;
import java.util.regex.*;
import java.net.URLEncoder;
import java.text.Normalizer;
import org.json.*;

/** Matching and timestamp math shared by local audio and the YouTube player. */
final class Lyrics {
    private static final Pattern STAMP=Pattern.compile("\\[(\\d{1,3}):([0-5]\\d)(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern OFFSET=Pattern.compile("(?i)\\[offset:\\s*([+-]?\\d{1,6})\\s*\\]");
    static TreeMap<Integer,String> parse(String text){
        TreeMap<Integer,String> result=new TreeMap<>();
        Matcher global=OFFSET.matcher(text);
        int offset=global.find()?Integer.parseInt(global.group(1)):0;
        for(String row:text.split("\\r?\\n")){
            Matcher m=STAMP.matcher(row);
            String words=STAMP.matcher(row).replaceAll("").replaceAll("<\\d+:\\d{2}[.:]\\d{1,3}>","").trim();
            while(m.find()){
                String f=m.group(3);
                int ms=Integer.parseInt(m.group(1))*60000+Integer.parseInt(m.group(2))*1000+
                    (f==null?0:Integer.parseInt((f+"000").substring(0,3)));
                result.put(Math.max(0,ms-offset),words);
            }
        }
        return result;
    }
    static String normalize(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFKD).toLowerCase(Locale.ROOT)
            .replaceAll("[^\\p{L}\\p{N}]","");
    }

    static final class Track {
        final String title,artist;
        Track(String title,String artist){
            this.title=title.replaceAll("(?i)\\s*[(\\[]\\s*(?:official|lyric|audio|visuali[sz]er|music video|ft\\.|feat\\.)[^)\\]]*[)\\]]","")
                .replaceFirst("(?i)\\s+(?:feat\\.?|ft\\.?)\\s+.+$","").trim();
            this.artist=artist.replaceFirst("(?i)\\s+-\\s+Topic$","").split("(?i)\\s*(?:,|&|•|\\s+feat\\.?\\s+|\\s+ft\\.?\\s+)\\s*",2)[0].trim();
        }
        static Track from(String description){
            String[] parts=description.split("\\n",2);
            String name=parts[0].trim(),artist="";
            if(parts.length==2){
                for(String el:parts[1].split("[•·]")){
                    String word=el.trim();
                    if(!word.isEmpty()&&!word.matches("(?i)song|video|single|album|explicit|audio|music video|\\d+:\\d+|.* views?")){
                        artist=word;break;
                    }
                }
            }
            String[] split=name.split("\\s+[-–—]\\s+",2);
            if(split.length==2&&(artist.isEmpty()||normalize(artist).startsWith(normalize(split[0])))){
                artist=split[0];name=split[1];
            }
            return new Track(name,artist);
        }
        String label(){return artist.isEmpty()?title:artist+" - "+title;}
    }

    interface Source { String fetch(String query)throws Exception; }
    static synchronized TreeMap<Integer,String> lookup(Track track,int durationMs,Source source)throws Exception{
        if(normalize(track.title).isEmpty())return new TreeMap<>();
        String query="https://lrclib.net/api/search?track_name="+URLEncoder.encode(track.title,"UTF-8");
        if(!track.artist.isEmpty())query+="&artist_name="+URLEncoder.encode(track.artist,"UTF-8");
        return choose(new JSONArray(source.fetch(query)),track,durationMs);
    }
    static TreeMap<Integer,String> choose(JSONArray hits,Track wanted,int durationMs){
        TreeMap<Integer,String> best=new TreeMap<>();
        int bestCost=Integer.MAX_VALUE;
        String title=normalize(wanted.title),artist=normalize(wanted.artist);
        for(int i=0;i<hits.length();i++){
            JSONObject row=hits.optJSONObject(i);
            if(row==null||row.isNull("syncedLyrics"))continue;
            Track candidate=new Track(row.optString("trackName"),row.optString("artistName"));
            if(!title.equals(normalize(candidate.title)))continue;
            String singer=normalize(candidate.artist);
            if(!artist.isEmpty()&&!artist.equals(singer))continue;
            int length=(int)Math.round(row.optDouble("duration",0)*1000);
            int diff=durationMs>0&&length>0?Math.abs(length-durationMs):12000;
            if(diff>(artist.isEmpty()?3000:15000)||diff>=bestCost)continue;
            TreeMap<Integer,String> lines=parse(row.optString("syncedLyrics"));
            if(lines.isEmpty())continue;
            best=lines;bestCost=diff;
        }
        return best;
    }
}
