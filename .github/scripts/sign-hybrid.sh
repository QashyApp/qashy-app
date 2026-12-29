#!/usr/bin/env bash
# Re-signs a release APK with APK Signature Scheme v3.2: a classical key and an ML-DSA key together.
# Android 17 checks both. Android 13 to 16 ignore them and check the original key, so updates still install.
#
# The keystore holds three keys: qashy (the original), qashy2 (RSA) and qashy-pqc (ML-DSA-87).
# Needs: QASHY_KEYSTORE, QASHY_KEYSTORE_PASSWORD, ANDROID_HOME, and Java 24 or newer.
set -euo pipefail

apk=$1
tools=$ANDROID_HOME/build-tools/37.0.0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# A wrong password stops the script here; a missing key is reported by name.
aliases=$(keytool -list -keystore "$QASHY_KEYSTORE" -storepass:env QASHY_KEYSTORE_PASSWORD)
for alias in qashy qashy2 qashy-pqc; do
  if ! grep -q "^$alias," <<<"$aliases"; then
    echo "::error::The keystore has no $alias key. Re-upload QASHY_KEYSTORE_BASE64 after adding it."
    exit 1
  fi
done

if [ ! -x "$tools/apksigner" ]; then
  yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "build-tools;37.0.0" >/dev/null || true
fi

# The flag quiets a Java warning about apksigner loading its own native code.
apksigner() {
  "$tools/apksigner" -J-enable-native-access=ALL-UNNAMED "$@"
}

signer() {
  echo "--ks $QASHY_KEYSTORE --ks-key-alias $1 --ks-pass env:QASHY_KEYSTORE_PASSWORD"
}

# Each new key carries a record, signed by the original key, that it takes over from it. The original
# keeps the right to take back over, in case the new pair ever causes trouble.
for new in qashy2 qashy-pqc; do
  # shellcheck disable=SC2046
  apksigner rotate --out "$work/$new.lineage" \
    --old-signer $(signer qashy) --set-rollback true \
    --new-signer $(signer $new)
done

# shellcheck disable=SC2046
apksigner sign $(signer qashy) \
  --next-signer $(signer qashy2) --hybrid-signer-role classical --signer-lineage "$work/qashy2.lineage" \
  --next-signer $(signer qashy-pqc) --hybrid-signer-role pqc --signer-lineage "$work/qashy-pqc.lineage" \
  --lineage "$work/qashy2.lineage" --min-sdk-version 33 \
  --out "$work/signed.apk" "$apk"

# Fail the build rather than hand out an APK that is missing either signature.
apksigner verify -v --min-sdk-version 33 --max-sdk-version 36 "$work/signed.apk" | grep -q '^Verifies'
apksigner verify -v --min-sdk-version 37 --max-sdk-version 37 "$work/signed.apk" | grep -q 'APK Signature Scheme v3.2): true'
mv "$work/signed.apk" "$apk"
echo "Signed with the post-quantum pair."
