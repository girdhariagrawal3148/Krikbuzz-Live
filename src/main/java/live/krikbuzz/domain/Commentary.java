package live.krikbuzz.domain;

import java.util.List;
import live.krikbuzz.model.Ball;

public final class Commentary {
    private Commentary() {}

    // Give the model a choice of event, player and match context without guessing shot details.
    public static List<String> lines(Ball ball) {
        var s = ball.score();
        var plain = lines(ball.batter(), ball.bowler(), ball.outcome());
        var batter = s.batters().stream().filter(p -> p.name().equals(ball.batter())).findFirst().orElseThrow();
        String lead = plain.getFirst();
        String score = s.team()+" "+s.runs()+"/"+s.wickets()+".";
        String player = plain.get(1);
        if (ball.wicket()) {
            player = ball.bowler()+" removes "+ball.batter()+" for "+batter.runs()+" off "+batter.balls()+"!";
        } else if (ball.legal() && ball.runs()>0) {
            player = lead+" "+ball.batter()+" moves to "+batter.runs()+" off "+batter.balls()+".";
        }
        String context = plain.get(2)+" "+score;
        if (s.finished()) {
            String event = ball.outcome().equals("Nb") ? "No-ball! One extra." : lead;
            if (ball.first()==null) return List.of(event+" "+score, event+" Innings over. "+score,
                event+" The target is "+(s.runs()+1)+".");
            int margin = s.runs()-ball.first().runs();
            String result = margin>0 ? s.team()+" win!" : margin==0 ? "Scores level. Match tied!" : ball.first().team()+" win!";
            return List.of(event+" "+result, event+" "+score, event+" "+score+" "+result);
        } else if (ball.legal() && s.legalBalls()%6==0) {
            context = lead+" End of over "+ball.over()+". "+ball.overRuns()+" runs from it.";
        } else if (ball.first()!=null) {
            context = lead+" "+s.team()+" need "+(ball.first().runs()+1-s.runs())+" off "+(120-s.legalBalls())+".";
        }
        return List.of(plain.getFirst(), player, context);
    }

    // Constrained generation: only strings derived from the delivery can be published.
    public static List<String> lines(String bat, String bowl, String outcome) {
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
}
