package live.krikbuzz.domain;

import java.util.List;

public final class Commentary {
    private Commentary() {}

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
