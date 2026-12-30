#!/usr/bin/env bash
set -euo pipefail

fail() { echo "::error::$1"; exit 1; }

version() {
  local name="${IN_VERSION_NAME:-}" code="${IN_VERSION_CODE:-}" bump="${IN_BUMP:-timestamp}"
  local auto_code=$(( $(date +%s) / 60 ))
  name="${name//[[:space:]]/}"
  name="${name#[vV]}"
  code="${code//[[:space:]]/}"
  if [ -z "$name" ]; then
    if [ "$bump" = "timestamp" ]; then
      name="1.1.$(date -u +%y%m%d%H%M)"
    else
      local last
      last=$(git ls-remote --tags --refs origin 'v*' | sed 's#.*refs/tags/v##' \
        | grep -E '^[0-9]+\.[0-9]+\.[0-9]{1,5}$' | sort -V | tail -n1 || true)
      last=${last:-1.1.0}
      IFS=. read -r a b c <<< "$last"
      case "$bump" in
        major) name="$((a + 1)).0.0" ;;
        minor) name="$a.$((b + 1)).0" ;;
        patch) name="$a.$b.$((c + 1))" ;;
        *) fail "Unknown bump: $bump" ;;
      esac
    fi
  fi
  [[ "$name" =~ ^[0-9]+(\.[0-9]+){1,3}(-[A-Za-z0-9.]+)?$ ]] || fail "Invalid version name: $name"
  if [ -z "$code" ]; then
    code=$auto_code
  else
    [[ "$code" =~ ^[0-9]{1,10}$ ]] && [ "$code" -ge 1 ] && [ "$code" -le 2100000000 ] \
      || fail "Version code must be a whole number such as 30000000, not $code. Leave it empty for automatic."
    if [ "$code" -lt "$auto_code" ] && [ "${IN_ALLOW_LOWER:-false}" != "true" ]; then
      fail "Code $code is below the automatic code $auto_code, so it cannot update installed builds. Tick allow_lower_code to force it."
    fi
  fi
  { echo "APP_VERSION_NAME=$name"; echo "APP_VERSION_CODE=$code"; } >> "$GITHUB_ENV"
  echo "Version **$name** (code $code)" >> "$GITHUB_STEP_SUMMARY"
}

collect() {
  local variant="$1" which="$2" out=dist f abi
  mkdir -p "$out"
  for f in app/build/outputs/apk/"$variant"/*.apk; do
    case "$f" in
      *arm64-v8a*) abi=arm64-v8a ;;
      *armeabi-v7a*) abi=armeabi-v7a ;;
      *universal*) abi=universal ;;
      *) continue ;;
    esac
    [ "$which" = "all" ] || [ "$which" = "$abi" ] || continue
    cp "$f" "$out/MyPhizyo-$APP_VERSION_NAME-$abi-$variant.apk"
  done
  ls "$out"/*.apk >/dev/null 2>&1 || fail "No APK matched $which"
  if [ "${IN_ATTACH_SOURCE:-false}" = "true" ]; then
    git archive --format=zip --prefix="MyPhizyo-$APP_VERSION_NAME/" -o "$out/MyPhizyo-$APP_VERSION_NAME-source.zip" HEAD
  fi
  ( cd "$out" && sha256sum -- * > SHA256SUMS.txt )
}

publish() {
  local mode="$1" tag="v$APP_VERSION_NAME" flags=()
  [ "$mode" = "artifact" ] && return 0
  case "$mode" in
    draft) flags+=(--draft) ;;
    prerelease) flags+=(--prerelease) ;;
    release) flags+=(--latest) ;;
    *) fail "Unknown publish mode: $mode" ;;
  esac
  if gh release view "$tag" >/dev/null 2>&1; then
    [ "${IN_REPLACE:-false}" = "true" ] || fail "Release $tag already exists. Tick replace_assets to add or overwrite its files."
    mkdir -p old && gh release download "$tag" -p SHA256SUMS.txt -D old 2>/dev/null || true
    if [ -f old/SHA256SUMS.txt ]; then
      awk 'NR==FNR{seen[$2]=1;print;next} !($2 in seen)' dist/SHA256SUMS.txt old/SHA256SUMS.txt > merged && mv merged dist/SHA256SUMS.txt
    fi
    gh release upload "$tag" dist/* --clobber
  else
    local notes="${IN_NOTES:-}"
    notes="${notes:-My Phizyo $APP_VERSION_NAME}"$'\n\n'"versionCode: $APP_VERSION_CODE"
    gh release create "$tag" dist/* --target "$(git rev-parse HEAD)" --title "My Phizyo $APP_VERSION_NAME" --notes "$notes" "${flags[@]}"
  fi
  echo "Published $tag ($mode)" >> "$GITHUB_STEP_SUMMARY"
}

"$@"