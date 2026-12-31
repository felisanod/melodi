package dev.felisanod.melodi;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import static dev.felisanod.melodi.RadioArt.*;
import static dev.felisanod.melodi.MainActivity.*;

final class StationBrowser {
    private final MainActivity a;
    private final RadioStore store;
    final List<String> visible=new ArrayList<>();
    ListView list;
    private LinearLayout header;
    private TextView section;
    private TextView featureButton;
    private boolean featured;
    private String featureId;
    private RadioArt featureHeart;
    private final Map<String,TextView> chips=new LinkedHashMap<>();
    StationBrowser(MainActivity activity){a=activity;store=a.store;}

    private String t(String english,String sw){return store.t(english,sw);}
    private int dp(int value){return a.dp(value);}
    private String region(String code){return Directory.region(code,store.sw);}
    private String genre(String tag){return Directory.style(tag,store.sw);}
    void create(LinearLayout parent,boolean focus){
        chips.clear();
        if(a.tab==HOME)regions(parent);
        if(a.tab==FIND)search(parent,focus);
        list=new ListView(a);list.setDivider(null);list.setClipToPadding(false);list.setPadding(0,0,0,dp(12));
        list.setVerticalScrollBarEnabled(false);
        list.setSelector(new android.graphics.drawable.ColorDrawable(EDGE));
        header=a.box(true);
        list.addHeaderView(header,null,false);list.setAdapter(rows);
        list.setOnItemClickListener((p,v,position,id)->{
            int i=position-list.getHeaderViewsCount();
            if(i<0||i>=rows.getCount())return;
            RadioStation item=(RadioStation)rows.getItem(i);
            if(a.selected(item.id)&&a.service.active())a.expand();else a.tune(item.id,visible);
        });
        a.weight(parent,list);
        reload(true);
    }
    private void regions(LinearLayout parent){
        HorizontalScrollView scroller=new HorizontalScrollView(a);
        scroller.setHorizontalScrollBarEnabled(false);scroller.setClipToPadding(false);
        LinearLayout bar=a.box(false);a.pad(bar,18,0);scroller.addView(bar);
        parent.addView(scroller,-1,dp(48));
        List<String> codes=new ArrayList<>(Directory.REGIONS.keySet());codes.add(1,"EA");
        for(String code:codes){
            String flag=code.equals("EA")||code.equals("INT")?"":
                new String(Character.toChars(0x1f1e6+code.charAt(0)-'A'))+
                new String(Character.toChars(0x1f1e6+code.charAt(1)-'A'))+"  ";
            TextView chip=a.text(flag+region(code),14,TEXT,true);
            chip.setGravity(Gravity.CENTER);a.pad(chip,15,0);
            chip.setOnClickListener(v->{
                a.region=code;a.genre="";
                store.prefs.edit().putString("region",code).apply();
                reload(true);chip.requestRectangleOnScreen(new android.graphics.Rect(0,0,chip.getWidth(),chip.getHeight()));
            });
            chips.put(code,chip);
            bar.addView(chip,-2,dp(38));a.gap(bar,8);
            if(a.region.equals(code))scroller.post(()->scroller.scrollTo(Math.max(0,chip.getLeft()-dp(24)),0));
        }
    }
    private void search(LinearLayout parent,boolean focus){
        LinearLayout wrap=a.box(false);a.pad(wrap,18,4);parent.addView(wrap,-1,-2);
        LinearLayout field=a.box(false);a.round(field,SURFACE,16);wrap.addView(field,-1,dp(52));
        a.gap(field,14);field.addView(a.art(SEARCH,MUTED,21));a.gap(field,10);
        EditText query=new EditText(a);
        query.setTextColor(TEXT);query.setHintTextColor(MUTED);query.setTextSize(15);
        query.setSingleLine();query.setText(a.query);query.setSelection(a.query.length());
        query.setBackground(null);query.setHint(t("Station, city or genre","Kituo, mji au aina"));
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.addView(query,new LinearLayout.LayoutParams(0,-1,1));
        RadioArt clear=a.button(CLOSE,MUTED,46,20,t("Clear search","Futa utafutaji"),v->query.setText(""));
        field.addView(clear);clear.setVisibility(a.query.isEmpty()?View.GONE:View.VISIBLE);
        query.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){}
            @Override public void afterTextChanged(Editable value){
                a.query=value.toString();clear.setVisibility(a.query.isEmpty()?View.GONE:View.VISIBLE);reload(true);
            }
        });
        query.setOnEditorActionListener((v,action,event)->{a.keyboard(false,null);return true;});
        if(focus)a.keyboard(true,query);
    }
    void reload(boolean reset){
        visible.clear();
        switch(a.tab){
            case HOME:visible.addAll(a.directory.select(a.region,a.genre,""));break;
            case FIND:visible.addAll(a.directory.select("","",a.query));break;
            case FAVORITES:visible.addAll(store.saved);break;
            case RECENT:visible.addAll(store.recent);break;
        }
        for(Map.Entry<String,TextView> entry:chips.entrySet()){
            TextView chip=entry.getValue();boolean selected=a.region.equals(entry.getKey());
            chip.setSelected(selected);a.round(chip,selected?GOLD:SURFACE,24);chip.setTextColor(selected?BG:TEXT);
        }
        header.removeAllViews();featureButton=null;featureHeart=null;
        featured=a.tab==HOME&&a.genre.isEmpty()&&visible.size()>1;
        if(featured)feature(a.directory.get(visible.get(0)));
        LinearLayout heading=a.box(false);a.pad(heading,19,0);header.addView(heading,-1,dp(58));
        String label;
        if(a.tab==HOME)label=t("Stations","Vituo");
        else if(a.tab==FAVORITES)label=t("Saved stations","Vituo pendwa");
        else if(a.tab==RECENT)label=t("Recently played","Ulivyosikiliza");
        else label=a.query.isEmpty()?t("All stations","Vituo vyote"):t("Results","Matokeo");
        section=a.text(label,20,TEXT,true);section.setTypeface(Typeface.DEFAULT_BOLD);heading.addView(section);
        a.gap(heading,9);a.weight(heading,a.text(""+visible.size(),14,MUTED,true));
        if(a.tab==HOME){
            LinearLayout filter=a.box(false);
            filter.addView(a.text(genre(a.genre),13,MINT,true));a.gap(filter,6);filter.addView(a.art(DOWN,MINT,17));
            filter.setOnClickListener(v->chooseStyle());heading.addView(filter,-2,dp(48));
        }
        if(a.tab==RECENT&&!visible.isEmpty()){
            TextView clear=a.text(t("Clear","Futa"),14,MINT,true);
            clear.setGravity(Gravity.CENTER);clear.setOnClickListener(v->a.clearRecent());heading.addView(clear,dp(55),dp(48));
        }
        if(visible.isEmpty())empty();
        refresh();
        if(reset)list.setSelection(0);
    }
    private void empty(){
        LinearLayout empty=a.box(true);empty.setGravity(Gravity.CENTER);a.pad(empty,32,38);
        header.addView(empty,-1,-2);
        empty.addView(a.art(a.tab==FAVORITES?HEART:a.tab==RECENT?CLOCK:SEARCH,MINT,44));a.gap(empty,16);
        String title,message;
        if(a.tab==FAVORITES){
            title=t("Your favorite stations","Vituo vyako pendwa");
            message=t("Tap a heart beside a station to save it here.","Gusa moyo kando ya kituo kukihifadhi hapa.");
        }else if(a.tab==RECENT){
            title=t("No listening history","Hakuna historia");
            message=t("Stations you play will appear here.","Vituo utakavyosikiliza vitaonekana hapa.");
        }else{
            title=t("No stations found","Hakuna vituo vilivyopatikana");
            message=t("Try another station name, region or genre.","Jaribu jina, eneo au aina nyingine.");
        }
        TextView heading=a.text(title,19,TEXT,true);heading.setGravity(Gravity.CENTER);empty.addView(heading);a.gap(empty,7);
        TextView help=a.text(message,15,MUTED,false);help.setSingleLine(false);help.setGravity(Gravity.CENTER);empty.addView(help);
    }
    private void chooseStyle(){
        List<String> tags=new ArrayList<>();tags.add("");
        for(String key:Directory.GENRES)if(!a.directory.select(a.region,key,"").isEmpty())tags.add(key);
        String[] names=new String[tags.size()];
        for(int i=0;i<tags.size();i++)names[i]=genre(tags.get(i));
        new AlertDialog.Builder(a).setTitle(t("Browse by genre","Chagua aina"))
            .setSingleChoiceItems(names,tags.indexOf(a.genre),(dialog,i)->{
                a.genre=tags.get(i);dialog.dismiss();reload(true);
            }).show();
    }
    private void feature(RadioStation s){
        featureId=s.id;
        LinearLayout wrap=a.box(true);wrap.setPadding(dp(18),dp(13),dp(18),0);
        header.addView(wrap,-1,-2);
        FrameLayout scene=new FrameLayout(a);a.round(scene,SURFACE,24);scene.setClipToOutline(true);
        wrap.addView(scene,-1,dp(186));scene.addView(new RadioArt(a,COAST,0),-1,-1);
        LinearLayout copy=a.box(true);a.pad(copy,20,15);scene.addView(copy,-1,-1);
        TextView label=a.text(t("FEATURED","PENDEKEZO"),11,MINT,true);label.setLetterSpacing(.16f);
        copy.addView(label);a.gap(copy,4);
        int width=Math.min(230,(int)((a.getResources().getConfiguration().screenWidthDp-36)*.56f));
        TextView name=a.text(s.name,28,TEXT,true);name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setSingleLine(false);name.setMaxLines(2);name.setIncludeFontPadding(false);
        name.setAutoSizeTextTypeUniformWithConfiguration(16,28,1,2);
        copy.addView(name,dp(width),dp(64));
        TextView place=a.text(s.city.isEmpty()?region(s.region):s.city,13,TEXT,false);
        copy.addView(place,dp(width),dp(21));a.gap(copy,9);
        LinearLayout listen=a.box(false);a.round(listen,GOLD,24);a.pad(listen,14,0);
        listen.addView(a.art(PLAY,BG,16));a.gap(listen,7);
        featureButton=a.text("",14,BG,true);listen.addView(featureButton);copy.addView(listen,-2,dp(39));
        RadioArt mark=a.art(BADGE,0,66);mark.station(s);
        FrameLayout.LayoutParams logoParams=new FrameLayout.LayoutParams(dp(66),dp(66),Gravity.TOP|Gravity.END);
        logoParams.setMargins(0,dp(49),dp(53),0);
        mark.setElevation(dp(3));scene.addView(mark,logoParams);
        featureHeart=favorite(s);
        FrameLayout.LayoutParams heartParams=new FrameLayout.LayoutParams(dp(42),dp(42),Gravity.TOP|Gravity.END);
        heartParams.setMargins(0,dp(12),dp(12),0);
        a.round(featureHeart,0xb0092b31,24);a.pad(featureHeart,11,11);
        scene.addView(featureHeart,heartParams);
        scene.setOnClickListener(v->{
            if(a.selected(s.id)&&a.service.active())a.expand();else a.tune(s.id,visible);
        });
    }
    void refresh(){
        if(featureHeart!=null)setFavorite(featureHeart,a.directory.get(featureId));
        if(featureButton!=null)featureButton.setText(a.selected(featureId)&&a.service.active()?
            t("Open player","Fungua"):t("Listen live","Sikiliza"));
        rows.notifyDataSetChanged();
    }
    RadioArt favorite(RadioStation s){
        RadioArt heart=a.art(HEART,MUTED,48);
        a.pad(heart,13,13);
        setFavorite(heart,s);return heart;
    }
    private void setFavorite(RadioArt heart,RadioStation s){
        boolean saved=store.saved.contains(s.id);
        heart.icon(saved?SAVED:HEART,saved?GOLD:MUTED);
        heart.setContentDescription((saved?t("Unsave ","Ondoa "):t("Save ","Hifadhi "))+s.name);
        heart.setOnClickListener(v->a.saved(s.id));heart.setFocusable(false);
    }
    private final class Row extends LinearLayout {
        final TextView title,detail;
        final RadioArt icon,heart;
        Row(){
            super(a);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(19),dp(9),dp(8),dp(9));setMinimumHeight(dp(71));
            icon=a.art(BADGE,0,50);addView(icon);a.gap(this,14);
            LinearLayout info=a.box(true);a.weight(this,info);
            title=a.text("",16,TEXT,true);info.addView(title);a.gap(info,3);
            detail=a.text("",13,MUTED,false);info.addView(detail);
            heart=a.art(HEART,MUTED,48);a.pad(heart,13,13);addView(heart);
        }
        void bind(RadioStation s){
            boolean active=a.playing(s.id);
            icon.station(s);
            title.setText(s.name);title.setTextColor(active?MINT:TEXT);
            String description=s.description(store.sw);
            if((a.tab!=HOME||a.region.equals("EA"))&&!s.city.isEmpty())
                description=s.city+"  ·  "+region(s.region);
            detail.setText(active?a.service.status():description);
            setFavorite(heart,s);
        }
    }
    private final BaseAdapter rows=new BaseAdapter(){
        public int getCount(){return visible.size()-(featured?1:0);}
        public RadioStation getItem(int i){return a.directory.get(visible.get(i+(featured?1:0)));}
        public long getItemId(int i){return i;}
        public View getView(int position,View convertView,ViewGroup parent){
            Row row=convertView==null?new Row():(Row)convertView;row.bind(getItem(position));return row;
        }
    };
}
