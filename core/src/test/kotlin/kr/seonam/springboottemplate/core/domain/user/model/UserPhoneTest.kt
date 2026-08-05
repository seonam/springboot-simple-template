package kr.seonam.springboottemplate.core.domain.user.model

import kr.seonam.springboottemplate.core.domain.user.exception.InvalidUserPhone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class UserPhoneTest {
    @Nested
    inner class FromTest {
        @Test
        fun `normalize common phone separators`() {
            // given
            val rawPhone = "010-1234-5678"

            // when
            val response = UserPhone.from(rawPhone)

            // then
            assertEquals("01012345678", response.normalized())
        }

        @Test
        fun `reject invalid phone length`() {
            // when, then
            assertThrows<InvalidUserPhone> {
                UserPhone.from("010-123-456")
            }
        }

        @Test
        fun `reject phone without domestic prefix`() {
            // when, then
            assertThrows<InvalidUserPhone> {
                UserPhone.from("1234567890")
            }
        }
    }

    @Nested
    inner class DisplayTest {
        @Test
        fun `format mobile phone`() {
            // given
            val phone = UserPhone.from("01012345678")

            // when
            val response = phone.display()

            // then
            assertEquals("010-1234-5678", response)
        }

        @Test
        fun `format seoul landline phone`() {
            // given
            val phone = UserPhone.from("0212345678")

            // when
            val response = phone.display()

            // then
            assertEquals("02-1234-5678", response)
        }
    }

    @Nested
    inner class MaskedTest {
        @Test
        fun `mask mobile phone`() {
            // given
            val phone = UserPhone.from("01012345678")

            // when
            val response = phone.masked()

            // then
            assertEquals("010-****-5678", response)
        }

        @Test
        fun `mask ten digit phone`() {
            // given
            val phone = UserPhone.from("0311234567")

            // when
            val response = phone.masked()

            // then
            assertEquals("031-***-4567", response)
        }

        @Test
        fun `mask seoul landline phone`() {
            // given
            val phone = UserPhone.from("0212345678")

            // when
            val response = phone.masked()

            // then
            assertEquals("02-****-5678", response)
        }
    }
}
