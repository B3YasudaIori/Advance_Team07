package uno.advance_team07.rescue;

import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

import uno.advance_team07.player.Player;

public final class RescueRule {

  public static final int LOTTERY_BOUND = 6;
  public static final int SUCCESS_REWARD_BALANCE = 100;

  // 0〜5 のうち 0 を成功とすることで成功確率 1/6 を表現する
  private static final int WINNING_ROLL = 0;

  @FunctionalInterface
  public interface Lottery {
    int draw(int bound);
  }

  public record Result(boolean succeeded, int updatedBalance, boolean updatedActive) {
  }

  public static Lottery defaultLottery() {
    return bound -> ThreadLocalRandom.current().nextInt(bound);
  }

  public boolean canChallenge(int balance, boolean active) {
    return active && balance <= 0;
  }

  public boolean canChallenge(Player player) {
    Objects.requireNonNull(player, "player");
    return canChallenge(player.getBalance(), player.isActive());
  }

  public Result evaluate(Player player, Lottery lottery) {
    Objects.requireNonNull(player, "player");
    return evaluate(player.getBalance(), player.isActive(), lottery);
  }

  public Result evaluate(int balance, boolean active, Lottery lottery) {
    Objects.requireNonNull(lottery, "lottery");
    if (!canChallenge(balance, active)) {
      throw new IllegalStateException("所持金が0以下で利用中のユーザのみ運試しチャレンジを実行できます。");
    }
    int roll = lottery.draw(LOTTERY_BOUND);
    if (roll < 0 || roll >= LOTTERY_BOUND) {
      throw new IllegalArgumentException("抽選結果は0以上" + LOTTERY_BOUND + "未満である必要があります: " + roll);
    }
    if (roll == WINNING_ROLL) {
      return new Result(true, SUCCESS_REWARD_BALANCE, true);
    }
    return new Result(false, balance, false);
  }
}
