> Ruler is a fork of [Spotify's Ruler][upstream], which has not seen meaningful maintenance in
over a year. This fork keeps the Android size analysis workflow alive and replaces the
multi-module Kotlin/React frontend with a single HTML template, the same approach as
[Caliper][caliper], its iOS equivalent, whose report format it matches.

<img src="docs/logo.png" width="50%" />

A Gradle plugin that measures the size of your Android app, file by file.

[![CI](https://github.com/kibotu/ruler/actions/workflows/ci.yml/badge.svg)](https://github.com/kibotu/ruler/actions/workflows/ci.yml)
[![Maven Central Version](https://img.shields.io/maven-central/v/net.kibotu/ruler)](https://central.sonatype.com/artifact/net.kibotu/ruler)
[![Gradle Plugin Portal](https://img.shields.io/gradle-plugin-portal/v/net.kibotu.ruler)](https://plugins.gradle.org/plugin/net.kibotu.ruler)
[![](https://jitpack.io/v/kibotu/ruler.svg)](https://jitpack.io/#kibotu/ruler)
[![AGP 9.0.1+](https://img.shields.io/badge/AGP-9.0.1%2B-blue?logo=android)](https://developer.android.com/build/releases/agp-9-5-0-release-notes)

Ruler builds your app bundle, splits it for one device, and reads every entry in the
resulting APKs. It attributes each class, resource, asset, and native library to the Gradle
module or Maven dependency that produced it. You get a JSON report for your tooling and a
self-contained HTML report for your team.

**[See a live HTML report →](https://kibotu.github.io/ruler/)**


<table>
  <tr valign="top">
    <td width="25%" align="center">
      <a href="docs/breakdown.png">
        <img src="docs/breakdown.png" alt="Module Size Breakdown" width="100%">
      </a>
      <br>
      <em>Module Size Breakdown</em>
    </td>
    <td width="25%" align="center">
      <a href="docs/insights.png">
        <img src="docs/insights.png" alt="Size Insights" width="100%">
      </a>
      <br>
      <em>Size Insights</em>
    </td>
    <td width="25%" align="center">
      <a href="docs/ownership.png">
        <img src="docs/ownership.png" alt="Module Ownership" width="100%">
      </a>
      <br>
      <em>Module Ownership</em>
    </td>
    <td width="25%" align="center">
      <a href="docs/proguard.png">
        <img src="docs/proguard.png" alt="Proguard" width="100%">
      </a>
      <br>
      <em>Proguard</em>
    </td>
  </tr>
</table>

Quick start
-----------

Apply the plugin next to `com.android.application`:

```kotlin
// app/build.gradle.kts
plugins {
    id("com.android.application")
    id("net.kibotu.ruler") version "<latest>"
}
```

Ruler needs a device specification. It splits the bundle for that device, because app size
depends on the ABI, locale, density, and SDK level that the Play Store delivers:

```kotlin
// app/build.gradle.kts
ruler {
    abi.set("arm64-v8a")
    locale.set("en")
    screenDensity.set(480)
    sdkVersion.set(37)
}
```

Then run the task that Ruler adds for your variant:

```
$ ./gradlew analyzeReleaseBundle

> Task :app:analyzeReleaseBundle
> Task :app:printRulerReleaseReports
JSON report: file:///.../app/build/reports/ruler/release/report.json
HTML report: file:///.../app/build/reports/ruler/release/report.html
```

The paths are printed on every build, including when the analysis itself is up to date or comes
from the build cache.

There is one task per application variant, so `analyzeDebugBundle` works too. To measure on
every build, attach the task to `check`:

```kotlin
tasks.named("check") {
    dependsOn("analyzeReleaseBundle")
}
```

or append it to your release build

app/build.gradle

```groovy
tasks.configureEach {
    if (name == "bundleRelease") {
        finalizedBy("analyzeReleaseBundle")
    }

    if (name == "analyzeReleaseBundle") {
        dependsOn("bundleRelease")
    }
}
```

Requires JDK 21+. Built against Gradle 9.9.2 and Android Gradle plugin 9.5.3, and CI also builds
the sample with 9.0.1, the oldest AGP we test. Ruler warns once on anything older and carries on. If
you run one and it works (or doesn't), please open an issue.

### What the numbers mean

Ruler splits your bundle with [bundletool][bundletool] for the one device you describe, then
measures the APKs that come out. That is close to what Play delivers to such a device, but it is
an estimate: Play does its own signing and compression, so expect small differences against the
Play Console. Compare Ruler with Ruler, build over build, and it does its job.

It uses the `aapt2` of the build-tools your Android Gradle plugin picks, so a laptop and CI that
build the same app measure with the same tool.

> **Resolving the plugin.** The snippet above resolves from the Gradle Plugin Portal. To take
> it from Maven Central instead, add `mavenCentral()` to `pluginManagement.repositories` in
> `settings.gradle.kts`.


Configuration
-------------

Beyond the device specification, everything is optional:

```kotlin
ruler {
    // Assign components and files to teams.
    ownershipFile.set(layout.projectDirectory.file("ownership.yaml"))
    defaultOwner.set("my-team")

    // Attribute files that Ruler cannot resolve on its own.
    staticDependenciesFile.set(layout.projectDirectory.file("static-dependencies.json"))

    // Report component totals only. Use this on very large apps.
    omitFileBreakdown.set(true)

    // Report native size per compile unit.
    bloatyPath.set("/usr/local/bin/bloaty")
    unstrippedNativeFiles.set(listOf(
        layout.projectDirectory.file("libs/arm64-v8a/libfoo.so"),
    ))

    // Skip the ProGuard rules: no tab, no rule files read.
    proguardAnalysis.set(false)

    // Fail the build above these sizes, in bytes.
    verification {
        downloadSizeThreshold = 15 * 1000 * 1000
        installSizeThreshold = 50 * 1000 * 1000
    }
}
```

| Property | Type | Default | Description |
|---|---|---|---|
| `abi` | `String` | required | Target ABI, such as `arm64-v8a`. |
| `locale` | `String` | required | Target locale, such as `en`. |
| `screenDensity` | `Int` | required | Target density in dpi, such as `480`. |
| `sdkVersion` | `Int` | required | Target SDK level. |
| `ownershipFile` | `RegularFile` | none | YAML file that maps names to owners. |
| `defaultOwner` | `String` | none | Owner for names that no entry matches. |
| `staticDependenciesFile` | `RegularFile` | none | JSON file of manual attribution rules. |
| `omitFileBreakdown` | `Boolean` | `false` | Omit the file lists from both reports. |
| `proguardAnalysis` | `Boolean` | `true` | Read the ProGuard rules that dependencies ship. Off, the report has no ProGuard tab or keys, and the task reads no rule files. |
| `unstrippedNativeFiles` | `List<RegularFile>` | empty | Unstripped `.so` files for Bloaty. |
| `bloatyPath` | `String` | first `bloaty` on the `PATH` | Path to the Bloaty executable. |
| `verification.downloadSizeThreshold` | `Long` | unlimited | Maximum download size in bytes. |
| `verification.installSizeThreshold` | `Long` | unlimited | Maximum install size in bytes. |


Features
--------

### Size and ownership

 * **Per-file breakdown.** Download size and install size for every class, resource, asset,
   and native library, attributed to the Gradle module or Maven dependency that produced it.
 * **Ownership.** Map modules, dependencies, and files to teams with a YAML file, then see
   size per team.
 * **Size limits.** Fail the build when download or install size exceeds a threshold.
 * **`ruler-diff`.** Compare two `report.json` files: totals, components and owners that moved,
   ProGuard rules that came or went.
 * **De-obfuscation.** R8, ProGuard, and DexGuard mapping files are applied automatically.
 * **Dynamic features and native code.** Each dynamic feature is reported separately, and
   optional [Bloaty][bloaty] integration reports native size per compile unit.
 * **One offline file.** Treemap, top-20 lists, and owner breakdown in a single `report.html`
   that works on a phone and prints. `report.json` only grows, so tooling can rely on it.
 * **Cacheable.** A `@CacheableTask` that supports the configuration cache.

### ProGuard map

The ProGuard tab answers one question: *whose keep rules stop R8 from shrinking my app?* It
needs no setup. If R8 wrote `configanalyzer.html` next to `mapping.txt` (AGP 9), the numbers
come from R8 itself; otherwise Ruler matches the rules by name.

Ordered by what it gives you, and how fast.

**Read in a minute: where the size goes, and what to do**

 * **Summary cards.** Install size pinned only by other components' rules (with its share of
   the app, split internal/external), dead rules, and how many components ship rules.
 * **Who pins your code.** Ranks the pairs "library A's rules keep library B's classes" by the
   install size they hold. This is the top list for a team lead: the biggest wins are first.
 * **Teams panel.** The same ranking by owning team, so a finding goes to someone with a name.
 * **A verdict on every component.** Each card says what its rules cost in plain words and ends
   with an action: **Overstepping**, **Bad rules**, **Cleanup**, or **Nothing to fix**. External
   libraries are told to upgrade, report, or `ignoreFrom(...)` (coordinate filled in); internal
   ones name the owning team.
 * **Needs a look.** Global switches (`-dontshrink`, `-dontoptimize`, `-dontobfuscate`) and
   broad keeps, worst first. One of these can undo shrinking for the whole app.

**Fix it: findings an app dev can act on in the code**

 * **Cross-dependency rules.** Rules proven to keep classes of another component, with the
   target and the size, plus the remedy (keep only the entry point, or `ignoreFrom`).
 * **Dead and covered rules.** Rules that match nothing, or that another rule already covers
   (it names which rule, file, and line). These are safe deletions.
 * **Member-only rules.** `-keepclassmembers` is no longer read as "does nothing": it shows how
   many fields and methods it pins, and in how many classes.
 * **The rule file, annotated.** Each rule in its original file and line, colour coded by what
   it asks of you, with what it forbids R8 to do in the tooltip.
 * **Generated rules.** Classes kept by AGP defaults and generated rules are named as such, so
   they are not blamed on a library.
 * **Project modules.** Rules declared in your own build files are read too, with the same flags.

**Check it: confidence in the numbers**

 * **Keep bar.** The app's code split into kept by its own rules, kept by others, kept together,
   and not kept by a rule.
 * **"In the app".** How many of a library's classes survived R8, and how many were removed,
   merged, or inlined.
 * **Verified by R8.** The tab says whether the numbers come from R8's report or from name
   matching, and `proguardVerifiedByR8` carries it into the JSON.

**Work in it: navigation and reading aids**

 * **Internal/External toggle** that applies to the whole tab, so the pieces add up.
 * **Clickable badges and cards** that jump to the component, the rule line, or the glossary;
   every "+N more" expands in place.
 * **Sticky section links** with counts, and a tab address you can share
   (`report.html#tab=proguard`).
 * **"How to read this tab" and a glossary** for people new to R8 rules.
 * **Opt out.** `proguardAnalysis.set(false)` drops the tab and reads no rule files.

**In your pipeline**

 * `proguardRules`, `proguardReach`, and `classSurvival` in `report.json`, plus a `jq` recipe that
   lists cross-dependency and dead rules by owner (see [Telling the right team](#telling-the-right-team)).


Reports
-------

Each task writes both reports side by side:

```
app/build/reports/ruler/release/
├── report.json
└── report.html
```

`report.html` is a single file with no external resources. It opens offline and contains a
treemap, a component table, size distributions by file type, top-20 lists, per-owner totals,
and, when a dependency ships rules, a [ProGuard tab](#proguard-rules).

`report.json` is the machine-readable form, and it only grows. New releases add fields, and none
removes, renames or retypes one, nor changes what one means. A test compares the model with
[`ruler/api/report-schema.txt`](ruler/api/report-schema.txt), so every addition shows up in a diff.
Read it with a parser that ignores keys it doesn't know.

```json
{
    "name": "com.kibotu.ruler.sample",
    "version": "1.0",
    "variant": "release",
    "downloadSize": 251690,
    "installSize": 473468,
    "components": [
        {
            "name": ":lib",
            "type": "INTERNAL",
            "downloadSize": 18168,
            "installSize": 35223,
            "files": [
                {
                    "name": "/res/layout/activity_lib.xml",
                    "type": "RESOURCE",
                    "downloadSize": 505,
                    "installSize": 487,
                    "owner": "app",
                    "additionalOwners": ["lib-team"],
                    "resourceType": "LAYOUT"
                }
            ],
            "owner": "app",
            "additionalOwners": ["lib-team"]
        }
    ],
    "dynamicFeatures": []
}
```

Components and files are sorted by download size, largest first. `files` is `null` when
`omitFileBreakdown` is set. A component `type` is `INTERNAL` or `EXTERNAL`. A file `type` is
`CLASS`, `RESOURCE`, `ASSET`, `NATIVE_LIB`, `NATIVE_FILE`, or `OTHER`, and a `RESOURCE`
carries a `resourceType` of `DRAWABLE`, `LAYOUT`, `FONT`, `RAW`, `VALUES`, or `OTHER`.
`owner`, `additionalOwners`, `internal`, `resourceType`, `proguardRules`, and `proguardReach`
are left out where they have no value, so treat a missing key as null. A flag of scope
`CROSS_DEPENDENCY` also carries `targets`: the components whose classes that directive reached.


ProGuard rules
--------------

Rules never end up in the APK, so Ruler reads them from your dependencies' AARs and JARs: the
merged consumer `proguard.txt` of an AAR, `META-INF/proguard/*` of a JAR, and the targeted
`META-INF/com.android.tools/r8-*` directories of both. No setup needed.

You get two views:

 * **Breakdown.** Each card has a collapsible "ProGuard Rules" section below its size bars.
 * **ProGuard tab.** It opens with the install size that only other components' rules keep, as
   a share of the app, and top-3 lists of the external and internal components pinning the most
   (internal ones with their owning team) and of what needs a look. Then one card per component,
   most worrying first, with the rule files and:
   * **Outside namespace.** R8 applies a consumer rule to the whole app, so a library that
     keeps `com.mycompany.**` from `com.mycompany.lib` is changing code it doesn't own. A
     library's namespace is the package prefix of its own classes, and rules that name
     another package, or every class, are highlighted line by line. Rules narrowed by
     `extends`, `implements`, or an annotation are marked as by hierarchy: usually fine.
   * **Cross-dependency.** The outside-namespace rules that can be shown to have matched classes
     another component of this app owns. Say `androidx.versionedparcelable` keeping
     `androidx.**Parcelizer` inside `androidx.core:core`, which supersedes the consumer rules core
     ships for itself. The size lands on the component that owns the code, so the library that
     wrote the rule looks smaller than the app it made bigger. A panel ranks the pairs by install
     size and names the rules and the components they reach.
   * **Keep reach.** How much of a component, by install size, is pinned by its own rules
     and how much only by other libraries' rules, plus a list of who affects it. Rules that keep
     only members (`-keepclassmembers`) keep 0 B of classes; with R8's data the card counts the
     members they pin instead. Those are not dead, so they stay until what they guard is gone.
   * **Dead and covered.** In the rule text, purple lines match nothing in the app (with R8's
     `configanalyzer.html`, any rule R8 reports as empty); blue lines match, but other rules
     already do all of it, and the line under it names the rule that does, with its file and line. Check other variants before deleting.
   * **Global options.** `-dontobfuscate`, `-dontoptimize`, and friends, attributed to the
     library that sets them.

Don't want it? `proguardAnalysis.set(false)` leaves the rules alone: the task reads no rule files, and
the report has no ProGuard tab and no ProGuard keys.

Good to know:

 * Without R8's `configanalyzer.html` (AGP 9 with R8), reach matches class names only, so treat
   it as a lower bound; hierarchy rules and the app's own rules are left out. With it, Ruler uses
   the keep radius R8 reports: rules narrowed by `extends`, `implements` or an annotation count,
   rules R8 ignored are dropped, and the ProGuard tab says R8 verified the numbers.
 * Cross-dependency rules are the reason Android asks library authors not to keep a dependency
   package-wide: [optimization for library authors][library-rules]. Where a dependency's rules are
   not yours to narrow, AGP 8.4 and newer can ignore them:
   `optimization.keepRules { it.ignoreFrom("com.example:lib") }`.
 * Project modules declare their rules in build scripts, never in an archive. They are read
   through `configanalyzer.html`, which names the file each rule came from.
 * Otherwise rules are reported from the classpath. The merged configuration R8 actually ran with is
   `outputs/mapping/<variant>/configuration.txt`.


### Telling the right team

Ruler doesn't send anyone a message. It puts what's needed in `report.json`, so your CI can decide
who hears what. Each flag sits under the component that ships the rule, and that component has an
`owner`. This lists the rules that reach into other libraries, or match nothing, by owner:

```sh
jq -r '.components[] | .owner as $owner | .name as $name
  | (.proguardRules // [])[] | (.flags // [])[]
  | select(.scope == "CROSS_DEPENDENCY" or .scope == "NO_MATCH")
  | [($owner // "(no owner)"), $name, .scope, .directive, ((.targets // []) | join(", "))] | @tsv' report.json | sort
```

A third-party library with a bad rule isn't yours to fix. Drop its rules with `ignoreFrom` (see
above), keep the ones you need, and revisit when it ships a fix.


Comparing two builds
--------------------

Ruler measures one build. To see what changed between two, use `ruler-diff`, a small separate tool
that reads two `report.json` files:

```
$ java -jar ruler-diff-<version>.jar old/report.json new/report.json
com.example release  1.0 → 1.1

Download  12.30 MB → 12.50 MB  +200.0 KB (+1.6%)
Install   25.00 MB → 25.40 MB  +400.0 KB (+1.6%)

Components (download size)
  +120.0 KB  androidx.core:core  1.3.2 → 1.5.0
   -30.0 KB  com.example:old-lib 1.0  (gone)
  (4 more under 1.0 KB hidden)

Owners (download size)
  +170.0 KB  core-team

ProGuard rules
  new   :lib  cross dependency  -keep class com.example.** { *; } (reaches com.example:core)
```

It's on Maven Central as `net.kibotu:ruler-diff`, as a runnable jar. Components are the same one across
versions, so a version bump shows up as a change and not as one gone and one new. Pass `--min-delta 0`
to see every change; the default hides anything under 1 KB. It always exits 0 when it could read both
reports, so what to do with the result (post it on a pull request, fail a check) is up to you.


Ownership
---------

List your teams in a YAML file. Ruler reads the entries in order and uses the first match.

```yaml
- identifier: :feature:login
  owner: auth-team

- identifier: "com.mycompany.*"
  owner: core-team
  internal: true

- identifier: androidx.constraintlayout:constraintlayout
  owner: google

- identifier: /res/layout/activity_main.xml
  owners:
    - ui-team
    - design-systems
```

`identifier` matches one of the following:

| Type | Example |
|---|---|
| Gradle module | `:feature:login` |
| Maven dependency | `com.squareup.okhttp3:okhttp` |
| Class | `com.mycompany.MainActivity` |
| Resource or asset path | `/res/layout/activity_main.xml` |
| Dynamic feature | `payments` |

Patterns support `*` for any characters and `?` for one character. Matches are
case-insensitive. A match on a file name overrides the owner of its component.

Use `owner` for a single team and `owners` for several. The first owner is the primary one;
the rest are reported alongside it as `additionalOwners`.

`internal` is optional. It overrides the report's internal/external flag, which is useful
when a Maven coordinate belongs to your own organisation.

Ruler tags the application module itself with the owner `App` when no entry matches it.


Static dependencies
-------------------

Some files have no dependency to attribute them to, such as generated assets or native
compile units. Map them yourself:

```json
[
    { "path": "lib/arm64-v8a/libfoo.so", "id": ":native:foo" },
    { "path": "assets/config.json", "id": ":config" }
]
```

`path` is a literal substring of the file path, not a pattern. When two entries match, the
longer `path` wins. Ruler applies these entries when automatic attribution fails. For native
compile units, Ruler applies them first.


Building
--------

```sh
./gradlew :ruler:build                 # Build and test the plugin.
./gradlew :ruler-diff:build            # Build and test ruler-diff.
./gradlew :ruler:dumpReportSchema      # After an intended, additive change to report.json.
./gradlew -p sample check              # Analyze the sample app end to end.
./gradlew -p sample check -PagpVersion=9.0.1   # ...with another AGP.
./gradlew :ruler:publishToMavenLocal   # Install into ~/.m2 for use in other projects.
```

`sample` is a separate Gradle build that includes this one, so it consumes Ruler exactly like a
real project does. Changes to the plugin take effect immediately. No publish step is needed. Being
a separate build, it finds the Android SDK through `ANDROID_HOME` or its own
`sample/local.properties`.

To work on the HTML report without an Android build:

```sh
./gradlew :ruler:previewReport
./gradlew :ruler:previewReport -Pjson=path/to/report.json
```

If Ruler saved you a few hours hunting down a bloated dependency (or a few megabytes),
consider [buying me a coffee](https://buymeacoffee.com/kibotu).

License
-------

Apache License 2.0. See [LICENSE](LICENSE).

Ruler started as [Spotify's Ruler][upstream] and still builds on its analysis core: APK parsing,
attribution, and the Gradle task wiring. The ProGuard analysis, ownership view, and HTML report
are new in this fork. [NOTICE](NOTICE) carries the original attribution.

 [bloaty]: https://github.com/google/bloaty
 [bundletool]: https://github.com/google/bundletool
 [upstream]: https://github.com/spotify/ruler
 [caliper]: https://github.com/kibotu/caliper
 [library-rules]: https://developer.android.com/topic/performance/app-optimization/library-optimization
