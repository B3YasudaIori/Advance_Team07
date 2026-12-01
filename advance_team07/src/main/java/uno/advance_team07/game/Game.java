package uno.advance_team07.game;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

@Service
public class Game {

  private static final int MIN_PLAYERS = 3;
  private static final int MAX_PLAYERS = 4;

  private final Set<String> participants = new LinkedHashSet<>();
  private boolean started;

  public enum StartResult {
    STARTED,
    TOO_FEW_PLAYERS,
    TOO_MANY_PLAYERS,
    ALREADY_STARTED
  }

  public synchronized boolean join(String username) {
    if (started || username == null || username.isBlank()) {
      return false;
    }
    participants.add(username);
    return true;
  }

  public synchronized StartResult start() {
    if (started) {
      return StartResult.ALREADY_STARTED;
    }
    if (participants.size() < MIN_PLAYERS) {
      return StartResult.TOO_FEW_PLAYERS;
    }
    if (participants.size() > MAX_PLAYERS) {
      return StartResult.TOO_MANY_PLAYERS;
    }
    started = true;
    return StartResult.STARTED;
  }

  public synchronized boolean isParticipant(String username) {
    return participants.contains(username);
  }

  public synchronized List<String> getParticipants() {
    return List.copyOf(participants);
  }

  public synchronized boolean isStarted() {
    return started;
  }

  synchronized void reset() {
    participants.clear();
    started = false;
  }
}