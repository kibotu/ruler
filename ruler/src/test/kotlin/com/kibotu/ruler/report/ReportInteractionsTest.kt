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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Clicks through the parts of the page that point somewhere else, in headless Chrome: lists that
 * hold more than they show, cards that open other cards, and bars and badges that switch tabs.
 * See [HeadlessChrome].
 */
class ReportInteractionsTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `lists expand in place, and cards, bars and badges lead where they say`() {
        val result = Json.parseToJsonElement(HeadlessChrome.run(report, DRIVER, tempDir)).jsonObject
        fun value(key: String) = result.getValue(key).jsonPrimitive.content

        assertWithMessage("The page threw").that(value("errors")).isEqualTo("")
        // Five pinners, three shown, the other two one click away and back.
        assertThat(value("pinnerRows")).isEqualTo("5")
        assertThat(value("pinnerButton")).isEqualTo("Show 2 more")
        assertThat(value("pinnerExpanded")).isEqualTo("visible Show fewer")
        assertThat(value("pinnerCollapsed")).isEqualTo("hidden Show 2 more")
        // The section links count what each section lists, and the glossary link opens the glossary.
        assertThat(value("navCounts")).isEqualTo("5 7 1")
        assertThat(value("navGlossary")).isEqualTo("open")
        // A card under "Global options, broad keeps and dead rules" opens that component's rules.
        assertThat(value("flagCardOpens")).isEqualTo(DEAD)
        // A bar in Insights opens its component in Breakdown.
        assertThat(value("barOpens")).isEqualTo("breakdown $TARGET")
        // An owner badge outside Breakdown filters Breakdown, and goes there.
        assertThat(value("badgeFilters")).isEqualTo("breakdown $TEAM")
        // Every tooltip is the page's own, none is left to the browser's slow title.
        assertThat(value("nativeTitles")).isEqualTo("0")
    }

    private companion object {
        const val TARGET = ":target"
        const val DEAD = "ext:dead:1.0"
        const val TEAM = "core-team"

        private fun impact(source: String, bytes: Long) = RuleImpact(
            source = source,
            classes = 1,
            kept = Pinned(1, bytes),
            onlyTheirs = Pinned(1, bytes),
            rules = listOf(RuleMatch("-keep class t.**", 1, bytes)),
        )

        private fun withRules(name: String, content: String, vararg flags: RuleFlag) = AppComponent(
            name = name, type = ComponentType.EXTERNAL, downloadSize = 10, installSize = 20,
            files = listOf(AppFile("x.Y", FileType.CLASS, 10, 20)),
            proguardRules = listOf(
                ProguardRuleFile("Consumer rules", "proguard.txt", content, 1, flags = flags.toList().ifEmpty { null }),
            ),
        )

        private val pinners = (1..5).map { "ext:pinner$it:1.0" }

        val report = AppReport(
            name = "com.example.app", version = "1", variant = "release", downloadSize = 1000, installSize = 2000,
            components = listOf(
                AppComponent(
                    name = TARGET, type = ComponentType.INTERNAL, downloadSize = 500, installSize = 1000,
                    files = listOf(AppFile("t.Big", FileType.CLASS, 500, 1000)),
                    owner = TEAM,
                    proguardReach = ProguardReach(
                        classes = 5, bytes = 1000, ownKept = Pinned(0, 0),
                        othersKept = Pinned(5, 150),
                        affectedBy = pinners.mapIndexed { i, p -> impact(p, 10L * (i + 1)) },
                    ),
                ),
                withRules(DEAD, "-keep class gone.Thing\n", RuleFlag(1, "-keep class gone.Thing", RuleScope.NO_MATCH)),
            ) + pinners.map { withRules(it, "-keep class t.**\n") },
            dynamicFeatures = emptyList(),
            proguardVerifiedByR8 = true,
        )

        val DRIVER = """
            var out={},errors=[];
            window.addEventListener('error',function(e){errors.push(e.message+' @'+e.lineno);});
            function ${'$'}(s){return document.querySelector(s);}
            function state(btn){return (btn.previousElementSibling.hidden?'hidden':'visible')+' '+btn.textContent;}
            ${'$'}('.tab[data-tab="proguard"]').click();
            var panel=document.querySelectorAll('#proguardTops .pg-top')[0];
            out.pinnerRows=String(panel.querySelectorAll('.top-row').length);
            var more=panel.querySelector('.more-toggle');
            out.pinnerButton=more.textContent;
            more.click(); out.pinnerExpanded=state(more);
            more.click(); out.pinnerCollapsed=state(more);
            out.navCounts=['navPins','navRules','navFlags'].map(function(i){return document.getElementById(i).textContent;}).join(' ');
            ${'$'}('.pg-nav a[data-target="pgGlossary"]').click();
            out.navGlossary=${'$'}('#proguardExplainer').classList.contains('collapsed')?'closed':'open';
            ${'$'}('#proguardFlags .module-header').click();
            var open=${'$'}('#proguardComponents .rule-card .module-details.open');
            out.flagCardOpens=open?open.closest('.rule-card').dataset.comp:'';
            ${'$'}('.tab[data-tab="insights"]').click();
            ${'$'}('#topModulesChart .hbar-row').click();
            var card=${'$'}('#modulesGrid .module-details.open');
            out.barOpens=${'$'}('.tab.active').dataset.tab+' '+(card?card.closest('.module-card').dataset.comp:'');
            ${'$'}('.tab[data-tab="ownership"]').click();
            ${'$'}('#ownerModulesGrid .owner-badge-filter').click();
            out.badgeFilters=${'$'}('.tab.active').dataset.tab+' '+${'$'}('#teamFilterSelect').value;
            out.nativeTitles=String(document.querySelectorAll('.container [title]').length);
            out.errors=errors.join('; ');
            var pre=document.createElement('pre'); pre.id='out'; pre.textContent=JSON.stringify(out); document.body.appendChild(pre);
        """.trimIndent()
    }
}
