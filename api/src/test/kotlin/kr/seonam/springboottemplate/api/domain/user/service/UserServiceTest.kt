package kr.seonam.springboottemplate.api.domain.user.service

import kr.seonam.springboottemplate.api.domain.user.dto.CreateUserBody
import kr.seonam.springboottemplate.core.domain.user.helper.UserCreator
import kr.seonam.springboottemplate.core.domain.user.helper.UserReader
import kr.seonam.springboottemplate.core.domain.user.model.User
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever

internal class UserServiceTest {
    private val userReader = mock(UserReader::class.java)
    private val userCreator = mock(UserCreator::class.java)
    private val sut =
        UserService(userReader, userCreator)

    @Test
    fun `샘플 테스트 1`() {
        whenever(userReader.getByUserId(any())).thenReturn(User(1, "name", "01012345678"))

        val response = sut.getByUserId(1)

        assertNotNull(response)
        assertEquals("010-1234-5678", response.phoneDisplay)
        assertEquals("010-****-5678", response.phoneMasked)
    }

    @Test
    fun `샘플 테스트 2`() {
        Mockito.`when`(userCreator.create(any())).thenReturn(User(1, "name", "01012345678"))

        val response =
            sut.create(
                CreateUserBody(" name ", "010-1234-5678"),
            )

        assertEquals("name", response.name)
        assertEquals("01012345678", response.phone)
        assertEquals("5678", response.phoneLastDigits)
    }
}
