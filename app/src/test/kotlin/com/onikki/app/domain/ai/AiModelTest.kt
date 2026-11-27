package com.onikki.app.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiModelTest {
    @Test
    fun savedIdBackToModelWithOpusAsDefault() {
        assertEquals(AiModel.SONNET_5, AiModel.of("claude-sonnet-5"))
        assertEquals(AiModel.HAIKU_45, AiModel.of("claude-haiku-4-5"))
        assertEquals(AiModel.OPUS_55, AiModel.of(null))
        assertEquals(AiModel.OPUS_55, AiModel.of("claude-old-model"))
        // Haiku 4.5 rejects the effort setting; the others take it.
        assertFalse(AiModel.HAIKU_45.effort)
        assertTrue(AiModel.OPUS_55.effort && AiModel.SONNET_5.effort)
    }
}
