package id.jajaninfood.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** Native merchant control panel. Uses the existing official launcher J asset. */
// Order counts and store status are refreshed periodically while this APK panel is running.
public class FloatingMenuService extends Service {
 private static final String TAG="JAJANINfoodMenu", CHANNEL_ID="jajaninfood_floating_menu";
 private static final String SUPABASE="https://shnwuyyrfqgmlsrccoqx.supabase.co";
 private static final String API_KEY=MainActivity.SUPABASE_ANON_KEY;
 private static final int NOTIFICATION_ID=7302;
 private final Handler refreshHandler=new Handler(Looper.getMainLooper());
 private final Runnable refreshTask=new Runnable(){@Override public void run(){refreshOrders();refreshHandler.postDelayed(this,root==null?5000:20000);}};
 private WindowManager wm; private View root; private WindowManager.LayoutParams params;
 private LinearLayout menu, detail; private TextView stateText, countsText; private Button toggleButton;
 private String storeId="",storeName="Toko Mitra"; private boolean storeOpen=false;
 private JSONArray orders=new JSONArray();
 private static final String PREFS="jajaninfood_floating_menu",KEY_X="bubble_x",KEY_Y="bubble_y";
 @Override public void onCreate(){super.onCreate();createChannel();}
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){stopSelf(startId);return START_NOT_STICKY;}
  Intent launch=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  PendingIntent pi=PendingIntent.getActivity(this,7302,launch,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL_ID):new Notification.Builder(this);
  try{startForeground(NOTIFICATION_ID,b.setSmallIcon(R.drawable.ic_stat_order).setContentTitle("JAJANINfood • Menu Mitra").setContentText("Menyiapkan logo toko mitra…").setContentIntent(pi).setOngoing(true).setCategory(Notification.CATEGORY_SERVICE).build());}
  catch(RuntimeException e){Log.e(TAG,"Floating panel failed",e);stopSelf(startId);return START_NOT_STICKY;}
  refreshOrders();
  refreshHandler.removeCallbacks(refreshTask);
  refreshHandler.postDelayed(refreshTask,5000);
  return START_STICKY;
 }
 private void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationManager n=getSystemService(NotificationManager.class);if(n!=null)n.createNotificationChannel(new NotificationChannel(CHANNEL_ID,"Menu mengambang JAJANINfood",NotificationManager.IMPORTANCE_LOW));}}
 private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
 private GradientDrawable bg(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(15));if(stroke!=0)d.setStroke(dp(2),stroke);return d;}
 private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 private Button button(String s,int color,int fg){Button b=new Button(this);b.setText(s);b.setTextSize(12);b.setAllCaps(false);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(fg);b.setBackground(bg(color,0));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(43));p.topMargin=dp(5);b.setLayoutParams(p);return b;}
 private void showBubble(){
  if(root!=null)return;wm=(WindowManager)getSystemService(WINDOW_SERVICE);if(wm==null)return;
  LinearLayout column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);column.setGravity(Gravity.CENTER_HORIZONTAL);
  menu=new LinearLayout(this);menu.setOrientation(LinearLayout.VERTICAL);menu.setPadding(dp(11),dp(10),dp(11),dp(10));menu.setBackground(bg(Color.rgb(0,137,128),Color.rgb(255,196,0)));menu.setElevation(dp(14));
  menu.addView(text("JAJANINfood MITRA",15,Color.WHITE,true));
  stateText=text("STATUS TOKO: BUKA",12,Color.rgb(255,225,100),true);stateText.setGravity(Gravity.CENTER);menu.addView(stateText);
  toggleButton=button("TUTUP TOKO",Color.rgb(255,205,45),Color.rgb(35,55,50));menu.addView(toggleButton);
  addMenuItem("PESANAN MASUK","Perlu tindakan",0);
  addMenuItem("PESANAN DIPROSES","Sedang dikerjakan",1);
  addMenuItem("PESANAN SELESAI","Status pesanan tuntas",2);
  addMenuItem("RIWAYAT PESANAN","Ditolak, dibatalkan, terlewat",3);
  Button app=button("DASHBOARD MITRA",Color.rgb(255,196,0),Color.rgb(35,55,50));menu.addView(app);
  Button close=button("TUTUP PANEL",Color.rgb(0,105,98),Color.WHITE);menu.addView(close);
  detail=new LinearLayout(this);detail.setOrientation(LinearLayout.VERTICAL);detail.setPadding(dp(10),dp(8),dp(10),dp(8));detail.setBackground(bg(Color.WHITE,Color.rgb(255,196,0)));detail.setVisibility(View.GONE);
  menu.setVisibility(View.GONE);
  // Compact official J logo with a slim animated yellow orbit.
  FrameLayout logoWrap=new FrameLayout(this);
  FrameLayout orbit=new FrameLayout(this);
  GradientDrawable ring=new GradientDrawable();ring.setShape(GradientDrawable.OVAL);ring.setColor(Color.TRANSPARENT);ring.setStroke(dp(2),Color.rgb(255,196,0));
  View ringView=new View(this);ringView.setBackground(ring);
  FrameLayout.LayoutParams rp=new FrameLayout.LayoutParams(dp(28),dp(28),Gravity.CENTER);orbit.addView(ringView,rp);
  View orbitDot=new View(this);GradientDrawable dotBg=new GradientDrawable();dotBg.setShape(GradientDrawable.OVAL);dotBg.setColor(Color.rgb(255,196,0));dotBg.setStroke(dp(1),Color.WHITE);orbitDot.setBackground(dotBg);
  FrameLayout.LayoutParams dotP=new FrameLayout.LayoutParams(dp(4),dp(4),Gravity.TOP|Gravity.CENTER_HORIZONTAL);orbit.addView(orbitDot,dotP);
  RotateAnimation spin=new RotateAnimation(0,360,Animation.RELATIVE_TO_SELF,.5f,Animation.RELATIVE_TO_SELF,.5f);spin.setDuration(3200);spin.setRepeatCount(Animation.INFINITE);spin.setInterpolator(new LinearInterpolator());orbit.startAnimation(spin);
  FrameLayout.LayoutParams orbitP=new FrameLayout.LayoutParams(dp(32),dp(32),Gravity.CENTER);logoWrap.addView(orbit,orbitP);
  ImageView logo=new ImageView(this);logo.setImageResource(R.mipmap.ic_launcher);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(13),dp(13),Gravity.CENTER);logoWrap.addView(logo,lp);logo.setContentDescription("Logo resmi JAJANINfood");
  AlphaAnimation softBlink=new AlphaAnimation(0.78f,1.0f);softBlink.setDuration(1500);softBlink.setRepeatMode(Animation.REVERSE);softBlink.setRepeatCount(Animation.INFINITE);softBlink.setInterpolator(new AccelerateDecelerateInterpolator());logo.startAnimation(softBlink);
  column.addView(menu,new LinearLayout.LayoutParams(dp(238),-2));LinearLayout.LayoutParams detailP=new LinearLayout.LayoutParams(dp(238),-2);detailP.topMargin=dp(6);column.addView(detail,detailP);
  LinearLayout.LayoutParams logoP=new LinearLayout.LayoutParams(dp(40),dp(40));logoP.topMargin=dp(7);column.addView(logoWrap,logoP);root=column;
  int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
  params=new WindowManager.LayoutParams(-2,-2,type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  params.gravity=Gravity.TOP|Gravity.END;android.content.SharedPreferences pref=getSharedPreferences(PREFS,MODE_PRIVATE);params.x=pref.getInt(KEY_X,dp(12));params.y=pref.getInt(KEY_Y,dp(220));clamp();
  logoWrap.setOnTouchListener(new View.OnTouchListener(){int sx,sy;float dx,dy;boolean drag;
   public boolean onTouch(View v,MotionEvent e){if(e.getAction()==0){sx=params.x;sy=params.y;dx=e.getRawX();dy=e.getRawY();drag=false;return true;}
    if(e.getAction()==2){int x=(int)(e.getRawX()-dx),y=(int)(e.getRawY()-dy);if(Math.abs(x)>dp(5)||Math.abs(y)>dp(5))drag=true;if(drag){params.x=Math.max(0,sx-x);params.y=Math.max(0,sy+y);clamp();try{wm.updateViewLayout(root,params);}catch(Exception ignored){}}return true;}
    if(e.getAction()==1){if(!drag){menu.setVisibility(menu.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);detail.setVisibility(View.GONE);refreshOrders();}else pref.edit().putInt(KEY_X,params.x).putInt(KEY_Y,params.y).apply();return true;}return true;}});
  toggleButton.setOnClickListener(v->setStoreOpen(!storeOpen));
  app.setOnClickListener(v->{Intent i=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);startActivity(i);});
  close.setOnClickListener(v->{menu.setVisibility(View.GONE);detail.setVisibility(View.GONE);});
  try{wm.addView(root,params);}catch(RuntimeException e){root=null;Log.e(TAG,"Cannot attach overlay",e);}
 }
 private void addMenuItem(String title,String sub,int category){LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setPadding(dp(8),dp(5),dp(8),dp(5));row.setBackground(bg(Color.rgb(0,119,111),Color.rgb(0,119,111)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(55));p.topMargin=dp(5);menu.addView(row,p);
  TextView a=text(title+"     0",13,Color.WHITE,true),b=text(sub,10,Color.rgb(225,245,240),false);row.addView(a);row.addView(b);row.setOnClickListener(v->showCategory(category,title));row.setTag(a);
 }
 private void showCategory(int category,String title){detail.removeAllViews();detail.setVisibility(View.VISIBLE);detail.addView(text(title,14,Color.rgb(0,105,98),true));int shown=0;
  for(int i=0;i<orders.length();i++){JSONObject o=orders.optJSONObject(i);if(o==null)continue;String f=o.optString("fulfillment_status",""),s=o.optString("order_status","");
   boolean match=category==0&&"pending".equals(f)||category==1&&("accepted".equals(f)||"preparing".equals(f)||"ready".equals(f))||category==2&&("completed".equals(f)||"completed".equals(s))||category==3&&("rejected".equals(f)||"cancelled".equals(f)||"cancelled".equals(s));
   if(match){shown++;TextView item=text(o.optString("order_code","Pesanan")+" • "+o.optString("customer_name","Pembeli")+"\n"+f+" • Rp"+o.optString("store_subtotal","0"),11,Color.DKGRAY,false);item.setPadding(dp(5),dp(8),dp(5),dp(8));detail.addView(item);}}
  if(shown==0)detail.addView(text("Belum ada pesanan pada kategori ini.",11,Color.GRAY,false));
  Button back=button("KEMBALI",Color.rgb(0,137,128),Color.WHITE);detail.addView(back);back.setOnClickListener(v->detail.setVisibility(View.GONE));
 }
 private void refreshOrders(){new Thread(()->{try{
  String token=getSharedPreferences("jajaninfood_auth",MODE_PRIVATE).getString("access_token","");
  if(token.isEmpty()){Log.w(TAG,"No saved merchant session token");new Handler(Looper.getMainLooper()).post(this::stopSelf);return;}
  // Verify the signed-in account and open store first. Order-list failures must not
  // prevent the merchant's floating logo from appearing.
  String userRaw=request("GET","/auth/v1/user",null,token);
  String owner=new JSONObject(userRaw).optString("id","");
  if(owner.isEmpty()){throw new Exception("Authenticated user ID is empty");}
  String storesRaw=request("GET","/rest/v1/seller_stores?select=id,store_name,is_open&owner_id=eq."+owner+"&limit=1",null,token);
  JSONArray stores=new JSONArray(storesRaw);
  if(stores.length()==0){Log.w(TAG,"No seller store found for authenticated owner");new Handler(Looper.getMainLooper()).post(this::stopSelf);return;}
  JSONObject st=stores.getJSONObject(0);
  String id=st.optString("id","");
  String name=st.optString("store_name","Toko Mitra");
  boolean open=st.optBoolean("is_open",false);
  if(id.isEmpty()){throw new Exception("Seller store ID is empty");}
  JSONArray arr=new JSONArray();
  try{
   String raw=request("POST","/rest/v1/rpc/seller_my_order_calls_v2","{}",token);
   arr=new JSONArray(raw);
  }catch(Exception orderError){
   Log.w(TAG,"Order list unavailable; keeping floating logo visible",orderError);
  }
  final String sid=id,sname=name;final boolean isOpen=open;final JSONArray latestOrders=arr;
  new Handler(Looper.getMainLooper()).post(()->{
   orders=latestOrders;storeId=sid;storeName=sname;storeOpen=isOpen;
   if(isOpen){
    if(root==null)showBubble();
    if(stateText!=null)stateText.setText("STATUS TOKO: BUKA");
    if(toggleButton!=null)toggleButton.setText("TUTUP TOKO");
    if(menu!=null)updateCounts();
   }else{removeBubble();}
  });
 }catch(Exception e){Log.e(TAG,"Cannot verify merchant session/store for floating logo",e);new Handler(Looper.getMainLooper()).post(this::stopSelf);}}).start();}
 private void updateCounts(){int[] c=new int[4];for(int i=0;i<orders.length();i++){JSONObject o=orders.optJSONObject(i);if(o==null)continue;String f=o.optString("fulfillment_status",""),s=o.optString("order_status","");if("pending".equals(f))c[0]++;else if("accepted".equals(f)||"preparing".equals(f)||"ready".equals(f))c[1]++;else if("completed".equals(f)||"completed".equals(s))c[2]++;else if("rejected".equals(f)||"cancelled".equals(f)||"cancelled".equals(s))c[3]++;}
  String[] titles={"PESANAN MASUK","PESANAN DIPROSES","PESANAN SELESAI","RIWAYAT PESANAN"};for(int i=0;i<menu.getChildCount();i++){View v=menu.getChildAt(i);if(v instanceof LinearLayout&&v.getTag() instanceof TextView){TextView t=(TextView)v.getTag();String old=t.getText().toString();for(int k=0;k<4;k++)if(old.startsWith(titles[k]))t.setText(titles[k]+"     "+c[k]);}}
 }
 private void setStoreOpen(boolean open){if(storeId.isEmpty()){Toast.makeText(this,"Data toko belum termuat. Buka aplikasi utama lalu coba lagi.",Toast.LENGTH_LONG).show();refreshOrders();return;}
  toggleButton.setEnabled(false);new Thread(()->{try{JSONObject body=new JSONObject();body.put("p_store_id",storeId);body.put("p_is_open",open);request("POST","/rest/v1/rpc/seller_set_store_open",body.toString(),getToken());new Handler(Looper.getMainLooper()).post(()->{storeOpen=open;stateText.setText(open?"STATUS TOKO: BUKA":"STATUS TOKO: TUTUP");toggleButton.setText(open?"TUTUP TOKO":"BUKA TOKO");toggleButton.setEnabled(true);Toast.makeText(this,open?"Toko berhasil dibuka":"Toko berhasil ditutup",Toast.LENGTH_SHORT).show();if(!open){removeBubble();}});}
  catch(Exception e){new Handler(Looper.getMainLooper()).post(()->{toggleButton.setEnabled(true);Toast.makeText(this,"Status toko gagal diubah: "+e.getMessage(),Toast.LENGTH_LONG).show();});}}).start();
 }
 private String getToken(){return getSharedPreferences("jajaninfood_auth",MODE_PRIVATE).getString("access_token","");}
 private String request(String method,String path,String body,String token)throws Exception{HttpURLConnection c=(HttpURLConnection)new URL(SUPABASE+path).openConnection();try{c.setRequestMethod(method);c.setConnectTimeout(12000);c.setReadTimeout(12000);c.setRequestProperty("apikey",API_KEY);c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Content-Type","application/json");if(body!=null){c.setDoOutput(true);try(OutputStream o=c.getOutputStream()){o.write(body.getBytes(StandardCharsets.UTF_8));}}int code=c.getResponseCode();InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[2048];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);String result=new String(out.toByteArray(),StandardCharsets.UTF_8);if(code<200||code>=300)throw new Exception(result);return result;}finally{c.disconnect();}}
 private void clamp(){android.util.DisplayMetrics m=new android.util.DisplayMetrics();if(Build.VERSION.SDK_INT>=30){android.graphics.Rect r=wm.getCurrentWindowMetrics().getBounds();m.widthPixels=r.width();m.heightPixels=r.height();}else wm.getDefaultDisplay().getMetrics(m);params.x=Math.max(0,Math.min(params.x,m.widthPixels-dp(68)));params.y=Math.max(0,Math.min(params.y,m.heightPixels-dp(68)));}
 private void removeBubble(){if(wm!=null&&root!=null)try{wm.removeView(root);}catch(Exception ignored){}root=null;}
 @Override public void onDestroy(){refreshHandler.removeCallbacks(refreshTask);removeBubble();stopForeground(true);super.onDestroy();}
 @Override public IBinder onBind(Intent intent){return null;}
}