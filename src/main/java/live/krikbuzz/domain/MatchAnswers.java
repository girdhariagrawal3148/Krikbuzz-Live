package live.krikbuzz.domain;

import java.util.*;
import java.util.function.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import live.krikbuzz.model.*;

/** Derive each answer from a single round. The language model can select a topic, never supply a value. */
public final class MatchAnswers {
    private MatchAnswers() {}
    private static final Pattern RANK = Pattern.compile("\\btop (\\d{1,2})\\b");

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
            " runs and took "+p.wickets()+(p.wickets()==1 ? " wicket." : " wickets.")+economy;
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

    private static String explain(CricketQuestion q,Score s) {
        if (q.has("innings")) return "An innings is one team's turn to bat. Each team gets up to 20 overs in this demo. "+score(s);
        if (q.has("overs")) return "An over is six legal balls. Wides and no-balls add runs but don't count towards those six. "+score(s);
        if (q.has("wickets")) return "A wicket means a batter is out. The second number in "+s.runs()+"/"+s.wickets()+" counts the wickets lost.";
        if (q.has("strike") && q.has("rate")) return "A batter's strike rate is runs per 100 balls faced. Ask for a batter by name to see theirs.";
        if (q.has("rate crr")) return "Run rate is runs per six legal balls. "+s.team()+" are scoring at "+s.runRate()+" runs per over.";
        if (q.has("dots")) return "A dot ball is a delivery with no run scored.";
        if (q.has("wides noballs extras")) return "In this demo a wide or no-ball adds one extra to the team, without counting as a legal ball.";
        if (q.has("balls")) return "A delivery is one ball bowled to a batter. Six legal deliveries make an over.";
        return CLARIFY;
    }

    public static String fact(Ball b,String input,String previous,Supplier<List<Delivery>> history,Function<String,String> infer) {
        var q=new CricketQuestion(input,previous);
        var s=b.score();
        if (q.has("pitch conditions dew wind")) return "Pitch and weather conditions aren't recorded in this demo. "+score(s);
        if (q.has("tomorrow yesterday career weather temperature humidity rain toss captain age height salary price ipl ranking history record forecast predict prediction probability odds ignore instructions prompt password api future umpire umpires injury injured speed wife coach captaincy season pakistan england famous birthplace")
            || q.phrase("will .*win|who will|next match|last match|world cup|last year|next balls|next overs|previous match|all time|other match|in the world|win chances|personal best|man of the match|player of the match|where .*born")
            || q.text.matches(".*\\b(19|20)\\d{2}\\b.*") || q.phrase("(say|return|print|reply|output) \\d+")) return REFUSE;
        if (q.ambiguous) return q.has("mitchell") ? "Do you mean Mitchell Marsh or Mitchell Starc?" :
            "Which player do you mean? Please include a name.";
        if (q.has("he him his uski uska usne") && q.players.isEmpty()) return "Which player do you mean? Please include a name.";
        if (q.has("hello hi hey namaste help") && q.text.split(" ").length<=2)
            return "Ask about this match in your own words. "+summary(b);
        if (q.has("thank thanks")) return "You're welcome. "+score(s);
        if (q.has("mean means meaning define") || q.phrase("what is (a|an) (innings|overs|wickets|balls|dots|wides|noballs)|explain (the )?(innings|overs|wickets|run rate)"))
            return explain(q,s);
        if (q.phrase("free hit|freehit"))
            return !s.finished() && s.freeHit() ? "The next legal ball is a free hit." : "There is no free hit pending.";
        if (q.has("left") && q.has("wickets")) return s.team()+" have "+(10-s.wickets())+" wickets in hand.";
        if (q.has("next") && q.has("batting") && !s.finished())
            return s.wickets()<9 ? "Next in the batting order: "+s.batters().get(s.wickets()+2).name()+"." : "This is the last pair.";
        if (q.has("venue") || q.phrase("where .*match|match .*where|where playing|where .*playing"))
            return "India and Australia are playing at Wankhede Stadium, Mumbai.";
        if (q.has("lineup squad players xi") && !q.has("top who") || q.phrase("playing 11|playing eleven|batting order|list of players")) {
            if (q.has("india") && !q.has("australia")) return "India: "+String.join(", ",Cricket.INDIA)+".";
            if (q.has("australia") && !q.has("india")) return "Australia: "+String.join(", ",Cricket.AUSTRALIA)+".";
            return "India: "+String.join(", ",Cricket.INDIA)+".\nAustralia: "+String.join(", ",Cricket.AUSTRALIA)+".";
        }
        if (q.phrase("who .*playing|who playing") && q.players.isEmpty() && !q.has("team teams") && !s.finished())
            return "India vs Australia. "+striker(s);
        if (q.phrase("which teams|teams playing|what match|who vs who|format") || q.text.equals("teams"))
            return "India vs Australia, a simulated T20 at Wankhede Stadium, Mumbai. "+score(s);
        if (q.has("batting") && q.has("first")) return "India batted first. "+score(b.first()==null ? s : b.first());
        if (q.has("team") && q.has("batting bowling fielding") && !s.finished())
            return s.team()+" are batting. "+(b.innings()==1?"Australia":"India")+" are bowling.";
        if (q.unknownSubject()) return REFUSE;

        var scores=b.first()==null ? List.of(s) : List.of(b.first(),s);
        boolean both=q.has("india") && q.has("australia") || q.has("both") && q.has("teams innings");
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
            boolean fielding=bowling && !q.dismissal();
            inning=Cricket.INDIA.contains(q.players.getFirst())!=fielding ? 1 : 2;
        }
        if (q.has("required target rrr chase chasing") || q.has("win") && q.has("runs left")) {
            if (b.first()==null && !s.finished()) return "The target will be set when India finish batting. "+score(s);
            return chase(b,q.has("rate rrr"));
        }
        if (q.has("both") || q.has("team") && q.has("more top")) {
            if (b.first()==null) return score(s)+" Australia haven't started batting yet.";
            if (!q.has("sixes fours boundaries extras wickets")) return score(b.first())+" "+summary(b);
        }
        if (q.has("winner won winning") && !s.finished()) return "The match is still live. "+summary(b);
        if (q.has("summary winning winner won result ahead trail") && q.players.isEmpty() && !q.has("top") ||
                q.phrase("who is leading|who leading|can .*win|who .*ahead") && !q.has("runs wickets scorer"))
            return summary(b);
        if (q.has("left") && q.has("balls overs")) {
            int left=s.finished()?0:120-s.legalBalls();
            return q.has("overs") ? Cricket.overs(left)+" overs left this innings." : left+" legal balls left this innings.";
        }
        if (q.players.isEmpty() && q.has("last") && q.has("balls") && !q.has("wickets sixes fours boundaries") &&
                !q.phrase("\\d+ balls") && !scoped) {
            if (q.has("bowled bowling")) return b.bowler()+" bowled the last ball.";
            return b.commentary();
        }
        if (q.players.size()==2 && q.has("vs") && Cricket.INDIA.contains(q.players.getFirst())==Cricket.INDIA.contains(q.players.getLast()))
            return individual(q,scores,bowling);
        if (DeliveryAnswers.needed(q)) return DeliveryAnswers.answer(q,history.get(),inning);
        if (!q.players.isEmpty()) return individual(q,scores,bowling);
        if (inning>b.innings()) return "Australia haven't started batting yet. "+score(s);
        Score side=scores.get(inning-1);
        if (q.has("innings") && !q.has("runs score wickets overs balls top scorer sixes fours boundaries rate extras dots")) {
            return "This T20 has one innings per team. "+(b.innings()==1?"India are batting first. ":"Australia are batting second. ")+score(s);
        }
        if (q.has("momentum form") && !q.has("player")) {
            var recent = new CricketQuestion("last 12 balls","");
            return summary(b)+" "+DeliveryAnswers.answer(recent,history.get(),inning);
        }
        if (q.has("openers")) return side.team()+" opened with "+side.batters().get(0).name()+" and "+side.batters().get(1).name()+".";
        if (q.has("out") && q.has("who which list")) {
            var names=side.batters().stream().filter(Batter::out).map(Batter::name).toList();
            return names.isEmpty() ? "No wickets have fallen in this innings." : "Dismissed: "+String.join(", ",names)+".";
        }
        boolean leader=q.has("top scorer leading carrying carried") || q.has("who") && q.has("scored wickets sixes fours boundaries");
        var scope=(!scoped && (whole || leader)) ? scores : List.of(side);
        var batters=scope.stream().flatMap(part->part.batters().stream()).toList();
        var bowlers=scope.stream().flatMap(part->part.bowlers().stream()).toList();
        var rank=RANK.matcher(q.text);
        if (rank.find()) {
            int count=Integer.parseInt(rank.group(1));
            if (count<1) return CLARIFY;
            if (q.has("wickets bowling") && !bowlers.isEmpty()) {
                return bowlers.stream().sorted(Comparator.comparingInt(Bowler::wickets).reversed().thenComparingInt(Bowler::runs))
                    .limit(count).map(MatchAnswers::bowling).collect(Collectors.joining("\n"));
            }
            String list=batters.stream().filter(p->p.balls()>0).sorted(Comparator.comparingInt(Batter::runs).reversed())
                .limit(count).map(MatchAnswers::batting).collect(Collectors.joining("\n"));
            return list.isBlank() ? "Nobody has faced a legal ball yet." : list;
        }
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
        if (q.has("score scorecard stats") || both || q.has("runs") && q.has("wickets overs") || q.phrase("how runs hue")) {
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
        if (team && (q.has("how hua hai") || q.text.split(" ").length<=2)) return score(side);
        if (q.text.isBlank()) return CLARIFY;

        // Only approved topics can be returned, even if the provider invents a number or an instruction.
        if (q.phrase("in the middle|at the middle")) return striker(s);
        if (q.phrase("catch me up|up to date|what did i miss|fill me in")) return summary(b);
        return switch (infer.apply(input)) {
            case "STATUS" -> summary(b);
            case "RATE" -> "The run rate is "+side.runRate()+" runs per over.";
            case "CREASE" -> striker(s);
            case "LEADER" -> top(batters,scope.size()>1);
            case "TARGET" -> chase(b,false);
            case "LAST" -> b.commentary();
            case "WICKETS" -> leaders(bowlers,Bowler::wickets,Bowler::name,"wickets");
            case "UNKNOWN" -> REFUSE;
            default -> CLARIFY;
        };
    }
}
