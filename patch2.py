import os
j=os.path.expanduser('~/drivetalk/app/src/main/java/com/atothei/drivetalk/MainActivity.java')
s=open(j).read()
if 'setLive' in s: print('ALREADY PATCHED'); raise SystemExit
R=[]
R.append(('boolean busy = false, scoOn = false, triedPhone = false;','''boolean busy = false, scoOn = false, triedPhone = false;
  boolean live = false; int misses = 0; Button liveBtn;
  final java.util.concurrent.CopyOnWriteArrayList<String[]> hist = new java.util.concurrent.CopyOnWriteArrayList<>();'''))
R.append(('if (s == TextToSpeech.SUCCESS) tts.setLanguage(Locale.US); });','''if (s == TextToSpeech.SUCCESS) { tts.setLanguage(Locale.US); tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() { public void onStart(String id) {} public void onDone(String id) { onSpoken(); } public void onError(String id) { onSpoken(); } }); } });'''))
R.append(('root.addView(talk);','''liveBtn = new Button(this); liveBtn.setText("LIVE MODE: OFF");
    liveBtn.setOnClickListener(v -> { if (live) { setLive(false); tts.stop(); } else { setLive(true); tap(); } });
    root.addView(talk); root.addView(liveBtn);'''))
R.append(('else { releaseRoute(); busy = false; say("I did not catch that."); }','''else { releaseRoute(); busy = false; if (live) { if (++misses >= 3) { setLive(false); say("Live mode off."); } else h.postDelayed(MainActivity.this::start, 500); } else say("I did not catch that."); }'''))
R.append(('log("You: " + r.get(0)); handle(r.get(0));','misses = 0; log("You: " + r.get(0)); handle(r.get(0));'))
R.append(('releaseRoute(); busy = false; say("Speech recognition is not available.");','releaseRoute(); busy = false; setLive(false); say("Speech recognition is not available.");'))
R.append(('  void handle(String q) {\n','''  void handle(String q) {
    if (live && q.toLowerCase(Locale.US).trim().matches("(stop listening|end conversation|stop live mode|turn off live mode|goodbye|good bye|that.?s all)")) { setLive(false); say("Okay, live mode off."); return; }
'''))
R.append(('b.put("contents", new JSONArray().put(new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", q)))));','''JSONArray cs = new JSONArray();
        for (String[] t : hist) cs.put(new JSONObject().put("role", t[0]).put("parts", new JSONArray().put(new JSONObject().put("text", t[1]))));
        cs.put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", q))));
        b.put("contents", cs);'''))
R.append(('return new JSONObject(sb.toString())','String ans = new JSONObject(sb.toString())'))
R.append(('.getString("text");','''.getString("text");
        hist.add(new String[]{"user", q}); hist.add(new String[]{"model", ans}); while (hist.size() > 12) hist.remove(0);
        return ans;'''))
fn='''  void onSpoken() { h.post(() -> { if (live && !busy && !sp.getString("key", "").isEmpty()) h.postDelayed(this::start, 500); }); }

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

'''
R.append(('  void say(String t) {',fn+'  void say(String t) {'))
for o,n in R:
    if s.count(o)!=1: print('FAILED on:',o[:50]); raise SystemExit
for o,n in R: s=s.replace(o,n,1)
open(j,'w').write(s)
print('PATCHED')
