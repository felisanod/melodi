package dev.felisanod.melodi;

import org.json.*;
import java.util.*;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;

// Corresponds to src/lib/innertube.server.ts. Only request catalog metadata.
final class Catalog {
    static final String VERSION="1.20240403.01.00";
    static final String[] FILTERS={"","EgWKAQIIAWoKEAkQBRAKEAMQBA==","EgWKAQIYAWoKEAkQChAFEAMQBA==",
            "EgWKAQIgAWoKEAkQChAFEAMQBA==","Eg-KAQwIABAAGAAgACgBMABqChAEEAMQCRAFEAo=","EgWKAQIQAWoKEAkQChAFEAMQBA=="};
    static LinkedHashMap<String,String> load(String query,int filter)throws Exception{
        JSONObject client=new JSONObject().put("clientName","WEB_REMIX").put("clientVersion",VERSION).put("hl","en").put("gl","US");
        JSONObject body=new JSONObject().put("context",new JSONObject().put("client",client));
        if(filter==-3){
            body.put("videoId",query).put("playlistId","RDAMVM"+query).put("isAudioOnly",true)
                .put("enablePersistentPlaylistPanel",true).put("params","wAEB");
        }else body.put(filter==-2?"input":filter<0?"browseId":"query",query);
        if(filter>0)body.put("params",FILTERS[filter]);
        String base="https://music.youtube.com";
        HttpsURLConnection c=(HttpsURLConnection)new URL(base+"/youtubei/v1/"+(filter==-3?"next":filter==-2?"music/get_search_suggestions":filter<0?"browse":"search")+"?prettyPrint=false").openConnection();
        try{
            c.setDoOutput(true);c.setRequestMethod("POST");c.setConnectTimeout(12000);c.setReadTimeout(20000);
            c.setRequestProperty("Content-Type","application/json");
            c.setRequestProperty("X-YouTube-Client-Name","67");
            c.setRequestProperty("X-YouTube-Client-Version",VERSION);
            c.setRequestProperty("Origin",base);c.setRequestProperty("Referer",base+"/");
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));}
            try(InputStream in=c.getInputStream()){
                ByteArrayOutputStream buf=new ByteArrayOutputStream();
                byte[] block=new byte[16384]; int n;
                while((n=in.read(block))!=-1){
                    if(buf.size()+n>12000000)throw new IOException();
                    buf.write(block,0,n);
                }
                LinkedHashMap<String,String> results=new LinkedHashMap<>();
                walk(new JSONObject(buf.toString("UTF-8")).opt("contents"),results);
                return results;
            }
        }finally{c.disconnect();}
    }
    static JSONObject child(JSONObject obj,String key){
        JSONObject val=obj.optJSONObject(key);
        return val==null?new JSONObject():val;
    }
    static JSONObject column(JSONObject row,int i){
        JSONArray a=row.optJSONArray("flexColumns");
        if(a==null||a.optJSONObject(i)==null)return new JSONObject();
        return child(child(a.optJSONObject(i),"musicResponsiveListItemFlexColumnRenderer"),"text");
    }
    static String text(JSONObject obj){
        JSONArray runs=obj.optJSONArray("runs");
        if(runs==null)return obj.optString("simpleText");
        StringBuilder s=new StringBuilder();
        for(int i=0;i<runs.length();i++)if(runs.optJSONObject(i)!=null)s.append(runs.optJSONObject(i).optString("text"));
        return s.toString();
    }
    static void walk(Object node,Map<String,String> results){
        if(results.size()>=100)return;
        if(node instanceof JSONArray){
            JSONArray a=(JSONArray)node;
            for(int i=0;i<a.length();i++)walk(a.opt(i),results);
        }else if(node instanceof JSONObject){
            JSONObject obj=(JSONObject)node;
            for(Iterator<String> it=obj.keys();it.hasNext();){
                String k=it.next();
                if(k.equals("searchSuggestionRenderer")){
                    String value=text(child(child(obj,k),"suggestion"));
                    if(!value.isEmpty())results.put(value,value);
                }else if(k.equals("playlistPanelVideoRenderer")){
                    JSONObject row=child(obj,k);
                    String id=row.optString("videoId"),name=text(child(row,"title"));
                    String artist=text(child(row,"shortBylineText"));
                    if(YoutubeId.valid("yt:"+id)&&!name.isEmpty())results.put("v"+id,name+"\n"+artist);
                }else if(k.equals("musicResponsiveListItemRenderer")||k.equals("musicTwoRowItemRenderer")){
                    JSONObject row=child(obj,k),nav=child(row,"navigationEndpoint");
                    String song=child(row,"playlistItemData").optString("videoId",child(nav,"watchEndpoint").optString("videoId"));
                    String browse=child(nav,"browseEndpoint").optString("browseId");
                    String name=text(row.has("flexColumns")?column(row,0):child(row,"title"));
                    String sub=text(row.has("flexColumns")?column(row,1):child(row,"subtitle"));
                    if(song.isEmpty()&&browse.isEmpty()){
                        JSONObject overlay=child(child(row,"overlay"),"musicItemThumbnailOverlayRenderer");
                        JSONObject button=child(child(overlay,"content"),"musicPlayButtonRenderer");
                        song=child(child(button,"playNavigationEndpoint"),"watchEndpoint").optString("videoId");
                    }
                    String key=!song.isEmpty()?"v"+song:"b"+browse;
                    if(key.length()>1&&!name.isEmpty())results.put(key,name+(sub.isEmpty()?"":"\n"+sub));
                }else walk(obj.opt(k),results);
            }
        }
    }
}
