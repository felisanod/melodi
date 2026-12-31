package dev.felisanod.melodi;

import java.io.*;
import java.net.*;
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
                c.setRequestProperty("User-Agent","Melodi/2.0.2 (https://github.com/felisanod/melodi)");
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
}
