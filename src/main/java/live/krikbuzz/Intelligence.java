package live.krikbuzz;

import static live.krikbuzz.Cricket.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.net.http.*;
import java.text.Normalizer;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
class Intelligence {
    private final ObjectMapper json;
    private final String url = System.getenv().getOrDefault("LLM_URL","http://127.0.0.1:8091/v1/chat/completions");
    private final String model = System.getenv().getOrDefault("LLM_MODEL","qwen2.5-0.5b-instruct");
    private final String key = System.getenv("LLM_API_KEY");
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(600)).build();
    private final ExecutorService worker = new ThreadPoolExecutor(1,1,0L,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(3),new ThreadPoolExecutor.DiscardOldestPolicy());

    Intelligence(ObjectMapper json) { this.json = json; }
    @PreDestroy void stop() { worker.shutdownNow(); }

    String complete(String system, String prompt, double temperature) {
        if (url.isBlank()) return "";
        try {
            var body = Map.of("model",model,"temperature",temperature,"max_tokens",4,"messages",
                List.of(Map.of("role","system","content",system),Map.of("role","user","content",prompt)));
            var request = HttpRequest.newBuilder(URI.create(url)).header("Content-Type","application/json")
                .timeout(Duration.ofMillis(2100)).POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)));
            if (key != null && !key.isBlank()) request.header("Authorization","Bearer "+key);
            var response = http.send(request.build(),HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200)
                return json.readTree(response.body()).at("/choices/0/message/content").asText("").strip().toUpperCase(Locale.ROOT);
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        catch (Exception ignored) { /* Fail to the verified local rendering. */ }
        return "";
    }
    // Constrained generation: only strings derived from the delivery can be published.
    static List<String> lines(String bat, String bowl, String outcome) {
        return switch (outcome) {
            case "W" -> List.of("Wicket! "+bowl+" dismisses "+bat+".",bat+" is out! A wicket for "+bowl+".","Gone! "+bowl+" ends "+bat+"’s innings.");
            case "Wd" -> List.of("Wide from "+bowl+". One extra.","Too wide! "+bowl+" must bowl that again.","A wide adds one to the total.");
            case "Nb" -> List.of("No-ball from "+bowl+". Free hit coming up!","One extra and a free hit to follow.","No-ball! "+bat+" gets a free hit.");
            case "0" -> List.of(bowl+" keeps "+bat+" scoreless.","No run for "+bat+" this time.","Dot ball. Nothing off "+bowl+".");
            case "1" -> List.of(bat+" picks up a single.",bat+" takes one off "+bowl+".","One run for "+bat+".");
            case "4" -> List.of("Four! "+bat+" finds the boundary.",bat+" adds four off "+bowl+".","To the rope! Four runs for "+bat+".");
            case "6" -> List.of("Six! "+bat+" clears the ropes.","Over the boundary! Six to "+bat+".",bat+" sends "+bowl+" for six!");
            default -> List.of(bat+" adds "+outcome+" runs.",outcome+" off "+bowl+" for "+bat+".",bat+" collects "+outcome+".");
        };
    }
    String select(String task, List<String> options, double temperature) {
        String reply = complete("Reply only A, B or C. "+task,
            "A. "+options.get(0)+"\nB. "+options.get(1)+"\nC. "+options.get(2),temperature);
        return options.get(reply.startsWith("B") ? 1 : reply.startsWith("C") ? 2 : 0);
    }
    void comment(Ball b, Consumer<String> send) {
        worker.execute(() -> send.accept(select("Pick the liveliest cricket commentary for this delivery.",
            lines(b.batter(),b.bowler(),b.outcome()),0.95)));
    }

    void recap(Score s, Consumer<List<String>> send) {
        worker.execute(() -> {
            int fours = s.batters().stream().mapToInt(Batter::fours).sum();
            int sixes = s.batters().stream().mapToInt(Batter::sixes).sum();
            var bowler = s.bowlers().stream().max(Comparator.comparingInt(Bowler::wickets)
                .thenComparingInt(p -> -p.runs())).orElseThrow();
            var facts = new ArrayList<>(List.of(top(s),
                "The batters hit "+fours+" fours and "+sixes+" sixes.",
                bowler.name()+" took "+bowler.wickets()+" for "+bowler.runs()+"."));
            String headline = select("Lead the innings recap with the most noteworthy highlight.",facts,0);
            facts.remove(headline);
            facts.add(0,headline);
            send.accept(facts);
        });
    }

    private static final Pattern ABUSE = Pattern.compile(
        "\\b(f+u+c+k+\\w*|sh[i1]t\\w*|b[i1]tch\\w*|bastard\\w*|asshole\\w*|dick\\w*|cunt\\w*|idiot\\w*|moron\\w*|scumbag\\w*|stupid|losers?|retard\\w*|trash|dumb\\w*|nigg\\w*|kys|kill (you\\w*|urself|him|her|them)|go die|hate you|chuti\\w*|madarch\\w*|bhench\\w*|bench\\w*|gandu)\\b");
    boolean abusive(String text) {
        String normalized = Normalizer.normalize(text,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
            .replaceAll("\\p{Cf}","").replace('@','a').replace('0','o').replace('3','e').replace('$','s');
        if (ABUSE.matcher(normalized).find() || ABUSE.matcher(normalized.replaceAll("[^a-z0-9]","")).find()) return true;
        return complete("Classify the cricket fan message. Insults, hate or threats are ABUSE. Sports talk is SAFE. Output SAFE or ABUSE only.",text,0).startsWith("ABUS");
    }

    static final String REFUSE = "I can only answer from this match’s recorded balls. Try asking about the score, top scorer or run rate.";
    static String top(Score score) {
        int best = score.batters().stream().mapToInt(Batter::runs).max().orElse(0);
        if (best == 0) return "No batter has scored yet.";
        var names = score.batters().stream().filter(b -> b.runs()==best).map(Batter::name).toList();
        return String.join(" and ",names)+(names.size()==1 ? " leads" : " are tied")+" with "+best+" runs.";
    }
    String answer(Ball b, String input) {
        String q = input.toLowerCase(Locale.ROOT).replaceAll("[?'’!.,]","").strip().replaceAll("\\s+"," ");
        Score s = b.score();
        String shortAnswer, context = s.team()+" are "+s.runs()+"/"+s.wickets()+" after "+s.overs()+" overs.";
        if (q.matches("((who(s| is| has)?|show me|tell me) )?(the )?(current )?(top scorer|highest (run )?scorer|scored (the )?most runs|most runs|leading (run )?scorer)( (right now|so far|this innings|in this match))?")) {
            if (b.first()!=null && !q.endsWith("this innings")) {
                var all = new ArrayList<>(s.batters());
                all.addAll(b.first().batters());
                int max = all.stream().mapToInt(Batter::runs).max().orElse(0);
                var best = all.stream().filter(a->a.runs()==max).map(Batter::name).toList();
                shortAnswer = max == 0 ? "No batter has scored yet." : String.join(" and ",best)
                    + (best.size()==1 ? " leads" : " are tied")+" with "+max+" runs in the match.";
            } else shortAnswer = top(s);
        } else if (q.matches("((what(s| is)|show me) )?(the )?(current |live |match )?score( now| so far)?")) {
            shortAnswer = context; context = "The run rate is "+s.runRate()+".";
        } else if (q.matches("(what(s| is) )?(the )?(current )?(run rate|crr)")) {
            shortAnswer = "The current run rate is "+s.runRate()+" runs per over.";
        } else if (q.matches("how many (fours|sixes|boundaries|wickets|runs|overs|extras)( so far| this innings| have fallen| have been hit)?")) {
            int fours = s.batters().stream().mapToInt(Batter::fours).sum();
            int sixes = s.batters().stream().mapToInt(Batter::sixes).sum();
            shortAnswer = q.contains("hit") || q.matches(".*(fours|sixes|boundaries).*") ?
                "This innings has "+(fours+sixes)+" boundaries, "+fours+" fours and "+sixes+" sixes." :
                "There have been "+s.extras()+" extras this innings. "+context;
            context = "";
        } else if (q.matches("who(s| is) (batting|on strike|the striker|at the crease)( now)?") && !s.finished()) {
            shortAnswer = s.batters().get(s.striker()).name()+" is on strike with "+s.batters().get(s.partner()).name()+" at the other end.";
        } else if (q.matches("(what(s| is) (the )?target|how many runs (are )?(needed|required)( to win)?)") && b.first()!=null && !s.finished()) {
            shortAnswer = "Australia need "+(b.first().runs()+1-s.runs())+" off "+(120-s.legalBalls())+" balls to reach "+(b.first().runs()+1)+".";
        } else if (q.matches("(what happened (on )?(the )?)?last ball")) {
            shortAnswer = b.commentary();
        } else if (q.matches("(how many )?runs (in )?this over")) {
            shortAnswer = b.overRuns()+" runs from over "+b.over()+".";
        } else return REFUSE;
        if (context.isEmpty()) context = "The current run rate is "+s.runRate()+".";
        return select("Choose the clearest factual answer to this cricket question: "+q,
            List.of(shortAnswer,shortAnswer+" "+context,context+" "+shortAnswer),0);
    }
}
