package uno.advance_team07.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import uno.advance_team07.player.Player;
import uno.advance_team07.player.PlayerMapper;

@Service
public class BettingService {

  private static final int MIN_STARTING_BET = 5;
  private static final int MAX_STARTING_BET = 20;

  private final Game game;
  private final PlayerMapper playerMapper;
  private Hand hand;
  private long revision;

  public BettingService(Game game, PlayerMapper playerMapper) {
    this.game = game;
    this.playerMapper = playerMapper;
  }

  public enum StartResult {
    STARTED,
    INVALID_BET,
    INSUFFICIENT_BALANCE,
    NOT_A_PARTICIPANT,
    TOO_FEW_PLAYERS,
    TOO_MANY_PLAYERS,
    ALREADY_STARTED
  }

  public enum Action {
    CHECK,
    CALL,
    FOLD,
    RAISE
  }

  public synchronized Map<String, Integer> participantBalances() {
    Map<String, Integer> balances = new LinkedHashMap<>();
    for (String username : game.getParticipants()) {
      Player player = playerMapper.findByUsername(username);
      balances.put(username, player == null ? 0 : player.getBalance());
    }
    return Map.copyOf(balances);
  }

  @Transactional
  public synchronized StartResult start(String username, int startingBet) {
    if (!game.isParticipant(username)) {
      return StartResult.NOT_A_PARTICIPANT;
    }
    if (startingBet < MIN_STARTING_BET || startingBet > MAX_STARTING_BET) {
      return StartResult.INVALID_BET;
    }
    if (game.isStarted()) {
      return StartResult.ALREADY_STARTED;
    }

    hand = null;
    List<String> participants = game.getParticipants();
    if (participants.size() < 3) {
      return StartResult.TOO_FEW_PLAYERS;
    }
    if (participants.size() > 4) {
      return StartResult.TOO_MANY_PLAYERS;
    }

    Map<String, Player> players = new LinkedHashMap<>();
    for (String participant : participants) {
      Player player = playerMapper.findByUsername(participant);
      if (player == null || player.getBalance() < startingBet) {
        return StartResult.INSUFFICIENT_BALANCE;
      }
      players.put(participant, player);
    }

    Game.StartResult gameResult = game.start();
    if (gameResult != Game.StartResult.STARTED) {
      return switch (gameResult) {
        case TOO_FEW_PLAYERS -> StartResult.TOO_FEW_PLAYERS;
        case TOO_MANY_PLAYERS -> StartResult.TOO_MANY_PLAYERS;
        case ALREADY_STARTED -> StartResult.ALREADY_STARTED;
        case STARTED -> throw new IllegalStateException("対戦開始状態を判定できません。");
      };
    }

    Hand newHand = new Hand(participants);
    for (Map.Entry<String, Player> entry : players.entrySet()) {
      String participant = entry.getKey();
      int balance = entry.getValue().getBalance() - startingBet;
      updateBalance(participant, balance);
      PlayerState playerState = newHand.players.get(participant);
      playerState.balance = balance;
      playerState.totalBet = startingBet;
      playerState.lastAction = "掛け金 " + startingBet;
      newHand.pot += startingBet;
    }
    dealHoleCards(newHand);
    hand = newHand;
    revision++;
    return StartResult.STARTED;
  }

  @Transactional
  public synchronized Snapshot act(String username, Action action, int amount) {
    Objects.requireNonNull(action, "action");
    Hand currentHand = requireActiveHand(username);
    PlayerState player = currentHand.players.get(username);
    if (player.folded) {
      throw new IllegalStateException("フォールド済みのため操作できません。");
    }
    if (player.acted) {
      throw new IllegalStateException("このラウンドの操作は完了しています。");
    }

    int amountToPay = 0;
    int raiseAmount = 0;
    int owed = Math.max(0, currentHand.currentBet - player.streetBet);
    switch (action) {
      case CHECK -> {
        if (owed > 0) {
          throw new IllegalArgumentException("賭け金が残っているためチェックできません。コールまたはフォールドしてください。");
        }
      }
      case CALL -> {
        if (owed == 0) {
          throw new IllegalArgumentException("賭け金がないためコールできません。チェックしてください。");
        }
        amountToPay = owed;
      }
      case FOLD -> {
        long remainingPlayers = currentHand.players.values().stream()
            .filter(other -> !other.folded && other != player)
            .count();
        if (remainingPlayers == 0) {
          throw new IllegalArgumentException("最後の参加者はフォールドできません。");
        }
      }
      case RAISE -> {
        if (amount <= 0) {
          throw new IllegalArgumentException("追加ベットは1以上を指定してください。");
        }
        long cost = (long) owed + amount;
        if (cost > player.balance) {
          throw new IllegalArgumentException("所持金を超えるベットはできません。");
        }
        amountToPay = (int) cost;
        raiseAmount = amount;
      }
    }
    if (amountToPay > player.balance) {
      throw new IllegalArgumentException("所持金を超えるベットはできません。");
    }

    if (amountToPay > 0) {
      int updatedBalance = player.balance - amountToPay;
      updateBalance(username, updatedBalance);
      player.balance = updatedBalance;
      player.totalBet += amountToPay;
      player.streetBet += amountToPay;
      currentHand.pot += amountToPay;
    }
    if (action == Action.FOLD) {
      player.folded = true;
    }
    if (action == Action.RAISE) {
      currentHand.currentBet = player.streetBet;
      for (PlayerState other : currentHand.players.values()) {
        if (!other.folded && other != player) {
          other.acted = false;
        }
      }
    }
    player.acted = true;
    player.lastAction = switch (action) {
      case CHECK -> "チェック";
      case CALL -> "コール " + amountToPay;
      case FOLD -> "フォールド";
      case RAISE -> "追加ベット " + raiseAmount;
    };

    advanceHandIfReady(currentHand);
    revision++;
    return snapshotFor(username);
  }

  public synchronized Snapshot snapshotFor(String username) {
    if (hand == null || !game.isParticipant(username)) {
      throw new IllegalStateException("対戦状態を取得できません。");
    }
    boolean revealCards = hand.revealCards;
    List<PlayerView> players = hand.players.values().stream()
        .map(player -> new PlayerView(
            player.username,
            player.balance,
            player.totalBet,
            player.streetBet,
            player.folded,
            player.acted,
            player.lastAction,
            player.username.equals(username) || (revealCards && !player.folded)
                ? player.holeCards.stream().map(Card::display).toList()
                : List.of()))
        .toList();
    return new Snapshot(
        hand.phase.name(),
        hand.phase.display,
        List.copyOf(hand.board.stream().map(Card::display).toList()),
        hand.currentBet,
        hand.pot,
        hand.complete,
        hand.winner,
        hand.resultMessage,
        players,
        revision);
  }

  private Hand requireActiveHand(String username) {
    if (hand == null || hand.complete || !game.isParticipant(username)) {
      throw new IllegalStateException("操作できる対戦がありません。");
    }
    if (!hand.players.containsKey(username)) {
      throw new IllegalStateException("対戦の参加者ではありません。");
    }
    return hand;
  }

  private void updateBalance(String username, int balance) {
    if (playerMapper.updateBalance(username, balance) != 1) {
      throw new IllegalStateException("所持金を更新できませんでした: " + username);
    }
  }

  private void advanceHandIfReady(Hand currentHand) {
    List<PlayerState> activePlayers = currentHand.players.values().stream()
        .filter(player -> !player.folded)
        .toList();
    if (activePlayers.size() == 1) {
      finish(currentHand, List.of(activePlayers.get(0)));
      return;
    }
    boolean roundComplete = activePlayers.stream()
        .allMatch(player -> player.acted && player.streetBet == currentHand.currentBet);
    if (!roundComplete) {
      return;
    }
    if (currentHand.phase == Phase.RIVER) {
      finishByShowdown(currentHand, activePlayers);
      return;
    }

    switch (currentHand.phase) {
      case PRE_FLOP -> {
        draw(currentHand, 3);
        currentHand.phase = Phase.FLOP;
      }
      case FLOP -> {
        draw(currentHand, 1);
        currentHand.phase = Phase.TURN;
      }
      case TURN -> {
        draw(currentHand, 1);
        currentHand.phase = Phase.RIVER;
      }
      case RIVER, SHOWDOWN -> throw new IllegalStateException("不正なベットラウンドです。");
    }
    currentHand.currentBet = 0;
    for (PlayerState participant : activePlayers) {
      participant.streetBet = 0;
      participant.acted = false;
    }
  }

  private void finishByShowdown(Hand currentHand, List<PlayerState> activePlayers) {
    HandRank bestRank = null;
    List<PlayerState> winners = new ArrayList<>();
    for (PlayerState player : activePlayers) {
      List<Card> cards = new ArrayList<>(player.holeCards);
      cards.addAll(currentHand.board);
      HandRank rank = bestHand(cards);
      if (bestRank == null || rank.compareTo(bestRank) > 0) {
        bestRank = rank;
        winners.clear();
        winners.add(player);
      } else if (rank.compareTo(bestRank) == 0) {
        winners.add(player);
      }
    }
    currentHand.revealCards = true;
    finish(currentHand, winners);
  }

  private void finish(Hand currentHand, List<PlayerState> winners) {
    int share = currentHand.pot / winners.size();
    int remainder = currentHand.pot % winners.size();
    Map<PlayerState, Integer> payouts = new LinkedHashMap<>();
    for (int i = 0; i < winners.size(); i++) {
      PlayerState winner = winners.get(i);
      payouts.put(winner, share + (i < remainder ? 1 : 0));
    }
    for (Map.Entry<PlayerState, Integer> payout : payouts.entrySet()) {
      PlayerState winner = payout.getKey();
      updateBalance(winner.username, Math.addExact(winner.balance, payout.getValue()));
    }
    for (Map.Entry<PlayerState, Integer> payout : payouts.entrySet()) {
      PlayerState winner = payout.getKey();
      winner.balance += payout.getValue();
    }
    currentHand.winner = winners.stream().map(player -> player.username).toList();
    currentHand.resultMessage = winners.size() == 1
        ? winners.get(0).username + " の勝利です。"
        : "引き分けです: " + String.join("、", currentHand.winner);
    currentHand.phase = Phase.SHOWDOWN;
    currentHand.complete = true;
  }

  private void dealHoleCards(Hand currentHand) {
    List<Card> deck = shuffledDeck();
    for (int cardIndex = 0; cardIndex < 2; cardIndex++) {
      for (PlayerState player : currentHand.players.values()) {
        player.holeCards.add(deck.remove(deck.size() - 1));
      }
    }
    currentHand.deck = deck;
  }

  private void draw(Hand currentHand, int count) {
    for (int i = 0; i < count; i++) {
      currentHand.board.add(currentHand.deck.remove(currentHand.deck.size() - 1));
    }
  }

  private List<Card> shuffledDeck() {
    List<Card> cards = new ArrayList<>();
    for (int suit = 0; suit < 4; suit++) {
      for (int rank = 2; rank <= 14; rank++) {
        cards.add(new Card(rank, suit));
      }
    }
    Collections.shuffle(cards, ThreadLocalRandom.current());
    return cards;
  }

  private HandRank bestHand(List<Card> cards) {
    HandRank[] best = new HandRank[1];
    findBestHand(cards, 0, new ArrayList<>(), best);
    return best[0];
  }

  private void findBestHand(List<Card> cards, int index, List<Card> selected, HandRank[] best) {
    if (selected.size() == 5) {
      HandRank candidate = rankFive(selected);
      if (best[0] == null || candidate.compareTo(best[0]) > 0) {
        best[0] = candidate;
      }
      return;
    }
    for (int i = index; i <= cards.size() - (5 - selected.size()); i++) {
      selected.add(cards.get(i));
      findBestHand(cards, i + 1, selected, best);
      selected.remove(selected.size() - 1);
    }
  }

  HandRank rankFive(List<Card> cards) {
    Map<Integer, Integer> counts = new HashMap<>();
    cards.forEach(card -> counts.merge(card.rank, 1, Integer::sum));
    List<Integer> ranks = cards.stream().map(card -> card.rank).distinct()
        .sorted(Comparator.reverseOrder()).toList();
    boolean flush = cards.stream().allMatch(card -> card.suit == cards.get(0).suit);
    int straightHigh = straightHigh(ranks);
    if (flush && straightHigh > 0) {
      return new HandRank(8, List.of(straightHigh));
    }

    List<Map.Entry<Integer, Integer>> groups = counts.entrySet().stream()
        .sorted(Map.Entry.<Integer, Integer>comparingByValue().reversed()
            .thenComparing(Map.Entry.<Integer, Integer>comparingByKey().reversed()))
        .toList();
    if (groups.get(0).getValue() == 4) {
      return new HandRank(7, List.of(groups.get(0).getKey(), groups.get(1).getKey()));
    }
    if (groups.get(0).getValue() == 3 && groups.get(1).getValue() == 2) {
      return new HandRank(6, List.of(groups.get(0).getKey(), groups.get(1).getKey()));
    }
    if (flush) {
      return new HandRank(5, ranks);
    }
    if (straightHigh > 0) {
      return new HandRank(4, List.of(straightHigh));
    }
    if (groups.get(0).getValue() == 3) {
      return new HandRank(3, groupRanks(groups, 3));
    }
    if (groups.get(0).getValue() == 2 && groups.get(1).getValue() == 2) {
      return new HandRank(2, groupRanks(groups, 2));
    }
    if (groups.get(0).getValue() == 2) {
      return new HandRank(1, groupRanks(groups, 2));
    }
    return new HandRank(0, ranks);
  }

  private List<Integer> groupRanks(List<Map.Entry<Integer, Integer>> groups, int count) {
    List<Integer> ranks = new ArrayList<>();
    for (Map.Entry<Integer, Integer> group : groups) {
      if (group.getValue() == count) {
        ranks.add(group.getKey());
      }
    }
    for (Map.Entry<Integer, Integer> group : groups) {
      if (group.getValue() != count) {
        ranks.add(group.getKey());
      }
    }
    return ranks;
  }

  private int straightHigh(List<Integer> descendingRanks) {
    if (descendingRanks.size() != 5) {
      return 0;
    }
    if (descendingRanks.get(0) - descendingRanks.get(4) == 4) {
      return descendingRanks.get(0);
    }
    return descendingRanks.equals(List.of(14, 5, 4, 3, 2)) ? 5 : 0;
  }

  private enum Phase {
    PRE_FLOP("プリフロップ"),
    FLOP("フロップ"),
    TURN("ターン"),
    RIVER("リバー"),
    SHOWDOWN("勝敗確定");

    private final String display;

    Phase(String display) {
      this.display = display;
    }
  }

  private static final class Hand {

    private final Map<String, PlayerState> players = new LinkedHashMap<>();
    private final List<Card> board = new ArrayList<>();
    private List<Card> deck = List.of();
    private Phase phase = Phase.PRE_FLOP;
    private int currentBet;
    private int pot;
    private boolean complete;
    private boolean revealCards;
    private List<String> winner = List.of();
    private String resultMessage = "";

    private Hand(List<String> participants) {
      participants.forEach(username -> players.put(username, new PlayerState(username)));
    }
  }

  private static final class PlayerState {

    private final String username;
    private final List<Card> holeCards = new ArrayList<>();
    private int balance;
    private int totalBet;
    private int streetBet;
    private boolean folded;
    private boolean acted;
    private String lastAction = "";

    private PlayerState(String username) {
      this.username = username;
    }
  }

  record Card(int rank, int suit) {

    private String display() {
      String rankText = switch (rank) {
        case 14 -> "A";
        case 13 -> "K";
        case 12 -> "Q";
        case 11 -> "J";
        default -> String.valueOf(rank);
      };
      return rankText + switch (suit) {
        case 0 -> "♠";
        case 1 -> "♥";
        case 2 -> "♦";
        default -> "♣";
      };
    }
  }

  record HandRank(int category, List<Integer> kickers) implements Comparable<HandRank> {

    @Override
    public int compareTo(HandRank other) {
      int categoryComparison = Integer.compare(category, other.category);
      if (categoryComparison != 0) {
        return categoryComparison;
      }
      for (int i = 0; i < Math.min(kickers.size(), other.kickers.size()); i++) {
        int kickerComparison = Integer.compare(kickers.get(i), other.kickers.get(i));
        if (kickerComparison != 0) {
          return kickerComparison;
        }
      }
      return Integer.compare(kickers.size(), other.kickers.size());
    }
  }

  public record PlayerView(
      String username,
      int balance,
      int totalBet,
      int streetBet,
      boolean folded,
      boolean acted,
      String lastAction,
      List<String> cards) {
  }

  public record Snapshot(
      String phase,
      String phaseLabel,
      List<String> board,
      int currentBet,
      int pot,
      boolean complete,
      List<String> winner,
      String resultMessage,
      List<PlayerView> players,
      long revision) {
  }
}
