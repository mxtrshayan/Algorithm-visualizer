# Verification

The project was built and deployed locally using Temurin Java 21.0.13.1, Maven 3.9.11, and Apache Tomcat 10.1.42.

## Java verification

`scripts/test.ps1` runs Maven verification and builds `target/algo-studio.war`.

15 JUnit invocations pass with zero failures or errors (including one Excel fixture-generation test). Sorting coverage includes 534 input/algorithm combinations: nine edge-case arrays plus seeded random arrays for every size from 1 through 80, across all six sorts. Assertions check nondecreasing output, preserved multiplicities, unchanged caller inputs, traced/untraced agreement, exact known counters, immutable starting/final snapshots, reversible swap events, and recursive parent/child lifetimes. Search and dataset tests cover the documented contracts.

Reports: `target/surefire-reports/`.

## Live browser verification

23 browser checks pass in installed headless Google Chrome using the optional Playwright test harness. They cover JSP and API loading, all algorithm choices, forward/backward playback, pseudocode, swaps and counter restoration, pause/reset, final array highlights, validation and previews, Merge/Quick recursion, heap structure, sorted-result reuse, search classifications, random input, both Excel formats through the upload UI, trace export, chart interactions, actual operation totals, persistent themes, the field guide, and layouts at 390, 768, and 1280 pixels. No uncaught browser errors were observed.

The in-app Browser tool could not establish its runtime connection in this environment; verification used the installed Chrome browser instead.

Report: `target/qa/report.json`. Screenshots: `target/qa/overview.png`, `target/qa/dark-final.png`, `target/qa/tree-final.png`, and the responsive images.

## Live HTTP verification

Seven HTTP checks pass: both Excel formats produce the expected dataset, malformed workbooks return 400, oversized files return 413, unsorted Binary Search returns 400, an 80-value Selection Sort returns all events and exactly 3,160 comparisons, and an unknown endpoint returns 404. Multipart parsing is forced before reading form parameters so Tomcat's upload-limit errors cannot be mistaken for missing manual input. POI and XMLBeans thread caches are released after workbook parsing for pooled servlet workers.

Report: `target/qa/http-report.json`.

## Scope of the measurements

The trace is complete for every allowed dataset. Runtime is educational instrumented Java timing, not a calibrated benchmark. Uploaded workbooks are not retained after the request; multipart uploads may use temporary files, which are cleaned up. Rendering and layout were checked in Chrome; other browsers were not separately exercised. Inputs are limited to 80 integers and Excel files to 3 MB as described in the README and interface.
