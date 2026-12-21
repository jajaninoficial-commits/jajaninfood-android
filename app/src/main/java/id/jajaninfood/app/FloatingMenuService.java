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

/** Floating merchant shortcut: visible only while the store is open and only closes the store. */
public class FloatingMenuService extends Service {
 private static final String TAG="JAJANINfoodMenu", CHANNEL_ID="jajaninfood_floating_menu";
 private static final String SUPABASE="https://shnwuyyrfqgmlsrccoqx.supabase.co";
 private static final String API_KEY=MainActivity.SUPABASE_ANON_KEY;
 private static final int NOTIFICATION_ID=7302;
 private static final long STATUS_REFRESH_MS=10000L;
 private final Handler refreshHandler=new Handler(Looper.getMainLooper());
 private final Runnable refreshTask=new Runnable(){@Override public void run(){if(root!=null){refreshStoreState();refreshHandler.postDelayed(this,STATUS_REFRESH_MS);}}};
 private WindowManager wm; private View root; private WindowManager.LayoutParams params;
 private LinearLayout menu; private TextView stateText; private Button offButton;
 private String storeId="";
 private boolean storeOpen=false;
 private static final String PREFS="jajaninfood_floating_menu",KEY_X="bubble_x",KEY_Y="bubble_y";

 @Override public void onCreate(){super.onCreate();createChannel();}
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){stopSelf(startId);return START_NOT_STICKY;}
  Intent launch=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  PendingIntent pi=PendingIntent.getActivity(this,7302,launch,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL_ID):new Notification.Builder(this);
  try{startForeground(NOTIFICATION_ID,b.setSmallIcon(R.drawable.ic_stat_order).setContentTitle("JAJANINfood • Status Toko").setContentText("Panel OFF toko aktif saat toko buka.").setContentIntent(pi).setOngoing(true).setCategory(Notification.CATEGORY_SERVICE).build());}
  catch(RuntimeException e){Log.e(TAG,"Floating panel failed",e);stopSelf(startId);return START_NOT_STICKY;}
  refreshStoreState();
  refreshHandler.removeCallbacks(refreshTask);
  refreshHandler.postDelayed(refreshTask,STATUS_REFRESH_MS);
  return START_NOT_STICKY;
 }
 private void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationManager n=getSystemService(NotificationManager.class);if(n!=null)n.createNotificationChannel(new NotificationChannel(CHANNEL_ID,"Menu mengambang JAJANINfood",NotificationManager.IMPORTANCE_LOW));}}
 private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
 private GradientDrawable bg(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(15));if(stroke!=0)d.setStroke(dp(2),stroke);return d;}
 private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 private Button button(String s,int color,int fg){Button b=new Button(this);b.setText(s);b.setTextSize(12);b.setAllCaps(false);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(fg);b.setBackground(bg(color,0));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(45));p.topMargin=dp(6);b.setLayoutParams(p);return b;}

 private void showBubble(){
  if(root!=null)return;
  wm=(WindowManager)getSystemService(WINDOW_SERVICE);if(wm==null)return;
  LinearLayout column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);column.setGravity(Gravity.CENTER_HORIZONTAL);
  menu=new LinearLayout(this);menu.setOrientation(LinearLayout.VERTICAL);menu.setPadding(dp(11),dp(10),dp(11),dp(10));menu.setBackground(bg(Color.rgb(0,137,128),Color.rgb(255,196,0)));menu.setElevation(dp(14));
  menu.addView(text("JAJANINfood MITRA",15,Color.WHITE,true));
  stateText=text("STATUS TOKO: BUKA",12,Color.rgb(255,225,100),true);stateText.setGravity(Gravity.CENTER);menu.addView(stateText);
  offButton=button("MATIKAN TOKO (OFF)",Color.rgb(255,196,0),Color.rgb(35,55,50));menu.addView(offButton);
  offButton.setOnClickListener(v->turnStoreOff());

  menu.setVisibility(View.GONE);
  FrameLayout logoWrap=new FrameLayout(this);
  ImageView logo=new ImageView(this);logo.setImageResource(R.mipmap.ic_launcher);logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
  GradientDrawable ring=new GradientDrawable();ring.setShape(GradientDrawable.OVAL);ring.setColor(Color.TRANSPARENT);ring.setStroke(dp(3),Color.rgb(255,196,0));
  View ringView=new View(this);ringView.setBackground(ring);logoWrap.addView(ringView,new FrameLayout.LayoutParams(dp(54),dp(54)));
  RotateAnimation spin=new RotateAnimation(0,360,Animation.RELATIVE_TO_SELF,.5f,Animation.RELATIVE_TO_SELF,.5f);spin.setDuration(4200);spin.setRepeatCount(Animation.INFINITE);ringView.startAnimation(spin);
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.CENTER);logoWrap.addView(logo,lp);logo.setContentDescription("Logo resmi JAJANINfood");
  column.addView(menu,new LinearLayout.LayoutParams(dp(238),-2));
  LinearLayout.LayoutParams logoP=new LinearLayout.LayoutParams(dp(58),dp(58));logoP.topMargin=dp(7);column.addView(logoWrap,logoP);root=column;

  int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
  params=new WindowManager.LayoutParams(-2,-2,type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  params.gravity=Gravity.TOP|Gravity.END;
  android.content.SharedPreferences pref=getSharedPreferences(PREFS,MODE_PRIVATE);
  params.x=pref.getInt(KEY_X,dp(12));params.y=pref.getInt(KEY_Y,dp(220));clamp();
  logoWrap.setOnTouchListener(new View.OnTouchListener(){int sx,sy;float dx,dy;boolean drag;
   public boolean onTouch(View v,MotionEvent e){
    if(e.getAction()==0){sx=params.x;sy=params.y;dx=e.getRawX();dy=e.getRawY();drag=false;return true;}
    if(e.getAction()==2){int x=(int)(e.getRawX()-dx),y=(int)(e.getRawY()-dy);if(Math.abs(x)>dp(5)||Math.abs(y)>dp(5))drag=true;if(drag){params.x=Math.max(0,sx-x);params.y=Math.max(0,sy+y);clamp();try{wm.updateViewLayout(root,params);}catch(Exception ignored){}}return true;}
    if(e.getAction()==1){if(!drag){menu.setVisibility(menu.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);refreshStoreState();}else pref.edit().putInt(KEY_X,params.x).putInt(KEY_Y,params.y).apply();return true;}
    return true;
   }
  });
  try{wm.addView(root,params);}catch(RuntimeException e){root=null;Log.e(TAG,"Cannot attach overlay",e);}
 }

 private void refreshStoreState(){
  new Thread(()->{
   try{
    String token=getToken();
    if(token.isEmpty())throw new Exception("Sesi mitra tidak tersedia");
    String userRaw=request("GET","/auth/v1/user",null,token);
    String owner=new JSONObject(userRaw).optString("id","");
    if(owner.isEmpty())throw new Exception("Akun mitra tidak tersedia");
    String storesRaw=request("GET","/rest/v1/seller_stores?select=id,is_open&owner_id=eq."+owner+"&limit=1",null,token);
    JSONArray stores=new JSONArray(storesRaw);
    if(stores.length()==0)throw new Exception("Toko mitra tidak ditemukan");
    JSONObject store=stores.getJSONObject(0);
    String id=store.optString("id","");
    boolean open=store.optBoolean("is_open",false);
    new Handler(Looper.getMainLooper()).post(()->{
     storeId=id;storeOpen=open;
     if(!open||id.isEmpty()){stopSelf();return;}
     if(root==null)showBubble();
     if(stateText!=null)stateText.setText("STATUS TOKO: BUKA");
    });
   }catch(Exception e){
    Log.w(TAG,"Cannot verify store state; hide floating panel",e);
    new Handler(Looper.getMainLooper()).post(this::stopSelf);
   }
  }).start();
 }

 private void turnStoreOff(){
  if(!storeOpen||storeId.isEmpty())return;
  if(offButton!=null)offButton.setEnabled(false);
  new Thread(()->{
   String error=null;
   try{
    JSONObject payload=new JSONObject();payload.put("p_store_id",storeId);payload.put("p_is_open",false);
    request("POST","/rest/v1/rpc/seller_set_store_open",payload.toString(),getToken());
   }catch(Exception e){error=e.getMessage()==null?"Gagal mematikan toko.":e.getMessage();}
   final String message=error;
   new Handler(Looper.getMainLooper()).post(()->{
    if(message!=null){
     Toast.makeText(this,message,Toast.LENGTH_LONG).show();
     if(offButton!=null)offButton.setEnabled(true);
     refreshStoreState();
    }else{
     Toast.makeText(this,"Toko berhasil OFF. Panel mengambang ditutup.",Toast.LENGTH_SHORT).show();
     stopSelf();
    }
   });
  }).start();
 }

 private String getToken(){return getSharedPreferences("jajaninfood_auth",MODE_PRIVATE).getString("access_token","");}
 private String request(String method,String path,String body,String token)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(SUPABASE+path).openConnection();
  try{
   c.setRequestMethod(method);c.setConnectTimeout(12000);c.setReadTimeout(12000);
   c.setRequestProperty("apikey",API_KEY);c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Content-Type","application/json");
   if(body!=null){c.setDoOutput(true);try(OutputStream o=c.getOutputStream()){o.write(body.getBytes(StandardCharsets.UTF_8));}}
   int code=c.getResponseCode();InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();
   ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[2048];int n;
   while(in!=null&&(n=in.read(buf))!=-1)out.write(buf,0,n);
   String result=new String(out.toByteArray(),StandardCharsets.UTF_8);
   if(code<200||code>=300)throw new Exception(result);
   return result;
  }finally{c.disconnect();}
 }
 private void clamp(){
  android.util.DisplayMetrics m=new android.util.DisplayMetrics();
  if(Build.VERSION.SDK_INT>=30){android.graphics.Rect r=wm.getCurrentWindowMetrics().getBounds();m.widthPixels=r.width();m.heightPixels=r.height();}
  else wm.getDefaultDisplay().getMetrics(m);
  params.x=Math.max(0,Math.min(params.x,m.widthPixels-dp(68)));params.y=Math.max(0,Math.min(params.y,m.heightPixels-dp(68)));
 }
 private void removeBubble(){if(wm!=null&&root!=null)try{wm.removeView(root);}catch(Exception ignored){}root=null;}
 @Override public void onDestroy(){refreshHandler.removeCallbacks(refreshTask);removeBubble();stopForeground(true);super.onDestroy();}
 @Override public IBinder onBind(Intent intent){return null;}
}