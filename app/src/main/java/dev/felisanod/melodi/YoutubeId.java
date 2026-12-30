package dev.felisanod.melodi;

import java.net.URI;
import java.util.Locale;

final class YoutubeId {
    static boolean valid(String key){return key!=null&&key.matches("yt:[a-zA-Z0-9_-]{11}");}
    static String from(String link){
        if(valid("yt:"+link))return link;
        try{
            URI uri=new URI(link);
            if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null)return "";
            String host=uri.getHost().toLowerCase(Locale.ROOT);
            String path=uri.getPath(),id="";
            if(host.equals("youtu.be")&&path.length()>1)id=path.substring(1);
            if(host.equals("youtube.com")||host.endsWith(".youtube.com")){
                if(path.equals("/watch")&&uri.getQuery()!=null){
                    for(String p:uri.getQuery().split("&"))if(p.startsWith("v="))id=p.substring(2);
                }else if(path.startsWith("/shorts/")||path.startsWith("/embed/")||path.startsWith("/live/")){
                    id=path.substring(path.lastIndexOf('/')+1);
                }
            }
            return valid("yt:"+id)?id:"";
        }catch(Exception ignored){return "";}
    }
}
