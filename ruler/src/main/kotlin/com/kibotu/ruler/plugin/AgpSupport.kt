package com.kibotu.ruler.plugin

/**
 * Which Android Gradle plugins Ruler is tested with. Ruler leans on the bundletool and the Android
 * tools that AGP brings, so an AGP it has never met may break in ways it cannot explain.
 */
internal object AgpSupport {

    /** The oldest AGP that CI builds the sample with. */
    val FLOOR = Version(9, 0, 1)

    data class Version(val major: Int, val minor: Int, val micro: Int) : Comparable<Version> {
        override fun compareTo(other: Version) = compareValuesBy(this, other, Version::major, Version::minor, Version::micro)
        override fun toString() = "$major.$minor.$micro"
    }

    /** What to tell whoever applies Ruler on [found], or null when [found] is supported. */
    fun warning(found: Version): String? = if (found >= FLOOR) {
        null
    } else {
        "Ruler is tested with Android Gradle plugin $FLOOR and newer, and this build uses $found. " +
            "It may still work. If it does not, please update AGP."
    }
}
