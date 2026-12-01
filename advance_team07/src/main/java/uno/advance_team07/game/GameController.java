package uno.advance_team07.game;

import java.security.Principal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class GameController {

  private final Game game;

  public GameController(Game game) {
    this.game = game;
  }

  @GetMapping("/waiting-room")
  public String waitingRoom(Principal principal, Model model) {
    if (principal == null) {
      return "redirect:/login";
    }
    addWaitingRoomAttributes(principal, model);
    return "waiting-room";
  }

  @PostMapping("/waiting-room/join")
  public String join(Principal principal, RedirectAttributes redirectAttributes) {
    if (principal == null) {
      return "redirect:/login";
    }
    switch (game.join(principal.getName())) {
      case GAME_STARTED -> redirectAttributes.addFlashAttribute("message", "対戦が開始済みのため参加できません。");
      case ROOM_FULL -> redirectAttributes.addFlashAttribute("message", "参加上限は4人です。");
      case INVALID_USERNAME -> redirectAttributes.addFlashAttribute("message", "ユーザー名が不正です。");
      case JOINED, ALREADY_PARTICIPANT -> {
      }
    }
    return "redirect:/waiting-room";
  }

  @PostMapping("/waiting-room/leave")
  public String leave(Principal principal, RedirectAttributes redirectAttributes) {
    if (principal == null) {
      return "redirect:/login";
    }
    if (!game.leave(principal.getName())) {
      redirectAttributes.addFlashAttribute("message", "参加状態を解除できませんでした。");
    }
    return "redirect:/waiting-room";
  }

  @PostMapping("/game/start")
  public String start(Principal principal, RedirectAttributes redirectAttributes) {
    if (principal == null) {
      return "redirect:/login";
    }
    if (!game.isParticipant(principal.getName())) {
      redirectAttributes.addFlashAttribute("message", "参加者のみ対戦を開始できます。");
      return "redirect:/waiting-room";
    }

    Game.StartResult result = game.start();
    switch (result) {
      case STARTED, ALREADY_STARTED -> {
        return "redirect:/game";
      }
      case TOO_FEW_PLAYERS -> redirectAttributes.addFlashAttribute(
          "message", "対戦開始には3人以上必要です（現在" + game.getParticipants().size() + "人）。");
      case TOO_MANY_PLAYERS -> redirectAttributes.addFlashAttribute(
          "message", "参加上限は4人です（現在" + game.getParticipants().size() + "人）。");
    }
    return "redirect:/waiting-room";
  }

  @GetMapping("/game")
  public String game(Principal principal, Model model, RedirectAttributes redirectAttributes) {
    if (principal == null) {
      return "redirect:/login";
    }
    if (!game.isParticipant(principal.getName())) {
      redirectAttributes.addFlashAttribute("message", "この対戦の参加者ではありません。");
      return "redirect:/waiting-room";
    }
    if (!game.isStarted()) {
      redirectAttributes.addFlashAttribute("message", "対戦はまだ開始されていません。");
      return "redirect:/waiting-room";
    }

    addWaitingRoomAttributes(principal, model);
    return "waiting-room";
  }

  private void addWaitingRoomAttributes(Principal principal, Model model) {
    model.addAttribute("username", principal.getName());
    model.addAttribute("participants", game.getParticipants());
    model.addAttribute("isParticipant", game.isParticipant(principal.getName()));
    model.addAttribute("gameStarted", game.isStarted());
  }
}
