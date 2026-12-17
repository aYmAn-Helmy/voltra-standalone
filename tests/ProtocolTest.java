package com.ayman.voltrahome;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static com.ayman.voltrahome.Wire.*;
public class ProtocolTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  for(String ip:new String[]{"127.0.0.1","192.168.345.1","172.32.3.4","10.0.001.1","192.168.0.2/test","8.8.8.8"})check(!local(ip));
  check(local("10.1.0.1")&&local("172.17.2.3")&&local("192.168.4.1"));
  for(int i=0;i<5;i++)for(int j=0;j<2;j++)check(Arrays.equals(relay(i,j==1),new byte[]{(byte)i,(byte)j}));
  byte[] data=image(new FileInputStream("assets/comMTTL-W01_2.1.2.fwr"),STANDALONE);
  image(new FileInputStream("assets/comMTTL-W01_1.0.66.fwr"),STOCK);
  byte[] bad=data.clone();bad[0]^=1;
  try{image(new ByteArrayInputStream(bad),STANDALONE);throw new AssertionError();}catch(IOException expected){}
  System.out.println("PASS IPv4 limits, 10 control combinations, both firmware hashes, corrupt image rejected");
  InetAddress ip=InetAddress.getByName("127.0.0.1");
  for(int mode=0;mode<3;mode++){
   final int m=mode;
   try(ServerSocket http=new ServerSocket(0,1,ip);ServerSocket tcp=new ServerSocket(0,1,ip);Socket sender=new Socket(ip,tcp.getLocalPort())){
    FutureTask<Boolean> strip=new FutureTask<>(()->{
     try(Socket s=tcp.accept()){
      check(line(s.getInputStream()).equals("up:ota:127.0.0.1"));
      s.getOutputStream().write((m==1?"rejected\r\n":"up:ota:ota_ok\r\n").getBytes(US_ASCII));
     }
     if(m==1)return true;
     try(Socket client=new Socket(ip,http.getLocalPort())){
      client.setSoTimeout(6000);
      client.getOutputStream().write(("GET /"+(m==2?"wrong":"ota.bin")+" HTTP/1.1\r\nHost: localhost\r\n\r\n").getBytes(US_ASCII));
      InputStream in=client.getInputStream();
      if(m==2)return in.read()==-1;
      check(line(in).contains("200 OK"));check(line(in).contains("octet-stream"));check(line(in).endsWith(" "+data.length));
      check(line(in).equals("Connection: close"));check(line(in).isEmpty());return Arrays.equals(data,read(in,data.length));
     }
    });
    new Thread(strip).start();int[] pct={-1};boolean failed=false;
    try{serve(http,sender,ip,data,x->{check(x>pct[0]);pct[0]=x;});}catch(IOException expected){failed=true;}
    check(strip.get(8,TimeUnit.SECONDS));check(failed==(m!=0));check(pct[0]==(m==0?100:-1));
   }
  }
  System.out.println("PASS TCP handshake, HTTP byte-for-byte transfer, progress, refusal and wrong path");
 }
}
