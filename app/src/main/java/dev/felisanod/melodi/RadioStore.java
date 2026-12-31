package dev.felisanod.melodi;

import android.content.*;
import java.util.*;
import org.json.JSONArray;

/** Both the service and UI run on the main thread. Legacy music data remains untouched. */
final class RadioStore {
    private static RadioStore instance;
    final Directory directory;
    final StationLogos logos;
    final SharedPreferences prefs;
    final ArrayList<String> saved,recent;
    List<String> queue;
    boolean sw;

    static RadioStore get(Context context){
        if(instance==null) instance=new RadioStore(context,"melodi-radio","melodi");
        return instance;
    }
    static void useTestStore(RadioStore store){instance=store;}
    RadioStore(Context context,String name,String legacy){
        try{directory=new Directory(context.getAssets().open("stations.json"));}
        catch(Exception e){throw new IllegalStateException("Station directory missing or damaged",e);}
        logos=new StationLogos(context);
        prefs=context.getSharedPreferences(name,Context.MODE_PRIVATE);
        if(!prefs.contains("migrated")){
            SharedPreferences prior=context.getSharedPreferences(legacy,Context.MODE_PRIVATE);
            prefs.edit().putBoolean("migrated",true)
                .putString("saved",new JSONArray(directory.restore(prior.getString("songs","[]"))).toString())
                .putString("recent",new JSONArray(directory.restore(prior.getString("history","[]"))).toString())
                .apply();
        }
        saved=directory.restore(prefs.getString("saved","[]"));
        recent=directory.restore(prefs.getString("recent","[]"));
        queue=directory.restore(prefs.getString("stations","[]"));
        sw=prefs.getBoolean("sw","sw".equals(Locale.getDefault().getLanguage()));
    }
    String t(String en,String kiswahili){return sw?kiswahili:en;}
    void setQueue(List<String> items){
        queue=new ArrayList<>(items);
        write("stations",queue);
    }
    void toggle(String id){
        if(!saved.remove(id)) saved.add(0,id);
        write("saved",saved);
    }
    void remember(String id){
        recent.remove(id);recent.add(0,id);
        if(recent.size()>40) recent.subList(40,recent.size()).clear();
        write("recent",recent);
    }
    void clearRecent(){recent.clear();write("recent",recent);}
    private void write(String key,List<String> items){
        prefs.edit().putString(key,new JSONArray(items).toString()).apply();
    }
}
