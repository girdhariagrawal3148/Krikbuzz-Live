package live.krikbuzz.domain;

import java.util.List;
import java.util.regex.Pattern;
import live.krikbuzz.model.Delivery;

/** Time ranges refer to the batting side's innings. A wide never advances the legal ball count. */
final class DeliveryAnswers {
    private static final Pattern RANGE = Pattern.compile("\\b(last|first) (\\d{1,3}) (balls|overs)\\b");
    private static final Pattern OVER = Pattern.compile("\\b(?:overs (\\d{1,2})|(\\d{1,2}) overs)\\b");
    private static final Pattern LABEL = Pattern.compile("\\b(\\d{1,2}\\.[1-6])\\b");

    static boolean needed(CricketQuestion q) {
        return q.has("dots wides noballs partnership powerplay") ||
            q.has("last first this") && q.has("overs balls") ||
            (q.has("last") || q.has("first") && !q.has("innings")) && q.has("wickets out sixes fours boundaries") ||
            q.dismissal() ||
            q.has("vs") && q.players.size()==2 ||
            OVER.matcher(q.text).find() || LABEL.matcher(q.text).find();
    }

    static String answer(CricketQuestion q,List<Delivery> all,int innings) {
        var rows=all.stream().filter(d -> d.innings()==innings).toList();
        if (rows.isEmpty()) return MatchAnswers.REFUSE;
        var last=rows.getLast();
        String scope=innings==1 ? "India" : "Australia";
        var range=RANGE.matcher(q.text);
        var number=OVER.matcher(q.text);
        var label=LABEL.matcher(q.text);
        if (label.find()) {
            String key=label.group(1);
            var events=rows.stream().filter(d -> d.label().equals(key)).map(DeliveryAnswers::describe).toList();
            return events.isEmpty() ? "No delivery at "+key+" has been recorded in that innings." : String.join(" ",events);
        }
        if (q.has("partnership")) {
            int start=0, bestStart=0, bestEnd=0, bestRuns=-1, runs=0;
            for (int i=0;i<rows.size();i++) {
                runs+=rows.get(i).runs();
                if (rows.get(i).wicket() || i==rows.size()-1) {
                    if (runs>bestRuns) {
                        bestStart=start;
                        bestEnd=i+1;
                        bestRuns=runs;
                    }
                    if (rows.get(i).wicket()) { start=i+1; runs=0; }
                }
            }
            if (q.has("top")) {
                rows=rows.subList(bestStart,bestEnd);
                scope+="’s highest partnership";
            } else {
                rows=rows.subList(start,rows.size());
                scope+=start==0 ? " opening partnership" : " partnership since the last wicket";
            }
        } else if (q.has("powerplay")) {
            rows=rows.stream().filter(d -> d.over()<=6).toList();
            scope+=" powerplay (first six overs)";
        } else if (range.find()) {
            int n=Integer.parseInt(range.group(2));
            boolean recent=range.group(1).equals("last");
            if (n==0) return "Choose at least one ball or over.";
            if (range.group(3).equals("overs")) {
                int complete=last.over()-(last.legal() && last.label().endsWith(".6") ? 0 : 1);
                if (recent && complete==0) return "The first over is still in progress.";
                int start=recent ? Math.max(1,complete-n+1) : 1;
                int end=recent ? complete : Math.min(n,last.over());
                rows=rows.stream().filter(d->d.over()>=start && d.over()<=end).toList();
                scope+=" overs "+start+"–"+end;
            } else {
                int count=0, index=recent ? rows.size() : 0;
                while(count<n && (recent ? index>0 : index<rows.size())) {
                    if (rows.get(recent ? --index : index++).legal()) count++;
                }
                rows=recent ? rows.subList(index,rows.size()) : rows.subList(0,index);
                scope+=recent ? " recent deliveries" : " opening deliveries";
            }
        } else if (q.has("overs") && (number.find() || q.has("last this first current"))) {
            int over=last.over();
            if (number.hasMatch()) over=Integer.parseInt(number.group(1)!=null ? number.group(1) : number.group(2));
            else if (q.has("first")) over=1;
            else if (q.has("last") && !(last.legal() && last.label().endsWith(".6"))) over--;
            final int target=over;
            if (q.has("after through till by") && target>0) {
                if (last.over()<target || last.over()==target && !last.label().endsWith(".6"))
                    return "That over hasn't finished yet.";
                rows=rows.stream().filter(d -> d.over()<=target).toList();
                scope+=" after "+target+" overs";
            } else {
                rows=rows.stream().filter(d -> d.over()==target).toList();
                scope+=" over "+over;
            }
            if (rows.isEmpty()) return "That over has not been played in this innings.";
        } else if (q.has("last first") && q.has("wickets out sixes fours boundaries balls")) {
            var events=rows.stream().filter(d -> {
                if (q.has("wickets out")) return d.wicket();
                if (q.has("sixes")) return d.outcome().equals("6");
                if (q.has("fours")) return d.outcome().equals("4");
                if (q.has("boundaries")) return d.runs()>=4;
                return true;
            }).filter(d -> q.players.isEmpty() || q.players.contains(d.batter()) || q.players.contains(d.bowler())).toList();
            if (events.isEmpty()) return "No such delivery has been recorded in this innings.";
            return describe(q.has("first") ? events.getFirst() : events.getLast());
        }
        if (!q.players.isEmpty()) {
            String player=q.players.getFirst();
            if (q.dismissal()) {
                var dismissal=rows.stream().filter(d->d.wicket() && d.batter().equals(player)).findFirst();
                return dismissal.map(DeliveryAnswers::describe).orElse(player+" has not been dismissed in this period.");
            }
            if (q.has("vs") && q.players.size()==2) {
                rows=rows.stream().filter(d->q.players.contains(d.batter()) && q.players.contains(d.bowler())).toList();
                if (rows.isEmpty()) return "These two have not faced each other in that innings.";
                scope=rows.getFirst().batter()+" against "+rows.getFirst().bowler();
            } else {
                boolean bowling=q.has("bowling bowled conceded wickets wides noballs");
                rows=rows.stream().filter(d->player.equals(bowling ? d.bowler() : d.batter())).toList();
                if (rows.isEmpty()) return "No matching deliveries for "+player+" in this period.";
                scope+=" · "+player;
            }
        }
        int legal=0,runs=0,wickets=0,fours=0,sixes=0,dots=0,wides=0,noBalls=0;
        for (Delivery d:rows) {
            if (d.legal()) legal++;
            if (d.legal() || q.players.isEmpty() || q.has("bowling bowled conceded wickets wides noballs")) runs+=d.runs();
            if (d.wicket()) wickets++;
            switch (d.outcome()) {
                case "4" -> fours++;
                case "6" -> sixes++;
                case "0" -> dots++;
                case "Wd" -> wides++;
                case "Nb" -> noBalls++;
            }
        }
        return scope+": "+runs+(runs==1?" run":" runs")+" off "+legal+(legal==1?" legal ball, ":" legal balls, ")+
            wickets+(wickets==1?" wicket.":" wickets.")+" Fours: "+fours+
            ". Sixes: "+sixes+". Dots: "+dots+". Wides: "+wides+". No-balls: "+noBalls+".";
    }

    private static String describe(Delivery d) {
        if (d.wicket()) return "At "+d.label()+", "+d.bowler()+" dismissed "+d.batter()+".";
        return d.label()+" · "+d.bowler()+" to "+d.batter()+". "+
            Commentary.lines(d.batter(),d.bowler(),d.outcome()).getFirst();
    }
}
