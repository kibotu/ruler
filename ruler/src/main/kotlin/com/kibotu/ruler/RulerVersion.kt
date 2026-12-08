package com.kibotu.ruler

import java.util.Properties

/** The version of this plugin, as the build stamped it into `ruler.properties`. */
object RulerVersion {

    val current: String by lazy {
        val properties = Properties()
        RulerVersion::class.java.getResourceAsStream("/ruler.properties")?.use(properties::load)
        properties.getProperty("version")?.takeUnless { it == "unspecified" }.orEmpty()
    }
}
