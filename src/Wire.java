package com.ayman.voltrahome;
import java.net.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import static java.nio.charset.StandardCharsets.US_ASCII;

final class Wire {
 static final String STANDALONE="2.1.2", PREVIOUS="2.1.1", STOCK="1.0.66";
 static byte[] read(InputStream in,int limit) throws IOException {
  try(InputStream stream=in;ByteArrayOutputStream buf=new ByteArrayOutputStream()){
   byte[] b=new byte[4096]; int n;
   while((n=stream.read(b))!=-1){if(buf.size()+n>limit)throw new IOException("حجم غير متوقع");buf.write(b,0,n);}
   return buf.toByteArray();
  }
 }
 static byte[] image(InputStream in,String version)throws Exception{
  byte[] b=read(in,0x6a014);
  StringBuilder digest=new StringBuilder();
  for(byte v:MessageDigest.getInstance("SHA-256").digest(b))digest.append(String.format(Locale.US,"%02x",v&255));
  String hash=STANDALONE.equals(version)?"402fa8307a42207707d75185e672f4314a740bb1a8be4abb44483f6bce60d9cd":
   PREVIOUS.equals(version)?"362f92df30f16fadcfd012ba20557ce58466f08706e99bca6cf6e1f67ae1ce9f":
   STOCK.equals(version)?"d780b578af69d52f3a05191a8e7d91a20e05085a912722327481cd5663682c04":"";
  if(!hash.equals(digest.toString()))throw new IOException("الملف غير مطابق للإصدار الموثوق");
  return b;
 }
 static String line(InputStream in)throws IOException{
  StringBuilder s=new StringBuilder();
  while(s.length()<4096){int c=in.read();if(c<0||c==10)return s.toString().trim();s.append((char)c);}
  throw new IOException("استجابة غير صالحة");
 }
 interface Progress {void show(int percent);}
 static void serve(ServerSocket listener,Socket command,InetAddress strip,byte[] image,Progress progress)throws Exception{
  String ip=listener.getInetAddress().getHostAddress();
  command.setSoTimeout(5000);
  command.getOutputStream().write(("up:ota:"+ip+"\r\n").getBytes(US_ASCII));
  if(!line(command.getInputStream()).contains("up:ota:ota_ok"))throw new IOException("لم يؤكد المشترك قبول طلب التحديث");
  command.close();
  listener.setSoTimeout(90000);
  try(Socket client=listener.accept()){
   if(!client.getInetAddress().equals(strip))throw new IOException("عنوان العميل غير مطابق");
   client.setSoTimeout(6000);
   BufferedInputStream in=new BufferedInputStream(client.getInputStream());
   if(!line(in).matches("GET /ota[.]bin HTTP/1[.][01]"))throw new IOException("مسار تنزيل غير مطابق");
   int count=0;while(!line(in).isEmpty())if(++count>64)throw new IOException("HTTP headers");
   OutputStream out=client.getOutputStream();
   out.write(("HTTP/1.0 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: "+image.length+"\r\nConnection: close\r\n\r\n").getBytes(US_ASCII));
   int last=-1;
   for(int i=0;i<image.length;i+=512){
    int n=Math.min(512,image.length-i);out.write(image,i,n);out.flush();
    int pct=(i+n)*100/image.length;if(pct!=last)progress.show(last=pct);
    Thread.sleep(5);
   }
  }
 }
 static boolean local(String s){
  if(!s.matches("[0-9]{1,3}([.][0-9]{1,3}){3}"))return false;
  String[] parts=s.split("[.]");
  for(String p:parts)if(Integer.parseInt(p)>255||p.length()>1&&p.startsWith("0"))return false;
  int a=Integer.parseInt(parts[0]),b=Integer.parseInt(parts[1]);
  return a==10||a==192&&b==168||a==172&&b>=16&&b<=31;
 }
 static byte[] relay(int channel,boolean on){
  if(channel<0||channel>4)throw new IllegalArgumentException();
  return new byte[]{(byte)channel,(byte)(on?1:0)};
 }
}
