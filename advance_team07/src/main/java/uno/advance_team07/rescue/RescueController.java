package uno.advance_team07.rescue;

import java.security.Principal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

import uno.advance_team07.player.Player;
import uno.advance_team07.player.PlayerMapper;

@Controller
public class RescueController {

  private final PlayerMapper playerMapper;
  private final RescueService rescueService;

  public RescueController(PlayerMapper playerMapper, RescueService rescueService) {
    this.playerMapper = playerMapper;
    this.rescueService = rescueService;
  }

  @GetMapping("/rescue")
  public String rescuePage(Principal principal, Model model) {
    if (principal == null) {
      return "redirect:/login";
    }

    Player player = playerMapper.findByUsername(principal.getName());
    if (player == null) {
      return "redirect:/login";
    }
    if (player.isActive() && player.getBalance() > 0) {
      return "redirect:/waiting-room";
    }

    addPlayerState(model, player);
    return "rescue";
  }

  @PostMapping("/rescue")
  public String challenge(Principal principal, Model model) {
    if (principal == null) {
      return "redirect:/login";
    }

    Player player = playerMapper.findByUsername(principal.getName());
    if (player == null) {
      return "redirect:/login";
    }
    if (!player.isActive()) {
      return addUnavailableResult(model, player);
    }
    if (player.getBalance() > 0) {
      return "redirect:/waiting-room";
    }

    try {
      RescueRule.Result result = rescueService.challenge(player.getUsername());
      model.addAttribute("username", player.getUsername());
      model.addAttribute("balance", result.updatedBalance());
      model.addAttribute("active", result.updatedActive());
      model.addAttribute("succeeded", result.succeeded());
      model.addAttribute("suspended", !result.updatedActive());
      model.addAttribute("attempted", true);
      return "rescue-result";
    } catch (IllegalStateException exception) {
      Player currentPlayer = playerMapper.findByUsername(player.getUsername());
      if (currentPlayer != null && !currentPlayer.isActive()) {
        return addUnavailableResult(model, currentPlayer);
      }
      if (currentPlayer != null && currentPlayer.getBalance() > 0) {
        return "redirect:/waiting-room";
      }
      throw exception;
    }
  }

  private String addUnavailableResult(Model model, Player player) {
    model.addAttribute("username", player.getUsername());
    model.addAttribute("balance", player.getBalance());
    model.addAttribute("active", false);
    model.addAttribute("succeeded", false);
    model.addAttribute("suspended", true);
    model.addAttribute("attempted", false);
    return "rescue-result";
  }

  private void addPlayerState(Model model, Player player) {
    model.addAttribute("username", player.getUsername());
    model.addAttribute("balance", player.getBalance());
    model.addAttribute("active", player.isActive());
  }
}