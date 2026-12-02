package com.atothei.drivetalk;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.*;
import android.speech.*;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

public class MainActivity extends Activity {
  static final String SYS = "You are a voice assistant for a delivery driver. Reply in 1-2 short spoken sentences. No markdown.";
  TextView out; EditText keyBox; TextToSpeech tts; SpeechRecognizer sr; AudioManager am; SharedPreferences sp;
  Handler h = new Handler(Looper.getMainLooper());
  boolean busy = false, scoOn = false, triedPhone = false;
  boolean live = false; int misses = 0; Button liveBtn;
  final java.util.concurrent.CopyOnWriteArrayList<String[]> hist = new java.util.concurrent.CopyOnWriteArrayList<>();

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    am = (AudioManager) getSystemService(AUDIO_SERVICE);
    sp = getSharedPreferences("dt", MODE_PRIVATE);
    tts = new TextToSpeech(this, s -> { if (s == TextToSpeech.SUCCESS) { tts.setLanguage(Locale.US); tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() { public void onStart(String id) {} public void onDone(String id) { onSpoken(); } public void onError(String id) { onSpoken(); } }); } });
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL); root.setPadding(40, 80, 40, 40); root.setBackgroundColor(0xFF0B1220);
    keyBox = new EditText(this); keyBox.setHint("Gemini API key"); keyBox.setHintTextColor(0xFF8899AA); keyBox.setTextColor(0xFFFFFFFF);
    keyBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); keyBox.setText(sp.getString("key", ""));
    Button save = new Button(this); save.setText("Save key");
    save.setOnClickListener(v -> { sp.edit().putString("key", keyBox.getText().toString().replaceAll("\\s", "")).apply(); Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show(); });
    Button talk = new Button(this); talk.setText("TAP TO TALK"); talk.setTextSize(30);
    talk.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
    talk.setOnClickListener(v -> tap());
    out = new TextView(this); out.setTextColor(0xFFDDE6F0); out.setTextSize(18);
    ScrollView sv = new ScrollView(this); sv.addView(out); sv.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
    root.addView(keyBox); root.addView(save); liveBtn = new Button(this); liveBtn.setText("LIVE MODE: OFF");
    liveBtn.setOnClickListener(v -> { if (live) { setLive(false); tts.stop(); } else { setLive(true); tap(); } });
    root.addView(talk); root.addView(liveBtn); root.addView(sv);
    setContentView(root);
  }

  void log(String s) { h.post(() -> out.append(s + "\n\n")); }

  void tap() {
    List<String> need = new ArrayList<>();
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.RECORD_AUDIO);
    if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.BLUETOOTH_CONNECT);
    if (!need.isEmpty()) { requestPermissions(need.toArray(new String[0]), 1); return; }
    start();
  }

  @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start();
    else log("Microphone permission is needed.");
  }

  void start() {
    if (busy) return;
    if (sp.getString("key", "").isEmpty()) { say("Add your Gemini key first."); return; }
    busy = true; triedPhone = false;
    boolean hs = routeToHeadset();
    log(hs ? "Mic: headphones" : "Mic: phone");
    h.postDelayed(() -> { beep(); h.postDelayed(this::listen, 350); }, hs ? 900 : 100);
  }

  boolean routeToHeadset() {
    try {
      am.setMode(AudioManager.MODE_IN_COMMUNICATION);
      if (Build.VERSION.SDK_INT >= 31) {
        for (AudioDeviceInfo d : am.getAvailableCommunicationDevices())
          if (d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) { scoOn = am.setCommunicationDevice(d); return scoOn; }
        am.setMode(AudioManager.MODE_NORMAL); return false;
      }
      am.startBluetoothSco(); am.setBluetoothScoOn(true); scoOn = am.isBluetoothScoAvailableOffCall(); return scoOn;
    } catch (Exception e) { return false; }
  }

  void releaseRoute() {
    try {
      if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice();
      else { am.stopBluetoothSco(); am.setBluetoothScoOn(false); }
      am.setMode(AudioManager.MODE_NORMAL);
    } catch (Exception e) {}
    scoOn = false;
  }

  void beep() { try { new ToneGenerator(AudioManager.STREAM_MUSIC, 80).startTone(ToneGenerator.TONE_PROP_BEEP, 150); } catch (Exception e) {} }

  void listen() {
    if (!SpeechRecognizer.isRecognitionAvailable(this)) { releaseRoute(); busy = false; setLive(false); say("Speech recognition is not available."); return; }
    if (sr != null) sr.destroy();
    sr = SpeechRecognizer.createSpeechRecognizer(this);
    sr.setRecognitionListener(new RecognitionListener() {
      public void onReadyForSpeech(Bundle p) { log("Listening..."); }
      public void onBeginningOfSpeech() {}
      public void onRmsChanged(float v) {}
      public void onBufferReceived(byte[] b) {}
      public void onEndOfSpeech() {}
      public void onPartialResults(Bundle b) {}
      public void onEvent(int t, Bundle b) {}
      public void onError(int e) {
        if (scoOn && !triedPhone) { triedPhone = true; releaseRoute(); log("Headphone mic failed, using phone."); h.postDelayed(MainActivity.this::listen, 300); }
        else { releaseRoute(); busy = false; if (live) { if (++misses >= 3) { setLive(false); say("Live mode off."); } else h.postDelayed(MainActivity.this::start, 500); } else say("I did not catch that."); }
      }
      public void onResults(Bundle b) {
        releaseRoute(); busy = false;
        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (r == null || r.isEmpty()) { say("I did not catch that."); return; }
        misses = 0; log("You: " + r.get(0)); handle(r.get(0));
      }
    });
    Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
    i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
    i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L);
    i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L);
    sr.startListening(i);
  }

  void handle(String q) {
    if (live && q.toLowerCase(Locale.US).trim().matches("(stop listening|end conversation|stop live mode|turn off live mode|goodbye|good bye|that.?s all)")) { setLive(false); say("Okay, live mode off."); return; }
    Matcher m = Pattern.compile("^(get )?(directions to|navigate to|take me to|drive to) (.+)$").matcher(q.toLowerCase(Locale.US).trim());
    if (m.find()) {
      String d = m.group(3); say("Navigating to " + d);
      h.postDelayed(() -> {
        try {
          Intent n = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(d)));
          n.setPackage("com.google.android.apps.maps"); startActivity(n);
        } catch (Exception e) {
          try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(d)))); } catch (Exception e2) { log("Maps not found."); }
        }
      }, 1800);
      return;
    }
    String low = q.toLowerCase(Locale.US).trim();
    if (low.matches("(pause|stop)( the)?( music| song)?")) { media(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE); say("Paused"); return; }
    if (low.matches("(resume|play)( the)?( music| song)?")) { media(android.view.KeyEvent.KEYCODE_MEDIA_PLAY); say("Playing"); return; }
    if (low.matches("(next|skip)( the)?( song| track)?")) { media(android.view.KeyEvent.KEYCODE_MEDIA_NEXT); say("Next"); return; }
    if (low.matches("(previous|go back|last)( song| track)?")) { media(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS); say("Previous"); return; }
    Matcher pm = Pattern.compile("^(please )?(play|put on) (.+?)( on (youtube )?music)?$").matcher(low);
    if (pm.find()) { String song = pm.group(3); say("Playing " + song); h.postDelayed(() -> playMusic(song), 1800); return; }
    new Thread(() -> { String r = gemini(q); h.post(() -> say(r)); }).start();
  }

  void media(int k) {
    am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, k));
    am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, k));
  }

  void playMusic(String song) {
    String pkg = "com.google.android.apps.youtube.music";
    try {
      Intent i = new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
      i.setPackage(pkg);
      i.putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*");
      i.putExtra(android.app.SearchManager.QUERY, song);
      i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      startActivity(i);
    } catch (Exception e) {
      try {
        Intent w = new Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(song)));
        w.setPackage(pkg); w.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(w);
      } catch (Exception e2) { log("YouTube Music is not installed."); }
    }
  }

  void onSpoken() { h.post(() -> { if (live && !busy && !sp.getString("key", "").isEmpty()) h.postDelayed(this::start, 500); }); }

  void setLive(boolean on) {
    live = on; misses = 0; hist.clear();
    h.post(() -> {
      liveBtn.setText(on ? "LIVE MODE: ON (tap to stop)" : "LIVE MODE: OFF");
      if (on) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
      else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    });
    if (!on) { try { if (sr != null) sr.cancel(); } catch (Exception e) {} releaseRoute(); busy = false; }
  }

  @Override protected void onStop() { super.onStop(); if (live) setLive(false); }

  void say(String t) { log("AI: " + t); tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "dt"); }

  String gemini(String q) {
    String key = sp.getString("key", "");
    String[] ms = {"gemini-2.5-flash", "gemini-2.5-flash", "gemini-2.5-flash-lite"};
    for (String m : ms) {
      try {
        JSONObject b = new JSONObject();
        b.put("system_instruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", SYS))));
        JSONArray cs = new JSONArray();
        for (String[] t : hist) cs.put(new JSONObject().put("role", t[0]).put("parts", new JSONArray().put(new JSONObject().put("text", t[1]))));
        cs.put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", q))));
        b.put("contents", cs);
        b.put("generationConfig", new JSONObject().put("thinkingConfig", new JSONObject().put("thinkingBudget", 0)));
        HttpURLConnection c = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models/" + m + ":generateContent?key=" + key).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(20000); c.setRequestMethod("POST");
        c.setRequestProperty("Content-Type", "application/json"); c.setDoOutput(true);
        c.getOutputStream().write(b.toString().getBytes("UTF-8"));
        int code = c.getResponseCode();
        BufferedReader r = new BufferedReader(new InputStreamReader(code < 400 ? c.getInputStream() : c.getErrorStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder(); String ln; while ((ln = r.readLine()) != null) sb.append(ln);
        if (code == 503 || code == 429) { Thread.sleep(1500); continue; }
        if (code == 400 || code == 403) return "Your Gemini key was rejected.";
        if (code >= 400) return "Google returned error " + code;
        String ans = new JSONObject(sb.toString()).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
        hist.add(new String[]{"user", q}); hist.add(new String[]{"model", ans}); while (hist.size() > 12) hist.remove(0);
        return ans;
      } catch (Exception e) {}
    }
    return "Sorry, I could not get an answer.";
  }
}
