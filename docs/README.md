# docs

GitHub Pages serves this directory. `index.html` is the procedures notebook as rendered on the date in the banner at its top.

IT IS A COMMITTED ARTIFACT AND NOTHING IN CI REGENERATES IT. Rendering reads a CIFP cycle from disk, 1.55 GB per cycle and more for the history section, so a runner cannot produce this file. Re-render it by hand after changing the notebook:

```bash
clojure -M:procedures -m terminal-procedures
cp target/terminal_procedures.html docs/index.html
cp -R target/terminal_procedures_files docs/
```

The figures in it were computed against the cycle named in the notebook's own text, so they are what that cycle said on the day it was rendered rather than what the current cycle says.
