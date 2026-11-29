package org.futo.inputmethod.latin.uix.actions.writing

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.futo.inputmethod.latin.uix.actions.writingAllowed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class WritingProviderTest {
    @Test fun acceptsCloudAndLocalEndpoints() {
        assertNotNull(WritingConfig(key = "test-key").validatedEndpoint())
        assertNotNull(WritingConfig("http://192.168.0.10:11434/v1/chat/completions").validatedEndpoint())
        assertNotNull(WritingConfig("http://127.0.0.1:8080/v1/chat/completions").validatedEndpoint())
    }

    @Test fun rejectsUnsafeEndpoints() {
        assertNull(WritingConfig("http://8.8.8.8/v1/chat/completions").validatedEndpoint())
        assertNull(WritingConfig("http://192.168.0.10/v1/chat/completions", key = "test-key").validatedEndpoint())
        assertNull(WritingConfig("http://192.168.0.10.example.com/v1/chat/completions").validatedEndpoint())
        assertNull(WritingConfig("https://user:secret@example.com/v1/chat/completions").validatedEndpoint())
        assertNull(WritingConfig("https://example.com/v1/chat/completions?api_key=secret").validatedEndpoint())
    }

    @Test fun returnsOnlyEditedTextAndPreservesFormatting() {
        val response = """{"choices":[{"message":{"content":"  Das stimmt.\nDanke!"},"finish_reason":"stop"}]}"""
        assertEquals("  Das stimmt.\nDanke!", readWritingResult(response))
    }

    @Test fun rejectsPartialAndRefusedResponses() {
        assertThrows(IOException::class.java) {
            readWritingResult("""{"choices":[{"message":{"content":"truncated"},"finish_reason":"length"}]}""")
        }
        assertThrows(IOException::class.java) {
            readWritingResult("""{"choices":[{"message":{"content":"sorry","refusal":"not allowed"}}]}""")
        }
    }

    @Test fun excludesPasswordsAndPrivateEditors() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(writingAllowed(text, 0))
        assertFalse(writingAllowed(text or InputType.TYPE_TEXT_VARIATION_PASSWORD, 0))
        assertFalse(writingAllowed(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, 0))
        assertFalse(writingAllowed(text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, 0))
        assertFalse(writingAllowed(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING))
        assertFalse(writingAllowed(InputType.TYPE_CLASS_NUMBER, 0))
    }
}
