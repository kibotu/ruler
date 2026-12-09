package com.kibotu.ruler.diff

internal fun report(vararg components: Component, version: String = "1.0") = Report(
    name = "com.example",
    version = version,
    variant = "release",
    downloadSize = components.sumOf(Component::downloadSize),
    installSize = components.sumOf(Component::installSize),
    components = components.toList(),
)

/** [flags] null means the report has no rule data for the component; empty means it has, and nothing is flagged. */
internal fun component(name: String, download: Long, owner: String? = null, flags: List<Flag>? = null) = Component(
    name = name,
    downloadSize = download,
    installSize = download * 2,
    owner = owner,
    proguardRules = flags?.let { listOf(RuleFile(it)) },
)

internal fun flag(directive: String, scope: String, vararg targets: String) =
    Flag(directive, scope, targets.toList().ifEmpty { null })
