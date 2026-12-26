package live.krikbuzz.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.ArrayList;
import java.util.List;
import live.krikbuzz.domain.Cricket;
import live.krikbuzz.model.Ball;
import live.krikbuzz.repository.BallRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

class MatchServiceTest {
    @Test void overlappingRestartCatchesUpBeforeSimulatingAgain() {
        var repo = mock(BallRepository.class);
        var ai = mock(IntelligenceService.class);
        var feed = new MatchFeed();
        var history = new ArrayList<Object>();
        feed.listen(history::add);
        var first = Cricket.play(null,1,1);
        var second = Cricket.play(first,4,2);
        var third = Cricket.play(second,6,3);
        feed.setLatest(first);
        when(repo.insert(any(Ball.class)))
            .thenThrow(new DuplicateKeyException("already committed"))
            .thenAnswer(call -> call.getArgument(0));
        when(repo.findForReplay(eq(1L),eq(Long.MAX_VALUE),any())).thenReturn(List.of(second,third));
        var service = new MatchService(repo,null,ai,mock(PredictionService.class),null,feed);
        assertEquals(third,service.tick());
        assertEquals(List.of(second,third),history);
        verifyNoInteractions(ai);
        assertEquals(4,service.tick().seq());
    }
}
