package com.example.demo;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/chatbot")
class ChatbotController {

    private final ChatbotService chatbot;

    ChatbotController(ChatbotService chatbot) {
        this.chatbot = chatbot;
    }

    @PostMapping
    ChatbotResponse chat(@Valid @RequestBody ChatbotRequest request) {
        return chatbot.respond(request.message());
    }

    @ExceptionHandler(ChatbotException.class)
    ResponseEntity<Map<String, Object>> handleChatbotException(ChatbotException exception) {
        return ResponseEntity.status(exception.status())
                .body(Map.of(
                        "success", false,
                        "error", exception.getMessage(),
                        "reply", "",
                        "data", List.of(),
                        "type", "ERROR"
                ));
    }
}

class ChatbotException extends RuntimeException {

    private final HttpStatus status;

    ChatbotException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    ChatbotException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    HttpStatus status() {
        return status;
    }
}
