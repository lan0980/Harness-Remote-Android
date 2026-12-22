# Update compatibility
Fixed application ID: com.harnessremote.fullscreen
Baseline versionName 0.3.0 / versionCode 3.
Certificate SHA-256 (public fingerprint):
b85343431515fee9f518ac685a1cc5602e5292500b176771f89d9d9d115911d9
Preserve the app package, certificate and current device data formats. Increment versionCode for upgrades. The private signing key and passphrase are separately backed up in the owner's private files; do not publish or embed them in distributions.
A normal in-place upgrade retains Android Keystore and app configuration when app data is not wiped. Actual in-place device upgrade remains to be tested on the next release; the prior 0.2 package is separate and does not migrate automatically.

0.5.0 增加 versionCode=5；仍使用相同包名、证书和 Keystore 命名空间；严禁卸载或清除旧版本数据。
