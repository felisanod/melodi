package dev.felisanod.melodi;

import java.io.*;
import java.util.*;
import org.json.*;

/** Station data is bundled. Browsing and filtering never start network connections. */
final class Directory {
    static final Map<String,String> REGIONS=new LinkedHashMap<>();
    static final List<String> GENRES=Arrays.asList("Music","News","Sports","Talk","Community","Faith","Variety");
    static final String[] SW={"Muziki","Habari","Michezo","Mazungumzo","Jamii","Dini","Mchanganyiko"};
    static {
        REGIONS.put("TZ","Tanzania"); REGIONS.put("KE","Kenya"); REGIONS.put("UG","Uganda");
        REGIONS.put("RW","Rwanda"); REGIONS.put("BI","Burundi"); REGIONS.put("CD","DR Congo");
        REGIONS.put("SS","South Sudan"); REGIONS.put("SO","Somalia"); REGIONS.put("ET","Ethiopia");
        REGIONS.put("INT","International");
    }
    static String style(String tag,boolean sw){
        if(tag.isEmpty()) return sw?"Aina zote":"All genres";
        return sw?SW[GENRES.indexOf(tag)]:tag;
    }
    static String region(String code,boolean sw){
        if(code.equals("EA")) return sw?"Afrika Mashariki":"East Africa";
        if(code.equals("INT")&&sw) return "Kimataifa";
        if(code.equals("SS")&&sw) return "Sudan Kusini";
        if(code.equals("CD")&&sw) return "DR Kongo";
        return REGIONS.get(code);
    }
    private final LinkedHashMap<String,RadioStation> byId=new LinkedHashMap<>();
    Directory(InputStream input) throws Exception {
        StringBuilder json=new StringBuilder();
        try(Reader reader=new InputStreamReader(input,"UTF-8")){
            char[] buffer=new char[4096];
            int n;
            while((n=reader.read(buffer))!=-1) json.append(buffer,0,n);
        }
        JSONArray data=new JSONArray(json.toString());
        Set<String> urls=new HashSet<>();
        for(int i=0;i<data.length();i++){
            RadioStation station=new RadioStation(data.getJSONObject(i));
            if(byId.put(station.id,station)!=null||!urls.add(station.stream)) throw new IOException("Duplicate station");
        }
        if(byId.isEmpty()) throw new IOException("Empty directory");
    }
    RadioStation get(String id){return byId.get(id);}
    List<String> select(String region,String genre,String query){
        List<String> ids=new ArrayList<>();
        String[] terms=query.trim().split("\\s+");
        for(int i=0;i<terms.length;i++) terms[i]=RadioStation.normalize(terms[i]);
        for(RadioStation s:byId.values()){
            if("EA".equals(region)?"INT".equals(s.region):!region.isEmpty()&&!region.equals(s.region)) continue;
            if(!genre.isEmpty()&&!s.genres.contains(genre)) continue;
            if(s.matches(terms)) ids.add(s.id);
        }
        return ids;
    }
    ArrayList<String> restore(String data){
        LinkedHashSet<String> ids=new LinkedHashSet<>();
        try{
            JSONArray list=new JSONArray(data);
            for(int i=0;i<list.length();i++){
                String id=list.optString(i);
                if(byId.containsKey(id)) ids.add(id);
            }
        }catch(JSONException ignored){}
        return new ArrayList<>(ids);
    }
    static String adjacent(List<String> ids,String current,int dir){
        if(ids.isEmpty()) return null;
        int i=ids.indexOf(current);
        if(i<0) return ids.get(dir>0?0:ids.size()-1);
        return ids.get(Math.floorMod(i+dir,ids.size()));
    }
}
