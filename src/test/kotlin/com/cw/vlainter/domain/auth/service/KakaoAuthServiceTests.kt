package com.cw.vlainter.domain.auth.service

import com.cw.vlainter.domain.user.entity.UserRole
import com.cw.vlainter.global.config.properties.KakaoProperties
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import org.springframework.web.server.ResponseStatusException

class KakaoAuthServiceTests {
    private val authService: AuthService = mock(AuthService::class.java)

    @Test
    fun `인증된 카카오 이메일이면 로그인한다`() {
        val expected = LoginResult(
            userId = 1L,
            email = "user@vlainter.com",
            name = "사용자",
            role = UserRole.USER,
            accessToken = "access",
            refreshToken = "refresh",
            redirectUri = REDIRECT_URI,
            sessionId = "session",
            authProvider = AuthProviderType.KAKAO
        )
        given(authService.loginOrSignupWithEmail("user@vlainter.com", "사용자", REDIRECT_URI)).willReturn(expected)

        val result = service(""""is_email_valid": true, "is_email_verified": true,""")
            .loginOrSignupWithKakao("code", REDIRECT_URI, null)

        assertThat(result).isEqualTo(expected)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            """"is_email_valid": true, "is_email_verified": false,""",
            """"is_email_valid": false, "is_email_verified": true,"""
        ]
    )
    fun `인증되지 않은 카카오 이메일로는 기존 계정에 로그인할 수 없다`(flags: String) {
        val exception = assertThrows<ResponseStatusException> {
            service(flags).loginOrSignupWithKakao("code", REDIRECT_URI, null)
        }

        assertThat(exception.statusCode).isEqualTo(HttpStatus.FORBIDDEN)
        verifyNoInteractions(authService)
    }

    private fun service(emailFlags: String): KakaoAuthService {
        val builder = RestClient.builder()
        val server = MockRestServiceServer.bindTo(builder).build()
        val properties = KakaoProperties(clientId = "client")
        server.expect(requestTo(properties.tokenUri))
            .andRespond(withSuccess("""{"access_token":"token"}""", MediaType.APPLICATION_JSON))
        server.expect(requestTo(properties.userInfoUri)).andRespond(
            withSuccess(
                """{"id":1,"kakao_account":{$emailFlags"email":"user@vlainter.com","profile":{"nickname":"사용자"}}}""",
                MediaType.APPLICATION_JSON
            )
        )
        return KakaoAuthService(builder, properties, authService)
    }

    companion object {
        private const val REDIRECT_URI = "https://vlainter.online/auth/kakao/callback"
    }
}
