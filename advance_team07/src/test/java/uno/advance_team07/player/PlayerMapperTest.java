package uno.advance_team07.player;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class PlayerMapperTest {

  @Autowired
  private PlayerMapper playerMapper;

  @Test
  void ユーザーごとの所持金をDBに保存して再取得できる() {
    playerMapper.insert(new Player("player-mapper-user", 200, true));

    Player player = playerMapper.findByUsername("player-mapper-user");

    assertThat(player).isNotNull();
    assertThat(player.getUsername()).isEqualTo("player-mapper-user");
    assertThat(player.getBalance()).isEqualTo(200);
    assertThat(player.isActive()).isTrue();
  }

  @Test
  void 別ユーザーの所持金はユーザー名で分離される() {
    playerMapper.insert(new Player("player-mapper-user-a", 200, true));
    playerMapper.insert(new Player("player-mapper-user-b", 500, true));

    assertThat(playerMapper.findByUsername("player-mapper-user-a").getBalance()).isEqualTo(200);
    assertThat(playerMapper.findByUsername("player-mapper-user-b").getBalance()).isEqualTo(500);
  }

  @Test
  void 救済対象ユーザーの所持金と利用状態を条件付きで更新できる() {
    playerMapper.insert(new Player("player-rescue-mapper-eligible", 0, true));

    assertThat(playerMapper.updateRescueStateIfEligible("player-rescue-mapper-eligible", 100, true))
        .isEqualTo(1);

    Player updated = playerMapper.findByUsername("player-rescue-mapper-eligible");
    assertThat(updated.getBalance()).isEqualTo(100);
    assertThat(updated.isActive()).isTrue();
  }

  @Test
  void 所持金が正または利用停止中のユーザーは救済更新されない() {
    playerMapper.insert(new Player("player-rescue-mapper-positive", 1, true));
    playerMapper.insert(new Player("player-rescue-mapper-inactive", 0, false));

    assertThat(playerMapper.updateRescueStateIfEligible("player-rescue-mapper-positive", 100, true))
        .isZero();
    assertThat(playerMapper.updateRescueStateIfEligible("player-rescue-mapper-inactive", 100, true))
        .isZero();

    Player positive = playerMapper.findByUsername("player-rescue-mapper-positive");
    assertThat(positive.getBalance()).isEqualTo(1);
    assertThat(positive.isActive()).isTrue();
    Player inactive = playerMapper.findByUsername("player-rescue-mapper-inactive");
    assertThat(inactive.getBalance()).isZero();
    assertThat(inactive.isActive()).isFalse();
  }
}
