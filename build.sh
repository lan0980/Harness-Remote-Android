#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
BT=tooling/android-15
ANDROID=tooling/android-35/android.jar
ECJ=tooling/ecj.jar
JSCH=tooling/jsch.jar
mkdir -p build/{core,classes,dex,gen} dist
python tests/ui_contract.py
python tests/fullscreen_contract.py
python tests/brand_contract.py
java -jar "$ECJ" -nowarn -8 -d build/core tests/RecoveryProbeTest.java src/main/java/com/harnessremote/client/RecoveryProbe.java
java -cp build/core com.harnessremote.client.RecoveryProbeTest
java -jar "$ECJ" -nowarn -8 -d build/core tests/UpdatePolicyTest.java src/main/java/com/harnessremote/client/UpdatePolicy.java
java -cp build/core com.harnessremote.client.UpdatePolicyTest
java -jar "$ECJ" -nowarn -8 -d build/core tests/FullscreenFileTest.java src/main/java/com/harnessremote/client/PairFile.java
java -cp build/core com.harnessremote.client.FullscreenFileTest
java -jar "$ECJ" -nowarn -8 -d build/core tests/CoreTest.java src/main/java/com/harnessremote/client/ConnectionConfig.java
java -cp build/core com.harnessremote.client.CoreTest
python tests/test_pair.py
java -jar "$ECJ" -nowarn -8 -d build/core tests/PairCodeTest.java src/main/java/com/harnessremote/client/PairCode.java src/main/java/com/harnessremote/client/ConnectionConfig.java
java -cp build/core com.harnessremote.client.PairCodeTest
java -jar "$ECJ" -nowarn -8 -cp "$JSCH:build/core" -d build/core tests/PairIntegration.java src/main/java/com/harnessremote/client/PairSsh.java
if [ -d tooling/py ]; then PYTHONPATH=tooling/py python tests/pair_fixture.py;fi
"$BT/aapt" package -f -m -J build/gen -M src/main/AndroidManifest.xml -S src/main/res -A src/main/assets -I "$ANDROID" -F build/base.apk
java -jar "$ECJ" -nowarn -8 -bootclasspath "$ANDROID:$BT/core-lambda-stubs.jar" -cp "$JSCH" -d build/classes $(find src/main/java build/gen -name '*.java')
python - <<'PY'
import zipfile
with zipfile.ZipFile('tooling/jsch.jar') as a,zipfile.ZipFile('build/jsch-android.jar','w') as b:
 for n in a.namelist():
  if n.endswith('.class') and not n.startswith('META-INF/') and n!='module-info.class':b.writestr(n,a.read(n))
PY
jarpath="build/app-classes.jar"
python - <<'PY'
import zipfile,pathlib
with zipfile.ZipFile('build/app-classes.jar','w') as z:
 for p in pathlib.Path('build/classes').rglob('*.class'):z.write(p,str(p.relative_to('build/classes')))
PY
"$BT/d8" --release --min-api 29 --lib "$ANDROID" --output build/dex "$jarpath" build/jsch-android.jar
cp build/base.apk build/unsigned.apk
(cd build/dex && "$OLDPWD/$BT/aapt" add ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
# Signing uses an independently stored project key, never included in source delivery.
: "${SIGN_KEYSTORE:?Set SIGN_KEYSTORE to a protected keystore}"
: "${SIGN_PASS_FILE:?Set SIGN_PASS_FILE to a private file containing the keystore password}"
"$BT/apksigner" sign --ks "$SIGN_KEYSTORE" --ks-key-alias harnessremote --ks-pass "file:$SIGN_PASS_FILE" --out dist/HarnessRemote-0.5.0.apk build/aligned.apk
"$BT/apksigner" verify --verbose --print-certs dist/HarnessRemote-0.5.0.apk
"$BT/aapt" dump badging dist/HarnessRemote-0.5.0.apk
sha256sum dist/HarnessRemote-0.5.0.apk
