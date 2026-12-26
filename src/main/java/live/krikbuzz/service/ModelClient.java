package live.krikbuzz.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class ModelClient {
    private static final Logger LOG = LoggerFactory.getLogger(ModelClient.class);
    private final ObjectMapper json;
    private final String url, model, key;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(1000)).build();
    private volatile long retryAt;

    ModelClient(ObjectMapper json,
                @Value("${LLM_URL:http://127.0.0.1:8091/v1/chat/completions}") String url,
                @Value("${LLM_MODEL:qwen2.5-0.5b-instruct}") String model,
                @Value("${LLM_API_KEY:}") String key) {
        this.json = json;
        this.url = url;
        this.model = model;
        this.key = key;
    }

    String complete(String system, String prompt, double temperature) {
        if (url.isBlank() || retryAt > System.currentTimeMillis()) return "";
        var body = new HashMap<String,Object>();
        body.put("model",model);
        body.put("temperature",temperature);
        body.put("messages",List.of(Map.of("role","system","content",system),Map.of("role","user","content",prompt)));
        if (model.startsWith("openai/gpt-oss-")) {
            // Groq counts reasoning tokens in this budget, even for one-letter replies.
            body.put("max_completion_tokens",256);
            body.put("reasoning_effort","low");
            body.put("include_reasoning",false);
        } else {
            body.put("max_tokens",8);
        }
        try {
            var request = HttpRequest.newBuilder(URI.create(url)).header("Content-Type","application/json")
                .timeout(Duration.ofMillis(2100)).POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)));
            if (!key.isBlank()) request.header("Authorization","Bearer "+key);
            var response = http.send(request.build(),HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                return json.readTree(response.body()).at("/choices/0/message/content").asText("")
                    .strip().toUpperCase(Locale.ROOT);
            }
            long seconds = response.statusCode() == 429 ? 60 : 15;
            retryAt = System.currentTimeMillis()+seconds*1000;
            LOG.warn("Model returned HTTP {}. Using local rules for {} seconds.",response.statusCode(),seconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | IllegalArgumentException e) {
            retryAt = System.currentTimeMillis()+5000;
            LOG.warn("Model unavailable ({}). Using local rules for 5 seconds.",e.getClass().getSimpleName());
        }
        return "";
    }
}
