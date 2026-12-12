package com.example.demo;

import org.springframework.stereotype.Service;

@Service
class ChatbotService {

    private final AdminQueryService adminQueries;
    private final GeminiService gemini;

    ChatbotService(AdminQueryService adminQueries, GeminiService gemini) {
        this.adminQueries = adminQueries;
        this.gemini = gemini;
    }

    ChatbotResponse respond(String message) {
        AdminQueryService.QueryResult result = adminQueries.answer(message.trim());
        String prompt;
        if (result.type().equals("GENERAL_ACADEMIC_ASSISTANCE")) {
            prompt = message.trim();
        } else if (result.type().equals("STUDENT_LIST")) {
            prompt = "The administrator requested a list of students. Include the exact "
                    + "student names found in the verified facts, along with their departments. "
                    + "Never claim names are unavailable when they are present, and never invent "
                    + "names or details. The structured rows are also displayed separately.";
        } else {
            prompt = "Answer using the verified CampusSync facts. When student records or names "
                    + "are present in those facts, include the relevant names and metrics. Never "
                    + "claim names are unavailable when they are present, and never invent names "
                    + "or details. The structured records are also displayed separately.";
        }
        String reply = gemini.generate(prompt, result.verifiedContext());
        return new ChatbotResponse(true, reply, result.data(), result.type());
    }
}
