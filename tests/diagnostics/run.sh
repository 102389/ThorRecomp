#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
javac --release 11 -d "$tmp" app/DiagnosticStore.java app/DiagnosticTrace.java app/FrameTiming.java tests/diagnostics/DiagnosticTest.java
java -cp "$tmp" org.thorrecomp.gba.DiagnosticTest
