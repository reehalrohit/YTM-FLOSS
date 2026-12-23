#!/usr/bin/env bash
set -euo pipefail

# Helper to generate an Android release keystore locally and optionally upload
# the four signing secrets to GitHub Actions via `gh secret set`.
# Never commits keys or prints passwords to stdout.

REPO="${GITHUB_REPOSITORY:-reehalrohit/YTM-FLOSS}"
KEYSTORE_PATH="${1:-$HOME/.android/ytm-floss-release.jks}"
KEY_ALIAS="${2:-ytm-floss}"

mkdir -p "$(dirname "$KEYSTORE_PATH")"

if [ ! -f "$KEYSTORE_PATH" ]; then
  echo "Generating release keystore at: $KEYSTORE_PATH (alias: $KEY_ALIAS)"
  keytool -genkeypair -v \
    -keystore "$KEYSTORE_PATH" \
    -storetype PKCS12 \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -alias "$KEY_ALIAS"
else
  echo "Using existing keystore: $KEYSTORE_PATH"
fi

echo
echo "Checking GitHub CLI authentication..."
if ! command -v gh >/dev/null 2>&1 || ! gh auth status >/dev/null 2>&1; then
  echo "gh CLI not authenticated. To upload manually, run:"
  echo "  base64 -w0 \"$KEYSTORE_PATH\" | gh secret set RELEASE_KEYSTORE_BASE64 --repo \"$REPO\""
  echo "  gh secret set RELEASE_STORE_PASSWORD --repo \"$REPO\""
  echo "  gh secret set RELEASE_KEY_ALIAS --repo \"$REPO\" --body \"$KEY_ALIAS\""
  echo "  gh secret set RELEASE_KEY_PASSWORD --repo \"$REPO\""
  exit 0
fi

read -rsp "Enter keystore password (RELEASE_STORE_PASSWORD): " STORE_PASS
echo
read -rsp "Enter key password (press Enter if same as keystore password): " KEY_PASS
echo
if [ -z "$KEY_PASS" ]; then
  KEY_PASS="$STORE_PASS"
fi

base64 -w0 "$KEYSTORE_PATH" | gh secret set RELEASE_KEYSTORE_BASE64 --repo "$REPO"
printf '%s' "$STORE_PASS" | gh secret set RELEASE_STORE_PASSWORD --repo "$REPO"
printf '%s' "$KEY_ALIAS" | gh secret set RELEASE_KEY_ALIAS --repo "$REPO"
printf '%s' "$KEY_PASS" | gh secret set RELEASE_KEY_PASSWORD --repo "$REPO"

echo
echo "Done! All 4 signing secrets uploaded to $REPO."
echo "Back up $KEYSTORE_PATH and its passwords somewhere safe (you need the same key for future app updates)."
