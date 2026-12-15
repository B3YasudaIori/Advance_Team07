package uno.advance_team07.rescue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import uno.advance_team07.player.Player;
import uno.advance_team07.player.PlayerMapper;

@SpringBootTest
@Import(RescueServiceTest.LotteryTestConfiguration.class)
class RescueServiceTest {

  @Autowired
  private RescueService rescueService;

  @Autowired
  private PlayerMapper playerMapper;

  @Autowired
  private FixedLottery lottery;

  @BeforeEach
  void setUp() {
    lottery.setRoll(0);
  }

  @Test
  void 抽選成功時は残高100と利用中状態を保存して成功結果を返す() {
    String username = username("success");
    playerMapper.insert(new Player(username, 0, true));

    RescueRule.Result result = rescueService.challenge(username);

    assertThat(result).isEqualTo(new RescueRule.Result(true, 100, true));
    Player saved = playerMapper.findByUsername(username);
    assertThat(saved.getBalance()).isEqualTo(100);
    assertThat(saved.isActive()).isTrue();
  }

  @Test
  void 抽選失敗時はユーザーを削除せず利用停止にして再実行を拒否する() {
    String username = username("failure");
    playerMapper.insert(new Player(username, -25, true));
    lottery.setRoll(1);

    RescueRule.Result result = rescueService.challenge(username);

    assertThat(result).isEqualTo(new RescueRule.Result(false, -25, false));
    Player saved = playerMapper.findByUsername(username);
    assertThat(saved).isNotNull();
    assertThat(saved.getBalance()).isEqualTo(-25);
    assertThat(saved.isActive()).isFalse();

    assertThatThrownBy(() -> rescueService.challenge(username))
        .isInstanceOf(IllegalStateException.class);
    Player afterRetry = playerMapper.findByUsername(username);
    assertThat(afterRetry.getBalance()).isEqualTo(-25);
    assertThat(afterRetry.isActive()).isFalse();
  }

  @Test
  void 成功後の再実行と所持金が正のユーザーの挑戦を拒否して状態を変えない() {
    String rescuedUsername = username("rescued");
    playerMapper.insert(new Player(rescuedUsername, 0, true));
    rescueService.challenge(rescuedUsername);

    assertThatThrownBy(() -> rescueService.challenge(rescuedUsername))
        .isInstanceOf(IllegalStateException.class);
    Player rescued = playerMapper.findByUsername(rescuedUsername);
    assertThat(rescued.getBalance()).isEqualTo(100);
    assertThat(rescued.isActive()).isTrue();

    String positiveUsername = username("positive");
    playerMapper.insert(new Player(positiveUsername, 1, true));
    assertThatThrownBy(() -> rescueService.challenge(positiveUsername))
        .isInstanceOf(IllegalStateException.class);
    Player positive = playerMapper.findByUsername(positiveUsername);
    assertThat(positive.getBalance()).isEqualTo(1);
    assertThat(positive.isActive()).isTrue();
  }

  private String username(String scenario) {
    return "rescue-service-" + scenario + "-" + UUID.randomUUID();
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class LotteryTestConfiguration {

    @Bean
    @Primary
    FixedLottery fixedLottery() {
      return new FixedLottery();
    }
  }

  static class FixedLottery implements RescueRule.Lottery {

    private final AtomicInteger roll = new AtomicInteger();

    void setRoll(int value) {
      roll.set(value);
    }

    @Override
    public int draw(int bound) {
      if (bound != RescueRule.LOTTERY_BOUND) {
        throw new IllegalArgumentException("想定外の抽選範囲です: " + bound);
      }
      return roll.get();
    }
  }
}
