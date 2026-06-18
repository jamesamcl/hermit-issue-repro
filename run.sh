#!/usr/bin/env bash
# Reproduce the HermiT role-automaton order-sensitivity issue with ROBOT.
#   https://github.com/EBISPOT/hermit-rs/pull/4
#
# misses.ofn and derives.ofn are identical except for IRI strings. ROBOT's
# bundled HermiT derives  M SubClassOf C  on one and silently drops it on the
# other. Requires `robot` on PATH (https://robot.obolibrary.org/). No ODK.
set -euo pipefail
cd "$(dirname "$0")"

check() {  # $1 = ontology file, $2 = local name of class M, $3 = local name of class C
  local f="$1" m="$2" c="$3" out="${1%.ofn}_reasoned.ofn"
  robot reason --reasoner hermit --input "$f" \
        --include-indirect true --axiom-generators "subclass" \
        --output "$out" 2>/dev/null
  if grep "SubClassOf" "$out" | grep "$m" | grep -q "$c"; then
    printf '  %-12s M SubClassOf C  ->  INFERRED (correct)\n'   "$f :"
  else
    printf '  %-12s M SubClassOf C  ->  MISSING  (incomplete)\n' "$f :"
  fi
}

echo "$(robot --version 2>&1 | head -1), reasoner = hermit"
echo "Two ontologies, identical axioms, IRIs renamed:"
check misses.ofn  MONDO_0005071 MONDO_0000001   # real OBO IRIs
check derives.ofn AAAA_M        AAAA_C           # opaque IRIs
