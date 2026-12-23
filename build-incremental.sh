#!/usr/bin/env bash
# Rebuild TrailOS-owned Java, keeping the exact tested v0.9.0 third-party dex,
# resource table, native libraries and existing assets; update binary manifest.
# Requires a byte-identical v0.9.0 preview APK, API 35 platform, build-tools 34,
# ECJ 3.38, MapLibre 11.8.0 compile jars, and the original preview signing key.
set -euo pipefail
cd "$(dirname "$0")"
: "${BASE_APK:?Set BASE_APK to verified TrailOS-v0.9.0-Preview.apk}"
: "${ANDROID_SDK_ROOT:?Set ANDROID_SDK_ROOT}"
: "${ECJ_JAR:?Set ECJ_JAR}"
: "${MAVEN_JARS:?Set MAVEN_JARS to compile jars directory}"
: "${TRAILOS_PREVIEW_KEYSTORE:?Set the existing preview keystore; do not regenerate}"
: "${OUT_APK:=$(pwd)/TrailOS-v1.0.0.apk}"
BASE_APK=$(realpath "$BASE_APK")
OUT_APK=$(realpath -m "$OUT_APK")
BT="$ANDROID_SDK_ROOT/build-tools/34.0.0"
AJ="$ANDROID_SDK_ROOT/platforms/android-35/android.jar"
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
echo "c527ee2c95c17a2ffdb619df7ed53a997c330b6f2b72c72f7b76e7473710c8cd  $BASE_APK" | sha256sum -c
"$BT/apksigner" verify --print-certs "$BASE_APK" > "$work/base-signature.txt"
mkdir -p "$work/classes" "$work/dex" "$work/res/values"
deps=("$MAVEN_JARS"/*.jar)
CP="$AJ"; d8cp=()
for j in "${deps[@]}"; do CP="$CP:$j"; d8cp+=(--classpath "$j"); done
java -jar "$ECJ_JAR" -1.8 -proc:none -nowarn -cp "$CP" -d "$work/classes" $(find src/com -name '*.java')
(cd "$work/classes"; zip -q -r "$work/project.jar" .)
"$BT/d8" --release --min-api 28 --lib "$AJ" "${d8cp[@]}" --output "$work/dex" "$work/project.jar"
test -f "$work/dex/classes.dex" && test ! -f "$work/dex/classes2.dex"
echo '<resources><string name="app_name">TrailOS</string></resources>' >"$work/res/values/strings.xml"
"$BT/aapt2" compile "$work/res/values/strings.xml" -o "$work"
"$BT/aapt2" link -o "$work/manifest.apk" -I "$AJ" --manifest packaging/preview-merged-manifest.xml --stable-ids packaging/app-resource-id.txt "$work/values_strings.arsc.flat"
# Preserve every unchanged APK member byte-for-byte. Only manifest and project dex are replaced.
python3 - "$BASE_APK" "$work" <<'PY'
import sys, zipfile, pathlib
base, work=sys.argv[1],pathlib.Path(sys.argv[2])
with zipfile.ZipFile(base) as old, zipfile.ZipFile(work/'manifest.apk') as mf, zipfile.ZipFile(work/'unsigned.apk','w') as out:
    for item in old.infolist():
        n=item.filename
        if n.startswith('META-INF/') and n.upper().endswith(('.SF','.RSA','.DSA','.EC','MANIFEST.MF')):continue
        data=mf.read('AndroidManifest.xml') if n=='AndroidManifest.xml' else (work/'dex/classes.dex').read_bytes() if n=='classes3.dex' else old.read(n)
        out.writestr(item,data)
    for path in pathlib.Path('src/assets').rglob('*'):
        if path.is_file():
            name='assets/'+path.relative_to('src/assets').as_posix()
            if name not in old.namelist():out.write(path,name,compress_type=zipfile.ZIP_DEFLATED)
PY
"$BT/zipalign" -f -p 4 "$work/unsigned.apk" "$work/aligned.apk"
"$BT/apksigner" sign --ks "$TRAILOS_PREVIEW_KEYSTORE" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled false --v4-signing-enabled false --out "$OUT_APK" "$work/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$OUT_APK" > "$work/new-signature.txt"
diff <(grep 'certificate SHA-256 digest' "$work/base-signature.txt") <(grep 'certificate SHA-256 digest' "$work/new-signature.txt")
"$BT/zipalign" -c -p 4 "$OUT_APK"
"$BT/aapt2" dump badging "$OUT_APK" | grep -E "^package:|^sdkVersion:|^targetSdkVersion:|^application-label:|^native-code:"
cat "$work/new-signature.txt"
