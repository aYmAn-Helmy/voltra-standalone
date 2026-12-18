package com.ayman.voltrahome;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.*;
import android.net.wifi.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.text.InputType;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static com.ayman.voltrahome.Wire.*;

public class Home extends Activity {
 
 final Handler ui=new Handler(Looper.getMainLooper());
 final ExecutorService pool=Executors.newSingleThreadExecutor();
 ConnectivityManager cm; SharedPreferences prefs;
 FrameLayout container; WebView surface;
 volatile Network direct; ConnectivityManager.NetworkCallback callback;
 boolean busy,active; int screen; String selected="",ver="",permissionSuffix;
 static final String SETUP="192.168.4.1";
 int epoch;boolean polling;
 JSONObject latest;String startTab="dash";
 public void onCreate(Bundle b){
  super.onCreate(b);cm=getSystemService(ConnectivityManager.class);prefs=getSharedPreferences("home",0);
  container=new FrameLayout(this);container.setBackgroundColor(0xff0c1018);
  container.setOnApplyWindowInsetsListener((v,i)->{
   v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i.consumeSystemWindowInsets();
  });
  setContentView(container);surface=new WebView(this);surface.setBackgroundColor(0xff0c1018);container.addView(surface);
  WebSettings s=surface.getSettings();s.setJavaScriptEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setBlockNetworkLoads(true);
  surface.setWebViewClient(new WebViewClient(){
   public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}
   public void onPageFinished(WebView w,String url){home();}
  });
  surface.addJavascriptInterface(new Bridge(),"Voltra");
  try{cm.registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),wifiChanges,ui);}catch(RuntimeException ignored){}
  try{surface.loadDataWithBaseURL("https://voltra.invalid/",new String(read(getAssets().open("home.html"),500000),UTF_8),"text/html","UTF-8",null);}
  catch(Exception e){Toast.makeText(this,"تعذّر فتح الواجهة",Toast.LENGTH_LONG).show();finish();}
 }
 void js(String code){if(!isDestroyed())surface.evaluateJavascript(code,null);}
 String q(String s){return JSONObject.quote(s);}
 void say(String text){js("msg("+q(text)+")");}
 String chosen=STANDALONE,exportVersion=STANDALONE;
 final ExecutorService finders=Executors.newFixedThreadPool(12);
 volatile int generation;
 boolean ready;
 Network searchingNetwork;
 final Runnable refreshWifi=()->{if(active&&ready&&!busy&&screen==0&&direct==null)js("resumeFind()");};
 final ConnectivityManager.NetworkCallback wifiChanges=new ConnectivityManager.NetworkCallback(){
  public void onAvailable(Network n){
   if(!n.equals(searchingNetwork)){ui.removeCallbacks(refreshWifi);ui.postDelayed(refreshWifi,1100);}
  }
  public void onLost(Network n){
   if(n.equals(searchingNetwork)){stopSearch();searchingNetwork=null;ui.removeCallbacks(refreshWifi);ui.postDelayed(refreshWifi,600);}
  }
 };
 void stopSearch(){
  generation++;
  if(finders instanceof ThreadPoolExecutor)((ThreadPoolExecutor)finders).getQueue().clear();
 }
 void remember(String ip,String id,String name){
  String key=Discovery.key(id);
  SharedPreferences.Editor edit=prefs.edit();
  for(String k:prefs.getAll().keySet())if(k.startsWith("mac")){
   String old=k.substring(3);
   String existing=Discovery.key(prefs.getString(k,""));
   if(!existing.equals(key)&&!ip.equals(old))continue;
   for(int j=0;j<4;j++){
    String prior="label"+old+"_"+j;
    if(prefs.contains(prior))edit.putString("alias"+existing+"_"+j,prefs.getString(prior,"")).remove(prior);
   }
   if(!old.equals(ip))edit.remove(k).remove("name"+old);
  }
  edit.putString("mac"+ip,key).putString("name"+ip,name).apply();
 }
 JSONObject aliases(String ip,String mac)throws Exception{
  JSONObject out=new JSONObject();
  for(int i=0;i<4;i++){
   String label=prefs.getString("alias"+Discovery.key(mac)+"_"+i,prefs.getString("label"+ip+"_"+i,null));
   if(label!=null)out.put(ip+"_"+i,new JSONObject(label));
  }
  return out;
 }
 void discover(){
  if(!active||busy||screen!=0||direct!=null)return;
  stopSearch();ui.removeCallbacks(refreshWifi);final int run=generation;
  try{
   Network n=wifi();searchingNetwork=n;LinkProperties props=cm.getLinkProperties(n);
   if(props==null)throw new IOException();
   List<String> known=new ArrayList<>();
   for(String k:prefs.getAll().keySet())if(k.startsWith("mac"))known.add(k.substring(3));
   LinkAddress localAddr=null;
   for(LinkAddress la:props.getLinkAddresses())if(la.getAddress() instanceof Inet4Address&&local(la.getAddress().getHostAddress())){localAddr=la;break;}
   if(localAddr==null)throw new IOException();
   List<String> ips=Discovery.candidates(localAddr.getAddress().getHostAddress(),localAddr.getPrefixLength(),known);
   int total=ips.size();if(total==0)throw new IOException();
   js("progress(0,"+total+","+(localAddr.getPrefixLength()<22)+")");
   Set<String> seen=new HashSet<>();
   int[] done={0};
   for(String host:ips)finders.execute(()->{
    if(run!=generation)return;
    JSONObject match=null;
    try{
     match=Discovery.lookup(host,(address,endpoint)->{
      if(run!=generation)throw new IOException();
      return http(n,address,endpoint,null,"",true,true);
     });
    }catch(Exception ignored){}
    final JSONObject hit=match;
    ui.post(()->{
     if(run!=generation||!active||screen!=0||busy)return;
     if(hit!=null&&seen.add(hit.optString("mac"))){
      String id=hit.optString("mac");remember(host,id,hit.optString("name"));
      try{js("found("+hit+","+aliases(host,id)+")");}catch(Exception ignored){}
     }
     int count=++done[0];
     if(count==total||count%12==0)js("progress("+count+","+total+")");
    });
   });
  }catch(Exception e){js("progress(-1,0)");}
 }
 void home(){
  stopSearch();ready=true;
  release();screen=0;epoch++;selected="";latest=null;
  try{
   JSONArray devices=new JSONArray();JSONObject labels=new JSONObject();
   for(String key:new TreeSet<>(prefs.getAll().keySet())){
    if(key.startsWith("mac")){
     String ip=key.substring(3),id=Discovery.key(prefs.getString(key,""));
     JSONObject stored=aliases(ip,id);
     for(int j=0;j<4;j++)if(stored.has(ip+"_"+j))labels.put(ip+"_"+j,stored.get(ip+"_"+j));
     devices.put(new JSONObject().put("mac",id).put("ip",ip).put("name",prefs.getString("name"+ip,"MTTL-W01")));
    }else if(key.startsWith("label"))labels.put(key.substring(5),new JSONObject(prefs.getString(key,"{}")));
   }
   js("init("+new JSONObject().put("devices",devices).put("labels",labels).put("light",prefs.getBoolean("light",false))+")");
  }catch(Exception e){say("تعذر تحميل الأجهزة");}
 }
 public final class Bridge{
  @JavascriptInterface public void send(String json){
   ui.post(()->{if(busy||isDestroyed())return;
    try{handle(new JSONObject(json));}catch(Exception failure){say("راجع البيانات وحاول مرة أخرى");}
   });
  }
 }
 void handle(JSONObject request)throws Exception{
  String ip=request.optString("ip"),action=request.getString("a");
  int i=request.optInt("i",-1);
  switch(action){
   case "discover":discover();return;
   case "cancelSearch":stopSearch();return;
   case "home":home();return;
   case "quit":finish();return;
   case "theme":prefs.edit().putBoolean("light",request.optBoolean("light")).apply();return;
   case "forget":stopSearch();
    if(!local(ip))return;
    confirm("نسيان المشترك؟",ip+" • سيتم حذفه من هذا الهاتف فقط.",()->{
     SharedPreferences.Editor e=prefs.edit().remove("mac"+ip).remove("name"+ip);
     for(int j=0;j<4;j++)e.remove("label"+ip+"_"+j).remove("alias"+Discovery.key(prefs.getString("mac"+ip,""))+"_"+j);e.apply();home();
    });return;
   case "open":stopSearch();
    if(!local(ip)){say("اكتب عنوان IP محليًا صحيحًا");return;}
    startTab=request.optString("tab","dash");release();open(ip);return;
   case "fallback":release();js("go('fallback')");return;
   case "export":exportVersion=PREVIOUS.equals(request.optString("target"))?PREVIOUS:STANDALONE;
    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"comMTTL-W01_"+exportVersion+".fwr"),40);return;
   case "tool":startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/ttaengz/mttl-w01-matterbridge/tree/main/tools")));return;
   case "connect":
    chosen=PREVIOUS.equals(request.optString("target"))?PREVIOUS:STANDALONE;
    String suffix=request.getString("suffix").replaceFirst("^TONLY_TAP_","");
    if((request.optBoolean("factory")||!suffix.isEmpty())&&!suffix.matches("[A-Za-z0-9]{7}")){say("اكتب آخر 7 حروف وأرقام من اسم الشبكة");return;}
    connect(suffix);return;
   case "scan":if(direct!=null||screen==1)networks();return;
   case "join":
    if(direct==null){setup("أعد الاتصال بشبكة الإعداد");return;}
    join(direct,request.getString("ssid"),request.getString("pass"));return;
  }
  if(screen!=1||latest==null||selected.isEmpty())return;
  switch(action){
   case "relay":if(i>=0&&i<=4)switchIt(i,request.getBoolean("on"));break;
   case "label":
    String name=request.getString("name"),icon=request.getString("icon");
    if(i>=0&&i<4&&name.length()<=32&&icon.matches("plug|tv|game|router|lamp|phone")){
     prefs.edit().putString("alias"+Discovery.key(prefs.getString("mac"+selected,""))+"_"+i,new JSONObject().put("name",name).put("icon",icon).toString()).apply();
     js("toast('تم حفظ التخصيص')");
    }break;
   case "config":config(request.getString("section"));break;
   case "commit":saveConfig(request);break;
   case "diagnostics":diagnostics();break;
   case "choose":pickerIP=selected;startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),41);break;
   case "changeWifi":confirm("تغيير شبكة المشترك؟","قد يتغير عنوان الجهاز وتنقطع الجلسة.",()->join(null,request.optString("ssid"),request.optString("pass")));break;
   case "stock":if(ver.equals(STANDALONE)||ver.equals(PREVIOUS))update(STOCK);break;
   case "update":
    String target=request.optString("target","");
    if(ver.matches("2[.]0[.][0-9]+|2[.]1[.][012]")&&(target.equals(STANDALONE)||target.equals(PREVIOUS))&&!target.equals(ver))update(target);
    break;
  }
 }
 void dashboard(JSONObject d){screen=1;latest=d;js("showDevice("+q(selected)+","+q(ver)+","+d+","+q(startTab)+")");schedule();}
 void render(JSONObject d){latest=d;js("sample("+d+")");}
 void setup(String m){release();screen=3;js("go('setup')");say(m);}
 void firmware(){js("ver="+q(ver)+";go('firm')");}
 void confirm(String title,String desc,Runnable ok){
  new AlertDialog.Builder(this).setTitle(title).setMessage(desc).setNegativeButton("إلغاء",null).setPositiveButton("تأكيد",(d,i)->{if(!busy)ok.run();}).show();
 }
 interface Job{Runnable run()throws Exception;}
 void work(String title,Job job){
  if(busy)return;busy=true;js("lock(true)");say(title);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  pool.execute(()->{
   Runnable result;
   try{result=job.run();}catch(Exception e){
    String error=e instanceof SocketTimeoutException?"انتهت مهلة الاتصال":e instanceof ConnectException?"تعذّر الوصول للمشترك":e.getMessage();
    result=()->{say("لم يتم التأكيد • "+error+"\nراجع شبكة الواي فاي وحالة الجهاز قبل المحاولة مجددًا.");};
   }
   Runnable next=result;ui.post(()->{busy=false;js("lock(false)");getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(!isDestroyed()){js("msg(\"\")");next.run();}});
  });
 }
 Network wifi()throws IOException{
  if(direct!=null)return direct;
  for(Network n:cm.getAllNetworks()){
   NetworkCapabilities c=cm.getNetworkCapabilities(n);if(c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return n;
  }throw new IOException("اتصل بالواي فاي أولًا");
 }
 JSONObject http(Network n,String ip,String path,byte[] data,String type)throws Exception{
  return http(n,ip,path,data,type,true);
 }
 JSONObject http(Network n,String ip,String path,byte[] data,String type,boolean keep)throws Exception{
  return http(n,ip,path,data,type,keep,false);
 }
 JSONObject http(Network n,String ip,String path,byte[] data,String type,boolean keep,boolean lookup)throws Exception{
  if(!local(ip))throw new IOException("اكتب عنوان IPv4 محلي صحيح");
  String origin="http://"+ip;
  HttpURLConnection c=(HttpURLConnection)n.openConnection(new URL(origin+"/api/"+path),java.net.Proxy.NO_PROXY);
  c.setConnectTimeout(lookup?750:4500);c.setReadTimeout(lookup?1500:type.contains("fwr")?180000:6000);c.setUseCaches(false);c.setInstanceFollowRedirects(false);
  c.setRequestProperty("Connection","close");
  try{
   if(data!=null){
    c.setDoOutput(true);c.setRequestMethod("POST");c.setFixedLengthStreamingMode(data.length);
    if(path.equals("config"))c.setRequestProperty("X-MTTL-Keep-Password",keep?"1":"0");
    c.setRequestProperty("Origin",origin);c.setRequestProperty("Content-Type",type);
    try(OutputStream out=c.getOutputStream()){out.write(data);}
   }
   int code=c.getResponseCode();if(code<200||code>=300)throw new IOException("HTTP "+code);
   String body=new String(read(c.getInputStream(),65536),UTF_8).trim();
   return body.isEmpty()?new JSONObject():new JSONObject(body);
  }finally{c.disconnect();}
 }
 JSONObject get(Network n,String ip,String path)throws Exception{return http(n,ip,path,null,"");}
 String identify(Network n,String ip)throws Exception{
  JSONObject st=get(n,ip,"status");String id=st.getString("mac");long stamp=SystemClock.elapsedRealtime();ui.post(()->{if(screen==1&&selected.equals(ip))js("tick("+st+","+Math.max(0,SystemClock.elapsedRealtime()-stamp)+")");});
  if(st.optInt("state")!=5)throw new IOException("المشترك خارج وضع الاتصال بالراوتر");
  if(!id.replace(":","").replace("-","").matches("[A-Fa-f0-9]{12}")||!st.has("uptime_ms"))throw new IOException("هوية غير معروفة");
  String saved=prefs.getString("mac"+ip,id);
  if(!Discovery.key(id).equals(Discovery.key(saved)))throw new IOException("الجهاز على العنوان ده اتغيّر. ارجع لمشتركاتي لإعادة البحث");
  return id;
 }
 JSONObject device(Network n,String ip)throws Exception{
  JSONObject d=get(n,ip,"device");if(d.getJSONArray("channels").length()!=4||!d.has("hardware_ready")||!d.has("power_mw"))throw new IOException("الجهاز غير متوافق");
  return d;
 }
 void open(String ip){
  work("جارٍ التحقق من المشترك…",()->{
   Network n=wifi();String id=identify(n,ip);String v=get(n,ip,"version").getString("version");JSONObject d=device(n,ip);
   return ()->{selected=ip;ver=v;remember(ip,id,d.optString("name","MTTL-W01"));dashboard(d);};
  });
 }
 void schedule(){
  int serial=++epoch;
  ui.postDelayed(()->{
   if(serial!=epoch||screen!=1||!active)return;
   if(!busy&&!polling){
    polling=true;String ip=selected;
    pool.execute(()->{try{Network n=wifi();identify(n,ip);JSONObject d=device(n,ip);ui.post(()->{if(screen==1&&serial==epoch&&!busy)render(d);});}
     catch(Exception e){ui.post(()->{if(screen==1&&serial==epoch){if(!busy)js("offline()");}});}
     finally{ui.post(()->polling=false);}});
   }
   ui.postDelayed(()->{if(screen==1&&serial==epoch)schedule();},4500);
  },1500);
 }
 void switchIt(int ch,boolean on){
  String ip=selected;
  confirm(on?"تأكيد التشغيل":"تأكيد فصل الكهرباء",ch==4?"هيتم تغيير حالة كل المخارج. تأكد إن الأجهزة جاهزة.":"مخرج "+(ch+1)+" • "+prefs.getString("name"+ip,ip),()->work("في انتظار حالة المشترك…",()->{
   Network n=wifi();identify(n,ip);
   if(!device(n,ip).optBoolean("hardware_ready"))throw new IOException("المخارج غير جاهزة");
   if(!http(n,ip,"control",relay(ch,on),"application/octet-stream").optBoolean("accepted"))throw new IOException("رُفض الأمر");
   for(int k=0;k<8;k++){
    Thread.sleep(500);JSONObject d=device(n,ip);boolean ok=true;
    for(int i=0;i<4;i++)if(i==ch||ch==4)ok&=Boolean.valueOf(on).equals(d.getJSONArray("channels").getJSONObject(i).opt("on"));
    if(ok)return ()->{render(d);js("toast('تم تأكيد حالة المشترك')");};
   }throw new IOException("تم قبول الطلب ولم تتأكد الحالة");
  }));
 }
 void release(){
  if(callback!=null){try{cm.unregisterNetworkCallback(callback);}catch(Exception ignored){}callback=null;}direct=null;
 }
 void connect(String suffix){
  String permission=Build.VERSION.SDK_INT>=33?"android.permission.NEARBY_WIFI_DEVICES":"android.permission.ACCESS_FINE_LOCATION";
  if(checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED){
   permissionSuffix=suffix;requestPermissions(Build.VERSION.SDK_INT>=33?new String[]{permission}:new String[]{"android.permission.ACCESS_COARSE_LOCATION",permission},7);return;
  }
  release();boolean original=!suffix.isEmpty();String ssid=original?"TONLY_TAP_"+suffix:"MTTL-W01-SETUP";
  try{
   WifiNetworkSpecifier.Builder spec=new WifiNetworkSpecifier.Builder().setSsid(ssid);
   if(original)spec.setWpa2Passphrase("LGU_"+suffix);
   NetworkRequest req=new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(spec.build()).build();
   callback=new ConnectivityManager.NetworkCallback(){
    public void onAvailable(Network n){
     if(callback!=this||busy||direct!=null)return;direct=n;
     if(original){
      say("متصل بشبكة "+ssid+" • راجع الموديل على الملصق");
      confirm("تثبيت "+chosen+" على "+ssid+"؟","أؤكد أن الموديل MTTL-W01 وأن المشترك على نظام المصنع. لا تفصل الكهرباء ولا تغلق التطبيق أثناء الكتابة. عدم توافق العتاد ممكن يتطلب إصلاحًا بأدوات خارجية.",()->install(n));
     }else verifySetup(n);
    }
    public void onUnavailable(){if(callback==this){callback=null;say("تعذّر الاتصال بـ "+ssid+" • تأكد من الاسم وتشغيل الواي فاي وخدمة الموقع.");}}
    public void onLost(Network n){if(callback==this&&n.equals(direct)){direct=null;if(!busy)say("انقطع اتصال الإعداد. راجع الشبكة بعد إعادة التشغيل.");}}
   };
   say("وافق على الاتصال بشبكة "+ssid);cm.requestNetwork(req,callback,ui,60000);
  }catch(Exception e){release();say("تعذّر طلب الاتصال • "+e.getMessage());}
 }
 public void onRequestPermissionsResult(int code,String[] p,int[] result){
  super.onRequestPermissionsResult(code,p,result);
  if(code==7&&permissionSuffix!=null){if(result.length>0&&result[result.length-1]==0)connect(permissionSuffix);else say("اسمح للتطبيق بالاتصال بالأجهزة القريبة من إعدادات الأذونات.");}
 }
 protected void onActivityResult(int code,int status,Intent data){
  super.onActivityResult(code,status,data);
  if(code==41&&status==RESULT_OK&&data!=null&&data.getData()!=null)uploadPicked(data.getData());
  if(code==40&&status==RESULT_OK&&data!=null&&data.getData()!=null){
   work("جارٍ حفظ الملف…",()->{
    byte[] bytes=file(exportVersion);
    try(OutputStream stream=getContentResolver().openOutputStream(data.getData(),"wt")){if(stream==null)throw new IOException("تعذّر فتح الملف");stream.write(bytes);}
    return ()->say("تم حفظ ملف النسخة المستقلة "+exportVersion);
   });
  }
 }
 byte[] file(String version)throws Exception{
  return image(getAssets().open("comMTTL-W01_"+version+".fwr"),version);
 }
 void install(Network n){
  work("فحص الملف والاتصال المحلي…",()->{
   byte[] data=file(chosen);InetAddress target=InetAddress.getByName("192.168.1.1");
   try(ServerSocket listener=new ServerSocket();Socket command=n.getSocketFactory().createSocket();DatagramSocket route=new DatagramSocket()){
    n.bindSocket(route);route.connect(target,30300);InetAddress ip=route.getLocalAddress();
    if(!ip.getHostAddress().startsWith("192.168.1."))throw new IOException("شبكة الإعداد غير متوافقة");
    listener.setReuseAddress(true);
    try{listener.bind(new InetSocketAddress(ip,80),1);}catch(IOException e){throw new IOException("تعذّر فتح منفذ 80 على الموبايل. لم يتم إرسال أمر. استخدم أداة الكمبيوتر للتثبيت الأول.");}
    command.connect(new InetSocketAddress(target,30300),6000);
    ui.post(()->{say("انتظار طلب التحميل • لا تغلق التطبيق");});
    serve(listener,command,target,data,pct->ui.post(()->say("نقل الملف   "+pct+"%   •   لا تفصل الكهرباء")));
   }
   return ()->setup("اكتمل نقل الملف فقط. انتظر ثبات لمبة التشغيل وظهور شبكة الإعداد، ثم اضغط التحقق لمعرفة الإصدار المثبّت.");
  });
 }
 void verifySetup(Network n){
  work("فحص النسخة المثبّتة…",()->{
   String v=get(n,SETUP,"version").getString("version");JSONObject st=get(n,SETUP,"status");
   if(!v.startsWith("2.")||st.getInt("state")!=2)throw new IOException("الجهاز خارج وضع الإعداد • "+v);
   return ()->{
    js("setupInfo="+q("الإصدار "+v+"   •   "+st.optString("mac"))+";go('credentials')");
   };
  });
 }
 void join(Network n,String a,String b){
     if(a.isEmpty()||a.getBytes(UTF_8).length>32||(!b.isEmpty()&&(b.length()<8||b.length()>63))){say("راجع اسم الشبكة وطول كلمة السر");return;}
     work("إرسال بيانات الشبكة…",()->{
      String body="ssid="+URLEncoder.encode(a,"UTF-8")+"&password="+URLEncoder.encode(b,"UTF-8");
      Network network=n==null?wifi():n;String host=n==null?selected:SETUP;if(n==null)identify(network,host);
      if(!http(network,host,"wifi",body.getBytes(UTF_8),"application/x-www-form-urlencoded").optBoolean("accepted"))throw new IOException("لم يتم تأكيد استلام البيانات");
      return ()->{home();say("استلم المشترك البيانات. اتصل بشبكة المنزل وسيبحث التطبيق عن المشترك تلقائيًا.");};
     });
 }
 void update(String target){
  boolean stock=target.equals(STOCK);
  String warning=ver.equals(STANDALONE)&&target.equals(PREVIOUS)?"هترجع لإصدار أقدم. دوّن إعداداتك وقراءات الطاقة قبل المتابعة. ":ver.startsWith("2.0.")?"الانتقال من 2.0 يفقد الإعدادات والعدادات ويتطلب إعادة الربط. ":"";
  confirm("تثبيت "+target+" على "+selected+"؟",warning+(stock?"هتفقد التحكم المحلي والتطبيق هيحتاج التثبيت الأول من جديد. ":"")+"افصل الأحمال أولًا، واترك المشترك موصولًا بالكهرباء والتطبيق مفتوحًا حتى انتهاء العملية.",()->work("جارٍ إرسال النسخة. لا تفصل الكهرباء…",()->{
   Network n=wifi();String ip=selected;String id=identify(n,ip);JSONObject s=get(n,ip,"firmware/status");
   if(!s.optBoolean("ota_ready")||!ver.equals(s.optString("version")))throw new IOException("المشترك غير جاهز أو الإصدار تغيّر");
   JSONObject r=http(n,ip,"firmware/upload",file(target),"application/x-mttl-fwr");
   if(!r.optBoolean("already_installed")&&!(r.optBoolean("written")&&r.optBoolean("activated")))throw new IOException("لم يتم تأكيد الكتابة. لا تعاود الإرسال قبل فحص الإصدار");
   if(stock)return ()->{home();say("الجهاز أكد الكتابة. انتظر ظهور شبكة المصنع للتحقق من إعادة التشغيل.");};
   for(int i=0;i<16;i++){
    Thread.sleep(4000);try{if(target.equals(get(n,ip,"version").optString("version"))&&id.equals(identify(n,ip)))return ()->{ver=target;firmware();say("تم تأكيد الإصدار "+target);};}catch(Exception ignored){}
   }
   return ()->{home();say("الجهاز أكد الكتابة. انتظر إعادة التشغيل وافتح المشترك من نتائج البحث للتحقق من الإصدار.");};
  }));
 }
 void config(String section){
  work("قراءة إعدادات المشترك…",()->{
   Network n=wifi();String ip=selected;identify(n,ip);
   JSONObject c=get(n,ip,"config");Settings.pack(c,"");
   JSONObject st=get(n,ip,"status");
   return ()->js("loaded("+q(section)+","+c+","+st+")");
  });
 }
 void saveConfig(JSONObject request)throws Exception{
  JSONObject base=request.getJSONObject("base"),patch=request.getJSONObject("patch");
  String pass=request.optString("password","");
  boolean keep=pass.isEmpty()&&!request.optBoolean("clear");
  Settings.pack(base,"");
  String ip=selected;
  Runnable apply=()->work("حفظ الإعدادات والتحقق منها…",()->{
   Network n=wifi();identify(n,ip);
   JSONObject fresh=get(n,ip,"config");
   if(!Settings.same(fresh,base)||fresh.optBoolean("mqtt_password_set")!=base.optBoolean("mqtt_password_set"))
    throw new IOException("تغيّرت الإعدادات. ارجع وافتح القسم مجددًا قبل الحفظ");
   for(String k:new String[]{"device","channels","language","button_lock","protection","timer_minutes","schedule_hex","enabled","port","broker","topic","user"})
    if(patch.has(k))fresh.put(k,patch.get(k));
   byte[] body=Settings.pack(fresh,pass);
   try{
    try{http(n,ip,"config",body,"application/octet-stream",keep);}
    catch(IOException e){if(!keep||e.getMessage()!=null&&e.getMessage().startsWith("HTTP "))throw e;}
   }finally{Arrays.fill(body,(byte)0);}
   for(int i=0;i<12;i++){
    Thread.sleep(300);
    JSONObject saved;
    try{saved=get(n,ip,"config");}catch(IOException e){continue;}
    if(saved.optBoolean("persistent")&&Settings.same(fresh,saved)&&saved.optBoolean("mqtt_password_set")== (keep?base.optBoolean("mqtt_password_set"):!pass.isEmpty())){
     String name=saved.getString("device");
     return ()->{prefs.edit().putString("name"+ip,name).apply();js("savedConfig("+saved+")");};
    }
   }
   throw new IOException("لم يؤكد المشترك الحفظ الدائم. أعد فتح القسم لقراءة الإعدادات");
  });
  String summary=patch.has("protection")?"تعديل حدود الحماية يؤثر على المخارج الأربعة. تأكد أن القيم مناسبة للأحمال.":patch.has("schedule_hex")?"راجع التوقيت والمخارج. تعمل الجداول حتى بعد إغلاق الهاتف.":patch.has("timer_minutes")?"يبدأ المؤقت المعدّل من جديد إذا كان المخرج يعمل.":"سيُطبّق التغيير على المشترك نفسه.";
  confirm("حفظ على "+ip+"؟",summary,apply);
 }
 void networks(){
  work("البحث عن الشبكات من المشترك…",()->{
   Network n=wifi();String ip=direct==null?selected:SETUP;if(direct==null)identify(n,ip);
   http(n,ip,"scan",new byte[0],"application/octet-stream");
   for(int k=0;k<16;k++){
    Thread.sleep(500);JSONObject scan=get(n,ip,"scan");if(scan.optBoolean("pending"))continue;
    if(scan.optBoolean("failed"))break;
    JSONArray found=scan.getJSONArray("networks");return ()->js("networks("+found+")");
   }throw new IOException("تعذّر البحث. اكتب اسم الشبكة يدويًا");
  });
 }
 void diagnostics(){
  work("قراءة حالة الجهاز…",()->{
   Network n=wifi();String ip=selected;identify(n,ip);
   JSONObject report=new JSONObject();
   for(String k:new String[]{"status","energy","firmware/status","memory","control","device"}){
    try{report.put(k,get(n,ip,k));}catch(Exception e){report.put(k,"غير متاح");}
   }
   return ()->js("report("+report+")");
  });
 }
 String pickerIP;
 void uploadPicked(Uri uri){
  String ip=selected;
  if(!ip.equals(pickerIP)||screen!=1)return;
  work("فحص حزمة التحديث…",()->{
   String name="";
   try(android.database.Cursor cur=getContentResolver().query(uri,new String[]{"_display_name"},null,null,null)){
    if(cur!=null&&cur.moveToFirst())name=cur.getString(0);
   }
   if(name==null||!name.toLowerCase(Locale.ROOT).endsWith(".fwr"))throw new IOException("اختر ملف FWR فقط");
   byte[] b=read(getContentResolver().openInputStream(uri),0x6a014);
   if(b.length<44)throw new IOException("ملف غير مكتمل");
   java.nio.ByteBuffer hdr=java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN);
   if(hdr.getInt(0)!=b.length-20||hdr.getInt(4)!=0x10006000)throw new IOException("ترويسة غير متوافقة");
   StringBuilder digest=new StringBuilder();for(byte v:java.security.MessageDigest.getInstance("SHA-256").digest(b))digest.append(String.format(Locale.US,"%02x",v&255));
   String label=name;
   return ()->confirm("تثبيت ملف خارجي؟",label+"\nSHA-256\n"+digest+"\nتحقق من المصدر والتوافق مع MTTL-W01. الترويسة لا تثبت أصالة الملف. قد تفقد الإعدادات والتحكم. افصل الأحمال واترك الكهرباء متصلة.",()->work("جارٍ التحديث. لا تفصل الكهرباء…",()->{
    Network n=wifi();identify(n,ip);
    JSONObject st=get(n,ip,"firmware/status");if(!st.optBoolean("ota_ready"))throw new IOException("الجهاز غير جاهز");
    JSONObject r=http(n,ip,"firmware/upload",b,"application/x-mttl-fwr");
    if(r.optBoolean("already_installed"))return ()->say("الإصدار مثبّت بالفعل");
    if(!r.optBoolean("written")||!r.optBoolean("activated"))throw new IOException("لم تتأكد الكتابة. راجع الإصدار قبل تكرار العملية");
    return ()->{home();say("أكد المشترك الكتابة. انتظر إعادة التشغيل ثم افتحه للتحقق من الإصدار.");};
   }));
  });
 }
 public void onBackPressed(){if(busy)return;js("back()");}
 protected void onResume(){super.onResume();active=true;if(screen==1)schedule();else if(ready&&screen==0)js("resumeFind()");}
 protected void onPause(){active=false;epoch++;stopSearch();super.onPause();}
 protected void onDestroy(){epoch++;stopSearch();ui.removeCallbacks(refreshWifi);try{cm.unregisterNetworkCallback(wifiChanges);}catch(RuntimeException ignored){}finders.shutdownNow();release();container.removeView(surface);surface.destroy();pool.shutdown();super.onDestroy();}
}
