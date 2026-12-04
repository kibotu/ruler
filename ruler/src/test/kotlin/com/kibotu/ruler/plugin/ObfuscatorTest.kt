package com.kibotu.ruler.plugin

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

class ObfuscatorTest {

    @Test
    fun `dexguard writes a separate bundle next to the standard one`() {
        val bundle = File("/build/outputs/bundle/release/app-release.aab")

        assertThat(Obfuscator.DEXGUARD.protectedBundle(bundle))
            .isEqualTo(File("/build/outputs/bundle/release/app-release-protected.aab"))
    }

}
