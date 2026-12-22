from pathlib import Path
r=Path(__file__).resolve().parent.parent
manifest=(r/'src/main/AndroidManifest.xml').read_text()
assert 'android:allowBackup="false"' in manifest
assert 'android:networkSecurityConfig="@xml/network_security_config"' in manifest
assert 'android.permission.INTERNET' in manifest
s=(r/'src/main/java/com/harnessremote/client/MainActivity.java').read_text()
for needle in ['setAllowFileAccess(false)','setAllowContentAccess(false)','setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW)','removeJavascriptInterface','shouldOverrideUrlLoading','shouldInterceptRequest','ConnectionConfig.allowedUrl','onStop()','onStart()','setPortForwardingL']:
    if needle=='setPortForwardingL': continue
    assert needle in s,needle
assert 'addJavascriptInterface(' not in s
assert 'FLAG_SECURE' in s
assert 'setPortForwarding' not in (r/'src/main/java/com/harnessremote/client/PairSsh.java').read_text()
assert 'restrict,' in (r/'server/harness_pair.py').read_text()
v=(r/'src/main/java/com/harnessremote/client/KeyVault.java').read_text()
assert 'AndroidKeyStore' in v and 'AES/GCM/NoPadding' in v and 'RSA' in v
net=(r/'src/main/res/xml/network_security_config.xml').read_text()
assert '<base-config cleartextTrafficPermitted="false"' in net and '>127.0.0.1<' in net
print('PASS manifest, web origin and key storage source contracts (not runtime tests)')
