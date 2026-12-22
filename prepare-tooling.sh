#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p tooling
cd tooling
get(){ f=$1; u=$2; h=$3; if [ ! -f "$f" ];then curl -fL --retry 2 "$u" -o "$f";fi; echo "$h  $f" | sha256sum -c -;}
get platform.zip https://dl.google.com/android/repository/platform-35_r02.zip 0988cacad01b38a18a47bac14a0695f246bc76c1b06c0eeb8eb0dc825ab0c8e0
get build-tools.zip https://dl.google.com/android/repository/build-tools_r35_linux.zip bd3a4966912eb8b30ed0d00b0cda6b6543b949d5ffe00bea54c04c81e1561d88
get ecj.jar https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.41.0/ecj-3.41.0.jar 47bda183cd94a8bdb704f5b35690224f75b7d2fb563c8b8f9bbcfab987c3029b
get jsch.jar https://repo.maven.apache.org/maven2/com/github/mwiede/jsch/0.2.26/jsch-0.2.26.jar 5ad82d1a9534404d0a519c525e796c8ef69f4fe47b19bc4d16bbd296686ac9f2
[ -d android-35 ] || unzip -q platform.zip
[ -d android-15 ] || unzip -q build-tools.zip
