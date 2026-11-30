#!/usr/bin/env bash
# gate.sh — single entry point for every build gate (BUILD_ORCHESTRATOR.md §6).
#
# STUB. The platform-engineer replaces the body of each gate in Phase 1.1,
# once the Target Stack (build/questions.md Q-STACK-*) is decided.
# Until then every gate FAILS on purpose, so nothing can be marked as passed.
#
# Usage: scripts/gate.sh <gate> [BC-NN|KERNEL] [<gate> ...]
# Every run ends with:  GATE <name> <PASS|FAIL> exit=<code>

set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LOG_DIR="$ROOT/build/gates"
mkdir -p "$LOG_DIR"

GATES="build unit arch integration coverage locked red lock mutation all smoke"

usage() {
  echo "usage: $0 <gate> [BC-NN|KERNEL] [<gate> ...]"
  echo "gates: $GATES"
  exit 64
}

[ $# -eq 0 ] && usage

run_gate() {
  local gate="$1" target="${2:-}"
  local log="$LOG_DIR/${target:+$target.}$gate.log"
  {
    echo "[$(date -u +%Y-%m-%dT%H:%M:%SZ)] gate=$gate target=${target:-ALL}"
    echo "NOT IMPLEMENTED: gate.sh is a stub until Phase 1.1 (platform-engineer)."
  } > "$log"
  cat "$log"
  return 2
}

overall=0
while [ $# -gt 0 ]; do
  gate="$1"; shift
  case " $GATES " in *" $gate "*) ;; *) echo "unknown gate: $gate"; usage ;; esac
  target=""
  if [ $# -gt 0 ] && [[ "$1" =~ ^(BC-[0-9]{2}|KERNEL)$ ]]; then target="$1"; shift; fi
  run_gate "$gate" "$target"; code=$?
  if [ $code -eq 0 ]; then
    echo "GATE $gate PASS exit=0"
  else
    echo "GATE $gate FAIL exit=$code"
    overall=$code
    break
  fi
done
exit $overall
