package com.ayman.voltrahome;

import java.util.*;
import org.json.*;

final class Discovery {
 interface Api { JSONObject get(String address,String endpoint)throws Exception; }
 static String key(String mac){return mac.replace(":","").replace("-","").toUpperCase(Locale.ROOT);}
 static long number(String ip){
  long result=0;
  for(String p:ip.split("[.]"))result=(result<<8)|Integer.parseInt(p);
  return result;
 }
 static String addr(long x){return (x>>24)+"."+((x>>16)&255)+"."+((x>>8)&255)+"."+(x&255);}
 // Bound automatic lookup to the directly connected private Wi-Fi segment.
 static List<String> candidates(String phone,int prefix,Collection<String> known){
  Set<String> ips=new LinkedHashSet<>();
  if(!Wire.local(phone)||prefix<8||prefix>30)return new ArrayList<>();
  long self=number(phone),range=1L<<(32-prefix),first=self&~(range-1),last=first+range-1;
  for(String s:known)if(Wire.local(s)&&!s.equals(phone)&&number(s)>first&&number(s)<last)ips.add(s);
  long size=Math.min(range,1024),start=self&~(size-1);
  for(long x=start;x<start+size;x++)if(x!=self&&x>first&&x<last){
   String ip=addr(x);if(Wire.local(ip))ips.add(ip);
  }
  return new ArrayList<>(ips);
 }
 static JSONObject lookup(String ip,Api api)throws Exception{
  String version=api.get(ip,"version").optString("version","");
  if(!version.matches("2[.][0-9]{1,2}[.][0-9]{1,3}"))return null;
  JSONObject status=api.get(ip,"status");
  String mac=key(status.optString("mac",""));
  if(!mac.matches("[A-F0-9]{12}")||mac.equals("000000000000")||mac.equals("FFFFFFFFFFFF")||
     status.optInt("state")!=5||!status.has("uptime_ms")||!status.has("ssid_hex"))return null;
  JSONObject device=api.get(ip,"device");
  JSONArray ports=device.getJSONArray("channels");
  if(ports.length()!=4||!device.has("hardware_ready")||!device.has("power_mw")||!device.has("meter_wh"))return null;
  int count=0;
  for(int i=0;i<4;i++){
   JSONObject port=ports.getJSONObject(i);
   if(!port.has("on")||!port.has("name")||!port.has("power_mw"))return null;
   if(port.optBoolean("on"))count++;
  }
  return new JSONObject().put("mac",mac).put("ip",ip).put("version",version)
   .put("name",device.getString("name")).put("watts",device.opt("power_mw")).put("running",count);
 }
}
