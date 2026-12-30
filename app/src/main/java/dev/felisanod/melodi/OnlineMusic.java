package dev.felisanod.melodi;

import org.json.*;
import java.io.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Track metadata only. Android streams the selected recording from its original host. */
final class OnlineMusic {
    final String url,title,artist,genre,backup;
    final int seconds;
    private OnlineMusic(String url,String title,String artist,String genre,int seconds,String backup){
        this.url=url;this.title=title;this.artist=artist;this.genre=genre;this.seconds=seconds;this.backup=backup;
    }
    static boolean trusted(String url){
        return url!=null&&(url.matches("https://archive\\.org/download/(freepd|abook-music-freepd-cc0|holizna-cc-0-cosmic-waves)/[A-Za-z0-9_./%~-]+\\.mp3")
            ||url.matches("https://cdn\\.freesound\\.org/previews/[0-9]+/[0-9]+_[0-9]+-hq\\.mp3"))
            &&!url.contains("..")&&!url.toLowerCase(Locale.ROOT).contains("%2e");
    }
    static List<OnlineMusic> featured(InputStream input)throws Exception{
        StringBuilder json=new StringBuilder();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))){
            String line;while((line=reader.readLine())!=null)json.append(line);
        }
        JSONArray rows=new JSONArray(json.toString());
        List<OnlineMusic> tracks=new ArrayList<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            String link=row.getString("url"),backup=row.optString("backup");
            if(!trusted(link)||(!backup.isEmpty()&&!trusted(backup)))throw new IOException("Invalid music source");
            tracks.add(new OnlineMusic(link,row.getString("title"),row.getString("artist"),
                row.getString("genre"),row.getInt("seconds"),backup));
        }
        return tracks;
    }
    boolean matches(String query){
        String text=(title+" "+artist+" "+genre).toLowerCase(Locale.ROOT);
        for(String word:query.toLowerCase(Locale.ROOT).trim().split("\\s+"))if(!text.contains(word))return false;
        return true;
    }
    static List<OnlineMusic> search(String query)throws Exception{
        String q=URLEncoder.encode(query+" music","UTF-8");
        return parse(Streams.text("https://api.openverse.org/v1/audio/?source=freesound&license=cc0&length=medium&q="+q+"&page_size=20"));
    }
    static List<OnlineMusic> parse(String response)throws Exception{
        JSONArray items=new JSONObject(response).getJSONArray("results");
        Map<String,OnlineMusic> tracks=new LinkedHashMap<>();
        for(int i=0;i<items.length();i++){
            JSONObject row=items.optJSONObject(i);
            if(row==null||!"cc0".equals(row.optString("license"))||!"freesound".equals(row.optString("source"))
                ||row.optBoolean("mature",true)||row.isNull("title"))continue;
            String link=row.optString("url"),title=row.optString("title").trim();
            int seconds=row.optInt("duration")/1000;
            if(!trusted(link)||!link.startsWith("https://cdn.freesound.org/")||seconds<60||title.isEmpty())continue;
            String artist=row.isNull("creator")?"Freesound":row.optString("creator");
            tracks.put(link,new OnlineMusic(link,title,artist,"CC0",seconds,""));
        }
        return new ArrayList<>(tracks.values());
    }
}
