package uno.advance_team07.rescue;

import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import uno.advance_team07.player.Player;
import uno.advance_team07.player.PlayerMapper;

@Service
public class RescueService {

  private final PlayerMapper playerMapper;
  private final RescueRule rescueRule = new RescueRule();
  private final RescueRule.Lottery lottery;

  public RescueService(PlayerMapper playerMapper, RescueRule.Lottery lottery) {
    this.playerMapper = playerMapper;
    this.lottery = lottery;
  }

  @Transactional
  public RescueRule.Result challenge(String username) {
    Objects.requireNonNull(username, "username");
    Player player = playerMapper.findByUsername(username);
    if (player == null) {
      throw new IllegalStateException("ユーザーが見つかりません。");
    }

    RescueRule.Result result = rescueRule.evaluate(player, lottery);
    int updated = playerMapper.updateRescueStateIfEligible(
        username, result.updatedBalance(), result.updatedActive());
    if (updated != 1) {
      throw new IllegalStateException("運試しチャレンジを実行できませんでした。");
    }
    return result;
  }
}
