package uno.advance_team07.game;

import java.util.List;

import org.springframework.stereotype.Service;

@Service
public class Game {

  private static final int GAME_ID = 1;
  private static final int MIN_PLAYERS = 3;
  private static final int MAX_PLAYERS = 4;

  private final GameMapper gameMapper;
  private long revision;

  public Game(GameMapper gameMapper) {
    this.gameMapper = gameMapper;
  }

  public enum JoinResult {
    JOINED,
    ALREADY_PARTICIPANT,
    GAME_STARTED,
    ROOM_FULL,
    INVALID_USERNAME
  }

  public enum StartResult {
    STARTED,
    TOO_FEW_PLAYERS,
    TOO_MANY_PLAYERS,
    ALREADY_STARTED
  }

  public synchronized JoinResult join(String username) {
    if (username == null || username.isBlank()) {
      return JoinResult.INVALID_USERNAME;
    }
    if (gameMapper.isStarted(GAME_ID)) {
      return JoinResult.GAME_STARTED;
    }

    List<String> participants = gameMapper.findParticipants(GAME_ID);
    if (participants.contains(username)) {
      return JoinResult.ALREADY_PARTICIPANT;
    }
    if (participants.size() >= MAX_PLAYERS) {
      return JoinResult.ROOM_FULL;
    }

    if (gameMapper.insertParticipant(GAME_ID, username) == 1) {
      revision++;
      return JoinResult.JOINED;
    }
    return JoinResult.ROOM_FULL;
  }

  public synchronized boolean leave(String username) {
    if (username == null || username.isBlank() || gameMapper.isStarted(GAME_ID)) {
      return false;
    }
    boolean left = gameMapper.deleteParticipant(GAME_ID, username) == 1;
    if (left) {
      revision++;
    }
    return left;
  }

  public synchronized StartResult start() {
    if (gameMapper.isStarted(GAME_ID)) {
      return StartResult.ALREADY_STARTED;
    }
    int participantCount = gameMapper.findParticipants(GAME_ID).size();
    if (participantCount < MIN_PLAYERS) {
      return StartResult.TOO_FEW_PLAYERS;
    }
    if (participantCount > MAX_PLAYERS) {
      return StartResult.TOO_MANY_PLAYERS;
    }
    gameMapper.markStarted(GAME_ID);
    revision++;
    return StartResult.STARTED;
  }

  public synchronized boolean isParticipant(String username) {
    return gameMapper.findParticipants(GAME_ID).contains(username);
  }

  public synchronized List<String> getParticipants() {
    return List.copyOf(gameMapper.findParticipants(GAME_ID));
  }

  public synchronized boolean isStarted() {
    return gameMapper.isStarted(GAME_ID);
  }

  public synchronized Snapshot snapshot() {
    return new Snapshot(
        List.copyOf(gameMapper.findParticipants(GAME_ID)),
        gameMapper.isStarted(GAME_ID),
        revision);
  }

  synchronized void reset() {
    gameMapper.deleteAllParticipants(GAME_ID);
    gameMapper.markWaiting(GAME_ID);
    revision++;
  }

  public record Snapshot(List<String> participants, boolean started, long revision) {
  }
}
