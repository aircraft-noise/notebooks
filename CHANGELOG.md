# Changelog

Dated rather than versioned: nothing here is published.

## 2026-12-23

- **procedures 0.2.1, cifp-source and cifp-conform 0.1.6, the arinc424 family at 0.42.0.** Every figure is unchanged, re-measured at these exact pins with the loaded jar versions read off `java.class.path` rather than taken from the coordinates. `arinc424-cycle` now resolves at 0.42.0 with the other two: it was pinned here a minor behind them, and pinning two of the three while the third arrived transitively is what let them diverge, since the three share a version upstream. `procedures` 0.2.1 and `cifp-source` 0.1.6 declare one arinc424 between them, so these pins agree with every POM in the chain.

- **cifp-source 0.1.5, cifp-conform 0.1.5 and the arinc424 family at 0.41.0.** Every figure the notebook publishes is unchanged: KSFO 613 legs, 39 name and type pairs and 33 junctions across 33 pairs, KATL 74 across 38, KJFK 9 of 10 at a navaid, KORD none, BDEGA FOUR 26 legs over the same 13 fixes in the same order, and LOZIT's 16,000 foot block. The one observable difference anywhere is that `reference-index` returns an `:airports` key, which the notebook never reads because it passes the index straight into `graph-from`. `procedures` 0.1.0 declares arinc424 0.39.0 and has no later release, so it now runs against a parser two minors newer than it was built with; `junction/junctions` and `airport/publishes` were measured under both pairs before the bump rather than after.

- **This repository.** The procedures notebook and the drawing code it uses, taken from the head of `procedures-workbench` without its history, which held a live Mapbox token in nine commits. That repository is archived; its changelog stays with it, because most of what it records is about code that has since moved to `arinc424`, `cifp-source` and `procedures` and is recorded again in each of them.
