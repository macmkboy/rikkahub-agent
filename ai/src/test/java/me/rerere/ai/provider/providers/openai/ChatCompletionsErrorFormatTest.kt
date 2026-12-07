package me.rerere.ai.provider.providers.openai

import me.rerere.ai.util.configureSessionHeaders
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatCompletionsErrorFormatTest {

    @Test
    fun `formatHttpErrorBody strips style blocks before truncating HTML 405 WAF pages`() {
        val html405 = """
            <!doctype html>
            <html>
            <head>
              <style>
                html, body, div, a, h2, p { margin: 0; padding: 0; ${"font-family: sans-serif; ".repeat(20)} }
              </style>
            </head>
            <body>
              <h2>405 Method Not Allowed</h2>
              <p>Sorry, your request has been blocked as it may cause potential threats to the server's security.</p>
            </body>
            </html>
        """.trimIndent()

        val formatted = formatHttpErrorBody(405, html405, "Method Not Allowed")

        assertFalse("CSS leaked into formatted error: $formatted", formatted.contains("margin: 0"))
        assertTrue(formatted.contains("405 Method Not Allowed"))
        assertTrue(formatted.contains("blocked"))
        assertTrue(formatted.contains("WAF"))
    }

    @Test
    fun `configureSessionHeaders omits X-Session-ID for InternAI hosts`() {
        val internReq = Request.Builder()
            .url("https://chat.intern-ai.org.cn/api/v1/chat/completions")
            .configureSessionHeaders("https://chat.intern-ai.org.cn/api/v1", "session-123")
            .build()
        assertNull(internReq.header("X-Session-ID"))

        val normalReq = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .configureSessionHeaders("https://api.openai.com/v1", "session-123")
            .build()
        assertEquals("session-123", normalReq.header("X-Session-ID"))
    }
}
