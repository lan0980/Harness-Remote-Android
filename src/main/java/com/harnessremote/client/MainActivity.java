package com.harnessremote.client;
import android.app.*;import android.os.*;import android.content.*;import android.content.res.Configuration;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import android.net.Uri;import android.text.InputType;import android.view.*;import android.webkit.*;import android.widget.*;
import java.io.ByteArrayInputStream;import java.io.InputStream;import java.util.Arrays;import java.util.concurrent.*;

public final class MainActivity extends Activity{
 private static final int BG=0xfff3f6fa,INK=0xff17345a,SUB=0xff63758d,BLUE=0xff2563eb,WHITE=0xffffffff;
 private final Handler main=new Handler(Looper.getMainLooper());
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final ExecutorService probeWorker=Executors.newSingleThreadExecutor();private boolean probeInFlight;private long nextProbe;
 private final ExecutorService updateWorker=Executors.newSingleThreadExecutor();private SharedPreferences updatePrefs;private boolean checkingUpdate,manualUpdateRequested,updateDialogOpen;private UpdatePolicy.Info pendingUpdate;
 private SharedPreferences prefs;private FrameLayout body;private LinearLayout root,bar;private TextView status;
 private Button action,reauth,fullButton;private EditText code;private WebView web;
 private volatile PairSsh tunnel;private volatile int activePort;private volatile int generation;
 private boolean foreground,settings=true,connecting,auto,chooserActive,fullscreen,menuOpen;
 private int retry;private String pendingImport;private ValueCallback<Uri[]> chooser;
 private final Runnable updateTick=new Runnable(){public void run(){if(!foreground)return;checkUpdate(false);main.postDelayed(this,UpdatePolicy.CHECK_INTERVAL);}};
 private final Runnable retryTask=()->{if(foreground&&auto&&!settings&&!connecting&&tunnel==null)connectSaved();};
 private final Runnable monitor=new Runnable(){public void run(){if(foreground&&auto&&!settings){if(tunnel!=null&&!tunnel.connected()){stop();waiting();status.setText("网络中断 · 正在重连");retry();}else if(tunnel==null&&!connecting)retry();else if(tunnel!=null&&web!=null)probe();}main.postDelayed(this,2000);}};
 @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("paired_profile",MODE_PRIVATE);updatePrefs=getSharedPreferences("release_check",MODE_PRIVATE);WebView.setWebContentsDebuggingEnabled(false);
  root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
  if(Build.VERSION.SDK_INT>=30){getWindow().setDecorFitsSystemWindows(false);root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());android.graphics.Insets ime=i.getInsets(WindowInsets.Type.ime());v.setPadding(x.left,x.top,x.right,Math.max(x.bottom,ime.bottom));return i;});}
  bar=new LinearLayout(this);bar.setOrientation(LinearLayout.VERTICAL);bar.setPadding(dp(16),dp(8),dp(16),dp(9));bar.setBackgroundColor(WHITE);
  LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.addView(text("远舵",19,INK,true),new LinearLayout.LayoutParams(0,dp(42),1));
  reauth=button("认证",false);reauth.setVisibility(View.GONE);reauth.setOnClickListener(v->reauth());row.addView(reauth);
  fullButton=button("全屏",false);fullButton.setVisibility(View.GONE);fullButton.setOnClickListener(v->setFullscreen(true));row.addView(fullButton);
  action=button("连接管理",false);action.setOnClickListener(v->showPair(true));row.addView(action);bar.addView(row);
  status=text("未连接",12,SUB,false);bar.addView(status);root.addView(bar);body=new FrameLayout(this);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
  auto=prefs.getBoolean("auto",false);if(auto&&prefs.contains("id")){settings=false;waiting();}else showPair(false);main.postDelayed(monitor,2000);
 }
 @Override protected void onStart(){super.onStart();foreground=true;main.removeCallbacks(updateTick);main.post(updateTick);if(pendingUpdate!=null){UpdatePolicy.Info info=pendingUpdate;pendingUpdate=null;presentUpdate(info,false);}if(pendingImport!=null&&settings){String value=pendingImport;pendingImport=null;startPair(value);}else if(auto&&!settings&&!connecting&&tunnel==null)connectSaved();}
 @Override protected void onStop(){super.onStop();foreground=false;main.removeCallbacks(updateTick);main.removeCallbacks(retryTask);if(!chooserActive){stop();if(!settings){waiting();status.setText("已暂停 · 返回自动连接");}}}
 @Override protected void onDestroy(){main.removeCallbacks(monitor);main.removeCallbacks(retryTask);main.removeCallbacks(updateTick);stop();worker.shutdownNow();probeWorker.shutdownNow();updateWorker.shutdownNow();super.onDestroy();}
 @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(fullscreen&&!menuOpen)applySystemBars(true);}
 private void applySystemBars(boolean hide){
  if(Build.VERSION.SDK_INT>=30){WindowInsetsController controller=getWindow().getInsetsController();if(controller!=null){controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);if(hide)controller.hide(WindowInsets.Type.systemBars());else controller.show(WindowInsets.Type.systemBars());}}
  else getWindow().getDecorView().setSystemUiVisibility(hide?(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE):0);
  root.requestApplyInsets();
 }
 private void setFullscreen(boolean hide){fullscreen=hide;bar.setVisibility(hide?View.GONE:View.VISIBLE);applySystemBars(hide);}
 @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus&&fullscreen&&!menuOpen)applySystemBars(true);}
 private int dp(int p){return Math.round(p*getResources().getDisplayMetrics().density);}
 private TextView text(String s,int n,int color,boolean bold){TextView x=new TextView(this);x.setText(s);x.setTextSize(n);x.setTextColor(color);if(bold)x.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return x;}
 private GradientDrawable bg(int color,int edge,int rad){GradientDrawable x=new GradientDrawable();x.setColor(color);x.setCornerRadius(dp(rad));if(edge!=0)x.setStroke(dp(1),edge);return x;}
 private Button button(String s,boolean primary){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextSize(14);b.setTextColor(primary?WHITE:BLUE);b.setBackground(bg(primary?BLUE:0xffedf3fc,0,12));b.setPadding(dp(14),0,dp(14),0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(44));lp.setMargins(dp(4),dp(4),dp(4),dp(4));b.setLayoutParams(lp);return b;}
 private void line(LinearLayout l,String s,int color){TextView t=text(s,14,color,false);t.setLineSpacing(dp(3),1);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(9),0,dp(9));l.addView(t,p);}
 private LinearLayout card(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(22),dp(22),dp(22),dp(22));l.setBackground(bg(WHITE,0xffdde6f1,18));return l;}
 private void showPair(boolean disable){if(disable){auto=false;prefs.edit().putBoolean("auto",false).apply();}stop();setFullscreen(false);fullButton.setVisibility(View.GONE);settings=true;reauth.setVisibility(View.GONE);action.setEnabled(false);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);body.removeAllViews();
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);FrameLayout wrap=new FrameLayout(this);wrap.setPadding(dp(16),dp(24),dp(16),dp(24));scroll.addView(wrap);
  LinearLayout box=card();int width=Math.min(getResources().getDisplayMetrics().widthPixels-dp(32),dp(510));FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(width,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);wrap.addView(box,bp);wrap.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->{int w=Math.min(r-l-dp(32),dp(510));if(w>0&&box.getLayoutParams().width!=w){android.view.ViewGroup.LayoutParams q=box.getLayoutParams();q.width=w;box.setLayoutParams(q);}});
  box.addView(text("安全接入",25,INK,true));line(box,"粘贴配对码，或直接导入服务器生成的 TXT 文件。",SUB);
  code=new EditText(this);code.setTextSize(14);code.setTextColor(INK);code.setSingleLine(true);code.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);code.setHint("HR1.…");code.setPadding(dp(12),0,dp(12),0);code.setBackground(bg(0xfff7f9fc,0xffdce5ef,10));box.addView(code,new LinearLayout.LayoutParams(-1,dp(52)));
  Button pair=button("配对并登录",true);pair.setOnClickListener(v->pair());box.addView(pair,new LinearLayout.LayoutParams(-1,dp(48)));
  Button importFile=button("选择 TXT 文件并配对",false);importFile.setOnClickListener(v->choosePairFile());box.addView(importFile,new LinearLayout.LayoutParams(-1,dp(46)));
  Button update=button("检查更新",false);update.setOnClickListener(v->checkUpdate(true));box.addView(update,new LinearLayout.LayoutParams(-1,dp(46)));
  if(prefs.contains("id")){Button resume=button("连接已配对设备",false);resume.setOnClickListener(v->{settings=false;auto=true;prefs.edit().putBoolean("auto",true).apply();waiting();connectSaved();});box.addView(resume,new LinearLayout.LayoutParams(-1,dp(46)));}
  line(box,"● 一次性码 5 分钟有效\n● 每台设备独立密钥，可在服务器撤销\n● 校验 SSH 主机指纹；无公开 Harness 入口",SUB);
  line(box,"仅使用现有 SSH 服务。配对码是临时凭据，请勿转发或截图。",SUB);
  body.addView(scroll);status.setText("未连接 · 配对一次，之后自动登录");
 }
 private void choosePairFile(){if(connecting)return;try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"text/plain","application/octet-stream"});i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);chooserActive=true;startActivityForResult(i,43);}catch(Exception e){chooserActive=false;Toast.makeText(this,"无法打开文件选择器",Toast.LENGTH_SHORT).show();}}
 private void pair(){startPair(code.getText().toString());}
 private void startPair(String raw){if(connecting||!settings)return;final PairCode p;try{p=PairCode.parse(raw.trim(),System.currentTimeMillis()/1000L);}catch(Exception e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();return;}
  code.setText("");connecting=true;status.setText("正在安全配对…");int g=++generation;
  worker.execute(()->{PairSsh t=null;byte[] key=null;try{KeyVault v=new KeyVault(this,p.id);String pub=v.getOrCreatePublic();key=v.readPrivate();
    try{PairSsh.enroll(p,pub);}catch(Exception failure){/* allow recovery if authorization committed but reply was lost; prove by permanent key */}
    t=PairSsh.connect(p.config,p.type,key);
   }catch(Exception e){/* do not log secrets */}finally{p.erase();if(key!=null)Arrays.fill(key,(byte)0);}
   PairSsh result=t;main.post(()->{if(g!=generation||!foreground){if(result!=null)result.close();return;}connecting=false;
    if(result==null){status.setText("配对失败 · 请核对网络或重新生成配对码");return;}
    prefs.edit().putString("id",p.id).putString("host",p.config.host).putString("user",p.config.user).putString("sshPort",""+p.config.sshPort).putString("remotePort",""+p.config.remotePort).putString("pin",p.config.pin).putString("type",p.type).putBoolean("auto",true).apply();
    auto=true;settings=false;retry=0;connecting=true;waiting();CookieManager.getInstance().removeAllCookies(ok->{if(g==generation&&foreground&&auto&&!settings){connecting=false;tunnel=result;activePort=result.localPort();openWeb();}else result.close();});
   });
  });
 }
 private void waiting(){setFullscreen(false);fullButton.setVisibility(View.GONE);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);body.removeAllViews();action.setEnabled(true);reauth.setVisibility(View.GONE);LinearLayout b=new LinearLayout(this);b.setOrientation(LinearLayout.VERTICAL);b.setGravity(Gravity.CENTER);b.setPadding(dp(24),dp(24),dp(24),dp(24));b.addView(text("安全连接中",22,INK,true));line(b,"使用已配对设备密钥，无需再次填码。",SUB);Button r=button("重连",true);r.setOnClickListener(v->{if(!connecting&&tunnel==null){main.removeCallbacks(retryTask);connectSaved();}});b.addView(r);body.addView(b,new FrameLayout.LayoutParams(-1,-1));}
 private ConnectionConfig cfg(){return new ConnectionConfig(prefs.getString("host",""),prefs.getString("user",""),prefs.getString("sshPort","22"),prefs.getString("remotePort","3080"),prefs.getString("pin",""));}
 private void connectSaved(){if(!foreground||!auto||settings||connecting||tunnel!=null)return;connecting=true;int g=++generation;status.setText("自动验证并连接…");main.removeCallbacks(retryTask);
  worker.execute(()->{PairSsh t=null;byte[] key=null;String msg="网络不可达，稍后重试";try{key=new KeyVault(this,prefs.getString("id","")).readPrivate();t=PairSsh.connect(cfg(),prefs.getString("type","ECDSA"),key);}catch(Exception e){String m=e.getMessage()==null?"":e.getMessage();if(m.contains("HostKey")||m.contains("Auth fail")||m.contains("restricted command rejected"))msg="身份验证失败或已撤销，请重新配对";}finally{if(key!=null)Arrays.fill(key,(byte)0);}
   PairSsh result=t;String error=msg;main.post(()->{if(g!=generation||!foreground||settings||!auto){if(result!=null)result.close();return;}connecting=false;if(result==null){waiting();status.setText(error);if(error.contains("身份")){auto=false;prefs.edit().putBoolean("auto",false).apply();}else retry();}else{tunnel=result;activePort=result.localPort();openWeb();}});
  });
 }
 private void retry(){if(!foreground||!auto||settings||connecting||main.hasCallbacks(retryTask))return;main.postDelayed(retryTask,ConnectionConfig.delayMs(retry++));}
 private boolean allowed(String url){return tunnel!=null&&tunnel.connected()&&ConnectionConfig.allowedUrl(url,activePort);}
 private void openWeb(){nextProbe=SystemClock.elapsedRealtime()+RecoveryProbe.INTERVAL_MS;if(web!=null)destroyWeb();body.removeAllViews();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);action.setEnabled(true);reauth.setVisibility(View.VISIBLE);fullButton.setVisibility(View.VISIBLE);web=new WebView(this);
  WebSettings ws=web.getSettings();ws.setJavaScriptEnabled(true);ws.setDomStorageEnabled(true);ws.setAllowFileAccess(false);ws.setAllowContentAccess(false);ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);ws.setSafeBrowsingEnabled(true);ws.setUseWideViewPort(true);ws.setLoadWithOverviewMode(false);
  web.removeJavascriptInterface("searchBoxJavaBridge_");web.removeJavascriptInterface("accessibility");web.removeJavascriptInterface("accessibilityTraversal");CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !allowed(r.getUrl().toString());}
   @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){String u=r.getUrl().toString();if(u.startsWith("data:")||u.startsWith("blob:")||allowed(u))return null;return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",java.util.Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));}
   @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame()&&v==web){setFullscreen(false);status.setText("SSH 已连接 · Harness 网页不可达");recover(v,"服务暂不可达 · 自动重连");}}
   @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse e){if(r.isForMainFrame()&&v==web&&e.getStatusCode()>=400){setFullscreen(false);status.setText("Harness 网页认证/读取失败 · 可重新认证");if(RecoveryProbe.shouldRetry(e.getStatusCode()))recover(v,"服务重启或认证更新 · 自动重连");}}
   @Override public void onPageFinished(WebView v,String u){if(allowed(u)&&!u.contains("?token=")){v.clearHistory();CookieManager.getInstance().flush();}}
  });
  web.setWebChromeClient(new WebChromeClient(){
   @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams params){if(chooser!=null)chooser.onReceiveValue(null);chooser=cb;try{chooserActive=true;startActivityForResult(params.createIntent(),42);return true;}catch(Exception e){chooserActive=false;chooser=null;cb.onReceiveValue(null);return true;}}
   @Override public void onPermissionRequest(PermissionRequest r){r.deny();}
  });
  body.addView(web,new FrameLayout.LayoutParams(-1,-1));status.setText("● 已配对 · SSH 安全连接");setFullscreen(true);web.loadUrl(ConnectionConfig.localUrl(activePort,tunnel.token));if(!prefs.getBoolean("fullscreen_hint",false)){prefs.edit().putBoolean("fullscreen_hint",true).apply();Toast.makeText(this,"全屏模式：返回键打开连接菜单",Toast.LENGTH_LONG).show();}
 }
 private void recover(WebView expected,String message){main.post(()->{if(!foreground||!auto||settings||expected!=web||chooserActive)return;stop();waiting();status.setText(message);retry();});}
 private void probe(){long now=SystemClock.elapsedRealtime();if(probeInFlight||now<nextProbe||chooserActive||connecting||web==null||tunnel==null)return;
  nextProbe=now+RecoveryProbe.INTERVAL_MS;final int g=generation,port=activePort;final WebView expected=web;final String cookie=CookieManager.getInstance().getCookie(ConnectionConfig.localUrl(port,null));probeInFlight=true;
  probeWorker.execute(()->{int result=RecoveryProbe.check(port,cookie);main.post(()->{probeInFlight=false;if(g!=generation||!foreground||!auto||settings||expected!=web)return;if(RecoveryProbe.healthy(result)){retry=0;}else if(RecoveryProbe.shouldRetry(result)){recover(expected,"服务重启或认证更新 · 自动重连");}else if(result>=400){setFullscreen(false);status.setText("Harness 拒绝请求 · 请检查服务配置");}});});
 }
 private void reauth(){if(tunnel==null)return;retry=0;stop();waiting();connectSaved();}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==42){chooserActive=false;if(chooser!=null){chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));chooser=null;}}
  else if(request==43){chooserActive=false;if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();int g=generation;worker.execute(()->{try(InputStream stream=getContentResolver().openInputStream(uri)){String value=PairFile.read(stream);main.post(()->{if(g==generation&&settings){if(foreground)startPair(value);else pendingImport=value;}});}catch(Exception e){main.post(()->Toast.makeText(this,"无法导入配对码 TXT，请重新选择",Toast.LENGTH_LONG).show());}});}}
 private void destroyWeb(){WebView w=web;web=null;if(w!=null){body.removeView(w);w.stopLoading();w.destroy();}}
 private void stop(){generation++;connecting=false;main.removeCallbacks(retryTask);destroyWeb();PairSsh t=tunnel;tunnel=null;activePort=0;if(t!=null)t.close();}
 @Override public void onBackPressed(){if(web!=null&&tunnel!=null){showConnectionMenu();}else if(!settings)showPair(true);else super.onBackPressed();}
 private long installedVersion(){try{return getPackageManager().getPackageInfo(getPackageName(),0).getLongVersionCode();}catch(Exception e){return Long.MAX_VALUE;}}
 private void checkUpdate(boolean manual){
  if(!foreground||isFinishing())return;
  if(checkingUpdate){if(manual){manualUpdateRequested=true;Toast.makeText(this,"正在检查更新",Toast.LENGTH_SHORT).show();}return;}
  long now=System.currentTimeMillis();if(!UpdatePolicy.shouldCheck(now,updatePrefs.getLong("last_check",0),manual))return;
  checkingUpdate=true;manualUpdateRequested=manual;updatePrefs.edit().putLong("last_check",now).apply();
  if(manual)Toast.makeText(this,"正在检查更新",Toast.LENGTH_SHORT).show();
  updateWorker.execute(()->{UpdatePolicy.Info info=null;try{info=UpdateClient.check();}catch(Exception ignored){} UpdatePolicy.Info result=info;main.post(()->{
   checkingUpdate=false;boolean requested=manualUpdateRequested;manualUpdateRequested=false;
   if(isFinishing()||isDestroyed())return;
   if(result==null){if(requested&&foreground)Toast.makeText(this,"暂时无法连接 GitHub，请稍后重试",Toast.LENGTH_LONG).show();return;}
   if(result.newerThan(installedVersion())){if(foreground)presentUpdate(result,requested);else pendingUpdate=result;}
   else if(requested&&foreground)Toast.makeText(this,"当前已是最新版本",Toast.LENGTH_SHORT).show();
  });});
 }
 private void presentUpdate(UpdatePolicy.Info info,boolean manual){
  if(updateDialogOpen||!foreground||!info.newerThan(installedVersion()))return;
  long now=System.currentTimeMillis();if(!UpdatePolicy.shouldPrompt(info.code,updatePrefs.getInt("last_prompt_code",0),now,updatePrefs.getLong("last_prompt_time",0),manual))return;
  updatePrefs.edit().putInt("last_prompt_code",info.code).putLong("last_prompt_time",now).apply();updateDialogOpen=true;
  AlertDialog d=new AlertDialog.Builder(this).setTitle("发现新版 "+info.name).setMessage("版本记录符合固定包名及签名指纹。前往 GitHub 查看说明并下载 APK，由安卓系统核验签名、确认覆盖安装。无需重新配对。").setNegativeButton("稍后",null).setPositiveButton("前往下载",(a,b)->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(info.releaseUrl())));}catch(Exception e){Toast.makeText(this,"无法打开 GitHub 发布页",Toast.LENGTH_SHORT).show();}}).create();
  d.setOnDismissListener(x->updateDialogOpen=false);d.show();
 }
 private void showConnectionMenu(){if(menuOpen)return;menuOpen=true;AlertDialog dialog=new AlertDialog.Builder(this).setTitle("远舵 · 连接菜单").setItems(new String[]{"继续全屏","显示顶部工具栏","重新认证","连接管理","检查更新","退出应用"},(d,which)->{switch(which){case 0:setFullscreen(true);break;case 1:setFullscreen(false);break;case 2:reauth();break;case 3:showPair(true);break;case 4:checkUpdate(true);break;case 5:finish();break;default:break;}}).setNegativeButton("取消",null).create();dialog.setOnDismissListener(d->{menuOpen=false;if(fullscreen)applySystemBars(true);});dialog.show();}

}
