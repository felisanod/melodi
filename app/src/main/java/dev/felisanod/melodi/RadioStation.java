package dev.felisanod.melodi;

import java.util.*;
import java.text.Normalizer;
import org.json.*;

/** A directory record, never a recording. Only stable IDs go into preferences. */
final class RadioStation {
    final String id,name,region,city,stream,metadata,logo;
    final boolean darkLogo;
    final List<String> genres;
    private final String searchTerms;

    RadioStation(JSONObject row) throws Exception {
        id=row.getString("id");
        name=row.getString("name");
        logo=row.getString("logo");
        darkLogo=row.optBoolean("darkLogo",false);
        if(!logo.matches("[a-z0-9-]+[.](png|jpg|webp)")||!id.equals("radio:"+logo.substring(0,logo.lastIndexOf('.'))))
            throw new JSONException("Logo does not match station "+id);
        region=row.getString("region");
        city=row.getString("city");
        stream=Streams.checked(row.getString("url")).toString();
        metadata=row.optString("metadata","");
        if(!metadata.isEmpty()) Streams.checked(metadata);
        JSONArray list=row.getJSONArray("genres");
        List<String> tags=new ArrayList<>();
        for(int i=0;i<list.length();i++){
            String tag=list.getString(i);
            if(!Directory.GENRES.contains(tag)) throw new JSONException("Unknown genre");
            tags.add(tag);
        }
        if(tags.isEmpty()||!id.matches("radio:[a-z0-9-]+")||!Directory.REGIONS.containsKey(region)
            ||name.trim().isEmpty()) throw new JSONException("Invalid station");
        genres=Collections.unmodifiableList(tags);
        StringBuilder s=new StringBuilder(name).append(' ').append(city).append(' ').append(region)
            .append(' ').append(Directory.REGIONS.get(region)).append(' ').append(row.optString("keywords",""));
        for(String tag:genres) s.append(' ').append(tag).append(' ').append(Directory.style(tag,true));
        searchTerms=normalize(s.toString());
    }

    static String normalize(String text){
        return Normalizer.normalize(text,Normalizer.Form.NFD).toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]","");
    }
    boolean matches(String[] tokens){
        for(String word:tokens) if(!searchTerms.contains(word)) return false;
        return true;
    }
    String description(boolean sw){
        String location=city.isEmpty()?Directory.region(region,sw):city;
        return location+"  ·  "+Directory.style(genres.get(0),sw);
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
