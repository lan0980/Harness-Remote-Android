from pathlib import Path
p=Path(__file__).resolve().parents[1];s=(p/'src/main/java/com/harnessremote/client/MainActivity.java').read_text()
for x in ('bar.setVisibility(hide?View.GONE:View.VISIBLE)','controller.hide(WindowInsets.Type.systemBars())','View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY','setFullscreen(true);web.loadUrl','setFullscreen(false);status.setText','showConnectionMenu()','Intent.ACTION_OPEN_DOCUMENT','PairFile.read(stream)','startPair(value)','WindowInsets.Type.ime()'):
 assert x in s,x
m=(p/'src/main/AndroidManifest.xml').read_text();assert 'com.harnessremote.fullscreen' in m and 'android:enableOnBackInvokedCallback="false"' in m
assert 'READ_EXTERNAL_STORAGE' not in m and 'MANAGE_EXTERNAL_STORAGE' not in m
print('PASS fullscreen, back menu, bounded SAF import and inset source contracts (not real Android UI test)')
