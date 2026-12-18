package edu.stankin.cogoalmain.service;

import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;

public class DomainError extends RuntimeException {
    public final HttpStatus status;
    public final String code;
    public final String field;

    DomainError(HttpStatus status, String code, String message, String field) {
        super(message);
        this.status = status;
        this.code = code;
        this.field = field;
    }

    static DomainError missing() {
        return new DomainError(HttpStatus.NOT_FOUND, "NOT_FOUND", "Запись не найдена", null);
    }

    static DomainError noProfile() {
        return new DomainError(HttpStatus.NOT_FOUND, "PROFILE_PENDING", "Профиль ещё создаётся. Повторите запрос позже", null);
    }

    static DomainError forbidden() {
        return new DomainError(HttpStatus.FORBIDDEN, "FORBIDDEN", "Недостаточно прав", null);
    }

    static DomainError invalid(String field, String message) {
        return new DomainError(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, field);
    }

    static DomainError conflict(String code, String message) {
        return new DomainError(HttpStatus.CONFLICT, code, message, null);
    }

    static PageRequest page(int page, int size, Sort sort) {
        if (page < 0 || (long) page * size > Integer.MAX_VALUE) throw invalid("page", "Некорректная страница");
        if (size < 1 || size > 100) throw invalid("size", "Размер страницы от 1 до 100");
        return PageRequest.of(page, size, sort);
    }
}
