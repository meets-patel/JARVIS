#!/usr/bin/env bash
# Push Gemma 3 1B INT4 (.litertlm) directly into JARVIS private storage via ADB (no extra phone copy needed!)
# Usage: ./scripts/push_gemma_model.sh /path/to/gemma3-1b-it-int4.litertlm
set -euo pipefail

MODEL_PATH="${1:-}"
PKG="com.meetpatel.jarvis"

if [[ -z "$MODEL_PATH" || ! -f "$MODEL_PATH" ]]; then
  echo "Usage: $0 /path/to/gemma3-1b-it-int4.litertlm"
  echo "Download Gemma 3 1B INT4 from: https://huggingface.co/litert-community/Gemma3-1B-IT"
  exit 1
fi

adb wait-for-device
FILENAME="$(basename "$MODEL_PATH")"
echo "Pushing $FILENAME to device..."
adb push "$MODEL_PATH" "/data/local/tmp/$FILENAME"
echo "Moving to JARVIS app storage (also available via Models -> Import LLM)..."
adb shell "mkdir -p /sdcard/Download/JARVIS_Models && cp /data/local/tmp/$FILENAME /sdcard/Download/JARVIS_Models/ && rm /data/local/tmp/$FILENAME"
echo "Done! Open JARVIS -> Models -> Import LLM -> select Download/JARVIS_Models/$FILENAME"
