package kr.seonam.springboottemplate.core.domain.user.exception

import kr.seonam.springboottemplate.common.exception.BadRequestException

class InvalidUserPhone : BadRequestException("전화번호 형식이 올바르지 않습니다.")
