package ch.max.exampdfsearch.answer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelInputTest {
    @Test fun plainTextStaysTheSameObject() {
        val s = "Realization of complex multiplication • »I»: »in phase» 90° ω − ü"
        assertSame(s, ModelInput.clean(s))
    }

    /** The slide text that stopped the app (12 ZeroIF LowIF, page 9). */
    @Test fun mathLettersBecomePlain() {
        assertEquals("x t = e = cos ω − j + sin ω", ModelInput.clean("𝑥 𝑡 = 𝑒 = cos 𝜔 − 𝑗 + sin 𝜔"))
        assertEquals("ABab01", ModelInput.clean("𝐀𝐵𝒂𝗯𝟎𝟷"))
    }

    @Test fun otherCharactersOutsideTheBmpAreLeftOut() {
        assertEquals("OFDM  ok", ModelInput.clean("OFDM 😀 ok"))
        assertEquals("a b", ModelInput.clean("a 𓀀b"))
    }

    @Test fun loneSurrogatesAreLeftOut() {
        assertEquals("ab", ModelInput.clean("a\uD835b"))
        assertEquals("ab", ModelInput.clean("a\uDC00b"))
    }

    @Test fun resultHasNoSurrogates() {
        val all = buildString { for (cp in 0x1D400..0x1D7FF step 7) appendCodePoint(cp); append("😀\uD800") }
        assertTrue(ModelInput.clean(all).none { it.isSurrogate() })
    }
}
