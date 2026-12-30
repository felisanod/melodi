package dev.felisanod.melodi;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

final class ListenPanel {
    private final MainActivity app;
    private final LinearLayout page;
    private final TextView status;
    private final EditText query;
    private final ListView list;
    private final List<OnlineMusic> all=new ArrayList<>(), filtered=new ArrayList<>();
    private final Map<String,List<OnlineMusic>> cache=new LinkedHashMap<String,List<OnlineMusic>>(){
        protected boolean removeEldestEntry(Map.Entry<String,List<OnlineMusic>> entry){return size()>12;}
    };
    private String genre="All";
    private int request;
    private boolean remote;

    ListenPanel(MainActivity a){
        app=a;
        page=a.box(true);page.setVisibility(View.GONE);
        a.browser.addView(page,-1,-1);
        LinearLayout header=a.box(false);page.addView(header);
        a.action(header,"‹ Library",v->close());
        TextView title=a.label(header,"Listen",22,a.WHITE,true);
        title.setGravity(Gravity.CENTER);
        a.action(header,"Sources",v->{close();a.streams();});
        LinearLayout search=a.box(false);page.addView(search);
        query=new EditText(a);query.setSingleLine();query.setTextSize(15);
        query.setHint("Track, artist or genre");query.setHintTextColor(a.MUTED);
        query.setTextColor(a.WHITE);query.setPadding(a.dp(14),0,a.dp(8),0);
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        a.surface(query,a.PANEL);
        search.addView(query,new LinearLayout.LayoutParams(0,a.dp(48),2.5f));
        TextView web=a.action(search,"Find online",v->search());
        web.setTextColor(a.RED);
        HorizontalScrollView genres=new HorizontalScrollView(a);
        genres.setHorizontalScrollBarEnabled(false);page.addView(genres,-1,a.dp(48));
        LinearLayout choices=a.box(false);genres.addView(choices);
        for(String tag:new String[]{"All","Chill","Electronic","Upbeat","Ambient","Jazz","World","Piano","Hip hop","Cinematic","Instrumental"}){
            TextView chip=a.label(choices,tag,14,a.MUTED,false);
            chip.setPadding(a.dp(10),0,a.dp(10),0);chip.setMinHeight(a.dp(48));
            chip.setGravity(Gravity.CENTER);
            chip.setOnClickListener(v->{genre=tag;query.setText("");filter();hideKeyboard();});
        }
        LinearLayout controls=a.box(false);page.addView(controls);
        TextView play=a.action(controls,"▶  Play all",v->start(0,false));a.surface(play,a.RED);play.setTextColor(a.BG);
        a.action(controls,"Shuffle",v->start(0,true));
        a.action(controls,"Queue",v->{close();a.showTab("Queue");});
        status=a.label(page,"",13,a.MUTED,false);
        status.setSingleLine(false);status.setMaxLines(2);
        list=new ListView(a);list.setDivider(null);list.setAdapter(rows);
        page.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.setOnItemClickListener((p,v,i,id)->start(i,false));
        list.setOnItemLongClickListener((p,v,i,id)->{options(filtered.get(i));return true;});
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int n,int k){}
            public void onTextChanged(CharSequence s,int i,int n,int k){}
            public void afterTextChanged(Editable text){genre="All";filter();}
        });
        query.setOnEditorActionListener((v,id,e)->{
            if(id!=EditorInfo.IME_ACTION_SEARCH)return false;
            search();return true;
        });
    }
    boolean visible(){return page.getVisibility()==View.VISIBLE;}
    void open(){
        if(all.isEmpty()){
            try{all.addAll(OnlineMusic.featured(app.getAssets().open("online.json")));}
            catch(Exception ex){app.note("Could not open the track list");}
        }
        app.libraryPage.setVisibility(View.GONE);page.setVisibility(View.VISIBLE);
        if(!remote)filter();
    }
    void close(){
        request++;hideKeyboard();
        page.setVisibility(View.GONE);app.libraryPage.setVisibility(View.VISIBLE);app.render();
    }
    private void hideKeyboard(){
        app.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(query.getWindowToken(),0);
        query.clearFocus();
    }
    private void filter(){
        request++;remote=false;
        filtered.clear();
        String text=query.getText().toString().trim();
        for(OnlineMusic t:all)if((genre.equals("All")||genre.equals(t.genre))&&t.matches(text))filtered.add(t);
        status.setText(filtered.isEmpty()?"No matches here. Try Find online.":genre+" · "+filtered.size()+" tracks · Internet Archive");
        rows.notifyDataSetChanged();list.setSelection(0);
    }
    private void search(){
        hideKeyboard();
        String text=query.getText().toString().trim();
        if(text.isEmpty()){query.setHint("Try jazz, guitar or house");app.note("Enter a style or search term first");return;}
        if(text.length()>90){app.note("Use a shorter search");return;}
        int serial=++request;
        if(cache.containsKey(text)){results(cache.get(text));return;}
        status.setText("Searching Openverse for CC0 music…");
        app.runJob(()->OnlineMusic.search(text),tracks->{
            cache.put(text,tracks);
            if(serial==request)results(tracks);
        },()->{if(serial==request)status.setText("Search unavailable. Tap All for the Internet Archive catalog.");});
    }
    private void results(List<OnlineMusic> tracks){
        if(tracks.isEmpty()){
            filter();status.setText("No additional CC0 matches. Try another genre.");return;
        }
        remote=true;filtered.clear();filtered.addAll(tracks);
        status.setText(tracks.size()+" tracks · Openverse / Freesound · CC0");
        rows.notifyDataSetChanged();list.setSelection(0);
    }
    private void remember(SharedPreferences.Editor edit,OnlineMusic t){
        edit.putString("artist:"+t.url,t.artist);
        if(!app.prefs.contains("name"+t.url))edit.putString("name"+t.url,t.title);
        if(!t.backup.isEmpty())edit.putString("backup:"+t.url,t.backup);
    }
    void start(int index,boolean shuffle){
        if(index<0||index>=filtered.size()){app.note("Choose a list with tracks first");return;}
        hideKeyboard();
        SharedPreferences.Editor edit=app.prefs.edit();
        app.queue.clear();
        for(int i=0;i<filtered.size();i++){
            OnlineMusic item=filtered.get((index+i)%filtered.size());
            remember(edit,item);app.queue.add(item.url);
        }
        edit.apply();
        if(shuffle)Collections.shuffle(app.queue);
        app.play(app.queue.get(0));refresh();
    }
    private void options(OnlineMusic t){
        String provider=t.url.startsWith("https://archive.org/")?"Internet Archive · Public domain":"Openverse / Freesound · CC0";
        new AlertDialog.Builder(app).setTitle(t.title+"\n"+provider)
            .setItems(new String[]{"Play now","Play next","Add to queue","Save to library","Add to playlist"},(d,i)->{
                SharedPreferences.Editor edit=app.prefs.edit();remember(edit,t);edit.apply();
                if(i==0){app.play(t.url);return;}
                if(i==1||i==2){
                    if(t.url.equals(app.current)){app.note("Already playing");return;}
                    app.queue.remove(t.url);
                    app.queue.add(i==1?app.queue.indexOf(app.current)+1:app.queue.size(),t.url);
                    app.note("Queued");
                }else{
                    if(!app.library.contains(t.url))app.library.add(t.url);
                    if(i==4){close();app.playlists(t.url);}else app.note("Saved to Library");
                }
                app.save();refresh();
            }).setNegativeButton("Cancel",null).show();
    }
    void refresh(){if(visible())rows.notifyDataSetChanged();}
    private final BaseAdapter rows=new BaseAdapter(){
        public int getCount(){return filtered.size();}
        public OnlineMusic getItem(int i){return filtered.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View recycled,ViewGroup parent){
            LinearLayout row=(LinearLayout)recycled;
            if(row==null){
                row=app.box(false);row.setMinimumHeight(app.dp(66));
                LinearLayout details=app.box(true);
                row.addView(details,new LinearLayout.LayoutParams(0,-2,1));
                TextView title=app.label(details,"",16,app.WHITE,false);
                title.setTypeface(Typeface.DEFAULT_BOLD);title.setPadding(app.dp(6),app.dp(4),0,0);
                app.label(details,"",13,app.MUTED,false).setPadding(app.dp(6),app.dp(3),0,app.dp(4));
                app.label(row,"",13,app.MUTED,false);
                TextView more=app.label(row,"⋮",24,app.WHITE,false);
                more.setGravity(Gravity.CENTER);more.setMinWidth(app.dp(48));more.setMinHeight(app.dp(48));
                more.setFocusable(false);
            }
            OnlineMusic t=getItem(i);
            LinearLayout labels=(LinearLayout)row.getChildAt(0);
            TextView name=(TextView)labels.getChildAt(0);
            name.setText(t.title);name.setTextColor(t.url.equals(app.current)?app.RED:app.WHITE);
            ((TextView)labels.getChildAt(1)).setText(t.artist+"  ·  "+t.genre);
            ((TextView)row.getChildAt(1)).setText(app.time(t.seconds*1000));
            View more=row.getChildAt(2);
            more.setContentDescription("Options for "+t.title);
            more.setOnClickListener(v->options(t));
            return row;
        }
    };
}
