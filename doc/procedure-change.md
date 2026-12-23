# What it means for a procedure to change

"Has this procedure changed?" is seven questions. They have different causes, different evidence, and two of them are not what the asker usually means.

| | change | detected by |
|---|---|---|
| 1 | exists or not | the procedure appearing or vanishing from a cycle |
| 2 | revision identity | the digit: SERFR2 to SERFR3 |
| 3 | fix set | a waypoint added or dropped |
| 4 | topology | same fixes, rerouted |
| 5 | transition set | an entry or exit transition added or removed |
| 6 | leg attributes | altitude, speed, path termination, fly-over, RNP |
| 7 | fix geometry | the waypoint itself moved |

**The revision digit is a claim, not a description.** It says the FAA thinks something changed; it does not say what, and a procedure can be renumbered for a rename that moves nothing. Treat it as an index to check, not an answer.

**Fix geometry is not a change to the procedure at all, as published.** If a waypoint moves, the text is byte-identical and nobody bumps a revision, but aircraft fly somewhere else. Whether that counts depends on whether you care what was published or where the airplanes went.

## Three ways to ask, and they give different answers

Worked on SERFR into KSFO over the whole corpus, 2017-01-05 onward. Each was run against both the cycle files and Postgres, and the two agree.

### The FAA's own account: three periods

```clojure
(source/history src :legs {:airport "KSFO" :procedure-prefix "SERFR"} from to)
;;=> SERFR2  2017-01-05 .. 2018-03-01
;;   SERFR3  2018-03-29 .. 2019-11-07
;;   SERFR4  2019-12-05 .. current
```

### What it says to fly: also three periods, same boundaries

Comparing the legs themselves, with the revision digit excluded and with the magnetically-drifting fields excluded, because a magnetic course moves with the field rather than with a decision:

```clojure
(defn substance [legs]
  (->> legs
       (map (fn [l] {:transition (:procedure/transition-id l)
                     :seq        (:procedure/sequence-num l)
                     :fix        (:procedure/fix-id l)
                     :path-term  (:procedure/path-termination l)
                     :alt-desc   (:procedure/alt-description l)
                     :alt1       (procedure/parse-alt (:procedure/alt1 l))
                     :alt2       (procedure/parse-alt (:procedure/alt2 l))
                     :speed      (procedure/parse-speed (:procedure/speed-limit l))}))
       (sort-by (juxt (comp str :transition) :seq))
       vec))

(source/history src :legs {:airport "KSFO" :procedure-prefix "SERFR"} from to substance)
```

Three periods on the same boundaries, which answers an empirical question worth knowing: for SERFR, **nothing changed inside a revision in ten years**. The digit was a sufficient index. That is not guaranteed and is worth re-checking per procedure.

Altitudes and speeds are **parsed** rather than compared as published strings. A file says `FL200` and `06000` where a value reconstructed from stored meters says `20000` and `6000`; both parse alike and only the spelling differs, so comparing the strings would report a change that is not one.

### Where the airplane goes: two periods

```clojure
(source/history src :path {:airport "KSFO" :procedure-prefix "SERFR"} from to)
;;=> 2017-01-05 .. 2018-03-01    8 positions
;;   2018-03-29 .. current       6 positions
```

`:path` is the third entity `history` takes, beside `:legs` and `:fixes`, and its
default extract drops the fix names and keeps the coordinates. Dropping the names
is the point: a revision that renames a fix where it stands changes the legs and
not the path.

One boundary, not two. **The 2019 revision moved nothing.**

## What actually happened to SERFR

### 2018-03-29: the arrival is truncated

SWELS and MENLO are dropped. The procedure had run to MENLO at 4,000 ft; it now ends at EDDYY at 6,000 ft, two fixes earlier and 2,000 ft higher. NARWL is added between EPICK and EDDYY at or above 8,000 with a 240 kt limit, filling a 15,000-to-6,000 gap. The common route and RW28B transition, which had met at WWAVS, collapse into a single route.

This is the only change to the ground track in ten years.

### 2019-12-05: a rename that moved nothing

NARWL becomes FOLET at `37.274781, -122.079294`, NARWL's own position to seven decimals; NARWL no longer exists. Speed limits come off WWAVS, EPICK and EDDYY. The single route moves back inside an RW28B transition.

An aircraft flew the identical ground track on 2019-12-04 and 2019-12-05.

### What never changed

`SERFR` to `NRRLI` to `WWAVS` to `EPICK` is identical throughout: same fixes, same order, same altitude windows of 20,000, 19,000-15,000 and 15,000-10,000. Every change is from EPICK inward, in the descent, rather than on the arrival from the south.

And **no fix ever drifted under the procedure**. Had one moved, the geometry would show a boundary the text does not. It does not.

## Determining the ground track

Three things, and the third is the one that is easy to get wrong.

1. The legs in sequence, sorted by transition then sequence number.
2. Each leg's fix resolved to a position. An identifier is not unique: 18 airports publish a runway named `RW19L`, and a fix identifier repeats across regions, so resolution has to be scoped.
3. **Resolved as of that cycle, not as of today.** A fix's position is validity-ranged. Resolving against current positions answers what today's chart would look like carrying an old fix list, which is nobody's question, and it hides the one case only this detects: a fix moving under an unchanged procedure.

`source/flown-path` does all three.

```clojure
(source/flown-path src {:airport "KSFO" :procedure-prefix "SERFR"} date)
;;=> [{:fix "SERFR" :lat 36.068306M :lon -121.364664M}
;;    {:fix "NRRLI" :lat 36.495600M :lon -121.699400M}
;;    ...]
```

## Two limits

**A leg that terminates on a condition has no position.** `CA` ends at an altitude and `VI` at an intercept, so those legs come back with nil coordinates. SERFR is clean, being all `IF` and `TF`, but most procedures are not: over one cycle, **10,973 of 14,308 procedures carry at least one such leg**, 16,011 legs in all. `cifp.procedure_path` splits a path at the gap rather than drawing a line nothing flew; `flown-path` reports the nil and leaves the choice to the caller.

**This is lateral only.** The 2018 change raised the floor at the terminus by 2,000 ft while leaving the remaining ground track identical. An altitude or speed change alters what is flown without moving the track, and only the `substance` comparison sees it.
