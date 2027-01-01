#!/usr/bin/env bash
# Copyright (c) 2026-2027 John J. Gavel
# SPDX-License-Identifier: MIT

set -euo pipefail

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT_DIR"

if command -v android >/dev/null 2>&1; then
  echo "==> Updating Android CLI and SDK packages..."
  android update || true
  android sdk update
else
  echo "Warning: 'android' CLI not found on PATH; skipping Android SDK update." >&2
fi

echo "==> Checking Gradle and Java/Android dependency updates..."
./gradlew --no-daemon dependencyUpdates
