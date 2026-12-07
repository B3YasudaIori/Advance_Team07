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

  private final Set<ClientSubscription> emitters = new CopyOnWriteArraySet<>();

  public SseEmitter subscribe() {
    SseEmitter emitter = createEmitter();
    ClientSubscription subscription = new ClientSubscription(emitter);
    emitters.add(subscription);
    emitter.onCompletion(() -> emitters.remove(subscription));
    emitter.onTimeout(() -> emitters.remove(subscription));
    emitter.onError(error -> emitters.remove(subscription));
    return emitter;
  }

  protected SseEmitter createEmitter() {
    return new SseEmitter(300_000L);
  }

  @Async
  public void publish(Game.Snapshot snapshot) {
    List<String> participants = snapshot.participants();
    WaitingRoomEvent event = new WaitingRoomEvent(
        participants,
        snapshot.started(),
        participants.size() >= 3 && participants.size() <= 4,
        snapshot.revision());

    for (ClientSubscription subscription : emitters) {
      if (!subscription.publish(event)) {
        emitters.remove(subscription);
      }
    }
  }

  private static final class ClientSubscription {

    private final SseEmitter emitter;
    private long latestRevision = -1;

    private ClientSubscription(SseEmitter emitter) {
      this.emitter = emitter;
    }

    private synchronized boolean publish(WaitingRoomEvent event) {
      if (event.revision() <= latestRevision) {
        return true;
      }
      try {
        emitter.send(SseEmitter.event()
            .name("waiting-room")
            .data(event));
        latestRevision = event.revision();
        return true;
      } catch (IOException | IllegalStateException exception) {
        return false;
      }
    }
  }

  public record WaitingRoomEvent(
      List<String> participants,
      boolean gameStarted,
      boolean canStart,
      long revision) {
  }
}
