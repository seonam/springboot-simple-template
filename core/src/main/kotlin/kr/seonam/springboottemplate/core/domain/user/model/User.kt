package kr.seonam.springboottemplate.core.domain.user.model

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import kr.seonam.springboottemplate.core.common.model.BaseEntity

@Entity(name = "user")
class User(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
    @Column(
        nullable = false,
        unique = false,
        length = 100,
    )
    val name: String,
    @Column(
        nullable = false,
        unique = false,
        length = 20,
    )
    val phone: String,
) : BaseEntity() {
    private val userPhone: UserPhone
        get() = UserPhone.from(phone)

    fun phoneLastDigits(): String = userPhone.lastDigits()

    fun maskedPhone(): String = userPhone.masked()

    fun displayPhone(): String = userPhone.display()
}
