#!/usr/bin/env bash
# Compiles and runs the JDK-only unit tests under scripts/android/tests.
# Production sources that `import android.*` (or org.json) stay out of the
# classpath so the suite runs on a plain JVM (CI) without android.jar.
#
# Usage:
#   bash scripts/android/run_jdk_tests.sh
#   bash scripts/android/run_jdk_tests.sh --coverage
#     → JaCoCo XML + HTML under coverage/java/ (or $COVERAGE_OUT)
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$here/../.." && pwd)"
java_src="$here/java/com/micheleyin/apricotnative"
test_src="$here/tests/com/micheleyin/apricotnative"
out="${TMPDIR:-/tmp}/apricot-jdk-tests-$$"
coverage=0
jacoco_version="${JACOCO_VERSION:-0.8.12}"

for arg in "$@"; do
  case "$arg" in
    --coverage) coverage=1 ;;
    -h|--help)
      echo "usage: $0 [--coverage]"
      exit 0
      ;;
    *)
      echo "unknown argument: $arg" >&2
      exit 2
      ;;
  esac
done

cleanup() { rm -rf "$out"; }
trap cleanup EXIT

mkdir -p "$out/classes"

mapfile -t prod < <(
  python3 - "$java_src" <<'PY'
import os, re, sys
root = sys.argv[1]
files = {}
for name in os.listdir(root):
    if not name.endswith(".java"):
        continue
    path = os.path.join(root, name)
    text = open(path, encoding="utf-8").read()
    files[name[:-5]] = (path, text)

def needs_android_runtime(text: str) -> bool:
    return bool(
        re.search(r"(?m)^import\s+android\.", text)
        or re.search(r"(?m)^import\s+org\.json\.", text)
    )

android = {name for name, (_, text) in files.items() if needs_android_runtime(text)}

def code_body(text: str) -> str:
    """Strip comments and string/char literals before scanning type names."""
    text = re.sub(r"/\*.*?\*/", " ", text, flags=re.S)
    text = re.sub(r"//.*?$", " ", text, flags=re.M)
    text = re.sub(r'"(?:\\.|[^"\\])*"', '""', text)
    text = re.sub(r"'(?:\\.|[^'\\])*'", "''", text)
    return text

# Drop any non-Android source that still references an Android-only type.
jdk = {name for name in files if name not in android}
changed = True
while changed:
    changed = False
    for name in list(jdk):
        body = code_body(files[name][1])
        for other in android:
            if re.search(r"\b" + re.escape(other) + r"\b", body):
                jdk.remove(name)
                android.add(name)
                changed = True
                break

for name in sorted(jdk):
    print(files[name][0])
PY
)

mapfile -t tests < <(find "$test_src" -name '*Test.java' | sort)
if [ "${#prod[@]}" -eq 0 ] || [ "${#tests[@]}" -eq 0 ]; then
  echo "run_jdk_tests: no sources or tests found" >&2
  exit 2
fi

agent_args=()
jacoco_exec=""
cov_dir=""
if [ "$coverage" = 1 ]; then
  cov_dir="${COVERAGE_OUT:-$repo/coverage/java}"
  mkdir -p "$cov_dir" "$out/jacoco"
  jacoco_home="$out/jacoco"
  zip="$jacoco_home/jacoco-$jacoco_version.zip"
  if [ ! -f "$jacoco_home/lib/jacocoagent.jar" ]; then
    jacoco_url="https://repo1.maven.org/maven2/org/jacoco/jacoco/$jacoco_version/jacoco-$jacoco_version.zip"
    jacoco_cache="${JACOCO_CACHE:-}"
    cached_zip=""
    if [ -n "$jacoco_cache" ] && [ -f "$jacoco_cache/jacoco-$jacoco_version.zip" ]; then
      cached_zip="$jacoco_cache/jacoco-$jacoco_version.zip"
    fi
    if [ -n "$cached_zip" ]; then
      echo "== using cached JaCoCo $jacoco_version"
      cp "$cached_zip" "$zip"
    else
      echo "== downloading JaCoCo $jacoco_version"
      # Maven Central occasionally returns 429 under CI concurrency; retry with backoff.
      attempt=1
      while true; do
        if curl -fsSL --retry 0 -o "$zip" "$jacoco_url"; then
          break
        fi
        if [ "$attempt" -ge 5 ]; then
          echo "run_jdk_tests: failed to download JaCoCo $jacoco_version after $attempt attempts" >&2
          exit 2
        fi
        sleep=$((attempt * attempt * 2))
        echo "run_jdk_tests: JaCoCo download failed (attempt $attempt); retrying in ${sleep}s" >&2
        sleep "$sleep"
        attempt=$((attempt + 1))
        rm -f "$zip"
      done
      if [ -n "$jacoco_cache" ]; then
        mkdir -p "$jacoco_cache"
        cp "$zip" "$jacoco_cache/jacoco-$jacoco_version.zip"
      fi
    fi
    unzip -q -o "$zip" -d "$jacoco_home"
  fi
  jacoco_exec="$cov_dir/jacoco.exec"
  rm -f "$jacoco_exec"
  agent_args=(
    "-javaagent:$jacoco_home/lib/jacocoagent.jar=destfile=$jacoco_exec,append=true,includes=com.micheleyin.apricotnative.*"
  )
fi

echo "== compiling ${#prod[@]} JDK sources + ${#tests[@]} tests"
# -g keeps line numbers for JaCoCo reports.
javac -g -encoding UTF-8 --release 11 -d "$out/classes" "${prod[@]}" "${tests[@]}"

failed=0
passed=0
for test in "${tests[@]}"; do
  class="com.micheleyin.apricotnative.$(basename "$test" .java)"
  echo "== $class"
  run_status=0
  (
    cd "$repo"
    if [ ${#agent_args[@]} -gt 0 ]; then
      java "${agent_args[@]}" -cp "$out/classes" "$class"
    else
      java -cp "$out/classes" "$class"
    fi
  ) || run_status=$?
  if [ "$run_status" -eq 0 ]; then
    passed=$((passed + 1))
  else
    echo "FAILED: $class" >&2
    failed=$((failed + 1))
  fi
done

echo "== $passed passed, $failed failed"

if [ "$coverage" = 1 ]; then
  if [ ! -f "$jacoco_exec" ]; then
    echo "run_jdk_tests: missing $jacoco_exec after tests" >&2
    exit 2
  fi
  echo "== JaCoCo report → $cov_dir"
  # Copy class files out of the temp tree before cleanup for the report.
  mkdir -p "$cov_dir/classes"
  cp -a "$out/classes/." "$cov_dir/classes/"
  java -jar "$jacoco_home/lib/jacococli.jar" report "$jacoco_exec" \
    --classfiles "$cov_dir/classes" \
    --sourcefiles "$here/java" \
    --xml "$cov_dir/jacoco.xml" \
    --html "$cov_dir/html"
  echo "== java coverage: $cov_dir/jacoco.xml and $cov_dir/html"
fi

[ "$failed" -eq 0 ]
