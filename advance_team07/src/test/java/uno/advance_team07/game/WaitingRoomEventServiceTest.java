package uno.advance_team07.game;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import uno.advance_team07.game.WaitingRoomEventService.WaitingRoomEvent;

class WaitingRoomEventServiceTest {

  @Test
  void 複数クライアントへ古いrevisionを再送せず新しい状態を順に通知する() {
    CapturingEmitter firstClient = new CapturingEmitter();
    CapturingEmitter secondClient = new CapturingEmitter();
    CapturingEventService service = new CapturingEventService(firstClient, secondClient);
    service.subscribe();
    service.subscribe();

    service.publish(snapshot(2, "newer"));
    service.publish(snapshot(1, "older"));
    service.publish(snapshot(3, "latest"));

    assertThat(firstClient.events).extracting(WaitingRoomEvent::revision).containsExactly(2L, 3L);
    assertThat(firstClient.events)
        .extracting(WaitingRoomEvent::participants)
        .containsExactly(List.of("newer"), List.of("latest"));
    assertThat(secondClient.events).extracting(WaitingRoomEvent::revision).containsExactly(2L, 3L);
    assertThat(secondClient.events)
        .extracting(WaitingRoomEvent::participants)
        .containsExactly(List.of("newer"), List.of("latest"));
  }

  private Game.Snapshot snapshot(long revision, String... participants) {
    return new Game.Snapshot(List.of(participants), false, revision);
  }

  private static final class CapturingEventService extends WaitingRoomEventService {

    private final Queue<CapturingEmitter> emitters;

    private CapturingEventService(CapturingEmitter... emitters) {
      this.emitters = new ConcurrentLinkedQueue<>(List.of(emitters));
    }

    @Override
    protected SseEmitter createEmitter() {
      return emitters.remove();
    }
  }

  private static final class CapturingEmitter extends SseEmitter {

    private final List<WaitingRoomEvent> events = new ArrayList<>();

    @Override
    public void send(SseEventBuilder builder) throws IOException {
      builder.build().stream()
          .map(data -> data.getData())
          .filter(WaitingRoomEvent.class::isInstance)
          .map(WaitingRoomEvent.class::cast)
          .forEach(events::add);
    }
  }
}
