package com.mido.stardive
import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.speech.*
import android.text.InputType
import android.view.*
import android.widget.*
import java.util.Locale

fun bg(color:Int,radius:Float=36f,stroke:Int=0):GradientDrawable{val d=GradientDrawable();d.cornerRadius=radius;d.setColor(color);if(stroke!=0)d.setStroke(2,stroke);return d}
fun isWake(s:String)=s.contains("ستار")||s.lowercase().contains("star")||s.contains("سطـار")
fun stripWake(s:String)=s.replace("يا ستار","").replace("ستار","").trim(' ','،',',')

class MainActivity:Activity(){
 private lateinit var orb:OrbView; private lateinit var status:TextView; private lateinit var heard:TextView; private lateinit var permText:TextView
 private var recognizer:SpeechRecognizer?=null; private var permStep=0
 private val steps=listOf(
  "1/4 الميكروفون: باش يسمعك ستار كي تهدر معاه.",
  "2/4 الظهور فوق التطبيقات: باش تبان نافذة صغيرة من الفوق فيها واش سمع وواش راه يدير، وتضغط عليها باش تحبسو.",
  "3/4 إمكانية الوصول: باش يقرأ الشاشة ويضغط ويكتب ويمرر في التطبيقات الأخرى. فعّل «ستار - Mido Stardive».",
  "4/4 الإشعارات: باش تبقى خدمة النداء خدامة وتبان في الإشعارات.")
 override fun onCreate(b:Bundle?){super.onCreate(b);Speaker.init(this);window.decorView.layoutDirection=View.LAYOUT_DIRECTION_RTL
  val root=FrameLayout(this);val grad=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(Color.rgb(5,11,24),Color.rgb(3,37,65),Color.rgb(5,11,24)));root.background=grad
  val scroll=ScrollView(this);val col=LinearLayout(this);col.orientation=LinearLayout.VERTICAL;col.setPadding(48,64,48,64);col.layoutDirection=View.LAYOUT_DIRECTION_RTL;scroll.addView(col);root.addView(scroll)
  fun tv(s:String,size:Float,color:Int=Color.WHITE,bold:Boolean=false):TextView{val v=TextView(this);v.text=s;v.textSize=size;v.setTextColor(color);v.gravity=Gravity.CENTER;if(bold)v.typeface=android.graphics.Typeface.DEFAULT_BOLD;v.setPadding(12,10,12,10);col.addView(v);return v}
  fun btn(s:String,primary:Boolean=false,click:()->Unit):Button{val v=Button(this);v.text=s;v.textSize=17f;v.setTextColor(if(primary)Color.rgb(3,25,52) else Color.WHITE);v.background=bg(if(primary)Color.rgb(56,189,248) else Color.rgb(10,42,74),40f,Color.rgb(56,189,248));v.setOnClickListener{click()};val lp=LinearLayout.LayoutParams(-1,130);lp.setMargins(0,14,0,14);col.addView(v,lp);return v}
  fun field(hint:String,password:Boolean=false):EditText{val v=EditText(this);v.hint=hint;v.setHintTextColor(Color.rgb(148,197,255));v.setTextColor(Color.WHITE);v.textSize=16f;v.background=bg(Color.rgb(8,30,56),32f,Color.rgb(30,110,170));v.setPadding(36,28,36,28);if(password)v.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD;val lp=LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,14,0,14);col.addView(v,lp);return v}
  tv("✦  ستار",42f,Color.rgb(186,230,253),true);tv("MIDO STARDIVE",15f,Color.rgb(125,211,252),true)
  tv("عيّطلو باسمو: «يا ستار» — يسمعك ويسقسيك واش تحب يدير، ويجاوبك بصوتو.",17f,Color.rgb(224,242,254))
  orb=OrbView(this);val olp=LinearLayout.LayoutParams(720,720);olp.gravity=Gravity.CENTER_HORIZONTAL;col.addView(orb,olp)
  orb.setOnClickListener{if(Agent.running)Agent.stop("توقفت كيما طلبت.") else listen()}
  status=tv("اضغط ابدأ التشغيل، عطيه الصلاحيات، حط المفتاح… وبرك.",18f,Color.WHITE,true)
  heard=tv("",15f,Color.rgb(186,230,253))
  btn("▶  ابدأ التشغيل",true){startAll()}
  btn("🎙  تحدث مع ستار"){listen()}
  btn("⏹  حبّس المهمة"){Agent.stop("توقفت كيما طلبت.")}
  val task=field("اكتب مهمة… مثال: افتح يوتيوب وابحث على أغنية")
  btn("نفّذ المهمة المكتوبة"){if(task.text.isNotBlank()){heard.text="سمعتك/قريتك: "+task.text;Agent.start(this,task.text.toString())}}
  tv("مفتاح Gemini المجاني تاعك",20f,Color.rgb(186,230,253),true)
  tv("المفتاح يتحط هنا برك ويتخزن مشفر غير في تلفونك، ما يتبعث لحتى بلاصة غير Google Gemini.",14f,Color.rgb(203,225,255))
  val keyField=field(if(Store.apiKey(this).isEmpty())"الصق مفتاح Gemini هنا" else "المفتاح محفوظ ✓ الصق واحد جديد باش تبدلو",true)
  btn("احفظ المفتاح"){if(keyField.text.isNotBlank()){Store.saveKey(this,keyField.text.toString());keyField.setText("");status.text="تحفظ المفتاح في تلفونك ✓";Speaker.speak("تحفظ المفتاح. دروك اضغط ابدأ التشغيل.")}}
  btn("جيب مفتاح مجاني من Google AI Studio"){startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://aistudio.google.com/apikey")))}
  tv("الصلاحيات — وحدة بوحدة",20f,Color.rgb(186,230,253),true)
  permText=tv(steps[0],16f,Color.rgb(224,242,254))
  btn("عطي هذي الصلاحية"){grantStep()}
  btn("الصلاحية اللي بعدها"){permStep=(permStep+1)%steps.size;permText.text=steps[permStep]}
  tv("حدود أندرويد بصراحة",20f,Color.rgb(186,230,253),true)
  tv("• النداء بـ«يا ستار» يخدم غير كي تكون خدمة ستار خدامة (بعد ما تضغط ابدأ التشغيل وتبان في الإشعارات). إذا سكرت التطبيق ولا أندرويد قتل الخدمة باش يوفر البطارية، ما يسمعكش حتى تعاود تشغلو.\n• التعرف على الصوت والصوت اللي يجاوب بيه يجو من خدمات Google في تلفونك، والجودة تتبدل حسب الجهاز واللغة.\n• ستار يقرأ غير النص والعناصر اللي التطبيقات تبينها لإمكانية الوصول؛ بعض التطبيقات والألعاب والصور ما تتقراش.\n• ما يقدرش يتجاوز قفل الشاشة، كلمات السر، البصمة، ولا تأكيد الدفع — هذو لازم تديرهم بنفسك.\n• Gemini يحتاج انترنت ومفتاحك المجاني عندو حدود استعمال من Google.\n• تقدر تهدر معاه وهو يخدم، وتضغط على الكرة ولا النافذة الصغيرة باش تحبسو في أي وقت.",14f,Color.rgb(203,225,255)).gravity=Gravity.START
  tv("MIDO STUDIO 🇩🇿",14f,Color.rgb(125,211,252),true)
  Agent.listener={msg,st->runOnUiThread{status.text=msg;orb.state=st}}
  Speaker.onState={speaking->runOnUiThread{if(speaking)orb.state=OrbState.SPEAKING else if(!Agent.running)orb.state=OrbState.IDLE}}
  setContentView(root)
  val splash=FrameLayout(this);splash.background=bg(Color.rgb(5,11,24),0f);val logo=TextView(this);logo.text="MIDO";logo.textSize=64f;logo.setTextColor(Color.rgb(125,211,252));logo.typeface=android.graphics.Typeface.DEFAULT_BOLD;logo.gravity=Gravity.CENTER;splash.addView(logo,FrameLayout.LayoutParams(-1,-1));root.addView(splash,FrameLayout.LayoutParams(-1,-1))
  val hide={root.removeView(splash)};splash.setOnClickListener{hide()};Handler(Looper.getMainLooper()).postDelayed(hide,2000)
  if(!Store.flag(this,"onboarded")){status.text="مرحبا بيك. نمشيو بالصلاحيات وحدة بوحدة من لتحت، حط المفتاح، ومن بعد اضغط ابدأ التشغيل.";Store.setFlag(this,"onboarded",true)}
 }
 private fun grantStep(){when(permStep){
  0->requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),1)
  1->startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+packageName)))
  2->startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
  3->if(Build.VERSION.SDK_INT>=33)requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),2) else {permText.text="الإشعارات مفعلة في هذا الجهاز."}
 }}
 private fun startAll(){
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){permStep=0;permText.text=steps[0];requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),1);return}
  if(!Settings.canDrawOverlays(this)){permStep=1;permText.text=steps[1];grantStep();return}
  if(DiveAccessibilityService.instance==null){permStep=2;permText.text=steps[2];status.text="فعّل ستار في إمكانية الوصول، ومن بعد ارجع واضغط ابدأ التشغيل.";grantStep();return}
  if(Store.apiKey(this).isEmpty()){status.text="حط مفتاح Gemini المجاني تاعك لتحت، احفظو، ومن بعد ابدأ.";Speaker.speak("حط المفتاح تاعك أولا.");return}
  val i=Intent(this,WakeService::class.java);if(Build.VERSION.SDK_INT>=26)startForegroundService(i) else startService(i)
  status.text="ستار خدام ويسمع في «يا ستار».";Speaker.speak("أنا ستار، راني نسمع فيك. واش تحب ندير؟");Handler(Looper.getMainLooper()).postDelayed({listen()},1800)
 }
 fun listen(){
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),1);return}
  if(!SpeechRecognizer.isRecognitionAvailable(this)){status.text="التعرف على الصوت غير متوفر في هذا الجهاز.";return}
  recognizer?.destroy();val sr=SpeechRecognizer.createSpeechRecognizer(this);recognizer=sr;orb.state=OrbState.LISTENING;status.text="نسمع فيك… اهدر"
  sr.setRecognitionListener(object:RecognitionListener{
   override fun onResults(r:Bundle?){val s=r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?:"";handleSpeech(s)}
   override fun onPartialResults(r:Bundle?){val s=r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?:"";if(s.isNotEmpty()){heard.text="نسمع: "+s;orb.amp=0.7f}}
   override fun onError(e:Int){orb.state=OrbState.IDLE;orb.amp=0f;status.text="ما سمعتكش مليح، عاود اضغط على الكرة واهدر."}
   override fun onReadyForSpeech(p:Bundle?){};override fun onBeginningOfSpeech(){};override fun onRmsChanged(v:Float){orb.amp=(v/12f).coerceIn(0f,1f)}
   override fun onBufferReceived(b:ByteArray?){};override fun onEndOfSpeech(){orb.amp=0f};override fun onEvent(t:Int,p:Bundle?){}
  })
  val i=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ar-DZ");i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);sr.startListening(i)
 }
 private fun handleSpeech(s:String){orb.amp=0f;if(s.isBlank())return;heard.text="سمعتك: "+s
  if(s.contains("حبس")||s.contains("وقف")||s.contains("توقف")){Agent.stop("توقفت كيما طلبت.");return}
  val cmd=if(isWake(s))stripWake(s) else s
  if(cmd.isBlank()){status.text="نعم، راني هنا. واش تحب ندير؟";Speaker.speak("نعم، راني هنا. واش تحب ندير؟");Handler(Looper.getMainLooper()).postDelayed({listen()},1600);return}
  Agent.start(this,cmd)
 }
 override fun onResume(){super.onResume();if(::status.isInitialized&&DiveAccessibilityService.instance!=null&&Store.apiKey(this).isNotEmpty()&&!Agent.running)status.text="كلش واجد. اضغط ابدأ التشغيل وعيّط: يا ستار."}
 override fun onDestroy(){recognizer?.destroy();super.onDestroy()}
}

class WakeService:Service(){
 private var sr:SpeechRecognizer?=null; private var awaitingCommand=false; private val handler=Handler(Looper.getMainLooper()); private var alive=true
 override fun onBind(i:Intent?)=null
 override fun onCreate(){super.onCreate();Speaker.init(this)
  val nm=getSystemService(NotificationManager::class.java);nm.createNotificationChannel(NotificationChannel("wake","ستار يسمع",NotificationManager.IMPORTANCE_LOW))
  val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
  val n=Notification.Builder(this,"wake").setContentTitle("✦ ستار خدام").setContentText("عيّط «يا ستار» باش يبدا يسمعك").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentIntent(open).setOngoing(true).build()
  if(Build.VERSION.SDK_INT>=29)startForeground(7,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(7,n)
  listenLoop()
 }
 override fun onStartCommand(i:Intent?,f:Int,id:Int)=START_STICKY
 private fun listenLoop(){if(!alive)return;handler.post{
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED||!SpeechRecognizer.isRecognitionAvailable(this)){handler.postDelayed({listenLoop()},3000);return@post}
  sr?.destroy();val r=SpeechRecognizer.createSpeechRecognizer(this);sr=r
  r.setRecognitionListener(object:RecognitionListener{
   override fun onResults(b:Bundle?){val s=b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?:"";onHeard(s);schedule()}
   override fun onError(e:Int){schedule()}
   override fun onReadyForSpeech(p:Bundle?){};override fun onBeginningOfSpeech(){};override fun onRmsChanged(v:Float){}
   override fun onBufferReceived(x:ByteArray?){};override fun onEndOfSpeech(){};override fun onPartialResults(b:Bundle?){};override fun onEvent(t:Int,p:Bundle?){}
  })
  val i=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ar-DZ");i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,1800L)
  try{r.startListening(i)}catch(e:Exception){schedule()}
 }}
 private fun schedule(){if(alive)handler.postDelayed({listenLoop()},700)}
 private fun onHeard(s:String){if(s.isBlank())return
  if(s.contains("حبس")||s.contains("وقف")){Agent.stop("توقفت كيما طلبت.");awaitingCommand=false;return}
  if(Agent.running){Agent.addNote(s);Overlay.show(this,"سمعتك وانت تخدم: "+s);return}
  if(awaitingCommand){awaitingCommand=false;Overlay.show(this,"سمعتك: "+s);Agent.start(this,s);return}
  if(isWake(s)){val cmd=stripWake(s);if(cmd.isBlank()){awaitingCommand=true;Overlay.show(this,"نعم، راني هنا. واش تحب ندير؟");Speaker.speak("نعم، راني هنا. واش تحب ندير؟")}else{Overlay.show(this,"سمعتك: "+cmd);Agent.start(this,cmd)}}
 }
 override fun onDestroy(){alive=false;sr?.destroy();super.onDestroy()}
}
