package uno.advance_team07.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import uno.advance_team07.game.BettingService.Action;
import uno.advance_team07.game.BettingService.Card;
import uno.advance_team07.game.BettingService.StartResult;
import uno.advance_team07.player.Player;
import uno.advance_team07.player.PlayerMapper;

class BettingServiceTest {

  private FakeMapper mapper;
  private Game game;
  private BettingService bettingService;
  private List<String> users;

  @BeforeEach
  void setUp() {
    mapper = new FakeMapper();
    game = new Game(mapper);
    bettingService = new BettingService(game, mapper, new SettlementService(mapper));
    users = List.of("player-a", "player-b", "player-c");
    for (String user : users) {
      mapper.balances.put(user, 200);
      assertThat(game.join(user)).isEqualTo(Game.JoinResult.JOINED);
    }
  }

  @Test
  void 掛け金が範囲外なら開始せず所持金も変えない() {
    assertThat(bettingService.start(users.get(0), 4)).isEqualTo(StartResult.INVALID_BET);
    assertThat(bettingService.start(users.get(0), 21)).isEqualTo(StartResult.INVALID_BET);
    assertThat(game.isStarted()).isFalse();
    assertThat(mapper.balances.values()).containsOnly(200);
  }

  @Test
  void 全員がラウンド操作を完了すると次へ進みフォールド勝者へポットを支払う() {
    assertThat(bettingService.start(users.get(0), 5)).isEqualTo(StartResult.STARTED);
    BettingService.Snapshot initial = bettingService.snapshotFor(users.get(0));
    assertThat(initial.pot()).isEqualTo(15);
    assertThat(initial.players().get(0).cards()).hasSize(2);
    assertThat(initial.players().get(1).cards()).isEmpty();

    bettingService.act(users.get(0), Action.CHECK, 0);
    bettingService.act(users.get(1), Action.CHECK, 0);
    BettingService.Snapshot flop = bettingService.act(users.get(2), Action.CHECK, 0);
    assertThat(flop.phase()).isEqualTo("FLOP");
    assertThat(flop.board()).hasSize(3);

    bettingService.act(users.get(0), Action.FOLD, 0);
    BettingService.Snapshot complete = bettingService.act(users.get(1), Action.FOLD, 0);
    assertThat(complete.complete()).isTrue();
    assertThat(complete.winner()).containsExactly(users.get(2));
    assertThat(complete.players()).filteredOn(player -> player.username().equals(users.get(2)))
        .extracting(BettingService.PlayerView::balance).containsExactly(210);
    assertThat(mapper.balances.get(users.get(0))).isEqualTo(195);
    assertThat(mapper.balances.get(users.get(1))).isEqualTo(195);
    assertThat(mapper.balances.get(users.get(2))).isEqualTo(210);
    assertThat(complete.players().get(0).cards()).isEmpty();
  }

  @Test
  void コールと追加ベットを反映し全ラウンドのショーダウンで所持金を保つ() {
    bettingService.start(users.get(0), 5);
    bettingService.act(users.get(0), Action.RAISE, 3);

    BettingService.Snapshot afterRaise = bettingService.snapshotFor(users.get(1));
    assertThat(afterRaise.players().get(1).maxAdditionalBet()).isEqualTo(192);

    assertThatThrownBy(() -> bettingService.act(users.get(1), Action.CHECK, 0))
        .isInstanceOf(IllegalArgumentException.class);
    bettingService.act(users.get(1), Action.CALL, 0);
    BettingService.Snapshot flop = bettingService.act(users.get(2), Action.CALL, 0);
    assertThat(flop.phase()).isEqualTo("FLOP");
    assertThat(flop.pot()).isEqualTo(24);
    assertThat(mapper.balances.values()).containsExactly(192, 192, 192);
    assertThat(flop.players()).allSatisfy(player -> {
      assertThat(player.balance()).isEqualTo(192);
      assertThat(player.totalBet()).isEqualTo(8);
    });

    for (int street = 0; street < 3; street++) {
      BettingService.Snapshot snapshot = null;
      for (String user : users) {
        snapshot = bettingService.act(user, Action.CHECK, 0);
      }
      assertThat(snapshot).isNotNull();
      if (street < 2) {
        assertThat(snapshot.phase()).isIn("TURN", "RIVER");
      } else {
        assertThat(snapshot.phase()).isEqualTo("SHOWDOWN");
        assertThat(snapshot.complete()).isTrue();
        assertThat(snapshot.board()).hasSize(5);
        assertThat(snapshot.players()).allSatisfy(player -> assertThat(player.cards()).hasSize(2));
      }
    }
    assertThat(mapper.balances.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(600);
  }

  @Test
  void 開始時に所持金が足りない参加者がいれば対戦を開始しない() {
    mapper.balances.put(users.get(2), 4);

    assertThat(bettingService.start(users.get(0), 5)).isEqualTo(StartResult.INSUFFICIENT_BALANCE);
    assertThat(game.isStarted()).isFalse();
    assertThat(mapper.balances).containsEntry(users.get(0), 200).containsEntry(users.get(1), 200);
  }

  @Test
  void テキサスホールデムの役とエースを使う最小ストレートを正しく比較する() {
    BettingService.HandRank royalFlush = bettingService.rankFive(List.of(
        new Card(10, 0), new Card(11, 0), new Card(12, 0), new Card(13, 0), new Card(14, 0)));
    BettingService.HandRank fourOfAKind = bettingService.rankFive(List.of(
        new Card(9, 0), new Card(9, 1), new Card(9, 2), new Card(9, 3), new Card(14, 0)));
    BettingService.HandRank wheel = bettingService.rankFive(List.of(
        new Card(14, 0), new Card(2, 1), new Card(3, 2), new Card(4, 3), new Card(5, 0)));
    BettingService.HandRank sixHighStraight = bettingService.rankFive(List.of(
        new Card(2, 0), new Card(3, 1), new Card(4, 2), new Card(5, 3), new Card(6, 0)));

    assertThat(royalFlush.category()).isEqualTo(8);
    assertThat(fourOfAKind.category()).isEqualTo(7);
    assertThat(wheel.category()).isEqualTo(4);
    assertThat(wheel.compareTo(sixHighStraight)).isNegative();
    assertThat(royalFlush.compareTo(fourOfAKind)).isPositive();
  }

  @Test
  void 追加ベットが所持金を超える場合は状態を変更しない() {
    bettingService.start(users.get(0), 5);

    assertThatThrownBy(() -> bettingService.act(users.get(0), Action.RAISE, Integer.MAX_VALUE))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("所持金を超えるベットはできません。");
    BettingService.Snapshot snapshot = bettingService.snapshotFor(users.get(0));
    assertThat(snapshot.pot()).isEqualTo(15);
    assertThat(snapshot.players().get(0).balance()).isEqualTo(195);
    assertThat(snapshot.players().get(0).acted()).isFalse();
  }

  private static final class FakeMapper implements GameMapper, PlayerMapper {

    private final List<String> participants = new ArrayList<>();
    private final Map<String, Integer> balances = new LinkedHashMap<>();
    private final Map<String, Boolean> activeStates = new LinkedHashMap<>();
    private boolean started;

    @Override
    public List<String> findParticipants(int gameId) {
      return List.copyOf(participants);
    }

    @Override
    public boolean isStarted(int gameId) {
      return started;
    }

    @Override
    public int insertParticipant(int gameId, String username) {
      if (participants.contains(username)) {
        return 0;
      }
      participants.add(username);
      return 1;
    }

    @Override
    public int deleteParticipant(int gameId, String username) {
      return participants.remove(username) ? 1 : 0;
    }

    @Override
    public int markStarted(int gameId) {
      started = true;
      return 1;
    }

    @Override
    public int markWaiting(int gameId) {
      started = false;
      return 1;
    }

    @Override
    public int deleteAllParticipants(int gameId) {
      participants.clear();
      return 1;
    }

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
