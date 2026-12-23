#!/usr/bin/env bash
# gate.sh — single entry point for every build gate (BUILD_ORCHESTRATOR.md §6, Foundations §10.7).
#
# Usage: scripts/gate.sh <gate> [BC-NN|KERNEL] [<gate> [BC-NN|KERNEL] ...]
#   gates: build unit arch integration coverage locked red lock mutation all smoke system
#   lock targets: BC-NN (tests/modules/<folder>), KERNEL (tests/kernel), ARCH (tests/architecture), SYSTEM (tests/system)
#   mutation targets: BC-NN (domain + application), KERNEL (building-blocks kernel + application)
#   all [target] = build arch locked unit integration coverage (mutation runs separately, §10)
#   system = tests/system (T-SYS-##, full host on Testcontainers; needs Docker), always re-run
# Gates run in order and stop at the first failure. Every gate ends with
#   GATE <name> <PASS|FAIL> exit=<code>
# Logs: build/gates/[<target>.][<slice>.]<gate>.log  (set GATE_SLICE=S03 for slice logs)
#
# Gradle never writes into build/ (pipeline state); its output goes to out/<project>/.

set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LOG_DIR="$ROOT/build/gates"
LOCK_FILE="$ROOT/build/locks/tests.lock"
STATE="$ROOT/build/state.json"
mkdir -p "$LOG_DIR" "$(dirname "$LOCK_FILE")"

GATES="build unit arch integration coverage locked red lock mutation all smoke system"
HEALTH_URL="${HEALTH_URL:-http://localhost:${APP_PORT:-8080}/actuator/health}"

# JDK 21 for the Gradle client (the daemon is pinned by gradle/gradle-daemon-jvm.properties).
if [ -x /usr/libexec/java_home ] && J21="$(/usr/libexec/java_home -v 21 2>/dev/null)"; then
  export JAVA_HOME="$J21"
fi

usage() {
  echo "usage: $0 <gate> [BC-NN|KERNEL] [<gate> ...]"
  echo "gates: $GATES"
  echo "lock targets: BC-NN | KERNEL | ARCH (tests/architecture) | SYSTEM (tests/system)"
  exit 64
}
[ $# -eq 0 ] && usage

LOG=/dev/null
say() { echo "$*" | tee -a "$LOG"; }

gradle() {
  say "\$ ./gradlew $*"
  (cd "$ROOT" && ./gradlew --console=plain "$@") >>"$LOG" 2>&1
  local rc=$?
  grep -E '^(BUILD (SUCCESSFUL|FAILED)|> Task .* FAILED|COVERAGE )' "$LOG" | tail -n 15 || true
  return $rc
}

sha() { if command -v sha256sum >/dev/null; then sha256sum "$@"; else shasum -a 256 "$@"; fi; }

# BC-NN -> module folder (build/state.json modules[].folder)
folder_of() {
  if command -v jq >/dev/null; then
    jq -r --arg bc "$1" '.modules[] | select(.bc == $bc) | .folder' "$STATE"
  else
    awk -v bc="\"$1\"" '/"bc":/ {cur=$2; gsub(/,/,"",cur)} /"folder":/ && cur==bc {v=$2; gsub(/[",]/,"",v); print v; exit}' "$STATE"
  fi
}

# A module is part of the Gradle build when its layer build files exist (see settings.gradle.kts).
module_enabled() { [ -f "$ROOT/src/modules/$1/domain/build.gradle.kts" ]; }
tests_project() { [ -f "$ROOT/tests/modules/$1/$2/build.gradle.kts" ] && echo ":tests-$1-$2"; }

resolve_module() { # sets M (folder) or fails
  M="$(folder_of "$1")"
  if [ -z "$M" ]; then say "unknown module $1 (not in build/state.json)"; return 2; fi
  if ! module_enabled "$M"; then
    say "module $1 ($M) is not part of the Gradle build yet (no src/modules/$M/domain/build.gradle.kts)"
    return 3
  fi
}

lock_root_of() { # target -> repo-relative locked root
  case "$1" in
    KERNEL) echo "tests/kernel" ;;
    ARCH) echo "tests/architecture" ;;
    SYSTEM) echo "tests/system" ;;
    BC-*) local f; f="$(folder_of "$1")"; [ -n "$f" ] && echo "tests/modules/$f" ;;
  esac
}

# Sum JUnit XML results below the given dirs: prints "tests failures errors skipped"
junit_counts() {
  local t=0 f=0 e=0 s=0 x line
  while IFS= read -r x; do
    [ -n "$x" ] || continue
    line="$(grep -m1 -o '<testsuite [^>]*>' "$x")"
    t=$((t + $(echo "$line" | sed -E 's/.* tests="([0-9]+)".*/\1/')))
    f=$((f + $(echo "$line" | sed -E 's/.* failures="([0-9]+)".*/\1/')))
    e=$((e + $(echo "$line" | sed -E 's/.* errors="([0-9]+)".*/\1/')))
    s=$((s + $(echo "$line" | sed -E 's/.* skipped="([0-9]+)".*/\1/')))
  done < <(find "$@" -name 'TEST-*.xml' 2>/dev/null)
  echo "$t $f $e $s"
}

forbidden_markers() { # files... -> offending lines
  grep -nE '@Disabled|@Ignore([^a-zA-Z]|$)|assumeTrue\( *false *\)|assumeFalse\( *true *\)' "$@" 2>/dev/null
}

# ---------------------------------------------------------------- gates

gate_build() { gradle assemble spotlessCheck; }

gate_unit() {
  local target="$1"
  if [ -z "$target" ]; then gradle gateUnit; return; fi
  if [ "$target" = KERNEL ]; then
    gradle :building-blocks-kernel:test :building-blocks-application:test \
      :building-blocks-infrastructure:test :building-blocks-testing:test :tests-kernel:test
    return
  fi
  resolve_module "$target" || return
  local acc; acc="$(tests_project "$M" acceptance)"
  gradle ":$M-domain:test" ":$M-application:test" ":$M-infrastructure:test" ":$M-api:test" ${acc:+"$acc:test"}
}

gate_arch() {
  gradle :tests-architecture:test || return
  local t f e s
  read -r t f e s <<<"$(junit_counts "$ROOT/out/tests-architecture/test-results/test")"
  if [ "$t" -eq 0 ]; then
    say "arch: 0 tests (no architecture tests exist yet; written in Phase 1 step 1.2)"
  else
    say "arch: $t tests, $f failures, $e errors, $s skipped"
  fi
}

gate_integration() {
  local target="$1"
  if [ -z "$target" ]; then gradle gateIntegration; return; fi
  if [ "$target" = KERNEL ]; then gradle :tests-kernel:integrationTest; return; fi
  resolve_module "$target" || return
  local p; p="$(tests_project "$M" integration)"
  [ -z "$p" ] && { say "no integration test project for $M (tests/modules/$M/integration/build.gradle.kts missing)"; return 3; }
  gradle "$p:test"
}

gate_coverage() {
  local target="$1" rc
  if [ -z "$target" ]; then gradle gateCoverage
  elif [ "$target" = KERNEL ]; then gradle moduleCoverage-building-blocks
  else resolve_module "$target" || return; gradle "moduleCoverage-$M"
  fi
  rc=$?
  local t
  for t in $(grep -oE 'moduleCoverage-[a-z-]+ SKIPPED' "$LOG" | awk '{print $1}'); do
    say "coverage: $t skipped - 0 production classes in domain + application, nothing to verify"
  done
  return $rc
}

gate_locked() {
  local entries
  entries="$(grep -vE '^[[:space:]]*(#|$)' "$LOCK_FILE" 2>/dev/null)"
  if [ -z "$entries" ]; then
    say "locked: 0 locked files in build/locks/tests.lock (nothing locked yet)"
    return 0
  fi
  local rc=0 n
  n="$(echo "$entries" | wc -l | tr -d ' ')"
  # 1. every locked file still has its hash
  if ! (cd "$ROOT" && echo "$entries" | sha -c --quiet -) >>"$LOG" 2>&1; then
    say "locked: hash mismatch or missing file:"
    (cd "$ROOT" && echo "$entries" | sha -c - 2>&1 | grep -v ': OK$') | tee -a "$LOG"
    rc=1
  fi
  # 2. no new, unlocked files inside a locked root
  # (set difference via comm on sorted temp files: no early-exit pipe like grep -q, which
  #  breaks under pipefail when the writer gets SIGPIPE)
  local root file locked_list found_list
  locked_list="$(mktemp)"; found_list="$(mktemp)"
  echo "$entries" | awk '{print $2}' | LC_ALL=C sort -u >"$locked_list"
  for root in $(grep -E '^# lock-root ' "$LOCK_FILE" | awk '{print $3}'); do
    (cd "$ROOT" && find "$root" \( -type d \( -name bin -o -name build -o -name out \) -prune \) -o -type f ! -name '.DS_Store' -print) >>"$found_list"
  done
  while IFS= read -r file; do
    [ -n "$file" ] || continue
    say "locked: new file not in lock: $file"; rc=1
  done < <(LC_ALL=C sort -u "$found_list" | LC_ALL=C comm -23 - "$locked_list")
  rm -f "$locked_list" "$found_list"
  # 3. no disabled / assumed-away tests
  local files=() p
  while IFS= read -r p; do [ -f "$ROOT/$p" ] && files+=("$ROOT/$p"); done < <(echo "$entries" | awk '{print $2}')
  if [ ${#files[@]} -gt 0 ]; then
    local bad; bad="$(forbidden_markers "${files[@]}")"
    if [ -n "$bad" ]; then say "locked: disabled/assumed-away tests:"; say "$bad"; rc=1; fi
  fi
  [ $rc -eq 0 ] && say "locked: $n files verified"
  return $rc
}

gate_lock() {
  local target="$1"
  [ -z "$target" ] && { say "lock needs a target: BC-NN, KERNEL, ARCH or SYSTEM"; return 64; }
  local root; root="$(lock_root_of "$target")"
  [ -z "$root" ] && { say "unknown target $target"; return 2; }
  [ -d "$ROOT/$root" ] || { say "no folder $root"; return 2; }
  local files=() f
  while IFS= read -r f; do [ -n "$f" ] && files+=("$f"); done < <(cd "$ROOT" && find "$root" \( -type d \( -name bin -o -name build -o -name out \) -prune \) -o -type f ! -name '.DS_Store' -print | sort)
  local java=()
  for f in "${files[@]}"; do [[ "$f" == *.java ]] && java+=("$ROOT/$f"); done
  if [ ${#java[@]} -gt 0 ]; then
    local bad; bad="$(forbidden_markers "${java[@]}")"
    if [ -n "$bad" ]; then say "lock refused: disabled/assumed-away tests:"; say "$bad"; return 1; fi
  fi
  local tmp; tmp="$(mktemp)"
  if [ -f "$LOCK_FILE" ]; then # keep other roots
    grep -vE "^# lock-root $root( |$)" "$LOCK_FILE" | awk -v r="$root/" '!(index($2, r) == 1)' >"$tmp"
  fi
  echo "# lock-root $root $(date -u +%Y-%m-%dT%H:%M:%SZ) $target" >>"$tmp"
  for f in "${files[@]}"; do (cd "$ROOT" && sha "$f") >>"$tmp"; done
  mv "$tmp" "$LOCK_FILE"
  say "lock: ${#files[@]} files under $root recorded in build/locks/tests.lock"
}

gate_red() {
  local target="$1" tasks=() dirs=() k p
  [ -z "$target" ] && { say "red needs a target: BC-NN or KERNEL"; return 64; }
  if [ "$target" = KERNEL ]; then
    tasks=(:tests-kernel:test --rerun :tests-kernel:integrationTest --rerun)
    dirs=("$ROOT/out/tests-kernel/test-results")
  else
    resolve_module "$target" || return
    for k in acceptance integration; do
      p="$(tests_project "$M" "$k")" || continue
      tasks+=("$p:test" --rerun); dirs+=("$ROOT/out/tests-$M-$k/test-results")
    done
    [ ${#tasks[@]} -eq 0 ] && { say "red: no locked test projects for $M"; return 1; }
  fi
  rm -rf "${dirs[@]}"
  gradle "${tasks[@]}" --continue
  local grc=$? t f e s
  read -r t f e s <<<"$(junit_counts "${dirs[@]}")"
  if [ "$t" -eq 0 ]; then
    if grep -qE 'compile(Test|IntegrationTest)Java.*FAILED' "$LOG"; then
      say "red: RED by compilation (locked tests do not compile against production code yet); check in the log that the missing symbols are the expected ones"
      return 0
    fi
    say "red: 0 tests found - nothing is red"; return 1
  fi
  local passed=$((t - f - e - s))
  say "red: $t tests, $f failures, $e errors, $s skipped, $passed passing (gradle exit $grc)"
  if [ "$passed" -gt 0 ]; then
    say "red: tests that already pass:"
    find "${dirs[@]}" -name 'TEST-*.xml' -print0 | xargs -0 awk '
      function flush() { if (tc != "" && ok) print tc; tc = "" }
      /<testcase / { flush(); match($0, /name="[^"]*"/); n = substr($0, RSTART+6, RLENGTH-7);
                     match($0, /classname="[^"]*"/); c = substr($0, RSTART+11, RLENGTH-12);
                     tc = "  " c " > " n; ok = 1; if ($0 ~ /\/>[[:space:]]*$/) flush() }
      /<failure|<error|<skipped/ { ok = 0 }
      /<\/testcase>/ { flush() }' | tee -a "$LOG"
    return 1
  fi
}

mutation_score() { # PIT mutations.xml -> "mutation: killed/total (score%)"
  [ -f "$1" ] || return 0
  local total killed
  total="$(grep -c '<mutation ' "$1")"
  killed="$(grep -c "<mutation detected='true'" "$1")"
  [ "$total" -gt 0 ] && say "mutation: $killed/$total killed ($((killed * 100 / total))%)"
}

gate_mutation() {
  local target="$1"
  [ -z "$target" ] && { say "mutation needs a target: BC-NN or KERNEL"; return 64; }
  if [ "$target" = KERNEL ]; then # building-blocks kernel + application, tests/kernel unit tests
    gradle :tests-kernel:pitest || return
    mutation_score "$ROOT/out/tests-kernel/reports/pitest/mutations.xml"
    return 0
  fi
  resolve_module "$target" || return
  local p; p="$(tests_project "$M" acceptance)"
  [ -z "$p" ] && { say "no acceptance test project for $M"; return 3; }
  gradle "$p:pitest" && { mutation_score "$ROOT/out/tests-$M-acceptance/reports/pitest/mutations.xml"; return 0; }
  local rc=$?
  grep -q 'No mutations found' "$LOG" && say "mutation: no mutations found - $M has no production code in domain + application yet"
  return $rc
}

# smoke: health + scripts/smoke.d/*.sh (00-flyway: module schemas migrated; 10.. one happy path per
# deployed module). SMOKE_KEEP=1 leaves the stack running. Host ports: POSTGRES_PORT/APP_PORT/...
# (compose overrides) when a local service holds the default port.
gate_smoke() {
  gradle :host:bootJar || return
  say "\$ docker compose up -d --build"
  (cd "$ROOT" && docker compose up -d --build) >>"$LOG" 2>&1 || { say "docker compose up failed (see log)"; return 1; }
  local code="000" i rc=0 n=0 s
  for i in $(seq 1 60); do
    code="$(curl -s -o /dev/null -w '%{http_code}' "$HEALTH_URL" || true)"
    [ "$code" = 200 ] && break
    sleep 3
  done
  say "smoke: GET $HEALTH_URL -> $code"
  [ "$code" = 200 ] || rc=1
  # one happy path per deployed module: executable scripts/smoke.d/*.sh (added per wave)
  for s in "$ROOT"/scripts/smoke.d/*.sh; do
    [ -x "$s" ] || continue
    n=$((n + 1))
    if BASE_URL="${HEALTH_URL%/actuator/health}" "$s" >>"$LOG" 2>&1; then say "smoke: $(basename "$s") PASS"
    else say "smoke: $(basename "$s") FAIL"; rc=1; fi
  done
  [ $n -eq 0 ] && say "smoke: 0 module happy paths (no scripts/smoke.d/*.sh yet)"
  if [ "${SMOKE_KEEP:-0}" != 1 ]; then (cd "$ROOT" && docker compose down) >>"$LOG" 2>&1; fi
  return $rc
}

# system: the tests/system suite (Phase 4 system / saga tests, T-SYS-##). Not part of unit,
# integration or all (root build.gradle.kts excludes tests-system). --rerun: never served from the
# Gradle cache or up-to-date checks, so a gate run always executes the suite. Takes no target.
gate_system() {
  local dir="$ROOT/out/tests-system/test-results"
  rm -rf "$dir"
  gradle :tests-system:test --rerun
  local rc=$? t f e s
  read -r t f e s <<<"$(junit_counts "$dir")"
  say "system: $t tests, $f failures, $e errors, $s skipped"
  if [ "$rc" -eq 0 ] && [ "$t" -eq 0 ]; then say "system: 0 tests ran"; return 1; fi
  if [ "$rc" -ne 0 ] && [ $((f + e)) -gt 0 ]; then
    say "system: failing tests:"
    find "$dir" -name 'TEST-*.xml' -print0 | xargs -0 awk '
      /<testcase / { match($0, /name="[^"]*"/); n = substr($0, RSTART+6, RLENGTH-7);
                     match($0, /classname="[^"]*"/); c = substr($0, RSTART+11, RLENGTH-12) }
      /<failure|<error/ { print "  " c " > " n }' | tee -a "$LOG"
  fi
  return $rc
}

gate_all() {
  local target="$1" g t
  for g in build arch locked unit integration coverage; do
    t="$target"; case $g in build|arch|locked) t="" ;; esac
    say "--- all: $g ${t}"
    "gate_$g" "$t" || { local rc=$?; say "all: stopped at $g"; return $rc; }
  done
}

run_gate() {
  local gate="$1" target="${2:-}"
  LOG="$LOG_DIR/${target:+$target.}${GATE_SLICE:+$GATE_SLICE.}$gate.log"
  : >"$LOG"
  say "[$(date -u +%Y-%m-%dT%H:%M:%SZ)] gate=$gate target=${target:-ALL}"
  "gate_$gate" "$target"
}

overall=0
while [ $# -gt 0 ]; do
  gate="$1"; shift
  case " $GATES " in *" $gate "*) ;; *) echo "unknown gate: $gate"; usage ;; esac
  target=""
  if [ $# -gt 0 ] && [[ "$1" =~ ^(BC-[0-9]{2}|KERNEL)$ ]]; then target="$1"; shift
  elif [ "$gate" = lock ] && [ $# -gt 0 ] && { [ "$1" = ARCH ] || [ "$1" = SYSTEM ]; }; then target="$1"; shift; fi # ARCH, SYSTEM: lock only
  run_gate "$gate" "$target"; code=$?
  if [ $code -eq 0 ]; then
    echo "GATE $gate PASS exit=0" | tee -a "$LOG"
  else
    echo "GATE $gate FAIL exit=$code" | tee -a "$LOG"
    overall=$code
    break
  fi
done
exit $overall
