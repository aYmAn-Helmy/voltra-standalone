package com.ayman.voltrahome;
import org.json.*;
import java.io.*;
import java.nio.file.*;
public class SettingsTest {
 public static void main(String[] args)throws Exception{
  JSONObject c=new JSONObject("{\"device\":\"غرفة المعيشة\",\"channels\":[\"TV\",\"جهاز\",\"Light\",\"Router\"],\"broker\":\"192.168.0.2\",\"port\":1883,\"language\":1,\"user\":\"home\",\"topic\":\"mttl\",\"enabled\":true,\"protection\":{\"enabled\":7,\"current\":7500,\"power\":1300,\"temperature\":85},\"timer_minutes\":[75,0,0,1440],\"button_lock\":2}");
  String hex="78005b0482110201";while(hex.length()<100)hex+="00";c.put("schedule_hex",hex);
  Files.write(Paths.get("out/config.bin"),Settings.pack(c,"test-only"));
  JSONObject other=new JSONObject(c.toString());
  if(!Settings.same(c,other))throw new AssertionError();
  other.put("button_lock",4);if(Settings.same(c,other))throw new AssertionError();
  c.getJSONArray("timer_minutes").put(2,5);
  try{Settings.pack(c,"");throw new AssertionError();}catch(IOException ok){}
  c.getJSONArray("timer_minutes").put(2,0);
  c.getJSONObject("protection").put("power",3001);
  try{Settings.pack(c,"");throw new AssertionError();}catch(IOException ok){}
  System.out.println("PASS stale configuration, conflicts and protection limits");
 }
}
