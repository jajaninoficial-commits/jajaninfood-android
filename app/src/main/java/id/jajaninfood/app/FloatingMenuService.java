package id.jajaninfood.app;

import android.app.*;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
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
 public static final String ACTION_SET_STORE_OPEN="id.jajaninfood.app.SET_STORE_OPEN";
 private Boolean pendingStoreOpenRequest=null;
 private static final String SUPABASE="https://shnwuyyrfqgmlsrccoqx.supabase.co";
 private static final String API_KEY=MainActivity.SUPABASE_ANON_KEY;
 private static final int NOTIFICATION_ID=7302;
 private final Handler refreshHandler=new Handler(Looper.getMainLooper());
 private final Runnable refreshTask=new Runnable(){@Override public void run(){refreshOrders();refreshHandler.postDelayed(this,root==null?5000:20000);}};
 private WindowManager wm; private View root; private WindowManager.LayoutParams params;
 private LinearLayout menu, detail; private TextView stateText, countsText; private Button toggleButton;
 private String storeId="",storeName="Toko Mitra"; private boolean storeOpen=false;
 private JSONArray orders=new JSONArray();
 private final TextView[] categoryCountBadges=new TextView[4];
 private static final String PREFS="jajaninfood_floating_menu",KEY_X="bubble_x",KEY_Y="bubble_y";
 @Override public void onCreate(){super.onCreate();createChannel();}
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  boolean overlayAllowed=Build.VERSION.SDK_INT<23||Settings.canDrawOverlays(this);
  boolean storeCommand=intent!=null&&ACTION_SET_STORE_OPEN.equals(intent.getAction());
  if(!overlayAllowed&&!storeCommand){stopSelf(startId);return START_NOT_STICKY;}
  Intent launch=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  PendingIntent pi=PendingIntent.getActivity(this,7302,launch,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL_ID):new Notification.Builder(this);
  try{startForeground(NOTIFICATION_ID,b.setSmallIcon(R.drawable.ic_stat_order).setContentTitle("JAJANINfood • Menu Mitra").setContentText("Menyiapkan logo toko mitra…").setContentIntent(pi).setOngoing(true).setCategory(Notification.CATEGORY_SERVICE).build());}
  catch(RuntimeException e){Log.e(TAG,"Floating panel failed",e);stopSelf(startId);return START_NOT_STICKY;}
  if(intent!=null && ACTION_SET_STORE_OPEN.equals(intent.getAction())) pendingStoreOpenRequest=intent.getBooleanExtra("is_open",false);
  // Show the merchant's small logo immediately; verify the account/store and load orders asynchronously.
  // This avoids making the overlay wait for multiple Supabase requests before becoming visible.
  String savedToken=getSharedPreferences("jajaninfood_auth",MODE_PRIVATE).getString("access_token","");
  android.content.SharedPreferences storePrefs=getSharedPreferences(PREFS,MODE_PRIVATE);
  boolean cachedStoreClosed=storePrefs.contains("store_open")&&!storePrefs.getBoolean("store_open",false);
  boolean explicitOpenRequest=storeCommand && Boolean.TRUE.equals(pendingStoreOpenRequest);
   // A cached CLOSED state must not suppress the overlay when the merchant explicitly taps BUKA TOKO.
   // Show the bubble while the server confirms the requested state; refreshOrders will remove it again
   // if the server rejects the request or confirms that the store remains closed.
   if(overlayAllowed && !savedToken.isEmpty() && (!cachedStoreClosed || explicitOpenRequest)) showCollapsedBubble();
  refreshOrders();
  refreshHandler.removeCallbacks(refreshTask);
  if(overlayAllowed)refreshHandler.postDelayed(refreshTask,5000);
  return START_STICKY;
 }
 private void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationManager n=getSystemService(NotificationManager.class);if(n!=null)n.createNotificationChannel(new NotificationChannel(CHANNEL_ID,"Menu mengambang JAJANINfood",NotificationManager.IMPORTANCE_LOW));}}
 private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
 private GradientDrawable bg(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(15));if(stroke!=0)d.setStroke(dp(2),stroke);return d;}
 private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
 private Button button(String s,int color,int fg){Button b=new Button(this);b.setText(s);b.setTextSize(12);b.setAllCaps(false);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(fg);b.setBackground(bg(color,0));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(43));p.topMargin=dp(5);b.setLayoutParams(p);return b;}
 private FrameLayout panelRoot;
 private FrameLayout logoWrap;
 private boolean panelExpanded=false;
 private volatile boolean storeUpdateInFlight=false;
 private boolean panelOnRight=true, panelOnBottom=false;
 private void addOrbitEffect(FrameLayout parent,int diameter){
  FrameLayout orbit=new FrameLayout(this);
  FrameLayout.LayoutParams op=new FrameLayout.LayoutParams(dp(diameter),dp(diameter),Gravity.CENTER);
  View ring=new View(this);GradientDrawable ringBg=new GradientDrawable();ringBg.setShape(GradientDrawable.OVAL);ringBg.setColor(Color.TRANSPARENT);ringBg.setStroke(dp(1),Color.rgb(255,205,45));ring.setBackground(ringBg);
  orbit.addView(ring,new FrameLayout.LayoutParams(-1,-1));
  View dot=new View(this);GradientDrawable dotBg=new GradientDrawable();dotBg.setShape(GradientDrawable.OVAL);dotBg.setColor(Color.rgb(0,177,170));dot.setBackground(dotBg);
  FrameLayout.LayoutParams dotP=new FrameLayout.LayoutParams(dp(5),dp(5),Gravity.TOP|Gravity.CENTER_HORIZONTAL);dotP.topMargin=dp(1);orbit.addView(dot,dotP);
  parent.addView(orbit,op);
  ObjectAnimator spin=ObjectAnimator.ofFloat(orbit,View.ROTATION,0f,360f);spin.setDuration(3200);spin.setRepeatCount(ValueAnimator.INFINITE);spin.setInterpolator(new LinearInterpolator());spin.start();
  ValueAnimator pulse=ValueAnimator.ofFloat(.78f,1f);pulse.setDuration(1500);pulse.setRepeatMode(ValueAnimator.REVERSE);pulse.setRepeatCount(ValueAnimator.INFINITE);pulse.addUpdateListener(a->ring.setAlpha((Float)a.getAnimatedValue()));pulse.start();
 }
 private int screenW(){android.util.DisplayMetrics m=new android.util.DisplayMetrics();if(Build.VERSION.SDK_INT>=30){android.graphics.Rect r=wm.getCurrentWindowMetrics().getBounds();return r.width();}wm.getDefaultDisplay().getMetrics(m);return m.widthPixels;}
 private int screenH(){android.util.DisplayMetrics m=new android.util.DisplayMetrics();if(Build.VERSION.SDK_INT>=30){android.graphics.Rect r=wm.getCurrentWindowMetrics().getBounds();return r.height();}wm.getDefaultDisplay().getMetrics(m);return m.heightPixels;}
 private void showBubble(){
  if(root!=null){try{wm.removeView(root);}catch(Exception ignored){}root=null;}wm=(WindowManager)getSystemService(WINDOW_SERVICE);if(wm==null)return;
  android.content.SharedPreferences pref=getSharedPreferences(PREFS,MODE_PRIVATE);
  int sw=screenW(),sh=screenH();
  int anchorX=pref.getInt("bubble_left",sw-dp(54));
  int anchorY=pref.getInt("bubble_top",dp(220));
  anchorX=Math.max(dp(8),Math.min(anchorX,sw-dp(48)));
  anchorY=Math.max(dp(8),Math.min(anchorY,sh-dp(48)));
  panelOnRight=anchorX>sw/2;panelOnBottom=anchorY>sh/2;
  boolean verticalPanel=Math.min(anchorY,sh-anchorY)<Math.min(anchorX,sw-anchorX);

  panelRoot=new FrameLayout(this);
  menu=new LinearLayout(this);menu.setOrientation(LinearLayout.VERTICAL);
  menu.setPadding(dp(10),dp(10),dp(10),dp(10));
  menu.setBackground(bg(Color.WHITE,Color.rgb(0,177,170)));menu.setElevation(dp(16));
  LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(8),dp(5),dp(5),dp(5));
  GradientDrawable headBg=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{Color.rgb(0,151,145),Color.rgb(0,190,181)});headBg.setCornerRadii(new float[]{dp(17),dp(17),dp(17),dp(17),dp(5),dp(5),dp(5),dp(5)});header.setBackground(headBg);
  ImageView miniLogo=new ImageView(this);miniLogo.setImageResource(R.mipmap.ic_launcher);miniLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
  header.addView(miniLogo,new LinearLayout.LayoutParams(dp(34),dp(34)));
  LinearLayout titleCol=new LinearLayout(this);titleCol.setOrientation(LinearLayout.VERTICAL);titleCol.setPadding(dp(8),0,0,0);
  titleCol.addView(text("JAJANINfood",15,Color.WHITE,true));
  stateText=text("●  TOKO BUKA",11,Color.rgb(235,255,248),true);titleCol.addView(stateText);
  header.addView(titleCol,new LinearLayout.LayoutParams(0,-2,1));
  TextView close=text("×",27,Color.WHITE,true);close.setGravity(Gravity.CENTER);header.addView(close,new LinearLayout.LayoutParams(dp(34),dp(38)));
  menu.addView(header,new LinearLayout.LayoutParams(-1,dp(54)));
  toggleButton=button("TUTUP TOKO",Color.rgb(255,205,45),Color.rgb(35,55,50));
  toggleButton.setTextSize(11);LinearLayout.LayoutParams toggleP=new LinearLayout.LayoutParams(-1,dp(34));toggleP.topMargin=dp(7);menu.addView(toggleButton,toggleP);
  GridLayout grid=new GridLayout(this);grid.setColumnCount(3);grid.setRowCount(2);grid.setUseDefaultMargins(false);
  String[] labels={"Pesanan Masuk","Diproses","Selesai","Riwayat","Status Toko","Dashboard"};
  String[] icons={"🛒","📦","✓","◷","🏪","▥"};
  for(int i=0;i<6;i++){
   final int index=i;
   LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(Gravity.CENTER);tile.setPadding(dp(3),dp(7),dp(3),dp(5));
   GradientDrawable tileBg=new GradientDrawable();tileBg.setColor(Color.rgb(247,251,252));tileBg.setCornerRadius(dp(15));tileBg.setStroke(dp(1),Color.rgb(224,239,239));tile.setBackground(tileBg);tile.setElevation(dp(3));
   TextView icon=text(icons[i],25,i==2?Color.rgb(0,170,100):Color.rgb(0,151,160),true);icon.setGravity(Gravity.CENTER);tile.addView(icon,new LinearLayout.LayoutParams(-1,dp(34)));
   TextView label=text(labels[i],10,Color.rgb(35,58,65),true);label.setGravity(Gravity.CENTER);tile.addView(label);
   if(i<4){TextView badge=text("0",9,Color.WHITE,true);badge.setGravity(Gravity.CENTER);GradientDrawable bd=new GradientDrawable();bd.setShape(GradientDrawable.OVAL);bd.setColor(Color.rgb(235,65,65));badge.setBackground(bd);FrameLayout tileFrame=new FrameLayout(this);tileFrame.addView(tile,new FrameLayout.LayoutParams(-1,-1));FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(dp(19),dp(19),Gravity.TOP|Gravity.RIGHT);tileFrame.addView(badge,bp);categoryCountBadges[i]=badge;grid.addView(tileFrame,new ViewGroup.LayoutParams(dp(72),dp(76)));}else{grid.addView(tile,new ViewGroup.LayoutParams(dp(72),dp(76)));}
   tile.setOnClickListener(v->{if(index<=3)showCategory(index,labels[index]);else if(index==4||index==5){Intent i2=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);startActivity(i2);}});
  }
  LinearLayout.LayoutParams gridP=new LinearLayout.LayoutParams(-1,-2);gridP.topMargin=dp(8);menu.addView(grid,gridP);
  detail=new LinearLayout(this);detail.setOrientation(LinearLayout.VERTICAL);detail.setPadding(dp(8),dp(7),dp(8),dp(7));detail.setBackground(bg(Color.rgb(248,252,252),Color.rgb(222,239,238)));detail.setVisibility(View.GONE);
  LinearLayout.LayoutParams detailP=new LinearLayout.LayoutParams(-1,-2);detailP.topMargin=dp(7);menu.addView(detail,detailP);
  close.setOnClickListener(v->closePanel());
  menu.setVisibility(View.VISIBLE);
  logoWrap=new FrameLayout(this);
  GradientDrawable logoBack=new GradientDrawable();logoBack.setShape(GradientDrawable.OVAL);logoBack.setColor(Color.rgb(0,151,145));logoBack.setStroke(dp(0),Color.TRANSPARENT);logoWrap.setBackground(logoBack);logoWrap.setElevation(dp(18));
  ImageView logo=new ImageView(this);logo.setImageResource(R.mipmap.ic_launcher);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(26),dp(26),Gravity.CENTER);logoWrap.addView(logo,lp);logo.setContentDescription("Logo resmi JAJANINfood");addOrbitEffect(logoWrap,36);
  int panelW=dp(252),logoSize=dp(48),overlap=dp(13);
  FrameLayout.LayoutParams menuP;
  FrameLayout.LayoutParams logoP;
  int rootW,rootH;
  if(!verticalPanel&&anchorX>sw/2){
   rootW=panelW+logoSize-overlap;rootH=dp(276);
   menuP=new FrameLayout.LayoutParams(panelW,-2,panelOnBottom?(Gravity.LEFT|Gravity.BOTTOM):(Gravity.LEFT|Gravity.TOP));
   logoP=new FrameLayout.LayoutParams(logoSize,logoSize,panelOnBottom?(Gravity.RIGHT|Gravity.BOTTOM):(Gravity.RIGHT|Gravity.TOP));
  }else if(!verticalPanel){
   rootW=panelW+logoSize-overlap;rootH=dp(276);
   menuP=new FrameLayout.LayoutParams(panelW,-2,panelOnBottom?(Gravity.RIGHT|Gravity.BOTTOM):(Gravity.RIGHT|Gravity.TOP));
   logoP=new FrameLayout.LayoutParams(logoSize,logoSize,panelOnBottom?(Gravity.LEFT|Gravity.BOTTOM):(Gravity.LEFT|Gravity.TOP));
  }else{
   rootW=panelW;rootH=dp(276)+logoSize-overlap;
   menuP=new FrameLayout.LayoutParams(panelW,-2,panelOnBottom?(Gravity.TOP|Gravity.CENTER_HORIZONTAL):(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
   logoP=new FrameLayout.LayoutParams(logoSize,logoSize,panelOnBottom?(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL):(Gravity.TOP|Gravity.CENTER_HORIZONTAL));
  }
  panelRoot.addView(menu,menuP);panelRoot.addView(logoWrap,logoP);
  root=panelRoot;
  int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
  params=new WindowManager.LayoutParams(-2,-2,type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  params.gravity=Gravity.TOP|Gravity.LEFT;
  if(verticalPanel)params.x=Math.max(0,anchorX-rootW/2);else if(anchorX>sw/2)params.x=Math.max(0,anchorX-rootW+dp(24));else params.x=Math.max(0,anchorX-dp(24));
  if(anchorY>sh/2)params.y=Math.max(0,anchorY-rootH+dp(24));else params.y=Math.max(0,anchorY-dp(24));
  params.x=Math.min(params.x,sw-rootW);params.y=Math.min(params.y,sh-rootH);
  logoWrap.setOnTouchListener(new View.OnTouchListener(){int sx,sy;float dx,dy;boolean drag;
   public boolean onTouch(View v,MotionEvent e){if(e.getAction()==MotionEvent.ACTION_DOWN){sx=params.x;sy=params.y;dx=e.getRawX();dy=e.getRawY();drag=false;return true;}
    if(e.getAction()==MotionEvent.ACTION_MOVE){int x=(int)(e.getRawX()-dx),y=(int)(e.getRawY()-dy);if(Math.abs(x)>dp(5)||Math.abs(y)>dp(5))drag=true;if(drag){params.x=Math.max(0,Math.min(sx+x,screenW()-rootW));params.y=Math.max(0,Math.min(sy+y,screenH()-rootH));try{wm.updateViewLayout(root,params);}catch(Exception ignored){}}return true;}
    if(e.getAction()==MotionEvent.ACTION_UP){if(!drag){if(panelExpanded)closePanel();else openPanel();}else{int cx=params.x+(panelOnRight?rootW-dp(24):dp(24));int cy=params.y+(panelOnBottom?rootH-dp(24):dp(24));pref.edit().putInt("bubble_left",cx).putInt("bubble_top",cy).apply();}return true;}return true;}});
  try{wm.addView(root,params);root.setVisibility(View.INVISIBLE);root.setScaleX(.94f);root.setScaleY(.94f);root.setAlpha(0f);root.post(()->{root.setVisibility(View.VISIBLE);root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(new DecelerateInterpolator()).start();panelExpanded=true;});}catch(RuntimeException e){root=null;Log.e(TAG,"Cannot attach overlay",e);}
  toggleButton.setOnClickListener(v->{if(storeOpen)requestCloseStoreConfirmation();else setStoreOpen(true);});
  updateCounts();
 }
 private void showCollapsedBubble(){
  if(root!=null)return;wm=(WindowManager)getSystemService(WINDOW_SERVICE);if(wm==null)return;
  android.content.SharedPreferences pref=getSharedPreferences(PREFS,MODE_PRIVATE);
  int sw=screenW(),sh=screenH(),ax=pref.getInt("bubble_left",sw-dp(54)),ay=pref.getInt("bubble_top",dp(220));
  ax=Math.max(dp(24),Math.min(ax,sw-dp(24)));ay=Math.max(dp(24),Math.min(ay,sh-dp(24)));
  FrameLayout bubble=new FrameLayout(this);bubble.setBackgroundColor(Color.TRANSPARENT);bubble.setElevation(dp(8));
  View core=new View(this);GradientDrawable coreBg=new GradientDrawable();coreBg.setShape(GradientDrawable.OVAL);coreBg.setColor(Color.rgb(0,151,145));core.setBackground(coreBg);bubble.addView(core,new FrameLayout.LayoutParams(dp(34),dp(34),Gravity.CENTER));
  ImageView logo=new ImageView(this);logo.setImageResource(R.mipmap.ic_launcher);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);bubble.addView(logo,new FrameLayout.LayoutParams(dp(25),dp(25),Gravity.CENTER));logo.setContentDescription("Logo resmi JAJANINfood");addOrbitEffect(bubble,36);
  root=bubble;int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
  params=new WindowManager.LayoutParams(dp(48),dp(48),type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  params.gravity=Gravity.TOP|Gravity.LEFT;params.x=ax-dp(24);params.y=ay-dp(24);
  bubble.setOnTouchListener(new View.OnTouchListener(){int sx,sy;float dx,dy;boolean drag;
   public boolean onTouch(View v,MotionEvent e){if(e.getAction()==MotionEvent.ACTION_DOWN){sx=params.x;sy=params.y;dx=e.getRawX();dy=e.getRawY();drag=false;return true;}
    if(e.getAction()==MotionEvent.ACTION_MOVE){int x=(int)(e.getRawX()-dx),y=(int)(e.getRawY()-dy);if(Math.abs(x)>dp(5)||Math.abs(y)>dp(5))drag=true;if(drag){params.x=Math.max(0,Math.min(sx+x,screenW()-dp(48)));params.y=Math.max(0,Math.min(sy+y,screenH()-dp(48)));try{wm.updateViewLayout(root,params);}catch(Exception ignored){}}return true;}
    if(e.getAction()==MotionEvent.ACTION_UP){if(drag)pref.edit().putInt("bubble_left",params.x+dp(24)).putInt("bubble_top",params.y+dp(24)).apply();else showBubble();return true;}return true;}});
  try{wm.addView(root,params);root.setScaleX(.8f);root.setScaleY(.8f);root.setAlpha(0f);root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(new DecelerateInterpolator()).start();}catch(Exception e){root=null;Log.e(TAG,"Cannot show collapsed merchant bubble",e);}
 }
 private void openPanel(){showBubble();refreshOrders();}
 private void closePanel(){
  if(root==null)return;
  int ax=params.x+(panelOnRight?root.getWidth()-dp(24):dp(24));
  int ay=params.y+(panelOnBottom?root.getHeight()-dp(24):dp(24));
  getSharedPreferences(PREFS,MODE_PRIVATE).edit().putInt("bubble_left",Math.max(dp(24),Math.min(ax,screenW()-dp(24)))).putInt("bubble_top",Math.max(dp(24),Math.min(ay,screenH()-dp(24)))).apply();
  panelExpanded=false;View old=root;old.animate().alpha(0f).scaleX(.88f).scaleY(.88f).setDuration(150).withEndAction(()->{try{wm.removeView(old);}catch(Exception ignored){}if(root==old)root=null;showCollapsedBubble();}).start();
 }
 private void showCategory(int category,String title){detail.removeAllViews();detail.setVisibility(View.VISIBLE);detail.addView(text(title,14,Color.rgb(0,105,98),true));int shown=0;
  for(int i=0;i<orders.length();i++){JSONObject o=orders.optJSONObject(i);if(o==null)continue;String f=o.optString("fulfillment_status",""),s=o.optString("order_status","");
   boolean match=category==0&&"pending".equals(f)||category==1&&("accepted".equals(f)||"preparing".equals(f)||"ready".equals(f))||category==2&&("completed".equals(f)||"completed".equals(s))||category==3&&("rejected".equals(f)||"cancelled".equals(f)||"rejected".equals(s)||"cancelled".equals(s));
   if(match){shown++;final String orderId=o.optString("order_id","");
   TextView item=text(o.optString("order_code","Pesanan")+" • "+o.optString("customer_name","Pembeli")+"\n"+f+" • Rp"+o.optString("store_subtotal","0"),11,Color.DKGRAY,false);item.setPadding(dp(5),dp(8),dp(5),dp(8));item.setBackground(bg(Color.WHITE,Color.rgb(225,238,237)));item.setOnClickListener(v->{if(orderId.isEmpty()){Toast.makeText(this,"ID pesanan tidak tersedia.",Toast.LENGTH_SHORT).show();return;}Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);open.putExtra("order_id",orderId);startActivity(open);});detail.addView(item);}}
  if(shown==0)detail.addView(text("Belum ada pesanan pada kategori ini.",11,Color.GRAY,false));
  Button back=button("KEMBALI",Color.rgb(0,137,128),Color.WHITE);detail.addView(back);back.setOnClickListener(v->detail.setVisibility(View.GONE));
 }
 private void refreshOrders(){new Thread(()->{try{
  String token=getSharedPreferences("jajaninfood_auth",MODE_PRIVATE).getString("access_token","");
  if(token.isEmpty()){
   Log.w(TAG,"No saved merchant session token");
   new Handler(Looper.getMainLooper()).post(()->{
    Toast.makeText(this,"Sesi toko tidak ditemukan. Buka ulang JAJANINfood dan login kembali.",Toast.LENGTH_LONG).show();
    stopSelf();
   });
   return;
  }
  // Reuse the verified store ID after the first successful load. This removes
  // one network round-trip on every later panel start/refresh.
  // Always resolve the current owner's stores from the authenticated token.
  // Prefer an open store so a stale cached ID cannot hide the active merchant panel.
  String userRaw=request("GET","/auth/v1/user",null,token);
  String owner=new JSONObject(userRaw).optString("id","");
  if(owner.isEmpty()){throw new Exception("Authenticated user ID is empty");}
  // Only use a store that is approved and active. A stale/inactive store must never drive the Android overlay.\n  String storesRaw=request("GET","/rest/v1/seller_stores?select=id,store_name,is_open&owner_id=eq."+owner+"&verification_status=eq.approved&is_active=eq.true&order=is_open.desc,created_at.desc&limit=1",null,token);
  JSONArray stores=new JSONArray(storesRaw);
  if(stores.length()==0){
   Log.w(TAG,"No seller store found for authenticated owner");
   new Handler(Looper.getMainLooper()).post(()->{
    Toast.makeText(this,"Akun login ini belum memiliki data toko mitra yang terhubung.",Toast.LENGTH_LONG).show();
    stopSelf();
   });
   return;
  }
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
   if(storeUpdateInFlight)return;
   orders=latestOrders;storeId=sid;storeName=sname;storeOpen=isOpen;
   getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("store_open",isOpen).putString("store_id",sid).putString("store_name",sname).apply();
   // Process an explicit open request before stopping the service for a closed store.
   if(pendingStoreOpenRequest!=null){
    boolean desired=pendingStoreOpenRequest;
    pendingStoreOpenRequest=null;
    if(desired!=isOpen){setStoreOpen(desired);return;}
   }
   if(!isOpen){
    refreshHandler.removeCallbacks(refreshTask);removeBubble();stopSelf();return;
   }
   if(root==null&& (Build.VERSION.SDK_INT<23||Settings.canDrawOverlays(FloatingMenuService.this)))showCollapsedBubble();
   if(stateText!=null)stateText.setText(isOpen?"●  TOKO BUKA":"●  TOKO TUTUP");
   if(toggleButton!=null)toggleButton.setText(isOpen?"TUTUP TOKO":"BUKA TOKO");
   if(menu!=null)updateCounts();
  });
 }catch(Exception e){
  Log.e(TAG,"Cannot verify merchant session/store for floating logo",e);
  new Handler(Looper.getMainLooper()).post(()->{
   Toast.makeText(this,"Panel toko gagal memuat data. Periksa koneksi dan sesi login, lalu coba lagi.",Toast.LENGTH_LONG).show();
   stopSelf();
  });
 }}).start();}
 private void updateCounts(){
  int[] counts=new int[4];
  for(int i=0;i<orders.length();i++){
   JSONObject o=orders.optJSONObject(i);if(o==null)continue;
   String f=o.optString("fulfillment_status","").toLowerCase();
   String status=o.optString("order_status","").toLowerCase();
   if("pending".equals(f))counts[0]++;
   else if("accepted".equals(f)||"preparing".equals(f)||"ready".equals(f))counts[1]++;
   else if("completed".equals(f)||"completed".equals(status))counts[2]++;
   else if("rejected".equals(f)||"cancelled".equals(f)||"cancelled".equals(status))counts[3]++;
  }
  for(int i=0;i<categoryCountBadges.length;i++)if(categoryCountBadges[i]!=null)categoryCountBadges[i].setText(String.valueOf(counts[i]));
  if(stateText!=null)stateText.setText(storeOpen?"●  TOKO BUKA":"●  TOKO TUTUP");
 }
 private int unfinishedOrderCount(){
  int count=0;
  for(int i=0;i<orders.length();i++){
   JSONObject o=orders.optJSONObject(i);if(o==null)continue;
   String f=o.optString("fulfillment_status","").toLowerCase();
   String status=o.optString("order_status","").toLowerCase();
   boolean finished="completed".equals(f)||"completed".equals(status)
     ||"rejected".equals(f)||"rejected".equals(status)
     ||"cancelled".equals(f)||"cancelled".equals(status);
   if(!finished)count++;
  }
  return count;
 }
 private void requestCloseStoreConfirmation(){
  if(storeUpdateInFlight)return;
  if(storeId.isEmpty()){Toast.makeText(this,"Data toko belum termuat. Coba lagi sebentar.",Toast.LENGTH_LONG).show();refreshOrders();return;}
  if(toggleButton!=null){toggleButton.setEnabled(false);toggleButton.setText("MEMERIKSA PESANAN...");}
  new Thread(()->{
   try{
    String token=getToken();
    if(token.isEmpty())throw new Exception("Sesi login tidak ditemukan. Silakan login ulang.");
    // Always fetch the latest order state before deciding whether to close the store.
    String raw=request("POST","/rest/v1/rpc/seller_my_order_calls_v2","{}",token);
    JSONArray latestOrders=new JSONArray(raw);
    new Handler(Looper.getMainLooper()).post(()->{
     orders=latestOrders;
     updateCounts();
     if(toggleButton!=null){toggleButton.setEnabled(true);toggleButton.setText("TUTUP TOKO");}
     showCloseStoreWarning();
    });
   }catch(Exception e){
    Log.e(TAG,"Cannot verify active orders before closing store",e);
    new Handler(Looper.getMainLooper()).post(()->{
     if(toggleButton!=null){toggleButton.setEnabled(true);toggleButton.setText("TUTUP TOKO");}
     Toast.makeText(this,"Pesanan belum dapat diperiksa. Toko tetap buka. Coba lagi.",Toast.LENGTH_LONG).show();
    });
   }
  }).start();
 }
 private void showCloseStoreWarning(){
  int unfinished=unfinishedOrderCount();
  if(unfinished==0){setStoreOpen(false);return;}
  if(detail==null)return;
  detail.removeAllViews();
  detail.setVisibility(View.VISIBLE);
  LinearLayout warning=new LinearLayout(this);
  warning.setOrientation(LinearLayout.VERTICAL);
  warning.setPadding(dp(11),dp(10),dp(11),dp(10));
  GradientDrawable warningBg=new GradientDrawable();
  warningBg.setColor(Color.rgb(255,245,190));
  warningBg.setCornerRadius(dp(12));
  warningBg.setStroke(dp(1),Color.rgb(255,205,45));
  warning.setBackground(warningBg);
  TextView heading=text("PERHATIAN",13,Color.rgb(105,75,0),true);
  warning.addView(heading);
  TextView message=text("Masih terdapat "+unfinished+" pesanan yang belum selesai.\n\nMenutup toko akan menghentikan pesanan baru. Pesanan yang sudah diterima tetap harus diselesaikan.",11,Color.rgb(75,62,25),false);
  message.setPadding(0,dp(5),0,dp(5));
  warning.addView(message);
  detail.addView(warning,new LinearLayout.LayoutParams(-1,-2));
  Button confirm=button("TUTUP TOKO SEKARANG",Color.rgb(255,205,45),Color.rgb(45,45,35));
  detail.addView(confirm);
  confirm.setOnClickListener(v->{detail.setVisibility(View.GONE);setStoreOpen(false);});
  Button cancel=button("BATAL",Color.rgb(0,137,128),Color.WHITE);
  detail.addView(cancel);
  cancel.setOnClickListener(v->detail.setVisibility(View.GONE));
 }
 private void setStoreOpen(boolean open){
  if(storeUpdateInFlight)return;
  if(storeId.isEmpty()){Toast.makeText(this,"Data toko belum termuat. Buka aplikasi utama lalu coba lagi.",Toast.LENGTH_LONG).show();refreshOrders();return;}
  storeUpdateInFlight=true;
  if(toggleButton!=null){toggleButton.setEnabled(false);toggleButton.setText("MENYIMPAN...");}
  new Thread(()->{try{
   String token=getToken();if(token.isEmpty())throw new Exception("Sesi login tidak ditemukan. Silakan login ulang di aplikasi.");
   JSONObject body=new JSONObject();body.put("p_store_id",storeId);body.put("p_is_open",open);
   String response=request("POST","/rest/v1/rpc/seller_set_store_open",body.toString(),token);
   boolean confirmed=Boolean.parseBoolean(response.trim());
   if(confirmed!=open)throw new Exception("Server belum mengonfirmasi perubahan status toko.");
   new Handler(Looper.getMainLooper()).post(()->{
    storeUpdateInFlight=false;storeOpen=confirmed;
    getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("store_open",confirmed).putString("store_id",storeId).putString("store_name",storeName).apply();
    if(stateText!=null)stateText.setText(confirmed?"●  TOKO BUKA":"●  TOKO TUTUP");
    if(toggleButton!=null){toggleButton.setText(confirmed?"TUTUP TOKO":"BUKA TOKO");toggleButton.setEnabled(true);}
    Toast.makeText(this,confirmed?"Toko berhasil dibuka":"Toko berhasil ditutup",Toast.LENGTH_SHORT).show();
    if(!confirmed){refreshHandler.removeCallbacks(refreshTask);removeBubble();stopSelf();return;}
    boolean overlay=Build.VERSION.SDK_INT<23||Settings.canDrawOverlays(FloatingMenuService.this);
    if(overlay){if(root==null)showCollapsedBubble();refreshOrders();}else stopSelf();
   });
  }catch(Exception e){Log.e(TAG,"Failed to update store open status",e);new Handler(Looper.getMainLooper()).post(()->{
    storeUpdateInFlight=false;
    if(toggleButton!=null){toggleButton.setEnabled(true);toggleButton.setText(storeOpen?"TUTUP TOKO":"BUKA TOKO");}
    Toast.makeText(this,"Status toko gagal diubah: "+e.getMessage(),Toast.LENGTH_LONG).show();
    if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(FloatingMenuService.this))stopSelf();
   });}}).start();
 }
 private String getToken(){return getSharedPreferences("jajaninfood_auth",MODE_PRIVATE).getString("access_token","");}
 private String request(String method,String path,String body,String token)throws Exception{HttpURLConnection c=(HttpURLConnection)new URL(SUPABASE+path).openConnection();try{c.setRequestMethod(method);c.setConnectTimeout(12000);c.setReadTimeout(12000);c.setRequestProperty("apikey",API_KEY);c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Content-Type","application/json");if(body!=null){c.setDoOutput(true);try(OutputStream o=c.getOutputStream()){o.write(body.getBytes(StandardCharsets.UTF_8));}}int code=c.getResponseCode();InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[2048];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);String result=new String(out.toByteArray(),StandardCharsets.UTF_8);if(code<200||code>=300)throw new Exception(result);return result;}finally{c.disconnect();}}
 private void clamp(){android.util.DisplayMetrics m=new android.util.DisplayMetrics();if(Build.VERSION.SDK_INT>=30){android.graphics.Rect r=wm.getCurrentWindowMetrics().getBounds();m.widthPixels=r.width();m.heightPixels=r.height();}else wm.getDefaultDisplay().getMetrics(m);params.x=Math.max(0,Math.min(params.x,m.widthPixels-dp(68)));params.y=Math.max(0,Math.min(params.y,m.heightPixels-dp(68)));}
 private void removeBubble(){if(wm!=null&&root!=null)try{wm.removeView(root);}catch(Exception ignored){}root=null;}
 @Override public void onDestroy(){refreshHandler.removeCallbacks(refreshTask);removeBubble();stopForeground(true);super.onDestroy();}
 @Override public IBinder onBind(Intent intent){return null;}
}