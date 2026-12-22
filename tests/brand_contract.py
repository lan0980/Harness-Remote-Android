from pathlib import Path
import xml.etree.ElementTree as ET
r=Path(__file__).resolve().parents[1]
ns='{http://schemas.android.com/apk/res/android}'
m=ET.parse(r/'src/main/AndroidManifest.xml').getroot()
assert m.get('package')=='com.harnessremote.fullscreen'
assert m.get(ns+'versionCode')=='4' and m.get(ns+'versionName')=='0.4.0'
a=m.find('application')
assert a.get(ns+'label')=='@string/app_name' and a.get(ns+'icon')=='@mipmap/ic_launcher'
assert ET.parse(r/'src/main/res/values/strings.xml').find(".//string[@name='app_name']").text=='远舵'
assert ET.parse(r/'src/main/res/mipmap-anydpi-v26/ic_launcher.xml').getroot().tag=='adaptive-icon'
s=(r/'src/main/java/com/harnessremote/client/MainActivity.java').read_text()
assert 'text("远舵"' in s and '远舵 · 连接菜单' in s
assert 'getSharedPreferences("paired_profile",MODE_PRIVATE)' in s
k=(r/'src/main/java/com/harnessremote/client/KeyVault.java').read_text()
assert 'harness.remote.device.aes.' in k and 'device_key_' in k
assert 'REQUEST_INSTALL_PACKAGES' not in (r/'src/main/AndroidManifest.xml').read_text()
print('PASS branding, stable package, identity storage & no added install permission source contracts')
