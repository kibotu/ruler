# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [4.9.0] - 2026-12-09

### Changed

- The HTML report: every "+N more" list expands in place, including the top pinners, a rule's matches, the teams
  panel (which used to stop at 8) and a component's files (the first 50 show). A card under "Global options, broad
  keeps and dead rules" opens that component's rules. Insights bars and treemap cells open the component in
  Breakdown, and Ownership bars open the owner.
- The ProGuard tab has a sticky row of links to its sections (overview, who pins your code, rules by component,
  options and dead rules, glossary), with counts, and marks the section in view.
- Tooltips: all of them show at once, wrap instead of running off the screen, and show for keyboard focus too.
  Everything clickable can be reached by keyboard. The open tab is kept in the address (`report.html#tab=proguard`).
- Short motion where something appears (bars, opened cards, tabs). It is off when the system asks for reduced motion.
- The report fits a phone screen and prints without its controls.

### Fixed

- Owner and Internal badges outside Breakdown changed Breakdown's filter without showing it. An owner badge now
  switches to Breakdown with that filter. An Internal badge outside Breakdown is only a label.
- Ownership went back to the first owner each time the tab was opened.
- "Pinned by other components" did not add up across the Internal and External toggles, and the keep bar showed a
  bigger "kept by others" next to it. The toggles now pick whose rules count (Internal is what internal components'
  rules pin, in any code), so Internal and External add up to the total, and the line under it splits it the same way.
  The keep bar always covers the whole app and splits "kept by others" into what one component keeps alone (the
  pinned total) and what several keep together.
- The resource donuts drew nothing when a single type held everything.
- A dead or covered badge jumped to the badge in the file header, not to the rule line.
- Durations like "1m 60s", "0s" for apps that download in under a second, and "1 classes".
- Quotes in names could break tooltips. Escaping no longer creates a DOM node per string, which made large reports slow.

## [4.8.0] - 2026-12-09

### Added

- `ruler-diff`, a small tool that shows what changed between two `report.json` files: totals, the components and
  owners that moved, and the ProGuard rules that came or went. A dependency counts as the same one across versions.
  `java -jar ruler-diff.jar old.json new.json`, on Maven Central as `net.kibotu:ruler-diff`.
- `ruler { proguardAnalysis.set(false) }` skips the ProGuard rules. The task reads no rule files, so it has fewer
  inputs, and the report has no ProGuard tab and no ProGuard keys. It is on by default.
- Ruler warns once when the Android Gradle plugin is older than 9.0.1, the oldest it is tested with.
- A README recipe that lists cross-dependency and dead rules by owner with `jq`.
- `ruler/api/report-schema.txt` describes the shape of `report.json`, and a test compares it with the model. Fields
  and enum values can be added. Removing or retyping one fails the build, and so does an addition that is not in the
  file. `./gradlew :ruler:dumpReportSchema` rewrites it.

### Changed

- Ruler is built against Android Gradle plugin 9.5.3 and the Android tools 32.5.3, and CI builds the sample with 9.0.1
  as well. The AGP version is one entry in `gradle/libs.versions.toml`, and `-PagpVersion=<version>` overrides it
  for the sample.
- `report.json` is a contract: it only grows. Changing what a field means counts as breaking, even when its name and
  type stay.

### Fixed

- The live sample report names the Ruler version that made it. CI built it without a version, so the footer left it out.

## [4.7.0] - 2026-12-08

### Added

- The report footer names the Ruler version that wrote it, links to the project and has a coffee button.
  `rulerVersion` in `report.json`.
- The README says what the numbers mean: an estimate close to what Play delivers, and which `aapt2` measures.
- `.gitleaks.toml` allows the public debug keystore that Ruler signs its measuring APKs with.

### Changed

- Ruler measures with the `aapt2` that the Android Gradle plugin picks, rather than the newest build-tools in the
  SDK. The task no longer fingerprints the whole SDK directory, so its cache key follows the tool it uses.
- Bloaty is found by searching the `PATH` rather than by running `which`, which makes it work on Windows. Ruler says
  so, once, when native libraries are configured and Bloaty is missing, and no longer copies a library it cannot read.
- The ownership file is read as plain data only, and says what is wrong when it is not a list of entries.
- The device specification is built as JSON, not pasted together as text.
- CI no longer publishes build scans.

## [4.6.1] - 2026-12-08

### Fixed

- "Largest Source Files" on the Insights tab lists only classes. Native libraries (`.so`) and resources such as fonts
  used to fill it and bury the Kotlin and Java files; they still count in the Binary and resource shares below it.
- The Internal/External toggle on the ProGuard tab now applies to the whole tab, in and out, the same way. Before,
  only the cards, the keep bar and two panels followed it: the summary cards, the top lists, "Needs a look" and the
  cost badges on each card kept counting every component, and a card still listed external rule owners with only
  Internal on. Now a component counts when its kind is on, as a rule owner and as the code those rules reach, and a card
  says how many owners the filter hides. The keep bar still counts every rule, since it describes the component itself.
  With External off, a card whose rules reach a hidden component also made the page throw halfway through redrawing,
  which left the previous rows on screen. A test drives the real page in headless Chrome through every toggle state and
  fails on any script error (skipped without Chrome; set `CHROME_BIN`).

## [4.6.0] - 2026-12-08

### Added

- A covered rule now names the rule that covers it, printed under the line in the rule file: its text, which
  component's file holds it and the line ("covered by `-keepclassmembers class a.**` (core, line 9)").
  `coveredByRules` on rule flags in `report.json`.
- Rules that keep members but no class (`-keepclassmembers`) no longer read as "keeps 0 B, does nothing".
  With R8's `configanalyzer.html`, the card says how many fields and methods they pin and in how many
  classes ("They pin 20,219 members in 744 classes"). R8 sizes no member, so the size shown is that of the
  declaring classes, the most they can hold. Such rules are not dead, and are no longer called so.
  `ownMembers` on `proguardReach`, `members` on its rule impacts, in `report.json`.
- Badges and summary cards on the ProGuard tab are clickable: they open the component's card and jump to the
  first matching rule line, or to the glossary entry. Hover texts say where a click goes.

- Every card on the ProGuard tab ends its verdict with what to do: **Overstepping** (rules reaching other
  components, with the size kept, or the members pinned where R8 sizes none), **Bad rules** (app-wide
  switches, broad keeps), **Cleanup** (dead or covered rules), or **Nothing to fix**. External libraries are
  told to upgrade, report or `ignoreFrom(...)` (the coordinate is filled in), internal ones name the owning team.
- A short "How to read this tab" box at the top, for people new to R8 rules.

- A grey "kept by generated rules" badge, and a line in the keep reach, for classes kept by rules that sit in no
  component's rule file (AGP's defaults and generated rules, project modules). It names where R8 says they
  came from. `generatedKept` and `generatedBy` on `proguardReach`.

- "In the app" on each ProGuard card: how many of a library's classes survived R8, as a share, with the removed,
  merged or inlined remainder in the tooltip and verdict. Counted in classes, since dropped code has no size in the
  report. Needs the mapping file. `classSurvival` on components in `report.json`.

### Changed

- "Not kept by name" is now "Not kept by a rule", and the three parts of the keep bar have hover texts and a glossary
  section ("The keep bar"), since nothing explained them.
- Components whose rules only pin members now rank and show in "Who pins your code" with a member count
  instead of looking free.
- The glossary at the bottom of the ProGuard tab is collapsed by default, shows each badge in its page colour,
  grouped by what it asks of you (red reaches, yellow judgement call, purple and blue can go, grey context), and defines every badge
  (cross-dependency, outside namespace, all classes, by hierarchy, dead, covered, affected by), and explains
  keeps versus pinned members and when a rule should stay.

## [4.5.0] - 2026-12-04

### Changed

- Each card on the ProGuard tab opens with what its rules cost, in plain words: "Its 3 directives keep
  no class, so they add no size to the app. Other components' rules keep 875 KB (10%) of it, most of it
  `:feature:search` (841 KB alone)." The card header shows what its own rules keep and what only other
  components' rules keep of it, next to the directive count, so a directive count is never a bare number.

## [4.4.0] - 2026-12-04

### Added

- Rules that do nothing, or nothing new, are highlighted in the rule file's full text, colour coded:
  purple for dead rules (match no class, field or method), blue for rules other rules already cover
  entirely (R8's `subsumedBy`; the tooltip names who covers them). Red and yellow stay as they were.

### Changed

- With R8's `configanalyzer.html`, a rule is dead when R8 says it matched nothing, whatever it keeps.
  Before, only `-keep` rules that name classes could be, so `-keepclassmembers` leftovers went unseen.
  Rules naming the runtime's classes, and rules on a dynamic feature's classes, are still left alone.

## [4.3.0] - 2026-12-04

### Changed

- The top of the ProGuard tab leads with what matters for size and dependency control. Three cards:
  install size pinned only by other components' rules (with its share of the app and an
  external/internal split), dead rules, and how many internal and external components ship rules.
  Three top-3 lists: external pinners, internal pinners with their teams, and what needs a look
  (global switches first). The directive count is gone.
- "Cross-dependency rules" is now "Who pins your code": a bar of the code R8 keeps by its own
  component's rules, by other components' rules, and not by name; the ranking shows Internal and
  owner badges and expands past eight rows; internal components are also ranked by owning team.
- Dead rules are listed next to the global options, and the worst offenders come first.

## [4.2.0] - 2026-12-04

### Added

- A reader for the `configanalyzer.html` that R8 writes next to `mapping.txt`: the rules it applied
  with their file and line, what each one keeps, what it forbids (`DONT_SHRINK`, `DONT_OBFUSCATE`,
  `DONT_OPTIMIZE`), and every rule that keeps a class.
- The ProGuard analysis uses it when the file is there (AGP 9 with R8). Rules narrowed by `extends`,
  `implements` or an annotation now count, "only theirs" respects the rules the rule files never
  show (AGP's defaults and generated rules), and a keep rule is reported as matching nothing when
  R8 says so. Without the file, the name matching stays in charge.
- With R8's keep radius, a keep rule R8 does not list is no longer counted: R8 reports every rule it
  applied, so the others were ignored, such as legacy rules next to targeted ones.
- The rules of project modules. They are declared in build files and never packaged, so they were
  invisible. R8 names the file each rule came from; a file in a module's directory is read as that
  module's rules, with the same flags as a dependency's.
- What a keep rule forbids R8 to do (`constraints` on a rule match in the JSON report), shown in the
  tooltip of the rule in the ProGuard tab.
- `proguardVerifiedByR8` in the JSON report, and a note in the ProGuard tab that says which of the
  two the numbers come from.

### Changed

- CI and publish jobs time out instead of waiting for GitHub's 6 hour default.

### Fixed

- A change in R8's keep radius re-runs the analysis. `configanalyzer.html` is a declared input now;
  it can change while `mapping.txt` does not, and a stale report was possible.

- `-keepclasseswithmembers` with a member block no longer counts every class its pattern names as
  kept; R8 keeps only the ones that have those members.
- Negated patterns (`!com.a.Foo`) now exclude their classes instead of being ignored.
- A keep rule that names a platform class (`sun.misc.Unsafe`, `android.net.http.**`) is no longer
  reported as matching nothing: the platform is not in the app, so that proves nothing.
- Targeted R8 rules replace an archive's legacy rules, as they do in R8, instead of being listed
  alongside rules that are ignored.

## [4.1.0]

### Added

- Cross-dependency rules. The costly kind of outside-namespace rule: one that can be shown to have
  matched classes another component of the app owns, such as `androidx.versionedparcelable`
  keeping `androidx.**Parcelizer` inside `androidx.core:core`. The rules of a dependency are matched
  against the classes the app actually contains, so the size of the kept code stays on the component
  that owns it and the library that wrote the rule is named next to it — which matters because a
  package-wide keep supersedes the consumer rules that the other library ships for itself, and
  Android's guidance for library authors is to not write these rules at all.
- A panel at the top of the ProGuard tab ranking those pairs by the install size they pin, with the
  directives and the component they reach, and a note on how many directives the reached component
  ships itself. Summary cards count them, component cards carry a cross-dependency chip, and the
  explainer names the remedies: keeping only the entry point your library reflects on, and AGP 8.4's
  `optimization.keepRules { it.ignoreFrom("com.example:lib") }`.
- `targets` on a `CROSS_DEPENDENCY` flag in `report.json`: the components whose classes that
  directive reached, the costliest first. It is only present where the reach analysis proved it, so
  an `OUTSIDE_NAMESPACE` flag keeps saying "names another package" without claiming what matched.

### Changed

- A directive is counted under one scope. The cross-dependency flag replaces the outside-namespace
  flag on the line it was proved on, so the sharper number replaces the vaguer one instead of being
  added to it: on the sample app both `androidx.**Parcelizer` keeps moved from "outside namespace"
  to "cross-dependency", and the tab now says where those 2.51 KB came from.


## [4.0.0]

### Added

- ProGuard/R8 rule analysis. Breakdown cards get a collapsible "ProGuard Rules" section and the
  report a ProGuard tab. Rules are read from the AARs and JARs of the runtime classpath, including
  targeted `META-INF/com.android.tools/r8-*` rules. The tab flags rules that name a package outside
  their library, shows which components' rules pin which classes (by install size), and explains
  where rules come from. Project modules are not covered, since their rules are never packaged.
- `proguardRules` and `proguardReach` on components in `report.json`.

## [3.3.2]

### Changed

- The insights treemap now gives each module one cell, as the comparison report does, instead
  of nesting each module's files inside it. The nesting was what made a cell unreadable: a
  module's cell was split between its own label and up to thirty file cells, so on a real app
  the chart was mostly 1px stripes. Files, assets and resources are already broken out under
  Top Offenders and Resource Type Breakdown, so the treemap no longer needs to carry them.
- Consequently the treemap no longer truncates. It drew the fifty largest components and the
  thirty largest files of each, and rolled the rest into a cell literally named "other (N
  components)" or "other (N files)" — a bucket holding real modules under a name that is not
  a module. Every module now gets a cell. On a 430-module app most of the smallest fall below
  the 2px floor and are not drawn, which is a limit of the canvas rather than a silent
  omission: their sizes are in the other two Insights charts and in the Breakdown tab.
- The treemap is coloured by owner from d3's schemeTableau10, matching the comparison report,
  along with its 0.8 fill opacity, white 2px stroke and padding. It previously cycled the
  palette by position in the layout, so a module's colour was a function of whatever else
  happened to be on screen. This reverses part of the rationale recorded in 3.3.0, where
  colouring by owner was rejected because that app has 104 distinct owners and an ordinal
  scale over ten hues cycles. It still cycles — at 104 owners roughly 344 of 429 adjacent
  module pairs share a hue, so on an app owned that finely the colour carries little. The
  3.3.0 objection stands; it is overridden here for parity with the comparison report. The
  owner is in each cell's tooltip and in the legend, so the mapping stays readable regardless.
- Unowned modules all share one grey and take no hue off the sequence. A hue would imply an
  owner they do not have, and would shift every team's colour along by one.

## [3.3.1]

### Changed

- Comments were pruned across the sources, from 254 lines to 145. Those that restated the code
  or narrated history git already keeps were removed; those that explain why the code is the
  way it is were kept and tightened. No behaviour change.

## [3.3.0]

### Fixed

- The HTML treemap scored a candidate row of cells against the region's pixel area, which
  left the side length it minimised unrelated to the side the row was laid out on. Cells
  came out as slivers rather than blocks: on a 430-component app, a p90 aspect ratio of
  17:1 and 45% of cells worse than 3:1, against 1.5 and none for the same data laid out by
  d3. The row side is now normalised by the remaining value, which makes the layout agree
  with d3's treemap to within floating point while adding no dependency.
- The HTML treemap laid out groups that were only a little larger than the gutter they are
  inset by, handing their files a box smaller than that gutter and leaving sub-pixel cells.
  Combined with the slivers above, the chart rendered as a field of 1px stripes.
- The HTML treemap was drawn at 400px tall in a box up to 1340px wide, close to the worst
  shape a squarified treemap can be laid out in. It now matches the 600px the comparison
  report uses.
- The HTML treemap gave a cell's absolute size with nothing to compare it against. Tooltips
  now also carry that cell's share of the app, measured against what the treemap draws.
- The HTML treemap coloured each cell by its position in the layout, so every component's
  files came out an unrelated rainbow. Each component now has one hue and its files are
  tints of it, which reads as blocks of components with internal structure. Colouring by
  owner, as the comparison report does, was not an option: the app above has 104 distinct
  owners, so an ordinal scale would cycle eight times and mean nothing.
- The HTML treemap emitted its cells at zero size and relied on an animation to give them
  one, so reduced motion, scripting turned off, and headless captures all showed an empty
  chart. Cells are now drawn at their final size, and a timer restores that size if the
  animation frames are throttled or never arrive, so the entrance cannot strand the chart
  half-drawn.

### Added

- Tests pinning the treemap's layout invariants: that a candidate row is scored against the
  value left to lay out, that each cell is sized by install size against the region, that a
  group is not laid out inside its own padding, that cells are emitted at their final size,
  that the entrance restores that size when its frames never arrive, and that a tooltip
  carries the cell's share of the app. They assert on the template's script source, so they
  guard against the regressions above returning; they are not a substitute for checking the
  rendered page.

## [3.2.0]

### Fixed

- The HTML treemap picked which components and files to show by download size but laid the
  cells out by install size. The component at the top of the layout was therefore not
  necessarily the largest one, and which entries fell into the "other" bucket depended on
  the wrong metric. Both now use install size, the metric the cells are sized by.
- The ownership chart counted only each component's primary owner, while the drill-down
  below it counted every owner. The two views disagreed and the chart's per-owner totals
  summed to less than the app total. The chart now counts co-owned components under each
  owner, so the totals add up. Per-owner totals therefore exceed the app total by the size
  of each co-owned component: on the debug sample, 555,601 bytes across two co-owned
  components; on the release sample, 123,863 bytes.
- The ownership drill-down and the dynamic feature list read the Breakdown tab's sort
  setting, so the Ownership tab's own sort control had no effect there. A dynamic feature
  also showed install size in its header while listing its files by download size. Module
  cards now take the size key explicitly, defaulting to the Breakdown tab.
- CI failed in `setup-android` before the build started. The action defaults to installing
  `tools platform-tools`, and Google has removed the legacy `tools` package from the SDK
  repository, so `sdkmanager` exits 1. CI now requests only the packages the build needs.
  This affected every push since the last green run in August, not just this branch.

### Added

- Tests pinning the report's treemap sort key, its ownership accounting, and its per-tab
  size keys. They assert on the template's script source, so they guard against the
  regressions above returning; they are not a substitute for checking the rendered page.

## [3.1.0]

### Changed
- The HTML report renders each module's file list when that module is expanded, instead of rendering
  every file of every module up front.
- Attribution indexes the dependency graph by package and by class name, instead of scanning it once
  per unresolved file.
  
### Fixed

- The report paths are printed on every build. They used to be logged from the analysis itself, so an
  up-to-date or cached run said nothing about where the reports were. A `printRuler<Variant>Reports`
  finalizer task now reports them, and the analysis stays cacheable.
- Kotlin standard library classes that R8 synthesizes are attributed to `org.jetbrains.kotlin:kotlin-stdlib`
  again. A synthetic `kotlin` component made that package ambiguous, which sent them to the application
  module instead.
- Indented lines in a DexGuard resource mapping file are read, so those resource names are de-obfuscated.
- The publish workflow triggers on `v`-prefixed tags, which is how this project tags releases, and strips
  the prefix from the published version.

### Removed

- The second JSON payload of pre-computed insights in `report.html`. The page read one figure from it
  and computed the rest itself, so the payload only made the report larger.

## [3.0.0]

### Added

- Self-contained HTML report with treemap, top-20 file lists, and per-owner totals in one offline file.
- `previewReport` task to open the HTML report from a fixture or custom JSON file.
- Functional tests with Gradle TestKit and configuration-cache coverage.
- Shadow JAR with relocated `kotlinx-serialization` and SnakeYAML to avoid classpath clashes with other plugins.
- Version catalog (`gradle/libs.versions.toml`) for dependency management.
- Publish workflow on version tags to Maven Central and the Gradle Plugin Portal.
- Size analysis feature parity with Caliper.

### Changed

- Rebuilt the project as a single `ruler` module under `com.kibotu.ruler`, replacing the multi-module layout.
- Android Gradle Plugin 8.13.1 → 9.3.1, Kotlin 2.2.21 → 2.4.10, Gradle 9.2 → 9.7.
- Requires JDK 17+.
- Removed `buildSrc`; shared versions now live in the version catalog.
- Sample app simplified; dynamic feature module removed.

### Removed

- `ruler-cli` standalone CLI artifact.
- `ruler-frontend` Kotlin/JS React UI and its Selenium-based test module.
- `ruler-e2e-tests` module.
- Separate `ruler-common` and `ruler-models` published artifacts; analysis code ships inside the plugin JAR.
- Legacy documentation screenshots.

## [2.1.12] - 2025-11-26

## [2.1.11] - 2025-11-26

### Changed

- README updates.

## [2.1.10] - 2025-11-26

### Changed

- CI workflow ignores tag pushes.

## [2.1.9] - 2025-11-26

## [2.1.8] - 2025-11-26

### Changed

- Publishing pipeline adjustments.

## [2.1.7] - 2025-11-26

## [2.1.6] - 2025-11-26

## [2.1.5] - 2025-11-26

## [2.1.4] - 2025-11-26

### Changed

- Publishing pipeline adjustments.

## [2.1.3] - 2025-11-26

## [2.1.2] - 2025-11-26

## [2.1.1] - 2025-11-26

### Added

- Maven Central publish job in the release workflow.

### Changed

- Gradle configuration-cache support in frontend integration tests.
- Sonatype Central Portal URLs for Maven Central publishing.
- Version override via `-Pversion` for release builds.
- Conditional artifact signing when signing credentials are absent.
- Javadoc configuration for published library modules.
- POM metadata points to `kibotu/ruler` and lists the maintainer.

## [2.1.0] - 2025-11-26

### Added

- Size verification with configurable thresholds for download and install size.
- Configuration cache support via `@CacheableTask`.
- DexGuard and ProGuard mapping file support.
- Published to Gradle Plugin Portal.
- Published to Maven Central.

### Changed

- Migrated from `kotlin-js` to `kotlin-multiplatform` plugin.
- Gradle 8.4 → 9.2.0.
- Android Gradle Plugin 8.2.0 → 8.13.1.
- Kotlin 1.9.10 → 2.2.21.
- Kotlin React wrappers updated to 2025.11.11.
- Publishing now uses fat JAR (single dependency).

### Fixed

- Kotlin/JS API migrations (`jso`, `Fragment.create`, `useEffect`).
- Clikt 5.0 API compatibility.
- DexBackedDexFile API changes.
- Insights page rendering issues.

## [2.0.0-beta-3]

### Added

- Support for Android Gradle Plugin 7.4.x.

## [2.0.0-alpha-2] - 2023-03-31

### Added

- Published `ruler-cli` JAR as a separate artifact.

## [2.0.0-alpha-1] - 2023-03-31

### Added

- `ruler-cli` to allow usage of Ruler from non-Gradle build systems.

### Changed

- Extracted non-Gradle specific code to `ruler-common`.

[Unreleased]: https://github.com/kibotu/ruler/compare/4.9.0...main
[4.9.0]: https://github.com/kibotu/ruler/compare/4.8.0...4.9.0
[4.8.0]: https://github.com/kibotu/ruler/compare/4.7.0...4.8.0
[4.7.0]: https://github.com/kibotu/ruler/compare/4.6.1...4.7.0
[4.6.1]: https://github.com/kibotu/ruler/compare/4.6.0...4.6.1
[4.6.0]: https://github.com/kibotu/ruler/compare/4.5.0...4.6.0
[4.4.0]: https://github.com/kibotu/ruler/compare/4.3.0...4.4.0
[4.3.0]: https://github.com/kibotu/ruler/compare/4.2.0...4.3.0
[4.2.0]: https://github.com/kibotu/ruler/compare/4.1.0...4.2.0
[4.1.0]: https://github.com/kibotu/ruler/compare/4.0.0...4.1.0
[4.0.0]: https://github.com/kibotu/ruler/compare/3.3.2...4.0.0
[3.3.2]: https://github.com/kibotu/ruler/compare/3.3.1...3.3.2
[3.3.1]: https://github.com/kibotu/ruler/compare/3.3.0...3.3.1
[3.3.0]: https://github.com/kibotu/ruler/compare/3.2.0...3.3.0
[3.2.0]: https://github.com/kibotu/ruler/compare/3.1.1...3.2.0
[3.1.0]: https://github.com/kibotu/ruler/compare/3.0.0...3.1.0
[3.0.0]: https://github.com/kibotu/ruler/compare/2.1.12...3.0.0
[2.1.12]: https://github.com/kibotu/ruler/compare/2.1.11...2.1.12
[2.1.11]: https://github.com/kibotu/ruler/compare/2.1.10...2.1.11
[2.1.10]: https://github.com/kibotu/ruler/compare/2.1.9...2.1.10
[2.1.9]: https://github.com/kibotu/ruler/compare/2.1.8...2.1.9
[2.1.8]: https://github.com/kibotu/ruler/compare/2.1.7...2.1.8
[2.1.7]: https://github.com/kibotu/ruler/compare/2.1.6...2.1.7
[2.1.6]: https://github.com/kibotu/ruler/compare/2.1.5...2.1.6
[2.1.5]: https://github.com/kibotu/ruler/compare/2.1.4...2.1.5
[2.1.4]: https://github.com/kibotu/ruler/compare/2.1.3...2.1.4
[2.1.3]: https://github.com/kibotu/ruler/compare/2.1.2...2.1.3
[2.1.2]: https://github.com/kibotu/ruler/compare/2.1.1...2.1.2
[2.1.1]: https://github.com/kibotu/ruler/compare/2.1.0...2.1.1
[2.1.0]: https://github.com/kibotu/ruler/compare/2.0.0-beta-3...2.1.0
[2.0.0-beta-3]: https://github.com/kibotu/ruler/compare/2.0.0-alpha-2...2.0.0-beta-3
[2.0.0-alpha-2]: https://github.com/kibotu/ruler/compare/2.0.0-alpha-1...2.0.0-alpha-2
[2.0.0-alpha-1]: https://github.com/kibotu/ruler/releases/tag/2.0.0-alpha-1
