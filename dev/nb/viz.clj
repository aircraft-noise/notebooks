(ns nb.viz
  "Draw procedures on a deck.gl map and charts through Vega, in a browser the
  REPL drives.

  NOT ON THE DEFAULT CLASSPATH, and that is the point of the `:viz` alias.
  `clojure -M:viz:repl` is how to get here.

  REQUIRING THIS NO LONGER STARTS A COMPILER, and it used to.
  `org.browjure.server` required `org.browjure.build`, whose top level called
  `shadow.cljs.devtools.server/start!`, so a bare `require` began a shadow-cljs
  server before any call was made. browjure 0.3.1 moved the path values out and
  resolves the compiler functions on use; the server starts when `init` runs
  instead. Verified here on the 0.3.x releases: a bare require leaves nothing
  listening on 9630.

  THE ALIAS REMAINS SEPARATE ANYWAY, because `init` still starts that server and
  compiles, which is seconds of work and a listening port that the analysis
  namespaces have no use for.

  NOTHING IS INSTALLED AND NOTHING IS WRITTEN INTO THE REPOSITORY. Every
  JavaScript dependency is a CDN global as of the 0.3.x releases, so there is no
  `yarn add`, no `package.json` and no `node_modules`. The compiled bundle goes
  to `target/browjure/js` and is served from there rather than off the
  classpath, which is why `:viz` no longer carries `resources`.

  `visualize` IS A THREE-ARGUMENT MACRO. Its middle argument is a `let`-style
  binding vector resolved in the browser; the draws here compute their data in
  the REPL and ship it whole, so it is empty. `icon-layer` and `line-layer` are
  macros too, in `controlled-layers`, and serialize the function-valued props
  these pass.

  `erase` TAKES THE CONTEXT, and the three call sites here always passed it: the
  `ArityException` they raised was `deck.visualize/erase` calling
  `org.browjure.server/run` with one argument where it takes two, and side
  effects in a lazy `for` that nothing realized. Both were present from
  2020-06-06 and are fixed in `org.browjure/deck` 0.1.7-SNAPSHOT.

  TWO `#_` BLOCKS WERE DELETED RATHER THAN PORTED. They called
  `browjure.server/control` and `wrap-prop-fns`, which exist in no version of
  that namespace, old or renamed, so they described an API that never was and
  would have cost a reader an afternoon to find that out. If anyone wants those
  controls back, `org.browjure.deck.controlled-layers` is the live replacement
  and serializes prop functions by construction. NOT
  `org.browjure.material-ui.controlled-components`, which an earlier version of
  this docstring named beside it: that artifact stops at 0.2.0, so it has no
  release on the line this alias pins, and @material-ui/core is deprecated
  upstream."
  (:require
   [org.browjure.server :as browser]
   [org.browjure.vega.plugin]
   [org.browjure.deck.visualize :as dviz]
   [org.browjure.deck.plugin]
   [arinc424.procedure :as procedure]
   [util.config]))


(def default-port
  "The browjure HTTP port this repository ASKS for.

  Not browjure's default 4004, which is shared with other sessions on this
  machine and is the one port in the stack two of them can fight over: shadow's
  dashboard increments past a held port across projects and refuses a second
  instance within one, while http-kit does neither.

  A REQUEST AND NOT A FACT. browjure 0.3.4 increments past a taken port, so the
  port actually bound is the one `init` returns at [:server :port], and that is
  what a browser should be pointed at. `nb.verify` prints it."
  4019)


(def muted-basemap
  "Esri's World Light Gray Base, because the procedure is the data and the
  basemap is not.

  browjure's default is OpenStreetMap's standard style: green parkland,
  colored road classes and dense place labels. A red transition line and dark
  green waypoints drawn over that compete with all three, and a waypoint lands
  on top of a town name as often as not. This one is gray land, lighter water
  and faint roads, labelling water and major landmarks only, and it needs no
  account.

  THE PLACEHOLDER ORDER IS {z}/{y}/{x}, Esri's rather than the usual
  {z}/{x}/{y}. deck's TileLayer substitutes each placeholder wherever it
  appears, so the order is free, and getting it wrong yields tiles of the wrong
  place rather than an error.

  CARTO's light_all is the other keyless-LOOKING candidate and is not keyless:
  it answers 200 with a small PNG reading API KEY REQUIRED, indistinguishable
  from a working basemap in a network tab. Measured by the geo-grid session,
  2026-12-21, whose views this follows."
  {:provider    :osm
   :url         "https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/{z}/{y}/{x}"
   :attribution "Esri, HERE, Garmin, (c) OpenStreetMap contributors"})



;; `set-tooltip` and `set-path-value` below are resolved by browjure when it
;; compiles these forms for the browser, not by this namespace.
(declare set-tooltip set-path-value)


(comment

  ;; Start the browser and hand it the Vega and deck.gl plugins. `browser/init`
  ;; starts a shadow-cljs server and compiles the plugin bundles into
  ;; target/browjure/js, which is why this namespace is behind the :viz alias.
  ;; It installs nothing: every JavaScript dependency is a CDN global.
  (def context
    (-> :an-config
        util.config/get-edn-file-from-env-var
        util.config/resolve-env-var-values))

  ;; THIS REPOSITORY SERVES ON 4019 AND NOT ON browjure's DEFAULT 4004.
  ;; 4004 is shared, and a browjure process that loses a race for it simply
  ;; is not there: the browser reaches whichever server won, with nothing on
  ;; the page saying which, so a measurement silently describes someone else's
  ;; process. That cost an afternoon and produced a detailed bug report about
  ;; a release that had nothing wrong with it. Of the ports a browjure run
  ;; holds, this is the only contended one: shadow's dashboard and nREPL
  ;; increment or float past anything already there, and http-kit does not.
  ;; 4019 IS A REQUEST, NOT A FACT. browjure 0.3.4 increments past a taken
  ;; port, up to twenty, and the context it returns carries the port it
  ;; actually bound at [:server :port]. Read that rather than this number.
  ;;
  ;; Before trusting any browser measurement, ask the page whose process
  ;; served it, and read identitySource FIRST:
  ;;
  ;;   (document.getElementById "browjure-process") .dataset
  ;;   => {pid, port, bind, cwd, identitySource}
  ;;
  ;; Only `socket` means those values describe the process attached now.
  ;; `stale` means the connection closed and the pid may name a process that
  ;; is gone; sente does not reconnect, so a page held across a restart stays
  ;; stale until reloaded. `cwd` is the field that says WHOSE server it is,
  ;; which a pid alone does not answer.
  (def bctx
    (browser/init {:server {:port default-port}
                   :basemap muted-basemap
                   :plugins {:vega org.browjure.vega.plugin/plugin
                             :deck (assoc org.browjure.deck.plugin/plugin
                                          :mapbox-token
                                          (get-in context [:mapbox :token]))}
                   :preferred-browser-sh-path ["open" "-a" "Google Chrome"]}))

  (browser/launch! bctx)

  )

(defn get-loi-position
  "A location of interest as the single-element data vector a deck.gl layer
  takes. The altitude the record carries is dropped: this places a marker on
  the map rather than in space.

  THE KEY IS `:position` BECAUSE THAT IS WHAT deck.gl READS. Its default
  accessor is `d.position`, so naming it that is what lets the layer go over
  with no function props at all."
  [{:keys [lat lon label]}]
  [{:position [(float lon) (float lat)]
    :name label}])


(defn draw-loi
  "Draw one location of interest as a point on the map.

  THIS USED `dviz/visualize` AND COULD NOT HAVE WORKED. Its props named
  `location` and `loi`, locals of this function, inside a macro that ships its
  body as source for the browser to evaluate, so they arrived there as free
  symbols. It compiled because the macro quotes, which is why the defect
  survived: nothing resolves a quoted symbol until the browser tries to. See
  `draw-waypoints` for the mechanism this uses instead."
  [bctx {:keys [location] :as loi}]
  (dviz/draw
   bctx
   {:id (str (name location) "-loi")
    :layer-type :scatterplot-layer
    :data (get-loi-position loi)
    :pickable true
    :getFillColor [20 70 200]
    :getRadius 1500
    :radiusMinPixels 5
    :radiusMaxPixels 14}))


(defn draw-gbas-slms
  [bctx ms]
  (doseq [slm-loc (-> ms (select-keys [:taylor :alta-mesa :briones :bhcdc :tcr :jcla :walter-hayes :ross :meredith-cole :shuman]) vals)]
    (draw-loi bctx slm-loc)))


(defn get-waypoint-position
   [p w]
   (let [attrs (procedure/get-waypoint-attrs p w)]
     ;; [(float (:lon attrs)) (float (:lat attrs)) (get attrs :alt 0)]))
     [(float (:lon attrs)) (float (:lat attrs))]))


(defn get-waypoint-positions
  [g]
  (vec (for [waypoint (procedure/waypoints g)
             :let [attrs (procedure/get-waypoint-attrs g waypoint)
                   ;; position [(float (:lon attrs)) (float (:lat attrs)) (get attrs :alt 0)]]]
                   position [(float (:lon attrs)) (float (:lat attrs))]]]
         {:position position
          :name (:name attrs)})))


(defn format-line-positions
  [[source target]]
  {:sourcePosition source :targetPosition target})


(defn get-path-transitions
  [procedure path]
  (->> path
       (map (partial get-waypoint-position procedure))
       (partition 2 1)
       (map format-line-positions)))


(defn get-procedure-transitions
  [procedure]
  (->> procedure
       procedure/enumerate-disjoint-paths
       (mapcat (partial get-path-transitions procedure))
       vec))


(defn draw-waypoints
  "Draw a procedure's waypoints as points on the map.

  `dviz/draw` AND NOT `dviz/visualize`. The deck plugin keeps an `active-layers`
  atom keyed by id, adds to it on `draw`, removes on `erase`, and rerenders a
  deck that already carries the controller, the view state and the basemap, so
  a layer needs no container of its own. `visualize` is the other door: it
  sends a form that replaces the whole view and needs a `deck-component` around
  the layers.

  NO PROP IS A FUNCTION, DELIBERATELY. A function prop has to cross as a transit
  tagged value for sci to evaluate browser-side, and none is needed: deck.gl's
  default accessors read `d.position`, `d.sourcePosition` and
  `d.targetPosition`, which is the shape `get-waypoint-positions` and
  `get-procedure-transitions` produce, and a constant is a legal accessor, so
  colors and sizes pass as numbers."
  [bctx procedure]
  (dviz/draw
   bctx
   {:id (str (:procedure/id (meta procedure)) "-waypoints")
    :layer-type :scatterplot-layer
    :data (get-waypoint-positions procedure)
    :pickable true
    :getFillColor [0 90 40]
    :getRadius 1200
    :radiusMinPixels 4
    :radiusMaxPixels 12}))


(defn erase-waypoints
  [bctx procedure]
  (dviz/erase bctx (str (:procedure/id (meta procedure)) "-waypoints")))


(defn draw-transitions
  "Draw a procedure's transitions as lines between consecutive fixes."
  [bctx procedure]
  (dviz/draw
   bctx
   {:id (str (:procedure/id (meta procedure)) "-transitions")
    :layer-type :line-layer
    :data (get-procedure-transitions procedure)
    :pickable true
    :getColor [200 30 30]
    :getWidth 3
    :widthMinPixels 2}))


(defn erase-transitions
  [bctx procedure]
  (dviz/erase bctx (str (:procedure/id (meta procedure)) "-transitions")))


(defn draw-procedure
  [bctx procedure]
  (draw-transitions bctx procedure)
  (draw-waypoints bctx procedure))


(defn erase-procedure
  [bctx procedure]
  (let [procedure-name (:procedure/id (meta procedure))]
    (dviz/erase bctx
                (str procedure-name "-transitions")
                (str procedure-name "-waypoints"))))


(defn draw-procedure-map
  [bctx m]
  (reduce-kv (fn [rslt _ident graph]
               (conj rslt (draw-procedure bctx graph)))
             []
             m))

#_
(doseq [p (vals ksjcp)
        :when (procedure/star? p)]
  (println (procedure/get-name p))
  (erase-procedure bctx p)
  (Thread/sleep 2000))
