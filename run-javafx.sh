#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

KIOSK_JAVA_HOME="$(/usr/libexec/java_home -v 21)"
KIOSK_FX_LIB="$PWD/javafx-sdk-21.0.13.1/lib"
KIOSK_GSON="$PWD/lib/gson-2.13.2.jar"
if [[ ! -f "$KIOSK_FX_LIB/javafx.controls.jar" ]]; then
    echo "JavaFX SDK is missing. See README.md for setup instructions." >&2
    exit 1
fi
if [[ ! -f "$KIOSK_GSON" ]]; then
    echo "Gson library missing. Run ./setup-deps.sh first." >&2
    exit 1
fi
mkdir -p build/classes
"$KIOSK_JAVA_HOME/bin/javac" --module-path "$KIOSK_FX_LIB" \
    --add-modules javafx.controls -cp "$KIOSK_GSON" -d build/classes kiosk/*.java ai-chatbot/src/*.java

if [[ "${1:-}" == "--build-only" ]]; then
    exit 0
fi
exec "$KIOSK_JAVA_HOME/bin/java" --module-path "$KIOSK_FX_LIB" \
    --add-modules javafx.controls -cp "build/classes:$KIOSK_GSON" NotAKioskApp "$@"
