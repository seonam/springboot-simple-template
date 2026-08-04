package kr.seonam.springboottemplate.api.domain.user.dto

import kr.seonam.springboottemplate.core.domain.user.model.UserCreateOption

class CreateUserBody(
    val name: String,
    val phone: String,
) {
    fun toOption(): UserCreateOption =
        UserCreateOption(
            name = name.trim(),
            phone = phone,
        )
}
