package live.krikbuzz.service;

import java.util.Collections;
import java.util.List;
import live.krikbuzz.exception.ApiException;
import live.krikbuzz.model.Account;
import live.krikbuzz.model.ChatMessage;
import live.krikbuzz.repository.ChatRepository;
import org.springframework.stereotype.Service;

@Service
public class ChatService {
    private final ChatRepository messages;
    private final IntelligenceService ai;
    private final MatchFeed feed;

    public ChatService(ChatRepository messages, IntelligenceService ai, MatchFeed feed) {
        this.messages = messages;
        this.ai = ai;
        this.feed = feed;
    }

    public List<ChatMessage> recent() {
        List<ChatMessage> recent = messages.findTop60ByOrderByTimestampDescIdDesc();
        Collections.reverse(recent);
        return recent;
    }

    public ChatMessage send(Account user, String input) {
        String text = InputValidation.clean(input, 280);
        checkRate(user.id());
        if (ai.abusive(text)) throw new ApiException(422, "Please keep the chat respectful.");

        // Moderation runs outside the lock. Recheck before saving concurrent requests.
        synchronized (this) {
            checkRate(user.id());
            ChatMessage message = messages.insert(new ChatMessage(null, "chat", "demo",
                user.id(), user.name(), text, System.currentTimeMillis()));
            feed.publish(message);
            return message;
        }
    }

    private void checkRate(String userId) {
        long cutoff = System.currentTimeMillis() - 10_000;
        if (messages.countByUserIdAndTimestampGreaterThan(userId, cutoff) >= 5) {
            throw new ApiException(429, "Five messages in ten seconds. Give it a moment.");
        }
    }

    void seedWelcomeMessages() {
        String[][] welcome = {
            {"Aarav Mehta", "Let’s go India! 🇮🇳"},
            {"Sia Kapoor", "Who’s your pick for player of the match?"},
            {"Dev Patel", "Backing Kohli today 🔥"},
            {"Maya Roy", "I’m here for the last-over drama 👀"}
        };
        long time = System.currentTimeMillis() - 5000;
        for (int i = 0; i < welcome.length; i++) {
            messages.save(new ChatMessage("welcome-" + i, "chat", "demo", "demo:" + i,
                                         welcome[i][0], welcome[i][1], time + i));
        }
    }
}
