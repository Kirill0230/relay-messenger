package ru.relay.presentation.http

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64
import java.util.Collections
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Component
class RelaySessions(
    @Value("\${RELAY_SESSION_SECRET:}") private val secret: String,
) {
    fun issue(id: UUID): String {
        check(secret.length >= 32) { "RELAY_SESSION_SECRET must contain at least 32 characters" }
        val payload = "$id.${Instant.now().plusSeconds(86_400).epochSecond}"
        return "$payload.${signature(payload)}"
    }

    fun verify(token: String): UUID? {
        if (secret.length < 32 || token.length > 128) return null
        val parts = token.split('.')
        if (parts.size != 3) return null
        val expiry = parts[1].toLongOrNull() ?: return null
        if (expiry <= Instant.now().epochSecond) return null
        val expected = signature("${parts[0]}.${parts[1]}")
        if (!MessageDigest.isEqual(expected.toByteArray(), parts[2].toByteArray())) return null
        return runCatching { UUID.fromString(parts[0]) }.getOrNull()
    }

    private fun signature(payload: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(), "HmacSHA256"))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(payload.toByteArray()))
    }
}

@Component
class RelaySessionFilter(
    private val sessions: RelaySessions,
    @Value("\${RELAY_LEGACY_API:false}") private val legacyApi: Boolean,
) : OncePerRequestFilter() {
    override fun shouldNotFilter(request: HttpServletRequest): Boolean {
        val path = request.servletPath
        return legacyApi ||
            !(
                path == "/api/chats" ||
                    path.startsWith("/api/chats/") ||
                    path == "/api/users/me" ||
                    path.startsWith("/api/users/me/") ||
                    (path == "/api/users" && request.method == "POST")
            )
    }

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        if (request.servletPath == "/api/users" && request.method == "POST") {
            response.sendError(405)
            return
        }
        val token = request.getHeader("Authorization")?.takeIf { it.startsWith("Bearer ") }?.substring(7)
        val userId = token?.let(sessions::verify)
        if (userId == null) {
            response.sendError(401)
            return
        }
        chain.doFilter(
            object : HttpServletRequestWrapper(request) {
                override fun getHeader(name: String): String? =
                    if (name.equals(USER_ID_HEADER, ignoreCase = true)) userId.toString() else super.getHeader(name)

                override fun getHeaders(name: String): java.util.Enumeration<String> =
                    if (name.equals(USER_ID_HEADER, ignoreCase = true)) {
                        Collections.enumeration(listOf(userId.toString()))
                    } else {
                        super.getHeaders(name)
                    }

                override fun getHeaderNames(): java.util.Enumeration<String> =
                    Collections.enumeration(
                        Collections.list(super.getHeaderNames()).filterNot { it.equals(USER_ID_HEADER, true) } +
                            USER_ID_HEADER,
                    )
            },
            response,
        )
    }
}
