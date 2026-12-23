# notebooks

Worked examples of asking questions of aviation and geospatial data, each one a [Clay](https://scicloj.github.io/clay/) notebook whose every figure is computed when it renders.

## Read it in a browser

**[aircraft-noise.org/notebooks](https://aircraft-noise.org/notebooks/)** serves the rendered notebook, no checkout and no data needed.

That page is a committed artifact under `docs/`, re-rendered by hand, because rendering reads gigabytes of published data that no CI runner has. It carries the date it was rendered.

## The procedures notebook

Which arrivals and approaches an airport publishes, which fixes a procedure flies through, where an arrival hands off to an approach, and how any of it changed over a year.

The FAA republishes all of it every 28 days, so every question takes a date and the answer is what was valid that day.

![The BDEGA FOUR arrival into San Francisco](doc/bdega4.png)

```bash
clojure -M:procedures -m terminal-procedures     # writes target/terminal_procedures.html
```

It opens with the FAA's own chart for the BDEGA FOUR arrival, because the data means little until you have seen what it is a copy of, and then asks the same questions of the data: what San Francisco publishes, a procedure as a graph of its fixes, a restriction read off the leg rather than the fix, where arrivals meet approaches at three airports that answer differently, and how a year of republication changed an answer.

The questions are answered by `procedures`, whose surface is named for them rather than for ARINC 424. Reading the published data, from a file or from Postgres, is `cifp-source`'s job; decoding a record is [`arinc424`](https://github.com/aircraft-noise/arinc424)'s and the graph is `arinc424-procedure`'s.

### Drawing on a map

```bash
clojure -M:procedures:viz -m verify
```

Serves, waits for a browser, and draws BDEGA FOUR on a deck.gl map. It prints the port it bound; open that.

![BDEGA FOUR drawn on the map](doc/bdega4-map.png)

The fixes are the dark green points and the transitions the red lines. The basemap is Esri's World Light Gray Base rather than standard OpenStreetMap, so the procedure is the only colored thing on the page.

The `(comment ...)` block at the top of `dev/viz.clj` has the `browser/init` call to drive it from a REPL instead. `init` starts a shadow-cljs server and compiles, which is why the drawing code is behind its own alias.

A draw reaches whoever is connected, so one issued before the page is up returns normally and reaches nobody; `@(:connected-uids bctx)` says who is listening.

## Running a notebook

```bash
clojure -M:procedures:nrepl     # port chosen by the OS, written to .nrepl-port
clojure -M:procedures:db:nrepl  # plus the Postgres source
clojure -M:procedures:viz:nrepl # plus the deck.gl and Vega drawing namespace
```

One alias per notebook, carrying its own dependencies: the notebooks here share five coordinates and differ on some thirty, so a single dependency set would make each pay for all of them.

`AN_CONFIG` names an EDN file whose `[:cifp :release-basedir]` is the directory the data sits in and whose `[:cifp :db-spec]` is the host carrying the `cifp` schema, which is **not** the host the top-level `:db-spec` names. The libraries read no configuration; supplying it is the notebook's job.

## Reading one without the data

Rendering needs the published data on disk, gigabytes of it, so these are served as rendered HTML. Nothing in CI can regenerate them for the same reason.

## What each source cannot do

**Files** carry no validity ranges, so each file answers for one publication date and "when did this change" means reading many.

**Postgres** carries no `:record/source`, the raw 132 characters of a record, so nothing that reads a column position can be answered from it. It holds only what has been loaded, and it is not reproducible: a file is bytes that parse the same forever, while a table answers from whatever the last ingest left.

`cifp.conform/diff-sources` asks both the same question and reports every way they disagree. Further reading for the database side: [`datasets/faa/cifp`](https://github.com/aircraft-noise/datasets/tree/main/faa/cifp) is the ingester, [`database`](https://github.com/aircraft-noise/database) holds the read accessors, and [`definitions`](https://github.com/aircraft-noise/definitions) holds the column schemas.

## License

[MIT License](LICENSE) (c) 2026 Clark Communications Corporation
