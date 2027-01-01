#!/usr/bin/env bash
# Copyright (c) 2026-2027 John J. Gavel
# SPDX-License-Identifier: MIT

set -euo pipefail

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT_DIR"

increment_build_number() {
  local props_file="$ROOT_DIR/build-number.properties"
  local current=0
  if [[ -f "$props_file" ]]; then
    current="$(grep -E '^buildNumber=' "$props_file" | cut -d'=' -f2 | tr -d '[:space:]' || true)"
    current="${current:-0}"
  fi
  local next=$((current + 1))
  printf '# Local auto-incremented build number\nbuildNumber=%d\n' "$next" > "$props_file"
  echo "==> Local buildNumber incremented: $current -> $next"
}

check_headers() {
  echo "==> Checking MIT copyright headers on non-Java files..."
  local missing=0
  while IFS= read -r -d '' file; do
    case "$file" in
      gradle/wrapper/*|gradlew|gradlew.bat|build-number.properties|local.properties|keystore.properties)
        continue
        ;;
    esac
    if ! head -n 5 "$file" | grep -q "Copyright (c) 2026-2027 John J. Gavel"; then
      echo "Missing copyright header: $file" >&2
      missing=1
    fi
  done < <(git ls-files -z --cached --others --exclude-standard '*.md' '*.sh' '*.yml' '*.yaml' '*.xml' '*.properties' '.codespellrc')

  if ((missing != 0)); then
    echo "Copyright header check failed." >&2
    exit 1
  fi
}

increment_build_number

echo "==> Running codespell..."
codespell

check_headers

echo "==> Running Gradle formatting, static analysis, lint, tests, coverage, and Javadoc..."
./gradlew --no-daemon \
  spotlessCheck \
  checkstyleMain checkstyleTest \
  pmdMain pmdTest \
  spotbugsMain spotbugsTest \
  :android-app:lint \
  check \
  verifyThirdPartyNotices \
  generateCoverageBadge \
  generateJavadoc

echo "==> Packaging distributable artifacts into dist/..."
./gradlew --no-daemon :desktop-app:shadowJar :desktop-app:jpackageDeb :android-app:packageApk

echo "==> Running Desktop fat-JAR smoke test..."
java -jar dist/checklist-desktop.jar --smoke-test

echo "==> Local CI/CD succeeded! Artifacts in dist/:"
ls -lh dist/
echo "==> Complete Javadoc: build/docs/javadoc/index.html"
