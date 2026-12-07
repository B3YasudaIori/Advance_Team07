document.addEventListener("DOMContentLoaded", () => {
  const participantCount = document.getElementById("participant-count");
  const participantList = document.getElementById("participant-list");
  const startButton = document.getElementById("start-game-button");
  const currentUsername = document.getElementById("current-username")?.textContent;

  if (participantCount === null || participantList === null) {
    return;
  }

  const events = new EventSource("/waiting-room/events");
  let latestRevision = -1;

  events.addEventListener("waiting-room", (message) => {
    const status = JSON.parse(message.data);
    if (status.revision <= latestRevision) {
      return;
    }
    latestRevision = status.revision;

    if (status.gameStarted && status.participants.includes(currentUsername)
      && window.location.pathname !== "/game") {
      window.location.href = "/game";
      return;
    }

    participantCount.textContent = String(status.participants.length);
    participantList.replaceChildren(...status.participants.map((participant) => {
      const item = document.createElement("li");
      item.textContent = participant;
      return item;
    }));

    if (startButton !== null) {
      startButton.disabled = !status.canStart;
    }
  });
});
