package uno.advance_team07.game;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class WaitingRoomEventService {

  private final Set<SseEmitter> emitters = new CopyOnWriteArraySet<>();

  public SseEmitter subscribe() {
    SseEmitter emitter = new SseEmitter(300_000L);
    emitters.add(emitter);
    emitter.onCompletion(() -> emitters.remove(emitter));
    emitter.onTimeout(() -> emitters.remove(emitter));
    emitter.onError(error -> emitters.remove(emitter));
    return emitter;
  }

  @Async
  public void publish(List<String> participants, boolean gameStarted) {
    WaitingRoomEvent event = new WaitingRoomEvent(
        List.copyOf(participants),
        gameStarted,
        participants.size() >= 3 && participants.size() <= 4);

    for (SseEmitter emitter : emitters) {
      try {
        emitter.send(SseEmitter.event()
            .name("waiting-room")
            .data(event));
      } catch (IOException | IllegalStateException exception) {
        emitters.remove(emitter);
      }
    }
  }

  public record WaitingRoomEvent(
      List<String> participants,
      boolean gameStarted,
      boolean canStart) {
  }
}
