#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${GRADLE:=gradle}"
: "${TRAILOS_PREVIEW_KEYSTORE:=$(pwd)/../.trailos-build/preview.keystore}"
export TRAILOS_PREVIEW_KEYSTORE
mkdir -p "$(dirname "$TRAILOS_PREVIEW_KEYSTORE")"
if [ ! -f "$TRAILOS_PREVIEW_KEYSTORE" ]; then
  umask 077
  keytool -genkeypair -keystore "$TRAILOS_PREVIEW_KEYSTORE" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=TrailOS Preview, O=TrailOS Test"
fi
"$GRADLE" --console=plain assemblePreviewDebug
