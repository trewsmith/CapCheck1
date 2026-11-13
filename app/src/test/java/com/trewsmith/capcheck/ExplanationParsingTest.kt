package com.trewsmith.capcheck

import org.junit.Assert.assertEquals
import org.junit.Test

class ExplanationParsingTest {

    @Test
    fun parseExplanationSections_capturesMultiLineBlocks() {
        val raw = """
            Context: First line of context.
            Second line of context.

            Why it matters: First why line.
            Second why line.
            - bullet A
            - bullet B

            What to watch: First watch line.
            Second watch line.
        """.trimIndent()

        val parsed = parseExplanationSections(raw)

        assertEquals(
            "First line of context.\nSecond line of context.",
            parsed.context
        )
        assertEquals(
            "First why line.\nSecond why line.\n- bullet A\n- bullet B",
            parsed.whyItMatters
        )
        assertEquals(
            "First watch line.\nSecond watch line.",
            parsed.whatToWatch
        )
    }

    @Test
    fun parseExplanationSections_noHeaders_fallsBackToRaw() {
        val raw = "This is an unstructured answer.\nIt should not be dropped."
        val parsed = parseExplanationSections(raw)

        assertEquals(raw, parsed.context)
        assertEquals("", parsed.whyItMatters)
        assertEquals("", parsed.whatToWatch)
    }
}

