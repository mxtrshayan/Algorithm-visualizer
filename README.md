# Algo Studio

A complete JSP and Java Servlet algorithm visualizer with original Core Java algorithms, reversible execution traces, Excel input, and dataset-specific complexity analysis.

## Run on this Windows machine

From the project directory:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/run.ps1
```

Open **http://localhost:8080/algo-studio/**. The command builds, runs the tests, deploys the WAR, and starts Apache Tomcat in the foreground. Keep the terminal open. Stop with Ctrl+C, or run:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/stop.ps1
```

To start an already built WAR without rebuilding:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/run.ps1 -SkipBuild
```

## First setup on another Windows x64 machine

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/setup.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/run.ps1 -SkipBuild
```

Setup downloads Temurin Java 21, Maven 3.9.11, and Apache Tomcat 10.1.42 from their official distribution endpoints. It verifies new downloads, installs everything under `.tools`, configures a project-local Tomcat base under `.runtime/tomcat`, and resolves Maven dependencies into `.m2/repository`. No administrator privileges or permanent PATH changes are needed. Internet access is needed for the first setup. Tomcat listens on `127.0.0.1:8080`; its shutdown port is `8005`.

The PowerShell execution-policy flag applies only to the script process. If port 8080 is already occupied, stop the other service or edit the connector port in `.runtime/tomcat/conf/server.xml`. Setup recreates this generated configuration, so make custom changes after setup.

On macOS/Linux, install Java 21, Maven, and Tomcat 10.1, run `mvn verify`, and copy `target/algo-studio.war` to Tomcat's `webapps` directory. Use Tomcat's `bin/catalina.sh run` to start.

## Features

- Bubble, Selection, Insertion, Merge, Quick, and Heap Sort; Linear and Binary Search.
- Manual comma-separated integers, Java-generated random inputs, and Apache POI `.xls` / `.xlsx` imports.
- Animated bars with horizontal swaps, signed-value baselines, indexed array view, Merge/Quick recursion trees, a live heap tree, and an optional Binary Search decision tree.
- Play, Pause, Resume, Replay, previous/next, reset, speed, and arbitrary timeline scrubbing.
- Live Java execution with Stop, execution IDs, status-specific reports, and trace-backed partial state.
- Exact Java snapshots, synchronized pseudocode, explanations, active indices, visited values, and permanently settled values.
- Best/average/worst theoretical time, auxiliary space, justified input classifications, comparison/swap/write/iteration/recursive-call counters, independent execution timing, and an interactive reference growth chart.
- Light/dark themes, responsive layouts, locally bundled fonts, keyboard controls, field guide, and JSON trace export.
- JasperReports PDFs with step-scoped Java metrics, the displayed array state, an actual operations graph, and a trace-derived tree where applicable.
- “Use sorted result” explicitly promotes Java's output to the next input for Binary Search.
- The chart menu switches between theoretical growth and the actual operation totals from the selected execution.

## Input contract

The visualizer accepts **1–80 whole numbers**, each between **−1,000,000 and 1,000,000**. This deliberate limit retains every event and full snapshot for quadratic algorithms; no operations are sampled or discarded. The Core Java implementations also handle empty arrays, while the public UI/API requires at least one value.

Excel files are limited to **3 MB**. The first worksheet is read in row-major order. Blank cells are ignored. Numeric cells must contain whole numbers; text headers, formulas, dates, encrypted files, and invalid workbooks are rejected with readable errors. Numeric formulas are not evaluated silently.

Ready-to-use examples are in `examples/dataset.xls`, `examples/dataset.xlsx`, and `examples/manual.txt`.

Binary Search requires ascending input and returns a clear error on unsorted data. It may find any matching duplicate; Linear Search returns the first occurrence. Ascending-order validation is a separate **O(n)** preprocessing operation, excluded from the timed search. The UI never silently sorts search input.

## Metrics and mathematical conventions

| Metric | Meaning |
|---|---|
| Comparisons | Actual value predicates; loop-bound and index tests are excluded. Binary Search counts equality and direction predicates separately. |
| Swaps | Exchanges of two distinct array positions; self-exchanges are visualized but not counted as swaps. |
| Writes | Array assignments, including Merge Sort's buffer copies. Swaps contribute two writes. |
| Iterations | Executed loop bodies, including outer passes and merge-buffer copy loops. |
| Recursive calls | Every recursive-method invocation, including initial and base-case calls. |
| Execution time | The UI reports the instrumented Java trace run measured with `System.nanoTime()`. The compatibility `/api/execute` endpoint retains its mean of seven untraced runs after three warmups. |

The UI timing measures the actual traced run, including trace snapshots, counters, method calls, and explanatory-message construction; it excludes validation, JSON serialization, network transfer, and animation. The compatibility `/api/execute` timing excludes snapshots and remains the mean of seven untraced runs. Both are educational timings, not JMH benchmarks; small inputs are sensitive to JVM warmup, scheduling, and garbage collection.

Theoretical space excludes trace/history storage. The visualizer stores an entire array and state per event, so its own storage is **O(events × n)**. Merge Sort uses O(n) working memory. This implementation of Heap Sort uses **recursive heapify**, therefore **O(log n)** auxiliary stack space. With all equal values its early-return heapify admits linear work; for distinct values the standard best-case bound is O(n log n). Quick Sort uses the last element as its pivot and can take O(n²) time and O(n) stack space.

Mixed data is not labeled “average case” without a probability model. The analyzer identifies demonstrable cases: first-position Linear Search, first-midpoint Binary Search, ordered Bubble/Insertion inputs, strict descending worst cases, fixed Selection comparisons, and Quick Sort's exact maximum comparison count. The growth chart shows Java-calculated reference functions, **not fitted runtime measurements**. Its logarithmic display transform is a frontend plotting operation.

## Architecture

```text
src/main/java/studio/algo/
  model/Algorithm.java             Algorithm catalog and pseudocode
  algorithm/AlgorithmRunner.java   Eight original implementations
  trace/Trace.java                 Per-request snapshots, counters, call graph
  dataset/DatasetService.java      Validation, random generation, Apache POI
  analysis/ComplexityAnalyzer.java Theoretical and observed analysis
  report/PdfReportService.java    JasperReports execution PDFs
  report/ReportVisuals.java       Trace-derived PDF graph and tree images
  service/ExecutionService.java    Validation, timing, trace orchestration
  service/ExecutionJob.java        Per-session lifecycle, cancellation, and trace snapshots
  web/HomeServlet.java            JSP controller
  web/ApiServlet.java             JSON and multipart controllers
src/main/webapp/
  WEB-INF/views/studio.jsp         Presentation
  assets/studio.css               Responsive visual system and themes
  assets/studio.js                Playback, controls, SVG/DOM rendering only
src/test/java/studio/algo/         JUnit correctness and input tests
scripts/                          Setup, run, stop, test, browser QA
```

The synchronous Java service remains available for compatibility. The UI uses a session-bound execution job with a unique run ID; only that run's trace can be polled, stopped, or reported. Trace objects are request-local, and event arrays are cloned to make historical playback reliable. JavaScript does not implement sorting, searching, classifications, counters, or complexity functions. Gson is used only for JSON serialization. Apache POI is used only for Excel parsing. No Spring Boot, Python, frontend framework, sorting library, or built-in sorting/searching API is used.

To extend: add an algorithm catalog entry and pseudocode, implement it in `AlgorithmRunner` using the shared trace operations, add its analysis rules and correctness cases, and optionally add a specialized view. The sidebar and pseudocode populate automatically from the Java catalog.

## API

| Method | Endpoint | Fields |
|---|---|---|
| GET | `/algo-studio/api/algorithms` | None |
| POST | `/algo-studio/api/dataset` | `mode=manual`, `data=3,1,2` |
| POST | `/algo-studio/api/dataset` | `mode=random`, `size=12`, `min=5`, `max=90` |
| POST multipart | `/algo-studio/api/dataset` | `mode=excel`, `file=<workbook>` |
| POST | `/algo-studio/api/execute` | `algorithm=bubble`, `data=3,1,2`, optional search `target=2` |
| POST | `/algo-studio/api/start` | `algorithm=bubble`, `data=3,1,2`, optional search `target=2` |
| GET | `/algo-studio/api/poll` | `executionId=<id>`, optional event cursor `from=0` |
| POST | `/algo-studio/api/stop` | `executionId=<id>` |
| POST | `/algo-studio/api/report` | `algorithm=bubble`, `data=3,1,2`, optional search `target=2` |
| POST | `/algo-studio/api/status-report` | `executionId=<id>`, `step=<displayed trace index>`, `type=completed`, `progress`, `partial`, or `failure` |

Responses use JSON; invalid input returns HTTP 400, oversized multipart bodies return 413. The UI starts an execution and polls trace events by execution ID; stop requests are observed at completed-operation boundaries. Report buttons stay hidden until playback has advanced beyond its initial state. Progress/partial reports use only the event, array, metrics, and elapsed trace time at the displayed step; the normal completed report is enabled only on the final displayed completion event. PDFs include a cumulative comparisons/swaps/writes graph and, for Merge Sort, Quick Sort, Heap Sort, and Binary Search, a tree rendered from the displayed trace prefix. Other algorithms are explicitly marked as having no tree view. Starting a new run invalidates the previous report data. The original synchronous `/api/execute` and completed `/api/report` contract remain available.

## Tests

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test.ps1
```

JUnit covers every sort over empty/singleton/ordered/reversed/duplicate/negative/boundary inputs and deterministic random arrays of sizes 1–80; permutation preservation; traced/untraced parity; immutable input and history; exact counters; valid recursive intervals; cancellation at completed-operation boundaries; partial and failure report status/data; search hits/misses/duplicates; Binary Search rejection; manual/random validation; both Excel formats and malformed contents; and PDF validity, extracted report content, and metric parity.

Optional browser QA uses Node and Playwright only as test tools; neither is needed to build or run the application:

```powershell
npm.cmd install --prefix .tools/browser-qa playwright --no-audit --no-fund
node scripts/browser-qa.cjs
```

Start Tomcat first. The script uses installed Google Chrome, checks the live JSP/Servlet application, and writes screenshots and its report to `target/qa/`.

Run `node scripts/http-qa.cjs` for live HTTP checks of Excel uploads, malformed/oversized files, Binary Search validation, an 80-value execution, and unknown endpoints. `node scripts/capture-preview.cjs` refreshes the desktop and tree previews.

## IDEs

**VS Code:** Open this folder, install the recommended Java Extension Pack, and select the local `.tools/jdk-21…` directory as the Java 21 runtime. Use Terminal → Run Task → Algo Studio: setup/run/test. VS Code itself may require its own newer tooling JDK; the project compiler target remains Java 21.

**NetBeans:** File → Open Project → select the directory containing `pom.xml`. Register Java 21 under Tools → Java Platforms and Tomcat 10.1 under Tools → Servers. Use `.tools/apache-tomcat-10.1.42` as the installation directory; use a separate NetBeans-managed Tomcat base to avoid conflicting with the scripts. Build the Maven WAR and deploy it to that server, or run `scripts/run.ps1` externally. JSP and Servlet sources use Jakarta Servlet 6.0 (`jakarta.*`), as required by Tomcat 10.1.

## Tool documentation

- [Temurin distribution API](https://adoptium.net/en-GB/installation/ci-scripts)
- [Apache Maven](https://maven.apache.org/docs/3.9.11/release-notes.html)
- [Apache Tomcat 10.1 setup](https://tomcat.apache.org/tomcat-10.1-doc/setup.html)
- [Apache POI](https://poi.apache.org/)

Generated runtime folders, downloaded tools, Maven cache, WARs, and screenshots are excluded from source control by `.gitignore`.
