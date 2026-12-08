package com.kibotu.ruler.model

import kotlinx.serialization.Serializable

/** Analysis report of an app. */
@Serializable
data class AppReport(
    val name: String,
    val version: String,
    val variant: String,
    override val downloadSize: Long,
    override val installSize: Long,
    val components: List<AppComponent>,
    val dynamicFeatures: List<DynamicFeature>,
    /** Whether the ProGuard analysis rests on what R8 reports it kept, rather than on matching class names. */
    val proguardVerifiedByR8: Boolean = false,
    /** The Ruler that wrote this report. Empty when it ran from a source checkout. */
    val rulerVersion: String = "",
) : Measurable
