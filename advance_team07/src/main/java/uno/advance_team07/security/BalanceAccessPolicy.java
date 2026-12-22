package uno.advance_team07.security;

import java.util.Objects;

import uno.advance_team07.player.Player;

public final class BalanceAccessPolicy {

  public static final String WAITING_ROOM_PATH = "/waiting-room";
  public static final String GAME_PATH = "/game";
  public static final String RESCUE_PATH = "/rescue";
  public static final String SUSPENDED_PATH = "/suspended";

  public enum Action {
    ALLOW,
    REDIRECT
  }

  public record Decision(Action action, String redirectPath) {

    public Decision {
      Objects.requireNonNull(action, "action");
      if (action == Action.REDIRECT) {
        Objects.requireNonNull(redirectPath, "redirectPath");
      }
    }

    public boolean isAllowed() {
      return action == Action.ALLOW;
    }

    public static Decision allow() {
      return new Decision(Action.ALLOW, null);
    }

    public static Decision redirectTo(String path) {
      return new Decision(Action.REDIRECT, Objects.requireNonNull(path, "path"));
    }
  }

  public Decision evaluate(Player player, String requestPath) {
    Objects.requireNonNull(player, "player");
    return evaluate(player.getBalance(), player.isActive(), requestPath);
  }

  public Decision evaluate(int balance, boolean active, String requestPath) {
    Objects.requireNonNull(requestPath, "requestPath");
    boolean normalGamePath = isNormalGamePath(requestPath);
    boolean rescuePath = matchesPrefix(requestPath, RESCUE_PATH);
    if (!normalGamePath && !rescuePath) {
      return Decision.allow();
    }
    if (!active) {
      return Decision.redirectTo(SUSPENDED_PATH);
    }
    if (balance <= 0) {
      return rescuePath ? Decision.allow() : Decision.redirectTo(RESCUE_PATH);
    }
    return normalGamePath ? Decision.allow() : Decision.redirectTo(WAITING_ROOM_PATH);
  }

  private boolean isNormalGamePath(String requestPath) {
    return matchesPrefix(requestPath, WAITING_ROOM_PATH)
        || matchesPrefix(requestPath, GAME_PATH);
  }

  // パス区切り単位で一致させ、/game-extra や /debugger 等を誤って制限しないようにする
  private boolean matchesPrefix(String requestPath, String prefix) {
    return requestPath.equals(prefix) || requestPath.startsWith(prefix + "/");
  }
}
