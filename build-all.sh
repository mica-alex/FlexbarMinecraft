#!/usr/bin/env bash
#
# Builds every Minecraft version under versions/, plus the shared core and the Flexbar plugin.
#
# HARD LIMIT: at most two Gradle builds run at once (MAX_PARALLEL, capped at 2). Five parallel
# Gradle/ForgeGradle builds have taken this kind of machine down; do not raise it.
#
# Each versions/<mc>/ is an independent Gradle build with its own wrapper, run in its own
# directory with JAVA_HOME set to the JDK that its Gradle needs, and --no-daemon so no idle
# multi-GB daemons are left behind.
#
# Usage:
#   ./build-all.sh                    # common check, every version, plugin
#   ./build-all.sh 1.12.2-forge ...   # only the named versions (no common/plugin steps)
#
# Env:
#   JDKS_DIR      where the JDKs live (default ~/.jdks)
#   JDK8, JDK17, JDK21, JDK25   override individual JDK homes
#   MAX_PARALLEL  1 or 2 (default 2)
#   SKIP_PLUGIN=1 skip the Node plugin
#
# Logs go to build/logs/<name>.log at the repo root.

set -uo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
JDKS_DIR="${JDKS_DIR:-$HOME/.jdks}"

first_match() {
  # The newest directory in JDKS_DIR matching a glob, e.g. "azul-17*".
  ls -d "$JDKS_DIR"/$1 2>/dev/null | sort -V | tail -n 1
}

prefer() {
  # The named JDK when it is installed (the builds were verified on it), else the newest match.
  if [ -d "$JDKS_DIR/$1" ]; then echo "$JDKS_DIR/$1"; else first_match "$2"; fi
}

JDK8="${JDK8:-$(prefer azul-1.8.0_482 'azul-1.8*')}"
JDK17="${JDK17:-$(prefer azul-17.0.18 'azul-17*')}"
JDK21="${JDK21:-$(prefer azul-21.0.12.1 'azul-21*')}"
JDK25="${JDK25:-$(prefer azul-25.0.1 'azul-25*')}"

MAX_PARALLEL="${MAX_PARALLEL:-2}"
if [ "$MAX_PARALLEL" -gt 2 ]; then MAX_PARALLEL=2; fi
if [ "$MAX_PARALLEL" -lt 1 ]; then MAX_PARALLEL=1; fi

# Which JDK runs Gradle for each version. The mod's own toolchain (Java 8/17/21) is found
# through org.gradle.java.installations.paths below.
gradle_jdk_for() {
  case "$1" in
    1.7.10-forge) echo "$JDK25" ;;      # gtnhconvention 2.x requires Gradle on JDK 25
    1.12.2-forge) echo "$JDK17" ;;
    1.16.5-forge) echo "$JDK17" ;;      # ForgeGradle 6; mod compiles with the Java 8 toolchain
    1.20.1-forge) echo "$JDK17" ;;
    1.21.1-neoforge) echo "$JDK21" ;;
    *) echo "" ;;
  esac
}

to_gradle_path() {
  # Gradle on Windows wants C:/... rather than /c/...
  if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else echo "$1"; fi
}

INSTALLS=""
for j in "$JDK8" "$JDK17" "$JDK21" "$JDK25"; do
  [ -n "$j" ] && [ -d "$j" ] || continue
  INSTALLS="${INSTALLS:+$INSTALLS,}$(to_gradle_path "$j")"
done

LOGS="$ROOT/build/logs"
mkdir -p "$LOGS"
declare -A RESULT

build_version() {
  local v="$1" jdk
  jdk="$(gradle_jdk_for "$v")"
  if [ -z "$jdk" ] || [ ! -d "$jdk" ]; then
    echo "!! $v: no JDK found for Gradle (looked in $JDKS_DIR)" > "$LOGS/$v.log"
    return 1
  fi
  (
    cd "$ROOT/versions/$v" &&
    JAVA_HOME="$jdk" ./gradlew build --no-daemon "-Porg.gradle.java.installations.paths=$INSTALLS"
  ) > "$LOGS/$v.log" 2>&1
}

VERSIONS=("$@")
RUN_EXTRAS=0
if [ ${#VERSIONS[@]} -eq 0 ]; then
  RUN_EXTRAS=1
  for d in "$ROOT"/versions/*/; do VERSIONS+=("$(basename "$d")"); done
fi

if [ "$RUN_EXTRAS" = 1 ]; then
  # common/ must stay Java 8 source and API: compile it with a real JDK 8 javac.
  if [ -n "$JDK8" ] && [ -x "$JDK8/bin/javac" ]; then
    echo "==> common (javac 8)"
    rm -rf "$ROOT/build/common-classes" && mkdir -p "$ROOT/build/common-classes"
    if "$JDK8/bin/javac" -encoding UTF-8 -Xlint:all -d "$ROOT/build/common-classes" \
        $(find "$ROOT/common/src" -name '*.java') > "$LOGS/common.log" 2>&1; then
      RESULT[common]=ok
    else
      RESULT[common]=FAILED
    fi
  else
    RESULT[common]="skipped (no JDK 8)"
  fi
fi

echo "==> versions: ${VERSIONS[*]} (at most $MAX_PARALLEL Gradle builds at once)"
declare -A PIDS
for v in "${VERSIONS[@]}"; do
  if [ ! -d "$ROOT/versions/$v" ]; then RESULT[$v]="no such version"; continue; fi
  while [ "$(jobs -rp | wc -l)" -ge "$MAX_PARALLEL" ]; do wait -n 2>/dev/null || sleep 1; done
  echo "    starting $v"
  build_version "$v" &
  PIDS[$v]=$!
done
for v in "${!PIDS[@]}"; do
  if wait "${PIDS[$v]}"; then RESULT[$v]=ok; else RESULT[$v]="FAILED (see build/logs/$v.log)"; fi
done

if [ "$RUN_EXTRAS" = 1 ] && [ "${SKIP_PLUGIN:-0}" != 1 ]; then
  echo "==> flexbar-plugin"
  if command -v npm >/dev/null 2>&1; then
    if (cd "$ROOT/flexbar-plugin" && { [ -d node_modules ] || npm ci; } && npm test && npm run build) > "$LOGS/plugin.log" 2>&1; then
      RESULT[plugin]=ok
    else
      RESULT[plugin]="FAILED (see build/logs/plugin.log)"
    fi
  else
    RESULT[plugin]="skipped (no npm)"
  fi
fi

echo
echo "==> results"
status=0
for k in "${!RESULT[@]}"; do
  printf '    %-18s %s\n' "$k" "${RESULT[$k]}"
  case "${RESULT[$k]}" in ok|skipped*) ;; *) status=1 ;; esac
done
exit $status
