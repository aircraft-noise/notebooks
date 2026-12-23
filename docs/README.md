# docs

GitHub Pages serves this directory. `index.html` is the procedures notebook as rendered on the date in the banner at its top.

IT IS A COMMITTED ARTIFACT AND NOTHING IN CI REGENERATES IT. Rendering reads gigabytes of published data from disk, so a runner cannot produce this file. Re-render it by hand after changing the notebook:

```bash
clojure -M:procedures -m terminal-procedures
cp target/terminal_procedures.html docs/index.html
cp -R target/terminal_procedures_files docs/
```

The notebook pins the date it asks about, so re-rendering it is comparable to the last render and a figure that moves means the data moved.
