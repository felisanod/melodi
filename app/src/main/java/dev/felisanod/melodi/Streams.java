package dev.felisanod.melodi;

import java.io.*;
import java.net.*;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

final class Streams {
    static URL checked(String address) throws IOException {
        URL url=new URL(address.trim());
        if(!"https".equals(url.getProtocol()) || url.getHost().isEmpty() || url.getUserInfo()!=null)
            throw new IOException("Use an HTTPS address without embedded credentials");
        return url;
    }

    static void copy(String address, OutputStream out, long max) throws IOException {
        URL target=checked(address);
        for(int redirects=0;redirects<5;redirects++){
            HttpsURLConnection c=(HttpsURLConnection)target.openConnection();
            try {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(12000); c.setReadTimeout(20000);
                c.setRequestProperty("User-Agent","Melodi/1.4 (https://github.com/felisanod/melodi)");
                int code=c.getResponseCode();
                if(code>=300&&code<400&&c.getHeaderField("Location")!=null){
                    target=checked(new URL(target,c.getHeaderField("Location")).toString());
                    continue;
                }
                if(code!=200)throw new IOException("Server returned "+code);
                if(c.getContentLengthLong()>max)throw new IOException("File too large");
                String type=c.getContentType();
                if(type!=null&&type.startsWith("text/html"))throw new IOException("This is a web page");
                try(InputStream in=c.getInputStream()){
                    byte[] buf=new byte[32768]; int n; long size=0;
                    while((n=in.read(buf))!=-1){
                        if(Thread.currentThread().isInterrupted()||(size+=n)>max)throw new IOException("Transfer stopped");
                        out.write(buf,0,n);
                    }
                    if(size==0||c.getContentLengthLong()>size)throw new IOException("Incomplete transfer");
                    return;
                }
            }finally{c.disconnect();}
        }
        throw new IOException("Too many redirects");
    }
    static String text(String url) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        copy(url,bytes,2097152);
        return bytes.toString("UTF-8");
    }
    static LinkedHashMap<String,String> playlist(String base,String body)throws IOException{
        LinkedHashMap<String,String> items=new LinkedHashMap<>();
        String name="";
        for(String raw:body.replace("\uFEFF","").split("\n")){
            String line=raw.trim();
            if(line.startsWith("#EXT-X-"))throw new IOException("Add HLS as a single stream");
            if(line.startsWith("#EXTINF:")&&line.contains(","))name=line.substring(line.indexOf(',')+1).trim();
            if(line.startsWith("#")||line.isEmpty())continue;
            URL url=checked(new URL(checked(base),line).toString());
            String path=url.getPath();
            items.put(url.toString(),name.isEmpty()?path.substring(path.lastIndexOf('/')+1):name);
            name="";
            if(items.size()>500)throw new IOException("Maximum 500 tracks per import");
        }
        if(items.isEmpty())throw new IOException("Empty playlist");
        return items;
    }
}
