import os
b=os.path.expanduser('~/drivetalk/app/src/main/')
j=b+'java/com/atothei/drivetalk/MainActivity.java'
m=b+'AndroidManifest.xml'
s=open(j).read()
if 'playMusic' in s: print('ALREADY PATCHED'); raise SystemExit
a1='    new Thread(() -> { String r = gemini(q);'
blk='''    String low = q.toLowerCase(Locale.US).trim();
    if (low.matches("(pause|stop)( the)?( music| song)?")) { media(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE); say("Paused"); return; }
    if (low.matches("(resume|play)( the)?( music| song)?")) { media(android.view.KeyEvent.KEYCODE_MEDIA_PLAY); say("Playing"); return; }
    if (low.matches("(next|skip)( the)?( song| track)?")) { media(android.view.KeyEvent.KEYCODE_MEDIA_NEXT); say("Next"); return; }
    if (low.matches("(previous|go back|last)( song| track)?")) { media(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS); say("Previous"); return; }
    Matcher pm = Pattern.compile("^(please )?(play|put on) (.+?)( on (youtube )?music)?$").matcher(low);
    if (pm.find()) { String song = pm.group(3); say("Playing " + song); h.postDelayed(() -> playMusic(song), 1800); return; }
'''
if a1 not in s: print('FAILED: anchor 1'); raise SystemExit
s=s.replace(a1,blk+a1,1)
a2='  void say(String t) {'
fn='''  void media(int k) {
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

'''
if a2 not in s: print('FAILED: anchor 2'); raise SystemExit
s=s.replace(a2,fn+a2,1)
open(j,'w').write(s)
x=open(m).read()
if 'youtube.music' not in x:
    x=x.replace('<queries>','<queries>\n    <package android:name="com.google.android.apps.youtube.music"/>',1)
    open(m,'w').write(x)
print('PATCHED')
