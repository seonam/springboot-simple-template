package kr.seonam.springboottemplate.core.domain.user.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class UserTest {
    @Nested
    inner class PhoneLastDigitsTest {
        @Test
        fun `return last four digits of phone`() {
            // given
            val user =
                User(
                    name = "test-user",
                    phone = "01012345678",
                )

            // when
            val response = user.phoneLastDigits()

            // then
            assertEquals("5678", response)
        }
    }

    @Nested
    inner class MaskedPhoneTest {
        @Test
        fun `mask middle digits of phone`() {
            // given
            val user =
                User(
                    name = "test-user",
                    phone = "01012345678",
                )

            // when
            val response = user.maskedPhone()

            // then
            assertEquals("010-****-5678", response)
        }
    }

    @Nested
    inner class DisplayPhoneTest {
        @Test
        fun `format normalized phone for display`() {
            // given
            val user =
                User(
                    name = "test-user",
                    phone = "01012345678",
                )

            // when
            val response = user.displayPhone()

            // then
            assertEquals("010-1234-5678", response)
        }
    }
}
