package dev.felisanod.melodi;

import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

/** Station browsing is metadata-only. A tap is required to begin listening. */
final class RadioPanel {
    private final MainActivity app;
    final LinearLayout page;
    private final LinearLayout tabs;
    private final TextView summary;
    private final EditText search;
    private final ListView list;
    private final List<RadioStation> visibleStations=new ArrayList<>();
    private final Map<String,String> titles=new HashMap<>();
    private final Map<String,Long> lastQuery=new HashMap<>();
    private String genre="All";

    RadioPanel(MainActivity a){
        app=a;
        page=a.box(true);
        page.setVisibility(View.GONE);
        a.browser.addView(page,-1,-1);
        LinearLayout header=a.box(false);page.addView(header);
        a.action(header,"‹ Library",v->close());
        a.label(header,"Live radio",21,a.WHITE,false);
        a.action(header,"On air",v->refreshTitles());
        search=new EditText(a);
        search.setTextColor(a.WHITE);search.setHintTextColor(a.MUTED);
        search.setHint("Find a station or music style");
        search.setTextSize(15);search.setSingleLine();search.setPadding(a.dp(14),0,a.dp(12),0);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        a.surface(search,a.PANEL);page.addView(search,-1,a.dp(46));
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable e){filter();}
        });
        search.setOnEditorActionListener((v,action,event)->{hideKeyboard();return true;});
        HorizontalScrollView bar=new HorizontalScrollView(a);
        bar.setHorizontalScrollBarEnabled(false);
        page.addView(bar,-1,a.dp(48));
        tabs=a.box(false);bar.addView(tabs);
        for(String tag:new String[]{"All","Afrobeats","Hits","East Africa","Hip-hop","Amapiano","Saved"}){
            TextView t=a.label(tabs,tag,14,a.MUTED,false);
            t.setPadding(a.dp(10),0,a.dp(10),0);
            t.setMinHeight(a.dp(48));t.setGravity(Gravity.CENTER);
            t.setOnClickListener(v->{genre=tag;search.setText("");hideKeyboard();});
        }
        summary=a.label(page,"",13,a.MUTED,false);
        summary.setSingleLine(false);summary.setMaxLines(2);
        list=new ListView(a);list.setDivider(null);list.setAdapter(rows);
        list.setOnItemClickListener((parent,v,index,id)->tune(index));
        page.addView(list,new LinearLayout.LayoutParams(-1,0,1));
    }
    boolean visible(){return page.getVisibility()==View.VISIBLE;}
    void open(){
        if(app.listen.visible())app.listen.close();
        app.libraryPage.setVisibility(View.GONE);
        page.setVisibility(View.VISIBLE);filter();
    }
    void close(){
        hideKeyboard();page.setVisibility(View.GONE);
        app.libraryPage.setVisibility(View.VISIBLE);app.render();
    }
    private void hideKeyboard(){
        app.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
        search.clearFocus();
    }
    private void filter(){
        visibleStations.clear();
        boolean saved="Saved".equals(genre);
        for(RadioStation s:RadioStation.all()){
            if(saved&&!app.library.contains(s.id))continue;
            if(s.matches(saved?"All":genre,search.getText().toString()))visibleStations.add(s);
        }
        for(int i=0;i<tabs.getChildCount();i++){
            TextView t=(TextView)tabs.getChildAt(i);
            boolean selected=genre.contentEquals(t.getText());
            t.setTextColor(selected?app.RED:app.MUTED);
            t.setTypeface(Typeface.DEFAULT,selected?Typeface.BOLD:Typeface.NORMAL);
        }
        summary.setText(visibleStations.isEmpty()?(saved?"Tap + on a station to save it.":"No stations found. Try All."):
            visibleStations.size()+" stations  ·  Next switches stations");
        rows.notifyDataSetChanged();list.setSelection(0);
    }
    void refresh(){if(visible())rows.notifyDataSetChanged();}
    void tune(int index){
        if(index<0||index>=visibleStations.size())return;
        hideKeyboard();
        app.queue.clear();
        for(RadioStation s:visibleStations)app.queue.add(s.id);
        String key=visibleStations.get(index).id;
        app.play(key);refresh();
    }
    private void refreshTitles(){
        int count=0;
        for(RadioStation station:visibleStations){
            if(station.metadata.isEmpty())continue;
            count++;
            long time=SystemClock.elapsedRealtime();
            Long last=lastQuery.get(station.id);
            if(last!=null&&time-last<30000)continue;
            lastQuery.put(station.id,time);
            app.runJob(station::currentSong,title->{titles.put(station.id,title);refresh();},
                ()->{titles.remove(station.id);refresh();});
        }
        summary.setText(count==0?"No title feeds in this selection.":"Showing available song titles · Tap On air to refresh");
    }
    private void favorite(RadioStation s){
        if(app.library.contains(s.id)){
            app.library.remove(s.id);
            app.prefs.edit().remove("like"+s.id).apply();
        }else app.library.add(s.id);
        app.save();app.render();
        if(genre.equals("Saved"))filter();
    }
    private final BaseAdapter rows=new BaseAdapter(){
        public int getCount(){return visibleStations.size();}
        public RadioStation getItem(int index){return visibleStations.get(index);}
        public long getItemId(int index){return index;}
        public View getView(int index,View recycled,ViewGroup parent){
            LinearLayout row=(LinearLayout)recycled;
            if(row==null){
                row=app.box(false);row.setMinimumHeight(app.dp(70));
                TextView badge=app.label(row,"",16,app.RED,false);
                badge.setGravity(Gravity.CENTER);badge.setLayoutParams(new LinearLayout.LayoutParams(app.dp(38),app.dp(38)));
                LinearLayout details=app.box(true);
                row.addView(details,new LinearLayout.LayoutParams(0,-2,1));
                TextView name=app.label(details,"",16,app.WHITE,false);
                name.setTypeface(Typeface.DEFAULT_BOLD);name.setPadding(app.dp(10),app.dp(4),0,0);
                app.label(details,"",13,app.MUTED,false).setPadding(app.dp(10),app.dp(3),0,app.dp(4));
                TextView save=app.label(row,"",22,app.WHITE,false);
                save.setGravity(Gravity.CENTER);save.setMinWidth(app.dp(48));save.setMinHeight(app.dp(48));save.setFocusable(false);
            }
            RadioStation s=getItem(index);
            boolean active=s.id.equals(app.current)&&app.nativeSelected;
            TextView badge=(TextView)row.getChildAt(0);
            app.surface(badge,active?app.RED:app.PANEL);
            badge.setTextColor(active?app.BG:app.RED);badge.setText(active?"♫":"▶");
            LinearLayout details=(LinearLayout)row.getChildAt(1);
            TextView name=(TextView)details.getChildAt(0);
            name.setText(s.name);name.setTextColor(active?app.RED:app.WHITE);
            String info=active&&app.service!=null?app.service.broadcast():titles.get(s.id);
            ((TextView)details.getChildAt(1)).setText(info==null||info.isEmpty()?s.detail:info);
            boolean saved=app.library.contains(s.id);
            TextView save=(TextView)row.getChildAt(2);
            save.setText(saved?"✓":"＋");save.setTextColor(saved?app.RED:app.MUTED);
            save.setContentDescription((saved?"Unsave ":"Save ")+s.name);
            save.setOnClickListener(v->favorite(s));
            return row;
        }
    };
}
