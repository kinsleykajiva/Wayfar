#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
TYPE="${1:-}"
case "$TYPE" in
  dmg|deb|rpm) ;;
  *) echo "Usage: $0 {dmg|deb|rpm}" >&2; exit 2 ;;
esac

case "$(uname -s)" in
  Darwin) [[ "$TYPE" == dmg ]] || { echo "macOS can only build a DMG here" >&2; exit 2; } ;;
  Linux) [[ "$TYPE" != dmg ]] || { echo "Linux cannot build a DMG" >&2; exit 2; } ;;
  *) echo "Use package.ps1 on Windows" >&2; exit 2 ;;
esac

./mvnw -pl app clean verify -Ppackage
JARS=(app/target/wayfar-*.jar)
JAR="${JARS[0]}"
[[ -f "$JAR" ]] || { echo "Application JAR not found" >&2; exit 1; }
VERSION="$(basename "$JAR" .jar | sed 's/^wayfar-//')"
PACKAGE_INPUT="$(mktemp -d "${TMPDIR:-/tmp}/wayfar-package.XXXXXX")"
trap 'rm -rf "$PACKAGE_INPUT"' EXIT
cp "$JAR" "$PACKAGE_INPUT/"
cp app/target/modules/*.jar "$PACKAGE_INPUT/"
VERSION="${VERSION%-SNAPSHOT}"
mkdir -p dist
jpackage \
  --type "$TYPE" --name Wayfar --app-version "$VERSION" \
  --input "$PACKAGE_INPUT" --main-jar "$(basename "$JAR")" \
  --icon app/src/main/resources/africa/jopen/wayfar/ui/app-icon.icns \
  --main-class africa.jopen.wayfar.WayfarApp --dest dist \
  --vendor Wayfar --description "Wayfar SSH and SFTP client" \
  --java-options "--enable-native-access=javafx.graphics" \
  --java-options "--add-reads=africa.jopen.wayfar=ALL-UNNAMED" \
  --java-options "--add-reads=com.techsenger.jeditermfx.core=ALL-UNNAMED" \
  --jlink-options "--strip-debug --no-header-files --no-man-pages --compress=2"
echo "Installer created under $ROOT/dist"
