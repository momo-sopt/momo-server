package com.momo.server.global.annotation;

import com.momo.server.global.exception.BusinessException;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Swagger에 표시할 비즈니스 예외를 API 메서드에 선언한다.
 * 각 예외는 문서 생성 시 호출할 수 있는 public 기본 생성자가 필요하다.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ApiExceptions {
    Class<? extends BusinessException>[] value();
}
