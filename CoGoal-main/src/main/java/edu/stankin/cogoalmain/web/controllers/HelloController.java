package edu.stankin.cogoalmain.web.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/")
@Tag(name = "Диагностика", description = "Тестовый контроллер")
public class HelloController {

    @GetMapping(value = "HelloWorld")
    @Operation(summary = "Проверка сервиса",
            description = "Возвращает тестовое приветствие без авторизации.")
    public String HelloWorldEndpoint(){
        return "Hello World!";
    }
}