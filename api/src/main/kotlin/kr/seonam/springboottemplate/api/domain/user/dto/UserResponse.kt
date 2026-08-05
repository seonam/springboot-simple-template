package kr.seonam.springboottemplate.api.domain.user.dto

import kr.seonam.springboottemplate.core.domain.user.model.User

class UserResponse(
    val name: String,
    val phone: String,
    val phoneDisplay: String,
    val phoneMasked: String,
    val phoneLastDigits: String,
) {
    companion object {
        fun from(user: User) =
            UserResponse(
                name = user.name,
                phone = user.phone,
                phoneDisplay = user.displayPhone(),
                phoneMasked = user.maskedPhone(),
                phoneLastDigits = user.phoneLastDigits(),
            )
    }
}
