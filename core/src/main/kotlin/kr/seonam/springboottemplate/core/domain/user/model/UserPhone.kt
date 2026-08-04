package kr.seonam.springboottemplate.core.domain.user.model

import kr.seonam.springboottemplate.core.domain.user.exception.InvalidUserPhone

class UserPhone private constructor(
    val digits: String,
) {
    fun normalized(): String = digits

    fun lastDigits(): String = digits.takeLast(LAST_DIGIT_COUNT)

    fun masked(): String =
        display().replace(middleDigitsPattern) {
            "*".repeat(it.value.length)
        }

    fun display(): String =
        when {
            digits.startsWith(SEOUL_AREA_CODE) && digits.length == SEOUL_PHONE_LENGTH ->
                "${digits.substring(0, 2)}-${digits.substring(2, 6)}-${digits.substring(6)}"

            digits.startsWith(SEOUL_AREA_CODE) ->
                "${digits.substring(0, 2)}-${digits.substring(2, 5)}-${digits.substring(5)}"

            digits.length == LANDLINE_PHONE_LENGTH ->
                "${digits.substring(0, 3)}-${digits.substring(3, 6)}-${digits.substring(6)}"

            else ->
                "${digits.substring(0, 3)}-${digits.substring(3, 7)}-${digits.substring(7)}"
        }

    companion object {
        private const val LAST_DIGIT_COUNT = 4
        private const val LANDLINE_PHONE_LENGTH = 10
        private const val SEOUL_PHONE_LENGTH = 10
        private const val SEOUL_AREA_CODE = "02"
        private val separatorPattern = Regex("[\\s\\-().]")
        private val middleDigitsPattern = Regex("(?<=-)\\d+(?=-)")
        private val phonePattern = Regex("^(02\\d{7,8}|0\\d{9,10})$")

        fun from(raw: String): UserPhone {
            val digits = raw.trim().replace(separatorPattern, "")

            if (!phonePattern.matches(digits)) {
                throw InvalidUserPhone()
            }

            return UserPhone(digits)
        }
    }
}
