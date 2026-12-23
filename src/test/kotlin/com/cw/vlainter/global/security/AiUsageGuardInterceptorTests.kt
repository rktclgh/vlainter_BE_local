package com.cw.vlainter.global.security

import com.cw.vlainter.global.config.AiUsageWebConfig
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.springframework.http.HttpStatus
import org.springframework.http.server.PathContainer
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.util.pattern.PathPatternParser
import java.time.Duration

class AiUsageGuardInterceptorTests {
    private var windowCount = 1L
    private val counter = mock(RedisWindowCounterService::class.java) { invocation ->
        if (invocation.method.returnType == Long::class.javaPrimitiveType) windowCount else null
    }
    private val interceptor = AiUsageGuardInterceptor(counter)

    @AfterEach
    fun clearContext() = SecurityContextHolder.clearContext()

    @Test
    fun `한 사용자의 동시 AI 요청 수를 제한하고 끝나면 다시 허용한다`() {
        loginAs(1L)
        val first = begin()
        begin()
        assertTooMany { begin() }

        end(first)

        begin()
    }

    @Test
    fun `여러 사용자가 몰려도 전체 동시 실행 수를 넘지 않는다`() {
        (1L..3L).forEach { userId ->
            loginAs(userId)
            repeat(AiUsageGuardInterceptor.MAX_CONCURRENT_PER_USER) { begin() }
        }

        loginAs(99L)
        assertTooMany { begin() }
    }

    @Test
    fun `호출 횟수 초과로 거절된 요청은 실행 슬롯을 점유하지 않는다`() {
        loginAs(1L)
        windowCount = AiUsageGuardInterceptor.MAX_PER_DAY + 1
        repeat(10) { assertTooMany { begin() } }

        windowCount = 1L
        repeat(AiUsageGuardInterceptor.MAX_CONCURRENT_PER_USER) { begin() }
    }

    @Test
    fun `조회 요청은 제한하지 않는다`() {
        loginAs(1L)
        windowCount = Long.MAX_VALUE

        assertThat(interceptor.preHandle(MockHttpServletRequest("GET", "/"), MockHttpServletResponse(), Any())).isTrue()
    }

    @Test
    fun `AI를 호출하는 경로만 대상으로 한다`() {
        val patterns = AiUsageWebConfig.AI_PATHS.map(PathPatternParser.defaultInstance::parse)
        fun guarded(path: String) = patterns.any { it.matches(PathContainer.parsePath(path)) }

        assertThat(guarded("/api/interview/tech/sessions/3/answers")).isTrue()
        assertThat(guarded("/api/student/courses/5/materials/7/analyze")).isTrue()
        assertThat(guarded("/api/interview/tech/sessions/3/dismiss")).isFalse()
        assertThat(guarded("/api/student/courses/5/materials")).isFalse()
        assertThat(guarded("/api/auth/login")).isFalse()
    }

    private fun loginAs(userId: Long) {
        val principal = AuthPrincipal(userId = userId, email = "user$userId@vlainter.com", sessionId = "s$userId")
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(principal, null, emptyList())
    }

    private fun begin(): MockHttpServletRequest {
        val request = MockHttpServletRequest("POST", "/api/interview/tech/sessions")
        interceptor.preHandle(request, MockHttpServletResponse(), Any())
        return request
    }

    private fun end(request: MockHttpServletRequest) =
        interceptor.afterCompletion(request, MockHttpServletResponse(), Any(), null)

    private fun assertTooMany(action: () -> Unit) {
        val exception = assertThrows<ResponseStatusException> { action() }
        assertThat(exception.statusCode).isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
    }
}
