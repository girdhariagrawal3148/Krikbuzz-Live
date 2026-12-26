package live.krikbuzz.domain;

import static live.krikbuzz.domain.Cricket.*;
import live.krikbuzz.model.Ball;
import live.krikbuzz.model.PredictionWindow;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class CricketTest {
    Ball series(Ball prev, int... results) {
        for(int result : results) prev = play(prev,result,1);
        return prev;
    }
    @Test void extrasAndStrike() {
        var b = series(null,1,-3,-2);
        assertEquals(1,b.score().legalBalls());
        assertEquals(3,b.score().runs());
        assertEquals(18,b.score().runRate());
        assertTrue(b.score().freeHit());
        assertEquals("Shubman Gill",b.batter());
        assertEquals("0.2",b.label());
        b = series(b,4,0,0,0,1);
        assertEquals("1.0",b.score().overs());
        assertEquals(8,b.overRuns());
        assertEquals(8,b.score().runRate());
        assertFalse(b.score().freeHit());
        assertEquals(1,b.score().striker());
        assertEquals(2,b.next().over());
        var wide = series(b,-2);
        assertEquals(1,wide.overRuns());
        assertEquals(3,wide.next().over());
        assertEquals("1.0",wide.score().overs());
    }
    @Test void allOutAndChase() {
        Ball b=series(null,4,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1);
        assertTrue(b.score().finished());
        assertEquals(10,b.score().wickets());
        b=series(b,4);
        assertEquals(2,b.innings());
        assertFalse(b.score().finished());
        assertEquals(4,b.first().runs());
        b=series(b,-2);
        assertTrue(b.score().finished());
        assertEquals(1,b.score().legalBalls());
        var next=series(b,6);
        assertEquals(1,next.innings());
        assertEquals(2,next.round());
        assertEquals(14,next.seq());
        assertEquals(6,next.score().runs());
        assertNull(next.first());
    }
    @Test void newRoundResetsFirstOverAfterWinningNoBall() {
        Ball first = series(null, new int[120]);
        Ball chase = play(first, -3, 2);
        assertTrue(chase.score().finished());
        assertEquals(1, chase.overRuns());
        assertEquals(0, chase.score().legalBalls());

        Ball next = play(chase, -2, 3);
        assertEquals(chase.seq() + 1, next.seq());
        assertEquals(2, next.round());
        assertEquals(1, next.innings());
        assertEquals("Rohit Sharma", next.batter());
        assertEquals("0.1", next.label());
        assertEquals(1, next.overRuns());
        assertEquals(1, next.score().extras());
        assertFalse(next.score().freeHit());
        assertFalse(next.score().finished());
        assertNull(next.first());
    }
    @Test void twentyOverLimit() {
        var b=series(null,new int[120]);
        assertEquals("20.0",b.score().overs());
        assertTrue(b.score().finished());
        assertEquals(new PredictionWindow(1,2,1),b.next());
        assertEquals(5,b.score().bowlers().size());
        b.score().bowlers().forEach(bowler->assertEquals(24,bowler.balls()));
    }
    @Test void bucketEdges(){
        assertEquals(10,points("0-5",5));
        assertEquals(3,points("0-5",6));
        assertEquals(10,points("6-10",10));
        assertEquals(3,points("6-10",11));
        assertEquals(0,points("0-5",11));
        assertEquals(0,points("11+",0));
        assertEquals(10,points("11+",11));
    }
}
