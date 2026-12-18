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
 FrameLayout container; WebView surface,web;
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
  try{surface.loadDataWithBaseURL("https://voltra.invalid/",new String(read(getAssets().open("home.html"),500000),UTF_8),"text/html","UTF-8",null);}
  catch(Exception e){Toast.makeText(this,"تعذّر فتح الواجهة",Toast.LENGTH_LONG).show();finish();}
 }
 void js(String code){if(!isDestroyed())surface.evaluateJavascript(code,null);}
 String q(String s){return JSONObject.quote(s);}
 void say(String text){js("msg("+q(text)+")");}
 void home(){
  release();screen=0;epoch++;selected="";latest=null;
  try{
   JSONArray devices=new JSONArray();JSONObject labels=new JSONObject();
   for(String key:new TreeSet<>(prefs.getAll().keySet())){
    if(key.startsWith("mac")){
     String ip=key.substring(3);devices.put(new JSONObject().put("ip",ip).put("name",prefs.getString("name"+ip,"MTTL-W01")));
    }else if(key.startsWith("label"))labels.put(key.substring(5),new JSONObject(prefs.getString(key,"{}")));
   }
   js("init("+new JSONObject().put("devices",devices).put("labels",labels).put("light",prefs.getBoolean("light",false))+")");
  }catch(Exception e){say("تعذر تحميل الأجهزة");}
 }
 public final class Bridge{
  @JavascriptInterface public void send(String json){
   ui.post(()->{if(busy||isDestroyed()||screen==5)return;
    try{handle(new JSONObject(json));}catch(Exception failure){say("راجع البيانات وحاول مرة أخرى");}
   });
  }
 }
 void handle(JSONObject request)throws Exception{
  String ip=request.optString("ip"),action=request.getString("a");
  int i=request.optInt("i",-1);
  switch(action){
   case "home":home();return;
   case "quit":finish();return;
   case "theme":prefs.edit().putBoolean("light",request.optBoolean("light")).apply();return;
   case "forget":
    if(!local(ip))return;
    confirm("نسيان المشترك؟",ip+" • سيتم حذفه من هذا الهاتف فقط.",()->{
     SharedPreferences.Editor e=prefs.edit().remove("mac"+ip).remove("name"+ip);
     for(int j=0;j<4;j++)e.remove("label"+ip+"_"+j);e.apply();home();
    });return;
   case "open":
    if(!local(ip)){say("اكتب عنوان IP محليًا صحيحًا");return;}
    startTab=request.optString("tab","dash");release();open(ip);return;
   case "fallback":release();js("go('fallback')");return;
   case "export":
    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"comMTTL-W01_2.1.2.fwr"),40);return;
   case "tool":startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/ttaengz/mttl-w01-matterbridge/tree/main/tools")));return;
   case "connect":
    String suffix=request.getString("suffix").replaceFirst("^TONLY_TAP_","");
    if((request.optBoolean("factory")||!suffix.isEmpty())&&!suffix.matches("[A-Za-z0-9]{7}")){say("اكتب آخر 7 حروف وأرقام من اسم الشبكة");return;}
    connect(suffix);return;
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
     prefs.edit().putString("label"+selected+"_"+i,new JSONObject().put("name",name).put("icon",icon).toString()).apply();
     js("toast('تم حفظ التخصيص')");
    }break;
   case "advanced":advanced();break;
   case "stock":if(ver.equals(STANDALONE))update(STOCK);break;
   case "update":if(ver.matches("2[.]0[.][0-9]+|2[.]1[.][01]"))update(STANDALONE);break;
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
  if(!local(ip))throw new IOException("اكتب عنوان IPv4 محلي صحيح");
  String origin="http://"+ip;
  HttpURLConnection c=(HttpURLConnection)n.openConnection(new URL(origin+"/api/"+path),java.net.Proxy.NO_PROXY);
  c.setConnectTimeout(4500);c.setReadTimeout(type.contains("fwr")?180000:6000);c.setUseCaches(false);c.setInstanceFollowRedirects(false);
  c.setRequestProperty("Connection","close");
  try{
   if(data!=null){
    c.setDoOutput(true);c.setRequestMethod("POST");c.setFixedLengthStreamingMode(data.length);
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
  JSONObject st=get(n,ip,"status");String id=st.getString("mac");
  if(st.optInt("state")!=5)throw new IOException("المشترك خارج وضع الاتصال بالراوتر");
  if(!id.replace(":","").replace("-","").matches("[A-Fa-f0-9]{12}")||!st.has("uptime_ms"))throw new IOException("هوية غير معروفة");
  String saved=prefs.getString("mac"+ip,id);
  if(!id.equals(saved))throw new IOException("الجهاز على العنوان ده اتغيّر. احذف العنوان المحفوظ وراجعه");
  return id;
 }
 JSONObject device(Network n,String ip)throws Exception{
  JSONObject d=get(n,ip,"device");if(d.getJSONArray("channels").length()!=4||!d.has("hardware_ready")||!d.has("power_mw"))throw new IOException("الجهاز غير متوافق");
  return d;
 }
 void open(String ip){
  work("جارٍ التحقق من المشترك…",()->{
   Network n=wifi();String id=identify(n,ip);String v=get(n,ip,"version").getString("version");JSONObject d=device(n,ip);
   return ()->{selected=ip;ver=v;prefs.edit().putString("last",ip).putString("mac"+ip,id).putString("name"+ip,d.optString("name","MTTL-W01")).apply();dashboard(d);};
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
      confirm("تثبيت 2.1.2 على "+ssid+"؟","أؤكد أن الموديل MTTL-W01 وأن المشترك على نظام المصنع. لا تفصل الكهرباء ولا تغلق التطبيق أثناء الكتابة. عدم توافق العتاد ممكن يتطلب إصلاحًا بأدوات خارجية.",()->install(n));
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
  if(code==40&&status==RESULT_OK&&data!=null&&data.getData()!=null){
   work("جارٍ حفظ الملف…",()->{
    byte[] bytes=file(STANDALONE);
    try(OutputStream stream=getContentResolver().openOutputStream(data.getData(),"wt")){if(stream==null)throw new IOException("تعذّر فتح الملف");stream.write(bytes);}
    return ()->say("تم حفظ ملف النسخة المستقلة 2.1.2");
   });
  }
 }
 byte[] file(String version)throws Exception{
  return image(getAssets().open("comMTTL-W01_"+version+".fwr"),version);
 }
 void install(Network n){
  work("فحص الملف والاتصال المحلي…",()->{
   byte[] data=file(STANDALONE);InetAddress target=InetAddress.getByName("192.168.1.1");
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
      if(!http(n,SETUP,"wifi",body.getBytes(UTF_8),"application/x-www-form-urlencoded").optBoolean("accepted"))throw new IOException("لم يتم تأكيد استلام البيانات");
      return ()->{home();say("استلم المشترك البيانات. اتصل بشبكة المنزل وأدخل عنوان المشترك من قائمة الأجهزة في الراوتر.");};
     });
 }
 void update(String target){
  boolean stock=target.equals(STOCK);
  confirm("تثبيت "+target+" على "+selected+"؟",(stock?"هتفقد التحكم المحلي والتطبيق هيحتاج التثبيت الأول من جديد. ":"")+"افصل الأحمال أولًا، واترك المشترك موصولًا بالكهرباء والتطبيق مفتوحًا حتى انتهاء العملية.",()->work("جارٍ إرسال النسخة. لا تفصل الكهرباء…",()->{
   Network n=wifi();String ip=selected;String id=identify(n,ip);JSONObject s=get(n,ip,"firmware/status");
   if(!s.optBoolean("ota_ready")||!ver.equals(s.optString("version")))throw new IOException("المشترك غير جاهز أو الإصدار تغيّر");
   JSONObject r=http(n,ip,"firmware/upload",file(target),"application/x-mttl-fwr");
   if(!r.optBoolean("already_installed")&&!(r.optBoolean("written")&&r.optBoolean("activated")))throw new IOException("لم يتم تأكيد الكتابة. لا تعاود الإرسال قبل فحص الإصدار");
   if(stock)return ()->{home();say("الجهاز أكد الكتابة. انتظر ظهور شبكة المصنع للتحقق من إعادة التشغيل.");};
   for(int i=0;i<16;i++){
    Thread.sleep(4000);try{if(target.equals(get(n,ip,"version").optString("version"))&&id.equals(identify(n,ip)))return ()->{ver=target;firmware();say("تم تأكيد الإصدار "+target);};}catch(Exception ignored){}
   }
   return ()->{home();say("الجهاز أكد الكتابة. راجع عنوانه بعد إعادة التشغيل للتحقق من الإصدار.");};
  }));
 }
 void advanced(){
  work("فتح إعدادات المشترك…",()->{Network n=wifi();String ip=selected;identify(n,ip);
   return ()->{
    if(!cm.bindProcessToNetwork(n)){say("تعذّر استخدام الواي فاي");return;}
    screen=5;epoch++;
    LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setBackgroundColor(0xff101620);
    Button back=new Button(this);back.setText("العودة إلى Voltra Home");back.setOnClickListener(view->closeWeb());box.addView(back);container.addView(box);
    String base="http://"+ip+"/";web=new WebView(this);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);
    web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);
    web.setWebViewClient(new WebViewClient(){
     public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return !r.getUrl().toString().startsWith(base);}
     public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
      return r.getUrl().toString().startsWith(base)?null:new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
     }
     public void onPageFinished(WebView w,String url){if(url.startsWith(base))w.evaluateJavascript("(()=>{let k='mttl.preview.display.v1',x=JSON.parse(localStorage.getItem(k)||'{}');if(x.language!=='en'){x.language='en';localStorage.setItem(k,JSON.stringify(x));location.reload()}})()",null);}
    });web.setWebChromeClient(new WebChromeClient());box.addView(web,new LinearLayout.LayoutParams(-1,0,1));web.loadUrl(base);
   };
  });
 }
 void destroyWeb(){if(web!=null){container.removeView((View)web.getParent());((ViewGroup)web.getParent()).removeView(web);web.destroy();web=null;cm.bindProcessToNetwork(null);}}
 void closeWeb(){destroyWeb();screen=1;schedule();js("go('dash')");}
 public void onBackPressed(){if(busy)return;if(screen==5)closeWeb();else js("back()");}
 protected void onResume(){super.onResume();active=true;if(screen==1)schedule();}
 protected void onPause(){active=false;epoch++;super.onPause();}
 protected void onDestroy(){epoch++;release();destroyWeb();container.removeView(surface);surface.destroy();pool.shutdown();super.onDestroy();}
}
