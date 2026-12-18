package com.ayman.voltrahome;
import org.json.*;
import java.util.*;
public class DiscoveryTest {
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  List<String> ips=Discovery.candidates("192.168.2.140",25,Arrays.asList("192.168.2.182","192.168.2.12","8.8.8.8"));
  check(ips.size()==125&&ips.get(0).equals("192.168.2.182")&&!ips.contains("192.168.2.140")&&!ips.contains("192.168.2.12"));
  check(Discovery.candidates("10.1.2.3",16,Arrays.asList("10.1.25.12")).size()==1023);
  check(Discovery.candidates("192.168.0.2",24,Collections.emptyList()).size()==253);
  check(Discovery.candidates("8.8.8.8",24,Collections.emptyList()).isEmpty());
  Discovery.Api api=(host,path)->{
   if(path.equals("version"))return new JSONObject().put("version",host.endsWith(".5")?"1.0.66":host.endsWith(".3")?"2.1.1":"2.1.2");
   if(path.equals("status"))return new JSONObject().put("uptime_ms",5000).put("state",5).put("mac","AA:BB:CC:DD:EE:0"+host.substring(host.length()-1)).put("ssid_hex","4142");
   if(!path.equals("device"))throw new AssertionError();
   JSONArray ports=new JSONArray();
   for(int i=0;i<(host.endsWith(".4")?3:4);i++)ports.put(new JSONObject().put("name","Outlet").put("on",i%2==0).put("power_mw",100));
   return new JSONObject().put("name","Strip").put("hardware_ready",true).put("power_mw",400).put("meter_wh",42).put("channels",ports);
  };
  for(int j=2;j<=5;j++){
   JSONObject device=Discovery.lookup("192.168.2."+j,api);
   if(j>=4)check(device==null);else check(device.getInt("running")==2&&device.getString("mac").equals("AABBCCDDEE0"+j));
  }
  Wire.image(new java.io.FileInputStream("assets/comMTTL-W01_2.1.1.fwr"),Wire.PREVIOUS);
  try{Wire.image(new java.io.FileInputStream("assets/comMTTL-W01_2.1.1.fwr"),Wire.STANDALONE);throw new AssertionError();}catch(java.io.IOException expected){}
  System.out.println("PASS private Wi-Fi ranges, known addresses, two compatible devices, wrong device rejection and 2.1.1 integrity");
 }
}
