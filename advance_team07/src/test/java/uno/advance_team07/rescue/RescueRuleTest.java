package uno.advance_team07.rescue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import uno.advance_team07.player.Player;

class RescueRuleTest {

  private final RescueRule rescueRule = new RescueRule();

  @ParameterizedTest
  @ValueSource(ints = { 0, -10 })
  void 所持金0以下で利用中のとき抽選成功で残高100かつ利用中になる(int initialBalance) {
    Player player = new Player("alice", initialBalance, true);
    assertThat(rescueRule.canChallenge(player)).isTrue();

    RescueRule.Result result = rescueRule.evaluate(player, bound -> {
      assertThat(bound).isEqualTo(RescueRule.LOTTERY_BOUND);
      return 0;
    });

    assertThat(result).isEqualTo(new RescueRule.Result(true, 100, true));
  }

  @ParameterizedTest
  @ValueSource(ints = { 1, 2, 3, 4, 5 })
  void 所持金0以下で利用中のとき抽選失敗で残高維持のまま利用停止になる(int losingRoll) {
    RescueRule.Result zeroResult = rescueRule.evaluate(0, true, bound -> losingRoll);
    RescueRule.Result negativeResult = rescueRule.evaluate(-10, true, bound -> losingRoll);

    assertThat(zeroResult).isEqualTo(new RescueRule.Result(false, 0, false));
    assertThat(negativeResult).isEqualTo(new RescueRule.Result(false, -10, false));
  }

  @Test
  void 所持金1以上のユーザは挑戦不可として拒否され抽選器も呼ばれない() {
    Player player = new Player("bob", 1, true);
    AtomicBoolean called = new AtomicBoolean(false);
    RescueRule.Lottery lottery = bound -> {
      called.set(true);
      return 0;
    };

    assertThat(rescueRule.canChallenge(player)).isFalse();
    assertThatThrownBy(() -> rescueRule.evaluate(player, lottery))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("所持金が0以下で利用中のユーザのみ運試しチャレンジを実行できます。");
    assertThat(called).isFalse();
  }

  @ParameterizedTest
  @ValueSource(ints = { 0, -5, 100 })
  void 利用停止中のユーザは挑戦不可として拒否され抽選器も呼ばれない(int balance) {
    Player suspended = new Player("carol", balance, false);
    AtomicBoolean called = new AtomicBoolean(false);
    RescueRule.Lottery lottery = bound -> {
      called.set(true);
      return 0;
    };

    assertThat(rescueRule.canChallenge(suspended)).isFalse();
    assertThatThrownBy(() -> rescueRule.evaluate(suspended, lottery))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("所持金が0以下で利用中のユーザのみ運試しチャレンジを実行できます。");
    assertThat(called).isFalse();
  }

  @ParameterizedTest
  @ValueSource(ints = { -1, 6 })
  void 抽選器が範囲外の値を返した場合は例外になる(int invalidRoll) {
    assertThatThrownBy(() -> rescueRule.evaluate(0, true, bound -> invalidRoll))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("0以上6未満");
  }

  @Test
  void 標準抽選器は0以上6未満の値を返す() {
    RescueRule.Lottery lottery = RescueRule.defaultLottery();

    for (int i = 0; i < 100; i++) {
      int roll = lottery.draw(RescueRule.LOTTERY_BOUND);
      assertThat(roll).isBetween(0, RescueRule.LOTTERY_BOUND - 1);
    }
  }
}
