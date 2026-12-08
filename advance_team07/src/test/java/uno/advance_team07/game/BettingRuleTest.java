package uno.advance_team07.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class BettingRuleTest {

  private final BettingRule bettingRule = new BettingRule();

  @Test
  void 開始掛け金は5以上20以下だけ有効() {
    assertThat(bettingRule.isValidStartingBet(5)).isTrue();
    assertThat(bettingRule.isValidStartingBet(20)).isTrue();
    assertThat(bettingRule.isValidStartingBet(4)).isFalse();
    assertThat(bettingRule.isValidStartingBet(21)).isFalse();
  }

  @Test
  void 追加可能額はコールに必要な額を残高から差し引く() {
    assertThat(bettingRule.maximumAdditionalBet(195, 8, 5)).isEqualTo(192);
    assertThat(bettingRule.maximumAdditionalBet(195, 5, 5)).isEqualTo(195);
    assertThat(bettingRule.maximumAdditionalBet(2, 8, 5)).isZero();
  }

  @Test
  void 追加ベットの支払額はコール分を含み所持金以内にする() {
    assertThat(bettingRule.calculateRaisePayment(195, 8, 5, 192)).isEqualTo(195);

    assertThatThrownBy(() -> bettingRule.calculateRaisePayment(195, 8, 5, 193))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("所持金を超えるベットはできません。");
  }

  @Test
  void 追加ベット額が0以下なら拒否する() {
    assertThatThrownBy(() -> bettingRule.calculateRaisePayment(195, 5, 5, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("追加ベットは1以上を指定してください。");
    assertThatThrownBy(() -> bettingRule.calculateRaisePayment(195, 5, 5, -1))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("追加ベットは1以上を指定してください。");
  }
}