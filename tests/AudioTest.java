package dev.felisanod.melodi;

import com.sun.net.httpserver.*;
import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.security.*;
import java.util.Arrays;

// Loopback test. A one-second sine wave is generated in memory, never played.
public class AudioTest {
    public static void main(String[] args)throws Exception{
        char[] password="testing".toCharArray();
        KeyStore keys=KeyStore.getInstance("PKCS12");
        try(InputStream in=new FileInputStream(args[0])){keys.load(in,password);}
        KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(keys,password);
        TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tm.init(keys);
        SSLContext ctx=SSLContext.getInstance("TLS");
        ctx.init(km.getKeyManagers(),tm.getTrustManagers(),null);
        SSLContext.setDefault(ctx);
        HttpsServer server=HttpsServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.setHttpsConfigurator(new HttpsConfigurator(ctx));
        ByteBuffer data=ByteBuffer.allocate(16044).order(ByteOrder.LITTLE_ENDIAN);
        data.put("RIFF".getBytes()).putInt(16036).put("WAVEfmt ".getBytes()).putInt(16)
            .putShort((short)1).putShort((short)1).putInt(8000).putInt(16000).putShort((short)2)
            .putShort((short)16).put("data".getBytes()).putInt(16000);
        for(int i=0;i<8000;i++)data.putShort((short)(500*Math.sin(i*2*Math.PI*440/8000)));
        server.createContext("/tone.wav",exchange->{
            exchange.getResponseHeaders().add("Content-Type","audio/wav");
            exchange.sendResponseHeaders(200,data.capacity());
            try(OutputStream out=exchange.getResponseBody()){out.write(data.array());}
        });
        server.start();
        try{
            String url="https://127.0.0.1:"+server.getAddress().getPort()+"/tone.wav";
            ByteArrayOutputStream received=new ByteArrayOutputStream();
            Streams.copy(url,received,20000);
            if(!Arrays.equals(data.array(),received.toByteArray()))throw new AssertionError();
            try{Streams.copy(url,received,100);throw new AssertionError();}catch(IOException expected){}
            System.out.println("HTTPS tone transfer and size cap passed");
        }finally{server.stop(0);}
    }
}
