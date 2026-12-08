package uno.advance_team07.game;

import java.security.Principal;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class GameController {

  private final Game game;
  private final WaitingRoomEventService eventService;
  private final BettingService bettingService;

  public GameController(Game game, WaitingRoomEventService eventService, BettingService bettingService) {
    this.game = game;
    this.eventService = eventService;
    this.bettingService = bettingService;
  }

  @GetMapping("/waiting-room")
  public String waitingRoom(Principal principal, Model model) {
    if (principal == null) {
      return "redirect:/login";
    }
    if (game.isStarted() && game.isParticipant(principal.getName())) {
      return "redirect:/game";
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
    eventService.publish(game.snapshot());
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
    eventService.publish(game.snapshot());
    return "redirect:/waiting-room";
  }

  @PostMapping("/game/start")
  public String start(
      Principal principal,
      @RequestParam(defaultValue = "5") int startingBet,
      RedirectAttributes redirectAttributes) {
    if (principal == null) {
      return "redirect:/login";
    }
    if (!game.isParticipant(principal.getName())) {
      redirectAttributes.addFlashAttribute("message", "参加者のみ対戦を開始できます。");
      return "redirect:/waiting-room";
    }

    BettingService.StartResult result = bettingService.start(principal.getName(), startingBet);
    switch (result) {
      case STARTED, ALREADY_STARTED -> {
        eventService.publish(game.snapshot());
        return "redirect:/game";
      }
      case INVALID_BET -> {
        redirectAttributes.addFlashAttribute("betError", "掛け金は5〜20の範囲で入力してください。");
        return "redirect:/game";
      }
      case INSUFFICIENT_BALANCE -> {
        redirectAttributes.addFlashAttribute("betError", "参加者の所持金が掛け金に不足しています。");
        return "redirect:/game";
      }
      case TOO_FEW_PLAYERS -> {
        redirectAttributes.addFlashAttribute(
            "message", "対戦開始には3人以上必要です（現在" + game.getParticipants().size() + "人）。");
        return "redirect:/waiting-room";
      }
      case TOO_MANY_PLAYERS -> {
        redirectAttributes.addFlashAttribute(
            "message", "参加上限は4人です（現在" + game.getParticipants().size() + "人）。");
        return "redirect:/waiting-room";
      }
      case NOT_A_PARTICIPANT -> {
        redirectAttributes.addFlashAttribute("message", "参加者のみ対戦を開始できます。");
        return "redirect:/waiting-room";
      }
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
    model.addAttribute("username", principal.getName());
    model.addAttribute("participants", game.getParticipants());
    model.addAttribute("gameStarted", game.isStarted());
    model.addAttribute("participantBalances", bettingService.participantBalances());
    if (game.isStarted()) {
      try {
        model.addAttribute("gameState", bettingService.snapshotFor(principal.getName()));
      } catch (IllegalStateException exception) {
        redirectAttributes.addFlashAttribute("message", exception.getMessage());
        return "redirect:/waiting-room";
      }
    }
    return "poker-table";
  }

  @GetMapping("/game/state")
  @ResponseBody
  public ResponseEntity<?> gameState(Principal principal) {
    if (principal == null) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
    try {
      return ResponseEntity.ok(bettingService.snapshotFor(principal.getName()));
    } catch (IllegalStateException exception) {
      return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }
  }

  @PostMapping("/game/action")
  @ResponseBody
  public ResponseEntity<?> action(
      Principal principal,
      @RequestParam String action,
      @RequestParam(defaultValue = "0") int amount) {
    if (principal == null) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
    try {
      BettingService.Action betAction = BettingService.Action.valueOf(action.toUpperCase(Locale.ROOT));
      return ResponseEntity.ok(bettingService.act(principal.getName(), betAction, amount));
    } catch (IllegalArgumentException exception) {
      return ResponseEntity.badRequest().body(exception.getMessage());
    } catch (IllegalStateException exception) {
      return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }
  }

  @GetMapping("/waiting-room/events")
  public SseEmitter events(Principal principal) {
    if (principal == null) {
      SseEmitter emitter = new SseEmitter(300_000L);
      emitter.completeWithError(new IllegalStateException("Unauthorized"));
      return emitter;
    }

    SseEmitter emitter = eventService.subscribe();
    eventService.publish(game.snapshot());
    return emitter;
  }

  private void addWaitingRoomAttributes(Principal principal, Model model) {
    model.addAttribute("username", principal.getName());
    model.addAttribute("participants", game.getParticipants());
    model.addAttribute("isParticipant", game.isParticipant(principal.getName()));
    model.addAttribute("gameStarted", game.isStarted());
  }
}
