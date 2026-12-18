package com.ayman.voltrahome;
import java.io.*;
import java.util.Arrays;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Settings {
 static void check(boolean ok)throws IOException{if(!ok)throw new IOException("راجع قيم إعدادات المشترك");}
 static void word(ByteArrayOutputStream b,int v){b.write(v);b.write(v>>>8);}
 static void field(ByteArrayOutputStream b,String v,int limit)throws Exception{
  byte[] f=v.getBytes(UTF_8);check(f.length<=limit&&!v.matches("(?s).*[\\x00-\\x1f\\x7f].*"));
  b.write(f.length);b.write(f);
 }
 static byte[] pack(JSONObject c,String password)throws Exception{
  ByteArrayOutputStream b=new ByteArrayOutputStream();
  int lang=c.getInt("language"),port=c.getInt("port"),locks=c.getInt("button_lock");
  check(lang>=0&&lang<=1&&port>0&&port<=65535&&locks>=0&&locks<16);
  b.write(7);b.write(lang);b.write(c.getBoolean("enabled")?1:0);word(b,port);
  JSONArray names=c.getJSONArray("channels"),timers=c.getJSONArray("timer_minutes");
  check(names.length()==4&&timers.length()==4);
  for(int i=-1;i<4;i++){String name=i<0?c.getString("device"):names.getString(i);check(!name.trim().isEmpty());field(b,name,64);}
  b.write(0);b.write(0);
  field(b,c.getString("broker"),253);field(b,c.getString("user"),64);field(b,password,64);field(b,c.getString("topic"),64);
  JSONObject p=c.getJSONObject("protection");
  int mask=p.getInt("enabled"),t=p.getInt("temperature"),a=p.getInt("current"),w=p.getInt("power");
  check(mask>=0&&mask<8&&t>=50&&t<=90&&a>=1000&&a<=16000&&w>=100&&w<=3000);
  b.write(mask);word(b,t);word(b,a);word(b,w);
  String hex=c.getString("schedule_hex");check(hex.matches("[a-fA-F0-9]{100}"));
  byte[] table=new byte[50];for(int k=0;k<50;k++)table[k]=(byte)Integer.parseInt(hex.substring(k*2,k*2+2),16);
  int offset=(short)((table[0]&255)|(table[1]<<8));check(offset>=-720&&offset<=840&&offset%15==0);
  for(int k=2;k<50;k+=6){
   int minute=(table[k]&255)|(table[k+1]<<8),kind=table[k+2]&127,day=table[k+3],ch=table[k+4],on=table[k+5];
   check(minute>=0&&minute<1440&&kind<=4&&ch>=0&&ch<=4&&on>=0&&on<=1);
   check(kind==2?day>0:kind==3?day>0&&day<=31:day==0);
   if(kind==0)check(minute==0&&table[k+2]==0&&ch==0&&on==0);
   else for(int i=0;i<4;i++)if((ch==4||ch==i)&&timers.getInt(i)>0)throw new IOException("لا يمكن الجمع بين المؤقت والجدول لنفس المخرج");
  }
  b.write(table);b.write(locks);
  for(int i=0;i<4;i++){int m=timers.getInt(i);check(m>=0&&m<=1440);word(b,m);}
  return b.toByteArray();
 }
 static boolean same(JSONObject a,JSONObject b)throws Exception{return Arrays.equals(pack(a,""),pack(b,""));}
}
