# Vehicle Sales BI Dashboard — 6529CSQR CW2

A JavaFX business-intelligence dashboard for the `SGetSales` WCF REST service.
It downloads vehicle sales on a background thread, keeps an offline copy, organises the data
into observable collections, and shows it in KPI tiles, charts and tables. Filters, editing and a
what-if growth scenario update every visual live. The layout adapts to a phone-sized window.

## Running it

| Need | Version |
|------|---------|
| JDK | 17 or newer (built and tested on Temurin 21) |
| IDE | Apache NetBeans 17 or newer (Maven support is built in) |
| Internet | Needed the first time, so Maven can download JavaFX 21 and Gson |

1. In NetBeans, choose **File ▸ Open Project** and select this folder (it contains `pom.xml`).
2. Press **F6** (Run). `nbactions.xml` maps Run to `javafx:run`.
3. Command line alternative: `mvn javafx:run`

The dashboard calls `https://webteach.ljmu.ac.uk/DashService/SGetSales`.
The brief gives an `http://` address, but the server now redirects it to `https://`.
Java's older `HttpURLConnection` won't follow a redirect that changes protocol, so this project
calls the `https://` address directly.

## Project structure

```
src/main/java/com/appds/salesdashboard/
  Main.java                      loads the FXML, sizes the window to the screen
  model/      SaleRecord         DTO: one JSON row (Gson, @SerializedName)
              SalesSnapshot      the saved file: records + savedAt + count
              Sale               JavaFX-property model + extractor()
  data/       SalesSource        interface (D of SOLID)
              WebSalesSource     HttpClient: HTTPS, timeouts, status checks, validation
              OutageSimulatorSource  decorator for testing offline mode
              SalesCache         JSON offline copy: atomic save, validation, quarantine (S of SOLID)
              SalesRepository    web first, then the offline copy, then a clear error
              LoadResult         record: data + LIVE/CACHE + time + warning
  concurrent/ LoadSalesService   JavaFX Service: background thread, progress, cancel
  analytics/  SalesAnalytics     streams: totals, groupingBy pivots, year-on-year, top-N
  filter/     SalesFilter        filter state -> one Predicate binding
              WhatIfScenario     growth % (all vehicles or one) -> projected values
  ui/         DashboardController  wires everything together
              FilterPanel        filter controls generated at run time from the data
              ChartPresenter     bubble, donut, area trend, stacked bar, run-time pivot table
              RoundBubbleChart   BubbleChart with true circles sized in pixels (fixes a JavaFX quirk)
              DonutChart         PieChart with a hole + total in the middle
              Icons              line icons as SVGPath (Lucide paths)
              AddSaleDialog      the "Create" of CrUD
              AdaptiveLayout     desktop <-> phone layout, bottom tabs, filter drawer
src/main/resources/com/appds/salesdashboard/
  dashboard.fxml                 hand-written declarative layout (no SceneBuilder)
  dashboard.css                  "Morning coffee" design tokens, chart palette, phone (:compact) rules
```

## Rubric checklist

| Criterion | Where it is |
|---|---|
| **Networking & concurrency (10%)** | `LoadSalesService` (a `Service`/`Task` off the UI thread, `updateMessage`/`updateProgress`, cancel); `WebSalesSource` (`HttpClient`, timeouts, status checks); **D of SOLID**: everything depends on the `SalesSource` interface, injected through constructors; GUI integration through bindings (`disable`, `visible`, status text); **Test modes ▸ Simulate slow network** |
| **Data storage (10%)** | `SalesCache`: write to a temp file, then an atomic move; validation of JSON, count, rows and timestamp on load; a corrupt file is quarantined; **S of SOLID** (one job per class); `SalesRepository` falls back to the offline copy; Live / Offline copy badge; **Test modes** can simulate offline, damage the copy, or delete it |
| **Collections & data bindings (30%)** | `ObservableList<Sale>` with an **extractor** → `FilteredList` → `SortedList` bound to the table comparator; `ListChangeListener`; CrUD (Add dialog, edit Quantity, Delete, Reset with a change count); edited rows highlighted; **what-if** via `WhatIfScenario` |
| **Data filtering controls (20%)** | Run-time generated CheckBoxes (years), ToggleButton chips (regions), ComboBox (vehicle), linked Spinners (quarter range), Slider ⇄ Spinner (growth, **bi-directional**), RadioButtons + ToggleGroup, search TextField, clicking a pie slice; controls **active only by context** (Reset, Clear what-if, one-vehicle combo, Delete, filter panel while loading) |
| **Displaying of data (30%)** | FXML-declared **BubbleChart** (region × vehicle: share of region × growth vs previous year × units; reacts to filters and what-if; click to cross-filter), donut PieChart with clickable share list (**click to cross-filter**), AreaChart (actual vs dashed what-if), StackedBarChart (switchable split), pivot TableView with run-time columns, editable detail TableView, KPI tiles, tooltips, a period stamp on every card bound to the filters; aggregated data only, never the raw rows |

## Checked against SGetSales.xlsx

| Region | 2016 | 2017 | 2018 | Total |
|--------|------|------|------|-------|
| America | 179 | 232 | 103 | 514 |
| Asia | 669 | 829 | 850 | 2,348 |
| Europe | 722 | 610 | 630 | 1,962 |
| **Total** | **1,570** | **1,671** | **1,583** | **4,824** |

## Known issues (kept in the code as comments)

- **JavaFX PieChart labels:** replacing all slices with `setAll()` while animation is off leaves the
  labels un-positioned. The original code is kept, commented out, in `ChartPresenter.updatePieChart`;
  the slices are now updated in place.
- **Records table header "…":** `CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN` squeezed the What-if
  column, which appears later than the others. The old line is kept, commented out, in `dashboard.fxml`.
- **What-if totals** round each row separately, so +10% of 4,824 shows 5,312 rather than 5,306.
- **JavaFX BubbleChart radius:** the built-in chart measures a bubble's radius in axis units, so
  with a % axis across and a different % axis up the bubbles become ellipses and the axes stretch.
  `RoundBubbleChart` replaces the bubble layout (radius in pixels, area ∝ units) and the axes are
  set by hand. The explanation is kept as a comment in that class.

## Bubble chart: checked against the pivot

| Region | Vehicle | 2017 | 2018 | Growth | Share of region 2018 |
|--------|---------|------|------|--------|----------------------|
| America | Elise | 154 | 54 | −64.9% | 52% |
| America | Evora | 67 | 31 | −53.7% | 30% |
| America | Exige | 11 | 18 | +63.6% | 17% |
| Asia | Elise | 166 | 114 | −31.3% | 13% |
| Asia | Evora | 376 | 291 | −22.6% | 34% |
| Asia | Exige | 287 | 445 | +55.1% | 52% |
| Europe | Elise | 333 | 398 | +19.5% | 63% |
| Europe | Evora | 138 | 34 | −75.4% | 5% |
| Europe | Exige | 139 | 198 | +42.4% | 31% |

Each region's vehicles add up to the pivot above (e.g. America 2017: 154 + 67 + 11 = 232).
The chart's story: Exige grew in every region, Evora shrank in every region.

## Design credits

- Colour palette: "morning coffee" by iiiiamacarrot (#523F31, #796254, #9D8A7C, #A49A98, #B1B1B1).
- Icon shapes: path data from [Lucide](https://lucide.dev) (ISC licence), drawn with JavaFX `SVGPath`.
- Redesign process: the "unslop" checklist by Damir Sokolovsky (CC BY 4.0).
- Inspiration: ten dashboard screenshots collected by the author (layout ideas only; no code or assets copied).
