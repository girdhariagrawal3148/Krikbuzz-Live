package live.krikbuzz.domain;

import java.text.Normalizer;
import java.util.*;
import java.util.stream.Stream;

/** Resolve vocabulary and names independently of sentence structure. */
final class CricketQuestion {
    private static final List<String> PLAYERS = Stream.concat(Cricket.INDIA.stream(),Cricket.AUSTRALIA.stream()).toList();
    private static final Map<String,String> WORDS = new HashMap<>();
    private static final Set<String> SPELLINGS = new TreeSet<>();
    static {
        aliases("score", "scores scorecard scor scre scr skore scrore skoor total स्कोर");
        aliases("runs", "run rns runz रन");
        aliases("top", "highest high most maximum leading best highestscorer leadingmost max sabse zyada ज्यादा");
        aliases("wickets", "wicket wkts wkt wkts wickets wickts wckts dismissals outs विकेट");
        aliases("balls", "ball deliveries delivery गेंद बॉल");
        aliases("overs", "over ovr ov ओवर");
        aliases("innings", "inning inns पारी");
        aliases("fours", "four 4s chauke chauka चौके");
        aliases("sixes", "six 6s sixer sixers chhakke chakke chhakka छक्के");
        aliases("boundaries", "boundary boundaries ropes");
        aliases("extras", "extra sundries");
        aliases("wides", "wide wd");
        aliases("dots", "dot dots scoreless");
        aliases("noballs", "noball nb");
        aliases("strike", "striker strik crease facing");
        aliases("rate", "rt raet");
        aliases("required", "need needs needed needing requires require required chahiye chaiye chahie चाहिए");
        aliases("left", "remaining remain remains bache bachi baki बाकी बचे");
        aliases("current", "now live presently abhi filhal अभी");
        aliases("last", "latest recent previous pichle pichla पिछला");
        aliases("batting", "bat batters batsmen batsman batter bats batting batsmens batting बल्लेबाज");
        aliases("bowling", "bowl bowling bowlers bowler गेंदबाज");
        aliases("out", "dismissed dismissal dismiss removed आउट");
        aliases("who", "whos whu kon kaun किस कौन kisne koun");
        aliases("how", "hw kitna kitne kitni कितना कितने कितनी");
        aliases("india", "ind indian indians bharat इंडिया भारत");
        aliases("australia", "aus aussies aussie australian ऑस्ट्रेलिया");
        aliases("match", "game मैच");
        aliases("summary", "summarize summarise recap update overview situation status highlights happening going");
        aliases("venue", "where ground stadium location city played");
        aliases("vs", "versus against comparison compare");
        aliases("kohli", "kingkohli kholi kohly");
        aliases("rohit", "hitman rohhit");
        aliases("shubman", "shubhman");
        aliases("suryakumar", "sky");
        aliases("1", "one 1st");
        aliases("2", "two 2nd");
        aliases("3", "three 3rd");
        aliases("5", "five fifth");
        aliases("10", "ten tenth");
        for (String word : ("score scored scorer runs wickets balls overs fours sixes boundaries extras batting "
            +"bowling bowled strike runrate rate target required remaining partnership powerplay current economy "
            +"innings highest leading most player players match total summary stadium australia india dismissed").split(" "))
            SPELLINGS.add(word);
        for (String player : PLAYERS) for (String part : player.toLowerCase(Locale.ROOT).split(" ")) {
            SPELLINGS.add(part);
            WORDS.putIfAbsent(part+"s",part);
        }
    }
    private static void aliases(String canonical, String words) {
        WORDS.put(canonical,canonical);
        for (String word : words.split(" ")) WORDS.put(word,canonical);
    }

    private static String normalizeWord(String word) {
        if (WORDS.containsKey(word)) return WORDS.get(word);
        if (word.length()<4 || word.length()>14 || !word.matches("[a-z]+") ||
                " what when than team will that this many from time have were they both some more does next first after about game then home tell show rate lost with wide side into high rain took over want winning yesterday heat head ".contains(" "+word+" "))
            return word;
        int best = word.length()>=8 ? 2 : 1;
        String found = null;
        for (String known : SPELLINGS) {
            if (Math.abs(known.length()-word.length())>best) continue;
            if (word.equals(known)) return WORDS.getOrDefault(known,known);
            if (known.charAt(0)!=word.charAt(0) && word.length()<6) continue;
            int distance = distance(word,known);
            if (distance>best) continue;
            if (distance==best && found!=null) found="";
            else found=known;
            best=distance;
        }
        return found==null || found.isEmpty() ? word : WORDS.getOrDefault(found,found);
    }

    // Adjacent key swaps (e.g. "socre") count as one typo.
    private static int distance(String a, String b) {
        int[][] costs = new int[a.length()+1][b.length()+1];
        for (int i=0;i<=a.length();i++) costs[i][0]=i;
        for (int j=0;j<=b.length();j++) costs[0][j]=j;
        for (int i=1;i<=a.length();i++) for (int j=1;j<=b.length();j++) {
            int change = a.charAt(i-1)==b.charAt(j-1) ? 0 : 1;
            int cost = Math.min(costs[i-1][j-1]+change,1+Math.min(costs[i-1][j],costs[i][j-1]));
            if (i>1 && j>1 && a.charAt(i-1)==b.charAt(j-2) && a.charAt(i-2)==b.charAt(j-1))
                cost=Math.min(cost,1+costs[i-2][j-2]);
            costs[i][j]=cost;
        }
        return costs[a.length()][b.length()];
    }

    final String text;
    final List<String> players;
    final boolean ambiguous;
    private final Set<String> tokens;

    CricketQuestion(String input, String previous) {
        String normalized=Normalizer.normalize(input,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
            .replace('’','\'').replaceAll("'s\\b","").replace("'","")
            .replaceAll("(?<=\\d)(st|nd|rd|th)\\b","")
            .replaceAll("[^\\p{L}\\p{M}\\d.]+"," ").replaceAll("(?<!\\d)\\.|\\.(?!\\d)"," ")
            .strip().replaceAll("\\s+"," ")
            .replaceAll("\\bno balls?\\b","noballs").replaceAll("\\bpower play\\b","powerplay")
            .replaceAll("\\bnon striker\\b","nonstriker").replaceAll("\\brunrate\\b","run rate")
            .replaceAll("\\bstrike ?rate\\b","strike rate").replaceAll("\\bvirat kohli\\b","kohli");
        var words = Arrays.stream(normalized.split(" ")).map(CricketQuestion::normalizeWord).toList();
        text = String.join(" ",words);
        tokens = new HashSet<>(words);
        var names = new LinkedHashSet<String>();
        boolean unclear=false;
        for (String word : words) {
            if (word.isBlank()) continue;
            var found = PLAYERS.stream().filter(name -> {
                String full = name.toLowerCase(Locale.ROOT);
                return full.startsWith(word+" ") || full.endsWith(" "+word);
            }).toList();
            if (found.size()==1) names.add(found.getFirst());
            else if (found.size()>1 && found.stream().noneMatch(name ->
                tokens.contains(name.toLowerCase(Locale.ROOT).split(" ")[1]))) unclear=true;
        }
        if (names.isEmpty() && (has("he him his uska usne uski")
                || text.startsWith("and ") || text.startsWith("what about ") || text.startsWith("aur "))) {
            // Prior text is only a name hint. No claimed number is ever reused.
            for (String name : PLAYERS) if (previous.contains(name)) names.add(name);
            if (names.size()>1) unclear=true;
        }
        players = List.copyOf(names);
        ambiguous=unclear;
    }

    boolean has(String alternatives) {
        for (String token : alternatives.split(" ")) if (tokens.contains(token)) return true;
        return false;
    }
    boolean phrase(String expression) { return text.matches(".*\\b(?:"+expression+")\\b.*"); }
}
