package kr.seonam.springboottemplate.core.domain.user.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class UserCreateOptionTest {
    @Nested
    inner class ToUserTest {
        @Test
        fun `normalize phone when converting to user`() {
            // given
            val option =
                UserCreateOption(
                    name = "test-user",
                    phone = "010-1234-5678",
                )

            // when
            val response = option.toUser()

            // then
            assertEquals("01012345678", response.phone)
        }
    }
}
