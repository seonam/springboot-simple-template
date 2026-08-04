package kr.seonam.springboottemplate.api.domain.user.controller

import kr.seonam.springboottemplate.api.core.ControllerTestConfig
import kr.seonam.springboottemplate.api.domain.user.dto.UserResponse
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultHandlers.print
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

class UserControllerTest : ControllerTestConfig() {
    @Test
    fun `simple test`() {
        whenever(userService.getByUserId(any())).thenReturn(
            UserResponse(
                name = "hi",
                phone = "01000000000",
                phoneDisplay = "010-0000-0000",
                phoneMasked = "010-****-0000",
                phoneLastDigits = "0000",
            ),
        )

        // when
        val result = mockMvc.perform(get("/v1/users/1"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.name").value("hi"))
            .andExpect(jsonPath("$.data.phoneDisplay").value("010-0000-0000"))
            .andExpect(jsonPath("$.data.phoneMasked").value("010-****-0000"))
            .andDo(print())
    }
}
