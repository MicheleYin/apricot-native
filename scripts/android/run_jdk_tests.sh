#!/usr/bin/env bash
# Compiles and runs the JDK-only unit tests under scripts/android/tests.
# Production sources that `import android.*` (or org.json) stay out of the
# classpath so the suite runs on a plain JVM (CI) without android.jar.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$here/../.." && pwd)"
java_src="$here/java/com/micheleyin/apricotnative"
test_src="$here/tests/com/micheleyin/apricotnative"
out="${TMPDIR:-/tmp}/apricot-jdk-tests-$$"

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

echo "== compiling ${#prod[@]} JDK sources + ${#tests[@]} tests"
javac -encoding UTF-8 --release 11 -d "$out/classes" "${prod[@]}" "${tests[@]}"

failed=0
passed=0
for test in "${tests[@]}"; do
  class="com.micheleyin.apricotnative.$(basename "$test" .java)"
  echo "== $class"
  if (
    cd "$repo"
    java -cp "$out/classes" "$class"
  ); then
    passed=$((passed + 1))
  else
    echo "FAILED: $class" >&2
    failed=$((failed + 1))
  fi
done

echo "== $passed passed, $failed failed"
[ "$failed" -eq 0 ]
