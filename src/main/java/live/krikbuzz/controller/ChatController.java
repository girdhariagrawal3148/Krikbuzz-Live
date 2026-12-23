package live.krikbuzz.controller;

import java.util.List;
import live.krikbuzz.dto.ChatRequest;
import live.krikbuzz.model.ChatMessage;
import live.krikbuzz.service.AuthService;
import live.krikbuzz.service.ChatService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/demo/chat")
public class ChatController {
    private final ChatService chat;
    private final AuthService auth;

    public ChatController(ChatService chat, AuthService auth) {
        this.chat = chat;
        this.auth = auth;
    }

    @GetMapping
    public List<ChatMessage> messages() {
        return chat.recent();
    }

    @PostMapping
    public ChatMessage send(@RequestHeader(value = "Authorization", required = false) String header,
                            @RequestBody ChatRequest request) {
        return chat.send(auth.require(header), request.text());
    }
}
