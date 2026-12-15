package uno.advance_team07.game;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import uno.advance_team07.player.PlayerMapper;

@Service
public class SettlementService {

  private final PlayerMapper playerMapper;

  public SettlementService(PlayerMapper playerMapper) {
    this.playerMapper = playerMapper;
  }

  @Transactional
  public SettlementResult settle(Map<String, Integer> balances, List<String> winners, int pot) {
    Objects.requireNonNull(balances, "balances");
    Objects.requireNonNull(winners, "winners");
    if (winners.isEmpty()) {
      throw new IllegalArgumentException("勝者がいないため精算できません。");
    }
    if (pot < 0) {
      throw new IllegalArgumentException("ポットは0以上である必要があります。");
    }
    if (winners.stream().distinct().count() != winners.size()) {
      throw new IllegalArgumentException("勝者が重複しています。");
    }
    for (String winner : winners) {
      if (!balances.containsKey(winner)) {
        throw new IllegalArgumentException("勝者が対戦参加者に含まれていません: " + winner);
      }
    }

    int share = pot / winners.size();
    int remainder = pot % winners.size();
    Map<String, Integer> payouts = new LinkedHashMap<>();
    Map<String, Integer> settledBalances = new LinkedHashMap<>(balances);
    for (int i = 0; i < winners.size(); i++) {
      String winner = winners.get(i);
      int payout = share + (i < remainder ? 1 : 0);
      payouts.put(winner, payout);
      settledBalances.put(winner, Math.addExact(balances.get(winner), payout));
    }

    for (String winner : winners) {
      if (playerMapper.updateBalance(winner, settledBalances.get(winner)) != 1) {
        throw new IllegalStateException("所持金を更新できませんでした: " + winner);
      }
    }
    return new SettlementResult(settledBalances, payouts);
  }

  public record SettlementResult(Map<String, Integer> balances, Map<String, Integer> payouts) {

    public SettlementResult {
      balances = Map.copyOf(balances);
      payouts = Map.copyOf(payouts);
    }
  }
}
