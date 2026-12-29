package ru.godmod;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class GodAi {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15)).build();

    private GodAi() {}

    public static CompletableFuture<String> ask(String playerName, String question) {
        String key = GodConfig.API_KEY.get();
        if (key == null || key.isBlank()) {
            return CompletableFuture.completedFuture(
                    "Я могу выполнять игровые приказы и отвечать на вопросы, но для умных ответов хозяину нужно указать OpenAI API key в config/godmod-common.toml.");
        }

        JsonObject body = new JsonObject();
        body.addProperty("model", GodConfig.MODEL.get());
        JsonArray messages = new JsonArray();
        JsonObject system = new JsonObject();
        system.addProperty("role", "system");
        system.addProperty("content",
                "Ты — Бог, могущественный и дружелюбный помощник внутри Minecraft. " +
                "Отвечай игроку по-русски, кратко и понятно. Помогай с Minecraft и обычными вопросами. " +
                "Не утверждай, что можешь выполнять действия в игре, если мод их не выполнил.");
        messages.add(system);
        JsonObject user = new JsonObject();
        user.addProperty("role", "user");
        user.addProperty("content", playerName + ": " + question);
        messages.add(user);
        body.add("messages", messages);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.openai.com/v1/chat/completions"))
                .timeout(Duration.ofSeconds(45))
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() < 200 || response.statusCode() >= 300)
                        return "Не получилось связаться с ИИ (HTTP " + response.statusCode() + "). Проверь API key и доступ к API.";
                    try {
                        return JsonParser.parseString(response.body()).getAsJsonObject()
                                .getAsJsonArray("choices").get(0).getAsJsonObject()
                                .getAsJsonObject("message").get("content").getAsString().trim();
                    } catch (Exception e) {
                        return "ИИ прислал ответ в неизвестном формате.";
                    }
                }).exceptionally(e -> "Не удалось подключиться к ИИ: " +
                        (e.getCause() != null ? e.getCause().getMessage() : e.getMessage()));
    }
}
