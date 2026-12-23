(ns terminal-procedures
  "An airport's terminal procedures, as published on a given date.

    clojure -M:procedures -m terminal-procedures"
  (:require [clojure.string :as str]
            [scicloj.kindly.v4.kind :as kind]
            [arinc424.procedure :as a424]
            [cifp.source :as cifp]
            [procedures.airport :as airport]
            [procedures.junction :as junction]
            [procedures.source :as source]
            [loom.alg :as alg]
            [loom.graph :as lg]
            [loom.io :as lio]
            [util.config]
            [tick.core :as t]))

^:kindly/hide-code
(kind/hiccup
 [:style "
:root { --bs-body-font-size: 1.0625rem; --bs-body-color: #16191c; }
body { line-height: 1.6; }
.container { max-width: 52rem; }
h1, h2, h3 { color: #0d0f11; margin-top: 2.2rem; }
table { font-size: 0.97em; }
td, th { color: #16191c; }
"])

;; # Terminal procedures
;;
;; A **procedure** is a published route into or out of an airport: a **SID**
;; departs, a **STAR** arrives, an **approach** lands. Each is a sequence of
;; **legs**, and a leg names a **fix**, which is a named point in space.
;;
;; THE FAA REPUBLISHES ALL OF IT EVERY 28 DAYS, and procedures are added,
;; withdrawn and renumbered between one publication and the next. So every
;; question here takes a **date**, and the answer is what was valid that day.

;; ## What the data is a copy of
;;
;; This is the chart a pilot flies: the BDEGA FOUR arrival into San Francisco,
;; as the FAA publishes it.

^:kindly/hide-code
(kind/image (javax.imageio.ImageIO/read (java.io.File. "doc/bdega4-chart.png")))

;; Everything this notebook computes is on it. Four named routes in from
;; `AMAKR`, `LEGGS`, `MLBEC` and `MRRLO` converge at `BGGLO` and share one
;; path down through `LOZIT`, `BDEGA` and `CORKK` to `BRIXX`. Beside `LOZIT` are two
;; numbers, `16000` over `14000`, which is a block to stay between. Beside
;; `MLBEC` is `FL290`, a flight level rather than a height above sea level.
;; Beside `BDEGA` is `13000` with a bar under it, meaning at or below.
;;
;; CIFP is that chart as data, one line per leg. The questions below are the
;; ones the picture answers at a glance and a database does not.

;; ## Two sources, one question

;; `$AN_CONFIG` names an EDN file. The libraries read no configuration at all:
;; `cifp-source` takes a root path or a db-spec and `procedures` takes a
;; source, so knowing where the data is is the caller's job. Here that is
;; `[:cifp :release-basedir]`, and `[:cifp :db-spec]` is the host carrying the
;; `cifp` schema, which is not the host the top-level `:db-spec` names.

(def context
  (-> :an-config
      util.config/get-edn-file-from-env-var
      util.config/resolve-env-var-values))

(def src (source/files (get-in context [:cifp :release-basedir])))

;; PINNED, NOT `(t/today)`. A fixed date makes a re-render comparable to the
;; last one, so a figure that moves means the data moved.
(def date (t/date "2026-11-26"))

;; The dates this source can answer for, either side of it:

(kind/table
 {:column-names ["published" ""]
  :row-vectors  (for [d (source/dates src (t/date "2026-09-01") (t/date "2027-01-01"))]
                  [(str d) (if (= d date) "this walkthrough" "")])})

;; The other source is Postgres, and nothing downstream knows which it was
;; handed:
;;
;; ```clojure
;; (def src (source/database (-> context :cifp :db-spec)))   ; needs -M:db
;; ```

;; ## What SFO publishes

(def legs (cifp/legs src {:airport "KSFO"} date))

(def katl-legs (cifp/legs src {:airport "KATL"} date))

(kind/table
 {:column-names ["procedure" "type"]
  :row-vectors  (map (juxt :procedure/ident #(name (:procedure/kind %)))
                     (airport/publishes src "KSFO" date))})

;; ## Ask by family, not by name
;;
;; A SID or STAR identifier carries a revision digit, and it changes: SFO
;; published `BDEGA3` on 2021-12-02 and `BDEGA4` on 2026-11-26. Ask for the
;; family and let the date pick the revision. Naming the ident directly works
;; too, and throws if that exact one was not published on that date.

(def bdega-legs
  (cifp/legs src {:airport "KSFO" :procedure-prefix "BDEGA"} date))

(vec (keys (airport/revisions src "KSFO" date "BDEGA")))

;; ## A procedure as a graph
;;
;; A leg names its fix by identifier only, so a graph built from legs alone has
;; the right shape and nil coordinates. The reference index carries the
;; positions and names.

(def g
  (a424/graph-from bdega-legs
                        (cifp/reference-index src bdega-legs date)))

(vec (sort (a424/waypoints g)))

;; Drawn, with each arrow labelled by the transitions that produce it. The
;; four named routes come down their own fixes, carry all four names on the
;; one edge out of `BGGLO` where they converge, and the two runway
;; transitions share the arrows from `BDEGA` to `BRIXX`. Between them,
;; `LOZIT` to `BDEGA` is labelled `common`.
;;
;; **`common` MEANS EVERY TRANSITION, NOT NONE.** 424 leaves the transition
;; identifier blank on a leg flown whichever transition was used, and
;; `edge-transitions` reports that as `nil` INSIDE the set rather than as an
;; empty set: `#{nil}` is an edge belonging to all of them. The paths below
;; are the check, since each of the four reaches `BRIXX` through that edge.
;;
;; A pair that is not an edge answers `nil` instead of a set, which is the
;; other thing `nil` means here and the reason the two cases are read apart.

(defn edge-label
  [from to]
  (when-let [ts (a424/edge-transitions g from to)]
    (str/join "," (cond-> (vec (sort (remove nil? ts)))
                    (contains? ts nil) (conj "common")))))

;; DRAWN FROM A PLAIN DIGRAPH OF THE SAME EDGES, not from `g` itself, and the
;; reason is a rendering trap rather than a modelling one. `g` carries the
;; transitions as an edge attribute, `loom.io/dot-str` writes every attribute
;; it finds, and a Clojure set prints with quotes that DOT then escapes. This
;; page hands the result to a browser inside a JavaScript template literal,
;; which unescapes them again, so the graph silently fails to draw while the
;; same string rendered by the `dot` binary is fine. Labels come from the
;; function above, which reads `g`, so nothing is lost by drawing the copy.

(kind/graphviz
 (lio/dot-str (apply lg/digraph (lg/edges g)) {:edge-label edge-label}))

;; Each named transition's route to the end, which is what `common` asserts:

(kind/table
 {:column-names ["transition" "path to BRIXX"]
  :row-vectors  (for [e ["AMAKR" "LEGGS" "MLBEC" "MRRLO"]]
                  [e (str/join " " (alg/bf-path g e "BRIXX"))])})

;; A node carries what a fix has, and none of it differs by route:

(a424/get-waypoint-attrs g "BGGLO")

;; A restriction does differ by route, so it belongs to the leg and is read
;; from the leg. The key is `[transition sequence fix]`, which identifies a leg
;; where the fix does not: Atlanta's `I26R` crosses `BAMBU` at or above 5,000
;; arriving via `HAINZ` and at or above 4,000 via `ZELOW`, both published and
;; both true, so no single value on `BAMBU` could be either.

(kind/table
 {:column-names ["transition" "seq" "fix" "description" "altitude" "datum" "second bound" "speed"]
  :row-vectors  (for [[[trans sq fix] v] (sort-by (comp second key)
                                                  (a424/leg-restrictions bdega-legs))]
                  [(or trans "") sq fix
                   (:alt-description v)
                   (str (:alt-feet v)) (str (name (or (:alt-datum v) "")))
                   (str (:alt2-feet v)) (str (:speed v))])})

;; **Read the description before the altitude.** It is ARINC 424 5.29's code
;; for what the number means: `+` at or above, `-` at or below, `B` a block
;; between the two bounds. `LOZIT` above is a block between 16,000 and 14,000
;; rather than a restriction at 16,000, and blocks are common rather than
;; exceptional.
;;
;; The datum matters for the same reason. A **flight level** is a pressure
;; altitude on the 29.92 inHg setting, so above the transition altitude it is a
;; different height from a true altitude reading the same number. Those two
;; kinds appear in one table above and are not interchangeable.
;;
;; Nothing here is converted: altitudes are feet, speeds knots, positions
;; degrees, as published.

;; ## Graph queries

(kind/table
 {:column-names ["" "fixes"]
  :row-vectors  [["entered at" (str/join ", " (sort (a424/entry-waypoints g)))]
                 ["left at"    (str/join ", " (sort (a424/exit-waypoints g)))]]})

;; The disjoint paths are the shape of the thing: four transitions funnelling
;; into one common segment, which is what an arrival is.

(kind/table
 {:column-names ["path"]
  :row-vectors  (map (fn [p] [(str/join " -> " p)])
                     (a424/enumerate-disjoint-paths g))})

;; A **hold** is a published racetrack a flight can be told to fly at a fix.
;; `add-holds` draws one as a transition from a fix to itself, so a hold is a
;; self-loop rather than a separate thing to look up.

(defn- holding-fixes
  "The fixes `graph` publishes a hold at."
  [graph]
  (let [held (a424/add-holds graph)]
    (filter #(contains? (set (a424/waypoint-successors held %)) %)
            (sort (a424/waypoints held)))))

(kind/table
 {:column-names ["airport" "arrivals" "publishing a hold" "fixes held at"]
  :row-vectors  (for [[ap ls] [["KSFO" legs] ["KATL" katl-legs]]]
                  (let [stars (airport/publishes src ap date :arrival)
                        held  (for [{:procedure/keys [ident]} stars
                                    :let [hs (holding-fixes (a424/graph ls ap ident))]
                                    :when (seq hs)]
                                [ident hs])]
                    [ap (count stars) (count held)
                     (if (seq held)
                       (str/join ", " (distinct (mapcat second held)))
                       "none")]))})

;; It is an ordinary loom digraph, so loom's own functions work on it:

(vec (alg/shortest-path g "LEGGS" "BRIXX"))

(lg/successors g "BGGLO")

;; ## Where an arrival meets an approach
;;
;; A STAR and an approach are published separately, and a flight joins one to
;; the other at a shared fix.

(def ksfo-joins (junction/junctions src "KSFO" date))

(kind/table
 {:column-names ["arrival" "approach" "fix" "kind of fix"]
  :row-vectors  (map (fn [j] [(:from/ident j) (:to/ident j) (:fix/ident j)
                              (name (:fix/kind j))])
                     (take 5 ksfo-joins))})

;; A pair can meet at more than one fix. No SFO pair does, so every row above
;; is one pair. Atlanta's joins outnumber its pairs, which is what that looks
;; like:

(def katl-joins (junction/junctions src "KATL" date))

;; A shared fix is not always a waypoint. A **VHF navaid** is a published place
;; too, and procedures meet at those as readily. Neither of the airports above
;; shows it; New York does, where nine of ten junctions are at a navaid:

(kind/table
 {:column-names ["airport" "waypoint" "vhf" "other"]
  :row-vectors  (for [ap ["KSFO" "KATL" "KJFK"]]
                  (let [f (frequencies (map :fix/kind (junction/junctions src ap date)))]
                    [ap
                     (get f :waypoint 0)
                     (get f :vhf 0)
                     (reduce + 0 (vals (dissoc f :waypoint :vhf)))]))})

(kind/table
 {:column-names ["airport" "joins" "distinct pairs" "most fixes one pair shares"]
  :row-vectors  (for [[ap js] [["KSFO" ksfo-joins] ["KATL" katl-joins]]]
                  [ap
                   (count js)
                   (count (distinct (map (juxt :from/ident :to/ident) js)))
                   (apply max (map count (vals (group-by (juxt :from/ident :to/ident) js))))])})

;; The pairs that meet more than once:

(kind/table
 {:column-names ["arrival" "approach" "fixes"]
  :row-vectors  (->> katl-joins
                     (group-by (juxt :from/ident :to/ident))
                     (filter (fn [[_ es]] (> (count es) 1)))
                     (map (fn [[[from to] es]]
                            [from to (str/join ", " (map :fix/ident es))])))})

;; ### An empty answer is still an answer
;;
;; O'Hare publishes no joins at all, and that is correct rather than a fault:
;; its arrivals end where its approaches do not begin, because the handoff
;; there is by radar vector rather than at a published fix.

(def kord-legs (cifp/legs src {:airport "KORD"} date))

(let [arrivals   (airport/procedures src "KORD" date :arrival)
      approaches (airport/procedures src "KORD" date :approach)]
  (kind/table
   {:column-names ["" "fixes"]
    :row-vectors  [["arrivals end at"
                    (str/join ", " (sort (distinct (mapcat :procedure/exits (vals arrivals)))))]
                   ["approaches begin at"
                    (str/join ", " (sort (distinct (mapcat :procedure/entries (vals approaches)))))]
                   ["junctions" (str (count (junction/junctions src "KORD" date)))]]}))

;; ## On a map
;;
;; The same arrival over the ground, drawn with deck.gl on a muted basemap so
;; the procedure is the only coloured thing. `clojure -M:viz -m
;; verify` serves it live and interactively; this is a
;; capture of it.

^:kindly/hide-code
(kind/image (javax.imageio.ImageIO/read (java.io.File. "doc/bdega4-map.png")))

;; ## How did it change?
;;
;; `history` takes the entity you are asking about and an interval, and reports
;; the periods where the answer held, so an unchanged stretch collapses to one
;; row. The file source parses each publication in turn; Postgres answers from
;; validity ranges and is far faster.

(kind/table
 {:column-names ["from" "to" "procedures"]
  :row-vectors  (map (fn [{:keys [from to value]}]
                       [(str from) (str to) (str/join ", " (sort value))])
                     (cifp/history src :legs {:airport "KSFO" :procedure-prefix "BDEGA"}
                                     (t/date "2026-01-01") (t/date "2027-01-01")))})

(defn -main [& _]
  ((requiring-resolve 'scicloj.clay.v2.api/make!)
   {:source-path      "notebooks/terminal_procedures.clj"
    :hide-ui-header   true
    :hide-info-line   true
    :format           [:html]
    :base-target-path "target"
    :browse           false}))
