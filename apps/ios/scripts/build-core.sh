#!/bin/sh
# Bundles Core/core.ts (shared sync + web data logic) into the app's JavaScriptCore script.
set -e
cd "$(dirname "$0")/.."
npx --no-install esbuild Core/core.ts --bundle --format=iife --platform=neutral --target=es2020 --outfile=StudyGrid/core.js --log-level=warning
