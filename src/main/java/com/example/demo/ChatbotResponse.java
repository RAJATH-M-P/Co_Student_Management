package com.example.demo;

import java.util.List;
import java.util.Map;

public record ChatbotResponse(
        boolean success,
        String reply,
        List<Map<String, Object>> data,
        String type) {
}
