package com.cw.vlainter.global.config

import com.cw.vlainter.global.security.AiUsageGuardInterceptor
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class AiUsageWebConfig(
    private val aiUsageGuardInterceptor: AiUsageGuardInterceptor
) : WebMvcConfigurer {
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(aiUsageGuardInterceptor).addPathPatterns(AI_PATHS)
    }

    companion object {
        val AI_PATHS = listOf(
            "/api/interview/mock/documents/*/ingestion",
            "/api/interview/mock/sessions",
            "/api/interview/mock/sessions/*/answers",
            "/api/interview/tech/sessions",
            "/api/interview/tech/sessions/*/answers",
            "/api/student/courses/*/youtube-materials",
            "/api/student/courses/*/materials/*/analyze",
            "/api/student/courses/*/summary-documents",
            "/api/student/courses/*/summary-preview",
            "/api/student/courses/*/sessions",
            "/api/student/courses/wrong-answer-sets/*/retest",
            "/api/student/courses/sessions/*/submit"
        )
    }
}
