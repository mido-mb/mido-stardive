package com.mido.stardive
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.*
import android.graphics.*
import android.os.*
import android.provider.Settings
import android.security.keystore.*
import android.speech.tts.*
import android.util.Base64
import android.view.*
import android.view.accessibility.*
import android.widget.TextView
import org.json.*
import java.net.*
import java.security.KeyStore
import java.util.Locale
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

object Store {
 private fun prefs(c:Context)=c.getSharedPreferences("stardive",Context.MODE_PRIVATE)
 private fun key():SecretKey{val ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);(ks.getEntry("stardive_key",null) as? KeyStore.SecretKeyEntry)?.let{return it.secretKey};val g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");g.init(KeyGenParameterSpec.Builder("stardive_key",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());return g.generateKey()}
 fun saveKey(c:Context,v:String){try{val ci=Cipher.getInstance("AES/GCM/NoPadding");ci.init(Cipher.ENCRYPT_MODE,key());val out=ci.iv+ci.doFinal(v.trim().toByteArray());prefs(c).edit().putString("gemini",Base64.encodeToString(out,Base64.NO_WRAP)).apply()}catch(e:Exception){}}
 fun apiKey(c:Context):String{try{val s=prefs(c).getString("gemini","")?:"";if(s.isEmpty())return "";val raw=Base64.decode(s,Base64.NO_WRAP);val ci=Cipher.getInstance("AES/GCM/NoPadding");ci.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,raw.copyOfRange(0,12)));return String(ci.doFinal(raw.copyOfRange(12,raw.size)))}catch(e:Exception){return ""}}
 fun flag(c:Context,k:String)=prefs(c).getBoolean(k,false)
 fun setFlag(c:Context,k:String,v:Boolean){prefs(c).edit().putBoolean(k,v).apply()}
}

object Speaker {
 private var tts:TextToSpeech?=null; private var ready=false; var onState:((Boolean)->Unit)?=null
 fun init(c:Context){if(tts!=null)return;tts=TextToSpeech(c.applicationContext){st->ready=st==TextToSpeech.SUCCESS;if(ready){tts?.language=Locale("ar","DZ");tts?.setSpeechRate(1.0f)}}
  tts?.setOnUtteranceProgressListener(object:UtteranceProgressListener(){override fun onStart(id:String?){onState?.invoke(true)};override fun onDone(id:String?){onState?.invoke(false)};override fun onError(id:String?){onState?.invoke(false)}})}
 fun speak(text:String){if(text.isBlank())return;val b=Bundle();tts?.speak(text,TextToSpeech.QUEUE_FLUSH,b,"stardive")}
 fun stop(){tts?.stop();onState?.invoke(false)}
}

enum class OrbState{IDLE,LISTENING,THINKING,SPEAKING,WORKING}
class OrbView(c:Context):View(c){
 var state=OrbState.IDLE; var amp=0f; private var t=0f
 private val p=Paint(Paint.ANTI_ALIAS_FLAG)
 override fun onDraw(cv:Canvas){super.onDraw(cv);t+=0.045f;val cx=width/2f;val cy=height/2f;val base=minOf(width,height)*0.30f
  val speed=when(state){OrbState.LISTENING->2.2f;OrbState.THINKING->3.2f;OrbState.SPEAKING->2.6f;OrbState.WORKING->1.8f;else->1f}
  val pulse=1f+0.07f*Math.sin((t*speed).toDouble()).toFloat()+amp*0.18f
  for(i in 4 downTo 1){p.style=Paint.Style.STROKE;p.strokeWidth=3f+i;p.color=Color.argb(28+18*i,56,189,248);cv.drawCircle(cx,cy,base*pulse+i*base*0.16f+8f*Math.sin((t*speed+i).toDouble()).toFloat(),p)}
  val grad=RadialGradient(cx-base*0.35f,cy-base*0.4f,base*1.5f,intArrayOf(Color.rgb(224,242,254),Color.rgb(56,189,248),Color.rgb(2,64,120)),floatArrayOf(0f,0.45f,1f),Shader.TileMode.CLAMP)
  p.style=Paint.Style.FILL;p.shader=grad;cv.drawCircle(cx,cy,base*pulse,p);p.shader=null
  for(i in 0..11){val a=t*speed*0.7f+i*Math.PI/6;val r=base*pulse*(0.72f+0.12f*Math.sin((t*3+i).toDouble()).toFloat());p.color=Color.argb(150,255,255,255);cv.drawCircle(cx+(r*Math.cos(a)).toFloat(),cy+(r*Math.sin(a)).toFloat(),4f+amp*5f,p)}
  p.color=Color.argb(220,255,255,255);cv.drawCircle(cx-base*0.34f,cy-base*0.38f,base*0.13f,p)
  postInvalidateDelayed(33)}
}

object Overlay {
 private var view:TextView?=null; private var wm:WindowManager?=null
 fun show(c:Context,text:String){if(!Settings.canDrawOverlays(c))return;val h=Handler(Looper.getMainLooper());h.post{
  if(view==null){wm=c.getSystemService(Context.WINDOW_SERVICE) as WindowManager;val tv=TextView(c);tv.setTextColor(Color.WHITE);tv.textSize=15f;tv.layoutDirection=View.LAYOUT_DIRECTION_RTL;tv.setPadding(36,22,36,22);val bg=android.graphics.drawable.GradientDrawable();bg.cornerRadius=48f;bg.setColor(Color.argb(225,3,25,52));bg.setStroke(2,Color.rgb(56,189,248));tv.background=bg;tv.setOnClickListener{Agent.stop("توقفت كيما طلبت.")};view=tv
   val lp=WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);lp.gravity=Gravity.TOP;lp.y=70;lp.x=24;try{wm?.addView(tv,lp)}catch(e:Exception){}}
  view?.text="✦ ستار: "+text+"  (اضغط هنا باش تحبس)"}}
 fun hide(){Handler(Looper.getMainLooper()).post{try{view?.let{wm?.removeView(it)}}catch(e:Exception){};view=null}}
}

class DiveAccessibilityService:AccessibilityService(){
 companion object{var instance:DiveAccessibilityService?=null}
 override fun onServiceConnected(){instance=this}
 override fun onDestroy(){if(instance==this)instance=null;super.onDestroy()}
 override fun onInterrupt(){}
 override fun onAccessibilityEvent(e:AccessibilityEvent?){}
 fun screenText():String{val root=rootInActiveWindow?:return "الشاشة غير متاحة";val out=StringBuilder();var n=0
  fun walk(node:AccessibilityNodeInfo?,d:Int){if(node==null||n>140||d>14)return;val txt=(node.text?.toString()?:"").trim();val desc=(node.contentDescription?.toString()?:"").trim();val label=if(txt.isNotEmpty())txt else desc
   if(label.isNotEmpty()||node.isClickable||node.isEditable){val r=Rect();node.getBoundsInScreen(r);out.append("[").append(r.centerX()).append(",").append(r.centerY()).append("] ").append(label.take(120));if(node.isClickable)out.append(" (قابل للضغط)");if(node.isEditable)out.append(" (حقل كتابة)");out.append("\n");n++}
   for(i in 0 until node.childCount)walk(node.getChild(i),d+1)}
  walk(root,0);return if(out.isEmpty())"لا يوجد نص ظاهر" else out.toString()}
 fun tap(x:Int,y:Int){val path=Path();path.moveTo(x.toFloat(),y.toFloat());dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path,0,90)).build(),null,null)}
 fun swipe(x1:Int,y1:Int,x2:Int,y2:Int){val path=Path();path.moveTo(x1.toFloat(),y1.toFloat());path.lineTo(x2.toFloat(),y2.toFloat());dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path,0,420)).build(),null,null)}
 fun typeText(text:String):Boolean{val root=rootInActiveWindow?:return false;var target:AccessibilityNodeInfo?=null
  fun find(node:AccessibilityNodeInfo?){if(node==null||target!=null)return;if(node.isEditable&&(node.isFocused||target==null)){target=node;if(node.isFocused)return};for(i in 0 until node.childCount)find(node.getChild(i))}
  find(root);val node=target?:return false;node.performAction(AccessibilityNodeInfo.ACTION_FOCUS);val b=Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text);return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b)}
 fun global(action:Int){performGlobalAction(action)}
}

object Agent {
 @Volatile var running=false; @Volatile private var stopped=false; @Volatile private var note=""
 var listener:((String,OrbState)->Unit)?=null
 fun addNote(s:String){note=s}
 fun stop(msg:String){stopped=true;running=false;Speaker.stop();Overlay.hide();listener?.invoke(msg,OrbState.IDLE);if(msg.isNotEmpty())Speaker.speak(msg)}
 fun start(c:Context,task:String){
  if(running){addNote(task);listener?.invoke("سمعتك، نكمل ونراعي: "+task,OrbState.WORKING);Speaker.speak("سمعتك، نراعيها ونكمل.");return}
  val key=Store.apiKey(c);if(key.isEmpty()){val m="حط مفتاح Gemini المجاني تاعك في التطبيق أولا، ومن بعد اضغط ابدأ.";listener?.invoke(m,OrbState.IDLE);Speaker.speak(m);return}
  running=true;stopped=false;note=""
  Thread{
   try{var history="";var step=0
    Overlay.show(c,"سمعتك: "+task)
    while(running&&!stopped&&step<20){step++
     val screen=DiveAccessibilityService.instance?.screenText()?:"خدمة إمكانية الوصول غير مفعلة، لا أستطيع قراءة الشاشة أو الضغط في التطبيقات الأخرى."
     val userNote=note;note=""
     listener?.invoke("نفكر في الخطوة "+step+"…",OrbState.THINKING);Overlay.show(c,"سمعتك: "+task+"\nنفكر في الخطوة "+step+"…")
     val prompt="أنت ستار، مساعد أندرويد يتكلم بالدارجة الجزائرية العربية. المهمة: "+task+"\nملاحظة جديدة من المستخدم أثناء العمل: "+userNote+"\nما فعلته سابقا: "+history+"\nعناصر الشاشة الحالية بصيغة [x,y] نص:\n"+screen+"\nأجب JSON فقط بدون شرح: {\"action\":\"done|open|tap|type|swipe|scroll|back|home|wait|ask\",\"say\":\"جملة قصيرة بالدارجة تقولها بصوتك\",\"x\":0,\"y\":0,\"x2\":0,\"y2\":0,\"text\":\"نص الكتابة أو اسم التطبيق\"} . اختر خطوة واحدة فقط. إذا انتهت المهمة أو كانت مجرد محادثة استعمل done ورد في say. لا تدعي تنفيذ شيء لم يظهر في الشاشة. لا تتجاوز كلمات السر أو الدفع أو قفل الهاتف؛ استعمل ask."
     val reply=gemini(key,prompt);if(stopped)break
     val obj=JSONObject(reply.substring(reply.indexOf('{'),reply.lastIndexOf('}')+1))
     val action=obj.optString("action","done");val say=obj.optString("say","");val text=obj.optString("text","")
     if(say.isNotEmpty()){listener?.invoke(say,OrbState.SPEAKING);Overlay.show(c,say);Speaker.speak(say)}
     history+=step.toString()+":"+action+" "+text+"; "
     when(action){
      "done","ask"->{break}
      "open"->{if(!openApp(c,text)){Speaker.speak("ما لقيتش التطبيق "+text);break}}
      "tap"->DiveAccessibilityService.instance?.tap(obj.optInt("x"),obj.optInt("y"))
      "type"->{if(DiveAccessibilityService.instance?.typeText(text)!=true)Speaker.speak("ما لقيتش حقل كتابة في الشاشة.")}
      "swipe"->DiveAccessibilityService.instance?.swipe(obj.optInt("x"),obj.optInt("y"),obj.optInt("x2"),obj.optInt("y2"))
      "scroll"->{val d=c.resources.displayMetrics;DiveAccessibilityService.instance?.swipe(d.widthPixels/2,d.heightPixels*3/4,d.widthPixels/2,d.heightPixels/4)}
      "back"->DiveAccessibilityService.instance?.global(AccessibilityService.GLOBAL_ACTION_BACK)
      "home"->DiveAccessibilityService.instance?.global(AccessibilityService.GLOBAL_ACTION_HOME)
      "wait"->Thread.sleep(1500)
     }
     Thread.sleep(1400)
    }
    if(!stopped){listener?.invoke("كملت. واش تحب ندير دروك؟",OrbState.IDLE);Overlay.show(c,"كملت. واش تحب ندير دروك؟");Handler(Looper.getMainLooper()).postDelayed({if(!running)Overlay.hide()},4000)}
   }catch(e:Exception){if(!stopped){val m="صرا مشكل: "+(e.message?:"غير معروف")+". تأكد من المفتاح والانترنت.";listener?.invoke(m,OrbState.IDLE);Overlay.show(c,m);Speaker.speak(m)}}
   running=false
  }.start()
 }
 private fun openApp(c:Context,name:String):Boolean{val pm=c.packageManager;val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);val apps=pm.queryIntentActivities(intent,0)
  val hit=apps.firstOrNull{it.loadLabel(pm).toString().contains(name,true)||name.contains(it.loadLabel(pm).toString(),true)}?:return false
  val launch=pm.getLaunchIntentForPackage(hit.activityInfo.packageName)?:return false;launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);c.startActivity(launch);return true}
 private fun gemini(key:String,prompt:String):String{
  val url=URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent")
  val conn=url.openConnection() as HttpURLConnection;conn.requestMethod="POST";conn.connectTimeout=30000;conn.readTimeout=60000;conn.doOutput=true
  conn.setRequestProperty("Content-Type","application/json");conn.setRequestProperty("x-goog-api-key",key)
  val body=JSONObject().put("contents",JSONArray().put(JSONObject().put("parts",JSONArray().put(JSONObject().put("text",prompt))))).put("generationConfig",JSONObject().put("temperature",0.2).put("responseMimeType","application/json"))
  conn.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}
  val stream=if(conn.responseCode in 200..299)conn.inputStream else conn.errorStream
  val raw=stream.bufferedReader().readText();if(conn.responseCode !in 200..299)throw Exception("Gemini "+conn.responseCode)
  return JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
 }
}
