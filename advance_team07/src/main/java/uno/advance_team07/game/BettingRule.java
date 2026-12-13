package uno.advance_team07.game;

final class BettingRule {

  private static final int MIN_STARTING_BET = 5;
  private static final int MAX_STARTING_BET = 20;

  boolean isValidStartingBet(int startingBet) {
    return startingBet >= MIN_STARTING_BET && startingBet <= MAX_STARTING_BET;
  }

  int amountOwed(int currentBet, int streetBet) {
    return Math.max(0, currentBet - streetBet);
  }

  int maximumAdditionalBet(int balance, int currentBet, int streetBet) {
    return Math.max(0, balance - amountOwed(currentBet, streetBet));
  }

  int calculateRaisePayment(int balance, int currentBet, int streetBet, int additionalBet) {
    if (additionalBet <= 0) {
      throw new IllegalArgumentException("追加ベットは1以上を指定してください。");
    }
    long amountToPay = (long) amountOwed(currentBet, streetBet) + additionalBet;
    if (amountToPay > balance) {
      throw new IllegalArgumentException("所持金を超えるベットはできません。");
    }
    return (int) amountToPay;
  }
}