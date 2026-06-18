# HermiT role-automaton order-sensitivity — minimal repro

Reproduces the order-sensitivity reported in
[EBISPOT/hermit-rs#4](https://github.com/EBISPOT/hermit-rs/pull/4):

> "ROBOT/HermiT's construction is itself order-sensitive: it misses these
> entailments on the real OBO IRIs but derives them once the IRIs are renamed
> to opaque strings (logical axioms unchanged)."

The two ontologies here have **identical logical axioms** and differ **only in
their IRI strings**, yet HermiT derives the entailment on one and silently drops
it on the other.

## The ontology (same in both files)

```
a  SubPropertyOf  u
a o b  SubPropertyOf  a            # right-chain over b
Transitive(b)
InverseObjectProperties(u, ui)     # u has a declared inverse
C  EquivalentTo  some u.Z
M  SubClassOf    some a.Y1
Y1 SubClassOf    some b.Y2
Y2 SubClassOf    some b.Z
```

Valid entailment: **`M SubClassOf C`**

`M -a-> Y1 -b-> Y2 -b-> Z`; `b` transitive ⇒ `Y1 -b-> Z`; `a∘b ⊑ a` folds the
b-step into `a` ⇒ `M -a-> Z`; `a ⊑ u` ⇒ `M -u-> Z = C`.

The declared inverse `ui` is the trigger: it makes the role-automaton
construction enrich `u`'s automaton from its inverse, and whether the
chain-bearing sub-property `a` survives that step depends on iteration order
(here, IRI-string order). HermiT is **sound**, so the run that returns the
entailment proves it holds — making the other run an incompleteness bug.

## Files

| file            | IRIs                                            | `M ⊑ C` |
|-----------------|-------------------------------------------------|---------|
| `misses.ofn`    | real OBO (`BFO_0000050`, `RO_0004027`, `MONDO_*`, `UBERON_*`) | **missed**   |
| `derives.ofn`   | opaque (`example.org/AAAA_*`)                    | **derived**  |
| `OrderRepro.java` | OWL-API program that builds the ontology and also sweeps 8 renamings (4 derive, 4 miss) | — |

## Run with ROBOT

```sh
./run.sh
```

Expected output:

```
ROBOT version 1.9.10, reasoner = hermit
Two ontologies, identical axioms, IRIs renamed:
  misses.ofn :  M SubClassOf C  ->  MISSING  (incomplete)
  derives.ofn : M SubClassOf C  ->  INFERRED (correct)
```

`robot reason --reasoner hermit` materializes inferred subclass axioms. On
`derives.ofn` it adds `SubClassOf(AAAA_M AAAA_C)`; on `misses.ofn` the
corresponding `SubClassOf(MONDO_0005071 MONDO_0000001)` is never produced.

Requires [ROBOT](https://robot.obolibrary.org/) on PATH. No ODK required.

## `OrderRepro.java` (optional)

The Java source that generated `misses.ofn` / `derives.ofn` against a local
HermiT + OWL API build. It checks `isEntailed(M ⊑ C)` directly and runs a
prefix sweep showing the result flipping with IRI naming. To compile it you need
`org.semanticweb.hermit` and `owlapi-distribution` (4.2.x) on the classpath; the
ROBOT path above needs none of that.
