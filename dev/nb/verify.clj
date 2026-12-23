(ns nb.verify
  "Bring the drawing stack up and leave it serving, so a browser can be checked
  against it.

  `clojure -M:viz -m nb.verify`

  THIS LIVES IN THE REPOSITORY BECAUSE A COPY IN /tmp CANNOT INHERIT A FIX.
  It was a scratch script until 2026-12-21, and on the run that followed the
  commit setting the port to 4019 it served on 4004 instead: the committed call
  site had the port and the script that actually ran was an older copy. A
  verification that drifts from what it verifies reports on something else, in
  the same way that a docstring drifts from its code, and here it put a run on
  the one port peers contend for.

  WHAT A PASSING RUN LOOKS LIKE, in the browser, in this order:

    ownership   #browjure-process dataset, identitySource read FIRST. Only
                `socket` means pid and cwd describe the process attached now,
                and cwd is what says whose server it is. Checking this before
                anything else is the whole lesson of 2026-12-21, when an
                afternoon of measurements described a peer's process.
    size        the canvas has a real size, not merely a presence. A container
                with no height yields a 1264 by 1 canvas, zero console errors
                and a blank page that passes every check phrased as `is it
                there`.
    render      the scene draws, confirmed by looking at the image rather than
                by its presence.
    viewport    zoom, then wait for a redraw: the screenshot must be
                byte-identical across it, and different from the default view.
    staleness   kill the server; identitySource must become `stale` rather
                than keep reporting a pid that is now dead.

  A CHECK THAT CANNOT FAIL IS A DECORATION, NOT A WEAK CHECK. The cifp-source
  session found two of these in the test of its own defining property:
  `(is (some? (resolve 'cifp.source/file-source)))`, which cannot fail because
  a namespace that will not load takes the test file with it, and
  `(is (some? (->DbSource conn)))`, because a record constructor does not
  return nil. Both stood in for behaviour and asserted nothing. The version
  here was asserting that this repository's analysis functions still worked by
  resolving their vars, which is presence where behaviour was wanted.

  NOTHING IN THIS NAMESPACE ASSERTS, which is the honest description of it: it
  serves and draws, and every check below is run by hand against the page.
  A figure is evidence only when it matches one recorded BEFORE the change,
  which is the difference between a smoke test and a regression test. 613 legs
  and 39 name/type pairs at KSFO are those figures here; a non-zero count
  proves the call returned and nothing more.

  CHECK EACH INSTRUMENT AGAINST A KNOWN STATE BEFORE TRUSTING IT ON AN
  UNKNOWN ONE. Every false pass this protocol has produced came from an
  instrument that was not reporting, read as a thing that was not wrong.

    screenshots   delete the target FIRST, and treat an absent file as a
                  failure. `spel` often writes nothing and exits 0, which
                  leaves the previous run's file in place, so a size check
                  reports that one and reads as a pass. Four `drew:yes` lines
                  once came from images taken nine hours earlier, under a
                  basemap that had since been replaced. Never take a byte
                  count as evidence a picture was made; take the mtime, and
                  then look at it.
    console       count the entries before reading an error count. The buffer
                  is frequently empty here, and `errors: 0` over an empty
                  buffer is absence of DATA, which reads exactly like absence
                  of errors. It has also answered `0` against no page loaded
                  at all.
    the tool      `spel` exits 0 whether or not it failed, so redirecting its
                  output hides a browser error completely and an `&&` chain
                  never breaks. Read what it prints. See procw-aup.

  It draws rather than exits so the browser has something to look at, and it
  redraws on an interval so a redraw can be observed without a REPL."
  (:require
   [org.browjure.deck.plugin]
   [org.browjure.server :as browser]
   [org.browjure.vega.plugin]
   [arinc424.procedure :as procedure]
   [cifp.source :as source]
   [nb.viz :as viz]
   [tick.core :as t]
   [util.config]))

(def ^:private redraw-interval-ms 10000)

(defn- config []
  (-> :an-config
      util.config/get-edn-file-from-env-var
      util.config/resolve-env-var-values))

(defn -main
  "Serve, draw a procedure, and keep redrawing it.

  THE PORT IT PRINTS IS THE PORT IT GOT, which is not always the port it asked
  for: browjure increments past a taken one. Point a browser at what this
  prints rather than at `viz/default-port`, and `init` returns the same value
  at [:server :port] for a caller that wants it in code."
  [& _]
  (let [ctx   (config)
        bctx  (browser/init
               {:server  {:port viz/default-port}
                :basemap viz/muted-basemap
                :plugins {:vega org.browjure.vega.plugin/plugin
                          :deck (assoc org.browjure.deck.plugin/plugin
                                       :mapbox-token (get-in ctx [:mapbox :token]))}})
        bound (get-in bctx [:server :port])
        src   (source/file-source (get-in ctx [:cifp :release-basedir]))
        date  (t/date "2026-11-26")
        legs  (source/legs src {:airport "KSFO" :procedure-ident "BDEGA4"} date)
        graph (procedure/graph-from legs (source/reference-index src legs date))]
    (println "verify: bound port" bound "| asked for" viz/default-port)
    (println (str "verify: open http://127.0.0.1:" bound
                  " and read #browjure-process first"))
    ;; A draw sent before a browser connects succeeds and reaches nobody:
    ;; echo-to-clients with no clients is a silent no-op.
    (loop []
      (when (empty? (:any @(:connected-uids bctx)))
        (Thread/sleep 2000)
        (recur)))
    (println "verify: a client is connected, drawing")
    (loop []
      (viz/draw-procedure bctx graph)
      (Thread/sleep redraw-interval-ms)
      (recur))))
