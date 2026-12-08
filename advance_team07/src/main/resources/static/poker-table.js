document.addEventListener("DOMContentLoaded", () => {
  const table = document.getElementById("poker-table");
  if (table === null || table.dataset.gameStarted !== "true") {
    return;
  }

  const username = table.dataset.username;
  const actionButtons = [...document.querySelectorAll("#bet-actions button[data-action]")];
  const raiseAmount = document.getElementById("raise-amount");
  const raiseLimit = document.getElementById("raise-limit");
  const actionError = document.getElementById("action-error");
  let latestRevision = -1;
  let loading = false;

  function render(state) {
    if (state.revision < latestRevision) {
      return;
    }
    latestRevision = state.revision;

    document.getElementById("phase-label").textContent = state.phaseLabel;
    document.getElementById("pot").textContent = String(state.pot);
    document.getElementById("current-bet").textContent = String(state.currentBet);
    document.getElementById("community-cards").textContent = state.board.join(" ");
    document.getElementById("game-result").textContent = state.resultMessage;

    const players = state.players.map((player) => {
      const item = document.createElement("li");
      const cards = player.cards.length > 0 ? player.cards.join(" ") : "伏せ札";
      const status = player.folded ? "フォールド" : player.lastAction;
      item.textContent = `${player.username}: ${status} / 所持金 ${player.balance}`
        + ` / ベット ${player.totalBet} / 手札 ${cards}`;
      return item;
    });
    document.getElementById("player-list").replaceChildren(...players);

    const currentPlayer = state.players.find((player) => player.username === username);
    const maxAdditionalBet = currentPlayer?.maxAdditionalBet ?? 0;
    const canAct = !state.complete && currentPlayer !== undefined
      && !currentPlayer.folded && !currentPlayer.acted;
    actionButtons.forEach((button) => {
      button.disabled = !canAct
        || (button.dataset.action === "RAISE" && maxAdditionalBet < 1);
    });
    raiseAmount.max = String(maxAdditionalBet);
    raiseAmount.disabled = !canAct || maxAdditionalBet < 1;
    raiseLimit.textContent = currentPlayer === undefined
      ? "上限: --"
      : `上限: ${maxAdditionalBet}`;
  }

  async function refresh() {
    if (loading) {
      return;
    }
    loading = true;
    try {
      const response = await fetch("/game/state", { credentials: "same-origin" });
      if (!response.ok) {
        throw new Error(await response.text() || "対戦状態を取得できませんでした。");
      }
      render(await response.json());
    } catch (error) {
      actionError.textContent = error.message;
    } finally {
      loading = false;
    }
  }

  document.getElementById("bet-actions").addEventListener("click", async (event) => {
    const button = event.target.closest("button[data-action]");
    if (button === null || button.disabled) {
      return;
    }
    const action = button.dataset.action;
    if (action === "RAISE") {
      const requestedAmount = Number(raiseAmount.value);
      const maxAdditionalBet = Number(raiseAmount.max);
      if (!Number.isInteger(requestedAmount) || requestedAmount < 1) {
        actionError.textContent = "追加ベットは1以上の整数を入力してください。";
        return;
      }
      if (requestedAmount > maxAdditionalBet) {
        actionError.textContent = `追加可能額は${maxAdditionalBet}です。`;
        return;
      }
    }
    const body = new URLSearchParams({ action });
    if (action === "RAISE") {
      body.set("amount", raiseAmount.value);
    }
    actionButtons.forEach((item) => {
      item.disabled = true;
    });
    actionError.textContent = "";
    try {
      const response = await fetch("/game/action", {
        method: "POST",
        credentials: "same-origin",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body
      });
      if (!response.ok) {
        throw new Error(await response.text() || "操作を反映できませんでした。");
      }
      render(await response.json());
    } catch (error) {
      actionError.textContent = error.message;
      await refresh();
    }
  });

  refresh();
  window.setInterval(refresh, 1200);
});
