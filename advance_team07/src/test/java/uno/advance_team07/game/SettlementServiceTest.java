package uno.advance_team07.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import uno.advance_team07.player.Player;
import uno.advance_team07.player.PlayerMapper;

class SettlementServiceTest {

  private FakePlayerMapper playerMapper;
  private SettlementService settlementService;

  @BeforeEach
  void setUp() {
    playerMapper = new FakePlayerMapper();
    settlementService = new SettlementService(playerMapper);
    playerMapper.balances.put("player-a", 95);
    playerMapper.balances.put("player-b", 95);
    playerMapper.balances.put("player-c", 95);
  }

  @Test
  void 単独勝者へポット全額を精算してDBへ保存する() {
    SettlementService.SettlementResult result = settlementService.settle(
        balances(95, 95, 95), List.of("player-b"), 15);

    assertThat(result.payouts()).containsExactlyEntriesOf(Map.of("player-b", 15));
    assertThat(result.balances()).containsEntry("player-b", 110);
    assertThat(playerMapper.balances).containsEntry("player-b", 110)
        .containsEntry("player-a", 95)
        .containsEntry("player-c", 95);
  }

  @Test
  void 引き分けのポットを端数も含めて勝者順に分配する() {
    SettlementService.SettlementResult result = settlementService.settle(
        balances(95, 95, 95), List.of("player-c", "player-a", "player-b"), 11);

    assertThat(result.payouts()).containsEntry("player-c", 4)
        .containsEntry("player-a", 4)
        .containsEntry("player-b", 3);
    assertThat(result.balances()).containsEntry("player-a", 99)
        .containsEntry("player-b", 98)
        .containsEntry("player-c", 99);
    assertThat(playerMapper.balances).containsEntry("player-a", 99)
        .containsEntry("player-b", 98)
        .containsEntry("player-c", 99);
  }

  @Test
  void 対戦参加者でない勝者ならDBを変更せず失敗する() {
    assertThatThrownBy(() -> settlementService.settle(
        balances(95, 95, 95), List.of("unknown-player"), 15))
        .isInstanceOf(IllegalArgumentException.class);

    assertThat(playerMapper.balances.values()).containsOnly(95);
  }

  private Map<String, Integer> balances(int playerA, int playerB, int playerC) {
    Map<String, Integer> balances = new LinkedHashMap<>();
    balances.put("player-a", playerA);
    balances.put("player-b", playerB);
    balances.put("player-c", playerC);
    return balances;
  }

  private static final class FakePlayerMapper implements PlayerMapper {

    private final Map<String, Integer> balances = new LinkedHashMap<>();
    private final Map<String, Boolean> activeStates = new LinkedHashMap<>();

    @Override
    public int insert(Player player) {
      balances.put(player.getUsername(), player.getBalance());
      activeStates.put(player.getUsername(), player.isActive());
      return 1;
    }

    @Override
    public Player findByUsername(String username) {
      Integer balance = balances.get(username);
      Boolean active = activeStates.get(username);
      return balance == null ? null : new Player(username, balance, active == null || active);
    }

    @Override
    public int updateBalance(String username, int balance) {
      if (!balances.containsKey(username)) {
        return 0;
      }
      balances.put(username, balance);
      return 1;
    }

    @Override
    public int updateRescueStateIfEligible(String username, int balance, boolean active) {
      Integer currentBalance = balances.get(username);
      if (currentBalance == null || currentBalance > 0 || !activeStates.getOrDefault(username, true)) {
        return 0;
      }
      balances.put(username, balance);
      activeStates.put(username, active);
      return 1;
    }
  }
}
