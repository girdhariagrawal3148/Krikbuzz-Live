package live.krikbuzz;

import static live.krikbuzz.Cricket.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;
import java.util.*;
import java.util.function.Consumer;
import jakarta.annotation.PostConstruct;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;

@Service
class Match {
    @Document("predictions")
    @CompoundIndex(def="{'round':1,'innings':1,'over':1,'userId':1}", unique=true)
    record Pick(@Id String id, int round, int innings, int over, String userId, String name, String bucket, Integer points) {}
    @Document("messages")
    @CompoundIndex(def="{'userId':1,'timestamp':-1}")
    @CompoundIndex(def="{'timestamp':-1}")
    record Chat(@Id String id, String type, String matchId, String userId, String name, String text, long timestamp) {}
    record Leader(String userId, String name, int points, int correct) {}
    @Document("recaps")
    record Recap(@Id long seq, String type, int round, int innings, String team,
                 String score, List<String> highlights) {}
    private final MongoTemplate db;
    private final Intelligence ai;
    private volatile Ball latest;
    private Consumer<Object> publish = e -> {};
    private static final Sort NEWEST = Sort.by(Sort.Direction.DESC,"seq");

    Match(MongoTemplate db, Intelligence ai) { this.db = db; this.ai = ai; }
    @PostConstruct void start() {
        latest = db.findOne(new Query().with(NEWEST), Ball.class);
        if (latest == null) {
            String[][] welcome = {{"Aarav Mehta","Let’s go India! 🇮🇳"},
                {"Sia Kapoor","Who’s your pick for player of the match?"},
                {"Dev Patel","Backing Kohli today 🔥"},
                {"Maya Roy","I’m here for the last-over drama 👀"}};
            long start = System.currentTimeMillis();
            for (int i=0; i<welcome.length; i++) {
                db.save(new Chat("welcome-"+i,"chat","demo","demo:"+i,welcome[i][0],welcome[i][1],start-5000+i));
            }
            // Give the demo a reproducible opening spell on its first boot.
            int[] opening = {1,0,4,2,0,1, 0,1,1,4,-2,0,2, 4,1,0,6,1,0, 1,1,2,-1,0,4,
                0,4,1,0,1,2, 1,0,6,1,0,1, 4,0,-3,2,1,1,0, 1,4,1,0,2,0, 1,4,0};
            long time = System.currentTimeMillis() - opening.length * 2500L;
            for (int outcome : opening) {
                latest = db.insert(play(latest,outcome,time));
                time += 2500;
            }
        }
        // Reconcile a crash between storing an over-ending ball and awarding points.
        settle(latest);
        Ball end = db.findOne(query(where("score.finished").is(true)).with(NEWEST), Ball.class);
        if (end != null && !db.exists(query(where("_id").is(end.seq())),Recap.class)) recap(end);
    }
    void listen(Consumer<Object> callback) { publish = callback; }
    long seq() { return latest.seq(); }
    List<Ball> page(long since, long through, int limit) {
        return db.find(query(where("seq").gt(since).lte(through)).with(Sort.by("seq")).limit(limit),Ball.class);
    }
    @Scheduled(fixedRate=2500,initialDelay=1800)
    synchronized Ball tick() {
        Ball before = latest;
        Ball ball = play(before,draw(!before.score().finished() && before.score().freeHit()),System.currentTimeMillis());
        latest = db.insert(ball);
        publish.accept(ball);
        ai.comment(ball,line -> updateLine(ball,line));
        if (ball.score().finished()) recap(ball);
        if (settle(ball) || before.round() != ball.round()) {
            publish.accept(Map.of("type","leaderboard","leaderboard",leaders()));
        }
        return ball;
    }
    private void recap(Ball ball) {
        Score s = ball.score();
        ai.recap(s,lines -> {
            Recap recap = db.save(new Recap(ball.seq(),"recap",ball.round(),ball.innings(),
                s.team(),s.runs()+"/"+s.wickets()+" ("+s.overs()+" ov)",lines));
            synchronized (this) { publish.accept(recap); }
        });
    }
    List<Recap> recaps() {
        return db.find(new Query().with(Sort.by(Sort.Direction.DESC,"_id")).limit(2),Recap.class);
    }
    void updateLine(Ball b, String line) {
        if (line.equals(b.commentary())) return;
        db.updateFirst(query(where("seq").is(b.seq())),Update.update("commentary",line),Ball.class);
        synchronized (this) {
            publish.accept(Map.of("type","commentary","seq",b.seq(),"commentary",line));
        }
    }
    boolean settle(Ball b) {
        if (!b.score().finished() && !(b.legal() && b.score().legalBalls() % 6 == 0)) return false;
        for (String bucket : BUCKETS) {
            var filter = where("round").is(b.round()).and("innings").is(b.innings()).and("over").is(b.over())
                .and("bucket").is(bucket).and("points").is(null);
            db.updateMulti(query(filter),Update.update("points",points(bucket,b.overRuns())),Pick.class);
        }
        return true;
    }
    synchronized Pick predict(Auth.Account user, Api.Prediction p) {
        Window w = latest.next();
        if (p.bucket() == null || !BUCKETS.contains(p.bucket())) throw new Problem(400,"Choose 0-5, 6-10 or 11+.");
        if (p.innings() != w.innings() || p.over() != w.over() || p.round() != null && p.round() != w.round())
            throw new Problem(409,"Predictions are open for the next over only.");
        try {
            return db.insert(new Pick(null,w.round(),w.innings(),w.over(),user.id(),user.name(),p.bucket(),null));
        } catch (DuplicateKeyException ex) { throw new Problem(409,"You already predicted this over."); }
    }
    List<Pick> mine(Auth.Account user) {
        return db.find(query(where("userId").is(user.id()).and("round").gte(latest.round())),Pick.class);
    }
    List<Leader> leaders() {
        Map<String,Leader> rows = new HashMap<>();
        for (Pick p : db.find(query(where("round").is(latest.round())), Pick.class)) {
            Leader old = rows.getOrDefault(p.userId,new Leader(p.userId,p.name,0,0));
            int n = p.points == null ? 0 : p.points;
            rows.put(p.userId,new Leader(p.userId,p.name,n+old.points,old.correct+(n == 10 ? 1 : 0)));
        }
        return rows.values().stream().sorted(Comparator.comparingInt(Leader::points).thenComparingInt(Leader::correct)
            .reversed().thenComparing(Leader::name).thenComparing(Leader::userId)).limit(100).toList();
    }
    void checkRate(String userId) {
        if (db.count(query(where("userId").is(userId).and("timestamp").gt(System.currentTimeMillis()-10000)), Chat.class) >= 5)
            throw new Problem(429,"Five messages in ten seconds. Give it a moment.");
    }
    Chat chat(Auth.Account user, String text) {
        checkRate(user.id());
        if (ai.abusive(text)) throw new Problem(422,"Please keep the chat respectful.");
        synchronized (this) {
            checkRate(user.id());
            Chat c = db.insert(new Chat(null,"chat","demo",user.id(),user.name(),text,System.currentTimeMillis()));
            publish.accept(c);
            return c;
        }
    }
    List<Chat> messages() {
        var list = db.find(new Query().with(Sort.by(Sort.Direction.DESC,"timestamp","_id")).limit(60),Chat.class);
        Collections.reverse(list);
        return list;
    }
    Map<String,Object> snapshot() {
        Ball b = latest;
        return Map.of("id","demo","title","India vs Australia","status","live",
            "venue","Wankhede Stadium, Mumbai","recent",page(Math.max(0,b.seq()-36),b.seq(),36),
            "next",b.next(),"seq",b.seq(),"innings",b.innings(),"over",b.over(),"score",b.score());
    }
    String ask(String question) { return ai.answer(latest,question); }
}

@RestController
@RequestMapping("/api/matches")
class Api {
    record Prediction(int innings, int over, String bucket, Integer round) {}
    record Message(String text) {}
    record Question(String question) {}
    private final Match match;
    private final Auth auth;
    Api(Match match, Auth auth) { this.match = match; this.auth = auth; }

    @GetMapping List<?> matches() { return List.of(match.snapshot()); }
    @GetMapping("/demo/balls") Map<String,?> balls(@RequestParam(defaultValue="0") long since) {
        if (since < 0) throw new Problem(400,"Use a non-negative sequence number.");
        return Map.of("balls",match.page(since,match.seq(),0));
    }
    @GetMapping("/demo/leaderboard") List<?> leaderboard() { return match.leaders(); }
    @GetMapping("/demo/recaps") List<?> recaps() { return match.recaps(); }
    @PostMapping("/demo/predictions") Match.Pick predict(@RequestHeader(value="Authorization",required=false) String header,
            @RequestBody Prediction p) { return match.predict(auth.require(header),p); }
    @GetMapping("/demo/predictions") List<?> picks(@RequestHeader(value="Authorization",required=false) String header) {
        return match.mine(auth.require(header));
    }
    @GetMapping("/demo/chat") List<?> messages() { return match.messages(); }
    @PostMapping("/demo/chat") Match.Chat chat(@RequestHeader(value="Authorization",required=false) String header,
            @RequestBody Message message) { return match.chat(auth.require(header),Auth.clean(message.text,280)); }
    @PostMapping("/demo/ask") Map<String,String> ask(@RequestBody Question q) {
        return Map.of("answer",match.ask(Auth.clean(q.question,240)));
    }
    @PostMapping("/demo/simulate") Ball simulate(@RequestHeader(value="Authorization",required=false) String header) {
        if (!auth.require(header).role().equals("admin")) throw new Problem(403,"Admin access required.");
        return match.tick();
    }
}
