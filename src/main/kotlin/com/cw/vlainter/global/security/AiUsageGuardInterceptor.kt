package com.cw.vlainter.global.security

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.servlet.HandlerInterceptor
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore

/**
 * AI 호출은 DB 커넥션을 잡은 채 오래 걸리고 서버 비용으로 과금된다.
 * 한 계정이 커넥션 풀이나 AI 사용량을 독점하지 못하도록 동시 실행 수와 호출 횟수를 제한한다.
 */
@Component
class AiUsageGuardInterceptor(
    private val redisWindowCounterService: RedisWindowCounterService
) : HandlerInterceptor {
    private val totalSlots = Semaphore(MAX_CONCURRENT_TOTAL)
    private val runningByUser = ConcurrentHashMap<Long, Int>()

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        if (request.method != "POST" || request.getAttribute(SLOT_ATTRIBUTE) != null) return true
        val userId = (SecurityContextHolder.getContext().authentication?.principal as? AuthPrincipal)?.userId ?: return true

        acquireSlot(userId)
        try {
            enforceWindow("ai:usage:minute:$userId", MAX_PER_MINUTE, Duration.ofMinutes(1))
            enforceWindow("ai:usage:day:$userId", MAX_PER_DAY, Duration.ofDays(1))
        } catch (ex: RuntimeException) {
            releaseSlot(userId)
            throw ex
        }
        request.setAttribute(SLOT_ATTRIBUTE, userId)
        return true
    }

    override fun afterCompletion(request: HttpServletRequest, response: HttpServletResponse, handler: Any, ex: Exception?) {
        val userId = request.getAttribute(SLOT_ATTRIBUTE) as? Long ?: return
        request.removeAttribute(SLOT_ATTRIBUTE)
        releaseSlot(userId)
    }

    private fun acquireSlot(userId: Long) {
        if (!totalSlots.tryAcquire()) throw tooManyRequests("AI 요청이 몰리고 있습니다. 잠시 후 다시 시도해 주세요.")
        var acquired = false
        runningByUser.compute(userId) { _, running ->
            val current = running ?: 0
            acquired = current < MAX_CONCURRENT_PER_USER
            if (acquired) current + 1 else running
        }
        if (!acquired) {
            totalSlots.release()
            throw tooManyRequests("이전 AI 요청이 아직 처리 중입니다. 완료된 뒤 다시 시도해 주세요.")
        }
    }

    private fun releaseSlot(userId: Long) {
        runningByUser.computeIfPresent(userId) { _, running -> (running - 1).takeIf { it > 0 } }
        totalSlots.release()
    }

    private fun enforceWindow(key: String, limit: Long, window: Duration) {
        if (redisWindowCounterService.incrementWithWindow(key, window) > limit) {
            throw tooManyRequests("AI 요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.")
        }
    }

    private fun tooManyRequests(message: String) = ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, message)

    companion object {
        // 기본 커넥션 풀(10)보다 작게 두어 AI 호출이 몰려도 로그인 등 다른 요청이 커넥션을 얻을 수 있게 한다.
        const val MAX_CONCURRENT_TOTAL = 6
        const val MAX_CONCURRENT_PER_USER = 2
        const val MAX_PER_MINUTE = 20L
        const val MAX_PER_DAY = 300L
        private const val SLOT_ATTRIBUTE = "vlainter.aiUsageSlot"
    }
}
