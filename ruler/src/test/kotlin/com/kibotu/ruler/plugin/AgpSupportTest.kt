package com.kibotu.ruler.plugin

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class AgpSupportTest {

    @Test
    fun `the floor and anything newer is supported`() {
        val floor = AgpSupport.FLOOR

        assertThat(AgpSupport.warning(floor)).isNull()
        assertThat(AgpSupport.warning(AgpSupport.Version(floor.major, floor.minor, floor.micro + 1))).isNull()
        assertThat(AgpSupport.warning(AgpSupport.Version(floor.major, floor.minor + 1, 0))).isNull()
        assertThat(AgpSupport.warning(AgpSupport.Version(floor.major + 1, 0, 0))).isNull()
    }

    @Test
    fun `anything older says what is supported and what was found`() {
        assertThat(AgpSupport.warning(AgpSupport.Version(8, 13, 2)))
            .isEqualTo(
                "Ruler is tested with Android Gradle plugin ${AgpSupport.FLOOR} and newer, and this build uses 8.13.2. " +
                    "It may still work. If it does not, please update AGP.",
            )
        assertThat(AgpSupport.warning(AgpSupport.Version(9, 0, 0))).isNotNull()
    }
}
