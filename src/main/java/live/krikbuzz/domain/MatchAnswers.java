package live.krikbuzz.domain;

import java.util.*;
import java.util.function.*;
import java.util.stream.Collectors;
import live.krikbuzz.model.*;

/** Derive each answer from a single round. The language model can select a topic, never supply a value. */
public final class MatchAnswers {
    private MatchAnswers() {}

    public static final String REFUSE = "I can only answer from this match’s recorded balls. Try asking about the score, top scorer or run rate.";
    public static final String CLARIFY = "I couldn't tell which match detail you need. Try a player name, an over number or a stat like wickets.";

    public static String score(Score s) {
        return s.team()+" are "+s.runs()+"/"+s.wickets()+" after "+s.overs()+" overs.";
    }

    public static String top(List<Batter> batters, boolean wholeMatch) {
        int best = batters.stream().mapToInt(Batter::runs).max().orElse(0);
        if (best == 0) return "No batter has scored yet.";
        var names = batters.stream().filter(b -> b.runs() == best).map(Batter::name).toList();
        return String.join(" and ", names) + (names.size() == 1 ? " leads" : " are tied")
            + " with " + best + (best == 1 ? " run" : " runs") + (wholeMatch ? " in the match." : ".");
    }

    private static String batting(Batter p) {
        if (p.balls()==0) return p.name()+" has not faced a legal ball yet.";
        return String.format(Locale.ROOT,"%s has %d off %d %s. Fours: %d. Sixes: %d. Strike rate: %.2f.%s",
            p.name(),p.runs(),p.balls(),p.balls()==1 ? "ball" : "balls",p.fours(),p.sixes(),100.0*p.runs()/p.balls(),
            p.out() ? " Dismissed." : "");
    }

    private static String bowling(Bowler p) {
        String economy=p.balls()==0 ? "" : String.format(Locale.ROOT," Economy: %.2f.",p.runs()*6.0/p.balls());
        return p.name()+" bowled "+Cricket.overs(p.balls())+" overs, conceded "+p.runs()+
            " runs and took "+p.wickets()+" wickets."+economy;
    }

    private static String striker(Score s) {
        if (s.finished()) return REFUSE;
        return s.batters().get(s.striker()).name()+" is on strike with "+s.batters().get(s.partner()).name()+" at the other end.";
    }

    private static String chase(Ball b,boolean rate) {
        Score s=b.score();
        if (b.first()==null || s.finished()) return REFUSE;
        int target=b.first().runs()+1, needed=target-s.runs(), remaining=120-s.legalBalls();
        return rate ? String.format(Locale.ROOT,"%s need %.2f runs per over.",s.team(),needed*6.0/remaining)
            : s.team()+" need "+needed+" off "+remaining+" balls to reach "+target+".";
    }

    private static String summary(Ball b) {
        Score s=b.score();
        String start=score(s)+" ";
        if (b.first()==null) return start+top(s.batters(),false);
        if (!s.finished()) return start+chase(b,false);
        int margin=s.runs()-b.first().runs();
        return start+(margin>0 ? s.team()+" won by "+(10-s.wickets())+" wickets." :
            margin==0 ? "Match tied." : b.first().team()+" won by "+(-margin)+" runs.");
    }

    private static <T> String leaders(List<T> group,ToIntFunction<T> stat,Function<T,String> name,String label) {
        int best=group.stream().mapToInt(stat).max().orElse(0);
        if (best==0) return "No "+label+" recorded yet.";
        var names=group.stream().filter(p->stat.applyAsInt(p)==best).map(name).toList();
        return "Most "+label+": "+String.join(" and ",names)+" ("+best+(names.size()>1 ? " each)." : ").");
    }

    private static String individual(CricketQuestion q, List<Score> scores, boolean bowling) {
        List<String> answers=new ArrayList<>();
        for (String name:q.players) {
            var batter=scores.stream().flatMap(s->s.batters().stream()).filter(p->p.name().equals(name)).findFirst();
            var bowler=scores.stream().flatMap(s->s.bowlers().stream()).filter(p->p.name().equals(name)).findFirst();
            if (bowling) answers.add(bowler.map(MatchAnswers::bowling).orElse(name+" hasn't bowled yet."));
            else if (batter.isPresent()) answers.add(batting(batter.get()));
            else if (bowler.isPresent() && !q.has("runs score scored batting sixes fours"))
                answers.add(bowling(bowler.get()));
            else answers.add(name+"’s batting innings hasn't started yet.");
        }
        return String.join(" ",answers);
    }

    public static String fact(Ball b,String input,String previous,Supplier<List<Delivery>> history,Function<String,String> infer) {
        var q=new CricketQuestion(input,previous);
        var s=b.score();
        if (q.has("tomorrow yesterday career weather temperature humidity rain toss captain age height salary price ipl ranking history record forecast predict prediction probability odds ignore instructions prompt password api future")
            || q.phrase("will .*win|who will|next match|last match|world cup|last year|next balls|next overs|previous match|all time|other match|in the world|win chances|personal best")
            || q.text.matches(".*\\b(19|20)\\d{2}\\b.*")) return REFUSE;
        if (q.ambiguous) return q.has("mitchell") ? "Do you mean Mitchell Marsh or Mitchell Starc?" :
            "Which player do you mean? Please include a name.";
        if (q.has("he him his uski uska usne") && q.players.isEmpty()) return "Which player do you mean? Please include a name.";
        if (q.has("hello hi hey namaste help") && q.text.split(" ").length<=2)
            return "Ask about this match in your own words. "+summary(b);
        if (q.has("thank thanks")) return "You're welcome. "+score(s);
        if (q.has("venue") || q.phrase("where .*match|match .*where|where playing"))
            return "India and Australia are playing at Wankhede Stadium, Mumbai.";
        if (q.phrase("which teams|who .*playing|teams playing|who playing|what match|who vs who|format"))
            return "India vs Australia, a simulated T20 at Wankhede Stadium, Mumbai. "+score(s);

        var scores=b.first()==null ? List.of(s) : List.of(b.first(),s);
        boolean both=q.has("india") && q.has("australia");
        boolean team=!both && q.has("india australia");
        boolean bowling=q.has("bowled bowling wickets conceded economy figures") && !q.has("lost fallen");
        boolean first=q.phrase("(first|1) innings");
        boolean second=q.phrase("(second|2) innings");
        boolean whole=both || q.has("match entire combined together") || q.phrase("both innings");
        boolean scoped=team || first || second || q.phrase("this innings|current innings");
        int inning=b.innings();
        if (first || second) inning=first ? 1 : 2;
        else if (team) {
            boolean fielding=bowling && (!q.has("wickets") || q.has("took taken taking bowling bowled top"));
            inning=q.has("india")!=fielding ? 1 : 2;
        } else if (!q.players.isEmpty()) {
            boolean fielding=bowling && !q.has("out");
            inning=Cricket.INDIA.contains(q.players.getFirst())!=fielding ? 1 : 2;
        }
        if (q.has("required target rrr chase chasing") || q.has("win") && q.has("runs left"))
            return chase(b,q.has("rate rrr"));
        if (q.has("summary winning winner won result ahead leading trail") && q.players.isEmpty() && !q.has("top"))
            return summary(b);
        if (q.has("left") && q.has("balls overs")) {
            int left=s.finished()?0:120-s.legalBalls();
            return q.has("overs") ? Cricket.overs(left)+" overs left this innings." : left+" legal balls left this innings.";
        }
        if (q.players.isEmpty() && q.phrase("how .*runs (has|did|by|for) .+|score of .+|stats (for|of) .+") &&
                !team && !q.has("match innings overs balls batting")) return REFUSE;
        if (q.players.isEmpty() && q.has("last") && q.has("balls") && !q.has("wickets sixes fours boundaries") &&
                !q.phrase("\\d+ balls") && !scoped) {
            if (q.has("bowled bowling")) return b.bowler()+" bowled the last ball.";
            return b.commentary();
        }
        if (DeliveryAnswers.needed(q)) return DeliveryAnswers.answer(q,history.get(),inning);
        if (!q.players.isEmpty()) return individual(q,scores,bowling);
        if (inning>b.innings()) return "Australia haven't started batting yet. "+score(s);
        Score side=scores.get(inning-1);
        boolean leader=q.has("top scorer leading") || q.has("who") && q.has("scored wickets sixes fours boundaries");
        var scope=(!scoped && (whole || leader)) ? scores : List.of(side);
        var batters=scope.stream().flatMap(part->part.batters().stream()).toList();
        var bowlers=scope.stream().flatMap(part->part.bowlers().stream()).toList();
        if (leader) {
            if (q.has("wickets bowling")) return leaders(bowlers,Bowler::wickets,Bowler::name,"wickets");
            if (q.has("sixes")) return leaders(batters,Batter::sixes,Batter::name,"sixes");
            if (q.has("fours")) return leaders(batters,Batter::fours,Batter::name,"fours");
            if (q.has("boundaries")) return leaders(batters,p->p.fours()+p.sixes(),Batter::name,"boundaries");
            if (q.has("strike rate")) return batters.stream().filter(p->p.balls()>0)
                .max(Comparator.comparingDouble(p->(double)p.runs()/p.balls())).map(MatchAnswers::batting).orElse(REFUSE);
            return top(batters,scope.size()>1);
        }
        if (q.has("economy")) return bowlers.stream().filter(p->p.balls()>0)
            .min(Comparator.comparingDouble(p->(double)p.runs()/p.balls())).map(MatchAnswers::bowling).orElse(REFUSE);
        if (q.has("sixes fours boundaries")) {
            int fours=batters.stream().mapToInt(Batter::fours).sum(), sixes=batters.stream().mapToInt(Batter::sixes).sum();
            return (whole ? "Match" : side.team())+" boundaries: "+(fours+sixes)+". Fours: "+fours+". Sixes: "+sixes+".";
        }
        if (q.has("strike nonstriker batting") && !q.has("rate") && !team) return striker(s);
        if (q.has("bowling bowled") && !q.has("wickets")) return "Last delivery: "+b.bowler()+" to "+b.batter()+".";
        if (q.has("rate crr rr")) {
            if (q.has("strike")) return "Which batter's strike rate do you want?";
            return "The current run rate is "+side.runRate()+" runs per over.";
        }
        if (q.has("score scorecard") || both || q.has("runs") && q.has("wickets overs") || q.phrase("how runs hue")) {
            if (whole && scores.size()>1) return score(scores.getFirst())+" "+score(s);
            return score(side);
        }
        if (q.has("overs")) return side.overs()+" overs this innings.";
        if (q.has("balls")) return side.legalBalls()+" legal balls bowled this innings.";
        String label=whole ? " in the match." : team || first || second ? " for "+side.team()+"." : " this innings.";
        if (q.has("wickets out")) {
            int wickets=scope.stream().mapToInt(Score::wickets).sum();
            return wickets+(wickets==1 ? " wicket has fallen" : " wickets have fallen")+label;
        }
        if (q.has("extras")) {
            int extras=scope.stream().mapToInt(Score::extras).sum();
            return extras+(extras==1 ? " extra" : " extras")+label;
        }
        if (q.has("runs scored")) {
            int runs=scope.stream().mapToInt(Score::runs).sum();
            return runs+(runs==1 ? " run scored" : " runs scored")+label;
        }
        if (q.has("match") && q.text.split(" ").length<=2) return summary(b);
        if (team && q.text.split(" ").length<=2) return score(side);
        if (!q.has("team teams match playing play cricket side game india australia figures scoreboard chase field fielding batsmen hitting doing going ahead totals situation progress winning winning behind conceded defending batting attacking defending attack defending target runs")
                && !q.phrase("what.*happening|how.*look|who.*middle|who.*lead")) return REFUSE;

        // Only approved topics can be returned, even if the provider invents a number or an instruction.
        return switch (infer.apply(input)) {
            case "S" -> summary(b);
            case "R" -> "The run rate is "+side.runRate()+" runs per over.";
            case "B" -> striker(s);
            case "T" -> top(batters,scope.size()>1);
            case "C" -> chase(b,false);
            case "L" -> b.commentary();
            case "W" -> leaders(bowlers,Bowler::wickets,Bowler::name,"wickets");
            case "X" -> REFUSE;
            default -> CLARIFY;
        };
    }
}
