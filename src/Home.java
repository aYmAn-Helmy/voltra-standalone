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
 final int bg=0xff0a1420,card=0xff142537,ink=0xfff3f8ff,mute=0xffa9bed0,mint=0xff67e6bd,rose=0xffffa791;
 final Handler ui=new Handler(Looper.getMainLooper());
 final ExecutorService pool=Executors.newSingleThreadExecutor();
 ConnectivityManager cm; SharedPreferences prefs;
 LinearLayout root; ScrollView scroll; TextView notice; WebView web;
 volatile Network direct; ConnectivityManager.NetworkCallback callback;
 boolean busy,active; int screen; String selected="",ver="",permissionSuffix;
 static final String SETUP="192.168.4.1";
 int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
 public void onCreate(Bundle b){
  super.onCreate(b); cm=getSystemService(ConnectivityManager.class);
  prefs=getSharedPreferences("home",0);selected=prefs.getString("last","");
  scroll=new ScrollView(this);scroll.setBackgroundColor(bg);scroll.setFillViewport(true);
  scroll.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
  scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
  root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(18),dp(18),dp(18),dp(32));
  scroll.addView(root);setContentView(scroll);home();
 }
 GradientDrawable shape(int c,int r){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(dp(r));return g;}
 void add(LinearLayout box,View v,int gap){
  boolean row=box.getOrientation()==0;
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(row?0:-1,-2,row?1:0);
  if(row&&box.getChildCount()>0)p.setMarginStart(dp(9));p.topMargin=dp(gap);box.addView(v,p);
 }
 LinearLayout group(LinearLayout parent,boolean row,int color){
  LinearLayout l=new LinearLayout(this);l.setOrientation(row?0:1);
  if(color!=0){l.setBackground(shape(color,21));l.setPadding(dp(15),dp(10),dp(15),dp(15));}
  add(parent,l,row?0:12);return l;
 }
 LinearLayout panel(){return group(root,false,card);}
 TextView label(LinearLayout l,String s,int size,int c){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(c);
  t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
  t.setTypeface(Typeface.create("sans-serif",size>=19?1:0));t.setLineSpacing(dp(2),1);add(l,t,5);return t;
 }
 TextView action(LinearLayout l,String s,int c,Runnable click){
  TextView v=label(l,s,15,c==mint||c==rose?bg:ink);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(50));v.setPadding(dp(6),dp(7),dp(6),dp(7));v.setTypeface(Typeface.DEFAULT_BOLD);
  v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),shape(c,15),null));
  v.setFocusable(true);v.setOnClickListener(x->{if(!busy)click.run();});return v;
 }
 void button(String s,Runnable click){action(root,s,card,click);}
 EditText input(LinearLayout p,String hint,boolean secret){
  EditText e=new EditText(this);e.setSingleLine();e.setHint(hint);e.setTextSize(16);e.setTextColor(ink);e.setHintTextColor(mute);e.setTextDirection(View.TEXT_DIRECTION_LTR);
  e.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
  add(p,e,8);return e;
 }
 void page(int id,String title){
  screen=id;root.removeAllViews();scroll.scrollTo(0,0);
  LinearLayout brand=group(root,true,0);
  label(brand,"VOLTRA  /  HOME",14,mint).setTextDirection(View.TEXT_DIRECTION_LTR);
  label(brand,id==0?"تحكّم محلي":"MTTL-W01",13,mute).setGravity(Gravity.END);
  label(root,title,28,ink);notice=label(root,"",15,mute);notice.setVisibility(View.GONE);
 }
 void say(String s){notice.setVisibility(View.VISIBLE);notice.setText(s);notice.setTextColor(mint);}
 void confirm(String title,String desc,Runnable ok){
  new AlertDialog.Builder(this).setTitle(title).setMessage(desc).setNegativeButton("إلغاء",null).setPositiveButton("تأكيد",(d,i)->{if(!busy)ok.run();}).show();
 }
 interface Job{Runnable run()throws Exception;}
 void work(String title,Job job){
  if(busy)return;busy=true;say(title);scroll.smoothScrollTo(0,0);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  pool.execute(()->{
   Runnable result;
   try{result=job.run();}catch(Exception e){
    String error=e instanceof SocketTimeoutException?"انتهت مهلة الاتصال":e instanceof ConnectException?"تعذّر الوصول للمشترك":e.getMessage();
    result=()->{say("لم يتم التأكيد • "+error+"\nراجع شبكة الواي فاي وحالة الجهاز قبل المحاولة مجددًا.");scroll.smoothScrollTo(0,0);};
   }
   Runnable next=result;ui.post(()->{busy=false;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(!isDestroyed())next.run();});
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
 void home(){
  release();page(0,"مشتركاتي");selected=prefs.getString("last","");
  Set<String> keys=new TreeSet<>(prefs.getAll().keySet());boolean any=false;
  for(String k:keys)if(k.startsWith("mac")){
   any=true;String ip=k.substring(3);LinearLayout p=panel();
   label(p,prefs.getString("name"+ip,"MTTL-W01"),21,ink);label(p,ip+"   •   "+prefs.getString(k,""),13,mute);
   LinearLayout row=group(p,true,0);action(row,"فتح",mint,()->open(ip));action(row,"نسيان",0xff263d51,()->confirm("نسيان المشترك؟","هيتم مسحه من الموبايل فقط.",()->{prefs.edit().remove(k).remove("name"+ip).remove("last").apply();home();}));
  }
  if(!any){
   LinearLayout p=panel();label(p,"ابدأ من حالة المشترك",20,mint);
   label(p,"لو لسه على نظام المصنع اختار التثبيت الأول. لو النسخة المستقلة موجودة، اربطه بالراوتر أو أضفه بعنوانه على الشبكة.",16,ink);
  }
  LinearLayout q=panel();label(q,"متصل بالراوتر",18,mute);EditText addr=input(q,"192.168.1.50",false);addr.setText(selected);
  action(q,"إضافة بعنوان IP",mint,()->open(addr.getText().toString().trim()));
  button("إعداد واي فاي النسخة المستقلة",()->setup(""));
  button("تثبيت من نظام المصنع",this::factory);
  label(root,"استخدم شبكة موثوقة فقط. التحكم المحلي غير مشفّر.",13,mute);
  label(root,"Voltra Home   /   1.0.0      •      Android 10+",12,mute);
 }
 TextView watts,totals,state;TextView[] names=new TextView[4],metrics=new TextView[4],toggles=new TextView[4];
 String value(JSONObject d,String field,int scale,String unit){
  return d.isNull(field)?"—":String.format(Locale.US,scale==1000?"%.3f %s":"%.1f %s",d.optDouble(field)/scale,unit).replaceAll("0{1,2} "," ").replace(". ",".0 ");
 }
 void dashboard(JSONObject d){
  page(1,d.optString("name","MTTL-W01"));state=label(root,"",14,mute);
  LinearLayout hero=panel();hero.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff185449,0xff123239}));((GradientDrawable)hero.getBackground()).setCornerRadius(dp(21));
  label(hero,"القدرة الحالية",15,mint);watts=label(hero,"",34,ink);totals=label(hero,"",15,ink);
  LinearLayout r=group(root,true,0);action(r,"تشغيل الكل",card,()->switchIt(4,true));action(r,"فصل الكل",card,()->switchIt(4,false));
  for(int i=0;i<4;i+=2){
   LinearLayout row=group(root,true,0);
   for(int j=i;j<i+2;j++){
    LinearLayout p=group(row,false,card);names[j]=label(p,"",17,ink);names[j].setMaxLines(2);metrics[j]=label(p,"",14,mute);
    toggles[j]=action(p,"—",0xff263d51,()->{});
   }
  }
  button("الجداول والمؤقتات والحماية والأسماء",this::advanced);
  button("إدارة الفيرموير  •  "+ver,this::firmware);button("الرجوع لمشتركاتي",this::home);
  render(d);schedule();
 }
 void render(JSONObject d){
  state.setText("متصل   •   "+selected+"   /   "+ver);state.setTextColor(mint);
  watts.setText(value(d,"power_mw",1000,"W"));totals.setText(value(d,"meter_wh",1000,"kWh")+"   •   "+value(d,"voltage_dv",10,"V")+"   •   "+value(d,"current_ma",1000,"A"));
  for(int i=0;i<4;i++){
   JSONObject c=d.optJSONArray("channels").optJSONObject(i);if(c==null)continue;
   names[i].setText((i+1)+"  "+c.optString("name","مخرج"));metrics[i].setText(value(c,"power_mw",1000,"W")+"\n"+value(c,"meter_wh",1000,"kWh")+"\n"+value(c,"current_ma",1000,"A")+"  "+value(c,"temp_dc",10,"°C"));
   boolean on=c.optBoolean("on"),known=d.optBoolean("hardware_ready")&&!c.isNull("on");int ch=i;
   TextView t=toggles[i];t.setText(!known?"غير معروف":on?"شغّال  •  فصل":"متوقف  •  تشغيل");t.setEnabled(known);
   t.setBackground(shape(on?mint:0xff294157,14));t.setTextColor(on?bg:ink);t.setOnClickListener(v->{if(!busy)switchIt(ch,!on);});
  }
 }
 int epoch;boolean polling;
 void schedule(){
  int serial=++epoch;
  ui.postDelayed(()->{
   if(serial!=epoch||screen!=1||!active)return;
   if(!busy&&!polling){
    polling=true;String ip=selected;
    pool.execute(()->{try{Network n=wifi();identify(n,ip);JSONObject d=device(n,ip);ui.post(()->{if(screen==1&&serial==epoch&&!busy)render(d);});}
     catch(Exception e){ui.post(()->{if(screen==1&&serial==epoch){state.setText("غير متصل • آخر قراءة محفوظة");state.setTextColor(rose);for(TextView t:toggles)t.setEnabled(false);}});}
     finally{ui.post(()->polling=false);}});
   }
   ui.postDelayed(()->{if(screen==1&&serial==epoch)schedule();},4500);
  },1500);
 }
 void switchIt(int ch,boolean on){
  String ip=selected;
  confirm(on?"تأكيد التشغيل":"تأكيد فصل الكهرباء",ch==4?"هيتم تغيير حالة كل المخارج. تأكد إن الأجهزة جاهزة.":names[ch].getText().toString(),()->work("في انتظار حالة المشترك…",()->{
   Network n=wifi();identify(n,ip);
   if(!device(n,ip).optBoolean("hardware_ready"))throw new IOException("المخارج غير جاهزة");
   if(!http(n,ip,"control",relay(ch,on),"application/octet-stream").optBoolean("accepted"))throw new IOException("رُفض الأمر");
   for(int k=0;k<8;k++){
    Thread.sleep(500);JSONObject d=device(n,ip);boolean ok=true;
    for(int i=0;i<4;i++)if(i==ch||ch==4)ok&=Boolean.valueOf(on).equals(d.getJSONArray("channels").getJSONObject(i).opt("on"));
    if(ok)return ()->{render(d);say("تم تحديث الحالة حسب قراءة المشترك");};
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
 void factory(){
  release();page(2,"التثبيت الأول");LinearLayout p=panel();
  label(p,"MTTL-W01   /   2.1.2",20,mint);
  label(p,"١   افصل الأجهزة المتصلة بالمخارج قبل البدء، وسيب المشترك موصول بالكهرباء.\n\n٢   اضغط زر التشغيل الرئيسي ١٠ ثواني لحد ظهور شبكة TONLY_TAP_ في قائمة الواي فاي.\n\n٣   اكتب الجزء بعد آخر شرطة سفلية بنفس الحروف. التطبيق هيتصل ويطلب تأكيدك قبل الإرسال.",16,ink);
  EditText suffix=input(p,"TONLY_TAP_XXXXXXX",false);
  action(p,"الاتصال بالمشترك",mint,()->{
   String s=suffix.getText().toString().trim().replaceFirst("^TONLY_TAP_","");
   if(!s.matches("[A-Za-z0-9]{7}")){say("اكتب الحروف والأرقام السبعة من اسم الشبكة");return;}connect(s);
  });
  label(root,"الملف مضمّن في التطبيق. لو أندرويد رفض منفذ 80 هيتوقف التثبيت قبل إرسال الأمر. لا تستخدم المسار ده مع النسخة المستقلة.",14,mute);
  button("لو منفذ 80 مقفول • بديل الكمبيوتر",this::fallback);
  button("رجوع",this::home);
 }
 void fallback(){
  release();page(6,"بديل التثبيت الأول");
  LinearLayout p=panel();label(p,"باستخدام Windows أو macOS",19,mint);
  label(p,"١   احفظ الملف المضمّن وانقله للكمبيوتر. نزّل أداة OTA من مشروع المطوّر قبل تغيير الشبكة.\n\n٢   اتصل من الكمبيوتر بشبكة TONLY_TAP_XXXXXXX. كلمة السر LGU_ وبعدها نفس السبعة حروف والأرقام.\n\n٣   اختار ملف 2.1.2 في أداة OTA واستنى لحد ما اللمبة تثبت. ارجع للتطبيق لإعداد الواي فاي.",16,ink);
  action(p,"حفظ ملف 2.1.2",mint,()->startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"comMTTL-W01_2.1.2.fwr"),40));
  button("صفحة أداة الكمبيوتر على GitHub",()->{
   try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/ttaengz/mttl-w01-matterbridge/tree/main/tools")));}catch(Exception e){say("افتح github.com/ttaengz/mttl-w01-matterbridge من الكمبيوتر");}
  });
  button("إعداد الواي فاي",()->setup(""));button("رجوع",this::home);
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
    ui.post(()->{say("انتظار طلب التحميل • لا تغلق التطبيق");scroll.scrollTo(0,0);});
    serve(listener,command,target,data,pct->ui.post(()->say("نقل الملف   "+pct+"%   •   لا تفصل الكهرباء")));
   }
   return ()->setup("اكتمل نقل الملف فقط. انتظر ثبات لمبة التشغيل وظهور شبكة الإعداد، ثم اضغط التحقق لمعرفة الإصدار المثبّت.");
  });
 }
 void setup(String msg){
  release();page(3,"ربط المشترك");if(!msg.isEmpty())say(msg);
  LinearLayout p=panel();label(p,"MTTL-W01-SETUP",20,mint);
  label(p,"اتأكد إن شبكة الإعداد ظاهرة وقريبة منك. لو الجهاز متصل بالراوتر بالفعل، أضفه بعنوانه من الصفحة الرئيسية. الضغط المطوّل على زر النسخة المستقلة ممكن يصفّر عدادات الطاقة.",16,ink);
  action(p,"الاتصال والتحقق من الإصدار",mint,()->connect(""));
  button("الرجوع لمشتركاتي",this::home);
 }
 void verifySetup(Network n){
  work("فحص النسخة المثبّتة…",()->{
   String v=get(n,SETUP,"version").getString("version");JSONObject st=get(n,SETUP,"status");
   if(!v.startsWith("2.")||st.getInt("state")!=2)throw new IOException("الجهاز خارج وضع الإعداد • "+v);
   return ()->{
    page(3,"شبكة المنزل");say("الإصدار المقروء  "+v+"   •   "+st.optString("mac"));
    LinearLayout p=panel();label(p,"Wi-Fi  2.4 GHz   /   WPA2",18,ink);
    label(p,"شبكة إعداد المشترك مفتوحة. أدخل البيانات في مكان موثوق فقط. التطبيق مش بيحفظ كلمة السر.",14,rose);
    EditText ssid=input(p,"اسم الشبكة",false),pass=input(p,"كلمة السر",true);
    action(p,"إرسال بيانات الشبكة",mint,()->{
     String a=ssid.getText().toString(),b=pass.getText().toString();
     if(a.isEmpty()||a.getBytes(UTF_8).length>32||(!b.isEmpty()&&(b.length()<8||b.length()>63))){say("راجع اسم الشبكة وطول كلمة السر");return;}
     pass.setText("");work("إرسال بيانات الشبكة…",()->{
      String body="ssid="+URLEncoder.encode(a,"UTF-8")+"&password="+URLEncoder.encode(b,"UTF-8");
      if(!http(n,SETUP,"wifi",body.getBytes(UTF_8),"application/x-www-form-urlencoded").optBoolean("accepted"))throw new IOException("لم يتم تأكيد استلام البيانات");
      return ()->{home();say("استلم المشترك البيانات. اتصل بشبكة المنزل وأدخل عنوان المشترك من قائمة الأجهزة في الراوتر.");};
     });
    });button("رجوع",this::home);
   };
  });
 }
 void firmware(){
  page(4,"إدارة الفيرموير");label(root,"الإصدار الحالي   "+ver+"   •   "+selected,16,mint);
  LinearLayout p=panel();label(p,"النسخة المستقلة   2.1.2",19,ink);
  label(p,"احفظ إعداداتك قبل التحديث. الانتقال من 2.0 قد يمسح الإعدادات والعدادات. ما تفصلش الكهرباء أثناء التحديث.",15,mute);
  if(ver.equals(STANDALONE))label(p,"النسخة المضمّنة مثبتة بالفعل",16,mint);
  else if(ver.matches("2[.]0[.][0-9]+|2[.]1[.][01]"))action(p,"تحديث إلى 2.1.2",mint,()->update(STANDALONE));
  else label(p,"التحديث التلقائي غير متاح لهذا الإصدار",15,mute);
  if(ver.equals(STANDALONE))action(root,"استرجاع نظام المصنع 1.0.66",rose,()->update(STOCK));
  button("رجوع",()->open(selected));button("مشتركاتي",this::home);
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
    page(5,"إعدادات المشترك");button("العودة للتحكم",this::closeWeb);
    String base="http://"+ip+"/";web=new WebView(this);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);
    web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);
    web.setWebViewClient(new WebViewClient(){
     public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return !r.getUrl().toString().startsWith(base);}
     public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
      return r.getUrl().toString().startsWith(base)?null:new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
     }
     public void onPageFinished(WebView w,String url){if(url.startsWith(base))w.evaluateJavascript("(()=>{let k='mttl.preview.display.v1',x=JSON.parse(localStorage.getItem(k)||'{}');if(x.language!=='en'){x.language='en';localStorage.setItem(k,JSON.stringify(x));location.reload()}})()",null);}
    });web.setWebChromeClient(new WebChromeClient());root.addView(web,new LinearLayout.LayoutParams(-1,Math.max(dp(380),scroll.getHeight()-dp(180))));web.loadUrl(base);
   };
  });
 }
 void destroyWeb(){if(web!=null){root.removeView(web);web.destroy();web=null;cm.bindProcessToNetwork(null);}}
 void closeWeb(){destroyWeb();home();open(selected);}
 public void onBackPressed(){if(busy){Toast.makeText(this,"انتظر انتهاء العملية",Toast.LENGTH_SHORT).show();return;}if(screen==5)closeWeb();else if(screen!=0)home();else super.onBackPressed();}
 protected void onResume(){super.onResume();active=true;if(screen==1)schedule();}
 protected void onPause(){active=false;epoch++;super.onPause();}
 protected void onDestroy(){epoch++;release();destroyWeb();pool.shutdown();super.onDestroy();}
}
