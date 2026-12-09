package com.kibotu.ruler.report

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.kibotu.ruler.model.AppComponent
import com.kibotu.ruler.model.AppFile
import com.kibotu.ruler.model.AppReport
import com.kibotu.ruler.model.ComponentType
import com.kibotu.ruler.model.FileType
import com.kibotu.ruler.model.Pinned
import com.kibotu.ruler.model.ProguardReach
import com.kibotu.ruler.model.ProguardRuleFile
import com.kibotu.ruler.model.RuleFlag
import com.kibotu.ruler.model.RuleImpact
import com.kibotu.ruler.model.RuleMatch
import com.kibotu.ruler.model.RuleScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Drives the real report page in headless Chrome and flips the Internal and External toggles of the
 * ProGuard tab, to check that every part of the tab follows them the same way, and that toggling
 * something off and on again brings back exactly what was there. See [HeadlessChrome].
 */
class ProguardTabFilterTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `the toggles pick whose rules count, and the pinned totals add up`() {
        val all = run()
        assertWithMessage("The page threw while toggling").that(all.flatMap { it.errors }).isEmpty()
        val states = all.associateBy { it.label }

        // Both on: everything, and the baseline the later "both" states must equal.
        val both = states.getValue("both")
        assertThat(both.cards).containsExactly(APP_LIB, INT_RULES, INT_EXT, EXT_RULES, EXT_TARGET)
        assertThat(both.sources[APP_LIB]).containsExactly(EXT_RULES, INT_RULES)
        assertThat(both.sources[EXT_TARGET]).containsExactly(EXT_RULES, INT_RULES, INT_EXT)
        assertThat(both.summary["Ship rules"]).isEqualTo("4")
        assertThat(both.summary["Pinned by other components"]).isEqualTo("460 B")
        // The total splits into what each toggle shows alone, plus the pins between the two kinds, and adds up.
        // Split by whose rules: each part is what that toggle shows alone, so Internal + External = both.
        assertThat(both.pinSplit).isEqualTo("Internal rules 260 B · External rules 200 B")
        assertThat(both.flagged).containsExactly(APP_LIB, INT_RULES, EXT_RULES)
        assertThat(both.cross).containsExactly(INT_RULES, EXT_RULES, INT_EXT).inOrder()

        // Internal only: what internal components' rules pin, in internal and external code alike. No
        // external component as a card or as an owner of rules.
        val internal = states.getValue("internal only")
        assertThat(internal.cards).containsExactly(APP_LIB, INT_RULES, INT_EXT)
        assertThat(internal.sources[APP_LIB]).containsExactly(INT_RULES)
        assertThat(internal.summary["Ship rules"]).isEqualTo("3")
        assertThat(internal.summary["Pinned by other components"]).isEqualTo("260 B")
        assertThat(internal.pinSplit).isEqualTo("On internal code 200 B · On external code 60 B")
        assertThat(internal.flagged).containsExactly(APP_LIB, INT_RULES)
        assertThat(internal.cross).containsExactly(INT_RULES, INT_EXT).inOrder()
        assertThat(internal.tops).doesNotContain(EXT_RULES)
        assertNothingOf(internal, EXT_RULES, EXT_TARGET)

        // External only: the mirror image.
        val external = states.getValue("external only")
        assertThat(external.cards).containsExactly(EXT_RULES, EXT_TARGET)
        assertThat(external.sources[EXT_TARGET]).containsExactly(EXT_RULES)
        assertThat(external.summary["Ship rules"]).isEqualTo("1")
        assertThat(external.summary["Pinned by other components"]).isEqualTo("200 B")
        assertThat(external.pinSplit).isEqualTo("On internal code 100 B · On external code 100 B")
        assertThat(external.flagged).containsExactly(EXT_RULES)
        assertThat(external.cross).containsExactly(EXT_RULES)
        assertNothingOf(external, APP_LIB, INT_RULES, INT_EXT)

        // Neither: an empty tab, not a leftover of the last state.
        val none = states.getValue("neither")
        assertThat(none.cards).isEmpty()
        assertThat(none.flagged).isEmpty()
        assertThat(none.cross).isEmpty()
        assertThat(none.summary["Ship rules"]).isEqualTo("0")
        assertThat(none.summary["Pinned by other components"]).isEqualTo("0 B")

        // Off and on again brings back exactly what was there.
        assertThat(states.getValue("both again")).isEqualTo(both.copy(label = "both again"))
        assertThat(states.getValue("both last")).isEqualTo(both.copy(label = "both last"))
    }

    private fun assertNothingOf(state: Snapshot, vararg names: String) {
        names.forEach { name ->
            assertWithMessage("${state.label}: $name shows up in\n${state.text}").that(state.text.contains(name)).isFalse()
        }
    }

    /** What the tab shows in one state of the toggles. */
    private data class Snapshot(
        val label: String,
        val cards: List<String>,
        /** The rule owners each card lists under "Kept by rules of other components". */
        val sources: Map<String, List<String>>,
        val summary: Map<String, String>,
        /** The line under the pinned total that splits it by the kinds of both ends. */
        val pinSplit: String,
        val tops: List<String>,
        val flagged: List<String>,
        val cross: List<String>,
        /** Script errors up to this state. A render that throws leaves the previous state on screen. */
        val errors: List<String>,
        /** Everything the tab prints outside the glossary, to look for names that should be gone. */
        val text: String,
    )

    private fun run(): List<Snapshot> =
        Json.parseToJsonElement(HeadlessChrome.run(report, DRIVER, tempDir)).jsonArray.map { it.jsonObject.toSnapshot() }

    private fun JsonObject.toSnapshot() = Snapshot(
        label = getValue("label").jsonPrimitive.content,
        cards = strings("cards"),
        sources = getValue("sources").jsonObject.mapValues { (_, v) -> v.jsonArray.map { it.jsonPrimitive.content } },
        summary = getValue("summary").jsonObject.mapValues { (_, v) -> v.jsonPrimitive.content },
        pinSplit = getValue("pinSplit").jsonPrimitive.content,
        tops = strings("tops"),
        flagged = strings("flagged"),
        cross = strings("cross"),
        errors = strings("errors"),
        text = getValue("text").jsonPrimitive.content,
    )

    private fun JsonObject.strings(key: String) = (getValue(key) as JsonArray).map { it.jsonPrimitive.content }

    private companion object {
        const val APP_LIB = ":app-lib"
        const val INT_RULES = ":int-rules"
        const val EXT_RULES = "ext:rules-lib:1.0"
        const val EXT_TARGET = "ext:target:1.0"
        const val INT_EXT = ":int-ext"

        private fun rules(content: String, vararg flags: RuleFlag) = listOf(
            ProguardRuleFile("Consumer rules", "proguard.txt", content, content.lines().count { it.startsWith("-") }, flags = flags.toList().ifEmpty { null }),
        )

        private fun impact(source: String, bytes: Long) = RuleImpact(
            source = source,
            classes = 1,
            kept = Pinned(1, bytes),
            onlyTheirs = Pinned(1, bytes),
            rules = listOf(RuleMatch("-keep class x.Y", 1, bytes)),
        )

        private fun reach(vararg impacts: RuleImpact) = ProguardReach(
            classes = 10,
            bytes = 1000,
            ownKept = Pinned(0, 0),
            othersKept = Pinned(impacts.size, impacts.sumOf { it.kept.bytes }),
            affectedBy = impacts.toList(),
        )

        private fun component(name: String, type: ComponentType, rules: List<ProguardRuleFile>? = null, reach: ProguardReach? = null) =
            AppComponent(
                name = name, type = type, downloadSize = 10, installSize = 20,
                files = listOf(AppFile("x.Y", FileType.CLASS, 10, 20)),
                proguardRules = rules, proguardReach = reach,
            )

        /**
         * Internal `:app-lib` is reached by an external and an internal rule owner; external
         * `ext:target` by the same two. Each owner pins 50 to 200 bytes, so every filter state
         * adds up to a different, checkable total.
         */
        val report = AppReport(
            name = "com.example.app", version = "1", variant = "release", downloadSize = 100, installSize = 200,
            components = listOf(
                component(
                    APP_LIB, ComponentType.INTERNAL,
                    rules("-dontoptimize\n-keep class a.Dead\n", RuleFlag(2, "-keep class a.Dead", RuleScope.NO_MATCH)),
                    reach(impact(EXT_RULES, 100), impact(INT_RULES, 200)),
                ),
                // Its second rule reaches ext:target, so with External off the other end of it is gone.
                component(
                    INT_RULES, ComponentType.INTERNAL,
                    rules(
                        "-keep class b.Dead\n-keep class e.**\n",
                        RuleFlag(1, "-keep class b.Dead", RuleScope.NO_MATCH),
                        RuleFlag(2, "-keep class e.**", RuleScope.CROSS_DEPENDENCY, targets = listOf(EXT_TARGET)),
                    ),
                ),
                // Internal, but the only code its rules reach is external: with External off its cost is gone.
                component(
                    INT_EXT, ComponentType.INTERNAL,
                    rules("-keep class e.**\n", RuleFlag(1, "-keep class e.**", RuleScope.CROSS_DEPENDENCY, targets = listOf(EXT_TARGET))),
                ),
                component(EXT_RULES, ComponentType.EXTERNAL, rules("-dontshrink\n")),
                component(EXT_TARGET, ComponentType.EXTERNAL, reach = reach(impact(EXT_RULES, 100), impact(INT_RULES, 50), impact(INT_EXT, 10))),
            ),
            dynamicFeatures = emptyList(),
            proguardVerifiedByR8 = true,
        )

        /** Opens the tab, flips the toggles through a fixed walk and reports what the tab shows after each step. */
        val DRIVER = """
            var out=[], errors=[];
            window.addEventListener('error',function(e){errors.push(e.message+' @'+e.lineno);});
            function texts(sel){return [].map.call(document.querySelectorAll(sel),function(e){return e.textContent.trim();});}
            function snap(label){
              var sources={};
              [].forEach.call(document.querySelectorAll('#proguardComponents .rule-card'),function(card){
                sources[card.dataset.comp]=[].map.call(card.querySelectorAll('.impact-head > span:first-child > span[data-goto="card"]'),function(e){return e.textContent.trim();});
              });
              var summary={};
              [].forEach.call(document.querySelectorAll('#proguardSummary .summary-card'),function(c){
                summary[c.querySelector('h3').textContent.trim()]=c.querySelector('.value').textContent.trim();
              });
              var text=['proguardSummary','proguardTops','proguardFlags','proguardCross','proguardComponents'].map(function(id){return document.getElementById(id).textContent;}).join(' ');
              out.push({label:label,
                cards:[].map.call(document.querySelectorAll('#proguardComponents .rule-card'),function(c){return c.dataset.comp;}),
                sources:sources,summary:summary,
                pinSplit:((document.querySelector('#proguardSummary .summary-card .sub')||{}).textContent||'').trim(),
                tops:texts('#proguardTops .top-name .nm'),
                flagged:texts('#proguardFlags .module-name-row'),
                cross:texts('#proguardCross .impact-head > span:first-child > span[data-goto="card"]'),
                errors:errors.slice(),text:text});
            }
            function toggle(f){document.querySelector('#proguardFilters [data-filter="'+f+'"]').click();}
            document.getElementById('tabProguard').click();
            snap('both');
            toggle('external'); snap('internal only');
            toggle('external'); snap('both again');
            toggle('internal'); snap('external only');
            toggle('internal'); snap('both last');
            toggle('internal'); toggle('external'); snap('neither');
            var pre=document.createElement('pre'); pre.id='out'; pre.textContent=JSON.stringify(out); document.body.appendChild(pre);
        """.trimIndent()
    }
}
